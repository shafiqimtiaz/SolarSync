package com.solarsync.app.automation

import android.app.NotificationManager
import android.content.Context
import android.util.Log
import com.solarsync.app.domain.Rule
import com.solarsync.app.domain.RuleActionKind
import com.solarsync.app.domain.RuleInputs
import com.solarsync.app.domain.webhookPayload
import com.solarsync.app.repository.SensorRepository
import com.solarsync.app.settings.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Runs the action of a fired rule. Every action reports a short result in words. */
@Singleton
class RuleActions @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: SensorRepository,
    private val settings: SettingsRepository,
    private val webhook: WebhookClient,
    private val alerts: PhoneAlerts
) {

    private val notificationManager get() = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    suspend fun run(rule: Rule, inputs: RuleInputs, nowMs: Long): String = when (rule.action) {
        RuleActionKind.WATCH_ALERT -> watchAlert(rule)
        RuleActionKind.WEBHOOK -> callWebhook(rule, inputs, nowMs)
        RuleActionKind.DND_ON -> setDnd(on = true)
        RuleActionKind.DND_OFF -> setDnd(on = false)
        RuleActionKind.RING_PHONE -> ringPhone(rule)
    }

    private suspend fun watchAlert(rule: Rule): String {
        val text = rule.actionText.ifBlank { rule.name }.take(120)
        val sent = repository.sendAlert(ALERT_TYPE_MESSAGE, text)
        return if (sent) "Alert sent to the watch" else "Watch is not connected"
    }

    private suspend fun callWebhook(rule: Rule, inputs: RuleInputs, nowMs: Long): String {
        val url = settings.webhookUrl.value
        if (url.isBlank()) return "No webhook address set"
        val event = rule.actionText.ifBlank { rule.name }
        val payload = webhookPayload(event, inputs.heartRate, nowMs, rule.name)
        val result = webhook.post(url, payload, settings.webhookHeaderName.value, settings.webhookHeaderValue.value)
        return result.detail
    }

    private fun setDnd(on: Boolean): String {
        val manager = notificationManager
        if (!manager.isNotificationPolicyAccessGranted) return "Do Not Disturb access is not granted"
        return try {
            manager.setInterruptionFilter(
                if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL
            )
            if (on) "Do Not Disturb is on" else "Do Not Disturb is off"
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot change Do Not Disturb", e)
            "Do Not Disturb access is not granted"
        }
    }

    private fun ringPhone(rule: Rule): String {
        val rung = alerts.ring(
            rule.name.ifBlank { "SolarSync rule" },
            rule.actionText.ifBlank { "Your rule fired" }
        )
        return if (rung) "Phone is ringing" else "Notifications are not allowed"
    }

    private companion object {
        const val TAG = "RuleActions"
        /** Alert type 0x04 shows a plain message on the watch. */
        const val ALERT_TYPE_MESSAGE = 0x04
    }
}
