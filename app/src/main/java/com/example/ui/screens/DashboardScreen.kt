package com.example.ui.screens

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.HearingDisabled
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.AutonomousApp
import com.example.data.AutonomousLog
import com.example.data.HudChatMessage
import com.example.ui.MainViewModel
import com.example.ui.components.AutonomousStepsTimeline
import com.example.ui.components.ChatHistorySidebar
import com.example.ui.components.ChronologicalTimelineBlocks
import com.example.ui.components.CoreOrbVisualizer
import com.example.ui.components.FormattedMessageText
import com.example.ui.components.SoundWaveVisualizer
import com.example.ui.components.TelemetryCard
import com.example.ui.components.VoiceSynthesizerDots
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkBorder
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceHighlight
import com.example.ui.theme.DarkSurfaceVariant
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.GlassBackground
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.RoseDanger
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val telemetry by viewModel.telemetry.collectAsState()
    val allTasks by viewModel.allTasks.collectAsState()
    val isExecuting by viewModel.isExecuting.collectAsState()
    val statusMessage by viewModel.currentStatusMessage.collectAsState()
    val lastResult by viewModel.lastResult.collectAsState()
    val isSpeaking by viewModel.isSpeaking.collectAsState()
    val isVoiceListening by viewModel.isVoiceListening.collectAsState()
    val audioDecibels by viewModel.audioDecibels.collectAsState()
    val voicePartialText by viewModel.voicePartialText.collectAsState()
    val isBgServiceRunning by viewModel.isBackgroundServiceRunning.collectAsState()
    val isWakeActive by viewModel.isWakeListenerActive.collectAsState()
    val isAutonomousLoopRunning by viewModel.isAutonomousLoopRunning.collectAsState()
    val liveThinkingStream by viewModel.liveThinkingStream.collectAsState()
    val isRecording by viewModel.isRecording.collectAsState()
    val recordingDuration by viewModel.recordingDuration.collectAsState()
    val chatMessages by viewModel.chatMessages.collectAsState()
    val chatSessions by AutonomousApp.coreEngine.chatSessions.collectAsState()
    val currentSessionId by AutonomousApp.coreEngine.currentSessionId.collectAsState()

    var textInput by remember { mutableStateOf("") }
    var copiedToClipboard by remember { mutableStateOf(false) }
    var isHistoryOpen by remember { mutableStateOf(false) }

    val activeSchedulesCount = allTasks.count { it.isEnabled }
    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()

    val gradientBorder = remember {
        Brush.horizontalGradient(
            listOf(
                com.example.ui.theme.EllaGradient1,
                com.example.ui.theme.EllaGradient2,
                com.example.ui.theme.EllaGradient3,
                com.example.ui.theme.EllaGradient4
            )
        )
    }

    // Smooth auto-scroll to bottom when new messages arrive or execution runs
    LaunchedEffect(chatMessages.size, isExecuting, liveThinkingStream) {
        if (chatMessages.isNotEmpty() || isExecuting || liveThinkingStream.isNotBlank()) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DarkBackground)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp)
                .verticalScroll(scrollState),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
        Spacer(modifier = Modifier.height(14.dp))

        // 1. TOP HEADER & STATUS PILL
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "AutonoMous AI",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        ),
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(CyanPrimary.copy(alpha = 0.15f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "PRO",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Black,
                                fontSize = 10.sp
                            ),
                            color = CyanPrimary
                        )
                    }
                }
                Text(
                    text = "Your free-willed autonomous device companion",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }

            // Top Actions (Chat History + Status Pill)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { isHistoryOpen = true },
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(DarkSurfaceHighlight)
                        .border(1.dp, DarkBorder, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = "Chat History",
                        tint = com.example.ui.theme.EllaGradient1,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Status Pill
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (isAutonomousLoopRunning) PurpleAccent.copy(alpha = 0.2f) else DarkSurfaceHighlight)
                        .border(
                            1.dp,
                            if (isAutonomousLoopRunning) PurpleAccent else DarkBorder,
                            RoundedCornerShape(20.dp)
                        )
                        .clickable { viewModel.startOverlayHud(context) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isAutonomousLoopRunning) PurpleAccent
                                    else if (isRecording) RoseDanger
                                    else EmeraldSuccess
                                )
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isAutonomousLoopRunning) "Thinking" else if (isRecording) "Rec ${recordingDuration}s" else "Ready",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp
                            ),
                            color = TextPrimary
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 2. LIVE THINKING & ACTIVE STATUS BANNER
        AnimatedVisibility(
            visible = isAutonomousLoopRunning || isRecording,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut()
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                shape = RoundedCornerShape(20.dp),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (isRecording) RoseDanger else CyanPrimary
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = if (isRecording) RoseDanger else CyanPrimary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = if (isRecording) "Screen Recording Active" else "Autonomous Agency in Motion",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.5.sp
                                ),
                                color = if (isRecording) RoseDanger else CyanPrimary
                            )
                        }

                        if (isRecording) {
                            FilledTonalButton(
                                onClick = { viewModel.toggleScreenRecording() },
                                colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                                    containerColor = RoseDanger.copy(alpha = 0.2f),
                                    contentColor = RoseDanger
                                ),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Stop (${recordingDuration}s)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (liveThinkingStream.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = liveThinkingStream,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = TextPrimary
                            )
                        )
                    } else if (statusMessage.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.sp,
                                color = TextSecondary
                            )
                        )
                    }
                }
            }
        }

        // 3. BACKGROUND LISTENER BAR
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = DarkSurface),
            shape = RoundedCornerShape(18.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, DarkBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(if (isWakeActive) CyanPrimary.copy(alpha = 0.15f) else DarkSurfaceHighlight),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isWakeActive) Icons.Default.Hearing else Icons.Default.HearingDisabled,
                            contentDescription = null,
                            tint = if (isWakeActive) CyanPrimary else TextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Background Voice Listener",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = TextPrimary
                        )
                        Text(
                            text = if (isWakeActive) "Always listening for \"Hey Assistant\"" else "Tap switch to enable background hotword",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = TextSecondary
                        )
                    }
                }

                Switch(
                    checked = isWakeActive,
                    onCheckedChange = { viewModel.toggleWakeListener(context) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = DarkBackground,
                        checkedTrackColor = CyanPrimary,
                        uncheckedThumbColor = TextMuted,
                        uncheckedTrackColor = DarkSurfaceHighlight
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 4. DEVICE TELEMETRY OVERVIEW
        TelemetryCard(
            telemetry = telemetry,
            activeSchedulesCount = activeSchedulesCount
        )

        Spacer(modifier = Modifier.height(16.dp))

        // 5. HOLOGRAPHIC AI CORE ORB
        CoreOrbVisualizer(
            isListening = isVoiceListening,
            isExecuting = isExecuting,
            isSpeaking = isSpeaking,
            amplitude = audioDecibels,
            onClick = {
                if (isSpeaking) {
                    viewModel.stopSpeaking()
                } else if (isVoiceListening) {
                    viewModel.stopVoiceInput()
                } else {
                    viewModel.startVoiceInput()
                }
            }
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Sound Wave Visualizer
        SoundWaveVisualizer(
            isActive = isVoiceListening || isSpeaking || isExecuting,
            color = if (isSpeaking) EmeraldSuccess else if (isExecuting) PurpleAccent else CyanPrimary,
            modifier = Modifier.height(26.dp)
        )

        Spacer(modifier = Modifier.height(6.dp))

        // Conversational Feedback State
        Text(
            text = when {
                isVoiceListening -> "Listening... say any instruction"
                isExecuting -> "Analyzing & executing task..."
                isSpeaking -> "Speaking response (tap orb to mute)"
                else -> "Tap orb to speak or type a task below"
            },
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = if (isVoiceListening) CyanPrimary else if (isSpeaking) EmeraldSuccess else TextSecondary
        )

        if (voicePartialText.isNotBlank()) {
            Text(
                text = "\"$voicePartialText\"",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = CyanPrimary,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Horizontal Scrolling Suggestions Bar
        val quickSuggestions = listOf(
            "Champions Final: FREE 100MB 🔥",
            "GTA 6 Changes Gun Mechanics for Realism! 🎮",
            "Pause current playing music 🎵",
            "Resume music playback ▶️",
            "Battery & RAM Diagnostic ⚡",
            "Search YouTube for Relax Lofi 🎧",
            "Toggle device flashlight 💡",
            "Scroll to bottom of active screen 📜"
        )

        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(quickSuggestions) { suggestion ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(DarkSurfaceVariant)
                        .border(1.dp, DarkBorder, RoundedCornerShape(20.dp))
                        .clickable {
                            val cmd = when {
                                suggestion.contains("Pause") -> "Pause the current playing music"
                                suggestion.contains("Resume") -> "Resume music playback"
                                suggestion.contains("Diagnostic") -> "Check battery percentage, RAM, and diagnostic"
                                suggestion.contains("YouTube") -> "Search YouTube for relax lofi chill beats"
                                suggestion.contains("flashlight") -> "Toggle device flashlight"
                                suggestion.contains("Scroll") -> "Scroll to bottom of active screen"
                                suggestion.contains("Champions") -> "Search latest news on Champions Final 100MB"
                                suggestion.contains("GTA 6") -> "Search news about GTA 6 gun mechanics realism"
                                else -> suggestion
                            }
                            viewModel.executeDirective(cmd, AutonomousLog.SOURCE_DIRECT)
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = suggestion,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = TextPrimary
                    )
                }
            }
        }

        // 6. ELLA CAPSULE INPUT BAR WITH GLOWING MULTI-COLOR GRADIENT BORDER
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(30.dp))
                .border(1.8.dp, gradientBorder, RoundedCornerShape(30.dp)),
            color = DarkSurface,
            shadowElevation = 8.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Voice Synthesizer Animated Dots when listening & text is empty
                if (isVoiceListening && textInput.isBlank()) {
                    VoiceSynthesizerDots(
                        isListening = true,
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 12.dp)
                    )
                } else {
                    OutlinedTextField(
                        value = textInput,
                        onValueChange = { textInput = it },
                        modifier = Modifier.weight(1f),
                        placeholder = {
                            Text(
                                text = if (isVoiceListening) "Listening to voice..." else "Feel free to ask me any questions...",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, color = TextMuted)
                            )
                        },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = TextPrimary,
                            fontSize = 13.sp
                        ),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            cursorColor = CyanPrimary
                        )
                    )
                }

                // Dynamic Right Icon: Mic when empty -> Send Plane when typing
                if (textInput.isNotBlank()) {
                    IconButton(
                        onClick = {
                            if (textInput.isNotBlank() && !isExecuting) {
                                val toSend = textInput.trim()
                                textInput = ""
                                viewModel.executeDirective(toSend, AutonomousLog.SOURCE_DIRECT)
                            }
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(CyanPrimary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send",
                                tint = DarkBackground,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                } else {
                    IconButton(
                        onClick = {
                            if (isVoiceListening) {
                                viewModel.stopVoiceInput()
                            } else {
                                viewModel.startVoiceInput()
                            }
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (isVoiceListening) Icons.Default.GraphicEq else Icons.Default.Mic,
                            contentDescription = "Voice Input",
                            tint = if (isVoiceListening) com.example.ui.theme.EllaGradient4 else TextSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // 7. AUTONOMOUS DIRECT ACTION DECK
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Instant Action Deck",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                    color = TextSecondary
                )
            )
            Text(
                text = "One-Tap Triggers",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = CyanPrimary
            )
        }
        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val instantActions = listOf(
                Triple("Pause Music", Icons.Default.Pause, "Pause the current playing music"),
                Triple("Resume Music", Icons.Default.PlayArrow, "Resume music playback"),
                Triple("Scroll to Bottom", Icons.Default.VerticalAlignBottom, "Scroll to bottom of active screen"),
                Triple("Google Search", Icons.Default.Search, "Search for GTA 6 trailer on Google"),
                Triple("Search YouTube", Icons.Default.PlayCircleFilled, "Search YouTube for relax lofi chill beats"),
                Triple("Explore Maps", Icons.Default.Map, "Search Maps for coffee shops nearby"),
                Triple("Inspect Screen", Icons.Default.Screenshot, "Inspect the active screen and identify interactive buttons"),
                Triple("Screen Recording", Icons.Default.Videocam, "Toggle screen recording"),
                Triple("Flashlight", Icons.Default.FlashlightOn, "Turn on flashlight"),
                Triple("Device Health", Icons.Default.Speed, "Check behind the scenes device diagnostic"),
                Triple("Open Camera", Icons.Default.CameraAlt, "Open camera app"),
                Triple("Recent Apps", Icons.Default.Layers, "Open my recent apps"),
                Triple("Set 10m Timer", Icons.Default.Timer, "Set a timer for 10 minutes")
            )

            items(instantActions) { (title, icon, prompt) ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(DarkSurface)
                        .border(1.dp, CyanPrimary.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                        .clickable {
                            if (title == "Screen Recording") {
                                viewModel.toggleScreenRecording()
                            } else {
                                viewModel.executeDirective(prompt, AutonomousLog.SOURCE_DIRECT)
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 11.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(CyanPrimary.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = CyanPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(9.dp))
                        Text(
                            text = title,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = TextPrimary
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // 8. CATEGORIZED PROMPT SUGGESTIONS
        var selectedCategory by remember { mutableStateOf("All") }
        val categories = listOf("All", "Search & Web", "Apps & Media", "Vision & Screen", "Device & Hardware")

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Suggested Prompts",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                    color = TextSecondary
                )
            )
        }
        Spacer(modifier = Modifier.height(8.dp))

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(categories) { cat ->
                val isSelected = selectedCategory == cat
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) CyanPrimary.copy(alpha = 0.2f) else DarkSurface)
                        .border(1.dp, if (isSelected) CyanPrimary else DarkBorder, RoundedCornerShape(12.dp))
                        .clickable { selectedCategory = cat }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = cat,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 11.sp
                        ),
                        color = if (isSelected) CyanPrimary else TextSecondary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        val allPrompts = listOf(
            Triple("Search GTA 6 on Google", "Search & Web", "Search for GTA 6 release date and news on Google"),
            Triple("Play Lofi Beats on YouTube", "Search & Web", "Search YouTube for lofi hip hop radio"),
            Triple("Find Italian Restaurants", "Search & Web", "Search Maps for top rated Italian restaurants"),
            Triple("Analyze Screen Elements", "Vision & Screen", "Inspect the active screen and identify interactive buttons"),
            Triple("Extract Text from Screen", "Vision & Screen", "Analyze screen and read visible text"),
            Triple("Take Screenshot & Save", "Vision & Screen", "Capture screenshot"),
            Triple("Open WhatsApp", "Apps & Media", "Open WhatsApp"),
            Triple("Open YouTube", "Apps & Media", "Open YouTube app"),
            Triple("Search Contact Sarah", "Apps & Media", "Search for contact Sarah on my phone"),
            Triple("Volume to 80%", "Device & Hardware", "Set device volume to 80%"),
            Triple("Turn on Flashlight", "Device & Hardware", "Turn on flashlight"),
            Triple("Deep BTS Diagnostics", "Device & Hardware", "Check behind the scenes device diagnostic"),
            Triple("Set 15m Focus Timer", "Device & Hardware", "Set a timer for 15 minutes labeled Focus")
        )

        val filteredPrompts = remember(selectedCategory) {
            if (selectedCategory == "All") allPrompts else allPrompts.filter { it.second == selectedCategory }
        }

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(filteredPrompts) { (title, _, prompt) ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(DarkSurface)
                        .border(1.dp, DarkBorder, RoundedCornerShape(14.dp))
                        .clickable {
                            viewModel.executeDirective(prompt, AutonomousLog.SOURCE_DIRECT)
                        }
                        .padding(horizontal = 13.dp, vertical = 9.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = PurpleAccent,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = title,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                            color = TextPrimary
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // 9. CONVERSATIONAL ACTIVITY & ACTION TIMELINE
        if (chatMessages.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Conversational Stream (${chatMessages.size})",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp,
                        color = TextSecondary
                    )
                )
                IconButton(
                    onClick = { viewModel.clearChatHistory() },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteSweep,
                        contentDescription = "Clear Chat",
                        tint = TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val latestAssistantId = chatMessages.lastOrNull { !it.isUser }?.id
                chatMessages.takeLast(8).forEach { msg ->
                    val isLatestAssistant = !msg.isUser && msg.id == latestAssistantId
                    if (msg.isUser) {
                        // User message bubble with hover copy icon
                        val bubbleInteraction = remember { MutableInteractionSource() }
                        val isBubbleHovered by bubbleInteraction.collectIsHoveredAsState()
                        var userCopied by remember { mutableStateOf(false) }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .hoverable(interactionSource = bubbleInteraction),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    AutonomousApp.deviceActionManager.copyToClipboard(msg.text)
                                    userCopied = true
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = if (userCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                                    contentDescription = "Copy message",
                                    tint = when {
                                        userCopied -> EmeraldSuccess
                                        isBubbleHovered -> TextPrimary
                                        else -> TextMuted.copy(alpha = 0.55f)
                                    },
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp))
                                    .background(PurpleAccent.copy(alpha = 0.25f))
                                    .border(1.dp, PurpleAccent.copy(alpha = 0.4f), RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp))
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = msg.text,
                                    style = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary)
                                )
                            }
                        }
                    } else {
                        // AI Response Card (error-aware with Retry button)
                        var showThought by remember { mutableStateOf(false) }
                        val isErr = msg.isError

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isErr) RoseDanger.copy(alpha = 0.12f) else DarkSurface
                            ),
                            shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (isErr) RoseDanger.copy(alpha = 0.7f) else DarkBorder
                            )
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isErr) RoseDanger.copy(alpha = 0.22f) else CyanPrimary.copy(alpha = 0.2f)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (isErr) Icons.Default.ErrorOutline else Icons.Default.AutoAwesome,
                                                contentDescription = null,
                                                tint = if (isErr) RoseDanger else CyanPrimary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = if (isErr) "Request Failed" else "Autonomous Assistant",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (isErr) RoseDanger else CyanPrimary
                                        )
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        // Voice Replay Button
                                        IconButton(
                                            onClick = { viewModel.speakText(msg.text) },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                                contentDescription = "Speak",
                                                tint = TextSecondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(4.dp))
                                        // Copy Button
                                        IconButton(
                                            onClick = {
                                                AutonomousApp.deviceActionManager.copyToClipboard(msg.text)
                                                copiedToClipboard = true
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ContentCopy,
                                                contentDescription = "Copy",
                                                tint = TextSecondary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                if (msg.timelineBlocks.isNotEmpty()) {
                                    ChronologicalTimelineBlocks(
                                        blocks = msg.timelineBlocks,
                                        textColor = TextPrimary,
                                        accentColor = if (isErr) RoseDanger else CyanPrimary,
                                        isLightSurface = false
                                    )
                                } else {
                                    if (msg.steps.isNotEmpty()) {
                                        AutonomousStepsTimeline(
                                            steps = msg.steps,
                                            isLightSurface = false
                                        )
                                        if (msg.text.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(10.dp))
                                        }
                                    }

                                    if (msg.text.isNotBlank()) {
                                        FormattedMessageText(
                                            text = msg.text,
                                            textColor = TextPrimary,
                                            accentColor = if (isErr) RoseDanger else CyanPrimary,
                                            isLightSurface = false,
                                            fontSize = 14.sp,
                                            lineHeight = 20.sp
                                        )
                                    } else if (msg.isStreaming) {
                                        Text(
                                            text = "Working through steps...",
                                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                            color = TextSecondary
                                        )
                                    }
                                }

                                if (isErr) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Button(
                                        onClick = { AutonomousApp.coreEngine.retryMessage(msg) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = RoseDanger,
                                            contentColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Retry", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                }

                                // Executed Actions Pill Row
                                if (msg.actionsExecuted.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        msg.actionsExecuted.forEach { act ->
                                            val cleanAct = act
                                                .replace(Regex("[\\r\\n]+"), " ")
                                                .trim()
                                                .let { if (it.length > 48) it.take(45) + "…" else it }
                                            Box(
                                                modifier = Modifier
                                                    .widthIn(max = 220.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(EmeraldSuccess.copy(alpha = 0.12f))
                                                    .border(1.dp, EmeraldSuccess.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(
                                                        imageVector = Icons.Default.Check,
                                                        contentDescription = null,
                                                        tint = EmeraldSuccess,
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = cleanAct,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        style = MaterialTheme.typography.bodySmall.copy(
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            color = EmeraldSuccess
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Interactive On-Screen Buttons & Modals Widget (ONLY on latest message when AI awaits user action)
                                if (isLatestAssistant && msg.isAwaitingConfirmation && msg.detectedButtons.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(DarkBackground.copy(alpha = 0.85f))
                                            .border(1.dp, CyanPrimary.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                            .padding(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = Icons.Default.AutoAwesome,
                                                    contentDescription = null,
                                                    tint = CyanPrimary,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "On-Screen Modal & Action Buttons",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontWeight = FontWeight.Bold,
                                                        color = CyanPrimary
                                                    )
                                                )
                                            }
                                            Text(
                                                text = "Tap to Confirm",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 10.sp,
                                                    color = TextSecondary
                                                )
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            msg.detectedButtons.forEach { btn ->
                                                val isAffirmative = listOf("accept", "agree", "allow", "continue", "yes", "ok", "got it", "confirm", "next")
                                                    .any { btn.label.contains(it, ignoreCase = true) }
                                                val isNegative = listOf("reject", "deny", "cancel", "don't allow", "no", "dismiss", "close")
                                                    .any { btn.label.contains(it, ignoreCase = true) }

                                                val btnBg = when {
                                                    isAffirmative -> EmeraldSuccess.copy(alpha = 0.18f)
                                                    isNegative -> RoseDanger.copy(alpha = 0.18f)
                                                    else -> CyanPrimary.copy(alpha = 0.15f)
                                                }
                                                val btnBorder = when {
                                                    isAffirmative -> EmeraldSuccess.copy(alpha = 0.5f)
                                                    isNegative -> RoseDanger.copy(alpha = 0.5f)
                                                    else -> CyanPrimary.copy(alpha = 0.4f)
                                                }
                                                val btnTextColor = when {
                                                    isAffirmative -> EmeraldSuccess
                                                    isNegative -> RoseDanger
                                                    else -> CyanPrimary
                                                }

                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(btnBg)
                                                        .border(1.dp, btnBorder, RoundedCornerShape(10.dp))
                                                        .clickable {
                                                            viewModel.confirmScreenButtonAction(btn)
                                                        }
                                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                                ) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Icon(
                                                            imageVector = when {
                                                                isAffirmative -> Icons.Default.Check
                                                                isNegative -> Icons.Default.DeleteSweep
                                                                else -> Icons.Default.AutoAwesome
                                                            },
                                                            contentDescription = null,
                                                            tint = btnTextColor,
                                                            modifier = Modifier.size(13.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text(
                                                            text = btn.label,
                                                            style = MaterialTheme.typography.bodySmall.copy(
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = btnTextColor
                                                            )
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Contextual AI follow-up chips (ONLY on latest AI message when AI actually asks for follow-up)
                                if (isLatestAssistant && msg.followUpOptions.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        msg.followUpOptions.forEach { option ->
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .background(CyanPrimary.copy(alpha = 0.14f))
                                                    .border(1.dp, CyanPrimary.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                                                    .clickable {
                                                        viewModel.executeDirective(option, AutonomousLog.SOURCE_DIRECT)
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                                            ) {
                                                Text(
                                                    text = option,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = CyanPrimary
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }

                                // Legacy single reasoning accordion (only for older saved messages with no steps timeline)
                                if (msg.steps.isEmpty() && !msg.thought.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { showThought = !showThought }
                                            .background(DarkSurfaceHighlight)
                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Psychology,
                                            contentDescription = null,
                                            tint = PurpleAccent,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (showThought) "Hide AI Reasoning" else "Inspect AI Reasoning",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 11.sp
                                            ),
                                            color = PurpleAccent
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            imageVector = if (showThought) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            contentDescription = null,
                                            tint = PurpleAccent,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }

                                    AnimatedVisibility(visible = showThought) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 8.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(DarkBackground.copy(alpha = 0.6f))
                                                .padding(10.dp)
                                        ) {
                                            Text(
                                                text = msg.thought,
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontSize = 11.sp,
                                                    lineHeight = 16.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    color = TextSecondary
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(30.dp))
        }

        // Floating "Scroll to Bottom" button indicator
        AnimatedVisibility(
            visible = scrollState.value < scrollState.maxValue - 180 && scrollState.maxValue > 300,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 24.dp)
        ) {
            Surface(
                onClick = {
                    coroutineScope.launch {
                        scrollState.animateScrollTo(scrollState.maxValue)
                    }
                },
                shape = RoundedCornerShape(24.dp),
                color = DarkSurfaceHighlight,
                border = androidx.compose.foundation.BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.6f)),
                shadowElevation = 8.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "Scroll to bottom",
                        tint = CyanPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Scroll to bottom",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        ),
                        color = TextPrimary
                    )
                }
            }
        }

        // Chat History Slide-in Sidebar Drawer (per-chat sessions)
        ChatHistorySidebar(
            isOpen = isHistoryOpen,
            sessions = chatSessions,
            currentSessionId = currentSessionId,
            onClose = { isHistoryOpen = false },
            onNewChat = {
                AutonomousApp.coreEngine.startNewChat()
                isHistoryOpen = false
            },
            onSelectSession = { sessionId ->
                AutonomousApp.coreEngine.selectSession(sessionId)
                isHistoryOpen = false
            },
            onDeleteSession = { sessionId ->
                AutonomousApp.coreEngine.deleteSession(sessionId)
            },
            onClearAll = {
                AutonomousApp.coreEngine.clearAllSessions()
                isHistoryOpen = false
            }
        )
    }
}
