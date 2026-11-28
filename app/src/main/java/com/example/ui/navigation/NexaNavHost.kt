package com.example.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.auth.AuthReviewConfig
import com.example.data.auth.AuthSessionState
import com.example.data.auth.AuthUser
import com.example.di.AppContainer
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.ProvidersScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.EmeraldAccent
import com.example.ui.viewmodel.AuthViewModel
import com.example.ui.viewmodel.ChatViewModel
import com.example.ui.viewmodel.ProvidersViewModel
import com.example.ui.viewmodel.SettingsViewModel

private enum class AppStage {
    SPLASH, ONBOARDING, MAIN_GATE
}

private enum class WorkspaceRoute {
    CHAT, PROJECTS, LIBRARY, SETTINGS, PROVIDERS, PROFILE
}

@Composable
fun NexaNavHost(
    container: AppContainer,
    bypassAuthForReview: Boolean = AuthReviewConfig.isAuthBypassEnabled()
) {
    val context = LocalContext.current
    val settingsViewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.provideFactory(
            repository = container.chatRepository,
            skillImporter = container.skillImporter
        )
    )
    val authViewModel: AuthViewModel = viewModel(
        factory = AuthViewModel.provideFactory(container.authManager)
    )

    val preferences by settingsViewModel.preferences.collectAsStateWithLifecycle()
    val sessionState by authViewModel.sessionState.collectAsStateWithLifecycle()
    val isSigningIn by authViewModel.isSigningIn.collectAsStateWithLifecycle()
    val authError by authViewModel.errorMessage.collectAsStateWithLifecycle()

    var stage by rememberSaveable { mutableStateOf(AppStage.SPLASH) }

    LaunchedEffect(bypassAuthForReview) {
        if (!bypassAuthForReview) {
            authViewModel.attemptAutoSignIn(context)
        }
    }

    when (stage) {
        AppStage.SPLASH -> {
            SplashScreen(
                onSplashFinished = {
                    stage = if (bypassAuthForReview || preferences.onboardingCompleted) {
                        AppStage.MAIN_GATE
                    } else {
                        AppStage.ONBOARDING
                    }
                }
            )
        }

        AppStage.ONBOARDING -> {
            OnboardingScreen(
                onComplete = {
                    settingsViewModel.setOnboardingCompleted(true)
                    stage = AppStage.MAIN_GATE
                }
            )
        }

        AppStage.MAIN_GATE -> {
            MainGateContent(
                bypassAuthForReview = bypassAuthForReview,
                sessionState = sessionState,
                isSigningIn = isSigningIn,
                authError = authError,
                onGoogleSignInClick = { authViewModel.signInWithGoogle(context) },
                onDismissError = authViewModel::clearError,
                authenticatedContent = { currentUser ->
                    AuthenticatedWorkspace(
                        container = container,
                        currentUser = currentUser,
                        settingsViewModel = settingsViewModel,
                        onSignOut = {
                            if (!bypassAuthForReview) {
                                authViewModel.signOut(context)
                            }
                        }
                    )
                }
            )
        }
    }
}

@Composable
fun MainGateContent(
    bypassAuthForReview: Boolean,
    sessionState: AuthSessionState,
    isSigningIn: Boolean,
    authError: String?,
    onGoogleSignInClick: () -> Unit,
    onDismissError: () -> Unit,
    authenticatedContent: @Composable (AuthUser?) -> Unit
) {
    if (bypassAuthForReview) {
        val signedInUser = (sessionState as? AuthSessionState.Authenticated)?.user
        key(signedInUser?.uid ?: "debug_review_guest") {
            authenticatedContent(signedInUser)
        }
        return
    }

    when (sessionState) {
        AuthSessionState.Loading -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = EmeraldAccent)
            }
        }

        AuthSessionState.Unauthenticated -> {
            AuthScreen(
                isSigningIn = isSigningIn,
                errorMessage = authError,
                onGoogleSignInClick = onGoogleSignInClick,
                onDismissError = onDismissError
            )
        }

        is AuthSessionState.Authenticated -> {
            key(sessionState.user.uid) {
                authenticatedContent(sessionState.user)
            }
        }
    }
}

