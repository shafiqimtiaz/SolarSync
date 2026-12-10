package com.solarsync.app.ui.components

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import com.solarsync.app.domain.StatsRange
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SwipeSwitcherTest {

    @get:Rule val compose = createComposeRule()

    private var range by mutableStateOf(StatsRange.DAY)

    private fun show() = compose.setContent {
        SwipeSwitcher(StatsRange.entries, range, { range = it }, Modifier.size(360.dp, 600.dp).testTag("page")) {
            Column {
                Box(Modifier.fillMaxWidth().height(300.dp))
                Box(
                    Modifier.fillMaxWidth().height(300.dp).testTag("chart")
                        .pointerInput(Unit) { detectHorizontalDragGestures { change, _ -> change.consume() } }
                )
            }
        }
    }

    private fun swipeLeftOn(tag: String) =
        compose.onNodeWithTag(tag).performTouchInput { swipeLeft(startX = right * 0.9f, endX = left + 10f, durationMillis = 300) }

    private fun swipeRightOn(tag: String) =
        compose.onNodeWithTag(tag).performTouchInput { swipeRight(startX = left + 10f, endX = right * 0.9f, durationMillis = 300) }

    @Test fun swipeLeftGoesToTheNextRangeAndRightComesBack() {
        show()
        swipeLeftOn("page")
        compose.runOnIdle { assertEquals(StatsRange.entries[1], range) }
        swipeRightOn("page")
        compose.runOnIdle { assertEquals(StatsRange.DAY, range) }
    }

    @Test fun swipeRightOnTheFirstRangeStays() {
        show()
        swipeRightOn("page")
        compose.runOnIdle { assertEquals(StatsRange.DAY, range) }
    }

    @Test fun dragOnAChartScrubsInsteadOfSwitching() {
        show()
        swipeLeftOn("chart")
        compose.runOnIdle { assertEquals(StatsRange.DAY, range) }
    }

    @Test fun swipeStepFollowsDirectionAndLayout() {
        assertEquals(1, swipeStep(-100f, 50f, rtl = false))
        assertEquals(-1, swipeStep(100f, 50f, rtl = false))
        assertEquals(0, swipeStep(-40f, 50f, rtl = false))
        assertEquals(-1, swipeStep(-100f, 50f, rtl = true))
    }
}
