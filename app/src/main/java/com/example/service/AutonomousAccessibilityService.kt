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

        private val _currentActivePackage = MutableStateFlow("Unknown")
        val currentActivePackage: StateFlow<String> = _currentActivePackage.asStateFlow()

        private val _lastScreenSummary = MutableStateFlow("Accessibility standby")
        val lastScreenSummary: StateFlow<String> = _lastScreenSummary.asStateFlow()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        try {
            val info = serviceInfo ?: AccessibilityServiceInfo()
            info.eventTypes = AccessibilityEvent.TYPES_ALL_MASK
            info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            info.notificationTimeout = 100
            info.flags = info.flags or
                    AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                    AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            serviceInfo = info
        } catch (e: Exception) {
            Log.e(TAG, "Error configuring serviceInfo: ${e.message}")
        }
        instanceRef = this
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

    override fun onDestroy() {
        super.onDestroy()
        if (instanceRef == this) {
            instanceRef = null
        }
    }

    fun getScreenNodes(): List<ScreenElementNode> {
        val rootNode = rootInActiveWindow ?: return emptyList()
        val results = mutableListOf<ScreenElementNode>()
        traverseNodes(rootNode, results)
        return results
    }

    private fun traverseNodes(node: AccessibilityNodeInfo?, list: MutableList<ScreenElementNode>) {
        if (node == null) return

        val text = node.text?.toString() ?: ""
        val desc = node.contentDescription?.toString() ?: ""
        val cls = node.className?.toString() ?: ""
        val viewId = node.viewIdResourceName ?: ""
        val isClickable = node.isClickable
        val isEditable = node.isEditable
        val isScrollable = node.isScrollable

        val bounds = Rect()
        node.getBoundsInScreen(bounds)

        if (text.isNotBlank() || desc.isNotBlank() || isClickable || isEditable || isScrollable) {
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
            traverseNodes(node.getChild(i), list)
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

    fun getScreenSummary(): String {
        val rootNode = getApplicationRootNode() ?: return "Active Screen: Empty / Protected window"
        val nodes = mutableListOf<ScreenElementNode>()
        traverseNodes(rootNode, nodes)

        val activePkg = _currentActivePackage.value
        val editableFields = nodes.filter { it.isEditable || it.className.contains("EditText", ignoreCase = true) }
        val clickableButtons = nodes.filter { it.isClickable && (it.text.isNotBlank() || it.contentDescription.isNotBlank()) }
        val textHeaders = nodes.filter { it.text.isNotBlank() && !it.isEditable }.take(10)

        val sb = StringBuilder()
        sb.append("Current App: $activePkg\n")

        if (editableFields.isNotEmpty()) {
            sb.append("Editable Fields:\n")
            editableFields.forEach {
                val label = it.text.ifBlank { it.contentDescription }.ifBlank { it.viewId }
                sb.append("- Input field: \"$label\"\n")
            }
        }

        if (clickableButtons.isNotEmpty()) {
            sb.append("Clickable Elements:\n")
            clickableButtons.forEach {
                val label = it.text.ifBlank { it.contentDescription }.ifBlank { it.viewId }
                sb.append("- Button: \"$label\"\n")
            }
        }

        if (textHeaders.isNotEmpty()) {
            sb.append("Visible Texts:\n")
            textHeaders.forEach {
                sb.append("- \"${it.text}\"\n")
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

    fun typeTextIntoInput(targetHintOrId: String?, textToType: String, submitAfter: Boolean = false): Boolean {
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

            val bundle = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, textToType)
            }
            var result = targetNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, bundle)
            if (!result) {
                // Clipboard paste fallback
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("AI_TYPE", textToType))
                result = targetNode.performAction(AccessibilityNodeInfo.ACTION_PASTE)
            }

            if (submitAfter) {
                // Look for Send / Search / Submit buttons
                findClickableNode(root, "send")?.let { performClickOnNodeOrParent(it) }
                    ?: findClickableNode(root, "search")?.let { performClickOnNodeOrParent(it) }
                    ?: findClickableNode(root, "submit")?.let { performClickOnNodeOrParent(it) }
                    ?: findClickableNode(root, "go")?.let { performClickOnNodeOrParent(it) }
            }

            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                AutonomousOverlayService.getInstance()?.setOverlayPassthrough(false)
            }, 350)

            return true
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
        val sendNode = findClickableNode(root, "send")
            ?: findClickableNode(root, "search")
            ?: findClickableNode(root, "submit")
            ?: findClickableNode(root, "enter")
            ?: findClickableNode(root, "done")
        if (sendNode != null) {
            return performClickOnNodeOrParent(sendNode)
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
        val candidates = mutableListOf<Pair<AccessibilityNodeInfo, Int>>()
        collectClickableCandidates(node, target.trim(), candidates)
        return candidates.maxByOrNull { it.second }?.first
    }

    private fun collectClickableCandidates(
        node: AccessibilityNodeInfo?,
        target: String,
        candidates: MutableList<Pair<AccessibilityNodeInfo, Int>>
    ) {
        if (node == null) return
        val text = node.text?.toString() ?: ""
        val desc = node.contentDescription?.toString() ?: ""
        val viewId = node.viewIdResourceName ?: ""

        val targets = mutableListOf(target)
        if (target.equals("shorts", ignoreCase = true) || target.equals("short", ignoreCase = true)) {
            targets.addAll(listOf("shorts", "shorts tab", "shorts_tab", "tab_shorts", "shorts button"))
        } else if (target.equals("downloads", ignoreCase = true) || target.equals("download", ignoreCase = true)) {
            targets.addAll(listOf("downloads", "download", "offline", "downloads_tab", "library", "you"))
        } else if (target.equals("subscriptions", ignoreCase = true) || target.equals("subscription", ignoreCase = true)) {
            targets.addAll(listOf("subscriptions", "subscriptions_tab"))
        } else if (target.equals("library", ignoreCase = true)) {
            targets.addAll(listOf("library", "library_tab", "you"))
        } else if (target.equals("home", ignoreCase = true)) {
            targets.addAll(listOf("home", "home_tab", "tab_home"))
        }

        var score = 0
        val isClickable = node.isClickable || hasClickableParent(node)

        for (t in targets) {
            if (text.equals(t, ignoreCase = true) || desc.equals(t, ignoreCase = true) || viewId.equals(t, ignoreCase = true)) {
                score = if (isClickable) 100 else 50
                break
            } else if (text.contains(t, ignoreCase = true) || desc.contains(t, ignoreCase = true) || viewId.contains(t, ignoreCase = true)) {
                score = if (isClickable) 80 else 30
                break
            }
        }

        if (score > 0) {
            val targetNode = if (node.isClickable) node else (findClickableParent(node) ?: node)
            candidates.add(targetNode to score)
        }

        for (i in 0 until node.childCount) {
            collectClickableCandidates(node.getChild(i), target, candidates)
        }
    }

    private fun hasClickableParent(node: AccessibilityNodeInfo?): Boolean {
        var current = node?.parent
        while (current != null) {
            if (current.isClickable) return true
            current = current.parent
        }
        return false
    }

    private fun findClickableParent(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        var current = node?.parent
        while (current != null) {
            if (current.isClickable) return current
            current = current.parent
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
