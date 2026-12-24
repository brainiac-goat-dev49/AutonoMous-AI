package com.example.service

import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VolumeMute
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.foundation.Image
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import com.example.data.TimelineBlock
import com.example.device.AttachmentManager
import com.example.device.MicSessionCoordinator
import com.example.device.PendingAttachment
import com.example.device.SpeechRecognitionHelper
import com.example.ui.AttachmentPickerActivity
import com.example.ui.components.AutonomousStepsTimeline
import com.example.ui.components.ChatHistoryContent
import com.example.ui.components.ChatHistorySidebar
import com.example.ui.components.ChronologicalTimelineBlocks
import com.example.ui.components.FormattedMessageText
import com.example.ui.components.ListeningWaveformBars
import com.example.ui.components.OverlayMediaPickerSheet
import com.example.ui.components.VoiceSynthesizerDots
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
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
        const val ACTION_SHOW_BUBBLE = "com.example.action.SHOW_BUBBLE"
        const val ACTION_HIDE_OVERLAY = "com.example.action.HIDE_OVERLAY"
        const val ACTION_HIDE_COMPLETELY = "com.example.action.HIDE_COMPLETELY"
        const val EXTRA_OPENED_BY_WAKE_WORD = "extra_opened_by_wake_word"
        const val EXTRA_INITIAL_COMMAND = "extra_initial_command"

        private var instance: AutonomousOverlayService? = null
        fun getInstance(): AutonomousOverlayService? = instance

        fun showOverlay(
            context: Context,
            openedByWakeWord: Boolean = false,
            initialCommand: String? = null
        ) {
            val intent = Intent(context, AutonomousOverlayService::class.java).apply {
                action = ACTION_SHOW_OVERLAY
                putExtra(EXTRA_OPENED_BY_WAKE_WORD, openedByWakeWord)
                if (!initialCommand.isNullOrBlank()) {
                    putExtra(EXTRA_INITIAL_COMMAND, initialCommand)
                }
            }
            context.startService(intent)
        }

        fun showBubble(context: Context) {
            val intent = Intent(context, AutonomousOverlayService::class.java).apply {
                action = ACTION_SHOW_BUBBLE
            }
            context.startService(intent)
        }

        fun hideOverlay(context: Context) {
            val intent = Intent(context, AutonomousOverlayService::class.java).apply {
                action = ACTION_HIDE_OVERLAY
            }
            context.startService(intent)
        }

        fun hideCompletely(context: Context) {
            val intent = Intent(context, AutonomousOverlayService::class.java).apply {
                action = ACTION_HIDE_COMPLETELY
            }
            context.startService(intent)
        }
    }

    private var windowManager: WindowManager? = null
    private var overlayView: ComposeView? = null
    private var isOverlayAttached = false
    private var windowLayoutParams: WindowManager.LayoutParams? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val openedByWakeWordFlow = MutableStateFlow(false)
    private val wakeTriggerFlow = MutableStateFlow(0L)
    private val initialCommandFlow = MutableStateFlow<String?>(null)
    private val bubbleDockedLeftFlow = MutableStateFlow(true)
    private var dragAccumulatedX = 0
    private var dragAccumulatedY = 280

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        bubbleDockedLeftFlow.value = AutonomousApp.preferencesManager.bubbleDockedLeft
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    fun setOverlayFocusable(focusable: Boolean) {
        runOnMain {
            val view = overlayView ?: return@runOnMain
            val wm = windowManager ?: return@runOnMain
            val params = windowLayoutParams ?: return@runOnMain
            if (OverlayHudStateCoordinator.displayMode.value == OverlayDisplayMode.COLLAPSED_BUBBLE && focusable) {
                return@runOnMain
            }
            val currentFocusable = (params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) == 0
            if (currentFocusable == focusable) return@runOnMain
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
    }

    private fun setOverlayPassthroughInternal(passthrough: Boolean) {
        val view = overlayView ?: return
        val wm = windowManager ?: return
        val params = windowLayoutParams ?: return
        if (passthrough) {
            params.flags = params.flags or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        } else {
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        try {
            wm.updateViewLayout(view, params)
        } catch (e: Exception) {
            Log.w("AutonomousOverlay", "Error updating overlay passthrough: ${e.message}")
        }
    }

    fun setOverlayPassthrough(passthrough: Boolean) {
        runOnMain {
            setOverlayPassthroughInternal(passthrough)
        }
    }

    fun setPerceptionHidden(hidden: Boolean) {
        OverlayHudStateCoordinator.setTemporarilyHiddenForPerception(hidden)
        runOnMain {
            val view = overlayView ?: return@runOnMain
            if (hidden) {
                view.alpha = 0f
                view.visibility = View.INVISIBLE
                setOverlayPassthroughInternal(true)
            } else {
                view.visibility = View.VISIBLE
                view.alpha = 1f
                setOverlayPassthroughInternal(false)
            }
        }
    }

    fun setOverlayAlpha(alpha: Float) {
        runOnMain {
            overlayView?.alpha = alpha.coerceIn(0f, 1f)
        }
    }

    fun collapseToBubble() {
        runOnMain {
            OverlayHudStateCoordinator.setDisplayMode(OverlayDisplayMode.COLLAPSED_BUBBLE, this)
            applyWindowMode(OverlayDisplayMode.COLLAPSED_BUBBLE)
        }
    }

    fun expandFromBubble() {
        runOnMain {
            openedByWakeWordFlow.value = false
            OverlayHudStateCoordinator.setDisplayMode(OverlayDisplayMode.EXPANDED_HUD, this)
            applyWindowMode(OverlayDisplayMode.EXPANDED_HUD)
        }
    }

    fun startBubbleDrag() {
        runOnMain {
            val view = overlayView ?: return@runOnMain
            val wm = windowManager ?: return@runOnMain
            val params = windowLayoutParams ?: return@runOnMain
            if (OverlayHudStateCoordinator.displayMode.value != OverlayDisplayMode.COLLAPSED_BUBBLE) return@runOnMain

            val density = resources.displayMetrics.density
            val screenW = resources.displayMetrics.widthPixels
            val viewW = view.width.takeIf { it > 0 } ?: (60f * density).toInt()
            val dockedLeft = AutonomousApp.preferencesManager.bubbleDockedLeft
            dragAccumulatedX = if (dockedLeft) {
                params.x
            } else {
                (screenW - viewW - params.x).coerceAtLeast(0)
            }
            dragAccumulatedY = params.y
            params.gravity = Gravity.TOP or Gravity.START
            params.x = dragAccumulatedX
            params.y = dragAccumulatedY
            runCatching { wm.updateViewLayout(view, params) }
        }
    }

    fun dragBubbleBy(dx: Float, dy: Float) {
        runOnMain {
            val view = overlayView ?: return@runOnMain
            val wm = windowManager ?: return@runOnMain
            val params = windowLayoutParams ?: return@runOnMain
            if (OverlayHudStateCoordinator.displayMode.value != OverlayDisplayMode.COLLAPSED_BUBBLE) return@runOnMain

            val density = resources.displayMetrics.density
            val screenW = resources.displayMetrics.widthPixels
            val screenH = resources.displayMetrics.heightPixels
            val viewW = view.width.takeIf { it > 0 } ?: (60f * density).toInt()
            val minY = (32f * density).toInt()
            val maxY = (screenH - (96f * density).toInt()).coerceAtLeast(minY)

            dragAccumulatedX = (dragAccumulatedX + dx.roundToInt()).coerceIn(0, (screenW - viewW).coerceAtLeast(0))
            dragAccumulatedY = (dragAccumulatedY + dy.roundToInt()).coerceIn(minY, maxY)
            params.gravity = Gravity.TOP or Gravity.START
            params.x = dragAccumulatedX
            params.y = dragAccumulatedY
            runCatching { wm.updateViewLayout(view, params) }
        }
    }

    fun endBubbleDrag() {
        runOnMain {
            val view = overlayView ?: return@runOnMain
            val density = resources.displayMetrics.density
            val screenW = resources.displayMetrics.widthPixels
            val viewW = view.width.takeIf { it > 0 } ?: (60f * density).toInt()
            val bubbleSizePx = (56f * density).toInt()
            val wasDockedLeft = AutonomousApp.preferencesManager.bubbleDockedLeft
            val bubbleCenterX = if (wasDockedLeft) {
                dragAccumulatedX + bubbleSizePx / 2
            } else {
                dragAccumulatedX + (viewW - bubbleSizePx / 2)
            }
            val dockLeft = bubbleCenterX < screenW / 2
            AutonomousApp.preferencesManager.bubbleDockedLeft = dockLeft
            AutonomousApp.preferencesManager.bubbleYOffsetPx = dragAccumulatedY
            bubbleDockedLeftFlow.value = dockLeft
            applyWindowMode(OverlayDisplayMode.COLLAPSED_BUBBLE)
        }
    }

    @Suppress("DEPRECATION")
    private fun lockWindowFlags(): Int =
        WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON

    private fun applyWindowMode(mode: OverlayDisplayMode) {
        val view = overlayView ?: return
        val wm = windowManager ?: return
        val params = windowLayoutParams ?: return
        val lockFlags = lockWindowFlags()

        if (mode == OverlayDisplayMode.COLLAPSED_BUBBLE) {
            val density = resources.displayMetrics.density
            val dockedLeft = AutonomousApp.preferencesManager.bubbleDockedLeft
            bubbleDockedLeftFlow.value = dockedLeft
            val edgeMarginPx = (10f * density).toInt()
            val minY = (36f * density).toInt()
            val maxY = (resources.displayMetrics.heightPixels - (110f * density).toInt()).coerceAtLeast(minY)
            val savedY = AutonomousApp.preferencesManager.bubbleYOffsetPx.coerceIn(minY, maxY)

            params.width = WindowManager.LayoutParams.WRAP_CONTENT
            params.height = WindowManager.LayoutParams.WRAP_CONTENT
            params.gravity = Gravity.TOP or (if (dockedLeft) Gravity.START else Gravity.END)
            params.x = edgeMarginPx
            params.y = savedY
            params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                lockFlags
        } else {
            params.width = WindowManager.LayoutParams.MATCH_PARENT
            params.height = WindowManager.LayoutParams.MATCH_PARENT
            params.gravity = Gravity.CENTER
            params.x = 0
            params.y = 0
            params.flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS or
                lockFlags
        }

        if (isOverlayAttached) {
            runCatching { wm.updateViewLayout(view, params) }
                .onFailure { Log.w("AutonomousOverlay", "updateViewLayout failed: ${it.message}") }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_HIDE_OVERLAY, ACTION_HIDE_COMPLETELY -> hideOverlay()
            ACTION_SHOW_BUBBLE -> showOverlay(
                targetMode = OverlayDisplayMode.COLLAPSED_BUBBLE,
                openedByWakeWord = false,
                initialCommand = null
            )
            else -> {
                val openedByWake = intent?.getBooleanExtra(EXTRA_OPENED_BY_WAKE_WORD, false) ?: false
                val initialCmd = intent?.getStringExtra(EXTRA_INITIAL_COMMAND)?.takeIf { it.isNotBlank() }
                showOverlay(
                    targetMode = OverlayDisplayMode.EXPANDED_HUD,
                    openedByWakeWord = openedByWake,
                    initialCommand = initialCmd
                )
            }
        }
        return START_NOT_STICKY
    }

    private fun showOverlay(
        targetMode: OverlayDisplayMode = OverlayDisplayMode.EXPANDED_HUD,
        openedByWakeWord: Boolean = false,
        initialCommand: String? = null
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            OverlayHudStateCoordinator.setDisplayMode(OverlayDisplayMode.HIDDEN, this)
            stopSelf()
            return
        }

        openedByWakeWordFlow.value = openedByWakeWord
        if (!initialCommand.isNullOrBlank()) {
            initialCommandFlow.value = initialCommand
        }
        if (openedByWakeWord) {
            wakeTriggerFlow.value = System.currentTimeMillis()
        }

        OverlayHudStateCoordinator.setDisplayMode(targetMode, this)

        if (isOverlayAttached) {
            applyWindowMode(targetMode)
            return
        }

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val lockFlags = lockWindowFlags()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS or
                lockFlags,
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
                    val displayMode by OverlayHudStateCoordinator.displayMode.collectAsState()
                    val dismissedMiniCardId by OverlayHudStateCoordinator.dismissedMiniCardMessageId.collectAsState()
                    val dockedLeft by bubbleDockedLeftFlow.collectAsState()
                    val openedByWake by openedByWakeWordFlow.collectAsState()
                    val wakeTriggerId by wakeTriggerFlow.collectAsState()
                    val pendingInitialCmd by initialCommandFlow.collectAsState()

                    if (displayMode == OverlayDisplayMode.COLLAPSED_BUBBLE) {
                        AutonomousBubbleAndSideCard(
                            dockedLeft = dockedLeft,
                            dismissedMiniCardId = dismissedMiniCardId,
                            onExpandHud = { expandFromBubble() },
                            onDismissMiniCard = { msgId ->
                                OverlayHudStateCoordinator.dismissMiniCardFor(msgId)
                            },
                            onDragStart = { startBubbleDrag() },
                            onDragDelta = { dx, dy -> dragBubbleBy(dx, dy) },
                            onDragEnd = { endBubbleDrag() }
                        )
                    } else if (displayMode == OverlayDisplayMode.EXPANDED_HUD) {
                        AutonomousEllaOverlayContent(
                            openedByWakeWord = openedByWake,
                            wakeTriggerId = wakeTriggerId,
                            initialCommand = pendingInitialCmd,
                            onInitialCommandConsumed = { initialCommandFlow.value = null },
                            onCollapseToBubble = { collapseToBubble() },
                            onDismiss = { hideOverlay() },
                            onExecuteCommand = { cmd, attachment ->
                                CoroutineScope(Dispatchers.IO).launch {
                                    val effectivePrompt = buildString {
                                        if (cmd.isNotBlank()) {
                                            append(cmd)
                                        } else if (attachment != null) {
                                            append("Analyze the attached file: ${attachment.displayName}")
                                        }
                                        if (attachment?.textContent != null && attachment.textContent.isNotBlank()) {
                                            append("\n\n--- Attached File: ${attachment.displayName} ---\n")
                                            append(attachment.textContent.take(16000))
                                        }
                                    }
                                    AutonomousApp.coreEngine.executeDirective(
                                        prompt = effectivePrompt,
                                        source = AutonomousLog.SOURCE_HUD,
                                        speakOutput = true,
                                        bitmap = attachment?.bitmap,
                                        attachmentBytes = if (attachment?.bitmap == null && attachment?.textContent == null) attachment?.rawBytes else null,
                                        attachmentMimeType = if (attachment?.bitmap == null && attachment?.textContent == null) attachment?.mimeType else null
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }

        applyWindowMode(targetMode)

        try {
            windowManager?.addView(overlayView, params)
            isOverlayAttached = true
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun hideOverlay() {
        OverlayHudStateCoordinator.setDisplayMode(OverlayDisplayMode.HIDDEN, this)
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
        OverlayHudStateCoordinator.setDisplayMode(OverlayDisplayMode.HIDDEN, this)
        if (isOverlayAttached && overlayView != null) {
            try {
                windowManager?.removeView(overlayView)
            } catch (_: Exception) {}
            isOverlayAttached = false
            overlayView = null
        }
    }
}

@Composable
fun AutonomousBubbleAndSideCard(
    dockedLeft: Boolean,
    dismissedMiniCardId: String?,
    onExpandHud: () -> Unit,
    onDismissMiniCard: (String) -> Unit,
    onDragStart: () -> Unit,
    onDragDelta: (Float, Float) -> Unit,
    onDragEnd: () -> Unit
) {
    val isExecuting by AutonomousApp.coreEngine.isExecuting.collectAsState()
    val statusMessage by AutonomousApp.coreEngine.currentStatusMessage.collectAsState()
    val chatMessages by AutonomousApp.coreEngine.chatMessages.collectAsState()

    val latestAssistant = remember(chatMessages) {
        chatMessages.lastOrNull { !it.isUser && (it.text.isNotBlank() || it.timelineBlocks.isNotEmpty() || it.isStreaming) }
    }
    val showMiniCard = latestAssistant != null && latestAssistant.id != dismissedMiniCardId

    val infiniteTransition = rememberInfiniteTransition(label = "bubble_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bubble_scale"
    )

    val gradientBrush = remember {
        Brush.linearGradient(listOf(EllaGradient1, EllaGradient2, EllaGradient3, EllaGradient4))
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val bubbleComposable: @Composable () -> Unit = {
            Surface(
                onClick = onExpandHud,
                shape = CircleShape,
                color = DarkBackground.copy(alpha = 0.95f),
                shadowElevation = 10.dp,
                border = BorderStroke(2.dp, gradientBrush),
                modifier = Modifier
                    .size(56.dp)
                    .scale(if (isExecuting) pulseScale else 1f)
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { onDragStart() },
                            onDragEnd = { onDragEnd() },
                            onDragCancel = { onDragEnd() },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                onDragDelta(dragAmount.x, dragAmount.y)
                            }
                        )
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isExecuting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(44.dp),
                            strokeWidth = 2.5.dp,
                            color = CyanPrimary
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = "Open AI HUD",
                        tint = if (isExecuting) CyanPrimary else Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        val miniCardComposable: @Composable () -> Unit = {
            if (showMiniCard && latestAssistant != null) {
                val previewText = remember(latestAssistant, statusMessage, isExecuting) {
                    val lastBlockText = latestAssistant.timelineBlocks.lastOrNull {
                        (it.kind == TimelineBlock.KIND_SUMMARY || it.kind == TimelineBlock.KIND_TEXT) && it.text.isNotBlank()
                    }?.text
                    val raw = lastBlockText ?: latestAssistant.text
                    when {
                        raw.isNotBlank() -> raw.trim()
                        isExecuting && statusMessage.isNotBlank() -> statusMessage
                        else -> "Working through steps..."
                    }
                }
                val isErr = latestAssistant.isError

                Surface(
                    onClick = onExpandHud,
                    shape = RoundedCornerShape(18.dp),
                    color = if (isErr) Color(0xFFFFF1F2) else Color.White.copy(alpha = 0.96f),
                    border = BorderStroke(
                        1.2.dp,
                        if (isErr) RoseDanger.copy(alpha = 0.7f) else EllaGradient1.copy(alpha = 0.45f)
                    ),
                    shadowElevation = 10.dp,
                    modifier = Modifier.widthIn(min = 168.dp, max = 236.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(start = 12.dp, top = 6.dp, end = 4.dp, bottom = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (isErr) RoseDanger else if (isExecuting) EmeraldSuccess else EllaGradient1)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isErr) "Request Failed" else if (isExecuting) "Working..." else "Autonomous AI",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (isErr) RoseDanger else Color(0xFF4338CA)
                                )
                            }

                            IconButton(
                                onClick = { onDismissMiniCard(latestAssistant.id) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Hide reply card",
                                    tint = Color(0xFF64748B),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Text(
                            text = previewText,
                            maxLines = 5,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            ),
                            color = if (isErr) Color(0xFF881337) else Color(0xFF1E293B),
                            modifier = Modifier.padding(end = 8.dp)
                        )
                    }
                }
            }
        }

        if (dockedLeft) {
            bubbleComposable()
            miniCardComposable()
        } else {
            miniCardComposable()
            bubbleComposable()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutonomousEllaOverlayContent(
    openedByWakeWord: Boolean = false,
    wakeTriggerId: Long = 0L,
    initialCommand: String? = null,
    onInitialCommandConsumed: () -> Unit = {},
    onCollapseToBubble: () -> Unit = {},
    onDismiss: () -> Unit,
    onExecuteCommand: (String, PendingAttachment?) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var chatInputText by remember { mutableStateOf("") }
    var isHistoryOpen by remember { mutableStateOf(false) }
    var isThoughtExpanded by remember { mutableStateOf(false) }
    var isFeedbackGiven by remember { mutableStateOf<Boolean?>(null) }
    var hasCopiedLastResponse by remember { mutableStateOf(false) }
    var isDictationMode by remember { mutableStateOf(false) }
    var dictationBaseText by remember { mutableStateOf("") }
    // Only auto-open in live voice-listening ||||| mode when launched by the wake word.
    var isVoiceInputVisible by remember { mutableStateOf(openedByWakeWord) }
    var autoListenArmed by remember { mutableStateOf(openedByWakeWord) }
    var isManualMicMuted by remember { mutableStateOf(!openedByWakeWord) }
    var showMediaPickerSheet by remember { mutableStateOf(false) }

    val isExecuting by AutonomousApp.coreEngine.isExecuting.collectAsState()
    val statusMessage by AutonomousApp.coreEngine.currentStatusMessage.collectAsState()
    val isSpeaking by AutonomousApp.ttsManager.isSpeaking.collectAsState()
    val chatMessages by AutonomousApp.coreEngine.chatMessages.collectAsState()
    val chatSessions by AutonomousApp.coreEngine.chatSessions.collectAsState()
    val currentSessionId by AutonomousApp.coreEngine.currentSessionId.collectAsState()
    val activePackage by AutonomousAccessibilityService.currentActivePackage.collectAsState()
    val pendingAttachment by AttachmentManager.pendingAttachment.collectAsState()
    val isPhoneCallActive by MicSessionCoordinator.isPhoneCallActive.collectAsState()
    val isPickerOpen by MicSessionCoordinator.isAttachmentPickerOpen.collectAsState()

    val keyboardController = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()

    // Auto-scroll reliably to the VERY END of the latest message (using terminal anchor item)
    val lastMsg = chatMessages.lastOrNull()
    val lastBlockCount = lastMsg?.timelineBlocks?.size ?: 0
    val lastStepCount = lastMsg?.steps?.size ?: 0
    val lastTextLen = lastMsg?.text?.length ?: 0
    val bottomAnchorIndex = chatMessages.size + (if (isExecuting) 1 else 0)

    LaunchedEffect(chatMessages.size, lastBlockCount, lastStepCount, lastTextLen, isExecuting) {
        if (chatMessages.isNotEmpty() || isExecuting) {
            listState.scrollToItem(bottomAnchorIndex)
        }
    }

    // Single coordinated speech recognition helper (never competes with background service!)
    var speechHelper by remember { mutableStateOf<SpeechRecognitionHelper?>(null) }
    val helperListening by speechHelper?.isListening?.collectAsState() ?: remember { mutableStateOf(false) }
    val helperRmsDb by speechHelper?.rmsDb?.collectAsState() ?: remember { mutableStateOf(0f) }

    val latestIsDictation = remember { mutableStateOf(false) }
    val latestBaseText = remember { mutableStateOf("") }
    latestIsDictation.value = isDictationMode
    latestBaseText.value = dictationBaseText

    // Disarm continuous HUD voice listening so it NEVER re-toggles automatically after an action completes.
    val disarmVoiceAfterAction: () -> Unit = {
        autoListenArmed = false
        isVoiceInputVisible = false
        isManualMicMuted = true
        isDictationMode = false
        MicSessionCoordinator.setHudDictationActive(false)
        speechHelper?.stopListening()
    }

    val executeAndDisarm: (String, PendingAttachment?) -> Unit = { cmd, att ->
        disarmVoiceAfterAction()
        onExecuteCommand(cmd, att)
    }

    // Re-arm voice input when a fresh wake-word trigger arrives while overlay is already visible
    val initialWakeTrigger = remember { wakeTriggerId }
    LaunchedEffect(wakeTriggerId) {
        if (wakeTriggerId != 0L && wakeTriggerId != initialWakeTrigger && openedByWakeWord) {
            chatInputText = ""
            isVoiceInputVisible = true
            autoListenArmed = true
            isManualMicMuted = false
            isDictationMode = false
            MicSessionCoordinator.setHudDictationActive(false)
            AutonomousOverlayService.getInstance()?.setOverlayFocusable(false)
        }
    }

    // Execute any trailing command spoken immediately after the wake word (e.g. "Hey Autonomous pause music")
    LaunchedEffect(initialCommand) {
        val cmd = initialCommand?.trim()
        if (!cmd.isNullOrBlank()) {
            onInitialCommandConsumed()
            executeAndDisarm(cmd, null)
        }
    }

    DisposableEffect(Unit) {
        // Tell background service immediately to release the microphone
        MicSessionCoordinator.setHudOverlayOpen(true)

        val helper = SpeechRecognitionHelper(
            context = AutonomousApp.instance,
            onHotwordDetected = { _ -> },
            onCommandReceived = { text ->
                if (text.isBlank()) return@SpeechRecognitionHelper
                if (latestIsDictation.value) {
                    // Single-shot chat input dictation: populate input box and finish dictation cleanly
                    val base = latestBaseText.value.trim()
                    chatInputText = if (base.isEmpty()) text else "$base $text"
                    isDictationMode = false
                    MicSessionCoordinator.setHudDictationActive(false)
                } else {
                    // Execute once and disarm HUD mic so it does NOT re-toggle after finishing
                    executeAndDisarm(text, null)
                }
            },
            onPartialText = { partial ->
                if (latestIsDictation.value && partial.isNotBlank()) {
                    val base = latestBaseText.value.trim()
                    chatInputText = if (base.isEmpty()) partial else "$base $partial"
                }
            },
            onSessionFinished = {
                if (latestIsDictation.value) {
                    isDictationMode = false
                    MicSessionCoordinator.setHudDictationActive(false)
                }
            }
        )
        speechHelper = helper

        onDispose {
            MicSessionCoordinator.setHudDictationActive(false)
            helper.destroy()
            MicSessionCoordinator.markMicReleased()
            MicSessionCoordinator.setHudOverlayOpen(false)
        }
    }

    // Coordinate microphone state cleanly: ONLY listen continuously when explicitly armed by wake word or mic tap
    LaunchedEffect(isSpeaking, isPhoneCallActive, isPickerOpen, isDictationMode, autoListenArmed, isManualMicMuted, isExecuting, speechHelper) {
        val helper = speechHelper ?: return@LaunchedEffect
        when {
            isSpeaking || isPhoneCallActive || isPickerOpen || isExecuting -> {
                helper.pause()
            }
            isDictationMode -> {
                // Handled explicitly by dictation toggle to give Android time to release prior session
            }
            !autoListenArmed || isManualMicMuted -> {
                helper.stopListening()
            }
            else -> {
                delay(500L)
                if (autoListenArmed && !isSpeaking && !isPhoneCallActive && !isPickerOpen && !isDictationMode && !isManualMicMuted && !isExecuting) {
                    helper.startListening(continuous = true)
                }
            }
        }
    }

    // Switch from voice ||||| bar -> text input box cleanly
    val stopVoiceToTextMode: () -> Unit = {
        disarmVoiceAfterAction()
        AutonomousOverlayService.getInstance()?.setOverlayFocusable(true)
    }

    // Switch back to live voice ||||| bar mode from text input
    val enterLiveVoiceMode: () -> Unit = {
        chatInputText = ""
        isVoiceInputVisible = true
        autoListenArmed = true
        isManualMicMuted = false
        isDictationMode = false
        MicSessionCoordinator.setHudDictationActive(false)
        keyboardController?.hide()
        AutonomousOverlayService.getInstance()?.setOverlayFocusable(false)
    }

    val captureCleanScreenAttachment: () -> Unit = {
        coroutineScope.launch {
            val svc = AutonomousOverlayService.getInstance()
            svc?.setOverlayAlpha(0f)
            delay(140L)
            val bmp = kotlinx.coroutines.withContext(Dispatchers.IO) {
                AutonomousAccessibilityService.getInstance()?.captureScreenBitmap()
            }
            svc?.setOverlayAlpha(1f)
            if (bmp != null) {
                AttachmentManager.setAttachment(
                    PendingAttachment(
                        uri = null,
                        displayName = "screen_capture.jpg",
                        mimeType = "image/jpeg",
                        sizeBytes = 0L,
                        bitmap = bmp
                    )
                )
            } else {
                Toast.makeText(context, "Enable Accessibility to capture screen", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val startHudDictation: () -> Unit = {
        if (!isVoiceInputVisible && chatInputText.isBlank()) {
            enterLiveVoiceMode()
        } else {
            val helper = speechHelper
            if (helper != null) {
                if (isDictationMode) {
                    helper.stopListening()
                    isDictationMode = false
                    MicSessionCoordinator.setHudDictationActive(false)
                } else {
                    dictationBaseText = chatInputText
                    isDictationMode = true
                    isManualMicMuted = false
                    MicSessionCoordinator.setHudDictationActive(true)
                    helper.pause()
                    coroutineScope.launch {
                        delay(200L)
                        if (isDictationMode && !isSpeaking && !isPhoneCallActive) {
                            helper.startListening(continuous = false)
                        }
                    }
                }
            }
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
                        sessions = chatSessions,
                        currentSessionId = currentSessionId,
                        onClose = null,
                        onNewChat = {
                            AutonomousApp.coreEngine.startNewChat()
                        },
                        onSelectSession = { sessionId ->
                            AutonomousApp.coreEngine.selectSession(sessionId)
                        },
                        onDeleteSession = { sessionId ->
                            AutonomousApp.coreEngine.deleteSession(sessionId)
                        },
                        onClearAll = {
                            AutonomousApp.coreEngine.clearAllSessions()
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

                        // Right controls: Hide completely & Collapse to Floating Bubble
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(DarkSurfaceVariant.copy(alpha = 0.8f))
                                    .border(1.dp, DarkBorder, CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VisibilityOff,
                                    contentDescription = "Hide Bubble and HUD",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }

                            IconButton(
                                onClick = onCollapseToBubble,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(DarkSurfaceVariant.copy(alpha = 0.8f))
                                    .border(1.dp, DarkBorder, CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Collapse to Floating Bubble",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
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
                        val latestAssistantId = chatMessages.lastOrNull { !it.isUser }?.id
                        items(chatMessages, key = { it.id }) { msg ->
                            if (msg.isUser) {
                                UserMessageBubble(
                                    text = msg.text,
                                    onCopy = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText("Message", msg.text))
                                        AutonomousApp.deviceActionManager.vibrate(25)
                                        Toast.makeText(context, "Copied message", Toast.LENGTH_SHORT).show()
                                    }
                                )
                            } else {
                                Box(modifier = Modifier.padding(vertical = 4.dp)) {
                                    EllaAssistantMessageCard(
                                        message = msg,
                                        isLatestAssistant = msg.id == latestAssistantId,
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
                                        onRetry = {
                                            AutonomousApp.coreEngine.retryMessage(msg)
                                        },
                                        onExecutePrompt = { p -> executeAndDisarm(p, null) }
                                    )
                                }
                            }
                        }

                        if (isExecuting) {
                            item(key = "tablet_executing_status") {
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
                                    Column {
                                        Text(
                                            text = statusMessage.ifBlank { "Analyzing screen & executing autonomous actions..." },
                                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = "Stay idle with your device while automation runs",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = CyanPrimary
                                        )
                                    }
                                }
                            }
                        }

                        item(key = "hud_bottom_anchor") {
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // In-HUD Media Picker Sheet (Tablet)
                    OverlayMediaPickerSheet(
                        visible = showMediaPickerSheet,
                        onDismiss = { showMediaPickerSheet = false },
                        onCaptureScreenNow = captureCleanScreenAttachment,
                        onAttachPending = { AttachmentManager.setAttachment(it) },
                        onBrowsePhotos = {
                            onDismiss()
                            AttachmentPickerActivity.launch(context, AttachmentPickerActivity.MODE_IMAGE)
                        },
                        onBrowseFiles = {
                            onDismiss()
                            AttachmentPickerActivity.launch(context, AttachmentPickerActivity.MODE_FILE)
                        }
                    )

                    // BOTTOM INPUT SECTION
                    OverlayBottomInputSection(
                        chatInputText = chatInputText,
                        onChatInputChange = { chatInputText = it },
                        isVoiceInputVisible = isVoiceInputVisible,
                        isListeningToSpeech = helperListening,
                        rmsDb = helperRmsDb,
                        isDictationMode = isDictationMode,
                        isExecuting = isExecuting,
                        gradientBorder = gradientBorder,
                        pulseGlow = pulseGlow,
                        pendingAttachment = pendingAttachment,
                        onRemoveAttachment = { AttachmentManager.clear() },
                        onStopVoiceToText = stopVoiceToTextMode,
                        onOpenMediaPicker = { showMediaPickerSheet = !showMediaPickerSheet },
                        onDictationToggle = startHudDictation,
                        onExecuteCommand = { cmd, att -> executeAndDisarm(cmd, att) },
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

                    // Right controls: Hide completely & Collapse to Floating Bubble
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(DarkSurfaceVariant.copy(alpha = 0.8f))
                                .border(1.dp, DarkBorder, CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VisibilityOff,
                                contentDescription = "Hide Bubble and HUD",
                                tint = TextSecondary,
                                modifier = Modifier.size(17.dp)
                            )
                        }

                        IconButton(
                            onClick = onCollapseToBubble,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(DarkSurfaceVariant.copy(alpha = 0.8f))
                                .border(1.dp, DarkBorder, CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Collapse to Floating Bubble",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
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
                    val latestAssistantId = chatMessages.lastOrNull { !it.isUser }?.id
                    items(chatMessages, key = { it.id }) { msg ->
                        if (msg.isUser) {
                            UserMessageBubble(
                                text = msg.text,
                                onCopy = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("Message", msg.text))
                                    AutonomousApp.deviceActionManager.vibrate(25)
                                    Toast.makeText(context, "Copied message", Toast.LENGTH_SHORT).show()
                                }
                            )
                        } else {
                            Box(modifier = Modifier.padding(vertical = 4.dp)) {
                                EllaAssistantMessageCard(
                                    message = msg,
                                    isLatestAssistant = msg.id == latestAssistantId,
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
                                    onRetry = {
                                        AutonomousApp.coreEngine.retryMessage(msg)
                                    },
                                    onExecutePrompt = { p -> executeAndDisarm(p, null) }
                                )
                            }
                        }
                    }

                    if (isExecuting) {
                        item(key = "phone_executing_status") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(DarkSurfaceVariant.copy(alpha = 0.85f))
                                    .border(1.dp, DarkBorder, RoundedCornerShape(16.dp))
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = EllaGradient1
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = statusMessage.ifBlank { "Analyzing screen & executing autonomous actions..." },
                                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                            color = TextPrimary,
                                            maxLines = 2
                                        )
                                        Text(
                                            text = "Stay idle with your device while automation runs",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = CyanPrimary
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(RoseDanger.copy(alpha = 0.18f))
                                        .border(1.dp, RoseDanger.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                        .clickable { AutonomousApp.coreEngine.cancelExecution() }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "Stop",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp
                                        ),
                                        color = RoseDanger
                                    )
                                }
                            }
                        }
                    }

                    item(key = "hud_bottom_anchor") {
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // In-HUD Media Picker Sheet (Phone)
                OverlayMediaPickerSheet(
                    visible = showMediaPickerSheet,
                    onDismiss = { showMediaPickerSheet = false },
                    onCaptureScreenNow = captureCleanScreenAttachment,
                    onAttachPending = { AttachmentManager.setAttachment(it) },
                    onBrowsePhotos = {
                        onDismiss()
                        AttachmentPickerActivity.launch(context, AttachmentPickerActivity.MODE_IMAGE)
                    },
                    onBrowseFiles = {
                        onDismiss()
                        AttachmentPickerActivity.launch(context, AttachmentPickerActivity.MODE_FILE)
                    }
                )

                // 3. BOTTOM INPUT SECTION
                OverlayBottomInputSection(
                    chatInputText = chatInputText,
                    onChatInputChange = { chatInputText = it },
                    isVoiceInputVisible = isVoiceInputVisible,
                    isListeningToSpeech = helperListening,
                    rmsDb = helperRmsDb,
                    isDictationMode = isDictationMode,
                    isExecuting = isExecuting,
                    gradientBorder = gradientBorder,
                    pulseGlow = pulseGlow,
                    pendingAttachment = pendingAttachment,
                    onRemoveAttachment = { AttachmentManager.clear() },
                    onStopVoiceToText = stopVoiceToTextMode,
                    onOpenMediaPicker = { showMediaPickerSheet = !showMediaPickerSheet },
                    onDictationToggle = startHudDictation,
                    onExecuteCommand = { cmd, att -> executeAndDisarm(cmd, att) },
                    onClearInput = { chatInputText = "" }
                )
            }

            // Chat History Sidebar Drawer for Phone (per-chat sessions)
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
}

@Composable
fun UserMessageBubble(
    text: String,
    onCopy: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    var copied by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .hoverable(interactionSource = interactionSource),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = {
                copied = true
                onCopy()
            },
            modifier = Modifier.size(34.dp)
        ) {
            Icon(
                imageVector = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                contentDescription = "Copy message",
                tint = when {
                    copied -> EmeraldSuccess
                    isHovered -> Color.White
                    else -> Color.White.copy(alpha = 0.42f)
                },
                modifier = Modifier.size(15.dp)
            )
        }

        Spacer(modifier = Modifier.width(2.dp))

        Box(
            modifier = Modifier
                .widthIn(max = 280.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(EllaBubbleUser)
                .padding(horizontal = 14.dp, vertical = 9.dp)
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp
                ),
                color = Color.White
            )
        }
    }
}

@Composable
fun OverlayBottomInputSection(
    chatInputText: String,
    onChatInputChange: (String) -> Unit,
    isVoiceInputVisible: Boolean,
    isListeningToSpeech: Boolean,
    rmsDb: Float,
    isDictationMode: Boolean,
    isExecuting: Boolean,
    gradientBorder: Brush,
    pulseGlow: Float,
    pendingAttachment: PendingAttachment?,
    onRemoveAttachment: () -> Unit,
    onStopVoiceToText: () -> Unit,
    onOpenMediaPicker: () -> Unit,
    onDictationToggle: () -> Unit,
    onExecuteCommand: (String, PendingAttachment?) -> Unit,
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
                text = com.example.data.PreferencesManager.modelDisplayName(
                    AutonomousApp.preferencesManager.selectedModel
                ),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp
                ),
                color = Color(0xFF4338CA)
            )
        }

        // Horizontal Scrolling Prompt Suggestions
        val suggestions = listOf(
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
                                else -> suggestion
                            }
                            onExecuteCommand(cmd, null)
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

        // Real Attachment Preview Chip (when user picks an image, file, or screen capture)
        if (pendingAttachment != null) {
            Surface(
                modifier = Modifier
                    .padding(start = 6.dp, bottom = 6.dp)
                    .clip(RoundedCornerShape(14.dp)),
                color = Color.White.copy(alpha = 0.96f),
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (pendingAttachment.bitmap != null) {
                        Image(
                            bitmap = pendingAttachment.bitmap.asImageBitmap(),
                            contentDescription = pendingAttachment.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFFEEF2FF)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AttachFile,
                                contentDescription = "Attached File",
                                tint = Color(0xFF4338CA),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.widthIn(max = 180.dp)) {
                        Text(
                            text = pendingAttachment.displayName,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            ),
                            color = Color(0xFF1E293B)
                        )
                        Text(
                            text = pendingAttachment.formattedSize,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = Color(0xFF64748B)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    IconButton(
                        onClick = onRemoveAttachment,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Remove Attachment",
                            tint = Color(0xFF64748B),
                            modifier = Modifier.size(16.dp)
                        )
                    }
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
                val canSend = chatInputText.isNotBlank() || pendingAttachment != null
                val showVoiceBars = isVoiceInputVisible && !isDictationMode && chatInputText.isBlank() && pendingAttachment == null

                if (showVoiceBars) {
                    ListeningWaveformBars(
                        isListening = isListeningToSpeech,
                        rmsDb = rmsDb,
                        statusLabel = if (isListeningToSpeech) "Listening • tap to type" else "Mic ready • tap to type",
                        onStopToText = onStopVoiceToText,
                        modifier = Modifier.weight(1f)
                    )
                } else {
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
                                text = when {
                                    isDictationMode -> "Speak now for voice-to-text..."
                                    pendingAttachment != null -> "Ask about ${pendingAttachment.displayName}..."
                                    isListeningToSpeech -> "Listening to your voice..."
                                    else -> "Feel free to ask me any questions..."
                                },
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
                                if (canSend && !isExecuting) {
                                    val toSend = chatInputText.trim()
                                    val attachment = pendingAttachment
                                    onClearInput()
                                    onRemoveAttachment()
                                    keyboardController?.hide()
                                    AutonomousOverlayService.getInstance()?.setOverlayFocusable(false)
                                    onExecuteCommand(toSend, attachment)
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

                // Right Controls: Mic (single-shot voice-to-text) / Send / Real Upload (+)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (canSend) {
                        IconButton(
                            onClick = {
                                if (!isExecuting) {
                                    val toSend = chatInputText.trim()
                                    val attachment = pendingAttachment
                                    onClearInput()
                                    onRemoveAttachment()
                                    keyboardController?.hide()
                                    AutonomousOverlayService.getInstance()?.setOverlayFocusable(false)
                                    onExecuteCommand(toSend, attachment)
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
                            onClick = onDictationToggle,
                            modifier = Modifier
                                .size(36.dp)
                                .scale(if (isDictationMode) pulseGlow else 1f)
                        ) {
                            Icon(
                                imageVector = if (isDictationMode) Icons.Default.GraphicEq else Icons.Default.Mic,
                                contentDescription = "Voice to Text",
                                tint = if (isDictationMode) EllaGradient4 else Color(0xFF64748B),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(2.dp))

                    IconButton(
                        onClick = {
                            keyboardController?.hide()
                            AutonomousOverlayService.getInstance()?.setOverlayFocusable(false)
                            onOpenMediaPicker()
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Add Photo, Screen Capture, or File",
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
    isLatestAssistant: Boolean = false,
    isSpeaking: Boolean,
    onToggleSpeak: () -> Unit,
    onCopy: () -> Unit,
    onRetry: () -> Unit,
    onExecutePrompt: (String) -> Unit
) {
    var isThoughtOpen by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    val isErr = message.isError

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .border(
                if (isErr) 1.5.dp else 1.dp,
                if (isErr) RoseDanger.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.4f),
                RoundedCornerShape(24.dp)
            ),
        color = if (isErr) Color(0xFFFFF1F2) else Color.White.copy(alpha = 0.94f),
        shadowElevation = 12.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            if (isErr) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = "Request failed",
                        tint = RoseDanger,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Request Failed",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        ),
                        color = RoseDanger
                    )
                }
            }

            // Chronological interleaved timeline (accordions <-> AI commentary <-> Final Summary)
            if (message.timelineBlocks.isNotEmpty()) {
                ChronologicalTimelineBlocks(
                    blocks = message.timelineBlocks,
                    textColor = if (isErr) Color(0xFF881337) else Color(0xFF1E293B),
                    accentColor = if (isErr) RoseDanger else EllaGradient1,
                    isLightSurface = true
                )
            } else {
                // Legacy fallback: steps timeline followed by response text
                if (message.steps.isNotEmpty()) {
                    AutonomousStepsTimeline(
                        steps = message.steps,
                        isLightSurface = true
                    )
                    if (message.text.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }

                if (message.text.isNotBlank()) {
                    FormattedMessageText(
                        text = message.text,
                        textColor = if (isErr) Color(0xFF881337) else Color(0xFF1E293B),
                        accentColor = if (isErr) RoseDanger else EllaGradient1,
                        isLightSurface = true,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                } else if (message.isStreaming) {
                    Text(
                        text = "Working through steps...",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = Color(0xFF64748B)
                    )
                }
            }

            if (isErr) {
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RoseDanger,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Retry",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }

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

            // Legacy Thought Accordion (only for older saved messages without steps timeline)
            if (message.steps.isEmpty() && !message.thought.isNullOrBlank()) {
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
                        val cleanAction = action
                            .replace(Regex("[\\r\\n]+"), " ")
                            .trim()
                            .let { if (it.length > 48) it.take(45) + "…" else it }
                        Box(
                            modifier = Modifier
                                .widthIn(max = 220.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFFDCFCE7))
                                .border(0.5.dp, Color(0xFF86EFAC), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "⚡ $cleanAction",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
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

            // Detected On-Screen Buttons (ONLY on latest AI message when awaiting user action confirmation!)
            if (isLatestAssistant && message.isAwaitingConfirmation && message.detectedButtons.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Tap on-screen button to continue:",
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
                                .widthIn(max = 220.dp)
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
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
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

            // Contextual AI follow-up chips (ONLY on the latest AI message when the AI genuinely asks for follow-up!)
            if (isLatestAssistant && message.followUpOptions.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    message.followUpOptions.forEach { chipText ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xFFEEF2FF))
                                .border(0.8.dp, EllaGradient1.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                                .clickable { onExecutePrompt(chipText) }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = chipText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color(0xFF3730A3)
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}
