package com.solarsync.app.ui.screens

import com.solarsync.app.ui.clockSecondsFormat
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.solarsync.app.data.entity.SleepFrameEntity
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.theme.SleepColor
import com.solarsync.app.viewmodel.SleepViewModel

/**
 * Sleep screen. The LS05-1 sleep frames (0x1D header + 0x1E records) are observed but
 * NOT decoded in the public protocol doc, and no sleep request command is published —
 * so this screen shows captured raw frames as "not yet decoded" and never invents
 * sleep stages, durations or graphs from them. A fresh HCI capture with ACL data
 * (see the research report) is what would answer the sleep question.
 */
@Composable
fun SleepScreen(
    onBack: (() -> Unit)? = null,
    viewModel: SleepViewModel = hiltViewModel()
) {
    val frames by viewModel.frames.collectAsStateWithLifecycle()
    val frameCount by viewModel.frameCount.collectAsStateWithLifecycle()
    SleepContent(frames = frames, frameCount = frameCount, onBack = onBack)
}

@Composable
fun SleepContent(
    frames: List<SleepFrameEntity>,
    frameCount: Int,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Sleep",
            subtitle = "HAYLOU SOLAR LS05",
            accent = SleepColor,
            onBack = onBack
        )
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "status", contentType = "card") {
                SolarCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(20.dp)) {
                    Text(
                        "Sleep history is not decoded yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "The watch sends sleep frames (0x1D header, 0x1E records) but their layout " +
                            "is not published, and no sleep request command is known. Captured frames " +
                            "are stored below as raw bytes for a future decode. No stages or durations " +
                            "are shown because they would be invented.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Captured frames: $frameCount",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            if (frames.isEmpty()) {
                item(key = "empty", contentType = "card") {
                    EmptyStateCard(
                        icon = Icons.Rounded.Bedtime,
                        color = SleepColor,
                        title = "No sleep frames captured yet",
                        message = "Connect and sync your watch. Sleep frames arrive as 0x1D/0x1E pushes; a full sync capture is needed to decode them.",
                        actionLabel = null,
                        onAction = {}
                    )
                }
            } else {
                items(frames, key = { it.id }) { frame ->
                    SolarCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(20.dp)) {
                        ValueRow(
                            primary = if (frame.kind == "SLEEP_HEADER") "Sleep header (0x1D)" else "Sleep record (0x1E)",
                            secondary = formatTime(frame.timestamp, clockSecondsFormat()),
                            value = ""
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            frame.hex,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
