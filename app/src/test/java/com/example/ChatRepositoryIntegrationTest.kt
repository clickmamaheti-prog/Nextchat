package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.AiProviderRouter
import com.example.data.ai.AnthropicMessagesProvider
import com.example.data.ai.DirectGeminiRestProvider
import com.example.data.ai.FirebaseGeminiProvider
import com.example.data.ai.OpenAiCompatibleProvider
import com.example.data.ai.WebSearchConfig
import com.example.data.ai.WebSearchProviderType
import com.example.data.ai.WebSearchService
import com.example.data.local.BUILTIN_GEMINI_FLASH_ID
import com.example.data.local.CompatibleProtocol
import com.example.data.local.MessageStatus
import com.example.data.local.ModelConfigEntity
import com.example.data.local.NexaDatabase
import com.example.data.local.SkillEntity
import com.example.data.local.PRESET_ANTHROPIC_ID
import com.example.data.local.PRESET_DEEPSEEK_ID
import com.example.data.local.PRESET_MINIMAX_ID
import com.example.data.local.PRESET_OPENAI_ID
import com.example.data.local.PRESET_OPENROUTER_ID
import com.example.data.local.PRESET_QWEN_ID
import com.example.data.local.ProviderType
import com.example.data.repository.ChatRepository
import com.example.data.security.InMemoryCredentialStore
import com.example.data.util.MediaAttachmentProcessor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChatRepositoryIntegrationTest {

    private lateinit var db: NexaDatabase
    private lateinit var credStore: InMemoryCredentialStore
    private lateinit var repo: ChatRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, NexaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        credStore = InMemoryCredentialStore()
        val media = MediaAttachmentProcessor(context)
        val router = AiProviderRouter(
            firebaseGeminiProvider = FirebaseGeminiProvider(media),
            openAiCompatibleProvider = OpenAiCompatibleProvider(media),
            anthropicMessagesProvider = AnthropicMessagesProvider(media),
            directGeminiRestProvider = DirectGeminiRestProvider(media),
            webSearchService = WebSearchService(),
            credentialStore = credStore
        )
        repo = ChatRepository(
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
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `ensureInitialized seeds all built-in providers including Anthropic OpenRouter Qwen MiniMax`() = runTest {
        repo.ensureInitialized()
        val models = repo.observeAllModels().first()
        val ids = models.map { it.id }.toSet()

        assertTrue(ids.contains(BUILTIN_GEMINI_FLASH_ID))
        assertTrue(ids.contains(PRESET_OPENAI_ID))
        assertTrue(ids.contains(PRESET_ANTHROPIC_ID))
        assertTrue(ids.contains(PRESET_DEEPSEEK_ID))
        assertTrue(ids.contains(PRESET_OPENROUTER_ID))
        assertTrue(ids.contains(PRESET_QWEN_ID))
        assertTrue(ids.contains(PRESET_MINIMAX_ID))

        val anthropic = models.first { it.id == PRESET_ANTHROPIC_ID }
        assertEquals(CompatibleProtocol.ANTHROPIC_MESSAGES, anthropic.resolvedProtocol())
        assertFalse(repo.router.isProviderConfigured(anthropic))

        credStore.saveApiKey(PRESET_ANTHROPIC_ID, "sk-ant-test-key-123")
        assertTrue(repo.router.isProviderConfigured(anthropic))
    }

    @Test
    fun `custom provider saves protocol and supports fetch and config lookup`() = runTest {
        repo.ensureInitialized()
        val custom = ModelConfigEntity(
            id = "custom_responses_1",
            providerType = ProviderType.OPENAI_COMPATIBLE.name,
            displayName = "OpenAI Responses Custom",
            baseUrl = "https://api.openai.com/v1",
            modelId = "gpt-4.1",
            protocol = CompatibleProtocol.OPENAI_RESPONSES.name,
            isActive = false,
            isBuiltIn = false,
            createdAt = System.currentTimeMillis()
        )
        repo.saveModelConfig(custom, "sk-custom-responses-key")
        val loaded = repo.observeAllModels().first().first { it.id == "custom_responses_1" }
        assertEquals(CompatibleProtocol.OPENAI_RESPONSES, loaded.resolvedProtocol())
        assertTrue(repo.router.isProviderConfigured(loaded))
    }

    @Test
    fun `streaming progress updates single message without duplication and supports regenerate`() = runTest {
        repo.ensureInitialized()
        val model = repo.getActiveModelOrDefault()

        val turn = repo.prepareNewTurn(
            conversationId = null,
            userText = "Jelaskan Kotlin Coroutines",
            attachments = emptyList(),
            model = model
        )
        val convoId = turn.conversation.id
        val assistantId = turn.assistantMessage.id

        repo.persistAssistantProgress(
            conversationId = convoId,
            messageId = assistantId,
            content = "Coroutines adalah ",
            status = MessageStatus.STREAMING,
            generatedImagePath = null,
            sources = emptyList(),
            errorMessage = null
        )
        repo.persistAssistantProgress(
            conversationId = convoId,
            messageId = assistantId,
            content = "Coroutines adalah konkurensi ringan di Kotlin.",
            status = MessageStatus.COMPLETED,
            generatedImagePath = null,
            sources = emptyList(),
            errorMessage = null
        )

        val msgsAfterStream = db.messageDao().getAllMessagesForConversation(convoId)
        assertEquals(2, msgsAfterStream.size)
        assertEquals("Coroutines adalah konkurensi ringan di Kotlin.", msgsAfterStream[1].content)
        assertEquals(MessageStatus.COMPLETED.name, msgsAfterStream[1].status)

        val regen = repo.prepareRegenerateTurn(convoId, assistantId, model)!!
        assertEquals(assistantId, regen.assistantMessage.id)
        assertEquals(1, regen.history.size.let { 1 })
        val msgsDuringRegen = db.messageDao().getAllMessagesForConversation(convoId)
        assertEquals(2, msgsDuringRegen.size)
        assertEquals(MessageStatus.STREAMING.name, msgsDuringRegen[1].status)
    }

    @Test
    fun `conversation search pagination rename pin and delete work properly`() = runTest {
        repo.ensureInitialized()
        val model = repo.getActiveModelOrDefault()
        val c1 = repo.createNewConversation("Belajar Jetpack Compose", model)
        val c2 = repo.createNewConversation("Resep Nasi Goreng", model)
        val c3 = repo.createNewConversation("Arsitektur Room Database", model)

        repo.setConversationPinned(c2.id, true)
        repo.renameConversation(c1.id, "Compose Lanjutan")

        val pageLimitTwo = repo.observeConversations("", 2).first()
        assertEquals(2, pageLimitTwo.size)
        assertEquals(c2.id, pageLimitTwo[0].id)

        val filtered = repo.observeConversations("Compose", 20).first()
        assertEquals(1, filtered.size)
        assertEquals("Compose Lanjutan", filtered[0].title)

        repo.deleteConversation(c3.id)
        assertEquals(2, repo.observeTotalConversationCount().first())
    }

    @Test
    fun `migration 1 to 2 adds protocol column and preserves rows`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_${System.nanoTime()}.db"
        val callback = object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(1) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS model_configurations (
                        id TEXT NOT NULL PRIMARY KEY,
                        providerType TEXT NOT NULL,
                        displayName TEXT NOT NULL,
                        baseUrl TEXT NOT NULL,
                        modelId TEXT NOT NULL,
                        supportsVision INTEGER NOT NULL,
                        supportsStreaming INTEGER NOT NULL,
                        supportsImageGen INTEGER NOT NULL,
                        supportsWebSearch INTEGER NOT NULL,
                        isActive INTEGER NOT NULL,
                        isBuiltIn INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS user_preferences (
                        id INTEGER NOT NULL PRIMARY KEY,
                        themeMode TEXT NOT NULL,
                        defaultSystemPrompt TEXT NOT NULL,
                        temperature REAL NOT NULL,
                        streamingEnabled INTEGER NOT NULL,
                        ttsAutoSpeak INTEGER NOT NULL,
                        ttsSpeechRate REAL NOT NULL,
                        webSearchEnabled INTEGER NOT NULL,
                        onboardingCompleted INTEGER NOT NULL,
                        activeProviderId TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "INSERT INTO model_configurations VALUES ('preset_openai','OPENAI_COMPATIBLE','OpenAI','https://api.openai.com/v1','gpt-4o-mini',1,1,1,1,0,1,100)"
                )
                db.execSQL(
                    "INSERT INTO user_preferences VALUES (1,'SYSTEM','sys',0.7,1,0,1.0,0,1,'preset_openai')"
                )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
        }

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(callback)
                .build()
        )
        val sqliteDb = helper.writableDatabase
        NexaDatabase.MIGRATION_1_2.migrate(sqliteDb)

        sqliteDb.query("SELECT protocol FROM model_configurations WHERE id = 'preset_openai'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("OPENAI_CHAT_COMPLETIONS", c.getString(0))
        }
        sqliteDb.query("SELECT themeMode FROM user_preferences WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("DARK", c.getString(0))
        }
        sqliteDb.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `migration 2 to 3 adds fallback reasoning multi search columns and skills table`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_2_3_test_${System.nanoTime()}.db"
        val callback = object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(2) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS user_preferences (
                        id INTEGER NOT NULL PRIMARY KEY,
                        themeMode TEXT NOT NULL,
                        defaultSystemPrompt TEXT NOT NULL,
                        temperature REAL NOT NULL,
                        streamingEnabled INTEGER NOT NULL,
                        ttsAutoSpeak INTEGER NOT NULL,
                        ttsSpeechRate REAL NOT NULL,
                        webSearchEnabled INTEGER NOT NULL,
                        onboardingCompleted INTEGER NOT NULL,
                        activeProviderId TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "INSERT INTO user_preferences VALUES (1,'DARK','sys',0.7,1,0,1.0,1,1,'builtin_gemini_flash')"
                )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
        }

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(callback)
                .build()
        )
        val sqliteDb = helper.writableDatabase
        NexaDatabase.MIGRATION_2_3.migrate(sqliteDb)

        sqliteDb.query("SELECT tavilyEnabled, exaEnabled, firecrawlEnabled, reasoningModeEnabled, maxTokens FROM user_preferences WHERE id = 1")
            .use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1, c.getInt(0))
                assertEquals(1, c.getInt(1))
                assertEquals(1, c.getInt(2))
                assertEquals(0, c.getInt(3))
                assertEquals(4096, c.getInt(4))
            }

        sqliteDb.execSQL(
            "INSERT INTO skills VALUES ('s1','Kotlin Expert','Panduan Kotlin','kotlin.md','MD','Always use Flow',1,100,100)"
        )
        sqliteDb.query("SELECT name, isEnabled FROM skills WHERE id = 's1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Kotlin Expert", c.getString(0))
            assertEquals(1, c.getInt(1))
        }
        sqliteDb.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `web search service routes tasks to tavily exa firecrawl and respects subset toggles`() {
        val searchService = WebSearchService()
        val allConfigured = WebSearchConfig(
            tavilyApiKey = "tvly-123",
            tavilyEnabled = true,
            exaApiKey = "exa-123",
            exaEnabled = true,
            firecrawlApiKey = "fc-123",
            firecrawlEnabled = true
        )

        val urlOrder = searchService.selectProviderOrder("Tolong scrape isi https://kotlinlang.org/docs", allConfigured)
        assertEquals(WebSearchProviderType.FIRECRAWL, urlOrder.first())

        val researchOrder = searchService.selectProviderOrder("Riset jurnal paper tentang transformer architecture", allConfigured)
        assertEquals(WebSearchProviderType.EXA, researchOrder.first())

        val generalOrder = searchService.selectProviderOrder("Cuaca Jakarta hari ini", allConfigured)
        assertEquals(WebSearchProviderType.TAVILY, generalOrder.first())

        val onlyExa = allConfigured.copy(tavilyEnabled = false, firecrawlEnabled = false)
        assertEquals(listOf(WebSearchProviderType.EXA), searchService.selectProviderOrder("Cuaca Jakarta", onlyExa))
    }

    @Test
    fun `buildAiRequest injects only enabled skills plus reasoning and fallback model`() = runTest {
        repo.ensureInitialized()
        repo.setFallbackModel(PRESET_OPENAI_ID)
        repo.setReasoningModeEnabled(true)

        repo.saveImportedSkills(
            listOf(
                SkillEntity(
                    id = "skill_active",
                    name = "Clean Code",
                    description = "Modular architecture",
                    sourceFileName = "clean.md",
                    format = "MD",
                    content = "Selalu pisahkan repository dan UI.",
                    isEnabled = true
                ),
                SkillEntity(
                    id = "skill_disabled",
                    name = "Legacy Skill",
                    description = "Should not appear",
                    sourceFileName = "legacy.txt",
                    format = "TXT",
                    content = "SECRET_DISABLED_CONTENT",
                    isEnabled = false
                )
            )
        )

        val model = repo.getActiveModelOrDefault()
        val turn = repo.prepareNewTurn(null, "Buat arsitektur app", emptyList(), model)
        val req = repo.buildAiRequest(turn, model, imageGenerationMode = false)

        assertTrue(req.systemPrompt.contains("Clean Code"))
        assertTrue(req.systemPrompt.contains("Selalu pisahkan repository dan UI."))
        assertFalse(req.systemPrompt.contains("SECRET_DISABLED_CONTENT"))
        assertTrue(req.systemPrompt.contains("Deep Reasoning Mode Enabled"))
        assertTrue(req.reasoningMode)
        assertEquals(PRESET_OPENAI_ID, req.fallbackModelConfig?.id)
    }
}
