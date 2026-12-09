package com.solarsync.app.health

import androidx.compose.runtime.Immutable

/** What the Settings screen shows for Health Connect. */
@Immutable
data class HealthConnectUi(
    val enabled: Boolean = false,
    val available: Boolean = true,
    val granted: Boolean = false,
    val busy: Boolean = false,
    val lastSyncAt: Long? = null,
    val message: String? = null
)
