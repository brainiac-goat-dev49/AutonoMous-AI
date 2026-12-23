package com.example.device

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.util.Locale

data class PendingAttachment(
    val uri: Uri?,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long = 0L,
    val bitmap: Bitmap? = null,
    val textContent: String? = null,
    val rawBytes: ByteArray? = null
) {
    val isImage: Boolean get() = mimeType.startsWith("image/", ignoreCase = true) || bitmap != null

    val formattedSize: String
        get() = when {
            sizeBytes <= 0L -> if (isImage) "Image" else "File"
            sizeBytes < 1024L -> "${sizeBytes} B"
            sizeBytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", sizeBytes / 1024f)
            else -> String.format(Locale.US, "%.1f MB", sizeBytes / (1024f * 1024f))
        }
}

/**
 * Shared state holding a user-selected attachment from the zero-permission Android
 * Photo Picker or Storage Access Framework picker so the overlay HUD can preview and
 * send real images/files to the AI core.
 */
object AttachmentManager {
    private const val TAG = "AttachmentManager"
    private const val MAX_IMAGE_DIM = 1280
    private const val MAX_TEXT_BYTES = 120 * 1024
    private const val MAX_BINARY_BYTES = 4 * 1024 * 1024

    private val _pendingAttachment = MutableStateFlow<PendingAttachment?>(null)
    val pendingAttachment: StateFlow<PendingAttachment?> = _pendingAttachment.asStateFlow()

    fun setAttachment(attachment: PendingAttachment?) {
        _pendingAttachment.value = attachment
    }

    fun clear() {
        _pendingAttachment.value = null
    }

    fun loadFromUri(context: Context, uri: Uri): PendingAttachment? {
        return try {
            val cr = context.contentResolver
            val mimeType = cr.getType(uri) ?: "application/octet-stream"
            var displayName = "attachment"
            var sizeBytes = 0L

            cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        displayName = cursor.getString(nameIdx)
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        sizeBytes = cursor.getLong(sizeIdx)
                    }
                }
            }

            when {
                mimeType.startsWith("image/", ignoreCase = true) -> {
                    val bmp = decodeSampledBitmap(context, uri, MAX_IMAGE_DIM)
                    PendingAttachment(
                        uri = uri,
                        displayName = displayName,
                        mimeType = mimeType,
                        sizeBytes = sizeBytes,
                        bitmap = bmp
                    )
                }

                isTextLike(mimeType, displayName) -> {
                    val textBytes = cr.openInputStream(uri)?.use { stream ->
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(8192)
                        var total = 0
                        while (total < MAX_TEXT_BYTES) {
                            val read = stream.read(buf, 0, minOf(buf.size, MAX_TEXT_BYTES - total))
                            if (read == -1) break
                            out.write(buf, 0, read)
                            total += read
                        }
                        out.toByteArray()
                    }
                    val text = textBytes?.toString(Charsets.UTF_8)
                    PendingAttachment(
                        uri = uri,
                        displayName = displayName,
                        mimeType = if (mimeType == "application/octet-stream") "text/plain" else mimeType,
                        sizeBytes = if (sizeBytes > 0) sizeBytes else (textBytes?.size?.toLong() ?: 0L),
                        textContent = text
                    )
                }

                else -> {
                    val bytes = cr.openInputStream(uri)?.use { stream ->
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(16384)
                        var total = 0
                        while (total < MAX_BINARY_BYTES) {
                            val read = stream.read(buf, 0, minOf(buf.size, MAX_BINARY_BYTES - total))
                            if (read == -1) break
                            out.write(buf, 0, read)
                            total += read
                        }
                        out.toByteArray()
                    }
                    PendingAttachment(
                        uri = uri,
                        displayName = displayName,
                        mimeType = mimeType,
                        sizeBytes = if (sizeBytes > 0) sizeBytes else (bytes?.size?.toLong() ?: 0L),
                        rawBytes = bytes
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load attachment from URI: ${e.message}", e)
            null
        }
    }

    private fun isTextLike(mimeType: String, displayName: String): Boolean {
        val lowerMime = mimeType.lowercase(Locale.ROOT)
        if (lowerMime.startsWith("text/")) return true
        if (lowerMime.contains("json") || lowerMime.contains("xml") || lowerMime.contains("csv") || lowerMime.contains("javascript")) {
            return true
        }
        val lowerName = displayName.lowercase(Locale.ROOT)
        val textExts = listOf(".txt", ".md", ".csv", ".json", ".xml", ".kt", ".java", ".py", ".js", ".ts", ".html", ".css", ".yml", ".yaml", ".log", ".gradle")
        return textExts.any { lowerName.endsWith(it) }
    }

    private fun decodeSampledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, boundsOpts)
            }
            var sampleSize = 1
            val maxSide = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
            while (maxSide / sampleSize > maxDim) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode bitmap: ${e.message}", e)
            null
        }
    }
}
