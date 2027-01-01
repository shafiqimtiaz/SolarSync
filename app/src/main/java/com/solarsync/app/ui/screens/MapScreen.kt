package com.solarsync.app.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.solarsync.app.domain.trackDistanceMeters
import com.solarsync.app.ui.components.MapRoute
import com.solarsync.app.ui.components.RouteMap
import com.solarsync.app.ui.components.ScreenGutter
import com.solarsync.app.ui.components.ScreenHeader
import com.solarsync.app.ui.components.SpotRadius
import com.solarsync.app.ui.components.SpotType
import com.solarsync.app.ui.theme.LocalSpotlight
import com.solarsync.app.viewmodel.MapViewModel
import java.util.Locale

/** A map to pan and zoom: every recorded route, or the one the workout page opened. */
@Composable
fun MapScreen(onBack: () -> Unit, viewModel: MapViewModel = hiltViewModel()) {
    val routes by viewModel.routes.collectAsStateWithLifecycle()
    MapContent(routes, onBack)
}

@Composable
fun MapContent(routes: List<MapRoute>?, onBack: () -> Unit) {
    val total = remember(routes) {
        routes?.takeIf { it.isNotEmpty() }?.let { list ->
            val km = String.format(Locale.ENGLISH, "%.1f km", list.sumOf { trackDistanceMeters(it.points) } / 1000)
            if (list.size == 1) km else "${list.size} routes · $km"
        }
    }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(title = "Map", subtitle = total, onBack = onBack)
        when {
            routes == null -> Unit
            routes.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No routes yet", style = SpotType.headline, color = LocalSpotlight.current.text)
            }
            else -> RouteMap(
                routes,
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 16.dp)
                    .clip(RoundedCornerShape(SpotRadius))
                    .semantics { contentDescription = "Map of $total" },
                movable = true
            )
        }
    }
}
