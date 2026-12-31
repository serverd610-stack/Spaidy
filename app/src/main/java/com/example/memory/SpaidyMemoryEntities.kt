package com.example.memory

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "conversation_messages")
data class ConversationMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val role: String, // "user" or "assistant"
    val content: String,
    val languageTag: String = "en-US",
    val modelUsed: String = "",
    val timestamp: Long = System.currentTimeMillis(),
)

/**
 * Stores ONLY explicitly approved user preferences and personal memory items.
 * Regular conversations are never promoted here automatically.
 */
@Entity(tableName = "approved_memories")
data class ApprovedMemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val label: String,
    val value: String,
    val timestamp: Long = System.currentTimeMillis(),
)
