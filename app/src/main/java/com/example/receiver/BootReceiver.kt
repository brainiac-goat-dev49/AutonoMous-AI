package com.example.receiver

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.AutonomousApp
import com.example.R
import com.example.device.DeviceActionManager
import com.example.service.AutonomousBackgroundService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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

                    // 3. On APK update, verify Android rebound AccessibilityService; notify with quick actions if OS restricted/unbound it
                    if (action == Intent.ACTION_MY_PACKAGE_REPLACED) {
                        delay(2500)
                        val a11yState = AutonomousApp.deviceActionManager.getAccessibilityState()
                        if (a11yState != DeviceActionManager.AccessibilityState.ACTIVE) {
                            notifyAccessibilityNeedsReenable(context, a11yState)
                        }
                    }
                } catch (e: Exception) {
                    Log.e(tag, "Error during boot recovery: ${e.message}", e)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    private fun notifyAccessibilityNeedsReenable(
        context: Context,
        state: DeviceActionManager.AccessibilityState
    ) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }

            val a11yIntent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val a11yPending = PendingIntent.getActivity(
                context,
                9201,
                a11yIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val appInfoIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val appInfoPending = PendingIntent.getActivity(
                context,
                9202,
                appInfoIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val message = if (state == DeviceActionManager.AccessibilityState.ENABLED_RECONNECTING) {
                "App updated. Accessibility is enabled in Settings but paused by Android — tap to toggle Off/On to reconnect."
            } else {
                "App updated. Android paused/restricted Accessibility. If greyed out, tap 'App Info' -> ⋮ menu -> Allow restricted settings."
            }

            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val notification = NotificationCompat.Builder(context, AutonomousApp.CHANNEL_SCHEDULE_ALERTS)
                .setSmallIcon(R.drawable.ic_stat_autonomous)
                .setContentTitle("Reconnect Accessibility After Update")
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(a11yPending)
                .addAction(0, "Accessibility", a11yPending)
                .addAction(0, "App Info", appInfoPending)
                .build()

            nm.notify(9201, notification)
        } catch (e: Exception) {
            Log.w(tag, "Unable to show accessibility update notice: ${e.message}")
        }
    }
}
