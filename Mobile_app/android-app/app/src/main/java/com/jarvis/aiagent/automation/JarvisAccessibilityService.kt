package com.jarvis.aiagent.automation

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.jarvis.aiagent.model.UiNodeInfo
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class JarvisAccessibilityService : AccessibilityService() {

    private var cachedNodes: List<AccessibilityNodeInfo> = emptyList()
    private var cachedInfos: List<UiNodeInfo> = emptyList()
    private var cachedPackage: String? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Screen snapshots are pulled on demand via readScreenNodes().
    }

    override fun onInterrupt() {
        // Required override.
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }

    fun currentPackageName(): String? = rootInActiveWindow?.packageName?.toString()

    fun readScreenNodes(): Pair<String, List<UiNodeInfo>> {
        val root = rootInActiveWindow ?: return "unknown" to emptyList()
        val pkg = root.packageName?.toString() ?: "unknown"
        val rawNodes = mutableListOf<AccessibilityNodeInfo>()
        val infos = mutableListOf<UiNodeInfo>()

        fun traverse(node: AccessibilityNodeInfo?) {
            if (node == null || !node.isVisibleToUser) return
            val rect = Rect()
            node.getBoundsInScreen(rect)
            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val resIdFull = node.viewIdResourceName?.toString().orEmpty()
            val resId = resIdFull.substringAfter(":id/", resIdFull)
            val cls = node.className?.toString()?.substringAfterLast('.') ?: ""

            val interesting = !rect.isEmpty && (
                text.isNotEmpty() ||
                    desc.isNotEmpty() ||
                    node.isClickable ||
                    node.isEditable ||
                    node.isScrollable
                )

            if (interesting) {
                val idx = infos.size
                rawNodes.add(node)
                infos.add(
                    UiNodeInfo(
                        index = idx,
                        text = text,
                        contentDesc = desc,
                        resourceId = resId,
                        className = cls,
                        clickable = node.isClickable,
                        editable = node.isEditable,
                        scrollable = node.isScrollable,
                        left = rect.left,
                        top = rect.top,
                        right = rect.right,
                        bottom = rect.bottom
                    )
                )
            }

            for (i in 0 until node.childCount) {
                traverse(node.getChild(i))
            }
        }

        traverse(root)
        cachedNodes = rawNodes
        cachedInfos = infos
        cachedPackage = pkg
        return pkg to infos
    }

    suspend fun tapNodeOrPoint(index: Int?, x: Float?, y: Float?): String {
        val activePkg = currentPackageName()
        if (activePkg == packageName) {
            return "Currently on Jarvis Mobile itself ($packageName). Call open_app to open the target app first."
        }
        if (index != null) {
            val expectedPkg = cachedPackage
            if (expectedPkg != null && activePkg != null && expectedPkg != activePkg) {
                return "Screen changed since last read_screen (expected $expectedPkg, now $activePkg). Call read_screen again before tapping."
            }
            val node = cachedNodes.getOrNull(index)
            val info = cachedInfos.getOrNull(index)
                ?: return "Element index $index not found. Call read_screen first."

            if (node != null && tryClickNodeOrParent(node)) {
                OverlayService.pulseTap(info.centerX.toFloat(), info.centerY.toFloat())
                return "Clicked element [$index] (${info.text.ifEmpty { info.contentDesc.ifEmpty { info.className } }})."
            }

            val ok = dispatchTapGesture(info.centerX.toFloat(), info.centerY.toFloat())
            return if (ok) {
                "Tapped element [$index] at (${info.centerX}, ${info.centerY})."
            } else {
                "Failed to tap element [$index]."
            }
        }

        if (x != null && y != null) {
            val ok = dispatchTapGesture(x, y)
            return if (ok) "Tapped at (${x.toInt()}, ${y.toInt()})." else "Tap gesture failed."
        }

        return "Provide an element index or x, y coordinates."
    }

    private fun tryClickNodeOrParent(start: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = start
        var depth = 0
        while (current != null && depth < 5) {
            if (current.isClickable && current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true
            }
            current = current.parent
            depth++
        }
        return false
    }

    suspend fun typeText(index: Int?, text: String, submit: Boolean): String {
        val activePkg = currentPackageName()
        if (activePkg == packageName) {
            return "Currently on Jarvis Mobile itself ($packageName). Call open_app to open the target app first."
        }
        if (index != null) {
            val expectedPkg = cachedPackage
            if (expectedPkg != null && activePkg != null && expectedPkg != activePkg) {
                return "Screen changed since last read_screen (expected $expectedPkg, now $activePkg). Call read_screen again before typing."
            }
        }
        val targetNode = if (index != null) {
            cachedNodes.getOrNull(index)
                ?: return "Input index $index not found. Call read_screen first."
        } else {
            findFocusedEditable(rootInActiveWindow)
                ?: return "No focused text field found. Pass an editable element index from read_screen."
        }

        targetNode.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        targetNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val setOk = targetNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)

        if (submit && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            targetNode.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        }

        return if (setOk) {
            "Entered \"$text\"${if (submit) " and submitted" else ""}."
        } else {
            "Could not set text directly on that node."
        }
    }

    private fun findFocusedEditable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable && node.isFocused) return node
        for (i in 0 until node.childCount) {
            val found = findFocusedEditable(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    suspend fun swipeDirection(direction: String): String {
        val activePkg = currentPackageName()
        if (activePkg == packageName) {
            return "Currently on Jarvis Mobile itself ($packageName). Call open_app to open the target app first."
        }
        val metrics = resources.displayMetrics
        val w = metrics.widthPixels.toFloat()
        val h = metrics.heightPixels.toFloat()
        val (x1, y1, x2, y2) = when (direction.lowercase()) {
            "down" -> listOf(w * 0.5f, h * 0.28f, w * 0.5f, h * 0.76f)
            "left" -> listOf(w * 0.85f, h * 0.5f, w * 0.15f, h * 0.5f)
            "right" -> listOf(w * 0.15f, h * 0.5f, w * 0.85f, h * 0.5f)
            else -> listOf(w * 0.5f, h * 0.76f, w * 0.5f, h * 0.28f)
        }
        val ok = dispatchSwipeGesture(x1, y1, x2, y2, 320L)
        return if (ok) "Scrolled $direction." else "Swipe $direction failed."
    }

    fun performGlobal(actionName: String): String {
        val code = when (actionName.uppercase()) {
            "BACK" -> GLOBAL_ACTION_BACK
            "HOME" -> GLOBAL_ACTION_HOME
            "RECENTS" -> GLOBAL_ACTION_RECENTS
            "NOTIFICATIONS" -> GLOBAL_ACTION_NOTIFICATIONS
            else -> return "Unsupported global action: $actionName"
        }
        val ok = performGlobalAction(code)
        return if (ok) "Performed $actionName." else "Failed to perform $actionName."
    }

    private suspend fun dispatchTapGesture(x: Float, y: Float): Boolean {
        OverlayService.pulseTap(x, y)
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return awaitGesture(gesture)
    }

    private suspend fun dispatchSwipeGesture(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        durationMs: Long
    ): Boolean {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return awaitGesture(gesture)
    }

    private suspend fun awaitGesture(gesture: GestureDescription): Boolean =
        suspendCancellableCoroutine { cont ->
            val dispatched = dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(false)
                    }
                },
                null
            )
            if (!dispatched && cont.isActive) {
                cont.resume(false)
            }
        }

    companion object {
        @Volatile
        var instance: JarvisAccessibilityService? = null
            private set

        fun isEnabled(): Boolean = instance != null
    }
}
