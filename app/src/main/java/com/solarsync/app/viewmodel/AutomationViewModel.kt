package com.solarsync.app.viewmodel

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.solarsync.app.automation.WebhookClient
import com.solarsync.app.domain.MacroAction
import com.solarsync.app.domain.Rule
import com.solarsync.app.domain.webhookPayload
import com.solarsync.app.repository.RuleRepository
import com.solarsync.app.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Rules, webhook and macro pad, in one place. */
@HiltViewModel
class AutomationViewModel @Inject constructor(
    private val rules: RuleRepository,
    private val settings: SettingsRepository,
    private val webhook: WebhookClient,
    @ApplicationContext private val context: Context
) : ViewModel() {

    val ruleList: StateFlow<List<Rule>> = rules.rules.stateIn(viewModelScope, WhileUiSubscribed, emptyList())

    val webhookUrl: StateFlow<String> = settings.webhookUrl
    val webhookHeaderName: StateFlow<String> = settings.webhookHeaderName
    val webhookHeaderValue: StateFlow<String> = settings.webhookHeaderValue
    val macroEnabled: StateFlow<Boolean> = settings.macroEnabled
    val macroPlayPause: StateFlow<String> = settings.macroPlayPause
    val macroNext: StateFlow<String> = settings.macroNext
    val macroPrevious: StateFlow<String> = settings.macroPrevious

    private val _webhookStatus = MutableStateFlow<String?>(null)
    /** Result of the last test call, in words. */
    val webhookStatus: StateFlow<String?> = _webhookStatus.asStateFlow()

    private val _testing = MutableStateFlow(false)
    val testing: StateFlow<Boolean> = _testing.asStateFlow()

    fun setWebhookUrl(v: String) = settings.setWebhookUrl(v)
    fun setWebhookHeaderName(v: String) = settings.setWebhookHeaderName(v)
    fun setWebhookHeaderValue(v: String) = settings.setWebhookHeaderValue(v)
    fun setMacroEnabled(v: Boolean) = settings.setMacroEnabled(v)

    fun setMacroButton(kind: MacroButton, action: MacroAction) = when (kind) {
        MacroButton.PLAY_PAUSE -> settings.setMacroPlayPause(action.name)
        MacroButton.NEXT -> settings.setMacroNext(action.name)
        MacroButton.PREVIOUS -> settings.setMacroPrevious(action.name)
    }

    fun save(rule: Rule) {
        viewModelScope.launch { rules.save(rule) }
    }

    fun delete(id: Long) {
        viewModelScope.launch { rules.delete(id) }
    }

    fun setRuleEnabled(rule: Rule, enabled: Boolean) {
        viewModelScope.launch { rules.save(rule.copy(enabled = enabled)) }
    }

    fun testWebhook() {
        if (_testing.value) return
        viewModelScope.launch {
            _testing.value = true
            val url = settings.webhookUrl.value
            _webhookStatus.value = if (url.isBlank()) {
                "Add an HTTPS address first."
            } else {
                val payload = webhookPayload("test", null, System.currentTimeMillis(), "Test from SolarSync")
                webhook.post(url, payload, settings.webhookHeaderName.value, settings.webhookHeaderValue.value).detail
            }
            _testing.value = false
        }
    }

    fun hasDndAccess(): Boolean =
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).isNotificationPolicyAccessGranted

    fun openDndAccess() {
        context.startActivity(
            Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    enum class MacroButton { PLAY_PAUSE, NEXT, PREVIOUS }
}
