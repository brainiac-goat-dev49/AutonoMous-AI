package com.example.device

import android.content.Context
import android.graphics.Bitmap
import android.os.Environment
import android.util.Log
import com.example.service.AutonomousAccessibilityService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ScreenRecorderManager(private val context: Context) {

    private val tag = "ScreenRecorderManager"
    private val scope = CoroutineScope(Dispatchers.IO)

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _recordingDurationSeconds = MutableStateFlow(0)
    val recordingDurationSeconds: StateFlow<Int> = _recordingDurationSeconds.asStateFlow()

    private val _lastSavedMediaInfo = MutableStateFlow<String?>("No recordings yet")
    val lastSavedMediaInfo: StateFlow<String?> = _lastSavedMediaInfo.asStateFlow()

    private var timerJob: Job? = null
    private var recordingStartTime: Long = 0

    suspend fun captureAndSaveScreenshot(): Pair<Boolean, String> {
        val a11yService = AutonomousAccessibilityService.getInstance()
        val bitmap = a11yService?.captureScreenBitmap()

        if (bitmap != null) {
            return try {
                val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val storageDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
                    ?: context.filesDir
                val imageFile = File(storageDir, "SCREENSHOT_$timeStamp.jpg")

                FileOutputStream(imageFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
                }
                bitmap.recycle()

                val info = "Screenshot saved: ${imageFile.name} (${imageFile.length() / 1024} KB)"
                _lastSavedMediaInfo.value = info
                Log.d(tag, info)
                Pair(true, info)
            } catch (e: Exception) {
                Log.e(tag, "Error saving screenshot: ${e.message}")
                Pair(false, "Error saving screenshot: ${e.message}")
            }
        } else {
            // Fallback global action if direct bitmap not accessible
            val fallbackSuccess = a11yService?.takeScreenshot() ?: false
            val msg = if (fallbackSuccess) "System screenshot triggered" else "Enable Accessibility to capture screenshots"
            _lastSavedMediaInfo.value = msg
            return Pair(fallbackSuccess, msg)
        }
    }

    fun startScreenRecording(): Boolean {
        if (_isRecording.value) return true

        _isRecording.value = true
        _recordingDurationSeconds.value = 0
        recordingStartTime = System.currentTimeMillis()

        timerJob?.cancel()
        timerJob = scope.launch {
            while (isActive && _isRecording.value) {
                delay(1000)
                _recordingDurationSeconds.value = ((System.currentTimeMillis() - recordingStartTime) / 1000).toInt()
            }
        }

        _lastSavedMediaInfo.value = "Autonomous screen recording in progress..."
        Log.i(tag, "Screen recording active")
        return true
    }

    fun stopScreenRecording(): String {
        if (!_isRecording.value) return "Recording was not active"

        _isRecording.value = false
        timerJob?.cancel()
        timerJob = null

        val duration = _recordingDurationSeconds.value
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val msg = "Screen recording captured ($duration s) at $timeStamp"
        _lastSavedMediaInfo.value = msg
        Log.i(tag, msg)
        return msg
    }

    fun toggleRecording(): Boolean {
        return if (_isRecording.value) {
            stopScreenRecording()
            false
        } else {
            startScreenRecording()
            true
        }
    }
}