@Composable
private fun AuthenticatedWorkspace(
    container: AppContainer,
    currentUser: AuthUser?,
    settingsViewModel: SettingsViewModel,
    onSignOut: () -> Unit
) {
    val chatViewModel: ChatViewModel = viewModel(
        factory = ChatViewModel.provideFactory(
            repository = container.chatRepository,
            networkMonitor = container.networkMonitor,
            speechManager = container.voiceAndSpeechManager
        )
    )
    val providersViewModel: ProvidersViewModel = viewModel(
        factory = ProvidersViewModel.provideFactory(container.chatRepository)
    )

    val activeModel by chatViewModel.activeModel.collectAsStateWithLifecycle()
    val backStack = remember { mutableStateListOf(WorkspaceRoute.CHAT) }
    val currentRoute = backStack.lastOrNull() ?: WorkspaceRoute.CHAT

    fun navigateTo(route: WorkspaceRoute) {
        if (currentRoute == route) return
        if (route == WorkspaceRoute.CHAT) {
            backStack.clear()
            backStack.add(WorkspaceRoute.CHAT)
        } else {
            backStack.add(route)
        }
    }

    fun navigateBack() {
        if (backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
        }
    }

    BackHandler(enabled = backStack.size > 1) {
        navigateBack()
    }

    AnimatedContent(
        targetState = currentRoute,
        transitionSpec = {
            fadeIn(tween(180)) togetherWith fadeOut(tween(140))
        },
        label = "workspace_route_transition",
        modifier = Modifier.fillMaxSize()
    ) { route ->
        when (route) {
            WorkspaceRoute.CHAT -> {
                ChatScreen(
                    viewModel = chatViewModel,
                    currentUser = currentUser,
                    onOpenProjects = { navigateTo(WorkspaceRoute.PROJECTS) },
                    onOpenLibrary = { navigateTo(WorkspaceRoute.LIBRARY) },
                    onOpenProviders = { navigateTo(WorkspaceRoute.PROVIDERS) },
                    onOpenSettings = { navigateTo(WorkspaceRoute.SETTINGS) },
                    onOpenProfile = { navigateTo(WorkspaceRoute.PROFILE) }
                )
            }

            WorkspaceRoute.PROJECTS -> {
                ProjectsScreen(
                    viewModel = chatViewModel,
                    onOpenConversation = { convoId ->
                        chatViewModel.selectConversation(convoId)
                        navigateTo(WorkspaceRoute.CHAT)
                    },
                    onProjectCreated = { navigateTo(WorkspaceRoute.CHAT) },
                    onBack = { navigateBack() }
                )
            }

            WorkspaceRoute.LIBRARY -> {
                LibraryScreen(
                    viewModel = chatViewModel,
                    onOpenConversation = { convoId ->
                        chatViewModel.selectConversation(convoId)
                        navigateTo(WorkspaceRoute.CHAT)
                    },
                    onBack = { navigateBack() }
                )
            }

            WorkspaceRoute.SETTINGS -> {
                SettingsScreen(
                    viewModel = settingsViewModel,
                    currentUser = currentUser,
                    activeModelName = activeModel?.displayName ?: "Gemini 3.8 Flash",
                    onOpenProviders = { navigateTo(WorkspaceRoute.PROVIDERS) },
                    onOpenProfile = { navigateTo(WorkspaceRoute.PROFILE) },
                    onSignOut = onSignOut,
                    onBack = { navigateBack() }
                )
            }

            WorkspaceRoute.PROVIDERS -> {
                ProvidersScreen(
                    viewModel = providersViewModel,
                    onBack = { navigateBack() },
                    showBackArrow = true
                )
            }

            WorkspaceRoute.PROFILE -> {
                ProfileScreen(
                    currentUser = currentUser,
                    chatViewModel = chatViewModel,
                    onOpenSettings = { navigateTo(WorkspaceRoute.SETTINGS) },
                    onOpenProviders = { navigateTo(WorkspaceRoute.PROVIDERS) },
                    onSignOut = onSignOut,
                    onBack = { navigateBack() }
                )
            }
        }
    }
}
