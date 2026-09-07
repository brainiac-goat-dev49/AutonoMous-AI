package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "autonomous_logs")
data class AutonomousLog(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val source: String, // "VOICE_HOTWORD", "SCHEDULED_TASK", "HUD_OVERLAY", "DIRECT_PROMPT", "VISION_SCAN"
    val prompt: String,
    val aiResponse: String,
    val actionsExecuted: String = "", // e.g. "FLASHLIGHT_ON, VOLUME_SET_80, APP_LAUNCH:com.google.android.youtube"
    val status: String = STATUS_SUCCESS // "SUCCESS", "FAILED", "RUNNING"
) {
    companion object {
        const val SOURCE_VOICE = "VOICE_HOTWORD"
        const val SOURCE_SCHEDULE = "SCHEDULED_TASK"
        const val SOURCE_HUD = "HUD_OVERLAY"
        const val SOURCE_DIRECT = "DIRECT_PROMPT"
        const val SOURCE_VISION = "VISION_SCAN"

        const val STATUS_SUCCESS = "SUCCESS"
        const val STATUS_FAILED = "FAILED"
        const val STATUS_RUNNING = "RUNNING"
    }
}
