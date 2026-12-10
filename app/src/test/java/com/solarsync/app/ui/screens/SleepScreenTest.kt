package com.solarsync.app.ui.screens

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SleepScreenTest {

    @get:Rule val compose = createComposeRule()

    @Test
    fun pullDownSyncsAndThereIsNoFetchButton() {
        var syncs = 0
        compose.setContent {
            SleepContent(
                nights = emptyList(),
                canSync = true,
                isSyncing = false,
                onSync = { syncs++ },
                onBack = null,
                modifier = Modifier.size(360.dp, 700.dp).testTag("sleep")
            )
        }
        compose.onNodeWithText("Fetch from watch").assertDoesNotExist()
        compose.onNodeWithTag("sleep").performTouchInput { swipeDown(startY = centerY, endY = bottom) }
        compose.waitForIdle()
        assertEquals(1, syncs)
    }
}
