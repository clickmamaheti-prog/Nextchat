package com.example.ui.viewmodel

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.auth.AuthManager
import com.example.data.auth.AuthSessionState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class AuthViewModel(
    private val authManager: AuthManager
) : ViewModel() {

    val sessionState: StateFlow<AuthSessionState> = authManager.sessionState
    val isSigningIn: StateFlow<Boolean> = authManager.isSigningIn
    val errorMessage: StateFlow<String?> = authManager.errorMessage

    init {
        authManager.startObserving()
        viewModelScope.launch {
            authManager.validateOrRefreshSession()
        }
    }

    fun attemptAutoSignIn(context: Context) {
        val cm = CredentialManager.create(context)
        viewModelScope.launch {
            authManager.attemptAutoSignIn(context, cm)
        }
    }

    fun signInWithGoogle(activityContext: Context) {
        val cm = CredentialManager.create(activityContext)
        viewModelScope.launch {
            authManager.signInWithGoogle(activityContext, cm)
        }
    }

    fun signOut(context: Context) {
        val cm = CredentialManager.create(context)
        viewModelScope.launch {
            authManager.signOut(cm)
        }
    }

    fun clearError() {
        authManager.clearError()
    }

    companion object {
        fun provideFactory(authManager: AuthManager): ViewModelProvider.Factory = viewModelFactory {
            initializer { AuthViewModel(authManager) }
        }
    }
}
