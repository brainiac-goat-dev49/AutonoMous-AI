package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.AutonomousApp
import com.example.service.AutonomousBackgroundService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    private val tag = "BootReceiver"

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        Log.d(tag, "Received boot event: $action")

        val isBootAction = action == Intent.ACTION_BOOT_COMPLETED ||
                action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
                action == Intent.ACTION_MY_PACKAGE_REPLACED ||
                action == Intent.ACTION_TIME_CHANGED ||
                action == Intent.ACTION_TIMEZONE_CHANGED ||
                action == "android.intent.action.QUICKBOOT_POWERON" ||
                action == "com.htc.intent.action.QUICKBOOT_POWERON" ||
                action == "android.intent.action.REBOOT"

        if (isBootAction) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    // 1. Reschedule all active routines & alarms (including advancing overdue repeats)
                    AutonomousApp.coreEngine.rescheduleAllEnabledTasks()

                    // 2. Start persistent background service if enabled
                    if (action != Intent.ACTION_TIME_CHANGED &&
                        action != Intent.ACTION_TIMEZONE_CHANGED &&
                        AutonomousApp.preferencesManager.isBackgroundServiceEnabled
                    ) {
                        AutonomousBackgroundService.startService(context)
                        Log.i(tag, "AutonoMous AI background service auto-started on boot.")
                    }
                } catch (e: Exception) {
                    Log.e(tag, "Error during boot recovery: ${e.message}", e)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
