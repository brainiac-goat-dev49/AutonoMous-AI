package com.example.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.example.device.AttachmentManager
import com.example.device.MicSessionCoordinator
import com.example.service.AutonomousOverlayService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Translucent helper Activity used by the floating HUD overlay to launch the
 * zero-permission Android Photo Picker or Storage Access Framework document picker
 * without requiring broad storage permissions.
 */
class AttachmentPickerActivity : ComponentActivity() {

    companion object {
        const val EXTRA_PICK_MODE = "extra_pick_mode"
        const val MODE_IMAGE = "IMAGE"
        const val MODE_FILE = "FILE"

        fun launch(context: Context, mode: String) {
            val intent = Intent(context, AttachmentPickerActivity::class.java).apply {
                putExtra(EXTRA_PICK_MODE, mode)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
            context.startActivity(intent)
        }
    }

    private val photoPickerLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        handleSelectedUri(uri)
    }

    private val documentPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        handleSelectedUri(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MicSessionCoordinator.setAttachmentPickerOpen(true)

        // Launch picker on first creation only (not after config change)
        if (savedInstanceState == null) {
            val mode = intent?.getStringExtra(EXTRA_PICK_MODE) ?: MODE_IMAGE
            try {
                if (mode == MODE_FILE) {
                    documentPickerLauncher.launch(
                        arrayOf(
                            "application/pdf",
                            "text/*",
                            "application/json",
                            "application/xml",
                            "image/*",
                            "*/*"
                        )
                    )
                } else {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
            } catch (e: Exception) {
                Toast.makeText(this, "Unable to open picker: ${e.message}", Toast.LENGTH_SHORT).show()
                finishAndRestoreOverlay()
            }
        }
    }

    private fun handleSelectedUri(uri: Uri?) {
        if (uri == null) {
            finishAndRestoreOverlay()
            return
        }

        lifecycleScope.launch {
            val attachment = withContext(Dispatchers.IO) {
                AttachmentManager.loadFromUri(this@AttachmentPickerActivity, uri)
            }
            if (attachment != null) {
                AttachmentManager.setAttachment(attachment)
                Toast.makeText(
                    this@AttachmentPickerActivity,
                    "Attached: ${attachment.displayName}",
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                Toast.makeText(
                    this@AttachmentPickerActivity,
                    "Could not read selected file",
                    Toast.LENGTH_SHORT
                ).show()
            }
            finishAndRestoreOverlay()
        }
    }

    private fun finishAndRestoreOverlay() {
        MicSessionCoordinator.setAttachmentPickerOpen(false)
        AutonomousOverlayService.showOverlay(applicationContext)
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    override fun onDestroy() {
        super.onDestroy()
        MicSessionCoordinator.setAttachmentPickerOpen(false)
    }
}
