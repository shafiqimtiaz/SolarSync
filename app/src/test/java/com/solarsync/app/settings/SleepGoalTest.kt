package com.solarsync.app.settings

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SleepGoalTest {

    private val context: Context = RuntimeEnvironment.getApplication()

    @Before
    fun clear() {
        context.getSharedPreferences("solarsync_settings", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun defaultsToEightHours() {
        assertEquals(480, SettingsRepository(context).sleepGoalMin.value)
    }

    @Test
    fun staysBetweenSixAndTenHoursAndPersists() {
        val repo = SettingsRepository(context)
        repo.setSleepGoalMin(200)
        assertEquals(360, repo.sleepGoalMin.value)
        repo.setSleepGoalMin(900)
        assertEquals(600, repo.sleepGoalMin.value)
        repo.setSleepGoalMin(450)
        assertEquals(450, SettingsRepository(context).sleepGoalMin.value)
    }
}
