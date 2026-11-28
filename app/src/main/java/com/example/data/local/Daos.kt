package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ConversationDao {
    @Query(
        """
        SELECT * FROM conversations
        WHERE (:query = '' OR title LIKE '%' || :query || '%' OR lastMessagePreview LIKE '%' || :query || '%')
        ORDER BY isPinned DESC, updatedAt DESC
        LIMIT :limit
        """
    )
    fun observeConversations(query: String, limit: Int): Flow<List<ConversationEntity>>

    @Query("SELECT COUNT(*) FROM conversations")
    fun observeConversationCount(): Flow<Int>

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    fun observeConversation(id: String): Flow<ConversationEntity?>

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    suspend fun getConversationById(id: String): ConversationEntity?

    @Upsert
    suspend fun upsertConversation(conversation: ConversationEntity)

    @Query("UPDATE conversations SET title = :title, updatedAt = :updatedAt WHERE id = :id")
    suspend fun renameConversation(id: String, title: String, updatedAt: Long)

    @Query("UPDATE conversations SET isPinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean)

    @Query("UPDATE conversations SET activeProviderId = :providerId, activeModelId = :modelId WHERE id = :id")
    suspend fun updateConversationModel(id: String, providerId: String, modelId: String)

    @Query("UPDATE conversations SET systemPromptOverride = :prompt WHERE id = :id")
    suspend fun updateSystemPromptOverride(id: String, prompt: String?)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteConversationById(id: String)

    @Query("DELETE FROM conversations")
    suspend fun deleteAllConversations()
}

@Dao
interface MessageDao {
    @Query(
        """
        SELECT * FROM (
            SELECT * FROM messages
            WHERE conversationId = :conversationId
            ORDER BY createdAt DESC
            LIMIT :limit
        ) ORDER BY createdAt ASC
        """
    )
    fun observeLatestMessages(conversationId: String, limit: Int): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC")
    suspend fun getAllMessagesForConversation(conversationId: String): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE id = :messageId LIMIT 1")
    suspend fun getMessageById(messageId: String): MessageEntity?

    @Query("SELECT COUNT(*) FROM messages WHERE conversationId = :conversationId")
    fun observeMessageCount(conversationId: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM messages")
    fun observeTotalMessageCount(): Flow<Int>

    @Query(
        """
        SELECT * FROM messages
        WHERE generatedImagePath IS NOT NULL OR (attachmentsJson != '[]' AND attachmentsJson != '')
        ORDER BY createdAt DESC
        LIMIT 100
        """
    )
    fun observeMediaMessages(): Flow<List<MessageEntity>>

    @Upsert
    suspend fun upsertMessage(message: MessageEntity)

    @Query(
        """
        UPDATE messages
        SET content = :content,
            status = :status,
            generatedImagePath = :generatedImagePath,
            webSearchUsed = :webSearchUsed,
            webSourcesJson = :webSourcesJson,
            errorMessage = :errorMessage,
            tokenEstimate = :tokenEstimate
        WHERE id = :messageId
        """
    )
    suspend fun updateMessageProgress(
        messageId: String,
        content: String,
        status: String,
        generatedImagePath: String?,
        webSearchUsed: Boolean,
        webSourcesJson: String,
        errorMessage: String?,
        tokenEstimate: Int
    )

    @Query("DELETE FROM messages WHERE id = :messageId")
    suspend fun deleteMessageById(messageId: String)

    @Query("DELETE FROM messages WHERE conversationId = :conversationId AND createdAt > :afterTimestamp")
    suspend fun deleteMessagesAfter(conversationId: String, afterTimestamp: Long)
}

@Dao
interface ModelConfigDao {
    @Query("SELECT * FROM model_configurations ORDER BY isBuiltIn DESC, createdAt ASC")
    fun observeAllModels(): Flow<List<ModelConfigEntity>>

    @Query("SELECT * FROM model_configurations ORDER BY isBuiltIn DESC, createdAt ASC")
    suspend fun getAllModelsOnce(): List<ModelConfigEntity>

    @Query("SELECT * FROM model_configurations WHERE isActive = 1 LIMIT 1")
    fun observeActiveModel(): Flow<ModelConfigEntity?>

    @Query("SELECT * FROM model_configurations WHERE id = :id LIMIT 1")
    suspend fun getModelById(id: String): ModelConfigEntity?

    @Upsert
    suspend fun upsertModel(model: ModelConfigEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(models: List<ModelConfigEntity>)

    @Query("UPDATE model_configurations SET isActive = (id = :activeId)")
    suspend fun setActiveModel(activeId: String)

    @Query("DELETE FROM model_configurations WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomModel(id: String)
}

@Dao
interface UserPreferenceDao {
    @Query("SELECT * FROM user_preferences WHERE id = 1 LIMIT 1")
    fun observePreferences(): Flow<UserPreferenceEntity?>

    @Query("SELECT * FROM user_preferences WHERE id = 1 LIMIT 1")
    suspend fun getPreferencesOnce(): UserPreferenceEntity?

    @Upsert
    suspend fun upsertPreferences(preferences: UserPreferenceEntity)

    @Query("UPDATE user_preferences SET themeMode = :themeMode WHERE id = 1")
    suspend fun updateThemeMode(themeMode: String)

    @Query("UPDATE user_preferences SET onboardingCompleted = :completed WHERE id = 1")
    suspend fun updateOnboardingCompleted(completed: Boolean)

    @Query("UPDATE user_preferences SET webSearchEnabled = :enabled WHERE id = 1")
    suspend fun updateWebSearchEnabled(enabled: Boolean)

    @Query("UPDATE user_preferences SET activeProviderId = :providerId WHERE id = 1")
    suspend fun updateActiveProviderId(providerId: String)

    @Query("UPDATE user_preferences SET fallbackProviderId = :providerId WHERE id = 1")
    suspend fun updateFallbackProviderId(providerId: String?)

    @Query("UPDATE user_preferences SET reasoningModeEnabled = :enabled WHERE id = 1")
    suspend fun updateReasoningModeEnabled(enabled: Boolean)

    @Query("UPDATE user_preferences SET tavilyEnabled = :enabled WHERE id = 1")
    suspend fun updateTavilyEnabled(enabled: Boolean)

    @Query("UPDATE user_preferences SET exaEnabled = :enabled WHERE id = 1")
    suspend fun updateExaEnabled(enabled: Boolean)

    @Query("UPDATE user_preferences SET firecrawlEnabled = :enabled WHERE id = 1")
    suspend fun updateFirecrawlEnabled(enabled: Boolean)

    @Transaction
    suspend fun ensureInitialized(defaultPref: UserPreferenceEntity = UserPreferenceEntity()) {
        if (getPreferencesOnce() == null) {
            upsertPreferences(defaultPref)
        }
    }

    @Transaction
    suspend fun setFallbackProviderIdSafely(providerId: String?) {
        ensureInitialized()
        updateFallbackProviderId(providerId)
    }

    @Transaction
    suspend fun setReasoningModeEnabledSafely(enabled: Boolean) {
        ensureInitialized()
        updateReasoningModeEnabled(enabled)
    }

    @Transaction
    suspend fun setWebSearchEnabledSafely(enabled: Boolean) {
        ensureInitialized()
        updateWebSearchEnabled(enabled)
    }

    @Transaction
    suspend fun setThemeModeSafely(themeMode: String) {
        ensureInitialized()
        updateThemeMode(themeMode)
    }
}

@Dao
interface ChatMetadataDao {
    @Query("SELECT * FROM chat_metadata WHERE conversationId = :conversationId LIMIT 1")
    fun observeMetadata(conversationId: String): Flow<ChatMetadataEntity?>

    @Query("SELECT * FROM chat_metadata WHERE conversationId = :conversationId LIMIT 1")
    suspend fun getMetadataOnce(conversationId: String): ChatMetadataEntity?

    @Query("SELECT COALESCE(SUM(totalTokensEstimated), 0) FROM chat_metadata")
    fun observeTotalTokensEstimated(): Flow<Int>

    @Upsert
    suspend fun upsertMetadata(metadata: ChatMetadataEntity)
}

@Dao
interface SkillDao {
    @Query("SELECT * FROM skills ORDER BY updatedAt DESC")
    fun observeAllSkills(): Flow<List<SkillEntity>>

    @Query("SELECT * FROM skills ORDER BY updatedAt DESC")
    suspend fun getAllSkillsOnce(): List<SkillEntity>

    @Query("SELECT * FROM skills WHERE isEnabled = 1 ORDER BY updatedAt DESC")
    suspend fun getEnabledSkillsOnce(): List<SkillEntity>

    @Upsert
    suspend fun upsertSkill(skill: SkillEntity)

    @Upsert
    suspend fun upsertSkills(skills: List<SkillEntity>)

    @Query("UPDATE skills SET isEnabled = :enabled, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setSkillEnabled(id: String, enabled: Boolean, updatedAt: Long)

    @Query("DELETE FROM skills WHERE id = :id")
    suspend fun deleteSkillById(id: String)
}
