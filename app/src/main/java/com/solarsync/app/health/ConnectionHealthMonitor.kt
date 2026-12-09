package com.solarsync.app.health

import com.solarsync.app.repository.SensorRepository
import com.solarsync.app.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Holds the current list of health rows. [refresh] re-reads the phone state on a background thread; screens call
 * it when they resume (no polling). It also changes whenever the saved watch or the forwarding setting changes.
 */
@Singleton
class ConnectionHealthMonitor @Inject constructor(
    reader: AndroidSystemStatusReader,
    private val repository: SensorRepository,
    private val settings: SettingsRepository,
    private val companion: CompanionAssociations,
    private val scope: CoroutineScope
) {
    private val health = ConnectionHealth(reader)

    private val _items = MutableStateFlow<List<HealthItem>?>(null)
    /** Null until the first read finishes. */
    val items: StateFlow<List<HealthItem>?> = _items.asStateFlow()

    init {
        scope.launch {
            combine(repository.savedDevice, settings.forwardNotifications) { d, f -> d to f }.collect { check() }
        }
    }

    fun refresh() {
        scope.launch { check() }
    }

    private suspend fun check() = withContext(Dispatchers.IO) {
        val address = repository.savedDevice.value?.address
        val forwarding = settings.forwardNotifications.value
        val result = try {
            health.evaluate(address, forwarding)
        } catch (e: Exception) {
            android.util.Log.w("ConnectionHealth", "Status check failed", e)
            return@withContext
        }
        _items.value = result
        // Presence observation survives reboots but is cheap to repeat; this keeps it on after an app update.
        if (address != null && result.statusOf(HealthId.COMPANION) == HealthStatus.ON) companion.startObserving(address)
    }
}
