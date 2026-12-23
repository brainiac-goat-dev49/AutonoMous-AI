package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_history ORDER BY timestamp ASC")
    fun getAllMessages(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_history WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    fun getMessagesForSession(sessionId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_history ORDER BY timestamp DESC LIMIT :limit")
    fun getRecentMessages(limit: Int): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity)

    @Query("DELETE FROM chat_history WHERE id = :id")
    suspend fun deleteMessageById(id: String)

    @Query("DELETE FROM chat_history WHERE sessionId = :sessionId")
    suspend fun deleteMessagesForSession(sessionId: String)

    @Query("DELETE FROM chat_history")
    suspend fun clearAllMessages()

    fun getAllSessions(): Flow<List<ChatSession>>
    suspend fun upsertSession(session: ChatSession)
    suspend fun deleteSession(sessionId: String)
    suspend fun clearAllSessions()
}

interface MemoryDao {
    fun getAllMemories(): Flow<List<MemoryEntry>>
    suspend fun getEnabledMemories(): List<MemoryEntry>
    suspend fun insertMemory(entry: MemoryEntry): Long
    suspend fun updateMemory(entry: MemoryEntry)
    suspend fun deleteMemoryById(id: Long)
    suspend fun clearAllMemories()
}
