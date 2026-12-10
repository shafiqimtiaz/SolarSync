package com.solarsync.app.automation

import android.app.NotificationManager
import android.content.Context
import android.util.Log
import com.solarsync.app.ble.SensorData.WatchAction
import com.solarsync.app.domain.MacroAction
import com.solarsync.app.domain.webhookPayload
import com.solarsync.app.settings.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns the watch music buttons into phone macros when no media is playing. The same buttons keep
 * controlling music whenever a player is active, so nothing existing breaks.
 */
@Singleton
class MacroPad @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val webhook: WebhookClient,
    private val alerts: PhoneAlerts,
    private val scope: CoroutineScope
) {

    fun actionFor(kind: WatchAction.Kind): MacroAction = when (kind) {
        WatchAction.Kind.PLAY_PAUSE -> MacroAction.fromName(settings.macroPlayPause.value)
        WatchAction.Kind.NEXT -> MacroAction.fromName(settings.macroNext.value)
        WatchAction.Kind.PREVIOUS -> MacroAction.fromName(settings.macroPrevious.value)
        else -> MacroAction.NONE
    }

    /** Runs the macro for [kind]. True when a macro handled the press (so the media key is skipped). */
    fun handle(kind: WatchAction.Kind): Boolean {
        if (!settings.macroEnabled.value) return false
        val action = actionFor(kind)
        if (action == MacroAction.NONE) return false
        when (action) {
            MacroAction.WEBHOOK -> callWebhook(kind)
            MacroAction.CAMERA -> alerts.cameraReady()
            MacroAction.RING_PHONE -> alerts.ring("Macro: ${kind.label()}", "Your watch asked this phone to ring")
            MacroAction.DND_TOGGLE -> toggleDnd()
            MacroAction.NONE -> return false
        }
        return true
    }

    private fun callWebhook(kind: WatchAction.Kind) {
        val url = settings.webhookUrl.value
        if (url.isBlank()) {
            alerts.info("Macro: ${kind.label()}", "No webhook address is set")
            return
        }
        scope.launch {
            val payload = webhookPayload("macro.${kind.name.lowercase()}", null, System.currentTimeMillis(), kind.label())
            val result = webhook.post(url, payload, settings.webhookHeaderName.value, settings.webhookHeaderValue.value)
            Log.i(TAG, "Macro webhook: ${result.detail}")
            if (!result.ok) alerts.info("Macro webhook failed", result.detail)
        }
    }

    private fun toggleDnd() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!manager.isNotificationPolicyAccessGranted) {
            alerts.info("Do Not Disturb", "Allow access in Automation settings")
            return
        }
        try {
            val on = manager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_PRIORITY
            manager.setInterruptionFilter(
                if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL
            )
            alerts.info("Do Not Disturb", if (on) "Turned on" else "Turned off")
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot change Do Not Disturb", e)
        }
    }

    private fun WatchAction.Kind.label(): String = when (this) {
        WatchAction.Kind.PLAY_PAUSE -> "Play/Pause"
        WatchAction.Kind.NEXT -> "Next"
        WatchAction.Kind.PREVIOUS -> "Previous"
        WatchAction.Kind.FIND_PHONE -> "Find phone"
        WatchAction.Kind.STOP_FIND_PHONE -> "Stop find phone"
        WatchAction.Kind.HANG_UP -> "Hang up"
        WatchAction.Kind.VOLUME_UP -> "Volume up"
        WatchAction.Kind.VOLUME_DOWN -> "Volume down"
        WatchAction.Kind.CAMERA_SHUTTER -> "Camera shutter"
    }

    private companion object {
        const val TAG = "MacroPad"
    }
}
