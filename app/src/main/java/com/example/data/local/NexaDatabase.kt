package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ConversationEntity::class,
        MessageEntity::class,
        ModelConfigEntity::class,
        UserPreferenceEntity::class,
        ChatMetadataEntity::class,
        SkillEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class NexaDatabase : RoomDatabase() {
    abstract fun conversationDao(): ConversationDao
    abstract fun messageDao(): MessageDao
    abstract fun modelConfigDao(): ModelConfigDao
    abstract fun userPreferenceDao(): UserPreferenceDao
    abstract fun chatMetadataDao(): ChatMetadataDao
    abstract fun skillDao(): SkillDao

    companion object {
        @Volatile
        private var INSTANCE: NexaDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE model_configurations ADD COLUMN protocol TEXT NOT NULL DEFAULT 'OPENAI_CHAT_COMPLETIONS'"
                )
                db.execSQL(
                    "UPDATE model_configurations SET protocol = 'FIREBASE_AI_LOGIC' WHERE providerType = 'FIREBASE_GEMINI'"
                )
                db.execSQL(
                    "UPDATE model_configurations SET protocol = 'GEMINI_API' WHERE providerType = 'GEMINI_API'"
                )
                db.execSQL(
                    "UPDATE user_preferences SET themeMode = 'DARK' WHERE themeMode = 'SYSTEM'"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE user_preferences ADD COLUMN fallbackProviderId TEXT")
                db.execSQL("ALTER TABLE user_preferences ADD COLUMN reasoningModeEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE user_preferences ADD COLUMN maxTokens INTEGER NOT NULL DEFAULT 4096")
                db.execSQL("ALTER TABLE user_preferences ADD COLUMN tavilyEnabled INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE user_preferences ADD COLUMN exaEnabled INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE user_preferences ADD COLUMN firecrawlEnabled INTEGER NOT NULL DEFAULT 1")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS skills (
                        id TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        description TEXT NOT NULL,
                        sourceFileName TEXT NOT NULL,
                        format TEXT NOT NULL,
                        content TEXT NOT NULL,
                        isEnabled INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): NexaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NexaDatabase::class.java,
                    "nexachat.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }

        fun defaultModelConfigs(now: Long = System.currentTimeMillis()): List<ModelConfigEntity> = listOf(
            ModelConfigEntity(
                id = BUILTIN_GEMINI_FLASH_ID,
                providerType = ProviderType.FIREBASE_GEMINI.name,
                displayName = "Gemini 3.8 Flash",
                baseUrl = "firebase://ai-logic",
                modelId = "gemini-3.8-flash",
                protocol = CompatibleProtocol.FIREBASE_AI_LOGIC.name,
                supportsVision = true,
                supportsStreaming = true,
                supportsImageGen = false,
                supportsWebSearch = true,
                isActive = true,
                isBuiltIn = true,
                createdAt = now
            ),
            ModelConfigEntity(
                id = BUILTIN_GEMINI_ARGON_ID,
                providerType = ProviderType.FIREBASE_GEMINI.name,
                displayName = "Gemini 4 Argon",
                baseUrl = "firebase://ai-logic",
                modelId = "gemini-4-argon",
                protocol = CompatibleProtocol.FIREBASE_AI_LOGIC.name,
                supportsVision = true,
                supportsStreaming = true,
                supportsImageGen = false,
                supportsWebSearch = true,
                isActive = false,
                isBuiltIn = true,
                createdAt = now + 1
            ),
            ModelConfigEntity(
                id = BUILTIN_GEMINI_LITE_ID,
                providerType = ProviderType.FIREBASE_GEMINI.name,
                displayName = "Gemini 3.5 Flash-Lite",
                baseUrl = "firebase://ai-logic",
                modelId = "gemini-3.5-flash-lite",
                protocol = CompatibleProtocol.FIREBASE_AI_LOGIC.name,
                supportsVision = true,
                supportsStreaming = true,
                supportsImageGen = false,
                supportsWebSearch = true,
                isActive = false,
                isBuiltIn = true,
                createdAt = now + 2
            ),
            ModelConfigEntity(
                id = BUILTIN_GEMINI_IMAGE_ID,
                providerType = ProviderType.FIREBASE_GEMINI.name,
                displayName = "Nano Banana 2.1 (Image)",
                baseUrl = "firebase://ai-logic",
                modelId = "gemini-nano-banana-2.1",
                protocol = CompatibleProtocol.FIREBASE_AI_LOGIC.name,
                supportsVision = true,
                supportsStreaming = false,
                supportsImageGen = true,
                supportsWebSearch = false,
                isActive = false,
                isBuiltIn = true,
                createdAt = now + 3
            ),
            ModelConfigEntity(
                id = PRESET_OPENAI_ID,
                providerType = ProviderType.OPENAI.name,
                displayName = "OpenAI",
                baseUrl = "https://api.openai.com/v1",
                modelId = "gpt-4o-mini",
                protocol = CompatibleProtocol.OPENAI_CHAT_COMPLETIONS.name,
                supportsVision = true,
                supportsStreaming = true,
                supportsImageGen = true,
                supportsWebSearch = true,
                isActive = false,
                isBuiltIn = true,
                createdAt = now + 4
            ),
            ModelConfigEntity(
                id = PRESET_ANTHROPIC_ID,
                providerType = ProviderType.ANTHROPIC.name,
                displayName = "Anthropic",
                baseUrl = "https://api.anthropic.com/v1",
                modelId = "claude-sonnet-4-5",
                protocol = CompatibleProtocol.ANTHROPIC_MESSAGES.name,
                supportsVision = true,
                supportsStreaming = true,
                supportsImageGen = false,
                supportsWebSearch = true,
                isActive = false,
                isBuiltIn = true,
                createdAt = now + 5
            ),
            ModelConfigEntity(
                id = PRESET_GEMINI_KEY_ID,
                providerType = ProviderType.GEMINI_API.name,
                displayName = "Gemini API",
                baseUrl = "https://generativelanguage.googleapis.com",
                modelId = "gemini-2.5-flash",
                protocol = CompatibleProtocol.GEMINI_API.name,
                supportsVision = true,
                supportsStreaming = true,
                supportsImageGen = false,
                supportsWebSearch = true,
                isActive = false,
                isBuiltIn = true,
                createdAt = now + 6
            ),
            ModelConfigEntity(
                id = PRESET_DEEPSEEK_ID,
                providerType = ProviderType.DEEPSEEK.name,
                displayName = "DeepSeek",
                baseUrl = "https://api.deepseek.com",
                modelId = "deepseek-chat",
                protocol = CompatibleProtocol.OPENAI_CHAT_COMPLETIONS.name,
                supportsVision = false,
                supportsStreaming = true,
                supportsImageGen = false,
                supportsWebSearch = true,
                isActive = false,
                isBuiltIn = true,
                createdAt = now + 7
            ),
            ModelConfigEntity(
                id = PRESET_OPENROUTER_ID,
                providerType = ProviderType.OPENROUTER.name,
                displayName = "OpenRouter",
                baseUrl = "https://openrouter.ai/api/v1",
                modelId = "openai/gpt-4o-mini",
                protocol = CompatibleProtocol.OPENAI_CHAT_COMPLETIONS.name,
                supportsVision = true,
                supportsStreaming = true,
                supportsImageGen = false,
                supportsWebSearch = true,
                isActive = false,
                isBuiltIn = true,
                createdAt = now + 8
            ),
            ModelConfigEntity(
                id = PRESET_QWEN_ID,
                providerType = ProviderType.QWEN.name,
                displayName = "Qwen",
                baseUrl = "https://dashscope-intl.aliyuncs.com/compatible-mode/v1",
                modelId = "qwen-plus",
                protocol = CompatibleProtocol.OPENAI_CHAT_COMPLETIONS.name,
                supportsVision = true,
                supportsStreaming = true,
                supportsImageGen = false,
                supportsWebSearch = true,
                isActive = false,
                isBuiltIn = true,
                createdAt = now + 9
            ),
            ModelConfigEntity(
                id = PRESET_MINIMAX_ID,
                providerType = ProviderType.MINIMAX.name,
                displayName = "MiniMax",
                baseUrl = "https://api.minimax.io/v1",
                modelId = "MiniMax-M1",
                protocol = CompatibleProtocol.OPENAI_CHAT_COMPLETIONS.name,
                supportsVision = false,
                supportsStreaming = true,
                supportsImageGen = false,
                supportsWebSearch = true,
                isActive = false,
                isBuiltIn = true,
                createdAt = now + 10
            )
        )
    }
}
