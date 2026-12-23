package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class AutonomousRepository(
    private val taskDao: TaskDao,
    private val logDao: LogDao,
    private val chatDao: ChatDao,
    private val memoryDao: MemoryDao
) {
    val allTasks: Flow<List<ScheduledTask>> = taskDao.getAllTasks()
    val enabledTasks: Flow<List<ScheduledTask>> = taskDao.getEnabledTasks()
    val allLogs: Flow<List<AutonomousLog>> = logDao.getAllLogs()
    val allMessages: Flow<List<ChatMessageEntity>> = chatDao.getAllMessages()
    val allSessions: Flow<List<ChatSession>> = chatDao.getAllSessions()
    val allMemories: Flow<List<MemoryEntry>> = memoryDao.getAllMemories()

    val allChatMessages: Flow<List<HudChatMessage>> = chatDao.getAllMessages().map { list ->
        list.map { it.toHudChatMessage() }
    }

    fun messagesForSession(sessionId: String): Flow<List<HudChatMessage>> =
        chatDao.getMessagesForSession(sessionId).map { list -> list.map { it.toHudChatMessage() } }

    suspend fun insertTask(task: ScheduledTask): Long = taskDao.insertTask(task)
    suspend fun updateTask(task: ScheduledTask) = taskDao.updateTask(task)
    suspend fun deleteTask(task: ScheduledTask) = taskDao.deleteTask(task)
    suspend fun deleteTaskById(id: Long) = taskDao.deleteTaskById(id)
    suspend fun getTaskById(id: Long): ScheduledTask? = taskDao.getTaskById(id)
    suspend fun getDueTasks(currentTime: Long): List<ScheduledTask> = taskDao.getDueTasks(currentTime)

    suspend fun insertLog(log: AutonomousLog): Long = logDao.insertLog(log)
    suspend fun clearAllLogs() = logDao.clearAllLogs()
    suspend fun deleteLogById(id: Long) = logDao.deleteLogById(id)
    fun getRecentLogs(limit: Int): Flow<List<AutonomousLog>> = logDao.getRecentLogs(limit)

    suspend fun insertMessage(message: ChatMessageEntity) = chatDao.insertMessage(message)
    suspend fun insertChatMessage(msg: HudChatMessage) = chatDao.insertMessage(msg.toEntity())
    suspend fun deleteChatMessageById(id: String) = chatDao.deleteMessageById(id)
    suspend fun deleteMessagesForSession(sessionId: String) = chatDao.deleteMessagesForSession(sessionId)
    suspend fun clearAllChatMessages() = chatDao.clearAllMessages()
    suspend fun clearAllMessages() = chatDao.clearAllMessages()
    fun getRecentMessages(limit: Int): Flow<List<ChatMessageEntity>> = chatDao.getRecentMessages(limit)

    suspend fun upsertSession(session: ChatSession) = chatDao.upsertSession(session)
    suspend fun deleteSession(sessionId: String) = chatDao.deleteSession(sessionId)
    suspend fun clearAllSessions() = chatDao.clearAllSessions()

    suspend fun getEnabledMemories(): List<MemoryEntry> = memoryDao.getEnabledMemories()
    suspend fun insertMemory(entry: MemoryEntry): Long = memoryDao.insertMemory(entry)
    suspend fun updateMemory(entry: MemoryEntry) = memoryDao.updateMemory(entry)
    suspend fun deleteMemoryById(id: Long) = memoryDao.deleteMemoryById(id)
    suspend fun clearAllMemories() = memoryDao.clearAllMemories()
}
