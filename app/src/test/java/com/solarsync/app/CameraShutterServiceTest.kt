package com.solarsync.app

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.provider.MediaStore
import android.view.accessibility.AccessibilityNodeInfo
import com.solarsync.app.service.CameraShutterService
import com.solarsync.app.service.CameraShutterService.Press
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class CameraShutterServiceTest {
    private val service = Robolectric.setupService(CameraShutterService::class.java)
    private val taps get() = shadowOf(service).gesturesDispatched.size

    @Before fun installCamera() {
        val camera = ComponentName("cam", "cam.Main")
        shadowOf(service.packageManager).apply {
            addActivityIfNotPresent(camera)
            addIntentFilterForActivity(
                camera, IntentFilter(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply { addCategory(Intent.CATEGORY_DEFAULT) }
            )
        }
    }

    private fun node(app: String, bounds: Rect, id: String? = null) = AccessibilityNodeInfo.obtain().apply {
        packageName = app
        viewIdResourceName = id
        isVisibleToUser = true
        isClickable = true
        setBoundsInScreen(bounds)
    }

    private fun screen(app: String, vararg children: AccessibilityNodeInfo) =
        node(app, Rect(0, 0, 1080, 2400)).also { root -> children.forEach { shadowOf(root).addChild(it) } }

    private fun shutter(app: String) = node(app, Rect(430, 1900, 650, 2120), "$app:id/shutter_button")

    @Test fun tapsTheShutterOfACameraApp() {
        assertEquals(Press.TAPPED, service.press(screen("cam", shutter("cam"))))
        assertEquals(1, taps)
    }

    @Test fun neverTapsInAnotherApp() {
        assertEquals(Press.NO_CAMERA_IN_FRONT, service.press(screen("bank", shutter("bank"))))
        assertEquals(Press.NO_CAMERA_IN_FRONT, service.press(null))
        assertEquals(0, taps)
    }

    @Test fun saysSoWhenThereIsNoShutter() {
        assertEquals(Press.NO_SHUTTER_FOUND, service.press(screen("cam")))
        assertEquals(0, taps)
    }
}
