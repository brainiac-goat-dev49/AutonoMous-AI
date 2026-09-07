package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "scheduled_tasks")
data class ScheduledTask(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val prompt: String,
    val scheduledTimeMillis: Long,
    val repeatInterval: String = REPEAT_NONE, // "NONE", "HOURLY", "DAILY", "WEEKLY"
    val actionType: String = ACTION_SPEAK_NOTIFY, // "SPEAK_NOTIFY", "SILENT_LOG", "DEVICE_ACTION"
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val lastRunAt: Long? = null,
    val lastRunLog: String? = null
) {
    companion object {
        const val REPEAT_NONE = "NONE"
        const val REPEAT_HOURLY = "HOURLY"
        const val REPEAT_DAILY = "DAILY"
        const val REPEAT_WEEKLY = "WEEKLY"

        const val ACTION_SPEAK_NOTIFY = "SPEAK_NOTIFY"
        const val ACTION_SILENT_LOG = "SILENT_LOG"
        const val ACTION_DEVICE_ACTION = "DEVICE_ACTION"
    }
}
