package com.solarsync.app.settings

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The webhook header value lives in solarsync_secrets, which backups leave out. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WebhookSecretTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private val settingsFile get() = context.getSharedPreferences("solarsync_settings", Context.MODE_PRIVATE)
    private val secretsFile get() = context.getSharedPreferences("solarsync_secrets", Context.MODE_PRIVATE)

    @Before
    fun clear() {
        settingsFile.edit().clear().commit()
        secretsFile.edit().clear().commit()
    }

    @Test
    fun newValueIsSavedOutsideTheSettingsFile() {
        SettingsRepository(context).setWebhookHeaderValue(" token ")
        assertEquals("token", secretsFile.getString("webhook_header_value", null))
        assertFalse(settingsFile.contains("webhook_header_value"))
    }

    @Test
    fun valueFromAnOlderVersionIsMovedOnce() {
        settingsFile.edit().putString("webhook_header_value", "old").commit()
        val repo = SettingsRepository(context)
        assertEquals("old", repo.webhookHeaderValue.value)
        assertEquals("old", secretsFile.getString("webhook_header_value", null))
        assertFalse(settingsFile.contains("webhook_header_value"))
    }

    @Test
    fun aRestoredOldValueDoesNotReplaceTheCurrentOne() {
        secretsFile.edit().putString("webhook_header_value", "current").commit()
        settingsFile.edit().putString("webhook_header_value", "old").commit()
        assertEquals("current", SettingsRepository(context).webhookHeaderValue.value)
        assertFalse(settingsFile.contains("webhook_header_value"))
    }
}
