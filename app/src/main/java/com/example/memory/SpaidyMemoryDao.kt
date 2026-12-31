package com.example.memory

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SpaidyMemoryDao {

    @Query("SELECT * FROM conversation_messages ORDER BY timestamp ASC, id ASC")
    fun observeConversationHistory(): Flow<List<ConversationMessageEntity>>

    @Query("SELECT * FROM conversation_messages ORDER BY timestamp DESC, id DESC LIMIT :limit")
    suspend fun getRecentMessagesDesc(limit: Int): List<ConversationMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ConversationMessageEntity): Long

    @Query("DELETE FROM conversation_messages")
    suspend fun clearConversationHistory()

    @Query("SELECT * FROM approved_memories ORDER BY timestamp DESC, id DESC")
    fun observeApprovedMemories(): Flow<List<ApprovedMemoryEntity>>

    @Query("SELECT * FROM approved_memories ORDER BY timestamp ASC, id ASC")
    suspend fun getApprovedMemories(): List<ApprovedMemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertApprovedMemory(memory: ApprovedMemoryEntity): Long

    @Query("DELETE FROM approved_memories WHERE id = :id")
    suspend fun deleteApprovedMemoryById(id: Long)

    @Query("DELETE FROM approved_memories")
    suspend fun clearAllApprovedMemories()
}
