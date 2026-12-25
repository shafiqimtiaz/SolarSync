package com.solarsync.app.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.provider.MediaStore
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Taps the shutter of the phone's camera app when the watch asks for it. Android gives an app no other way to
 * press a button in another app. It looks at the screen only during [press], and past the app's name only when
 * that app is a camera; nothing is stored.
 */
class CameraShutterService : AccessibilityService() {

    enum class Press { TAPPED, NO_CAMERA_IN_FRONT, NO_SHUTTER_FOUND }

    override fun onServiceConnected() {
        _running.value = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        _running.value = null
        return false
    }

    /** Unused: window events are only asked for so that Android keeps track of the app in front. */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    fun press(root: AccessibilityNodeInfo? = appInFront()): Press {
        if (root == null || root.packageName?.toString() !in cameraApps()) return Press.NO_CAMERA_IN_FRONT
        val nodes = mutableListOf<ScreenNode>()
        collect(root, nodes)
        val shutter = findShutter(nodes, root.toScreenNode()) ?: return Press.NO_SHUTTER_FOUND
        // A real tap rather than ACTION_CLICK: camera shutters often listen to touches, not clicks.
        val tap = GestureDescription.StrokeDescription(Path().apply { moveTo(shutter.centerX, shutter.centerY) }, 0, TAP_MS)
        val sent = dispatchGesture(GestureDescription.Builder().addStroke(tap).build(), null, null)
        return if (sent) Press.TAPPED else Press.NO_SHUTTER_FOUND
    }

    /** The focused app; the active window alone can be a system overlay on top of it. */
    private fun appInFront(): AccessibilityNodeInfo? =
        windows.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.isFocused }?.root ?: rootInActiveWindow

    private fun cameraApps(): Set<String> =
        packageManager.queryIntentActivities(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), 0)
            .mapTo(mutableSetOf()) { it.activityInfo.packageName }

    private fun collect(node: AccessibilityNodeInfo, into: MutableList<ScreenNode>) {
        if (!node.isVisibleToUser) return
        into += node.toScreenNode()
        for (i in 0 until node.childCount) node.getChild(i)?.let { collect(it, into) }
    }

    private fun AccessibilityNodeInfo.toScreenNode(): ScreenNode {
        val bounds = Rect().also(::getBoundsInScreen)
        return ScreenNode(
            viewIdResourceName, contentDescription?.toString(), isClickable,
            bounds.left, bounds.top, bounds.right, bounds.bottom
        )
    }

    companion object {
        private const val TAP_MS = 60L
        private val _running = MutableStateFlow<CameraShutterService?>(null)

        /** The service while the user has it turned on in the system's Accessibility settings, else null. */
        val running = _running.asStateFlow()
    }
}
