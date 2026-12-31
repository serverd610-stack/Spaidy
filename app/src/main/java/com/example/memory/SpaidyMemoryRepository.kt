package com.example.memory

import kotlinx.coroutines.flow.Flow

interface SpaidyMemoryStore {
    val conversationHistory: Flow<List<ConversationMessageEntity>>
    val approvedMemories: Flow<List<ApprovedMemoryEntity>>

    suspend fun getRecentHistory(limit: Int = DEFAULT_CONTEXT_LIMIT): List<ConversationMessageEntity>
    suspend fun getApprovedMemoryList(): List<ApprovedMemoryEntity>
    suspend fun appendMessage(role: String, content: String, languageTag: String, modelUsed: String = "")
    suspend fun clearConversationHistory()
    suspend fun saveApprovedMemory(label: String, value: String)
    suspend fun deleteApprovedMemory(id: Long)
    suspend fun clearAllApprovedMemories()

    companion object {
        const val DEFAULT_CONTEXT_LIMIT = 14
    }
}

class SpaidyMemoryRepository(
    private val dao: SpaidyMemoryDao,
) : SpaidyMemoryStore {

    override val conversationHistory: Flow<List<ConversationMessageEntity>> =
        dao.observeConversationHistory()

    override val approvedMemories: Flow<List<ApprovedMemoryEntity>> =
        dao.observeApprovedMemories()

    override suspend fun getRecentHistory(limit: Int): List<ConversationMessageEntity> =
        dao.getRecentMessagesDesc(limit.coerceAtLeast(1)).reversed()

    override suspend fun getApprovedMemoryList(): List<ApprovedMemoryEntity> =
        dao.getApprovedMemories()

    override suspend fun appendMessage(
        role: String,
        content: String,
        languageTag: String,
        modelUsed: String,
    ) {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return
        dao.insertMessage(
            ConversationMessageEntity(
                role = role,
                content = trimmed,
                languageTag = languageTag,
                modelUsed = modelUsed,
            ),
        )
    }

    override suspend fun clearConversationHistory() = dao.clearConversationHistory()

    override suspend fun saveApprovedMemory(label: String, value: String) {
        val cleanLabel = label.trim()
        val cleanValue = value.trim()
        if (cleanLabel.isEmpty() || cleanValue.isEmpty()) return
        dao.insertApprovedMemory(
            ApprovedMemoryEntity(
                label = cleanLabel,
                value = cleanValue,
            ),
        )
    }

    override suspend fun deleteApprovedMemory(id: Long) = dao.deleteApprovedMemoryById(id)

    override suspend fun clearAllApprovedMemories() = dao.clearAllApprovedMemories()
}
