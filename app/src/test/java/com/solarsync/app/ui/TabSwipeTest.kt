package com.solarsync.app.ui

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import com.solarsync.app.ui.components.SwipeSwitcher
import com.solarsync.app.ui.theme.SolarSyncTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TabSwipeTest {

    @get:Rule val compose = createComposeRule()

    private fun show(route: String, swiped: MutableList<String>) = compose.setContent {
        SolarSyncTheme {
            TabSwipe(route, onSwipe = { swiped += it }) {
                Box(Modifier.size(400.dp).testTag("screen")) {
                    Text(route)
                    // A child that scrubs sideways, as the charts do.
                    Box(
                        Modifier.fillMaxWidth().height(80.dp).testTag("chart")
                            .pointerInput(Unit) { detectHorizontalDragGestures { change, _ -> change.consume() } }
                    )
                }
            }
        }
    }

    @Test fun swipingLeftOpensTheNextTab() {
        val swiped = mutableListOf<String>()
        show(Routes.DASHBOARD, swiped)
        compose.onNodeWithTag("screen").performTouchInput { swipeLeft(startX = right - 10f, endX = left + 10f, durationMillis = 300) }
        compose.waitForIdle()
        assertEquals(listOf(Routes.HEALTH), swiped)
    }

    @Test fun swipingRightOpensThePreviousTab() {
        val swiped = mutableListOf<String>()
        show(Routes.TRENDS, swiped)
        compose.onNodeWithTag("screen").performTouchInput { swipeRight(startX = left + 10f, endX = right - 10f, durationMillis = 300) }
        compose.waitForIdle()
        assertEquals(listOf(Routes.HEALTH), swiped)
    }

    @Test fun nothingPastTheEnds() {
        val swiped = mutableListOf<String>()
        show(Routes.DASHBOARD, swiped)
        compose.onNodeWithTag("screen").performTouchInput { swipeRight(startX = left + 10f, endX = right - 10f, durationMillis = 300) }
        compose.waitForIdle()
        assertEquals(emptyList<String>(), swiped)
    }

    @Test fun aChildThatScrubsKeepsItsDrag() {
        val swiped = mutableListOf<String>()
        show(Routes.HEALTH, swiped)
        compose.onNodeWithTag("chart").performTouchInput { swipeLeft(startX = right - 10f, endX = left + 10f, durationMillis = 300) }
        compose.waitForIdle()
        assertEquals(emptyList<String>(), swiped)
    }

    @Test fun aRangeSwitcherInsideTakesTheSwipeAndNeverHandsItOn() {
        val swiped = mutableListOf<String>()
        val ranges = mutableListOf("Day")
        compose.setContent {
            SolarSyncTheme {
                TabSwipe(Routes.HEALTH, onSwipe = { swiped += it }) {
                    SwipeSwitcher(listOf("Day", "Week", "Month"), ranges.last(), { ranges += it }, Modifier.size(400.dp).testTag("pages")) {
                        Text(ranges.last())
                    }
                }
            }
        }
        repeat(3) {
            compose.onNodeWithTag("pages").performTouchInput { swipeLeft(startX = right - 10f, endX = left + 10f, durationMillis = 300) }
            compose.waitForIdle()
        }
        assertEquals(listOf("Day", "Week"), ranges.take(2))
        assertEquals(emptyList<String>(), swiped)
    }
}
