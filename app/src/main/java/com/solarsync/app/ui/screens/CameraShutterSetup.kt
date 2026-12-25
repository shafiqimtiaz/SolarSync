package com.solarsync.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.solarsync.app.ui.theme.LocalSpotlight

/** Shown by the Camera button until the shutter service is on. [restricted]: Android 13+ may block it at first. */
@Composable
fun CameraShutterSetup(restricted: Boolean, onTurnOn: () -> Unit, onAppInfo: () -> Unit, onSkip: () -> Unit) {
    val spot = LocalSpotlight.current
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Watch as shutter", style = MaterialTheme.typography.titleLarge, color = spot.text)
        Text(
            "Press Play/Pause on the watch to take a photo in your camera app. SolarSync taps the shutter through " +
                "Accessibility, only when you press. Nothing is stored.",
            style = MaterialTheme.typography.bodyLarge, color = spot.muted
        )
        Button(onClick = onTurnOn, modifier = Modifier.fillMaxWidth()) { Text("Turn on in Accessibility") }
        if (restricted) {
            Text(
                "Blocked? In App info, tap ⋮, then Allow restricted settings, and try again.",
                style = MaterialTheme.typography.bodyMedium, color = spot.muted
            )
            TextButton(onClick = onAppInfo, modifier = Modifier.fillMaxWidth()) { Text("App info") }
        }
        TextButton(onClick = onSkip, modifier = Modifier.fillMaxWidth()) { Text("Just open the camera") }
    }
}
