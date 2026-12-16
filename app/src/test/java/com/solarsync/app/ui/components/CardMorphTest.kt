@file:OptIn(ExperimentalSharedTransitionApi::class)

package com.solarsync.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CardMorphTest {

    @get:Rule val compose = createComposeRule()

    @Test fun cardMorphsIntoItsScreen() {
        var open by mutableStateOf(false)
        var morphing = false
        compose.setContent {
            SharedTransitionLayout {
                if (isTransitionActive) morphing = true
                CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                    AnimatedContent(open, label = "screen") { detail ->
                        CompositionLocalProvider(LocalNavAnimatedScope provides this) {
                            if (detail) {
                                Box(Modifier.morphFrom("heart").fillMaxSize().testTag("detail"))
                            } else {
                                Box(Modifier.morphFrom("heart").size(120.dp).testTag("card"))
                            }
                        }
                    }
                }
            }
        }
        assertFalse(morphing)
        open = true
        compose.waitForIdle()
        assertTrue(morphing)
        compose.onNodeWithTag("detail").assertIsDisplayed()
    }

    @Test fun outsideTheNavGraphItDoesNothing() {
        compose.setContent { Box(Modifier.morphFrom("heart").size(120.dp).testTag("card")) }
        compose.onNodeWithTag("card").assertIsDisplayed()
    }
}
