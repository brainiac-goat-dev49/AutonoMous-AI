package com.example.device

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.ActivityManager
import android.app.SearchManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.AlarmClock
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityManager
import com.example.service.AutonomousAccessibilityService
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DeviceTelemetry(
    val batteryPercent: Int,
    val isCharging: Boolean,
    val ramUsedMb: Long,
    val ramTotalMb: Long,
    val storageFreeGb: Double,
    val storageTotalGb: Double,
    val networkType: String,
    val isNetworkConnected: Boolean,
    val formattedTime: String
)

data class InstalledAppInfo(
    val appName: String,
    val packageName: String
)

data class DeviceBtsDiagnostic(
    val osVersion: String,
    val apiLevel: Int,
    val deviceModel: String,
    val manufacturer: String,
    val uptimeFormatted: String,
    val batteryHealth: String,
    val batteryVoltageMv: Int,
    val batteryTempCelsius: Float,
    val isCharging: Boolean,
    val batteryPercent: Int,
    val ramUsedMb: Long,
    val ramTotalMb: Long,
    val ramFreeMb: Long,
    val isLowMemory: Boolean,
    val storageFreeGb: Double,
    val storageTotalGb: Double,
    val networkType: String,
    val isNetworkConnected: Boolean,
    val volumeMusicPct: Int,
    val volumeRingPct: Int,
    val volumeAlarmPct: Int,
    val volumeNotificationPct: Int,
    val isAccessibilityActive: Boolean,
    val activeScreenPackage: String,
    val activeScreenSummary: String,
    val installedAppsCount: Int,
    val clipboardPreview: String
)

class DeviceActionManager(private val context: Context) {

    private val tag = "DeviceActionManager"
    private val cameraManager by lazy { context.getSystemService(CameraManager::class.java) }
    private val audioManager by lazy { context.getSystemService(AudioManager::class.java) }
    private val clipboardManager by lazy { context.getSystemService(ClipboardManager::class.java) }
    val contactsHelper by lazy { ContactsHelper(context) }

    private var isTorchOn = false

    fun toggleFlashlight(enable: Boolean? = null): Boolean {
        try {
            val cm = cameraManager ?: return false
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return false

            val targetState = enable ?: !isTorchOn
            cm.setTorchMode(cameraId, targetState)
            isTorchOn = targetState
            vibrate(50)
            return true
        } catch (e: Exception) {
            Log.e(tag, "Flashlight error: ${e.message}")
            return false
        }
    }

    fun isFlashlightActive(): Boolean = isTorchOn

    fun setVolume(percentage: Int): Boolean {
        return try {
            val am = audioManager ?: return false
            val maxVolume = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val targetVolume = (percentage.coerceIn(0, 100) * maxVolume) / 100
            am.setStreamVolume(AudioManager.STREAM_MUSIC, targetVolume, AudioManager.FLAG_SHOW_UI)
            true
        } catch (e: Exception) {
            Log.e(tag, "Set volume error: ${e.message}")
            false
        }
    }

    fun getVolume(): Int {
        return try {
            val am = audioManager ?: return 50
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            if (max > 0) (current * 100) / max else 50
        } catch (e: Exception) {
            50
        }
    }

