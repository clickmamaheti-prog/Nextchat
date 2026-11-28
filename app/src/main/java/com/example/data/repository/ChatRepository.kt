package com.example.data.repository

import android.graphics.Bitmap
import com.example.data.ai.AiChatRequest
import com.example.data.ai.AiHistoryTurn
import com.example.data.ai.AiProviderRouter
import com.example.data.ai.AiStreamEvent
import com.example.data.ai.WebSearchProviderType
import com.example.data.local.AttachmentRef
import com.example.data.local.BUILTIN_GEMINI_FLASH_ID
import com.example.data.local.ChatMetadataDao
import com.example.data.local.ChatMetadataEntity
import com.example.data.local.ConversationDao
import com.example.data.local.ConversationEntity
import com.example.data.local.DEFAULT_SYSTEM_PROMPT
import com.example.data.local.EntityJsonCodec
import com.example.data.local.MessageDao
import com.example.data.local.MessageEntity
import com.example.data.local.MessageRole
import com.example.data.local.MessageStatus
import com.example.data.local.ModelConfigDao
import com.example.data.local.ModelConfigEntity
import com.example.data.local.NexaDatabase
import com.example.data.local.SkillDao
import com.example.data.local.SkillEntity
import com.example.data.local.ThemeMode
import com.example.data.local.UserPreferenceDao
import com.example.data.local.UserPreferenceEntity
import com.example.data.local.WebSourceRef
import com.example.data.security.CredentialStore
import com.example.data.util.MediaAttachmentProcessor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class ChatRepository(
    private val conversationDao: ConversationDao,
    private val messageDao: MessageDao,
    private val modelConfigDao: ModelConfigDao,
    private val userPreferenceDao: UserPreferenceDao,
    private val chatMetadataDao: ChatMetadataDao,
    private val skillDao: SkillDao,
    val credentialStore: CredentialStore,
    val mediaProcessor: MediaAttachmentProcessor,
    val router: AiProviderRouter
) {

    suspend fun ensureInitialized() {
        userPreferenceDao.ensureInitialized(UserPreferenceEntity())
        modelConfigDao.insertAllIgnore(NexaDatabase.defaultModelConfigs())
    }

    fun observePreferences(): Flow<UserPreferenceEntity> =
        userPreferenceDao.observePreferences().map { it ?: UserPreferenceEntity() }

    fun observeAllModels(): Flow<List<ModelConfigEntity>> = modelConfigDao.observeAllModels()

    fun observeActiveModel(): Flow<ModelConfigEntity?> = modelConfigDao.observeActiveModel()

    fun observeConversations(query: String, limit: Int): Flow<List<ConversationEntity>> =
        conversationDao.observeConversations(query.trim(), limit)

    fun observeTotalConversationCount(): Flow<Int> = conversationDao.observeConversationCount()

    fun observeConversation(conversationId: String): Flow<ConversationEntity?> =
        conversationDao.observeConversation(conversationId)

    fun observeMessages(conversationId: String, limit: Int): Flow<List<MessageEntity>> =
        messageDao.observeLatestMessages(conversationId, limit)

    fun observeMessageCount(conversationId: String): Flow<Int> =
        messageDao.observeMessageCount(conversationId)

    fun observeTotalMessageCount(): Flow<Int> = messageDao.observeTotalMessageCount()

    fun observeMediaMessages(): Flow<List<MessageEntity>> = messageDao.observeMediaMessages()

    fun observeTotalTokensEstimated(): Flow<Int> = chatMetadataDao.observeTotalTokensEstimated()

    fun observeAllSkills(): Flow<List<SkillEntity>> = skillDao.observeAllSkills()

    suspend fun saveSkill(skill: SkillEntity) {
        skillDao.upsertSkill(skill.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun saveImportedSkills(skills: List<SkillEntity>) {
        if (skills.isNotEmpty()) {
            skillDao.upsertSkills(skills)
        }
    }

    suspend fun setSkillEnabled(skillId: String, enabled: Boolean) {
        skillDao.setSkillEnabled(skillId, enabled, System.currentTimeMillis())
    }

    suspend fun deleteSkill(skillId: String) {
        skillDao.deleteSkillById(skillId)
    }

    suspend fun getActiveModelOrDefault(): ModelConfigEntity {
        ensureInitialized()
        val all = modelConfigDao.getAllModelsOnce()
        return all.firstOrNull { it.isActive }
            ?: all.firstOrNull { it.id == BUILTIN_GEMINI_FLASH_ID }
            ?: NexaDatabase.defaultModelConfigs().first()
    }

    suspend fun createNewConversation(
        initialTitle: String = "Percakapan Baru",
        model: ModelConfigEntity? = null
    ): ConversationEntity {
        val activeModel = model ?: getActiveModelOrDefault()
        val now = System.currentTimeMillis()
        val convo = ConversationEntity(
            id = UUID.randomUUID().toString(),
            title = initialTitle,
            createdAt = now,
            updatedAt = now,
            isPinned = false,
            activeProviderId = activeModel.id,
            activeModelId = activeModel.modelId,
            messageCount = 0,
            lastMessagePreview = ""
        )
        conversationDao.upsertConversation(convo)
        chatMetadataDao.upsertMetadata(
            ChatMetadataEntity(
                conversationId = convo.id,
                lastModelUsed = activeModel.modelId,
                lastUpdatedAt = now
            )
        )
        return convo
    }

    suspend fun createProjectConversation(
        title: String,
        systemPrompt: String,
        model: ModelConfigEntity? = null
    ): ConversationEntity {
        val activeModel = model ?: getActiveModelOrDefault()
        val now = System.currentTimeMillis()
        val convo = ConversationEntity(
            id = UUID.randomUUID().toString(),
            title = title.trim().ifBlank { "Project Workspace" }.take(80),
            createdAt = now,
            updatedAt = now,
            isPinned = true,
            activeProviderId = activeModel.id,
            activeModelId = activeModel.modelId,
            systemPromptOverride = systemPrompt.trim().takeIf { it.isNotBlank() },
            messageCount = 0,
            lastMessagePreview = ""
        )
        conversationDao.upsertConversation(convo)
        chatMetadataDao.upsertMetadata(
            ChatMetadataEntity(
                conversationId = convo.id,
                lastModelUsed = activeModel.modelId,
                lastUpdatedAt = now
            )
        )
        return convo
    }

    suspend fun renameConversation(id: String, newTitle: String) {
        val cleaned = newTitle.trim().take(80)
        if (cleaned.isNotEmpty()) {
            conversationDao.renameConversation(id, cleaned, System.currentTimeMillis())
        }
    }

    suspend fun setConversationPinned(id: String, pinned: Boolean) {
        conversationDao.setPinned(id, pinned)
    }

    suspend fun deleteConversation(id: String) {
        conversationDao.deleteConversationById(id)
    }

    suspend fun clearAllConversations() {
        conversationDao.deleteAllConversations()
    }

    suspend fun setActiveModel(modelId: String, currentConversationId: String?) {
        modelConfigDao.setActiveModel(modelId)
        userPreferenceDao.updateActiveProviderId(modelId)
        val model = modelConfigDao.getModelById(modelId) ?: return
        if (currentConversationId != null) {
            conversationDao.updateConversationModel(currentConversationId, model.id, model.modelId)
        }
    }

    suspend fun updateConversationSystemPrompt(conversationId: String, prompt: String?) {
        conversationDao.updateSystemPromptOverride(conversationId, prompt?.trim()?.takeIf { it.isNotEmpty() })
    }

    suspend fun saveModelConfig(model: ModelConfigEntity, apiKeyInput: String?) {
        if (apiKeyInput != null) {
            if (apiKeyInput.isBlank()) {
                credentialStore.deleteApiKey(model.id)
            } else {
                credentialStore.saveApiKey(model.id, apiKeyInput)
            }
        }
        modelConfigDao.upsertModel(model)
    }

    suspend fun deleteCustomModel(modelId: String) {
        credentialStore.deleteApiKey(modelId)
        modelConfigDao.deleteCustomModel(modelId)
        val models = modelConfigDao.getAllModelsOnce()
        if (models.none { it.isActive }) {
            modelConfigDao.setActiveModel(BUILTIN_GEMINI_FLASH_ID)
            userPreferenceDao.updateActiveProviderId(BUILTIN_GEMINI_FLASH_ID)
        }
        val prefs = userPreferenceDao.getPreferencesOnce()
        if (prefs?.fallbackProviderId == modelId) {
            userPreferenceDao.updateFallbackProviderId(null)
        }
    }

    suspend fun setFallbackModel(modelId: String?) {
        userPreferenceDao.setFallbackProviderIdSafely(modelId)
    }

    suspend fun setReasoningModeEnabled(enabled: Boolean) {
        userPreferenceDao.setReasoningModeEnabledSafely(enabled)
    }

    suspend fun setWebSearchProviderEnabled(provider: WebSearchProviderType, enabled: Boolean) {
        ensureInitialized()
        when (provider) {
            WebSearchProviderType.TAVILY -> userPreferenceDao.updateTavilyEnabled(enabled)
            WebSearchProviderType.EXA -> userPreferenceDao.updateExaEnabled(enabled)
            WebSearchProviderType.FIRECRAWL -> userPreferenceDao.updateFirecrawlEnabled(enabled)
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        userPreferenceDao.setThemeModeSafely(mode.name)
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        ensureInitialized()
        userPreferenceDao.updateOnboardingCompleted(completed)
    }

    suspend fun setWebSearchEnabled(enabled: Boolean) {
        userPreferenceDao.setWebSearchEnabledSafely(enabled)
    }

    suspend fun savePreferences(prefs: UserPreferenceEntity) {
        userPreferenceDao.upsertPreferences(prefs)
    }

    /**
     * Inserts the user message and a single streaming assistant placeholder message into Room.
     * Guarantees zero duplicate assistant messages during streaming.
     */
    suspend fun prepareNewTurn(
        conversationId: String?,
        userText: String,
        attachments: List<AttachmentRef>,
        model: ModelConfigEntity
    ): PreparedTurn {
        val now = System.currentTimeMillis()
        val convo = if (conversationId != null) {
            conversationDao.getConversationById(conversationId)
        } else {
            null
        } ?: createNewConversation(
            initialTitle = deriveTitleFromPrompt(userText, attachments),
            model = model
        )

        val shouldUpdateTitle = convo.messageCount == 0 &&
            (convo.title == "Percakapan Baru" || convo.title.isBlank())
        val updatedTitle = if (shouldUpdateTitle) {
            deriveTitleFromPrompt(userText, attachments)
        } else {
            convo.title
        }

        val userMsg = MessageEntity(
            id = UUID.randomUUID().toString(),
            conversationId = convo.id,
            role = MessageRole.USER.name,
            content = userText.trim(),
            status = MessageStatus.COMPLETED.name,
            modelId = model.modelId,
            providerId = model.id,
            attachmentsJson = EntityJsonCodec.encodeAttachments(attachments),
            tokenEstimate = estimateTokens(userText),
            createdAt = now
        )
        messageDao.upsertMessage(userMsg)

        val assistantMsg = MessageEntity(
            id = UUID.randomUUID().toString(),
            conversationId = convo.id,
            role = MessageRole.ASSISTANT.name,
            content = "",
            status = MessageStatus.STREAMING.name,
            modelId = model.modelId,
            providerId = model.id,
            createdAt = now + 1
        )
        messageDao.upsertMessage(assistantMsg)

        conversationDao.upsertConversation(
            convo.copy(
                title = updatedTitle,
                updatedAt = now,
                activeProviderId = model.id,
                activeModelId = model.modelId,
                messageCount = convo.messageCount + 2,
                lastMessagePreview = userText.trim().take(120)
            )
        )

        val history = buildHistoryBefore(convo.id, userMsg.id)
        return PreparedTurn(
            conversation = convo.copy(title = updatedTitle),
            userMessage = userMsg,
            assistantMessage = assistantMsg,
            history = history
        )
    }

    /**
     * Reuses the existing assistant message slot (or resets it to STREAMING) for Regenerate / Retry,
     * keeping conversation history strictly consistent without duplicating turns.
     */
    suspend fun prepareRegenerateTurn(
        conversationId: String,
        targetAssistantMessageId: String,
        model: ModelConfigEntity
    ): PreparedTurn? {
        val convo = conversationDao.getConversationById(conversationId) ?: return null
        val allMsgs = messageDao.getAllMessagesForConversation(conversationId)
        val targetIndex = allMsgs.indexOfFirst { it.id == targetAssistantMessageId }
        if (targetIndex < 0) return null

        val userMsg = allMsgs.subList(0, targetIndex)
            .lastOrNull { it.role == MessageRole.USER.name }
            ?: return null

        // Remove any messages created after the target assistant message to keep thread linear
        val targetMsg = allMsgs[targetIndex]
        messageDao.deleteMessagesAfter(conversationId, targetMsg.createdAt)

        val resetAssistant = targetMsg.copy(
            content = "",
            status = MessageStatus.STREAMING.name,
            modelId = model.modelId,
            providerId = model.id,
            generatedImagePath = null,
            webSearchUsed = false,
            webSourcesJson = "[]",
            errorMessage = null,
            tokenEstimate = 0
        )
        messageDao.upsertMessage(resetAssistant)

        val history = buildHistoryBefore(conversationId, userMsg.id)
        return PreparedTurn(
            conversation = convo,
            userMessage = userMsg,
            assistantMessage = resetAssistant,
            history = history
        )
    }

    suspend fun buildAiRequest(
        turn: PreparedTurn,
        model: ModelConfigEntity,
        imageGenerationMode: Boolean,
        reasoningModeOverride: Boolean? = null
    ): AiChatRequest {
        val prefs = userPreferenceDao.getPreferencesOnce() ?: UserPreferenceEntity()
        val reasoning = reasoningModeOverride ?: prefs.reasoningModeEnabled
        val enabledSkills = skillDao.getEnabledSkillsOnce()
        val basePrompt = turn.conversation.systemPromptOverride
            ?.takeIf { it.isNotBlank() }
            ?: prefs.defaultSystemPrompt.ifBlank { DEFAULT_SYSTEM_PROMPT }

        val fullSystemPrompt = buildString {
            append(basePrompt)
            if (enabledSkills.isNotEmpty()) {
                appendLine()
                appendLine()
                appendLine("[Active External Skills]")
                enabledSkills.forEach { skill ->
                    appendLine("### Skill: ${skill.name} (${skill.format})")
                    if (skill.description.isNotBlank()) {
                        appendLine("Summary: ${skill.description}")
                    }
                    appendLine(skill.content.take(4000))
                    appendLine()
                }
            }
            if (reasoning) {
                appendLine()
                appendLine("[Deep Reasoning Mode Enabled]")
                appendLine("Analyze the problem thoroughly step by step, verify edge cases and assumptions before concluding, and present a clear, well-structured final answer.")
            }
        }.trim()

        val fallbackModel = prefs.fallbackProviderId
            ?.takeIf { it != model.id }
            ?.let { modelConfigDao.getModelById(it) }

        return AiChatRequest(
            modelConfig = model,
            apiKey = null,
            systemPrompt = fullSystemPrompt,
            history = turn.history,
            userPrompt = turn.userMessage.content,
            attachments = EntityJsonCodec.decodeAttachments(turn.userMessage.attachmentsJson),
            temperature = prefs.temperature,
            maxTokens = prefs.maxTokens,
            streamingEnabled = prefs.streamingEnabled,
            webSearchEnabled = prefs.webSearchEnabled,
            imageGenerationMode = imageGenerationMode,
            reasoningMode = reasoning,
            fallbackModelConfig = fallbackModel,
            tavilyEnabled = prefs.tavilyEnabled,
            exaEnabled = prefs.exaEnabled,
            firecrawlEnabled = prefs.firecrawlEnabled
        )
    }

    fun streamTurn(request: AiChatRequest): Flow<AiStreamEvent> = router.streamChat(request)

    suspend fun saveGeneratedImage(bitmap: Bitmap): String = mediaProcessor.saveGeneratedBitmap(bitmap)

    suspend fun persistAssistantProgress(
        conversationId: String,
        messageId: String,
        content: String,
        status: MessageStatus,
        generatedImagePath: String?,
        sources: List<WebSourceRef>,
        errorMessage: String?
    ) {
        val tokens = estimateTokens(content)
        messageDao.updateMessageProgress(
            messageId = messageId,
            content = content,
            status = status.name,
            generatedImagePath = generatedImagePath,
            webSearchUsed = sources.isNotEmpty(),
            webSourcesJson = EntityJsonCodec.encodeWebSources(sources),
            errorMessage = errorMessage,
            tokenEstimate = tokens
        )

        if (status != MessageStatus.STREAMING) {
            val convo = conversationDao.getConversationById(conversationId)
            val allMsgs = messageDao.getAllMessagesForConversation(conversationId)
            if (convo != null) {
                val preview = when {
                    content.isNotBlank() -> content.replace("\n", " ").take(120)
                    generatedImagePath != null -> "[Gambar dibuat oleh AI]"
                    errorMessage != null -> "Error: ${errorMessage.take(90)}"
                    else -> convo.lastMessagePreview
                }
                conversationDao.upsertConversation(
                    convo.copy(
                        updatedAt = System.currentTimeMillis(),
                        messageCount = allMsgs.size,
                        lastMessagePreview = preview
                    )
                )
            }
            val totalTokens = allMsgs.sumOf { it.tokenEstimate }
            val userCount = allMsgs.count { it.role == MessageRole.USER.name }
            val assistantCount = allMsgs.count { it.role == MessageRole.ASSISTANT.name }
            val hasAtt = allMsgs.any { it.attachmentsJson != "[]" || it.generatedImagePath != null }
            chatMetadataDao.upsertMetadata(
                ChatMetadataEntity(
                    conversationId = conversationId,
                    totalTokensEstimated = totalTokens,
                    userMessagesCount = userCount,
                    assistantMessagesCount = assistantCount,
                    hasAttachments = hasAtt,
                    lastModelUsed = convo?.activeModelId.orEmpty(),
                    lastUpdatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    private suspend fun buildHistoryBefore(conversationId: String, stopAtUserMsgId: String): List<AiHistoryTurn> {
        val all = messageDao.getAllMessagesForConversation(conversationId)
        val result = mutableListOf<AiHistoryTurn>()
        for (msg in all) {
            if (msg.id == stopAtUserMsgId) break
            if (msg.status == MessageStatus.ERROR.name) continue
            if (msg.content.isBlank()) continue
            val role = if (msg.role == MessageRole.ASSISTANT.name) "assistant" else "user"
            result.add(
                AiHistoryTurn(
                    role = role,
                    content = msg.content,
                    attachments = EntityJsonCodec.decodeAttachments(msg.attachmentsJson)
                )
            )
        }
        // Keep last 16 turns bounded for memory and token efficiency
        return result.takeLast(16)
    }

    data class PreparedTurn(
        val conversation: ConversationEntity,
        val userMessage: MessageEntity,
        val assistantMessage: MessageEntity,
        val history: List<AiHistoryTurn>
    )

    companion object {
        fun deriveTitleFromPrompt(prompt: String, attachments: List<AttachmentRef>): String {
            val cleaned = prompt.trim().replace("\n", " ").replace(Regex("\\s+"), " ")
            if (cleaned.isNotBlank()) {
                return if (cleaned.length <= 42) cleaned else cleaned.take(40).trimEnd() + "..."
            }
            val firstAtt = attachments.firstOrNull()
            return firstAtt?.displayName?.take(40) ?: "Percakapan Baru"
        }

        fun estimateTokens(text: String): Int = (text.length / 4).coerceAtLeast(if (text.isBlank()) 0 else 1)
    }
}
