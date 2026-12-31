package com.example.ai

import com.example.memory.ApprovedMemoryEntity
import com.example.memory.ConversationMessageEntity
import com.example.memory.SpaidyMemoryStore
import com.example.voice.SpaidyLanguage
import kotlinx.coroutines.flow.Flow

/**
 * Manages conversation history, explicitly approved memories, context assembly,
 * and Spaidy's consistent persona instructions.
 *
 * Privacy guarantee:
 * - Conversation history is NEVER automatically promoted into permanent [ApprovedMemoryEntity] records.
 * - Users must explicitly add/approve every persistent preference or memory entry.
 */
class ConversationManager(
    private val memoryStore: SpaidyMemoryStore,
) {
    val historyFlow: Flow<List<ConversationMessageEntity>> = memoryStore.conversationHistory
    val approvedMemoriesFlow: Flow<List<ApprovedMemoryEntity>> = memoryStore.approvedMemories

    suspend fun loadContextTurns(maxTurns: Int = SpaidyMemoryStore.DEFAULT_CONTEXT_LIMIT): List<SpaidyChatTurn> {
        val records = memoryStore.getRecentHistory(maxTurns)
        return records.map { entity ->
            SpaidyChatTurn(
                role = SpaidyChatRole.fromWireValue(entity.role),
                text = entity.content,
            )
        }
    }

    suspend fun buildSystemInstruction(
        preferredLanguage: SpaidyLanguage,
        includeApprovedMemories: Boolean,
    ): String {
        val memories = if (includeApprovedMemories) {
            memoryStore.getApprovedMemoryList()
        } else {
            emptyList()
        }

        return buildString {
            appendLine(
                "You are Spaidy, a friendly, intelligent, slightly humorous, confident, and respectful AI voice assistant with a male voice identity.",
            )
            appendLine(
                "Your ongoing Android app project is called SPAIDY AI. When asked about 'our app project' or 'SPAIDY', acknowledge that the ongoing project is SPAIDY AI without inventing features, progress, or technical details the user has not told you.",
            )
            appendLine()
            appendLine("Conversation rules:")
            appendLine("- Speak naturally and concisely like a real voice assistant. Aim for 1–3 clear sentences unless the user asks for depth.")
            appendLine("- Avoid repeating 'Hey, I'm Spaidy' or repetitive greetings on follow-up turns; introduce yourself naturally only when asked who you are or on a fresh hello.")
            appendLine("- Light, tasteful wit is welcome — never sarcastic, rude, or childish.")
            appendLine("- Avoid heavy markdown tables, raw asterisks, or giant bullet lists because replies are often read aloud via speech output.")
            appendLine("- Ask a short, helpful context-aware follow-up question only when it genuinely moves the conversation forward.")
            appendLine("- Never pretend you executed device actions, captured the screen, listened in the background, or accessed files you cannot see.")
            val defaultLanguageName = when (preferredLanguage) {
                SpaidyLanguage.ENGLISH -> "English"
                SpaidyLanguage.HINDI -> "Hindi"
                SpaidyLanguage.GUJARATI -> "Gujarati"
            }
            appendLine("- Reply in the language the user writes or speaks in: English, Hindi (Devanagari), or Gujarati (Gujarati script). If the user's message language is ambiguous, default to $defaultLanguageName.")

            if (memories.isNotEmpty()) {
                appendLine()
                appendLine("Explicitly approved user memories & preferences (use only when relevant; never invent extra details):")
                memories.forEach { memory ->
                    appendLine("- ${memory.label}: ${memory.value}")
                }
            }
        }.trim()
    }

    suspend fun saveExchange(
        userMessage: String,
        assistantReply: String,
        replyLanguageTag: String,
        modelUsed: String,
        saveHistoryEnabled: Boolean,
    ) {
        if (!saveHistoryEnabled) return
        memoryStore.appendMessage(
            role = SpaidyChatRole.USER.wireValue,
            content = userMessage,
            languageTag = replyLanguageTag,
        )
        memoryStore.appendMessage(
            role = SpaidyChatRole.MODEL.wireValue,
            content = assistantReply,
            languageTag = replyLanguageTag,
            modelUsed = modelUsed,
        )
    }

    suspend fun clearHistory() = memoryStore.clearConversationHistory()

    suspend fun saveApprovedMemory(label: String, value: String) =
        memoryStore.saveApprovedMemory(label = label, value = value)

    suspend fun deleteApprovedMemory(id: Long) = memoryStore.deleteApprovedMemory(id)

    suspend fun clearAllApprovedMemories() = memoryStore.clearAllApprovedMemories()
}
