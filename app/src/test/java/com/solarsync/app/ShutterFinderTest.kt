package com.solarsync.app

import com.solarsync.app.service.ScreenNode
import com.solarsync.app.service.findShutter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShutterFinderTest {
    private val portrait = box(0, 0, 1080, 2400)

    private fun box(l: Int, t: Int, r: Int, b: Int, id: String? = null, text: String? = null, clickable: Boolean = true) =
        ScreenNode(id, text, clickable, l, t, r, b)

    private val shape = box(430, 1900, 650, 2120)
    private val gallery = box(120, 1930, 280, 2090, "cam:id/thumbnail", "Gallery")
    private val flip = box(800, 1930, 960, 2090, "cam:id/switch", "Switch camera")

    @Test fun usualIdWins() {
        val shutter = shape.copy(id = "com.google.android.GoogleCamera:id/shutter_button")
        assertEquals(shutter, findShutter(listOf(portrait, gallery, shape, shutter, flip), portrait))
    }

    @Test fun samsungPhotoAndRecording() {
        val shutter = shape.copy(id = "com.sec.android.app.camera:id/center_button_container", clickable = false)
        val stop = shape.copy(id = "com.sec.android.app.camera:id/stop_button")
        assertEquals(shutter, findShutter(listOf(portrait, gallery, shutter, flip), portrait))
        assertEquals(stop, findShutter(listOf(portrait, shutter, stop), portrait))
    }

    @Test fun otherShutterIdsAndDescriptions() {
        val byId = shape.copy(id = "cam:id/v9_shutter_button_internal")
        assertEquals(byId, findShutter(listOf(gallery, byId, flip), portrait))
        val byText = shape.copy(description = "Take picture")
        assertEquals(byText, findShutter(listOf(gallery, byText, flip), portrait))
    }

    @Test fun shutterSettingsAndContainersAreNotTheShutter() {
        val speed = box(400, 200, 600, 300, "cam:id/shutter_speed")
        val sound = box(700, 200, 900, 300, text = "Shutter sound off")
        val container = box(0, 1700, 1080, 2400, "cam:id/shutter_container")
        assertNull(findShutter(listOf(speed, sound, container), portrait))
    }

    @Test fun unnamedButtonIsFoundByPlace() {
        val mode = box(480, 2200, 600, 2260, text = "Foto")
        assertEquals(shape, findShutter(listOf(portrait, gallery, mode, shape, flip), portrait))
        val landscape = box(0, 0, 2400, 1080)
        val side = box(1900, 430, 2120, 650)
        assertEquals(side, findShutter(listOf(landscape, side, box(1930, 120, 2090, 280)), landscape))
    }

    @Test fun nothingLikeAShutterIsNotTapped() {
        assertNull(findShutter(listOf(portrait, gallery, flip, shape.copy(clickable = false)), portrait))
        assertNull(findShutter(emptyList(), portrait))
    }
}
