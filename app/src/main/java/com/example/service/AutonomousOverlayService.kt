package com.example.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.AutonomousApp
import com.example.data.AutonomousLog
import com.example.data.HudChatMessage
import com.example.device.SpeechRecognitionHelper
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
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.RoseDanger
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class AutonomousOverlayService : Service(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    companion object {
        const val ACTION_SHOW_OVERLAY = "com.example.action.SHOW_OVERLAY"
        const val ACTION_HIDE_OVERLAY = "com.example.action.HIDE_OVERLAY"
    }

    private var windowManager: WindowManager? = null
    private var overlayView: ComposeView? = null
    private var isOverlayAttached = false
    private var isWindowMinimized = false
    private var windowLayoutParams: WindowManager.LayoutParams? = null

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_HIDE_OVERLAY -> hideOverlay()
            else -> showOverlay()
        }
        return START_NOT_STICKY
    }

    private fun showOverlay() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        if (isOverlayAttached) return

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = 10
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN or
                    WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED
        }

        windowLayoutParams = params

        overlayView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@AutonomousOverlayService)
            setViewTreeSavedStateRegistryOwner(this@AutonomousOverlayService)
            setViewTreeViewModelStoreOwner(this@AutonomousOverlayService)

            setContent {
                MyApplicationTheme {
                    AutonomousHudOverlay(
                        onDismiss = { hideOverlay() },
                        onExecuteCommand = { cmd ->
                            CoroutineScope(Dispatchers.IO).launch {
                                AutonomousApp.coreEngine.executeDirective(
                                    prompt = cmd,
                                    source = AutonomousLog.SOURCE_HUD,
                                    speakOutput = true
                                )
                            }
                        },
                        onToggleMinimize = { minimized ->
                            updateWindowMode(minimized)
                        }
                    )
                }
            }
        }

        try {
            windowManager?.addView(overlayView, params)
            isOverlayAttached = true
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun updateWindowMode(minimized: Boolean) {
        isWindowMinimized = minimized
        val params = windowLayoutParams ?: return
        if (minimized) {
            params.width = WindowManager.LayoutParams.WRAP_CONTENT
            params.height = WindowManager.LayoutParams.WRAP_CONTENT
            params.gravity = Gravity.TOP or Gravity.END
            params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            params.x = 24
            params.y = 120
        } else {
            params.width = WindowManager.LayoutParams.MATCH_PARENT
            params.height = WindowManager.LayoutParams.WRAP_CONTENT
            params.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            params.flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
            params.x = 0
            params.y = 30
        }

        if (isOverlayAttached && overlayView != null) {
            try {
                windowManager?.updateViewLayout(overlayView, params)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun hideOverlay() {
        if (isOverlayAttached && overlayView != null) {
            try {
                windowManager?.removeView(overlayView)
            } catch (e: Exception) {
                e.printStackTrace()
            }
            isOverlayAttached = false
            overlayView = null
        }
        stopSelf()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        hideOverlay()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutonomousHudOverlay(
    onDismiss: () -> Unit,
    onExecuteCommand: (String) -> Unit,
    onToggleMinimize: (Boolean) -> Unit
) {
    var isMinimized by remember { mutableStateOf(false) }
    var chatInputText by remember { mutableStateOf("") }
    var isListeningToSpeech by remember { mutableStateOf(false) }
    var speechRecognizedDraft by remember { mutableStateOf("") }

    val isExecuting by AutonomousApp.coreEngine.isExecuting.collectAsState()
    val statusMessage by AutonomousApp.coreEngine.currentStatusMessage.collectAsState()
    val isSpeaking by AutonomousApp.ttsManager.isSpeaking.collectAsState()
    val chatMessages by AutonomousApp.coreEngine.chatMessages.collectAsState()

    val keyboardController = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()

    // Auto-scroll to bottom on new messages
    LaunchedEffect(chatMessages.size) {
        if (chatMessages.isNotEmpty()) {
            listState.animateScrollToItem(chatMessages.size - 1)
        }
    }

    // Speech helper for interactive HUD listening
    var speechHelper by remember { mutableStateOf<SpeechRecognitionHelper?>(null) }

    DisposableEffect(Unit) {
        val helper = SpeechRecognitionHelper(
            context = AutonomousApp.instance,
            onHotwordDetected = { _ ->
                isListeningToSpeech = true
            },
            onCommandReceived = { cmd ->
                speechRecognizedDraft = cmd
                isListeningToSpeech = false
                if (cmd.isNotBlank()) {
                    onExecuteCommand(cmd)
                }
            }
        )
        speechHelper = helper

        onDispose {
            helper.destroy()
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "hud_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    if (isMinimized) {
        // MINIMIZED FLOATING BUBBLE
        Surface(
            modifier = Modifier
                .padding(8.dp)
                .clip(CircleShape)
                .border(2.dp, CyanPrimary, CircleShape)
                .clickable {
                    isMinimized = false
                    onToggleMinimize(false)
                },
            color = GlassBackground,
            shadowElevation = 12.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .scale(if (isListeningToSpeech || isExecuting || isSpeaking) pulseScale else 1f)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(listOf(CyanPrimary, PurpleAccent))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isListeningToSpeech) Icons.Default.Mic else Icons.Default.SmartToy,
                        contentDescription = null,
                        tint = DarkBackground,
                        modifier = Modifier.size(14.dp)
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = if (isExecuting) "Processing..." else if (isListeningToSpeech) "Listening..." else "HUD Chat",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    ),
                    color = CyanPrimary
                )

                Spacer(modifier = Modifier.width(4.dp))

                Icon(
                    imageVector = Icons.Default.OpenInFull,
                    contentDescription = "Expand HUD",
                    tint = TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    } else {
        // FULL INTERACTIVE HUD CHAT INTERFACE
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(24.dp))
                .border(
                    1.5.dp,
                    Brush.horizontalGradient(listOf(CyanPrimary, PurpleAccent, CyanPrimary)),
                    RoundedCornerShape(24.dp)
                ),
            color = GlassBackground,
            shadowElevation = 20.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp)
            ) {
                // Header Bar with Status & Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .scale(if (isExecuting || isSpeaking) pulseScale else 1f)
                                .clip(CircleShape)
                                .background(if (isExecuting || isSpeaking) EmeraldSuccess else CyanPrimary)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "AUTONOMOUS AI // HUD CHAT",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp,
                                fontFamily = FontFamily.Monospace
                            ),
                            color = CyanPrimary
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Clear chat button
                        IconButton(
                            onClick = {
                                AutonomousApp.coreEngine.clearChatHistory()
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = "Clear Chat",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        // Minimize button
                        IconButton(
                            onClick = {
                                isMinimized = true
                                onToggleMinimize(true)
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Minimize HUD",
                                tint = TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        // Close HUD button
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close HUD",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Scrollable Chat Message Stream
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 90.dp, max = 220.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(DarkBackground.copy(alpha = 0.65f))
                        .border(1.dp, DarkBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(chatMessages, key = { it.id }) { msg ->
                        HudChatBubble(message = msg)
                    }

                    if (isExecuting) {
                        item {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(vertical = 4.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = CyanPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = statusMessage,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Quick Directive Suggestion Chips
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val quickPrompts = listOf(
                        Pair("Diagnostic", Icons.Default.Speed),
                        Pair("Flashlight", Icons.Default.FlashlightOn),
                        Pair("Briefing", Icons.Default.Sensors),
                        Pair("Set 5m Timer", Icons.Default.Timer),
                        Pair("Battery Info", Icons.Default.AutoAwesome)
                    )

                    items(quickPrompts) { (label, icon) ->
                        AssistChip(
                            onClick = {
                                val command = when (label) {
                                    "Diagnostic" -> "Provide a complete system diagnostic, battery, RAM and memory health check"
                                    "Flashlight" -> {
                                        AutonomousApp.deviceActionManager.toggleFlashlight()
                                        "Toggle device flashlight torch"
                                    }
                                    "Briefing" -> "Give me an executive briefing of the current time, device status, and schedule for today"
                                    "Set 5m Timer" -> "Set a timer for 5 minutes"
                                    "Battery Info" -> "Check device battery percentage, charging state, and remaining capacity"
                                    else -> label
                                }
                                onExecuteCommand(command)
                            },
                            label = { Text(label, fontSize = 11.sp) },
                            leadingIcon = {
                                Icon(
                                    icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp),
                                    tint = CyanPrimary
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = DarkSurfaceHighlight,
                                labelColor = TextPrimary
                            ),
                            border = androidx.compose.foundation.BorderStroke(1.dp, DarkBorder),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Chat Input Bar with Text Field, Mic and Send
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = chatInputText,
                        onValueChange = { chatInputText = it },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        placeholder = {
                            Text(
                                if (isListeningToSpeech) "Listening to voice..." else "Type chat or directive...",
                                fontSize = 13.sp,
                                color = TextMuted
                            )
                        },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = TextPrimary,
                            fontSize = 13.sp
                        ),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (chatInputText.isNotBlank() && !isExecuting) {
                                    val textToSend = chatInputText.trim()
                                    chatInputText = ""
                                    keyboardController?.hide()
                                    onExecuteCommand(textToSend)
                                }
                            }
                        ),
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyanPrimary,
                            unfocusedBorderColor = DarkBorder,
                            focusedContainerColor = DarkSurface,
                            unfocusedContainerColor = DarkSurface
                        )
                    )

                    Spacer(modifier = Modifier.width(6.dp))

                    // Voice Mic Button
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .scale(if (isListeningToSpeech) pulseScale else 1f)
                            .clip(CircleShape)
                            .background(if (isListeningToSpeech) AmberWarning else DarkSurfaceHighlight)
                            .border(1.dp, if (isListeningToSpeech) AmberWarning else DarkBorder, CircleShape)
                            .clickable {
                                if (isListeningToSpeech) {
                                    speechHelper?.stopListening()
                                    isListeningToSpeech = false
                                } else {
                                    speechHelper?.startListening(continuous = false)
                                    isListeningToSpeech = true
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isListeningToSpeech) Icons.Default.Mic else Icons.Default.MicOff,
                            contentDescription = "Toggle Speech",
                            tint = if (isListeningToSpeech) DarkBackground else CyanPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    // Send Button
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(
                                if (chatInputText.isNotBlank() && !isExecuting) CyanPrimary else DarkSurfaceHighlight
                            )
                            .clickable(enabled = chatInputText.isNotBlank() && !isExecuting) {
                                val textToSend = chatInputText.trim()
                                chatInputText = ""
                                keyboardController?.hide()
                                onExecuteCommand(textToSend)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send Chat",
                            tint = if (chatInputText.isNotBlank() && !isExecuting) DarkBackground else TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HudChatBubble(message: HudChatMessage) {
    val isUser = message.isUser
    val timeFormatted = remember(message.timestamp) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.timestamp))
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Row(
            modifier = Modifier.widthIn(max = 310.dp),
            horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.Top
        ) {
            if (!isUser) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(CyanPrimary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.SmartToy,
                        contentDescription = null,
                        tint = DarkBackground,
                        modifier = Modifier.size(12.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
            }

            Box(
                modifier = Modifier
                    .clip(
                        RoundedCornerShape(
                            topStart = 14.dp,
                            topEnd = 14.dp,
                            bottomStart = if (isUser) 14.dp else 2.dp,
                            bottomEnd = if (isUser) 2.dp else 14.dp
                        )
                    )
                    .background(if (isUser) DarkSurfaceHighlight else DarkSurfaceVariant)
                    .border(
                        1.dp,
                        if (isUser) CyanPrimary.copy(alpha = 0.5f) else DarkBorder,
                        RoundedCornerShape(
                            topStart = 14.dp,
                            topEnd = 14.dp,
                            bottomStart = if (isUser) 14.dp else 2.dp,
                            bottomEnd = if (isUser) 2.dp else 14.dp
                        )
                    )
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Column {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        ),
                        color = TextPrimary
                    )

                    // Executed action badges
                    if (message.actionsExecuted.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            message.actionsExecuted.forEach { action ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(EmeraldSuccess.copy(alpha = 0.18f))
                                        .border(0.5.dp, EmeraldSuccess.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 5.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "⚡ $action",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                        color = EmeraldSuccess
                                    )
                                }
                            }
                        }
                    }

                    // On-Screen detected modal & action buttons
                    if (message.detectedButtons.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Detected On-Screen Buttons (Tap to trigger):",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = CyanPrimary
                            )
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            message.detectedButtons.forEach { btn ->
                                val isAffirmative = listOf("accept", "agree", "allow", "continue", "yes", "ok", "got it", "confirm")
                                    .any { btn.label.contains(it, ignoreCase = true) }
                                val isNegative = listOf("reject", "deny", "cancel", "don't allow", "no", "dismiss", "close")
                                    .any { btn.label.contains(it, ignoreCase = true) }

                                val chipBg = when {
                                    isAffirmative -> EmeraldSuccess.copy(alpha = 0.25f)
                                    isNegative -> RoseDanger.copy(alpha = 0.25f)
                                    else -> CyanPrimary.copy(alpha = 0.2f)
                                }
                                val chipBorder = when {
                                    isAffirmative -> EmeraldSuccess.copy(alpha = 0.6f)
                                    isNegative -> RoseDanger.copy(alpha = 0.6f)
                                    else -> CyanPrimary.copy(alpha = 0.5f)
                                }
                                val chipTextColor = when {
                                    isAffirmative -> EmeraldSuccess
                                    isNegative -> RoseDanger
                                    else -> CyanPrimary
                                }

                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(chipBg)
                                        .border(0.5.dp, chipBorder, RoundedCornerShape(6.dp))
                                        .clickable {
                                            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                                                AutonomousApp.coreEngine.confirmAndClickDetectedButton(btn)
                                            }
                                        }
                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = btn.label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = chipTextColor
                                        )
                                    )
                                }
                            }
                        }
                    }

                    // Search grounding sources
                    if (message.searchSources.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Sources: ${message.searchSources.take(2).joinToString(", ")}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = CyanPrimary
                        )
                    }

                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = timeFormatted,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = TextMuted,
                        modifier = Modifier.align(Alignment.End)
                    )
                }
            }
        }
    }
}
