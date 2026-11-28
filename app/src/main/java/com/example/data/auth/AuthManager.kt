package com.example.data.auth

import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

data class AuthUser(
    val uid: String,
    val displayName: String,
    val email: String,
    val photoUrl: String?
)

sealed interface AuthSessionState {
    data object Loading : AuthSessionState
    data object Unauthenticated : AuthSessionState
    data class Authenticated(val user: AuthUser) : AuthSessionState
}

/**
 * Mekanisme bypass sementara untuk build Debug selama fase review/pengujian UI.
 * Release build (!BuildConfig.DEBUG) SELALU mewajibkan Google Sign-In & Firebase Auth.
 * Untuk mengaktifkan kembali Google Login di Debug, ubah [BYPASS_GOOGLE_LOGIN_FOR_REVIEW] ke false.
 */
object AuthReviewConfig {
    const val BYPASS_GOOGLE_LOGIN_FOR_REVIEW: Boolean = true

    fun isAuthBypassEnabled(isDebugBuild: Boolean = com.example.BuildConfig.DEBUG): Boolean =
        isDebugBuild && BYPASS_GOOGLE_LOGIN_FOR_REVIEW
}

class AuthManager {

    private val auth: FirebaseAuth by lazy { Firebase.auth }

    private val _sessionState = MutableStateFlow<AuthSessionState>(AuthSessionState.Loading)
    val sessionState: StateFlow<AuthSessionState> = _sessionState.asStateFlow()

    private val _isSigningIn = MutableStateFlow(false)
    val isSigningIn: StateFlow<Boolean> = _isSigningIn.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private var listenerRegistered = false

    private val authStateListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        publishUser(firebaseAuth.currentUser)
    }

    private val idTokenListener = FirebaseAuth.IdTokenListener { firebaseAuth ->
        publishUser(firebaseAuth.currentUser)
    }

    fun startObserving() {
        if (listenerRegistered) return
        listenerRegistered = true
        auth.addAuthStateListener(authStateListener)
        auth.addIdTokenListener(idTokenListener)
        publishUser(auth.currentUser)
    }

    fun stopObserving() {
        if (!listenerRegistered) return
        listenerRegistered = false
        auth.removeAuthStateListener(authStateListener)
        auth.removeIdTokenListener(idTokenListener)
    }

    private fun publishUser(user: FirebaseUser?) {
        _sessionState.value = if (user != null) {
            AuthSessionState.Authenticated(
                AuthUser(
                    uid = user.uid,
                    displayName = user.displayName?.takeIf { it.isNotBlank() } ?: "Pengguna NexaChat",
                    email = user.email.orEmpty(),
                    photoUrl = user.photoUrl?.toString()
                )
            )
        } else {
            AuthSessionState.Unauthenticated
        }
    }

    /**
     * Refreshes or validates the Firebase ID token when resuming or starting the app
     * so expired or revoked sessions are detected cleanly.
     */
    suspend fun validateOrRefreshSession() {
        val current = auth.currentUser
        if (current == null) {
            _sessionState.value = AuthSessionState.Unauthenticated
            return
        }
        try {
            val tokenResult = current.getIdToken(false).await()
            val expSec = tokenResult.expirationTimestamp
            val nowSec = System.currentTimeMillis() / 1000L
            if (expSec in 1..nowSec) {
                current.getIdToken(true).await()
            }
            publishUser(auth.currentUser)
        } catch (e: FirebaseAuthInvalidUserException) {
            Log.w(TAG, "Firebase session invalid or expired; signing out", e)
            auth.signOut()
            _errorMessage.value = "Sesi akun telah berakhir. Silakan masuk kembali dengan Google."
            _sessionState.value = AuthSessionState.Unauthenticated
        } catch (e: Exception) {
            Log.w(TAG, "Non-fatal token check error; retaining offline session", e)
            publishUser(auth.currentUser)
        }
    }

    suspend fun attemptAutoSignIn(context: Context, credentialManager: CredentialManager) {
        if (auth.currentUser != null) {
            validateOrRefreshSession()
            return
        }
        try {
            val webClientId = context.getString(R.string.default_web_client_id)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(webClientId)
                .setAutoSelectEnabled(true)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val result = credentialManager.getCredential(context, request)
            val cred = result.credential
            if (cred is CustomCredential &&
                cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdCred = GoogleIdTokenCredential.createFrom(cred.data)
                val firebaseCred = GoogleAuthProvider.getCredential(googleIdCred.idToken, null)
                auth.signInWithCredential(firebaseCred).await()
                _errorMessage.value = null
                publishUser(auth.currentUser)
            }
        } catch (_: NoCredentialException) {
            _sessionState.value = AuthSessionState.Unauthenticated
        } catch (_: GetCredentialCancellationException) {
            _sessionState.value = AuthSessionState.Unauthenticated
        } catch (e: Exception) {
            Log.w(TAG, "Silent Google auto sign-in skipped", e)
            _sessionState.value = AuthSessionState.Unauthenticated
        }
    }

    suspend fun signInWithGoogle(activityContext: Context, credentialManager: CredentialManager) {
        _isSigningIn.value = true
        _errorMessage.value = null
        try {
            val webClientId = activityContext.getString(R.string.default_web_client_id)
            val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(webClientId)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInWithGoogleOption)
                .build()
            val result = credentialManager.getCredential(activityContext, request)
            val cred = result.credential
            if (cred is CustomCredential &&
                cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdCred = GoogleIdTokenCredential.createFrom(cred.data)
                val firebaseCred = GoogleAuthProvider.getCredential(googleIdCred.idToken, null)
                auth.signInWithCredential(firebaseCred).await()
                _errorMessage.value = null
                publishUser(auth.currentUser)
            } else {
                _errorMessage.value = "Kredensial Google tidak dikenali."
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google sign-in cancelled or failed credential flow", e)
            _errorMessage.value = "Login Google dibatalkan. Pilih akun Google Anda untuk melanjutkan."
        } catch (e: NoCredentialException) {
            Log.w(TAG, "No Google credentials found on device", e)
            _errorMessage.value = "Tidak ada akun Google aktif di perangkat. Tambahkan akun Google di Pengaturan perangkat."
        } catch (e: GetCredentialException) {
            Log.e(TAG, "Credential Manager error during Google sign-in", e)
            _errorMessage.value = e.localizedMessage ?: "Gagal membuka dialog Google Sign-In."
        } catch (e: Exception) {
            Log.e(TAG, "Firebase Google sign-in failed", e)
            _errorMessage.value = e.localizedMessage ?: "Gagal masuk dengan akun Google."
        } finally {
            _isSigningIn.value = false
        }
    }

    suspend fun signOut(credentialManager: CredentialManager) {
        withContext(NonCancellable) {
            runCatching {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            }.onFailure {
                Log.w(TAG, "Failed clearing credential manager state", it)
            }
            auth.signOut()
            _errorMessage.value = null
            _sessionState.value = AuthSessionState.Unauthenticated
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    companion object {
        private const val TAG = "Auth"
    }
}
