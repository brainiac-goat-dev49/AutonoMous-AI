package com.example.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class AppDatabase(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    private val dbHelper = this

    private val tasksTrigger = MutableStateFlow(0L)
    private val logsTrigger = MutableStateFlow(0L)
    private val chatTrigger = MutableStateFlow(0L)

    companion object {
        private const val DATABASE_NAME = "autonomous_ai_database"
        private const val DATABASE_VERSION = 2

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AppDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS scheduled_tasks (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                title TEXT NOT NULL,
                prompt TEXT NOT NULL,
                scheduledTimeMillis INTEGER NOT NULL,
                repeatInterval TEXT NOT NULL,
                actionType TEXT NOT NULL,
                isEnabled INTEGER NOT NULL,
                createdAt INTEGER NOT NULL,
                lastRunAt INTEGER,
                lastRunLog TEXT
            )
        """)
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS autonomous_logs (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                timestamp INTEGER NOT NULL,
                source TEXT NOT NULL,
                prompt TEXT NOT NULL,
                aiResponse TEXT NOT NULL,
                actionsExecuted TEXT NOT NULL,
                status TEXT NOT NULL
            )
        """)
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS chat_history (
                id TEXT PRIMARY KEY NOT NULL,
                isUser INTEGER NOT NULL,
                text TEXT NOT NULL,
                timestamp INTEGER NOT NULL,
                actionsExecutedJson TEXT NOT NULL,
                searchSourcesJson TEXT NOT NULL,
                thought TEXT,
                detectedButtonsJson TEXT NOT NULL,
                isAwaitingConfirmation INTEGER NOT NULL
            )
        """)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS scheduled_tasks")
        db.execSQL("DROP TABLE IF EXISTS autonomous_logs")
        db.execSQL("DROP TABLE IF EXISTS chat_history")
        onCreate(db)
    }

    override fun onDowngrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS scheduled_tasks")
        db.execSQL("DROP TABLE IF EXISTS autonomous_logs")
        db.execSQL("DROP TABLE IF EXISTS chat_history")
        onCreate(db)
    }

    private val taskDaoInstance = object : TaskDao {
        override fun getAllTasks(): Flow<List<ScheduledTask>> {
            return tasksTrigger.map {
                val list = mutableListOf<ScheduledTask>()
                val db = dbHelper.readableDatabase
                db.rawQuery("SELECT * FROM scheduled_tasks ORDER BY scheduledTimeMillis ASC", null).use { cursor ->
                    while (cursor.moveToNext()) {
                        list.add(
                            ScheduledTask(
                                id = cursor.getLong(cursor.getColumnIndexOrThrow("id")),
                                title = cursor.getString(cursor.getColumnIndexOrThrow("title")),
                                prompt = cursor.getString(cursor.getColumnIndexOrThrow("prompt")),
                                scheduledTimeMillis = cursor.getLong(cursor.getColumnIndexOrThrow("scheduledTimeMillis")),
                                repeatInterval = cursor.getString(cursor.getColumnIndexOrThrow("repeatInterval")),
                                actionType = cursor.getString(cursor.getColumnIndexOrThrow("actionType")),
                                isEnabled = cursor.getInt(cursor.getColumnIndexOrThrow("isEnabled")) == 1,
                                createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("createdAt")),
                                lastRunAt = if (cursor.isNull(cursor.getColumnIndexOrThrow("lastRunAt"))) null else cursor.getLong(cursor.getColumnIndexOrThrow("lastRunAt")),
                                lastRunLog = if (cursor.isNull(cursor.getColumnIndexOrThrow("lastRunLog"))) null else cursor.getString(cursor.getColumnIndexOrThrow("lastRunLog"))
                            )
                        )
                    }
                }
                list
            }
        }

        override fun getEnabledTasks(): Flow<List<ScheduledTask>> {
            return tasksTrigger.map {
                val list = mutableListOf<ScheduledTask>()
                val db = dbHelper.readableDatabase
                db.rawQuery("SELECT * FROM scheduled_tasks WHERE isEnabled = 1 ORDER BY scheduledTimeMillis ASC", null).use { cursor ->
                    while (cursor.moveToNext()) {
                        list.add(
                            ScheduledTask(
                                id = cursor.getLong(cursor.getColumnIndexOrThrow("id")),
                                title = cursor.getString(cursor.getColumnIndexOrThrow("title")),
                                prompt = cursor.getString(cursor.getColumnIndexOrThrow("prompt")),
                                scheduledTimeMillis = cursor.getLong(cursor.getColumnIndexOrThrow("scheduledTimeMillis")),
                                repeatInterval = cursor.getString(cursor.getColumnIndexOrThrow("repeatInterval")),
                                actionType = cursor.getString(cursor.getColumnIndexOrThrow("actionType")),
                                isEnabled = cursor.getInt(cursor.getColumnIndexOrThrow("isEnabled")) == 1,
                                createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("createdAt")),
                                lastRunAt = if (cursor.isNull(cursor.getColumnIndexOrThrow("lastRunAt"))) null else cursor.getLong(cursor.getColumnIndexOrThrow("lastRunAt")),
                                lastRunLog = if (cursor.isNull(cursor.getColumnIndexOrThrow("lastRunLog"))) null else cursor.getString(cursor.getColumnIndexOrThrow("lastRunLog"))
                            )
                        )
                    }
                }
                list
            }
        }

        override suspend fun getTaskById(id: Long): ScheduledTask? {
            val db = dbHelper.readableDatabase
            db.rawQuery("SELECT * FROM scheduled_tasks WHERE id = ?", arrayOf(id.toString())).use { cursor ->
                if (cursor.moveToFirst()) {
                    return ScheduledTask(
                        id = cursor.getLong(cursor.getColumnIndexOrThrow("id")),
                        title = cursor.getString(cursor.getColumnIndexOrThrow("title")),
                        prompt = cursor.getString(cursor.getColumnIndexOrThrow("prompt")),
                        scheduledTimeMillis = cursor.getLong(cursor.getColumnIndexOrThrow("scheduledTimeMillis")),
                        repeatInterval = cursor.getString(cursor.getColumnIndexOrThrow("repeatInterval")),
                        actionType = cursor.getString(cursor.getColumnIndexOrThrow("actionType")),
                        isEnabled = cursor.getInt(cursor.getColumnIndexOrThrow("isEnabled")) == 1,
                        createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("createdAt")),
                        lastRunAt = if (cursor.isNull(cursor.getColumnIndexOrThrow("lastRunAt"))) null else cursor.getLong(cursor.getColumnIndexOrThrow("lastRunAt")),
                        lastRunLog = if (cursor.isNull(cursor.getColumnIndexOrThrow("lastRunLog"))) null else cursor.getString(cursor.getColumnIndexOrThrow("lastRunLog"))
                    )
                }
            }
            return null
        }

        override suspend fun getDueTasks(currentTime: Long): List<ScheduledTask> {
            val list = mutableListOf<ScheduledTask>()
            val db = dbHelper.readableDatabase
            db.rawQuery("SELECT * FROM scheduled_tasks WHERE isEnabled = 1 AND scheduledTimeMillis <= ?", arrayOf(currentTime.toString())).use { cursor ->
                while (cursor.moveToNext()) {
                    list.add(
                        ScheduledTask(
                            id = cursor.getLong(cursor.getColumnIndexOrThrow("id")),
                            title = cursor.getString(cursor.getColumnIndexOrThrow("title")),
                            prompt = cursor.getString(cursor.getColumnIndexOrThrow("prompt")),
                            scheduledTimeMillis = cursor.getLong(cursor.getColumnIndexOrThrow("scheduledTimeMillis")),
                            repeatInterval = cursor.getString(cursor.getColumnIndexOrThrow("repeatInterval")),
                            actionType = cursor.getString(cursor.getColumnIndexOrThrow("actionType")),
                            isEnabled = cursor.getInt(cursor.getColumnIndexOrThrow("isEnabled")) == 1,
                            createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("createdAt")),
                            lastRunAt = if (cursor.isNull(cursor.getColumnIndexOrThrow("lastRunAt"))) null else cursor.getLong(cursor.getColumnIndexOrThrow("lastRunAt")),
                            lastRunLog = if (cursor.isNull(cursor.getColumnIndexOrThrow("lastRunLog"))) null else cursor.getString(cursor.getColumnIndexOrThrow("lastRunLog"))
                        )
                    )
                }
            }
            return list
        }

        override suspend fun insertTask(task: ScheduledTask): Long {
            val db = dbHelper.writableDatabase
            val values = ContentValues().apply {
                put("title", task.title)
                put("prompt", task.prompt)
                put("scheduledTimeMillis", task.scheduledTimeMillis)
                put("repeatInterval", task.repeatInterval)
                put("actionType", task.actionType)
                put("isEnabled", if (task.isEnabled) 1 else 0)
                put("createdAt", task.createdAt)
                put("lastRunAt", task.lastRunAt)
                put("lastRunLog", task.lastRunLog)
            }
            val id = db.insert("scheduled_tasks", null, values)
            tasksTrigger.value = System.currentTimeMillis()
            return id
        }

        override suspend fun updateTask(task: ScheduledTask) {
            val db = dbHelper.writableDatabase
            val values = ContentValues().apply {
                put("title", task.title)
                put("prompt", task.prompt)
                put("scheduledTimeMillis", task.scheduledTimeMillis)
                put("repeatInterval", task.repeatInterval)
                put("actionType", task.actionType)
                put("isEnabled", if (task.isEnabled) 1 else 0)
                put("createdAt", task.createdAt)
                put("lastRunAt", task.lastRunAt)
                put("lastRunLog", task.lastRunLog)
            }
            db.update("scheduled_tasks", values, "id = ?", arrayOf(task.id.toString()))
            tasksTrigger.value = System.currentTimeMillis()
        }

        override suspend fun deleteTask(task: ScheduledTask) {
            deleteTaskById(task.id)
        }

        override suspend fun deleteTaskById(id: Long) {
            val db = dbHelper.writableDatabase
            db.delete("scheduled_tasks", "id = ?", arrayOf(id.toString()))
            tasksTrigger.value = System.currentTimeMillis()
        }
    }

    private val logDaoInstance = object : LogDao {
        override fun getAllLogs(): Flow<List<AutonomousLog>> {
            return logsTrigger.map {
                val list = mutableListOf<AutonomousLog>()
                val db = dbHelper.readableDatabase
                db.rawQuery("SELECT * FROM autonomous_logs ORDER BY timestamp DESC", null).use { cursor ->
                    while (cursor.moveToNext()) {
                        list.add(
                            AutonomousLog(
                                id = cursor.getLong(cursor.getColumnIndexOrThrow("id")),
                                timestamp = cursor.getLong(cursor.getColumnIndexOrThrow("timestamp")),
                                source = cursor.getString(cursor.getColumnIndexOrThrow("source")),
                                prompt = cursor.getString(cursor.getColumnIndexOrThrow("prompt")),
                                aiResponse = cursor.getString(cursor.getColumnIndexOrThrow("aiResponse")),
                                actionsExecuted = cursor.getString(cursor.getColumnIndexOrThrow("actionsExecuted")),
                                status = cursor.getString(cursor.getColumnIndexOrThrow("status"))
                            )
                        )
                    }
                }
                list
            }
        }

        override fun getRecentLogs(limit: Int): Flow<List<AutonomousLog>> {
            return logsTrigger.map {
                val list = mutableListOf<AutonomousLog>()
                val db = dbHelper.readableDatabase
                db.rawQuery("SELECT * FROM autonomous_logs ORDER BY timestamp DESC LIMIT ?", arrayOf(limit.toString())).use { cursor ->
                    while (cursor.moveToNext()) {
                        list.add(
                            AutonomousLog(
                                id = cursor.getLong(cursor.getColumnIndexOrThrow("id")),
                                timestamp = cursor.getLong(cursor.getColumnIndexOrThrow("timestamp")),
                                source = cursor.getString(cursor.getColumnIndexOrThrow("source")),
                                prompt = cursor.getString(cursor.getColumnIndexOrThrow("prompt")),
                                aiResponse = cursor.getString(cursor.getColumnIndexOrThrow("aiResponse")),
                                actionsExecuted = cursor.getString(cursor.getColumnIndexOrThrow("actionsExecuted")),
                                status = cursor.getString(cursor.getColumnIndexOrThrow("status"))
                            )
                        )
                    }
                }
                list
            }
        }

        override suspend fun insertLog(log: AutonomousLog): Long {
            val db = dbHelper.writableDatabase
            val values = ContentValues().apply {
                put("timestamp", log.timestamp)
                put("source", log.source)
                put("prompt", log.prompt)
                put("aiResponse", log.aiResponse)
                put("actionsExecuted", log.actionsExecuted)
                put("status", log.status)
            }
            val id = db.insert("autonomous_logs", null, values)
            logsTrigger.value = System.currentTimeMillis()
            return id
        }

        override suspend fun clearAllLogs() {
            val db = dbHelper.writableDatabase
            db.delete("autonomous_logs", null, null)
            logsTrigger.value = System.currentTimeMillis()
        }

        override suspend fun deleteLogById(id: Long) {
            val db = dbHelper.writableDatabase
            db.delete("autonomous_logs", "id = ?", arrayOf(id.toString()))
            logsTrigger.value = System.currentTimeMillis()
        }
    }

    private val chatDaoInstance = object : ChatDao {
        override fun getAllMessages(): Flow<List<ChatMessageEntity>> {
            return chatTrigger.map {
                val list = mutableListOf<ChatMessageEntity>()
                val db = dbHelper.readableDatabase
                db.rawQuery("SELECT * FROM chat_history ORDER BY timestamp ASC", null).use { cursor ->
                    while (cursor.moveToNext()) {
                        list.add(
                            ChatMessageEntity(
                                id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
                                isUser = cursor.getInt(cursor.getColumnIndexOrThrow("isUser")) == 1,
                                text = cursor.getString(cursor.getColumnIndexOrThrow("text")),
                                timestamp = cursor.getLong(cursor.getColumnIndexOrThrow("timestamp")),
                                actionsExecutedJson = cursor.getString(cursor.getColumnIndexOrThrow("actionsExecutedJson")),
                                searchSourcesJson = cursor.getString(cursor.getColumnIndexOrThrow("searchSourcesJson")),
                                thought = cursor.getString(cursor.getColumnIndexOrThrow("thought")),
                                detectedButtonsJson = cursor.getString(cursor.getColumnIndexOrThrow("detectedButtonsJson")),
                                isAwaitingConfirmation = cursor.getInt(cursor.getColumnIndexOrThrow("isAwaitingConfirmation")) == 1
                            )
                        )
                    }
                }
                list
            }
        }

        override fun getRecentMessages(limit: Int): Flow<List<ChatMessageEntity>> {
            return chatTrigger.map {
                val list = mutableListOf<ChatMessageEntity>()
                val db = dbHelper.readableDatabase
                db.rawQuery("SELECT * FROM chat_history ORDER BY timestamp DESC LIMIT ?", arrayOf(limit.toString())).use { cursor ->
                    while (cursor.moveToNext()) {
                        list.add(
                            ChatMessageEntity(
                                id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
                                isUser = cursor.getInt(cursor.getColumnIndexOrThrow("isUser")) == 1,
                                text = cursor.getString(cursor.getColumnIndexOrThrow("text")),
                                timestamp = cursor.getLong(cursor.getColumnIndexOrThrow("timestamp")),
                                actionsExecutedJson = cursor.getString(cursor.getColumnIndexOrThrow("actionsExecutedJson")),
                                searchSourcesJson = cursor.getString(cursor.getColumnIndexOrThrow("searchSourcesJson")),
                                thought = cursor.getString(cursor.getColumnIndexOrThrow("thought")),
                                detectedButtonsJson = cursor.getString(cursor.getColumnIndexOrThrow("detectedButtonsJson")),
                                isAwaitingConfirmation = cursor.getInt(cursor.getColumnIndexOrThrow("isAwaitingConfirmation")) == 1
                            )
                        )
                    }
                }
                list
            }
        }

        override suspend fun insertMessage(message: ChatMessageEntity) {
            val db = dbHelper.writableDatabase
            val values = ContentValues().apply {
                put("id", message.id)
                put("isUser", if (message.isUser) 1 else 0)
                put("text", message.text)
                put("timestamp", message.timestamp)
                put("actionsExecutedJson", message.actionsExecutedJson)
                put("searchSourcesJson", message.searchSourcesJson)
                put("thought", message.thought)
                put("detectedButtonsJson", message.detectedButtonsJson)
                put("isAwaitingConfirmation", if (message.isAwaitingConfirmation) 1 else 0)
            }
            db.insertWithOnConflict("chat_history", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            chatTrigger.value = System.currentTimeMillis()
        }

        override suspend fun deleteMessageById(id: String) {
            val db = dbHelper.writableDatabase
            db.delete("chat_history", "id = ?", arrayOf(id))
            chatTrigger.value = System.currentTimeMillis()
        }

        override suspend fun clearAllMessages() {
            val db = dbHelper.writableDatabase
            db.delete("chat_history", null, null)
            chatTrigger.value = System.currentTimeMillis()
        }
    }

    fun taskDao(): TaskDao = taskDaoInstance
    fun logDao(): LogDao = logDaoInstance
    fun chatDao(): ChatDao = chatDaoInstance
}
