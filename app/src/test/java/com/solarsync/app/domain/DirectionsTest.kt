package com.solarsync.app.domain

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Merge
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Straight
import androidx.compose.material.icons.rounded.TurnLeft
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.TurnSharpLeft
import androidx.compose.material.icons.rounded.TurnSharpRight
import androidx.compose.material.icons.rounded.TurnSlightLeft
import androidx.compose.material.icons.rounded.TurnSlightRight
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.VectorPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DirectionsTest {

    @Test
    fun theArrowGivesTheSide() {
        val icons = Icons.Rounded
        listOf(icons.TurnLeft, icons.TurnSlightLeft, icons.TurnSharpLeft).forEach { assertEquals(it.name, "Left", side(it)) }
        listOf(icons.TurnRight, icons.TurnSlightRight, icons.TurnSharpRight).forEach { assertEquals(it.name, "Right", side(it)) }
        listOf(icons.Straight, icons.Merge, icons.Place).forEach { assertNull(it.name, side(it)) }
        assertNull(arrowSide(IntArray(SIZE * SIZE), SIZE))
    }

    @Test
    fun readsDistanceStreetAndSide() {
        assertEquals("In 180 m: Left, Oak St", nextTurn("180 m", "Oak St", "Left")?.alert)
        assertEquals("In 180 m: Oak St", nextTurn("180 m", "Oak St", null)?.alert)
        assertEquals("In 200 ft: Turn left onto Oak St", nextTurn("200 ft", "Turn left onto Oak St", "Left")?.alert)
        assertEquals("In 200 m: Turn right, Oak St", nextTurn("200 m · Turn right", "Oak St", null)?.alert)
    }

    @Test
    fun readsEveryUnit() {
        fun meters(title: String) = nextTurn(title, "Oak St", null)!!.meters!!
        assertEquals(1400.0, meters("1.4 km"), 0.1)
        assertEquals(1400.0, meters("1,4 km"), 0.1)
        assertEquals(482.8, meters("0.3 mi"), 0.1)
        assertEquals(304.8, meters("1,000 ft"), 0.1)
        assertEquals(91.4, meters("100\u00A0yd"), 0.1)
    }

    @Test
    fun otherNotificationsAreNotTurns() {
        assertNull(nextTurn("Sharing your location", "With Sam", null))
        assertNull(nextTurn("180 m", "", null))
        assertNull(nextTurn("", "", null))
    }

    @Test
    fun liveUpdatesMayHideTheDistance() {
        assertEquals("In 180 m: Left", nextTurn("", "", "Left", chip = "180 m")?.alert)
        assertEquals("Next: Left", nextTurn("", "", "Left", chip = "12 min")?.alert)
        assertEquals("Next: Turn right onto Oak St", nextTurn("Turn right onto Oak St", "", null)?.alert)
    }

    @Test
    fun aStraightStretchSaysOnlyToward() {
        // As seen on a Galaxy S24 Ultra; which field holds the line is not known.
        assertEquals("Next: toward Oak Rd", nextTurn("toward Oak Rd", "", null)?.alert)
        assertEquals("Next: toward Oak Rd", nextTurn("", "toward Oak Rd", null)?.alert)
        assertEquals("Next: Left, toward Oak Rd", nextTurn("toward Oak Rd", "", "Left")?.alert)
        assertEquals("Next: Right, toward Oak Rd", nextTurn("toward Oak Rd", "", "Right")?.alert)
        assertEquals("Next: Richtung Oak Rd", nextTurn("Richtung Oak Rd", "", null, navigating = true)?.alert)
        assertNull(nextTurn("Sharing your location", "", null))
    }

    @Test
    fun goingStraightIsAnnouncedOnlyAtTheStart() {
        val timer = TurnTimer()
        val straight = NextTurn(null, null, "toward Oak Rd")
        assertTrue(timer.isDue(straight, 0))
        val left = NextTurn("40 m", 40.0, "Left, Elm St")
        assertTrue(timer.isDue(left, 10_000))
        assertFalse(timer.isDue(straight.copy(what = "toward Elm St"), 11_000))
        assertFalse(timer.isDue(left, 12_000))
    }

    @Test
    fun withoutDistancesEachNewTurnIsAnnouncedOnce() {
        val timer = TurnTimer()
        val sides = listOf("Left", "Left", "Right", "Right", "Left")
        assertEquals(listOf(true, false, true, false, true), sides.mapIndexed { i, side -> timer.isDue(NextTurn(null, null, side), i * 1000L) })
    }

    @Test
    fun theFirstTurnIsAlsoAnnouncedWhenNavigationStarts() {
        val timer = TurnTimer()
        assertEquals(listOf(600, 200), announced(timer, "Oak St", from = 600, speed = 14.0, startMs = 0))
        timer.reset()
        assertEquals(listOf(300, 210), announced(timer, "Elm St", from = 300, speed = 14.0, startMs = 60_000))
    }

    @Test
    fun aDriverHearsOfEachTurnOnceAboutFifteenSecondsBefore() {
        val timer = TurnTimer()
        // 14 m/s, shown in steps of 10 m, one update a second.
        assertEquals(listOf(600, 200), announced(timer, "Oak St", from = 600, speed = 14.0, startMs = 0))
        assertEquals(listOf(200), announced(timer, "Elm St", from = 600, speed = 14.0, startMs = 60_000))
    }

    @Test
    fun aWalkerHearsOfItCloser() {
        assertEquals(listOf(200, 20), announced(TurnTimer(), "Oak St", from = 200, speed = 1.4, startMs = 0))
    }

    @Test
    fun aTurnThatIsAlreadyCloseIsAnnouncedAtOnce() {
        val timer = TurnTimer()
        assertEquals(listOf(40), announced(timer, "Oak St", from = 40, speed = 1.4, startMs = 0))
        // The same street again, further on, is another turn.
        assertEquals(listOf(20), announced(timer, "Oak St", from = 200, speed = 1.4, startMs = 60_000))
    }

    @Test
    fun aDistanceThatJumpsBackAStepIsNotANewTurn() {
        val timer = TurnTimer()
        fun due(meters: Double, atMs: Long) = timer.isDue(NextTurn("", meters, "Oak St"), atMs)
        assertEquals(true, due(40.0, 0))
        assertEquals(false, due(50.0, 1_000))
        assertEquals(false, due(40.0, 2_000))
    }

    /** The shown distances at which [timer] announced a turn approached at a steady [speed] in metres a second. */
    private fun announced(timer: TurnTimer, street: String, from: Int, speed: Double, startMs: Long): List<Int> =
        generateSequence(0) { it + 1 }.map { it to from - it * speed }.takeWhile { it.second >= 0 }.mapNotNull { (second, left) ->
            val shown = (left / 10).toInt() * 10
            shown.takeIf { timer.isDue(NextTurn("$shown m", shown.toDouble(), street), startMs + second * 1000L) }
        }.toList()

    private fun side(icon: ImageVector): String? {
        val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(SIZE / icon.viewportWidth, SIZE / icon.viewportHeight)
        icon.root.filterIsInstance<VectorPath>().forEach {
            canvas.drawPath(PathParser().addPathNodes(it.pathData).toPath().asAndroidPath(), Paint())
        }
        return arrowSide(IntArray(SIZE * SIZE).also { bitmap.getPixels(it, 0, SIZE, 0, 0, SIZE, SIZE) }, SIZE)
    }

    private companion object {
        const val SIZE = 126
    }
}
