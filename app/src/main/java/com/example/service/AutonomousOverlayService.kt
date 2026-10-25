package com.example.service

import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import android.widget.Toast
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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.VolumeMute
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import com.example.ui.components.ChatHistoryContent
import com.example.ui.components.ChatHistorySidebar
import com.example.ui.components.VoiceSynthesizerDots
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkBorder
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceHighlight
import com.example.ui.theme.DarkSurfaceVariant
import com.example.ui.theme.EllaBubbleUser
import com.example.ui.theme.EllaCardBg
import com.example.ui.theme.EllaCardDarkBg
import com.example.ui.theme.EllaGradient1
import com.example.ui.theme.EllaGradient2
import com.example.ui.theme.EllaGradient3
import com.example.ui.theme.EllaGradient4
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.RoseDanger
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AutonomousOverlayService : Service(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    companion object {
        const val ACTION_SHOW_OVERLAY = "com.example.action.SHOW_OVERLAY"
        const val ACTION_HIDE_OVERLAY = "com.example.action.HIDE_OVERLAY"

        private var instance: AutonomousOverlayService? = null
        fun getInstance(): AutonomousOverlayService? = instance

        fun showOverlay(context: Context) {
            val intent = Intent(context, AutonomousOverlayService::class.java).apply {
                action = ACTION_SHOW_OVERLAY
            }
            context.startService(intent)
        }

        fun hideOverlay(context: Context) {
            val intent = Intent(context, AutonomousOverlayService::class.java).apply {
                action = ACTION_HIDE_OVERLAY
            }
            context.startService(intent)
        }
    }

    private var windowManager: WindowManager? = null
    private var overlayView: ComposeView? = null
    private var isOverlayAttached = false
    private var windowLayoutParams: WindowManager.LayoutParams? = null

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        instance = this
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    fun setOverlayFocusable(focusable: Boolean) {
        val view = overlayView ?: return
        val wm = windowManager ?: return
        val params = windowLayoutParams ?: return
        val currentFocusable = (params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) == 0
        if (currentFocusable == focusable) return
        if (focusable) {
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        } else {
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        try {
            wm.updateViewLayout(view, params)
        } catch (e: Exception) {
            Log.w("AutonomousOverlay", "Error updating overlay focus: ${e.message}")
        }
    }

    fun setOverlayPassthrough(passthrough: Boolean) {
        val view = overlayView ?: return
        val wm = windowManager ?: return
        val params = windowLayoutParams ?: return
        if (passthrough) {
            params.flags = params.flags or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        } else {
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            // Remain NOT_FOCUSABLE by default so background apps retain touch/focus
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        try {
            wm.updateViewLayout(view, params)
        } catch (e: Exception) {
            Log.w("AutonomousOverlay", "Error updating overlay passthrough: ${e.message}")
        }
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

        // Full Screen Transparent Overlay - starts NOT_FOCUSABLE so background apps retain input/focus!
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                    WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED
        }

        windowLayoutParams = params

        overlayView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@AutonomousOverlayService)
            setViewTreeSavedStateRegistryOwner(this@AutonomousOverlayService)
            setViewTreeViewModelStoreOwner(this@AutonomousOverlayService)

            setContent {
                MyApplicationTheme {
                    AutonomousEllaOverlayContent(
                        onDismiss = { hideOverlay() },
                        onExecuteCommand = { cmd ->
                            CoroutineScope(Dispatchers.IO).launch {
                                AutonomousApp.coreEngine.executeDirective(
                                    prompt = cmd,
                                    source = AutonomousLog.SOURCE_HUD,
                                    speakOutput = true
                                )
                            }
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
        if (instance == this) instance = null
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        hideOverlay()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutonomousEllaOverlayContent(
    onDismiss: () -> Unit,
    onExecuteCommand: (String) -> Unit
) {
    val context = LocalContext.current
    var chatInputText by remember { mutableStateOf("") }
    var isHistoryOpen by remember { mutableStateOf(false) }
    var isThoughtExpanded by remember { mutableStateOf(false) }
    var isFeedbackGiven by remember { mutableStateOf<Boolean?>(null) }
    var hasCopiedLastResponse by remember { mutableStateOf(false) }

    val isExecuting by AutonomousApp.coreEngine.isExecuting.collectAsState()
    val statusMessage by AutonomousApp.coreEngine.currentStatusMessage.collectAsState()
    val isSpeaking by AutonomousApp.ttsManager.isSpeaking.collectAsState()
    val chatMessages by AutonomousApp.coreEngine.chatMessages.collectAsState()
    val activePackage by AutonomousAccessibilityService.currentActivePackage.collectAsState()

    val keyboardController = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()

    // Auto-scroll to latest message
    LaunchedEffect(chatMessages.size) {
        if (chatMessages.isNotEmpty()) {
            listState.animateScrollToItem(chatMessages.size - 1)
        }
    }

    // Interactive speech recognition helper
    var speechHelper by remember { mutableStateOf<SpeechRecognitionHelper?>(null) }
    val helperListening by speechHelper?.isListening?.collectAsState() ?: remember { mutableStateOf(true) }

    DisposableEffect(Unit) {
        val helper = SpeechRecognitionHelper(
            context = AutonomousApp.instance,
            onHotwordDetected = { _ -> },
            onCommandReceived = { cmd ->
                if (cmd.isNotBlank()) {
                    onExecuteCommand(cmd)
                }
            }
        )
        speechHelper = helper

        // Auto-enable microphone listening immediately as soon as HUD opens!
        helper.startListening(continuous = true)

        onDispose {
            helper.destroy()
        }
    }

    // Observe TTS speaking state: pause microphone while AI speaks aloud, resume when finished
    LaunchedEffect(isSpeaking) {
        if (isSpeaking) {
            speechHelper?.pauseForOtherApp()
        } else {
            speechHelper?.checkAndResumeIfMicClear()
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "ella_pulse")
    val pulseGlow by infiniteTransition.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow"
    )

    val gradientBorder = remember {
        Brush.horizontalGradient(
            listOf(
                EllaGradient1,
                EllaGradient2,
                EllaGradient3,
                EllaGradient4
            )
        )
    }

    val configuration = LocalConfiguration.current
    val isTablet = configuration.screenWidthDp >= 600

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
    ) {
        if (isTablet) {
            // Tablet Layout: Side-by-side with permanent chat history on the left
            Row(
                modifier = Modifier.fillMaxSize()
            ) {
                // Persistent Sidebar (320dp width, no close button needed)
                Surface(
                    modifier = Modifier
                        .width(320.dp)
                        .fillMaxHeight(),
                    color = DarkBackground.copy(alpha = 0.95f),
                    shadowElevation = 16.dp
                ) {
                    ChatHistoryContent(
                        messages = chatMessages,
                        onClose = null,
                        onSelectMessage = { selectedMsg ->
                            if (selectedMsg.isUser) {
                                AutonomousOverlayService.getInstance()?.setOverlayFocusable(false)
                                keyboardController?.hide()
                                onExecuteCommand(selectedMsg.text)
                            }
                        },
                        onDeleteMessage = { id ->
                            AutonomousApp.coreEngine.deleteChatMessage(id)
                        },
                        onClearAll = {
                            AutonomousApp.coreEngine.clearChatHistory()
                        }
                    )
                }

                // Right HUD Content Area
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.Top
                ) {
                    // TOP BAR (On tablet: no sidebar icon as it is always visible!)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Active App / Context Indicator Pill
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(DarkSurfaceVariant.copy(alpha = 0.85f))
                                .border(1.dp, DarkBorder, RoundedCornerShape(16.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (isExecuting || isSpeaking) EmeraldSuccess else CyanPrimary)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                val cleanPkg = activePackage.substringAfterLast(".").replaceFirstChar { it.uppercase() }
                                Text(
                                    text = if (cleanPkg.isNotBlank() && cleanPkg != "Launcher") "App: $cleanPkg" else "Autonomous Ella",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    ),
                                    color = TextPrimary
                                )
                            }
                        }

                        // Close Button
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(DarkSurfaceVariant.copy(alpha = 0.8f))
                                .border(1.dp, DarkBorder, CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close Overlay",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // CONVERSATION VIEW (Starts from the top and expands down)
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.Top,
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        items(chatMessages.takeLast(8), key = { it.id }) { msg ->
                            if (msg.isUser) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(20.dp))
                                            .background(EllaBubbleUser)
                                            .padding(horizontal = 14.dp, vertical = 8.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = msg.text,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontWeight = FontWeight.Medium,
                                                    fontSize = 14.sp
                                                ),
                                                color = Color.White
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Icon(
                                                imageVector = Icons.Default.Edit,
                                                contentDescription = null,
                                                tint = Color.White.copy(alpha = 0.7f),
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                }
                            } else {
                                Box(modifier = Modifier.padding(vertical = 4.dp)) {
                                    EllaAssistantMessageCard(
                                        message = msg,
                                        isSpeaking = isSpeaking,
                                        onToggleSpeak = {
                                            if (isSpeaking) {
                                                AutonomousApp.ttsManager.stop()
                                            } else {
                                                AutonomousApp.ttsManager.speak(msg.text)
                                            }
                                        },
                                        onCopy = {
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            val clip = ClipData.newPlainText("Assistant Response", msg.text)
                                            clipboard.setPrimaryClip(clip)
                                            AutonomousApp.deviceActionManager.vibrate(30)
                                            Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                                        },
                                        onExecutePrompt = onExecuteCommand
                                    )
                                }
                            }
                        }

                        if (isExecuting) {
                            item {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(DarkSurfaceVariant.copy(alpha = 0.85f))
                                        .border(1.dp, DarkBorder, RoundedCornerShape(16.dp))
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = EllaGradient1
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = statusMessage.ifBlank { "Analyzing screen & executing autonomous actions..." },
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                        color = TextPrimary
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // BOTTOM INPUT SECTION
                    OverlayBottomInputSection(
                        chatInputText = chatInputText,
                        onChatInputChange = { chatInputText = it },
                        isListeningToSpeech = helperListening,
                        isExecuting = isExecuting,
                        gradientBorder = gradientBorder,
                        pulseGlow = pulseGlow,
                        speechHelper = speechHelper,
                        onSpeechToggle = { listening ->
                            if (listening) {
                                speechHelper?.startListening(continuous = true)
                            } else {
                                speechHelper?.stopListening()
                            }
                        },
                        onExecuteCommand = onExecuteCommand,
                        onClearInput = { chatInputText = "" }
                    )
                }
            }
        } else {
            // Handset / Phone Layout: Full-width HUD with top-down conversation and slide drawer
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.Top
            ) {
                // 1. TOP BAR (Chat History Icon on Phone, Active App Context, Close Icon)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Chat History Button
                    IconButton(
                        onClick = { isHistoryOpen = true },
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(DarkSurfaceVariant.copy(alpha = 0.8f))
                            .border(1.dp, DarkBorder, CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = "Chat History",
                            tint = EllaGradient1,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Active App / Context Indicator Pill
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(DarkSurfaceVariant.copy(alpha = 0.85f))
                            .border(1.dp, DarkBorder, RoundedCornerShape(16.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (isExecuting || isSpeaking) EmeraldSuccess else CyanPrimary)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            val cleanPkg = activePackage.substringAfterLast(".").replaceFirstChar { it.uppercase() }
                            Text(
                                text = if (cleanPkg.isNotBlank() && cleanPkg != "Launcher") "App: $cleanPkg" else "Autonomous Ella",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                ),
                                color = TextPrimary
                            )
                        }
                    }

                    // Close Button
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(DarkSurfaceVariant.copy(alpha = 0.8f))
                            .border(1.dp, DarkBorder, CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Overlay",
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // 2. CONVERSATION VIEW (Starts right from top, takes full weight(1f))
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.Top,
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(chatMessages.takeLast(6), key = { it.id }) { msg ->
                        if (msg.isUser) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.End
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(EllaBubbleUser)
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = msg.text,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 14.sp
                                            ),
                                            color = Color.White
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.7f),
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            }
                        } else {
                            Box(modifier = Modifier.padding(vertical = 4.dp)) {
                                EllaAssistantMessageCard(
                                    message = msg,
                                    isSpeaking = isSpeaking,
                                    onToggleSpeak = {
                                        if (isSpeaking) {
                                            AutonomousApp.ttsManager.stop()
                                        } else {
                                            AutonomousApp.ttsManager.speak(msg.text)
                                        }
                                    },
                                    onCopy = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        val clip = ClipData.newPlainText("Assistant Response", msg.text)
                                        clipboard.setPrimaryClip(clip)
                                        AutonomousApp.deviceActionManager.vibrate(30)
                                        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                                    },
                                    onExecutePrompt = onExecuteCommand
                                )
                            }
                        }
                    }

                    if (isExecuting) {
                        item {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(DarkSurfaceVariant.copy(alpha = 0.85f))
                                    .border(1.dp, DarkBorder, RoundedCornerShape(16.dp))
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = EllaGradient1
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = statusMessage.ifBlank { "Analyzing screen & executing autonomous actions..." },
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                    color = TextPrimary
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // 3. BOTTOM INPUT SECTION
                OverlayBottomInputSection(
                    chatInputText = chatInputText,
                    onChatInputChange = { chatInputText = it },
                    isListeningToSpeech = helperListening,
                    isExecuting = isExecuting,
                    gradientBorder = gradientBorder,
                    pulseGlow = pulseGlow,
                    speechHelper = speechHelper,
                    onSpeechToggle = { listening ->
                        if (listening) {
                            speechHelper?.startListening(continuous = true)
                        } else {
                            speechHelper?.stopListening()
                        }
                    },
                    onExecuteCommand = onExecuteCommand,
                    onClearInput = { chatInputText = "" }
                )
            }

            // Chat History Sidebar Drawer for Phone
            ChatHistorySidebar(
                isOpen = isHistoryOpen,
                messages = chatMessages,
                onClose = { isHistoryOpen = false },
                onSelectMessage = { selectedMsg ->
                    isHistoryOpen = false
                    if (selectedMsg.isUser) {
                        AutonomousOverlayService.getInstance()?.setOverlayFocusable(false)
                        keyboardController?.hide()
                        onExecuteCommand(selectedMsg.text)
                    }
                },
                onDeleteMessage = { id ->
                    AutonomousApp.coreEngine.deleteChatMessage(id)
                },
                onClearAll = {
                    AutonomousApp.coreEngine.clearChatHistory()
                    isHistoryOpen = false
                }
            )
        }
    }
}

