package com.solarsync.app.ui.components

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.ui.Alignment
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Pull down to sync. Disabled while no watch is connected, since there is nothing to pull from. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SyncRefreshBox(
    isSyncing: Boolean,
    enabled: Boolean,
    onSync: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = isSyncing,
        onRefresh = onSync,
        enabled = enabled,
        state = state,
        modifier = modifier,
        // The expressive loading indicator: a shape that morphs while the sync runs.
        indicator = {
            PullToRefreshDefaults.LoadingIndicator(
                state = state,
                isRefreshing = isSyncing,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        },
        content = content
    )
}
