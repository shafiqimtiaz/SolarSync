package com.solarsync.app.ui.components

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Pull down to sync. Disabled while no watch is connected, since there is nothing to pull from. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncRefreshBox(
    isSyncing: Boolean,
    enabled: Boolean,
    onSync: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    PullToRefreshBox(
        isRefreshing = isSyncing,
        onRefresh = onSync,
        enabled = enabled,
        modifier = modifier,
        content = content
    )
}