@Composable
fun OverlayBottomInputSection(
    chatInputText: String,
    onChatInputChange: (String) -> Unit,
    isListeningToSpeech: Boolean,
    isExecuting: Boolean,
    gradientBorder: Brush,
    pulseGlow: Float,
    speechHelper: SpeechRecognitionHelper?,
    onSpeechToggle: (Boolean) -> Unit,
    onExecuteCommand: (String) -> Unit,
    onClearInput: () -> Unit
) {
    val keyboardController = LocalSoftwareKeyboardController.current

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.Start
    ) {
        // Model Tag Pill
        Box(
            modifier = Modifier
                .padding(start = 12.dp, bottom = 6.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White.copy(alpha = 0.95f))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = "DeepSeek-R1",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp
                ),
                color = Color(0xFF4338CA)
            )
        }

        // Horizontal Scrolling Prompt Suggestions
        val suggestions = listOf(
            "Champions Final: FREE 100MB 🔥",
            "GTA 6 Changes Gun Mechanics for Realism! 🎮",
            "Pause current playing music 🎵",
            "Resume music playback ▶️",
            "Battery & Memory Diagnostic ⚡",
            "Search YouTube for Relax Lofi 🎧",
            "Toggle device flashlight 💡",
            "Scroll to bottom of active screen 📜"
        )

        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(suggestions) { suggestion ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.White.copy(alpha = 0.92f))
                        .border(1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(20.dp))
                        .clickable {
                            AutonomousOverlayService.getInstance()?.setOverlayFocusable(false)
                            keyboardController?.hide()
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
                            onExecuteCommand(cmd)
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = suggestion,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = Color(0xFF1E293B)
                    )
                }
            }
        }

        // Capsule Input Bar with Illuminated Gradient Border
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(32.dp))
                .border(1.8.dp, gradientBorder, RoundedCornerShape(32.dp)),
            color = Color.White.copy(alpha = 0.95f),
            shadowElevation = 16.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Synthesizer Dots when listening and input is empty
                if (isListeningToSpeech && chatInputText.isBlank()) {
                    VoiceSynthesizerDots(
                        isListening = true,
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 12.dp)
                    )
                } else {
                    // Text Input Field - requests focus on focus change, drops it on send/exit
                    OutlinedTextField(
                        value = chatInputText,
                        onValueChange = onChatInputChange,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .onFocusChanged { focusState ->
                                AutonomousOverlayService.getInstance()?.setOverlayFocusable(focusState.isFocused)
                            },
                        placeholder = {
                            Text(
                                text = if (isListeningToSpeech) "Listening to your voice..." else "Feel free to ask me any questions...",
                                fontSize = 13.sp,
                                color = Color(0xFF94A3B8)
                            )
                        },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = Color(0xFF1E293B),
                            fontSize = 13.sp
                        ),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (chatInputText.isNotBlank() && !isExecuting) {
                                    val toSend = chatInputText.trim()
                                    onClearInput()
                                    keyboardController?.hide()
                                    AutonomousOverlayService.getInstance()?.setOverlayFocusable(false)
                                    onExecuteCommand(toSend)
                                }
                            }
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            cursorColor = EllaGradient1
                        )
                    )
                }

                // Right Controls: Keyboard Switch / Mic / Send Plane
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (chatInputText.isNotBlank()) {
                        IconButton(
                            onClick = {
                                if (!isExecuting) {
                                    val toSend = chatInputText.trim()
                                    onClearInput()
                                    keyboardController?.hide()
                                    AutonomousOverlayService.getInstance()?.setOverlayFocusable(false)
                                    onExecuteCommand(toSend)
                                }
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send Message",
                                tint = EllaGradient1,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    } else {
                        IconButton(
                            onClick = {
                                if (isListeningToSpeech) {
                                    speechHelper?.stopListening()
                                    onSpeechToggle(false)
                                } else {
                                    speechHelper?.startListening(continuous = false)
                                    onSpeechToggle(true)
                                }
                            },
                            modifier = Modifier
                                .size(36.dp)
                                .scale(if (isListeningToSpeech) pulseGlow else 1f)
                        ) {
                            Icon(
                                imageVector = if (isListeningToSpeech) Icons.Default.GraphicEq else Icons.Default.Mic,
                                contentDescription = "Microphone",
                                tint = if (isListeningToSpeech) EllaGradient4 else Color(0xFF64748B),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(2.dp))

                    IconButton(
                        onClick = {
                            AutonomousOverlayService.getInstance()?.setOverlayFocusable(false)
                            keyboardController?.hide()
                            val quickQuery = "Provide current screen summary and available interactive buttons"
                            onExecuteCommand(quickQuery)
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "More Tools",
                            tint = Color(0xFF64748B),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EllaAssistantMessageCard(
    message: HudChatMessage,
    isSpeaking: Boolean,
    onToggleSpeak: () -> Unit,
    onCopy: () -> Unit,
    onExecutePrompt: (String) -> Unit
) {
    var isThoughtOpen by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .border(1.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(24.dp)),
        color = Color.White.copy(alpha = 0.94f),
        shadowElevation = 12.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Main AI Response Text
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Normal
                ),
                color = Color(0xFF1E293B)
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Subtitle Note (AI reference only / actions)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Generated by AI, for reference only",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        color = Color(0xFF94A3B8)
                    )
                )

                // Tool Action Icons (Speaker, Copy)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Speaker TTS Button (Waveform / Speaker)
                    IconButton(
                        onClick = onToggleSpeak,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = if (isSpeaking) Icons.Default.GraphicEq else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Read Aloud",
                            tint = if (isSpeaking) EllaGradient1 else Color(0xFF64748B),
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    // Copy Button
                    IconButton(
                        onClick = {
                            copied = true
                            onCopy()
                        },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                            contentDescription = "Copy Text",
                            tint = if (copied) EmeraldSuccess else Color(0xFF64748B),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Thought Accordion (BTS Reasoning)
            if (!message.thought.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFF1F5F9))
                        .border(0.8.dp, Color(0xFFE2E8F0), RoundedCornerShape(12.dp))
                        .clickable { isThoughtOpen = !isThoughtOpen }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Psychology,
                                    contentDescription = null,
                                    tint = EllaGradient1,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Thought Process",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    ),
                                    color = Color(0xFF475569)
                                )
                            }
                            Icon(
                                imageVector = if (isThoughtOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = Color(0xFF475569),
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        if (isThoughtOpen) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = message.thought,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                    fontFamily = FontFamily.Monospace
                                ),
                                color = Color(0xFF334155)
                            )
                        }
                    }
                }
            }

            // Executed Autonomous Actions Badges
            if (message.actionsExecuted.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    message.actionsExecuted.forEach { action ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFFDCFCE7))
                                .border(0.5.dp, Color(0xFF86EFAC), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "⚡ $action",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = Color(0xFF166534)
                            )
                        }
                    }
                }
            }

            // Detected On-Screen Buttons from third-party apps
            if (message.detectedButtons.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Tap on-screen button to trigger:",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = EllaGradient1
                    )
                )
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    message.detectedButtons.forEach { btn ->
                        val isAffirmative = listOf("accept", "agree", "allow", "continue", "yes", "ok", "got it", "confirm")
                            .any { btn.label.contains(it, ignoreCase = true) }
                        val isNegative = listOf("reject", "deny", "cancel", "don't allow", "no", "dismiss", "close")
                            .any { btn.label.contains(it, ignoreCase = true) }

                        val bg = when {
                            isAffirmative -> Color(0xFFDCFCE7)
                            isNegative -> Color(0xFFFFE4E6)
                            else -> Color(0xFFEEF2FF)
                        }
                        val txtColor = when {
                            isAffirmative -> Color(0xFF166534)
                            isNegative -> Color(0xFF9F1239)
                            else -> Color(0xFF3730A3)
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(bg)
                                .clickable {
                                    CoroutineScope(Dispatchers.IO).launch {
                                        AutonomousApp.coreEngine.confirmAndClickDetectedButton(btn)
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = btn.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                ),
                                color = txtColor
                            )
                        }
                    }
                }
            }

            // Suggested follow-up prompt chips (matching Tecno Ella screenshot)
            Spacer(modifier = Modifier.height(10.dp))
            val followUps = listOf(
                "Can you help me with a task?",
                "I need help with something",
                "Actually I have a question for you"
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                followUps.forEach { chipText ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFFF1F5F9))
                            .border(0.8.dp, Color(0xFFE2E8F0), RoundedCornerShape(16.dp))
                            .clickable { onExecutePrompt(chipText) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = chipText,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 11.sp,
                                color = Color(0xFF475569)
                            )
                        )
                    }
                }
            }
        }
    }
}
