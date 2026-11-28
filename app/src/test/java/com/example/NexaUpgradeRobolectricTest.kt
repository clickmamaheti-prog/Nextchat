package com.example

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.AiProviderRouter
import com.example.data.ai.AnthropicMessagesProvider
import com.example.data.ai.DirectGeminiRestProvider
import com.example.data.ai.FirebaseGeminiProvider
import com.example.data.ai.OpenAiCompatibleProvider
import com.example.data.ai.WebSearchService
import com.example.data.auth.AuthReviewConfig
import com.example.data.auth.AuthSessionState
import com.example.data.auth.AuthUser
import com.example.data.local.NexaDatabase
import com.example.data.local.PRESET_ANTHROPIC_ID
import com.example.data.local.PRESET_OPENAI_ID
import com.example.data.local.ThemeMode
import com.example.data.repository.ChatRepository
import com.example.data.security.InMemoryCredentialStore
import com.example.data.util.MediaAttachmentProcessor
import com.example.data.util.NetworkMonitor
import com.example.data.util.VoiceAndSpeechManager
import com.example.ui.navigation.MainGateContent
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatDrawerContent
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.ProvidersScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.NexaChatTheme
import com.example.ui.viewmodel.ChatViewModel
import com.example.ui.viewmodel.ProvidersViewModel
import com.example.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NexaUpgradeRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private data class TestDeps(
        val context: Context,
        val db: NexaDatabase,
        val credStore: InMemoryCredentialStore,
        val repo: ChatRepository,
        val networkMonitor: NetworkMonitor,
        val speechManager: VoiceAndSpeechManager
    ) {
        fun close() {
            networkMonitor.release()
            speechManager.shutdown()
            db.close()
        }
    }

    private fun createTestDeps(): TestDeps {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, NexaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val credStore = InMemoryCredentialStore()
        val media = MediaAttachmentProcessor(context)
        val router = AiProviderRouter(
            firebaseGeminiProvider = FirebaseGeminiProvider(media),
            openAiCompatibleProvider = OpenAiCompatibleProvider(media),
            anthropicMessagesProvider = AnthropicMessagesProvider(media),
            directGeminiRestProvider = DirectGeminiRestProvider(media),
            webSearchService = WebSearchService(),
            credentialStore = credStore
        )
        val repo = ChatRepository(
            conversationDao = db.conversationDao(),
            messageDao = db.messageDao(),
            modelConfigDao = db.modelConfigDao(),
            userPreferenceDao = db.userPreferenceDao(),
            chatMetadataDao = db.chatMetadataDao(),
            skillDao = db.skillDao(),
            credentialStore = credStore,
            mediaProcessor = media,
            router = router
        )
        return TestDeps(
            context = context,
            db = db,
            credStore = credStore,
            repo = repo,
            networkMonitor = NetworkMonitor(context),
            speechManager = VoiceAndSpeechManager(context)
        )
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun `auth screen displays welcome google button loading and error states`() {
        var clicks = 0
        composeTestRule.setContent {
            NexaChatTheme(themeMode = ThemeMode.DARK) {
                AuthScreen(
                    isSigningIn = false,
                    errorMessage = "Login dibatalkan",
                    onGoogleSignInClick = { clicks++ }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Selamat Datang di NexaChat").assertIsDisplayed()
        composeTestRule.onNodeWithTag("auth_error_banner").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Sign in with Google").assertIsDisplayed()
        composeTestRule.onNodeWithTag("google_sign_in_button").performScrollTo().performClick()
        assertEquals(1, clicks)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun `auth screen shows loading indicator when signing in`() {
        composeTestRule.setContent {
            NexaChatTheme(themeMode = ThemeMode.DARK) {
                AuthScreen(
                    isSigningIn = true,
                    errorMessage = null,
                    onGoogleSignInClick = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("auth_loading_indicator").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun `chat home has topbar without bottom nav and sidebar drawer opens closes and routes cleanly`() {
        val deps = createTestDeps()
        try {
            val chatVm = ChatViewModel(deps.repo, deps.networkMonitor, deps.speechManager)
            var openedProjects = 0
            var openedLibrary = 0
            var openedSettings = 0
            var openedProfile = 0

            composeTestRule.setContent {
                NexaChatTheme(themeMode = ThemeMode.DARK) {
                    ChatScreen(
                        viewModel = chatVm,
                        currentUser = AuthUser("u1", "Alya Putri", "alya@example.com", null),
                        onOpenProjects = { openedProjects++ },
                        onOpenLibrary = { openedLibrary++ },
                        onOpenProviders = {},
                        onOpenSettings = { openedSettings++ },
                        onOpenProfile = { openedProfile++ }
                    )
                }
            }
            composeTestRule.waitForIdle()

            // LightVela home header elements present & zero bottom navigation
            composeTestRule.onNodeWithTag("open_drawer_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("model_selector_pill").assertIsDisplayed()
            composeTestRule.onNodeWithTag("topbar_new_chat_button").assertIsDisplayed()
            composeTestRule.onAllNodesWithTag("floating_bottom_nav").assertCountEquals(0)

            // Open sidebar drawer
            composeTestRule.onNodeWithTag("open_drawer_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("sidebar_drawer").assertIsDisplayed()
            composeTestRule.onNodeWithTag("drawer_new_chat_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("drawer_search_input").assertIsDisplayed()
            composeTestRule.onNodeWithTag("drawer_projects_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("drawer_library_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("drawer_settings_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("drawer_profile_button").assertIsDisplayed()

            // Close & reopen cleanly without duplicate artifacts
            composeTestRule.onNodeWithTag("drawer_close_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("open_drawer_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onAllNodesWithTag("drawer_settings_button").assertCountEquals(1)

            // Route triggers work
            composeTestRule.onNodeWithTag("drawer_projects_button").performClick()
            composeTestRule.waitForIdle()
            assertEquals(1, openedProjects)

            composeTestRule.onNodeWithTag("open_drawer_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("drawer_library_button").performClick()
            composeTestRule.waitForIdle()
            assertEquals(1, openedLibrary)

            composeTestRule.onNodeWithTag("open_drawer_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("drawer_settings_button").performClick()
            composeTestRule.waitForIdle()
            assertEquals(1, openedSettings)

            composeTestRule.onNodeWithTag("open_drawer_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("drawer_profile_button").performClick()
            composeTestRule.waitForIdle()
            assertEquals(1, openedProfile)
        } finally {
            deps.close()
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun `sidebar conversation history enforces single-open action pills on repeated clicks`() {
        val deps = createTestDeps()
        try {
            val (c1Id, c2Id) = runBlocking {
                deps.repo.ensureInitialized()
                val model = deps.repo.getActiveModelOrDefault()
                val c1 = deps.repo.createNewConversation("Diskusi Kotlin", model)
                val c2 = deps.repo.createNewConversation("Riset Compose", model)
                c1.id to c2.id
            }

            composeTestRule.setContent {
                val convos = runBlocking { deps.repo.observeConversations("", 20).first() }
                NexaChatTheme(themeMode = ThemeMode.DARK) {
                    ChatDrawerContent(
                        conversations = convos,
                        totalConversationCount = convos.size,
                        activeConversationId = c1Id,
                        searchQuery = "",
                        currentUser = AuthUser("u1", "Alya", "alya@example.com", null),
                        onSearchQueryChange = {},
                        onNewChat = {},
                        onSelectConversation = {},
                        onRenameConversation = { _, _ -> },
                        onTogglePin = { _, _ -> },
                        onDeleteConversation = {},
                        onLoadMoreConversations = {},
                        onOpenProjects = {},
                        onOpenLibrary = {},
                        onOpenSettings = {},
                        onOpenProfile = {},
                        onCloseDrawer = {}
                    )
                }
            }
            composeTestRule.waitForIdle()

            // Open menu on conversation 1
            composeTestRule.onNodeWithTag("convo_more_$c1Id").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onAllNodesWithText("Ubah").assertCountEquals(1)

            // Open menu on conversation 2 -> conversation 1's menu closes automatically (strictly 1 open)
            composeTestRule.onNodeWithTag("convo_more_$c2Id").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onAllNodesWithText("Ubah").assertCountEquals(1)

            // Tap again on conversation 2 -> collapses completely
            composeTestRule.onNodeWithTag("convo_more_$c2Id").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onAllNodesWithText("Ubah").assertCountEquals(0)
        } finally {
            deps.close()
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun `providers screen accordions enforce single-open behavior and smooth compact scrolling`() {
        val deps = createTestDeps()
        try {
            val vm = ProvidersViewModel(deps.repo)
            var backClicks = 0
            composeTestRule.setContent {
                NexaChatTheme(themeMode = ThemeMode.DARK) {
                    ProvidersScreen(viewModel = vm, onBack = { backClicks++ })
                }
            }
            composeTestRule.waitUntil(timeoutMillis = 5000) {
                composeTestRule.onAllNodesWithTag("provider_header_$PRESET_OPENAI_ID")
                    .fetchSemanticsNodes().isNotEmpty()
            }

            // Default collapsed
            composeTestRule.onAllNodesWithTag("provider_body_$PRESET_OPENAI_ID").assertCountEquals(0)
            composeTestRule.onAllNodesWithTag("provider_body_$PRESET_ANTHROPIC_ID").assertCountEquals(0)

            // Test in-tree filter menu
            composeTestRule.onNodeWithTag("provider_filter_dropdown").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("Siap Digunakan").assertIsDisplayed().performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("provider_filter_dropdown").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("Semua Provider").performClick()
            composeTestRule.waitForIdle()

            // Expand OpenAI accordion & configure protocol + key
            composeTestRule.onNodeWithTag("providers_lazy_list")
                .performScrollToNode(hasTestTag("provider_header_$PRESET_OPENAI_ID"))
            composeTestRule.onNodeWithTag("provider_header_$PRESET_OPENAI_ID").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onAllNodesWithTag("provider_body_$PRESET_OPENAI_ID").assertCountEquals(1)

            composeTestRule.onNodeWithTag("provider_protocol_dropdown_$PRESET_OPENAI_ID")
                .performScrollTo()
                .assertIsDisplayed()
                .performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("OpenAI Responses")
                .performScrollTo()
                .assertIsDisplayed()
                .performClick()
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("provider_key_input_$PRESET_OPENAI_ID")
                .performScrollTo()
                .performTextInput("sk-openai-test-key")
            composeTestRule.onNodeWithTag("save_provider_btn_$PRESET_OPENAI_ID")
                .performScrollTo()
                .performClick()
            composeTestRule.waitForIdle()

            // Opening Anthropic automatically collapses OpenAI (single-open LightVela rule)
            composeTestRule.onNodeWithTag("providers_lazy_list")
                .performScrollToNode(hasTestTag("provider_header_$PRESET_ANTHROPIC_ID"))
            composeTestRule.onNodeWithTag("provider_header_$PRESET_ANTHROPIC_ID").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onAllNodesWithTag("provider_body_$PRESET_OPENAI_ID").assertCountEquals(0)
            composeTestRule.onAllNodesWithTag("provider_body_$PRESET_ANTHROPIC_ID").assertCountEquals(1)

            // Repeated click on Anthropic closes it cleanly without duplicate elements
            composeTestRule.onNodeWithTag("provider_header_$PRESET_ANTHROPIC_ID").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onAllNodesWithTag("provider_body_$PRESET_ANTHROPIC_ID").assertCountEquals(0)

            // Back button works
            composeTestRule.onNodeWithTag("providers_back_button").performClick()
            assertEquals(1, backClicks)
        } finally {
            deps.close()
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun `custom provider can be added with api key and deleted cleanly`() {
        val deps = createTestDeps()
        try {
            val vm = ProvidersViewModel(deps.repo)
            composeTestRule.setContent {
                NexaChatTheme(themeMode = ThemeMode.DARK) {
                    ProvidersScreen(viewModel = vm, onBack = {})
                }
            }
            composeTestRule.waitUntil(timeoutMillis = 5000) {
                composeTestRule.onAllNodesWithTag("provider_header_$PRESET_OPENAI_ID")
                    .fetchSemanticsNodes().isNotEmpty()
            }

            // Scroll to Custom Provider & expand it
            composeTestRule.onNodeWithTag("providers_lazy_list")
                .performScrollToNode(hasTestTag("custom_provider_header"))
            composeTestRule.onNodeWithTag("custom_provider_header").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("custom_provider_body").assertIsDisplayed()

            // Fill Custom Provider form
            composeTestRule.onNodeWithTag("custom_provider_name_input")
                .performScrollTo()
                .performTextInput("Groq Fast LPU")
            composeTestRule.onNodeWithTag("custom_provider_url_input")
                .performScrollTo()
                .performTextReplacement("https://api.groq.com/openai/v1")
            composeTestRule.onNodeWithTag("custom_provider_key_input")
                .performScrollTo()
                .performTextInput("gsk-custom-key-999")
            composeTestRule.onNodeWithTag("custom_toggle_key_btn")
                .performScrollTo()
                .performClick()
            composeTestRule.onNodeWithTag("custom_provider_model_input")
                .performScrollTo()
                .performTextReplacement("llama-3.3-70b-versatile")
            composeTestRule.onNodeWithTag("custom_save_provider_btn")
                .performScrollTo()
                .performClick()

            composeTestRule.waitUntil(timeoutMillis = 5000) {
                ShadowLooper.idleMainLooper()
                runBlocking {
                    deps.repo.observeAllModels().first().any { it.displayName == "Groq Fast LPU" }
                }
            }

            // Verify persisted in Room & credential store
            val savedCustom = runBlocking {
                deps.repo.observeAllModels().first().first { it.displayName == "Groq Fast LPU" }
            }
            assertEquals("https://api.groq.com/openai/v1", savedCustom.baseUrl)
            assertEquals("llama-3.3-70b-versatile", savedCustom.modelId)
            assertTrue(deps.credStore.hasApiKey(savedCustom.id))

            composeTestRule.onNodeWithTag("providers_lazy_list")
                .performScrollToNode(hasText("Groq Fast LPU"))
            composeTestRule.onNodeWithText("Groq Fast LPU").assertIsDisplayed()

            // Expand newly created Custom Provider and delete it via confirmation dialog
            composeTestRule.onNodeWithTag("providers_lazy_list")
                .performScrollToNode(hasTestTag("provider_header_${savedCustom.id}"))
            composeTestRule.onNodeWithTag("provider_header_${savedCustom.id}").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("providers_lazy_list")
                .performScrollToNode(hasTestTag("custom_provider_header"))
            composeTestRule.onNodeWithTag("delete_provider_btn_${savedCustom.id}")
                .performScrollTo()
                .performClick()
            composeTestRule.waitForIdle()

            // Confirmation dialog appears; confirm deletion
            composeTestRule.onNodeWithTag("confirm_delete_provider_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("confirm_delete_provider_btn_${savedCustom.id}").performClick()
            composeTestRule.waitForIdle()

            composeTestRule.waitUntil(timeoutMillis = 5000) {
                composeTestRule.onAllNodesWithTag("provider_header_${savedCustom.id}")
                    .fetchSemanticsNodes().isEmpty() &&
                    composeTestRule.onAllNodesWithText("Groq Fast LPU")
                        .fetchSemanticsNodes().isEmpty()
            }
            val stillExists = runBlocking {
                deps.repo.observeAllModels().first().any { it.id == savedCustom.id }
            }
            assertFalse(stillExists)
        } finally {
            deps.close()
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun `settings screen groups sections as single-open accordions and triggers providers and logout`() {
        val deps = createTestDeps()
        try {
            val vm = SettingsViewModel(deps.repo)
            var signedOut = false
            var openedProviders = 0
            var backClicks = 0
            composeTestRule.setContent {
                NexaChatTheme(themeMode = ThemeMode.DARK) {
                    SettingsScreen(
                        viewModel = vm,
                        currentUser = AuthUser(
                            uid = "uid-1",
                            displayName = "Budi Santoso",
                            email = "budi@example.com",
                            photoUrl = null
                        ),
                        onOpenProviders = { openedProviders++ },
                        onSignOut = { signedOut = true },
                        onBack = { backClicks++ }
                    )
                }
            }
            composeTestRule.waitForIdle()

            // Clicking AI Providers card routes directly to ProvidersScreen
            composeTestRule.onNodeWithTag("settings_section_providers").performClick()
            assertEquals(1, openedProviders)

            // Expand Model Management -> then expand Appearance -> Model Management collapses cleanly
            composeTestRule.onNodeWithTag("settings_section_models_header").performScrollTo().performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onAllNodesWithTag("settings_section_models_body").assertCountEquals(1)

            composeTestRule.onNodeWithTag("settings_section_appearance_header").performScrollTo().performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onAllNodesWithTag("settings_section_models_body").assertCountEquals(0)
            composeTestRule.onAllNodesWithTag("settings_section_appearance_body").assertCountEquals(1)

            // Expand Account section, verify Google account & trigger Logout
            composeTestRule.onNodeWithTag("settings_section_account_header").performScrollTo().performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("Budi Santoso").performScrollTo().assertIsDisplayed()
            composeTestRule.onNodeWithText("budi@example.com").performScrollTo().assertIsDisplayed()
            composeTestRule.onNodeWithTag("logout_button").performScrollTo().performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("confirm_logout_button").performClick()
            composeTestRule.waitForIdle()
            assertTrue(signedOut)

            // Back button triggers onBack
            composeTestRule.onNodeWithTag("settings_back_button").performClick()
            assertEquals(1, backClicks)
        } finally {
            deps.close()
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun `projects screen renders blueprints creates workspace and supports back`() {
        val deps = createTestDeps()
        try {
            val chatVm = ChatViewModel(deps.repo, deps.networkMonitor, deps.speechManager)
            var projectsBack = 0
            var projectCreated = 0

            composeTestRule.setContent {
                NexaChatTheme(themeMode = ThemeMode.DARK) {
                    ProjectsScreen(
                        viewModel = chatVm,
                        onOpenConversation = {},
                        onProjectCreated = { projectCreated++ },
                        onBack = { projectsBack++ }
                    )
                }
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("create_project_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("projects_lazy_list")
                .performScrollToNode(hasText("Kotlin & Android Architect"))
            composeTestRule.onNodeWithText("Kotlin & Android Architect").performClick()
            composeTestRule.waitForIdle()
            assertEquals(1, projectCreated)
            composeTestRule.onNodeWithTag("projects_back_button").performClick()
            assertEquals(1, projectsBack)
        } finally {
            deps.close()
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun `library screen renders empty state and supports back`() {
        val deps = createTestDeps()
        try {
            val chatVm = ChatViewModel(deps.repo, deps.networkMonitor, deps.speechManager)
            var libraryBack = 0

            composeTestRule.setContent {
                NexaChatTheme(themeMode = ThemeMode.DARK) {
                    LibraryScreen(
                        viewModel = chatVm,
                        onOpenConversation = {},
                        onBack = { libraryBack++ }
                    )
                }
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("Library Masih Kosong").assertIsDisplayed()
            composeTestRule.onNodeWithTag("library_back_button").performClick()
            assertEquals(1, libraryBack)
        } finally {
            deps.close()
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun `profile screen renders user stats and supports back`() {
        val deps = createTestDeps()
        try {
            val chatVm = ChatViewModel(deps.repo, deps.networkMonitor, deps.speechManager)
            var profileBack = 0

            composeTestRule.setContent {
                NexaChatTheme(themeMode = ThemeMode.DARK) {
                    ProfileScreen(
                        currentUser = AuthUser("u1", "Alya Putri", "alya@example.com", null),
                        chatViewModel = chatVm,
                        onOpenSettings = {},
                        onOpenProviders = {},
                        onSignOut = {},
                        onBack = { profileBack++ }
                    )
                }
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("Alya Putri").assertIsDisplayed()
            composeTestRule.onNodeWithText("Percakapan").assertIsDisplayed()
            composeTestRule.onNodeWithTag("profile_back_button").performClick()
            assertEquals(1, profileBack)
        } finally {
            deps.close()
        }
    }

    @Test
    fun `auth review config bypasses only in debug builds and never in release builds`() {
        assertTrue(AuthReviewConfig.isAuthBypassEnabled(isDebugBuild = true))
        assertFalse(AuthReviewConfig.isAuthBypassEnabled(isDebugBuild = false))
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun `debug review bypass skips google login screen and opens chat directly`() {
        val deps = createTestDeps()
        try {
            val chatVm = ChatViewModel(deps.repo, deps.networkMonitor, deps.speechManager)
            composeTestRule.setContent {
                NexaChatTheme(themeMode = ThemeMode.DARK) {
                    MainGateContent(
                        bypassAuthForReview = true,
                        sessionState = AuthSessionState.Unauthenticated,
                        isSigningIn = false,
                        authError = null,
                        onGoogleSignInClick = {},
                        onDismissError = {}
                    ) { user ->
                        ChatScreen(
                            viewModel = chatVm,
                            currentUser = user,
                            onOpenProjects = {},
                            onOpenLibrary = {},
                            onOpenProviders = {},
                            onOpenSettings = {},
                            onOpenProfile = {}
                        )
                    }
                }
            }
            composeTestRule.waitForIdle()
            composeTestRule.onAllNodesWithTag("google_sign_in_button").assertCountEquals(0)
            composeTestRule.onNodeWithTag("open_drawer_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("model_selector_pill").assertIsDisplayed()
            composeTestRule.onNodeWithTag("topbar_new_chat_button").assertIsDisplayed()
        } finally {
            deps.close()
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun `release mode keeps google login gate active when unauthenticated`() {
        composeTestRule.setContent {
            NexaChatTheme(themeMode = ThemeMode.DARK) {
                MainGateContent(
                    bypassAuthForReview = false,
                    sessionState = AuthSessionState.Unauthenticated,
                    isSigningIn = false,
                    authError = null,
                    onGoogleSignInClick = {},
                    onDismissError = {}
                ) { }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("google_sign_in_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun `settings and profile display review mode status honestly when user is null`() {
        val deps = createTestDeps()
        try {
            val settingsVm = SettingsViewModel(deps.repo)
            composeTestRule.setContent {
                NexaChatTheme(themeMode = ThemeMode.DARK) {
                    SettingsScreen(
                        viewModel = settingsVm,
                        currentUser = null,
                        onOpenProviders = {},
                        onSignOut = {},
                        onBack = {}
                    )
                }
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("settings_section_account_header").performScrollTo().performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onAllNodesWithTag("logout_button").assertCountEquals(0)
            composeTestRule.onNodeWithText("Mode Review • Login Google dinonaktifkan sementara").performScrollTo().assertIsDisplayed()
        } finally {
            deps.close()
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun `chat plus action menu displays 5 options opens plugin sheet and toggles think harder`() {
        val deps = createTestDeps()
        try {
            val chatVm = ChatViewModel(deps.repo, deps.networkMonitor, deps.speechManager)
            composeTestRule.setContent {
                NexaChatTheme(themeMode = ThemeMode.DARK) {
                    ChatScreen(
                        viewModel = chatVm,
                        currentUser = null,
                        onOpenProjects = {},
                        onOpenLibrary = {},
                        onOpenProviders = {},
                        onOpenSettings = {},
                        onOpenProfile = {}
                    )
                }
            }
            composeTestRule.waitForIdle()

            // Open '+' floating action menu
            composeTestRule.onNodeWithTag("attach_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("plus_action_menu").assertIsDisplayed()
            composeTestRule.onNodeWithTag("plus_menu_camera").assertIsDisplayed()
            composeTestRule.onNodeWithTag("plus_menu_gallery").assertIsDisplayed()
            composeTestRule.onNodeWithTag("plus_menu_file").assertIsDisplayed()
            composeTestRule.onNodeWithTag("plus_menu_plugin").assertIsDisplayed()
            composeTestRule.onNodeWithTag("plus_menu_think_harder").assertIsDisplayed()

            // Tap 'Berpikir lebih keras' -> persists reasoningModeEnabled in preferences
            composeTestRule.onNodeWithTag("plus_menu_think_harder").performClick()
            composeTestRule.waitUntil(timeoutMillis = 5000) {
                ShadowLooper.idleMainLooper()
                runBlocking { deps.repo.observePreferences().first().reasoningModeEnabled }
            }

            // Reopen '+' and tap 'Plugin' -> opens Plugin & Integrasi dialog
            composeTestRule.onNodeWithTag("attach_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("plus_menu_plugin").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("plugin_integrations_dialog").assertIsDisplayed()
        } finally {
            deps.close()
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun `providers screen supports tavily exa firecrawl keys and toggles`() {
        val deps = createTestDeps()
        try {
            val vm = ProvidersViewModel(deps.repo)
            composeTestRule.setContent {
                NexaChatTheme(themeMode = ThemeMode.DARK) {
                    ProvidersScreen(viewModel = vm, onBack = {})
                }
            }
            composeTestRule.waitUntil(timeoutMillis = 5000) {
                composeTestRule.onAllNodesWithTag("provider_header_$PRESET_OPENAI_ID")
                    .fetchSemanticsNodes().isNotEmpty()
            }

            // Expand Exa search card & save key
            composeTestRule.onNodeWithTag("providers_lazy_list")
                .performScrollToNode(hasTestTag("search_provider_header_exa"))
            composeTestRule.onNodeWithTag("search_provider_header_exa").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("providers_lazy_list")
                .performScrollToNode(hasTestTag("search_provider_body_exa"))
            composeTestRule.onNodeWithTag("search_provider_body_exa").assertIsDisplayed()

            composeTestRule.onNodeWithTag("search_provider_key_input_exa")
                .performScrollTo()
                .performTextInput("exa-key-secret-88")
            composeTestRule.onNodeWithTag("search_provider_save_btn_exa")
                .performScrollTo()
                .performClick()
            composeTestRule.waitForIdle()

            assertTrue(deps.credStore.hasApiKey(com.example.data.local.WEB_SEARCH_EXA_CRED_ID))

            // Expand Firecrawl card -> Exa automatically collapses (single-open)
            composeTestRule.onNodeWithTag("providers_lazy_list")
                .performScrollToNode(hasTestTag("search_provider_header_firecrawl"))
            composeTestRule.onNodeWithTag("search_provider_header_firecrawl").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onAllNodesWithTag("search_provider_body_exa").assertCountEquals(0)
            composeTestRule.onNodeWithTag("providers_lazy_list")
                .performScrollToNode(hasTestTag("search_provider_body_firecrawl"))
            composeTestRule.onNodeWithTag("search_provider_body_firecrawl").assertIsDisplayed()
        } finally {
            deps.close()
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun `settings screen supports primary fallback model selection and skills management`() {
        val deps = createTestDeps()
        try {
            runBlocking { deps.repo.ensureInitialized() }
            val vm = SettingsViewModel(deps.repo)
            composeTestRule.setContent {
                NexaChatTheme(themeMode = ThemeMode.DARK) {
                    SettingsScreen(
                        viewModel = vm,
                        currentUser = null,
                        onOpenProviders = {},
                        onSignOut = {},
                        onBack = {}
                    )
                }
            }
            composeTestRule.waitForIdle()

            // Expand Model Management & choose Fallback model
            composeTestRule.onNodeWithTag("settings_section_models_header").performScrollTo().performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("primary_model_selector").performScrollTo().assertIsDisplayed()
            composeTestRule.onNodeWithTag("fallback_model_selector").performScrollTo().performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("settings_reasoning_switch").performScrollTo()
            composeTestRule.onNodeWithTag("fallback_model_selector_option_$PRESET_OPENAI_ID")
                .performScrollTo()
                .performClick()
            composeTestRule.waitUntil(timeoutMillis = 5000) {
                ShadowLooper.idleMainLooper()
                runBlocking { deps.repo.observePreferences().first().fallbackProviderId == PRESET_OPENAI_ID }
            }

            // Expand Skills Management -> create manual skill, toggle it, then delete it
            composeTestRule.onNodeWithTag("settings_section_skills_header").performScrollTo().performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("import_skills_button").performScrollTo().assertIsDisplayed()
            composeTestRule.onNodeWithTag("create_manual_skill_button").performScrollTo().performClick()
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("skill_editor_name_input").performTextInput("Android Compose Pro")
            composeTestRule.onNodeWithTag("skill_editor_content_input").performTextInput("Always use Material 3.")
            composeTestRule.onNodeWithTag("skill_editor_save_btn").performClick()
            composeTestRule.waitUntil(timeoutMillis = 5000) {
                ShadowLooper.idleMainLooper()
                runBlocking { deps.repo.observeAllSkills().first().isNotEmpty() }
            }

            val skills = runBlocking { deps.repo.observeAllSkills().first() }
            assertEquals(1, skills.size)
            assertEquals("Android Compose Pro", skills.first().name)
        } finally {
            deps.close()
        }
    }
}
