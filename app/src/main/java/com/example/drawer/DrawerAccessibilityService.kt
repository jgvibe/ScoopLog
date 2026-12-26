package com.example.drawer

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import java.util.concurrent.Executors

data class ScreenTextHit(
    val text: String,
    val bounds: Rect
)

class DrawerAccessibilityService : AccessibilityService() {
    private val screenshotExecutor = Executors.newSingleThreadExecutor()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        OverlayHost.start(this)
        DrawerActions.pasteText(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val keyboard = windows?.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD } == true
        OverlayHost.noteForeground(foregroundPackage(), keyboard)
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) instance = null
        OverlayHost.stop()
        screenshotExecutor.shutdownNow()
        super.onDestroy()
    }

    fun foregroundPackage(): String? {
        return rootInActiveWindow?.packageName?.toString()
    }

    fun currentUserPackage(): String? {
        val self = packageName
        val focused = foregroundPackage()
        if (ForceStopTarget.isStoppable(focused, self)) return focused
        windows?.forEach { window ->
            val pkg = window.root?.packageName?.toString()
            if ((window.isActive || window.isFocused) && ForceStopTarget.isStoppable(pkg, self)) {
                return pkg
            }
        }
        windows
            ?.sortedByDescending { it.layer }
            ?.forEach { window ->
                if (window.type == AccessibilityWindowInfo.TYPE_APPLICATION) {
                    val pkg = window.root?.packageName?.toString()
                    if (ForceStopTarget.isStoppable(pkg, self)) return pkg
                }
            }
        return null
    }

    fun clickViewId(viewId: String): Boolean {
        for (root in accessibilityRoots()) {
            val nodes = root.findAccessibilityNodeInfosByViewId(viewId) ?: continue
            for (node in nodes) {
                if (!node.isEnabled) continue
                if (node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
                var parent = node.parent
                while (parent != null) {
                    if (parent.isClickable && parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                        return true
                    }
                    parent = parent.parent
                }
                val bounds = Rect()
                node.getBoundsInScreen(bounds)
                if (tapBounds(bounds)) return true
            }
        }
        return false
    }

    fun viewIdEnabled(viewId: String): Boolean? {
        for (root in accessibilityRoots()) {
            val nodes = root.findAccessibilityNodeInfosByViewId(viewId) ?: continue
            val node = nodes.firstOrNull() ?: continue
            return node.isEnabled
        }
        return null
    }

    fun clickLabeled(label: String): Boolean {
        val roots = accessibilityRoots()
        for (root in roots) {
            if (clickLabeled(root, label)) return true
        }
        return false
    }

    fun clickClickableLabel(label: String): Boolean {
        val roots = accessibilityRoots()
        for (root in roots) {
            if (clickClickableLabel(root, label)) return true
        }
        return false
    }

    fun tapLabeled(label: String): Boolean {
        val roots = accessibilityRoots()
        for (root in roots) {
            val bounds = findLabeledBounds(root, label) ?: continue
            if (tapBounds(bounds)) return true
        }
        return false
    }

    private fun accessibilityRoots(): List<AccessibilityNodeInfo> {
        val roots = mutableListOf<AccessibilityNodeInfo>()
        windows?.forEach { window ->
            window.root?.let(roots::add)
        }
        rootInActiveWindow?.let(roots::add)
        return roots
    }

    private fun findLabeledBounds(node: AccessibilityNodeInfo, label: String): Rect? {
        val text = sequenceOf(node.text, node.contentDescription)
            .mapNotNull { it?.toString()?.trim() }
            .firstOrNull { it.isNotEmpty() }
            .orEmpty()
        if (text.contains(label, ignoreCase = true)) {
            var current: AccessibilityNodeInfo? = node
            while (current != null) {
                if (current.isClickable) {
                    val bounds = Rect()
                    current.getBoundsInScreen(bounds)
                    if (bounds.width() >= 8 && bounds.height() >= 8) return bounds
                }
                current = current.parent
            }
            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            if (bounds.width() >= 8 && bounds.height() >= 8) return bounds
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findLabeledBounds(child, label)
            if (found != null) return found
        }
        return null
    }

    private fun clickClickableLabel(node: AccessibilityNodeInfo, label: String): Boolean {
        val text = sequenceOf(node.text, node.contentDescription)
            .mapNotNull { it?.toString()?.trim() }
            .firstOrNull { it.isNotEmpty() }
            .orEmpty()
        if (node.isClickable && node.isEnabled && text.equals(label, ignoreCase = true)) {
            if (node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            if (tapBounds(bounds)) return true
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (clickClickableLabel(child, label)) return true
        }
        return false
    }

    private fun clickLabeled(node: AccessibilityNodeInfo, label: String): Boolean {
        val text = sequenceOf(node.text, node.contentDescription)
            .mapNotNull { it?.toString()?.trim() }
            .firstOrNull { it.isNotEmpty() }
            .orEmpty()
        if (text.contains(label, ignoreCase = true)) {
            var current: AccessibilityNodeInfo? = node
            var clickable: AccessibilityNodeInfo? = null
            while (current != null) {
                if (current.isClickable) {
                    clickable = current
                    if (current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                        return true
                    }
                    break
                }
                current = current.parent
            }
            val target = clickable ?: node
            val bounds = Rect()
            target.getBoundsInScreen(bounds)
            if (tapBounds(bounds)) return true
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (clickLabeled(child, label)) return true
        }
        return false
    }

    fun collectScreenText(): List<ScreenTextHit> {
        val root = rootInActiveWindow ?: return emptyList()
        val hits = mutableListOf<ScreenTextHit>()
        walk(root, hits)
        return hits
    }

    private fun tapBounds(bounds: Rect): Boolean {
        if (bounds.width() < 8 || bounds.height() < 8) return false
        val path = Path().apply {
            moveTo(bounds.exactCenterX(), bounds.exactCenterY())
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 60))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun captureScreen(onDone: (Bitmap?) -> Unit) {
        if (Build.VERSION.SDK_INT < 30) {
            onDone(null)
            return
        }
        takeScreenshot(
            Display.DEFAULT_DISPLAY,
            screenshotExecutor,
            object : TakeScreenshotCallback {
                override fun onSuccess(screenshot: ScreenshotResult) {
                    val bitmap = Bitmap.wrapHardwareBuffer(
                        screenshot.hardwareBuffer,
                        screenshot.colorSpace
                    )?.copy(Bitmap.Config.ARGB_8888, false)
                    screenshot.hardwareBuffer.close()
                    OverlayHost.postToMain { onDone(bitmap) }
                }

                override fun onFailure(errorCode: Int) {
                    OverlayHost.postToMain { onDone(null) }
                }
            }
        )
    }

    private fun walk(node: AccessibilityNodeInfo, hits: MutableList<ScreenTextHit>) {
        val text = sequenceOf(node.text, node.contentDescription)
            .mapNotNull { it?.toString()?.trim() }
            .firstOrNull { it.isNotEmpty() }
        if (text != null) {
            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            if (bounds.width() > 8 && bounds.height() > 8) {
                hits.add(ScreenTextHit(text, bounds))
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            walk(child, hits)
        }
    }

    companion object {
        @Volatile
        var instance: DrawerAccessibilityService? = null
    }
}
