package com.example.receiver

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.AutonomousApp
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ScheduleAlarmReceiver : BroadcastReceiver() {

    companion object {
        const val EXTRA_TASK_ID = "extra_task_id"
        private const val TAG = "ScheduleAlarmReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
        if (taskId == -1L) return

        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = try {
            powerManager?.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "AutonoMousAI:ScheduledTaskLock_$taskId"
            )?.apply {
                setReferenceCounted(false)
                acquire(90_000L)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to acquire wake lock: ${e.message}")
            null
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val task = AutonomousApp.repository.getTaskById(taskId)
                val result = AutonomousApp.coreEngine.runScheduledTask(taskId)

                val notificationManager =
                    context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

                val openIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val pendingOpen = PendingIntent.getActivity(
                    context,
                    taskId.toInt(),
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val cleanBody = result.text
                    .replace(Regex("```[\\s\\S]*?```"), "")
                    .replace(Regex("[#*_`~]+"), "")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                    .ifBlank { "Task completed." }

                val titlePrefix = if (result.isError) "Schedule Error" else "Autonomous AI"
                val notification = NotificationCompat.Builder(context, AutonomousApp.CHANNEL_SCHEDULE_ALERTS)
                    .setSmallIcon(R.drawable.ic_stat_autonomous)
                    .setContentTitle("$titlePrefix: ${task?.title ?: "Scheduled Task"}")
                    .setContentText(cleanBody)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(cleanBody))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .setContentIntent(pendingOpen)
                    .build()

                notificationManager.notify((1000 + taskId).toInt(), notification)
            } catch (e: Exception) {
                Log.e(TAG, "Scheduled task $taskId failed: ${e.message}", e)
            } finally {
                try {
                    if (wakeLock?.isHeld == true) {
                        wakeLock.release()
                    }
                } catch (_: Exception) {}
                pendingResult.finish()
            }
        }
    }
}
