package com.solarsync.app.ui.components

import androidx.compose.foundation.BorderStroke

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SyncButton(
    isSyncing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    Button(
        onClick = onClick,
        enabled = !isSyncing,
        shape = CircleShape,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .popShadow(CircleShape, 3.dp, MaterialTheme.colorScheme.outline)
            .heightIn(min = if (compact) 40.dp else 52.dp),
        border = BorderStroke(PopBorder, MaterialTheme.colorScheme.outline),
        contentPadding = PaddingValues(horizontal = if (compact) 16.dp else 24.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
            disabledContentColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
        )
    ) {
        if (isSyncing) {
            LoadingIndicator(
                modifier = Modifier.size(24.dp),
                color = MaterialTheme.colorScheme.onPrimary
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Syncing...", style = MaterialTheme.typography.labelLarge)
        } else {
            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(if (compact) "Sync" else "Sync now", style = MaterialTheme.typography.labelLarge)
        }
    }
}
