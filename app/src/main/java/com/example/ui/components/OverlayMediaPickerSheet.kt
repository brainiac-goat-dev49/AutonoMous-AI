package com.example.ui.components

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Environment
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.device.PendingAttachment
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkBorder
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceHighlight
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private data class RecentCapture(
    val file: File,
    val thumbnail: Bitmap
)

/**
 * In-HUD Media Picker Sheet. Keeps selection directly inside the HUD with:
 * - Capture Screen Now (hides HUD momentarily for clean capture)
 * - Recent App Captures (zero-permission app-specific PICTURES directory)
 * - Paste from Clipboard (text snippets)
 * - Browse Photos / Browse Files (hands off to zero-permission Photo Picker / SAF and restores HUD on same session)
 */
@Composable
fun OverlayMediaPickerSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    onCaptureScreenNow: () -> Unit,
    onAttachPending: (PendingAttachment) -> Unit,
    onBrowsePhotos: () -> Unit,
    onBrowseFiles: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var recentCaptures by remember { mutableStateOf<List<RecentCapture>>(emptyList()) }

    LaunchedEffect(visible) {
        if (visible) {
            recentCaptures = withContext(Dispatchers.IO) {
                loadRecentAppCaptures(context)
            }
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(),
        modifier = modifier
    ) {
        Surface(
            color = DarkSurface.copy(alpha = 0.98f),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 20.dp, bottomEnd = 20.dp),
            border = BorderStroke(1.dp, DarkBorder),
            shadowElevation = 24.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .testTag("hud_media_picker_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Add to Chat",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        ),
                        color = TextPrimary
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close media picker",
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Quick actions grid (in-HUD instant actions)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MediaActionTile(
                        icon = Icons.Default.Screenshot,
                        label = "Capture Screen",
                        tint = CyanPrimary,
                        onClick = {
                            onDismiss()
                            onCaptureScreenNow()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("media_capture_screen")
                    )

                    MediaActionTile(
                        icon = Icons.Default.ContentPaste,
                        label = "Paste Clipboard",
                        tint = EmeraldSuccess,
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                            if (clipText.isNotBlank()) {
                                onAttachPending(
                                    PendingAttachment(
                                        uri = null,
                                        displayName = "clipboard.txt",
                                        mimeType = "text/plain",
                                        sizeBytes = clipText.toByteArray().size.toLong(),
                                        textContent = clipText
                                    )
                                )
                                onDismiss()
                            } else {
                                Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("media_paste_clipboard")
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MediaActionTile(
                        icon = Icons.Default.Image,
                        label = "Browse Photos",
                        tint = PurpleAccent,
                        onClick = {
                            onDismiss()
                            onBrowsePhotos()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("media_browse_photos")
                    )

                    MediaActionTile(
                        icon = Icons.Default.Description,
                        label = "Browse Files",
                        tint = Color(0xFFF59E0B),
                        onClick = {
                            onDismiss()
                            onBrowseFiles()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("media_browse_files")
                    )
                }

                // Recent In-App Captures strip (zero storage permissions!)
                if (recentCaptures.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Recent Captures",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        ),
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(recentCaptures, key = { it.file.absolutePath }) { cap ->
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, DarkBorder, RoundedCornerShape(12.dp))
                                    .clickable {
                                        val fullBmp = BitmapFactory.decodeFile(cap.file.absolutePath) ?: cap.thumbnail
                                        onAttachPending(
                                            PendingAttachment(
                                                uri = null,
                                                displayName = cap.file.name,
                                                mimeType = "image/jpeg",
                                                sizeBytes = cap.file.length(),
                                                bitmap = fullBmp
                                            )
                                        )
                                        onDismiss()
                                    }
                            ) {
                                Image(
                                    bitmap = cap.thumbnail.asImageBitmap(),
                                    contentDescription = cap.file.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.matchParentSize()
                                )
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Photos & files open Android's secure picker without clearing your chat.",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = TextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaActionTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = DarkSurfaceHighlight,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.35f)),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                ),
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun loadRecentAppCaptures(context: Context): List<RecentCapture> {
    val dirs = listOfNotNull(
        context.getExternalFilesDir(Environment.DIRECTORY_PICTURES),
        File(context.filesDir, "captures")
    )
    val files = dirs.flatMap { dir ->
        if (dir.exists()) {
            dir.listFiles { f ->
                f.isFile && (f.name.endsWith(".jpg", true) || f.name.endsWith(".jpeg", true) || f.name.endsWith(".png", true))
            }?.toList() ?: emptyList()
        } else {
            emptyList()
        }
    }.sortedByDescending { it.lastModified() }.take(12)

    return files.mapNotNull { file ->
        try {
            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
            val bmp = BitmapFactory.decodeFile(file.absolutePath, opts)
            if (bmp != null) RecentCapture(file, bmp) else null
        } catch (_: Exception) {
            null
        }
    }
}
