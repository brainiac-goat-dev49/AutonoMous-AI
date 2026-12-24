package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.example.data.DetectedButtonAction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

data class ScreenElementNode(
    val text: String,
    val contentDescription: String,
    val className: String,
    val viewId: String,
    val isClickable: Boolean,
    val isEditable: Boolean,
    val isScrollable: Boolean,
    val bounds: Rect
)

class AutonomousAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "AutonomousAccessibility"
        private var instanceRef: AutonomousAccessibilityService? = null

        fun getInstance(): AutonomousAccessibilityService? = instanceRef

        fun isServiceRunning(): Boolean = instanceRef != null

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _currentActivePackage = MutableStateFlow("Unknown")
        val currentActivePackage: StateFlow<String> = _currentActivePackage.asStateFlow()

        private val _lastScreenSummary = MutableStateFlow("Accessibility standby")
        val lastScreenSummary: StateFlow<String> = _lastScreenSummary.asStateFlow()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        try {
            serviceInfo?.let { info ->
                info.eventTypes = AccessibilityEvent.TYPES_ALL_MASK
                info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
                info.notificationTimeout = 100
                info.flags = info.flags or
                        AccessibilityServiceInfo.DEFAULT or
                        AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                        AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
                serviceInfo = info
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error configuring serviceInfo: ${e.message}")
        }
        instanceRef = this
        _isConnected.value = true
        Log.i(TAG, "Autonomous Accessibility Service connected successfully")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString()
        if (!pkg.isNullOrBlank() && pkg != packageName) {
            _currentActivePackage.value = pkg
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "Autonomous Accessibility Service interrupted")
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        if (instanceRef == this) {
            instanceRef = null
        }
        _isConnected.value = false
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instanceRef == this) {
            instanceRef = null
        }
        _isConnected.value = false
    }

    fun getScreenNodes(): List<ScreenElementNode> {
        val rootNode = rootInActiveWindow ?: return emptyList()
        val results = mutableListOf<ScreenElementNode>()
        traverseNodes(rootNode, results)
        return results
    }

    private fun traverseNodes(
        node: AccessibilityNodeInfo?,
        list: MutableList<ScreenElementNode>,
        depth: Int = 0
    ) {
        if (node == null || depth > 28 || list.size >= 300) return

        val text = node.text?.toString()?.trim() ?: ""
        val desc = node.contentDescription?.toString()?.trim() ?: ""
        val cls = node.className?.toString() ?: ""
        val viewId = node.viewIdResourceName ?: ""
        val isClickable = node.isClickable
        val isEditable = node.isEditable
        val isScrollable = node.isScrollable

        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        val isVisible = bounds.width() > 0 && bounds.height() > 0

        if (isVisible && (text.isNotBlank() || desc.isNotBlank() || isClickable || isEditable || isScrollable)) {
            list.add(
                ScreenElementNode(
                    text = text,
                    contentDescription = desc,
                    className = cls,
                    viewId = viewId,
                    isClickable = isClickable,
                    isEditable = isEditable,
                    isScrollable = isScrollable,
                    bounds = bounds
                )
            )
        }

        for (i in 0 until node.childCount) {
            if (list.size >= 300) break
            traverseNodes(node.getChild(i), list, depth + 1)
        }
    }

    fun hasTextOnScreen(query: String): Boolean {
        val rootNode = getApplicationRootNode() ?: return false
        val nodes = mutableListOf<ScreenElementNode>()
        traverseNodes(rootNode, nodes)
        val q = query.trim()
        return nodes.any {
            it.text.contains(q, ignoreCase = true) ||
                it.contentDescription.contains(q, ignoreCase = true)
        }
    }

    fun getApplicationRootNode(): AccessibilityNodeInfo? {
        try {
            val windowList = windows
            if (!windowList.isNullOrEmpty()) {
                // Priority 1: Window belonging to external application (e.g. YouTube, WhatsApp, Chrome)
                val externalAppWindow = windowList.firstOrNull {
                    it.type == AccessibilityWindowInfo.TYPE_APPLICATION &&
                    it.root != null &&
                    it.root?.packageName != packageName
                } ?: windowList.firstOrNull {
                    it.root != null && it.root?.packageName != packageName
                }

                if (externalAppWindow?.root != null) {
                    return externalAppWindow.root
                }

                // Priority 2: Any application window
                val anyAppWindow = windowList.firstOrNull {
                    it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.root != null
                }
                if (anyAppWindow?.root != null) {
                    return anyAppWindow.root
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error getting application window: ${e.message}")
        }
        return rootInActiveWindow
    }

    private fun extractCompositeLabel(node: AccessibilityNodeInfo): String {
        val direct = node.text?.toString()?.trim().orEmpty()
            .ifBlank { node.contentDescription?.toString()?.trim().orEmpty() }
        if (direct.isNotBlank()) return direct
        val parts = mutableListOf<String>()
        for (i in 0 until minOf(node.childCount, 6)) {
            val child = node.getChild(i) ?: continue
            val cText = child.text?.toString()?.trim().orEmpty()
                .ifBlank { child.contentDescription?.toString()?.trim().orEmpty() }
            if (cText.isNotBlank()) parts.add(cText)
        }
        return parts.joinToString(" | ").take(160)
    }

    fun getScreenSummary(): String {
        val rootNode = getApplicationRootNode() ?: return "Active Screen: Empty / Protected window"
        val nodes = mutableListOf<ScreenElementNode>()
        traverseNodes(rootNode, nodes)

        val activePkg = rootNode.packageName?.toString()?.takeIf { it.isNotBlank() }
            ?: _currentActivePackage.value
        val editableRaw = mutableListOf<Pair<AccessibilityNodeInfo, ScreenElementNode>>()
        fun collectEditable(n: AccessibilityNodeInfo?, depth: Int = 0) {
            if (n == null || depth > 28 || editableRaw.size >= 8) return
            if (n.isEditable || n.className?.contains("EditText", ignoreCase = true) == true) {
                val r = Rect()
                n.getBoundsInScreen(r)
                if (r.width() > 0 && r.height() > 0) {
                    val isHint = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && n.isShowingHintText
                    val actualText = if (isHint) "" else (n.text?.toString() ?: "")
                    editableRaw.add(
                        n to ScreenElementNode(
                            text = actualText,
                            contentDescription = n.contentDescription?.toString()?.trim() ?: "",
                            className = n.className?.toString() ?: "",
                            viewId = n.viewIdResourceName ?: "",
                            isClickable = n.isClickable,
                            isEditable = true,
                            isScrollable = n.isScrollable,
                            bounds = r
                        )
                    )
                }
            }
            for (i in 0 until n.childCount) {
                collectEditable(n.getChild(i), depth + 1)
            }
        }
        collectEditable(rootNode)

        val clickableButtons = nodes.filter {
            it.isClickable && (it.text.isNotBlank() || it.contentDescription.isNotBlank() || it.viewId.isNotBlank())
        }.distinctBy {
            (it.text.ifBlank { it.contentDescription }).lowercase() + "@${it.bounds.centerX() / 40},${it.bounds.centerY() / 40}"
        }.take(40)

        // Include clickable ViewGroup containers whose labels live inside child TextViews (e.g. WhatsApp quoted "Replying to" header)
        val compositeContainers = mutableListOf<Pair<String, Rect>>()
        fun collectContainers(n: AccessibilityNodeInfo?, depth: Int = 0) {
            if (n == null || depth > 24 || compositeContainers.size >= 18) return
            if (n.isClickable && n.text.isNullOrBlank() && n.contentDescription.isNullOrBlank() && n.childCount > 0) {
                val label = extractCompositeLabel(n)
                if (label.isNotBlank()) {
                    val r = Rect()
                    n.getBoundsInScreen(r)
                    if (r.width() > 0 && r.height() > 0) {
                        compositeContainers.add(label to r)
                    }
                }
            }
            for (i in 0 until n.childCount) {
                collectContainers(n.getChild(i), depth + 1)
            }
        }
        collectContainers(rootNode)

        val textItems = nodes.filter {
            (it.text.isNotBlank() || it.contentDescription.isNotBlank()) && !it.isEditable && !it.isClickable
        }.map {
            val raw = it.text.ifBlank { it.contentDescription }
            val coords = if (raw.contains("reply", ignoreCase = true) || raw.length > 18) {
                " @(${it.bounds.centerX()},${it.bounds.centerY()})"
            } else ""
            raw.take(160) + coords
        }.distinct().take(40)

        val sb = StringBuilder()
        sb.append("Current App Package: $activePkg\n")

        if (editableRaw.isNotEmpty()) {
            sb.append("Editable Input Fields:\n")
            editableRaw.forEach { (_, it) ->
                val idHint = it.contentDescription.ifBlank { it.viewId.substringAfterLast("/") }.ifBlank { "text_input" }
                if (it.text.isNotBlank()) {
                    sb.append("- Input [$idHint] @(${it.bounds.centerX()},${it.bounds.centerY()}) ALREADY CONTAINS DRAFT: \"${it.text}\"\n")
                } else {
                    sb.append("- Input [$idHint] @(${it.bounds.centerX()},${it.bounds.centerY()}) (empty)\n")
                }
            }
        }

        if (clickableButtons.isNotEmpty()) {
            sb.append("Clickable Elements:\n")
            clickableButtons.forEach {
                val label = it.text.ifBlank { it.contentDescription }.ifBlank { it.viewId.substringAfterLast("/") }.take(100)
                sb.append("- [${label}] @(${it.bounds.centerX()},${it.bounds.centerY()})\n")
            }
        }

        if (compositeContainers.isNotEmpty()) {
            sb.append("Clickable Containers / Quoted Banners:\n")
            compositeContainers.distinctBy { it.first }.forEach { (label, r) ->
                sb.append("- [${label}] @(${r.centerX()},${r.centerY()})\n")
            }
        }

        if (textItems.isNotEmpty()) {
            sb.append("Visible Texts:\n")
            textItems.forEach {
                sb.append("- \"$it\"\n")
            }
        }

        val summary = sb.toString().trim()
        _lastScreenSummary.value = summary
        return summary
    }

    fun getInteractiveScreenButtons(): List<DetectedButtonAction> {
        val rootNode = getApplicationRootNode() ?: return emptyList()
        val nodes = mutableListOf<ScreenElementNode>()
        traverseNodes(rootNode, nodes)

        val clickableNodes = nodes.filter { it.isClickable && (it.text.isNotBlank() || it.contentDescription.isNotBlank()) }
        val results = mutableListOf<DetectedButtonAction>()
        val seenLabels = mutableSetOf<String>()

        val modalKeywords = listOf(
            "accept", "agree", "allow", "continue", "reject", "deny", "cancel", "don't allow",
            "skip", "got it", "ok", "dismiss", "close", "confirm", "next", "save", "proceed",
            "yes", "no", "sign in", "install", "open", "update", "agree and continue"
        )

        for (node in clickableNodes) {
            val label = node.text.ifBlank { node.contentDescription }.trim()
            if (label.isNotBlank() && !seenLabels.contains(label.lowercase())) {
                seenLabels.add(label.lowercase())
                val isModal = modalKeywords.any { label.contains(it, ignoreCase = true) }
                results.add(
                    DetectedButtonAction(
                        label = label,
                        viewId = node.viewId,
                        centerX = node.bounds.centerX().toFloat(),
                        centerY = node.bounds.centerY().toFloat(),
                        isSuggested = isModal,
                        isModalAction = isModal
                    )
                )
            }
        }

        return results
    }

    fun typeTextIntoInput(
        targetHintOrId: String?,
        textToType: String,
        submitAfter: Boolean = false,
        append: Boolean = false
    ): Boolean {
        // Ensure HUD overlay yields touch and focus so background app receives it
        AutonomousOverlayService.getInstance()?.setOverlayPassthrough(true)

        val root = getApplicationRootNode() ?: run {
            AutonomousOverlayService.getInstance()?.setOverlayPassthrough(false)
            return false
        }

        // 1. Check currently focused node first if no specific target is requested
        var targetNode: AccessibilityNodeInfo? = null
        if (targetHintOrId.isNullOrBlank()) {
            targetNode = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                ?: findFirstEditableNode(root)
        } else {
            targetNode = findEditableNode(root, targetHintOrId)
                ?: root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                ?: findFirstEditableNode(root)
        }

        if (targetNode != null) {
            // Focus and activate the input field
            targetNode.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            targetNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)

            val isShowingHint = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && targetNode.isShowingHintText
            val existingRaw = if (isShowingHint) "" else (targetNode.text?.toString() ?: "")
            val finalText = if (append && existingRaw.isNotBlank() && textToType.isNotBlank()) {
                val trimExisting = existingRaw.trimEnd()
                val trimNew = textToType.trimStart()
                val sep = when {
                    existingRaw.endsWith("\n") || existingRaw.endsWith(" ") -> ""
                    trimNew.firstOrNull()?.isDigit() == true && (trimNew.contains(".") || trimNew.contains(")")) -> "\n"
                    trimNew.startsWith(",") || trimNew.startsWith(".") || trimNew.startsWith(";") -> ""
                    else -> " "
                }
                if (trimExisting.endsWith(trimNew, ignoreCase = true)) existingRaw else "$trimExisting$sep$trimNew"
            } else {
                textToType
            }

            val bundle = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, finalText)
            }
            var result = targetNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, bundle)
            if (!result) {
                // Clipboard paste fallback
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("AI_TYPE", finalText))
                result = targetNode.performAction(AccessibilityNodeInfo.ACTION_PASTE)
            }

            if (result && finalText.isNotEmpty()) {
                val selBundle = Bundle().apply {
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, finalText.length)
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, finalText.length)
                }
                targetNode.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selBundle)
            }

            if (submitAfter) {
                // Look for Send / Post / Comment / Reply / Search / Submit buttons first
                val clickedSubmit = findClickableNode(root, "send")?.let { performClickOnNodeOrParent(it) } == true ||
                    findClickableNode(root, "post")?.let { performClickOnNodeOrParent(it) } == true ||
                    findClickableNode(root, "comment")?.let { performClickOnNodeOrParent(it) } == true ||
                    findClickableNode(root, "reply")?.let { performClickOnNodeOrParent(it) } == true ||
                    findClickableNode(root, "search")?.let { performClickOnNodeOrParent(it) } == true ||
                    findClickableNode(root, "submit")?.let { performClickOnNodeOrParent(it) } == true ||
                    findClickableNode(root, "go")?.let { performClickOnNodeOrParent(it) } == true
                if (!clickedSubmit && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    targetNode.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
                }
            }

            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                AutonomousOverlayService.getInstance()?.setOverlayPassthrough(false)
            }, 250)

            return result
        }

        AutonomousOverlayService.getInstance()?.setOverlayPassthrough(false)
        return false
    }

    fun focusInput(targetHintOrId: String? = null): Boolean {
        val root = getApplicationRootNode() ?: return false
        val node = if (!targetHintOrId.isNullOrBlank()) {
            findEditableNode(root, targetHintOrId) ?: findFirstEditableNode(root)
        } else {
            findFirstEditableNode(root)
        }
        if (node != null) {
            node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            return true
        }
        return false
    }

    fun submitOrSend(): Boolean {
        val root = getApplicationRootNode() ?: return false
        val sendCandidates = listOf("send", "post", "comment", "reply", "search", "submit", "enter", "done", "go")
        for (candidate in sendCandidates) {
            val node = findClickableNode(root, candidate)
            if (node != null && performClickOnNodeOrParent(node)) {
                return true
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: findFirstEditableNode(root)
            if (focused != null) {
                return focused.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
            }
        }
        return false
    }

    fun clickMediaButtonOnScreen(mediaCommand: String): Boolean {
        val root = getApplicationRootNode() ?: return false
        val targets = when (mediaCommand.lowercase()) {
            "pause" -> listOf("pause", "pause button", "stop", "pause music", "pause playback")
            "play", "resume" -> listOf("play", "play button", "resume", "play music", "resume playback")
            "next", "skip" -> listOf("next", "skip", "next track", "next song", "forward")
            "previous", "prev" -> listOf("previous", "previous track", "previous song", "rewind", "prev")
            else -> listOf(mediaCommand)
        }
        for (t in targets) {
            val node = findClickableNode(root, t)
            if (node != null) {
                return performClickOnNodeOrParent(node)
            }
        }
        return false
    }

    fun clearInput(targetHintOrId: String? = null): Boolean {
        return typeTextIntoInput(targetHintOrId, "")
    }

    fun clickElement(targetTextOrIdOrDesc: String): Boolean {
        // Yield overlay touch/focus so physical gestures and clicks reach background app directly
        AutonomousOverlayService.getInstance()?.setOverlayPassthrough(true)

        val root = getApplicationRootNode() ?: rootInActiveWindow ?: run {
            AutonomousOverlayService.getInstance()?.setOverlayPassthrough(false)
            return false
        }

        val node = findClickableNode(root, targetTextOrIdOrDesc)
        if (node != null) {
            val nodeSuccess = performClickOnNodeOrParent(node)

            // Touch gesture fallback on element center coordinates
            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            var gestureSuccess = false
            if (bounds.width() > 0 && bounds.height() > 0) {
                gestureSuccess = clickCoordinates(bounds.centerX().toFloat(), bounds.centerY().toFloat())
            }

            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                AutonomousOverlayService.getInstance()?.setOverlayPassthrough(false)
            }, 350)

            return nodeSuccess || gestureSuccess
        }

        AutonomousOverlayService.getInstance()?.setOverlayPassthrough(false)
        return false
    }

    fun clickFirstButton(): Boolean {
        val root = rootInActiveWindow ?: return false
        val node = findFirstClickableButton(root)
        if (node != null) {
            return performClickOnNodeOrParent(node)
        }
        return false
    }

    fun scroll(forward: Boolean = true): Boolean {
        val root = rootInActiveWindow
        var success = false
        if (root != null) {
            val scrollable = findFirstScrollableNode(root) ?: root
            val action = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            try {
                success = scrollable.performAction(action)
            } catch (e: Exception) {
                Log.w(TAG, "Standard node scroll action failed: ${e.message}")
            }
        }

        // Gesture swipe fallback for Android N+ if node-based scroll failed or was not accepted
        if (!success && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val dm = resources.displayMetrics
            val w = dm.widthPixels.toFloat()
            val h = dm.heightPixels.toFloat()
            success = if (forward) {
                // Swipe UP to scroll DOWN
                swipeGesture(w / 2f, h * 0.75f, w / 2f, h * 0.25f, 300)
            } else {
                // Swipe DOWN to scroll UP
                swipeGesture(w / 2f, h * 0.25f, w / 2f, h * 0.75f, 300)
            }
        }
        return success
    }

    fun scrollToBottom(): Boolean {
        var anySuccess = false
        for (i in 0 until 5) {
            val scrolled = scroll(forward = true)
            if (scrolled) anySuccess = true
        }
        return anySuccess
    }

    fun scrollToTop(): Boolean {
        var anySuccess = false
        for (i in 0 until 5) {
            val scrolled = scroll(forward = false)
            if (scrolled) anySuccess = true
        }
        return anySuccess
    }

    // System Navigation Actions
    fun openRecentApps(): Boolean {
        return performGlobalAction(GLOBAL_ACTION_RECENTS)
    }

    fun goHome(): Boolean {
        return performGlobalAction(GLOBAL_ACTION_HOME)
    }

    fun goBack(): Boolean {
        return performGlobalAction(GLOBAL_ACTION_BACK)
    }

    fun openNotifications(): Boolean {
        return performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
    }

    fun openQuickSettings(): Boolean {
        return performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
    }

    fun takeScreenshot(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
        } else false
    }

    suspend fun captureScreenBitmap(): Bitmap? = suspendCancellableCoroutine { continuation ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    applicationContext.mainExecutor,
                    object : TakeScreenshotCallback {
                        override fun onSuccess(screenshotResult: ScreenshotResult) {
                            val hardwareBuffer = screenshotResult.hardwareBuffer
                            val colorSpace = screenshotResult.colorSpace
                            try {
                                val hwBitmap = Bitmap.wrapHardwareBuffer(hardwareBuffer, colorSpace)
                                val softBitmap = hwBitmap?.copy(Bitmap.Config.ARGB_8888, false)
                                hwBitmap?.recycle()
                                hardwareBuffer.close()
                                if (continuation.isActive) {
                                    continuation.resume(softBitmap)
                                }
                            } catch (e: Exception) {
                                Log.e(TAG, "Error wrapping hardware buffer: ${e.message}")
                                hardwareBuffer.close()
                                if (continuation.isActive) continuation.resume(null)
                            }
                        }

                        override fun onFailure(errorCode: Int) {
                            Log.e(TAG, "Screenshot capture failed with code: $errorCode")
                            if (continuation.isActive) continuation.resume(null)
                        }
                    }
                )
            } catch (e: Exception) {
                Log.e(TAG, "Exception during takeScreenshot: ${e.message}")
                if (continuation.isActive) continuation.resume(null)
            }
        } else {
            if (continuation.isActive) continuation.resume(null)
        }
    }

    fun clickCoordinates(x: Float, y: Float): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val path = Path().apply {
                moveTo(x, y)
            }
            val stroke = GestureDescription.StrokeDescription(path, 0, 100)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            return dispatchGesture(gesture, null, null)
        }
        return false
    }

    fun swipeGesture(startX: Float, startY: Float, endX: Float, endY: Float, durationMs: Long = 300): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val path = Path().apply {
                moveTo(startX, startY)
                lineTo(endX, endY)
            }
            val stroke = GestureDescription.StrokeDescription(path, 0, durationMs)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            return dispatchGesture(gesture, null, null)
        }
        return false
    }

    fun lockScreen(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        } else false
    }

    // Helper node search algorithms
    private fun findEditableNode(node: AccessibilityNodeInfo?, target: String): AccessibilityNodeInfo? {
        if (node == null) return null

        val text = node.text?.toString() ?: ""
        val desc = node.contentDescription?.toString() ?: ""
        val viewId = node.viewIdResourceName ?: ""
        val isEditable = node.isEditable || node.className?.contains("EditText", ignoreCase = true) == true

        if (isEditable) {
            if (text.contains(target, ignoreCase = true) ||
                desc.contains(target, ignoreCase = true) ||
                viewId.contains(target, ignoreCase = true)
            ) {
                return node
            }
        }

        for (i in 0 until node.childCount) {
            val found = findEditableNode(node.getChild(i), target)
            if (found != null) return found
        }
        return null
    }

    private fun findFirstEditableNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable || node.className?.contains("EditText", ignoreCase = true) == true) {
            return node
        }
        for (i in 0 until node.childCount) {
            val found = findFirstEditableNode(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    private fun findClickableNode(node: AccessibilityNodeInfo?, target: String): AccessibilityNodeInfo? {
        if (node == null) return null

        val text = node.text?.toString() ?: ""
        val desc = node.contentDescription?.toString() ?: ""
        val viewId = node.viewIdResourceName ?: ""

        val cleanTarget = target.trim()
        val targets = mutableListOf(cleanTarget)
        if (cleanTarget.equals("shorts", ignoreCase = true) || cleanTarget.equals("short", ignoreCase = true)) {
            targets.addAll(listOf("shorts", "shorts tab", "shorts_tab", "tab_shorts", "shorts button", "shorts,"))
        } else if (cleanTarget.equals("downloads", ignoreCase = true) || cleanTarget.equals("download", ignoreCase = true)) {
            targets.addAll(listOf("downloads", "download", "offline", "downloads_tab", "library", "you"))
        } else if (cleanTarget.equals("subscriptions", ignoreCase = true) || cleanTarget.equals("subscription", ignoreCase = true)) {
            targets.addAll(listOf("subscriptions", "subscriptions_tab", "subscriptions,"))
        } else if (cleanTarget.equals("library", ignoreCase = true)) {
            targets.addAll(listOf("library", "library_tab", "you"))
        } else if (cleanTarget.equals("home", ignoreCase = true)) {
            targets.addAll(listOf("home", "home_tab", "tab_home"))
        }

        val matches = targets.any { t ->
            text.contains(t, ignoreCase = true) ||
            desc.contains(t, ignoreCase = true) ||
            viewId.contains(t, ignoreCase = true)
        }

        if (matches) {
            return node
        }

        for (i in 0 until node.childCount) {
            val found = findClickableNode(node.getChild(i), target)
            if (found != null) return found
        }
        return null
    }

    private fun findFirstClickableButton(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isClickable && (node.text?.isNotBlank() == true || node.contentDescription?.isNotBlank() == true)) {
            return node
        }
        for (i in 0 until node.childCount) {
            val found = findFirstClickableButton(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    private fun findFirstScrollableNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isScrollable) return node
        for (i in 0 until node.childCount) {
            val found = findFirstScrollableNode(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    private fun performClickOnNodeOrParent(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        while (current != null) {
            if (current.isClickable) {
                return current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            current = current.parent
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }
}