    // MEDIA PLAYBACK CONTROLS
    fun isMusicPlaying(): Boolean {
        return try {
            if (audioManager?.isMusicActive == true) return true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && audioManager != null) {
                val configs = audioManager.activePlaybackConfigurations
                val isAnyMedia = configs.any {
                    it.audioAttributes?.usage == android.media.AudioAttributes.USAGE_MEDIA ||
                    it.audioAttributes?.usage == android.media.AudioAttributes.USAGE_GAME
                }
                if (isAnyMedia) return true
            }
            false
        } catch (e: Exception) {
            false
        }
    }

    fun pauseMedia(): String {
        return try {
            val isPlaying = isMusicPlaying()
            if (!isPlaying) {
                return "No music or audio is currently playing on the device."
            }
            val am = audioManager
            val down = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE)
            val up = KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE)
            am?.dispatchMediaKeyEvent(down)
            am?.dispatchMediaKeyEvent(up)

            // Also attempt on-screen pause button click if music app is open
            val accessibilityService = AutonomousAccessibilityService.getInstance()
            accessibilityService?.clickMediaButtonOnScreen("pause")

            vibrate(40)
            "Paused current media playback."
        } catch (e: Exception) {
            "Failed to pause media: ${e.message}"
        }
    }

    fun playMedia(): String {
        return try {
            if (isMusicPlaying()) {
                return "Music is already playing on the device."
            }
            val am = audioManager
            val down = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY)
            val up = KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY)
            am?.dispatchMediaKeyEvent(down)
            am?.dispatchMediaKeyEvent(up)

            val accessibilityService = AutonomousAccessibilityService.getInstance()
            accessibilityService?.clickMediaButtonOnScreen("play")

            vibrate(40)
            "Resumed media playback."
        } catch (e: Exception) {
            "Failed to resume media: ${e.message}"
        }
    }

    fun togglePlayPause(): String {
        return try {
            val am = audioManager
            val down = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            val up = KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            am?.dispatchMediaKeyEvent(down)
            am?.dispatchMediaKeyEvent(up)

            vibrate(40)
            "Toggled media play/pause state."
        } catch (e: Exception) {
            "Failed to toggle media: ${e.message}"
        }
    }

    fun nextTrack(): String {
        return try {
            val am = audioManager
            val down = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_NEXT)
            val up = KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_NEXT)
            am?.dispatchMediaKeyEvent(down)
            am?.dispatchMediaKeyEvent(up)

            val accessibilityService = AutonomousAccessibilityService.getInstance()
            accessibilityService?.clickMediaButtonOnScreen("next")

            vibrate(40)
            "Skipped to next media track."
        } catch (e: Exception) {
            "Failed to skip track: ${e.message}"
        }
    }

    fun previousTrack(): String {
        return try {
            val am = audioManager
            val down = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            val up = KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            am?.dispatchMediaKeyEvent(down)
            am?.dispatchMediaKeyEvent(up)

            val accessibilityService = AutonomousAccessibilityService.getInstance()
            accessibilityService?.clickMediaButtonOnScreen("previous")

            vibrate(40)
            "Returned to previous media track."
        } catch (e: Exception) {
            "Failed to skip to previous track: ${e.message}"
        }
    }

    fun stopMedia(): String {
        return try {
            val am = audioManager
            val down = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_STOP)
            val up = KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_STOP)
            am?.dispatchMediaKeyEvent(down)
            am?.dispatchMediaKeyEvent(up)
            vibrate(40)
            "Stopped media playback."
        } catch (e: Exception) {
            "Failed to stop media: ${e.message}"
        }
    }

    fun performWebSearch(query: String): String {
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val webSearchIntent = Intent(Intent.ACTION_WEB_SEARCH).apply {
                putExtra(SearchManager.QUERY, query)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (webSearchIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(webSearchIntent)
                "Initiated Google search for: $query"
            } else {
                val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$encoded")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(browserIntent)
                "Opened Google search for: $query"
            }
        } catch (e: Exception) {
            try {
                val encoded = URLEncoder.encode(query, "UTF-8")
                val fallbackIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$encoded")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallbackIntent)
                "Opened Google search in browser: $query"
            } catch (ex: Exception) {
                "Failed to search web: ${e.message}"
            }
        }
    }

    fun searchYouTube(query: String): String {
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val ytIntent = Intent(Intent.ACTION_SEARCH).apply {
                setPackage("com.google.android.youtube")
                putExtra("query", query)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (ytIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(ytIntent)
                "Searching YouTube for: $query"
            } else {
                val webYtIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$encoded")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(webYtIntent)
                "Opened YouTube search: $query"
            }
        } catch (e: Exception) {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val webYtIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$encoded")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(webYtIntent)
            "Opened YouTube web search: $query"
        }
    }

    fun searchMaps(query: String): String {
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val mapsIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$encoded")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(mapsIntent)
            "Searching Maps for: $query"
        } catch (e: Exception) {
            "Failed to open maps: ${e.message}"
        }
    }

    fun searchPlayStore(query: String): String {
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=$encoded")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (marketIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(marketIntent)
                "Searching Play Store for: $query"
            } else {
                val webPlayIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/search?q=$encoded")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(webPlayIntent)
                "Searching Play Store web: $query"
            }
        } catch (e: Exception) {
            "Failed to search Play Store: ${e.message}"
        }
    }

    fun sendSmsIntent(phoneNumber: String, messageBody: String): String {
        return try {
            val smsIntent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("smsto:$phoneNumber")
                putExtra("sms_body", messageBody)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(smsIntent)
            "Composing SMS to $phoneNumber"
        } catch (e: Exception) {
            "Failed to start SMS: ${e.message}"
        }
    }

    fun openUrl(rawUrl: String): String {
        return try {
            val formatted = if (!rawUrl.startsWith("http://") && !rawUrl.startsWith("https://")) {
                "https://$rawUrl"
            } else rawUrl
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(formatted)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            "Opened URL: $formatted"
        } catch (e: Exception) {
            "Failed to open URL: ${e.message}"
        }
    }

    fun launchAppByName(searchQuery: String): String {
        return try {
            val pm = context.packageManager
            val installedApps = getInstalledApps()
            val cleanQuery = searchQuery.trim().lowercase()

            // 1. Exact or partial match
            var match = installedApps.firstOrNull {
                it.appName.equals(cleanQuery, ignoreCase = true)
            } ?: installedApps.firstOrNull {
                it.appName.contains(cleanQuery, ignoreCase = true) ||
                        it.packageName.contains(cleanQuery, ignoreCase = true)
            }

            // 2. Fuzzy aliases & Category Intents
            if (match == null) {
                when {
                    cleanQuery.contains("camera") || cleanQuery == "cam" || cleanQuery.contains("photo") -> {
                        try {
                            val camIntent = Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            if (camIntent.resolveActivity(pm) != null) {
                                context.startActivity(camIntent)
                                return "Opened Camera"
                            }
                        } catch (_: Exception) {}
                        match = installedApps.firstOrNull { it.packageName.contains("camera") || it.appName.contains("camera", ignoreCase = true) }
                    }
                    cleanQuery.contains("music") || cleanQuery.contains("audio") || cleanQuery.contains("spotify") -> {
                        try {
                            val musicIntent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            if (musicIntent.resolveActivity(pm) != null) {
                                context.startActivity(musicIntent)
                                return "Opened Music Player"
                            }
                        } catch (_: Exception) {}
                        match = installedApps.firstOrNull { it.packageName.contains("music") || it.packageName.contains("spotify") || it.appName.contains("music", ignoreCase = true) }
                    }
                    cleanQuery.contains("gallery") || cleanQuery.contains("photos") -> {
                        try {
                            val galleryIntent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            if (galleryIntent.resolveActivity(pm) != null) {
                                context.startActivity(galleryIntent)
                                return "Opened Gallery / Photos"
                            }
                        } catch (_: Exception) {}
                        match = installedApps.firstOrNull { it.packageName.contains("gallery") || it.packageName.contains("photos") || it.appName.contains("gallery", ignoreCase = true) }
                    }
                    cleanQuery.contains("calculator") || cleanQuery == "calc" -> {
                        try {
                            val calcIntent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            if (calcIntent.resolveActivity(pm) != null) {
                                context.startActivity(calcIntent)
                                return "Opened Calculator"
                            }
                        } catch (_: Exception) {}
                        match = installedApps.firstOrNull { it.packageName.contains("calc") || it.appName.contains("calculator", ignoreCase = true) }
                    }
                    cleanQuery.contains("calendar") -> {
                        try {
                            val calIntent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            if (calIntent.resolveActivity(pm) != null) {
                                context.startActivity(calIntent)
                                return "Opened Calendar"
                            }
                        } catch (_: Exception) {}
                        match = installedApps.firstOrNull { it.packageName.contains("calendar") || it.appName.contains("calendar", ignoreCase = true) }
                    }
                    cleanQuery.contains("clock") || cleanQuery.contains("alarm") -> {
                        try {
                            val alarmIntent = Intent(AlarmClock.ACTION_SHOW_ALARMS).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            if (alarmIntent.resolveActivity(pm) != null) {
                                context.startActivity(alarmIntent)
                                return "Opened Clock & Alarms"
                            }
                        } catch (_: Exception) {}
                        match = installedApps.firstOrNull { it.packageName.contains("clock") || it.packageName.contains("deskclock") || it.appName.contains("clock", ignoreCase = true) }
                    }
                    cleanQuery.contains("mail") || cleanQuery.contains("email") || cleanQuery.contains("gmail") -> {
                        try {
                            val emailIntent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            if (emailIntent.resolveActivity(pm) != null) {
                                context.startActivity(emailIntent)
                                return "Opened Email"
                            }
                        } catch (_: Exception) {}
                        match = installedApps.firstOrNull { it.packageName.contains("gmail") || it.packageName.contains("email") }
                    }
                    cleanQuery.contains("maps") || cleanQuery.contains("navigation") || cleanQuery.contains("gps") -> {
                        try {
                            val mapsIntent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MAPS).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            if (mapsIntent.resolveActivity(pm) != null) {
                                context.startActivity(mapsIntent)
                                return "Opened Maps"
                            }
                        } catch (_: Exception) {}
                        match = installedApps.firstOrNull { it.packageName.contains("maps") || it.appName.contains("maps", ignoreCase = true) }
                    }
                    cleanQuery.contains("files") || cleanQuery.contains("file manager") -> {
                        try {
                            val filesIntent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_FILES).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            if (filesIntent.resolveActivity(pm) != null) {
                                context.startActivity(filesIntent)
                                return "Opened Files"
                            }
                        } catch (_: Exception) {}
                        match = installedApps.firstOrNull { it.packageName.contains("file") || it.packageName.contains("documentsui") }
                    }
                    cleanQuery.contains("google") || cleanQuery.contains("search") -> {
                        match = installedApps.firstOrNull { it.packageName.contains("quicksearchbox") }
                            ?: installedApps.firstOrNull { it.packageName.contains("chrome") }
                            ?: installedApps.firstOrNull { it.appName.contains("google", ignoreCase = true) }
                    }
                    cleanQuery.contains("chrome") || cleanQuery.contains("browser") || cleanQuery.contains("internet") -> {
                        match = installedApps.firstOrNull { it.packageName.contains("chrome") }
                            ?: installedApps.firstOrNull { it.appName.contains("browser", ignoreCase = true) }
                            ?: installedApps.firstOrNull { it.packageName.contains("browser") }
                    }
                    cleanQuery.contains("youtube") -> {
                        match = installedApps.firstOrNull { it.packageName.contains("youtube") }
                    }
                    cleanQuery.contains("message") || cleanQuery.contains("sms") -> {
                        match = installedApps.firstOrNull { it.packageName.contains("messaging") || it.packageName.contains("mms") || it.appName.contains("message", ignoreCase = true) }
                    }
                    cleanQuery.contains("call") || cleanQuery.contains("dialer") || cleanQuery.contains("phone") -> {
                        match = installedApps.firstOrNull { it.packageName.contains("dialer") || it.packageName.contains("phone") }
                    }
                    cleanQuery.contains("contact") -> {
                        try {
                            val contactIntent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CONTACTS).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            if (contactIntent.resolveActivity(pm) != null) {
                                context.startActivity(contactIntent)
                                return "Opened Contacts"
                            }
                        } catch (_: Exception) {}
                        match = installedApps.firstOrNull { it.packageName.contains("contact") }
                    }
                    cleanQuery.contains("whatsapp") -> {
                        match = installedApps.firstOrNull { it.packageName == "com.whatsapp" }
                            ?: installedApps.firstOrNull { it.packageName == "com.whatsapp.w4b" }
                            ?: installedApps.firstOrNull { it.appName.contains("whatsapp", ignoreCase = true) }
                    }
                    cleanQuery.contains("facebook") || cleanQuery == "fb" -> {
                        match = installedApps.firstOrNull { it.packageName == "com.facebook.katana" }
                            ?: installedApps.firstOrNull { it.packageName == "com.facebook.lite" }
                            ?: installedApps.firstOrNull { it.appName.contains("facebook", ignoreCase = true) }
                    }
                    cleanQuery.contains("instagram") || cleanQuery == "ig" -> {
                        match = installedApps.firstOrNull { it.packageName.contains("instagram") }
                    }
                    cleanQuery.contains("setting") -> {
                        openSystemSettings("general")
                        return "Opened Settings"
                    }
                }
            }

            if (match != null) {
                val launchIntent = pm.getLaunchIntentForPackage(match.packageName)
                if (launchIntent != null) {
                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launchIntent)
                    "Launched app: ${match.appName}"
                } else {
                    "Cannot launch ${match.appName}"
                }
            } else {
                // If it's browser / google fallback
                if (cleanQuery.contains("browser") || cleanQuery.contains("google") || cleanQuery.contains("internet")) {
                    val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(browserIntent)
                    "Launched Browser (Google)"
                } else {
                    "No installed app found matching '$searchQuery'"
                }
            }
        } catch (e: Exception) {
            "Failed to launch app: ${e.message}"
        }
    }

    fun getInstalledApps(): List<InstalledAppInfo> {
        return try {
            val pm = context.packageManager
            val packages = pm.getInstalledApplications(0)
            packages.filter {
                (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 ||
                        it.packageName.contains("google") ||
                        it.packageName.contains("camera") ||
                        it.packageName.contains("clock") ||
                        it.packageName.contains("settings") ||
                        it.packageName.contains("chrome") ||
                        it.packageName.contains("youtube") ||
                        it.packageName.contains("whatsapp") ||
                        it.packageName.contains("telegram") ||
                        it.packageName.contains("messaging") ||
                        it.packageName.contains("contacts") ||
                        it.packageName.contains("dialer")
            }.mapNotNull { appInfo ->
                try {
                    val name = pm.getApplicationLabel(appInfo).toString()
                    if (name.isNotBlank()) InstalledAppInfo(name, appInfo.packageName) else null
                } catch (_: Exception) {
                    null
                }
            }.sortedBy { it.appName }
        } catch (e: Throwable) {
            Log.w(tag, "Failed to get installed apps: ${e.message}")
            emptyList()
        }
    }

    fun copyToClipboard(text: String, label: String = "AutonoMous AI"): Boolean {
        return try {
            val clip = ClipData.newPlainText(label, text)
            clipboardManager?.setPrimaryClip(clip)
            vibrate(40)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun clearClipboard(): Boolean {
        return try {
            val clip = ClipData.newPlainText("", "")
            clipboardManager?.setPrimaryClip(clip)
            vibrate(40)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun getClipboardContent(): String {
        return try {
            val clip = clipboardManager?.primaryClip
            if (clip != null && clip.itemCount > 0) {
                clip.getItemAt(0).text?.toString() ?: ""
            } else ""
        } catch (e: Throwable) {
            ""
        }
    }

    fun setAlarmOrTimer(minutesFromNow: Int, message: String): String {
        return setTimerDurationSeconds(totalSeconds = (minutesFromNow.coerceAtLeast(1)) * 60, message = message)
    }

    fun setTimerDurationSeconds(totalSeconds: Int, message: String): String {
        val safeSec = totalSeconds.coerceIn(1, 86_400)
        val formattedDuration = when {
            safeSec < 60 -> "$safeSec second(s)"
            safeSec % 60 == 0 -> "${safeSec / 60} minute(s)"
            else -> "${safeSec / 60}m ${safeSec % 60}s"
        }
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, safeSec)
                putExtra(AlarmClock.EXTRA_MESSAGE, message)
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                "Dispatched timer for $formattedDuration ($message). Note: verify Clock UI if OEM ignores silent background start."
            } else {
                val uiIntent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                    putExtra(AlarmClock.EXTRA_LENGTH, safeSec)
                    putExtra(AlarmClock.EXTRA_MESSAGE, message)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (uiIntent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(uiIntent)
                    "Opened Clock UI prefilled with $formattedDuration ($message) — verify or tap Start on screen."
                } else {
                    "No Clock app available to set timer for $formattedDuration."
                }
            }
        } catch (e: Exception) {
            "Failed to set timer for $formattedDuration: ${e.message}"
        }
    }

    fun setClockAlarm(hour24: Int, minute: Int, message: String = "Alarm", skipUi: Boolean = true): String {
        val h = hour24.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        val formattedTime = String.format(
            Locale.getDefault(),
            "%d:%02d %s",
            when {
                h == 0 -> 12
                h > 12 -> h - 12
                else -> h
            },
            m,
            if (h >= 12) "PM" else "AM"
        )
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, h)
                putExtra(AlarmClock.EXTRA_MINUTES, m)
                putExtra(AlarmClock.EXTRA_MESSAGE, message)
                putExtra(AlarmClock.EXTRA_SKIP_UI, skipUi)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                "Set alarm for $formattedTime ($message)"
            } else {
                // Fallback without SKIP_UI in case Clock app prefers showing UI
                val fallback = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_HOUR, h)
                    putExtra(AlarmClock.EXTRA_MINUTES, m)
                    putExtra(AlarmClock.EXTRA_MESSAGE, message)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
                "Opened Clock to set alarm for $formattedTime ($message)"
            }
        } catch (e: Exception) {
            "Failed to set alarm for $formattedTime: ${e.message}"
        }
    }

    fun openWhatsAppMessage(contactOrPhone: String, message: String): String {
        val trimmed = contactOrPhone.trim()
        val resolvedPhone = if (trimmed.count { it.isDigit() } >= 6) {
            trimmed.filter { it.isDigit() }
        } else {
            val match = contactsHelper.searchContacts(trimmed, limit = 1).firstOrNull()
            match?.phoneNumber?.filter { it.isDigit() } ?: ""
        }

        val pm = context.packageManager
        val waPkg = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { pkg ->
            try {
                pm.getPackageInfo(pkg, 0)
                true
            } catch (_: Exception) {
                false
            }
        }

        return try {
            if (resolvedPhone.isNotBlank()) {
                val encodedMsg = URLEncoder.encode(message, "UTF-8")
                val uri = Uri.parse("https://api.whatsapp.com/send?phone=$resolvedPhone&text=$encodedMsg")
                val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                    if (waPkg != null) setPackage(waPkg)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                "Opened WhatsApp chat for '$contactOrPhone' with message prefilled. Tap Send (or let AI tap Send) to deliver."
            } else {
                // Fallback: launch WhatsApp so AI can search the contact directly on screen
                val launchRes = launchAppByName("WhatsApp")
                "Could not find phone number for '$contactOrPhone' in contacts. $launchRes so AI can search and message '$contactOrPhone' on screen."
            }
        } catch (e: Exception) {
            "Failed to open WhatsApp chat: ${e.message}"
        }
    }

    fun isInPhoneCall(): Boolean {
        return try {
            val am = audioManager ?: return false
            am.mode == AudioManager.MODE_IN_CALL ||
                am.mode == AudioManager.MODE_IN_COMMUNICATION ||
                am.mode == AudioManager.MODE_RINGTONE ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    am.mode == AudioManager.MODE_CALL_SCREENING)
        } catch (_: Exception) {
            false
        }
    }

    fun getCurrentCallModeName(): String {
        return try {
            when (audioManager?.mode) {
                AudioManager.MODE_IN_CALL -> "IN_CALL"
                AudioManager.MODE_IN_COMMUNICATION -> "IN_VOIP_CALL"
                AudioManager.MODE_RINGTONE -> "RINGING"
                else -> "IDLE"
            }
        } catch (_: Exception) {
            "IDLE"
        }
    }

    enum class AccessibilityState {
        ACTIVE,
        ENABLED_RECONNECTING,
        DISABLED
    }

    // ACCESSIBILITY UI AUTOMATION
    fun isAccessibilityEnabled(): Boolean {
        return AutonomousAccessibilityService.isServiceRunning()
    }

    fun isAccessibilitySettingEnabled(): Boolean {
        val expectedComponent = ComponentName(context, AutonomousAccessibilityService::class.java)
        val fullName = expectedComponent.flattenToString()
        val shortName = expectedComponent.flattenToShortString()

        try {
            val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            val enabledList = am?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            if (enabledList?.any {
                    val si = it.resolveInfo?.serviceInfo
                    si?.packageName == context.packageName &&
                        si.name == AutonomousAccessibilityService::class.java.name
                } == true
            ) {
                return true
            }
        } catch (_: Exception) {}

        return try {
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val splitter = TextUtils.SimpleStringSplitter(':')
            splitter.setString(enabledServices)
            while (splitter.hasNext()) {
                val item = splitter.next()
                if (item.equals(fullName, ignoreCase = true) ||
                    item.equals(shortName, ignoreCase = true) ||
                    item.endsWith("/${AutonomousAccessibilityService::class.java.name}", ignoreCase = true)
                ) {
                    return true
                }
            }
            false
        } catch (_: Exception) {
            false
        }
    }

    fun getAccessibilityState(): AccessibilityState = when {
        AutonomousAccessibilityService.isServiceRunning() -> AccessibilityState.ACTIVE
        isAccessibilitySettingEnabled() -> AccessibilityState.ENABLED_RECONNECTING
        else -> AccessibilityState.DISABLED
    }

    fun openAccessibilitySettings() {
        val componentStr = ComponentName(context, AutonomousAccessibilityService::class.java).flattenToString()
        try {
            val bundle = Bundle().apply {
                putString(":settings:fragment_args_key", componentStr)
            }
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                putExtra(":settings:fragment_args_key", componentStr)
                putExtra(":settings:show_fragment_args", bundle)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            val fallback = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        }
    }

    fun openAppInfoSettings() {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e(tag, "Failed to open App Info settings: ${e.message}")
        }
    }

    fun openSystemSettings(type: String): String {
        return try {
            val action = when (type.lowercase()) {
                "wifi", "network", "internet" -> Settings.ACTION_WIFI_SETTINGS
                "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
                "display", "brightness" -> Settings.ACTION_DISPLAY_SETTINGS
                "sound", "volume", "audio" -> Settings.ACTION_SOUND_SETTINGS
                "apps", "applications" -> Settings.ACTION_APPLICATION_SETTINGS
                "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
                "date", "time" -> Settings.ACTION_DATE_SETTINGS
                "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
                "developer" -> Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS
                else -> Settings.ACTION_SETTINGS
            }
            val intent = Intent(action).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            "Opened $type settings"
        } catch (e: Exception) {
            "Failed to open settings: ${e.message}"
        }
    }

    fun typeIntoScreenInput(targetField: String?, textToType: String, append: Boolean = false): String {
        val service = AutonomousAccessibilityService.getInstance()
            ?: return "Accessibility Service is not enabled. Please enable it in Settings to allow AI to type into apps."

        val success = service.typeTextIntoInput(targetField, textToType, submitAfter = false, append = append)
        return if (success) {
            vibrate(30)
            if (append) {
                "Appended continuation text into ${targetField ?: "active input field"} (not sent)."
            } else {
                "Typed \"$textToType\" into ${targetField ?: "active input field"}."
            }
        } else {
            "Could not find matching editable input field on screen."
        }
    }

    fun typeAndSubmitScreenInput(targetField: String?, textToType: String, append: Boolean = false): String {
        val service = AutonomousAccessibilityService.getInstance()
            ?: return "Accessibility Service is not enabled. Please enable it in Settings to allow AI to type into apps."

        val success = service.typeTextIntoInput(targetField, textToType, submitAfter = true, append = append)
        return if (success) {
            vibrate(30)
            "Typed \"$textToType\" and triggered submit."
        } else {
            "Could not find editable field to type and submit."
        }
    }

    fun focusScreenInput(targetField: String? = null): String {
        val service = AutonomousAccessibilityService.getInstance()
            ?: return "Accessibility Service is not enabled."
        val success = service.focusInput(targetField)
        return if (success) {
            vibrate(30)
            "Focused active input field on screen."
        } else {
            "Could not find editable input field on screen."
        }
    }

    fun submitOrSendScreenInput(): String {
        val service = AutonomousAccessibilityService.getInstance()
            ?: return "Accessibility Service is not enabled."
        val success = service.submitOrSend()
        return if (success) {
            vibrate(30)
            "Triggered send/submit button."
        } else {
            "Could not find send/submit button on screen."
        }
    }

    fun clearScreenInput(targetField: String? = null): String {
        val service = AutonomousAccessibilityService.getInstance()
            ?: return "Accessibility Service is not enabled. Enable it in Settings to clear inputs."

        val success = service.clearInput(targetField)
        return if (success) {
            vibrate(40)
            "Cleared text in ${targetField ?: "active input field"}."
        } else {
            "Could not find input field to clear on screen."
        }
    }

    fun clickScreenButton(targetLabelOrId: String): String {
        val service = AutonomousAccessibilityService.getInstance()
            ?: return "Accessibility Service is not enabled. Please enable it in Settings to allow AI to tap buttons."

        val success = service.clickElement(targetLabelOrId)
        return if (success) {
            vibrate(50)
            "Tapped on button: \"$targetLabelOrId\""
        } else {
            // Try first button as fallback
            val firstBtn = service.clickFirstButton()
            if (firstBtn) {
                vibrate(50)
                "Tapped primary available button on screen."
            } else {
                "Could not find clickable element matching \"$targetLabelOrId\"."
            }
        }
    }

    fun scrollScreen(direction: String = "DOWN"): String {
        val service = AutonomousAccessibilityService.getInstance()
            ?: return "Accessibility Service is not enabled. Please enable it in Settings to allow AI to scroll."

        val isDown = direction.equals("DOWN", ignoreCase = true) || direction.equals("FORWARD", ignoreCase = true)
        val success = service.scroll(forward = isDown)
        return if (success) {
            vibrate(30)
            "Scrolled screen $direction."
        } else {
            "Could not scroll screen in direction $direction."
        }
    }

    fun scrollToBottom(): String {
        val service = AutonomousAccessibilityService.getInstance()
            ?: return "Accessibility Service is not enabled. Please enable it in Settings."

        val success = service.scrollToBottom()
        return if (success) {
            vibrate(40)
            "Scrolled to bottom of the active screen."
        } else {
            "Could not scroll to bottom."
        }
    }

    fun scrollToTop(): String {
        val service = AutonomousAccessibilityService.getInstance()
            ?: return "Accessibility Service is not enabled. Please enable it in Settings."

        val success = service.scrollToTop()
        return if (success) {
            vibrate(40)
            "Scrolled to top of the active screen."
        } else {
            "Could not scroll to top."
        }
    }

    fun openRecentApps(): String {
        val service = AutonomousAccessibilityService.getInstance()
            ?: return "Accessibility Service is not enabled. Enable it in Settings to control system navigation."

        val success = service.openRecentApps()
        return if (success) {
            vibrate(40)
            "Opened recent apps overview."
        } else "Failed to open recent apps."
    }

    fun goHome(): String {
        val service = AutonomousAccessibilityService.getInstance()
            ?: return "Accessibility Service is not enabled."
        val success = service.goHome()
        return if (success) {
            vibrate(30)
            "Navigated to Home screen."
        } else "Failed to return home."
    }

    fun goBack(): String {
        val service = AutonomousAccessibilityService.getInstance()
            ?: return "Accessibility Service is not enabled."
        val success = service.goBack()
        return if (success) {
            vibrate(30)
            "Pressed system Back button."
        } else "Failed to press back."
    }

    fun openNotifications(): String {
        val service = AutonomousAccessibilityService.getInstance()
            ?: return "Accessibility Service is not enabled."
        val success = service.openNotifications()
        return if (success) "Opened notification shade." else "Failed to open notifications."
    }

    fun openQuickSettings(): String {
        val service = AutonomousAccessibilityService.getInstance()
            ?: return "Accessibility Service is not enabled."
        val success = service.openQuickSettings()
        return if (success) "Opened Quick Settings tiles." else "Failed to open quick settings."
    }

    fun takeScreenshot(): String {
        val service = AutonomousAccessibilityService.getInstance()
            ?: return "Accessibility Service is not enabled."
        val success = service.takeScreenshot()
        return if (success) "Captured system screenshot." else "Failed to capture screenshot."
    }

    fun lockScreen(): String {
        val service = AutonomousAccessibilityService.getInstance()
            ?: return "Accessibility Service is not enabled."
        val success = service.lockScreen()
        return if (success) "Locked device screen." else "Failed to lock screen."
    }

    // CONTACT SEARCH & DIALER
    fun searchAndFormatContacts(query: String): String {
        val contacts = contactsHelper.searchContacts(query, limit = 5)
        if (contacts.isEmpty()) {
            return if (!contactsHelper.hasContactsPermission()) {
                "Contacts permission is not granted. Please allow Contacts permission to search your contacts."
            } else {
                "No contacts found matching \"$query\"."
            }
        }
        val formatted = contacts.joinToString("\n") { "• ${it.name}: ${it.phoneNumber}" }
        return "Found ${contacts.size} contact(s):\n$formatted"
    }

    fun callOrDialContact(query: String): String {
        val contacts = contactsHelper.searchContacts(query, limit = 1)
        if (contacts.isNotEmpty()) {
            val contact = contacts.first()
            val (ok, msg) = contactsHelper.placeCall(contact.phoneNumber)
            return if (ok) "Calling ${contact.name} (${contact.phoneNumber}) — $msg"
            else "Failed to call ${contact.name}: $msg"
        }

        // Check if query itself is a phone number
        if (query.count { it.isDigit() } >= 3) {
            val (ok, msg) = contactsHelper.placeCall(query)
            return if (ok) msg else "Failed to call $query: $msg"
        }

        return if (!contactsHelper.hasContactsPermission()) {
            "Contacts permission not granted. Please grant Contacts permission so I can call \"$query\"."
        } else {
            "Could not find contact matching \"$query\"."
        }
    }

    fun createDefaultTelemetry(): DeviceTelemetry {
        return DeviceTelemetry(
            batteryPercent = 85,
            isCharging = false,
            ramUsedMb = 2048,
            ramTotalMb = 4096,
            storageFreeGb = 32.0,
            storageTotalGb = 64.0,
            networkType = "Online",
            isNetworkConnected = true,
            formattedTime = SimpleDateFormat("EEEE, MMM d, h:mm a", Locale.getDefault()).format(Date())
        )
    }

    fun createDefaultDiagnostic(): DeviceBtsDiagnostic {
        val tel = createDefaultTelemetry()
        return DeviceBtsDiagnostic(
            osVersion = "Android ${Build.VERSION.RELEASE}",
            apiLevel = Build.VERSION.SDK_INT,
            deviceModel = Build.MODEL,
            manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() },
            uptimeFormatted = "1h 00m",
            batteryHealth = "Good / Optimal",
            batteryVoltageMv = 3850,
            batteryTempCelsius = 28.0f,
            isCharging = tel.isCharging,
            batteryPercent = tel.batteryPercent,
            ramUsedMb = tel.ramUsedMb,
            ramTotalMb = tel.ramTotalMb,
            ramFreeMb = tel.ramTotalMb - tel.ramUsedMb,
            isLowMemory = false,
            storageFreeGb = tel.storageFreeGb,
            storageTotalGb = tel.storageTotalGb,
            networkType = tel.networkType,
            isNetworkConnected = tel.isNetworkConnected,
            volumeMusicPct = 50,
            volumeRingPct = 50,
            volumeAlarmPct = 50,
            volumeNotificationPct = 50,
            isAccessibilityActive = false,
            activeScreenPackage = "com.aistudio.autonomousai.hbcrhg",
            activeScreenSummary = "AutonoMous AI Initialized",
            installedAppsCount = 0,
            clipboardPreview = "(ready)"
        )
    }

    fun getTelemetry(): DeviceTelemetry {
        return try {
            // Battery
            val batteryIntent = try {
                context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            } catch (_: Throwable) {
                null
            }
            val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            val batteryPct = if (level >= 0 && scale > 0) (level * 100 / scale) else 80
            val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL

            // Memory (RAM)
            var totalRamMb = 4096L
            var usedRamMb = 2048L
            try {
                val actManager = context.getSystemService(ActivityManager::class.java)
                val memoryInfo = ActivityManager.MemoryInfo()
                actManager?.getMemoryInfo(memoryInfo)
                totalRamMb = (memoryInfo.totalMem / (1024 * 1024))
                val availRamMb = (memoryInfo.availMem / (1024 * 1024))
                usedRamMb = totalRamMb - availRamMb
            } catch (_: Throwable) {}

            // Storage
            var totalStorageGb = 64.0
            var freeStorageGb = 32.0
            try {
                val stat = StatFs(Environment.getDataDirectory().path)
                val blockSize = stat.blockSizeLong
                val totalBlocks = stat.blockCountLong
                val availBlocks = stat.availableBlocksLong
                totalStorageGb = (totalBlocks * blockSize) / (1024.0 * 1024.0 * 1024.0)
                freeStorageGb = (availBlocks * blockSize) / (1024.0 * 1024.0 * 1024.0)
            } catch (_: Throwable) {}

            // Network
            var isConnected = true
            var netType = "Connected"
            try {
                val connManager = context.getSystemService(ConnectivityManager::class.java)
                val activeNetwork = connManager?.activeNetwork
                val caps = connManager?.getNetworkCapabilities(activeNetwork)
                isConnected = caps != null && (
                        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                        )
                netType = when {
                    caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "Wi-Fi 5G/6"
                    caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "Cellular LTE/5G"
                    caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> "Ethernet"
                    isConnected -> "Connected"
                    else -> "Offline"
                }
            } catch (_: Throwable) {}

            val formattedTime = SimpleDateFormat("EEEE, MMM d, h:mm a", Locale.getDefault()).format(Date())

            DeviceTelemetry(
                batteryPercent = batteryPct,
                isCharging = isCharging,
                ramUsedMb = usedRamMb,
                ramTotalMb = totalRamMb,
                storageFreeGb = String.format(Locale.US, "%.1f", freeStorageGb).toDoubleOrNull() ?: freeStorageGb,
                storageTotalGb = String.format(Locale.US, "%.1f", totalStorageGb).toDoubleOrNull() ?: totalStorageGb,
                networkType = netType,
                isNetworkConnected = isConnected,
                formattedTime = formattedTime
            )
        } catch (e: Throwable) {
            Log.w(tag, "getTelemetry error: ${e.message}")
            createDefaultTelemetry()
        }
    }

    fun getBtsDiagnostic(): DeviceBtsDiagnostic {
        return try {
            val telemetry = getTelemetry()

            // Battery extras
            val batteryIntent = try {
                context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            } catch (_: Throwable) {
                null
            }
            val voltageMv = batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 3850) ?: 3850
            val tempRaw = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 280) ?: 280
            val tempCelsius = tempRaw / 10.0f
            val healthInt = batteryIntent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_GOOD) ?: BatteryManager.BATTERY_HEALTH_GOOD
            val healthStr = when (healthInt) {
                BatteryManager.BATTERY_HEALTH_GOOD -> "Good / Optimal"
                BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheated"
                BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
                BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Overvoltage"
                else -> "Normal"
            }

            // Memory info
            var freeRamMb = telemetry.ramTotalMb - telemetry.ramUsedMb
            var isLowMem = false
            try {
                val actManager = context.getSystemService(ActivityManager::class.java)
                val memoryInfo = ActivityManager.MemoryInfo()
                actManager?.getMemoryInfo(memoryInfo)
                freeRamMb = memoryInfo.availMem / (1024 * 1024)
                isLowMem = memoryInfo.lowMemory
            } catch (_: Throwable) {}

            // Uptime
            val uptimeMillis = SystemClock.elapsedRealtime()
            val hours = (uptimeMillis / (1000 * 60 * 60)).toInt()
            val mins = ((uptimeMillis / (1000 * 60)) % 60).toInt()
            val uptimeFormatted = "${hours}h ${mins}m"

            // Audio streams
            var musicPct = 50
            var ringPct = 50
            var alarmPct = 50
            var notifPct = 50
            try {
                val am = audioManager
                val maxMusic = am?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15
                val curMusic = am?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 8
                musicPct = if (maxMusic > 0) (curMusic * 100) / maxMusic else 50

                val maxRing = am?.getStreamMaxVolume(AudioManager.STREAM_RING) ?: 15
                val curRing = am?.getStreamVolume(AudioManager.STREAM_RING) ?: 8
                ringPct = if (maxRing > 0) (curRing * 100) / maxRing else 50

                val maxAlarm = am?.getStreamMaxVolume(AudioManager.STREAM_ALARM) ?: 15
                val curAlarm = am?.getStreamVolume(AudioManager.STREAM_ALARM) ?: 8
                alarmPct = if (maxAlarm > 0) (curAlarm * 100) / maxAlarm else 50

                val maxNotif = am?.getStreamMaxVolume(AudioManager.STREAM_NOTIFICATION) ?: 15
                val curNotif = am?.getStreamVolume(AudioManager.STREAM_NOTIFICATION) ?: 8
                notifPct = if (maxNotif > 0) (curNotif * 100) / maxNotif else 50
            } catch (_: Throwable) {}

            // Accessibility & Screen
            val isA11yActive = isAccessibilityEnabled()
            val activePkg = AutonomousAccessibilityService.currentActivePackage.value
            val screenSummary = try {
                AutonomousAccessibilityService.getInstance()?.getScreenSummary() ?: "No active window inspection"
            } catch (_: Throwable) {
                "No active window inspection"
            }

            val appsCount = getInstalledApps().size
            val clip = getClipboardContent()
            val clipPreview = if (clip.length > 40) clip.take(40) + "..." else clip.ifBlank { "(empty)" }

            DeviceBtsDiagnostic(
                osVersion = "Android ${Build.VERSION.RELEASE}",
                apiLevel = Build.VERSION.SDK_INT,
                deviceModel = Build.MODEL,
                manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() },
                uptimeFormatted = uptimeFormatted,
                batteryHealth = healthStr,
                batteryVoltageMv = voltageMv,
                batteryTempCelsius = tempCelsius,
                isCharging = telemetry.isCharging,
                batteryPercent = telemetry.batteryPercent,
                ramUsedMb = telemetry.ramUsedMb,
                ramTotalMb = telemetry.ramTotalMb,
                ramFreeMb = freeRamMb,
                isLowMemory = isLowMem,
                storageFreeGb = telemetry.storageFreeGb,
                storageTotalGb = telemetry.storageTotalGb,
                networkType = telemetry.networkType,
                isNetworkConnected = telemetry.isNetworkConnected,
                volumeMusicPct = musicPct,
                volumeRingPct = ringPct,
                volumeAlarmPct = alarmPct,
                volumeNotificationPct = notifPct,
                isAccessibilityActive = isA11yActive,
                activeScreenPackage = activePkg,
                activeScreenSummary = screenSummary,
                installedAppsCount = appsCount,
                clipboardPreview = clipPreview
            )
        } catch (e: Throwable) {
            Log.w(tag, "getBtsDiagnostic error: ${e.message}")
            createDefaultDiagnostic()
        }
    }

    fun vibrate(durationMillis: Long = 50) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = context.getSystemService(VibratorManager::class.java)
                vibratorManager?.defaultVibrator?.vibrate(
                    VibrationEffect.createOneShot(durationMillis, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val vibrator = context.getSystemService(Vibrator::class.java)
                vibrator?.vibrate(
                    VibrationEffect.createOneShot(durationMillis, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                @Suppress("DEPRECATION")
                vibrator?.vibrate(durationMillis)
            }
        } catch (e: Exception) {
            Log.e(tag, "Vibration failed: ${e.message}")
        }
    }
}
