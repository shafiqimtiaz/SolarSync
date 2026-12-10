package com.solarsync.app.ui

import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NavigationTest {

    @get:Rule val compose = createComposeRule()

    private lateinit var nav: NavHostController

    @Before fun setUp() {
        compose.setContent {
            nav = rememberNavController()
            NavHost(nav, startDestination = Routes.DASHBOARD) {
                listOf(
                    Routes.DASHBOARD, Routes.HEART_RATE, Routes.STEPS, Routes.TRENDS, Routes.HEALTH,
                    Routes.SLEEP, Routes.WATCH, Routes.CAMERA, Routes.BATTERY
                ).forEach { route -> composable(route) { Text(route) } }
            }
        }
        compose.waitForIdle()
    }

    private val route get() = nav.currentBackStackEntry?.destination?.route

    private fun act(block: () -> Unit) {
        compose.runOnIdle(block)
        compose.waitForIdle()
    }

    private fun open(route: String) = act { nav.open(nav.currentBackStackEntry!!, route) }

    @Test fun todayFromSleepGoesHome() {
        open(Routes.SLEEP)
        act { nav.selectTab(Routes.DASHBOARD, Routes.DASHBOARD) }
        assertEquals(Routes.DASHBOARD, route)
    }

    @Test fun todayFromAnotherTabAfterSleepGoesHome() {
        open(Routes.SLEEP)
        act { nav.selectTab(Routes.HEALTH, Routes.DASHBOARD) }
        assertEquals(Routes.HEALTH, route)
        act { nav.selectTab(Routes.DASHBOARD, Routes.HEALTH) }
        assertEquals(Routes.DASHBOARD, route)
    }

    @Test fun backFromSleepGoesHomeAndDoubleBackKeepsHome() {
        open(Routes.SLEEP)
        val sleep = nav.currentBackStackEntry!!
        act { nav.back(sleep); nav.back(sleep) }
        assertEquals(Routes.DASHBOARD, route)
        act { nav.back(nav.currentBackStackEntry!!) }
        assertEquals(Routes.DASHBOARD, route)
    }

    @Test fun otherTabsKeepTheirScreensAndReselectReturnsToTheirRoot() {
        act { nav.selectTab(Routes.HEALTH, Routes.DASHBOARD) }
        open(Routes.HEART_RATE)
        act { nav.selectTab(Routes.WATCH, Routes.HEALTH) }
        assertEquals(Routes.WATCH, route)
        act { nav.selectTab(Routes.HEALTH, Routes.WATCH) }
        assertEquals(Routes.HEART_RATE, route)
        act { nav.selectTab(Routes.HEALTH, Routes.HEALTH) }
        assertEquals(Routes.HEALTH, route)
    }

    @Test fun doubleOpenPushesOnce() {
        val home = nav.currentBackStackEntry!!
        act { nav.open(home, Routes.SLEEP); nav.open(home, Routes.SLEEP) }
        act { nav.back(nav.currentBackStackEntry!!) }
        assertEquals(Routes.DASHBOARD, route)
    }

    @Test fun backFromATabGoesHome() {
        act { nav.selectTab(Routes.TRENDS, Routes.DASHBOARD) }
        act { nav.popBackStack() }
        assertEquals(Routes.DASHBOARD, route)
    }
}
