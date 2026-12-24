package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.ScheduledTask
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkBorder
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceHighlight
import com.example.ui.theme.DarkSurfaceVariant
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import android.app.TimePickerDialog
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.platform.LocalContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduleCreateDialog(
    onDismiss: () -> Unit,
    onSave: (title: String, prompt: String, timeMillis: Long, repeat: String, actionType: String) -> Unit
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }
    var delayMinutes by remember { mutableLongStateOf(15L) }
    var customTimeMillis by remember { mutableStateOf<Long?>(null) }
    var repeatInterval by remember { mutableStateOf(ScheduledTask.REPEAT_NONE) }
    var actionType by remember { mutableStateOf(ScheduledTask.ACTION_SPEAK_NOTIFY) }

    val presets = listOf(
        Triple("Morning Briefing", "Provide a morning briefing with time, device battery status, and today's priorities.", ScheduledTask.ACTION_SPEAK_NOTIFY),
        Triple("Hourly Health Check", "Check battery status and RAM usage and log system health.", ScheduledTask.ACTION_SILENT_LOG),
        Triple("Night Volume 20%", "Set volume to 20%", ScheduledTask.ACTION_DEVICE_ACTION),
        Triple("Flashlight Off", "Turn off flashlight", ScheduledTask.ACTION_DEVICE_ACTION),
        Triple("Lock Screen", "Lock screen", ScheduledTask.ACTION_DEVICE_ACTION),
        Triple("Battery Check", "Battery status", ScheduledTask.ACTION_DEVICE_ACTION)
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .border(1.dp, DarkBorder, RoundedCornerShape(24.dp)),
            color = DarkSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            tint = CyanPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Set Autonomous Schedule",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Quick Presets
                Text(
                    text = "QUICK DIRECTIVE PRESETS",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { preset ->
                        val isOfflinePreset = preset.third == ScheduledTask.ACTION_DEVICE_ACTION
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isOfflinePreset) EmeraldSuccess.copy(alpha = 0.14f) else DarkSurfaceHighlight)
                                .border(
                                    0.8.dp,
                                    if (isOfflinePreset) EmeraldSuccess.copy(alpha = 0.45f) else DarkBorder,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable {
                                    title = preset.first
                                    prompt = preset.second
                                    actionType = preset.third
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (isOfflinePreset) "⚡ ${preset.first}" else preset.first,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = if (isOfflinePreset) EmeraldSuccess else TextPrimary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Task Title
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Directive Title") },
                    placeholder = { Text("e.g. Morning Tech Brief") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanPrimary,
                        unfocusedBorderColor = DarkBorder,
                        focusedLabelColor = CyanPrimary,
                        unfocusedLabelColor = TextSecondary,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Autonomous Directive Prompt
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("What Autonomous AI will do") },
                    placeholder = { Text("Describe the task, actions to take, or information to fetch...") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanPrimary,
                        unfocusedBorderColor = DarkBorder,
                        focusedLabelColor = CyanPrimary,
                        unfocusedLabelColor = TextSecondary,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Time Schedule Picker
                Text(
                    text = "EXECUTION TIME",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val timeOptions = listOf(
                        Pair(5L, "In 5m"),
                        Pair(15L, "In 15m"),
                        Pair(60L, "In 1h"),
                        Pair(360L, "In 6h"),
                        Pair(1440L, "Tomorrow")
                    )

                    timeOptions.forEach { (mins, label) ->
                        FilterChip(
                            selected = customTimeMillis == null && delayMinutes == mins,
                            onClick = {
                                customTimeMillis = null
                                delayMinutes = mins
                            },
                            label = { Text(label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanPrimary,
                                selectedLabelColor = DarkBackground,
                                containerColor = DarkSurfaceHighlight,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                OutlinedButton(
                    onClick = {
                        val cal = Calendar.getInstance()
                        TimePickerDialog(
                            context,
                            { _, hourOfDay, minute ->
                                val picked = Calendar.getInstance().apply {
                                    set(Calendar.HOUR_OF_DAY, hourOfDay)
                                    set(Calendar.MINUTE, minute)
                                    set(Calendar.SECOND, 0)
                                    set(Calendar.MILLISECOND, 0)
                                    if (timeInMillis <= System.currentTimeMillis() + 10_000L) {
                                        add(Calendar.DAY_OF_YEAR, 1)
                                    }
                                }
                                customTimeMillis = picked.timeInMillis
                            },
                            cal.get(Calendar.HOUR_OF_DAY),
                            cal.get(Calendar.MINUTE),
                            false
                        ).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.5f))
                ) {
                    Icon(Icons.Default.Schedule, contentDescription = null, tint = CyanPrimary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (customTimeMillis != null) "Change Exact Time" else "Pick Exact Clock Time",
                        color = CyanPrimary,
                        fontSize = 12.sp
                    )
                }

                val targetExecutionTime = customTimeMillis ?: (System.currentTimeMillis() + (delayMinutes * 60 * 1000L))
                val formattedTargetTime = SimpleDateFormat("EEE, MMM d 'at' h:mm a", Locale.getDefault())
                    .format(Date(targetExecutionTime))

                Text(
                    text = "Will trigger: $formattedTargetTime",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = EmeraldSuccess,
                    modifier = Modifier.padding(top = 6.dp)
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Recurrence
                Text(
                    text = "RECURRENCE INTERVAL",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        ScheduledTask.REPEAT_NONE to "Once",
                        ScheduledTask.REPEAT_HOURLY to "Hourly",
                        ScheduledTask.REPEAT_DAILY to "Daily",
                        ScheduledTask.REPEAT_WEEKLY to "Weekly"
                    ).forEach { (value, label) ->
                        FilterChip(
                            selected = repeatInterval == value,
                            onClick = { repeatInterval = value },
                            label = { Text(label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PurpleAccent,
                                selectedLabelColor = TextPrimary,
                                containerColor = DarkSurfaceHighlight,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Action Delivery
                Text(
                    text = "DELIVERY METHOD",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        ScheduledTask.ACTION_SPEAK_NOTIFY to "Speak & Alert",
                        ScheduledTask.ACTION_SILENT_LOG to "Silent Log",
                        ScheduledTask.ACTION_DEVICE_ACTION to "Device Auto"
                    ).forEach { (value, label) ->
                        FilterChip(
                            selected = actionType == value,
                            onClick = { actionType = value },
                            label = { Text(label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldSuccess,
                                selectedLabelColor = DarkBackground,
                                containerColor = DarkSurfaceHighlight,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = TextSecondary)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (title.isNotBlank() && prompt.isNotBlank()) {
                                onSave(title, prompt, targetExecutionTime, repeatInterval, actionType)
                                onDismiss()
                            }
                        },
                        enabled = title.isNotBlank() && prompt.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyanPrimary,
                            contentColor = DarkBackground
                        )
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Activate Schedule", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
