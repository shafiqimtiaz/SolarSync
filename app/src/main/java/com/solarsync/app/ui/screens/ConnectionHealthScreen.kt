package com.solarsync.app.ui.screens

import android.app.Activity
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.solarsync.app.health.AutostartBrand
import com.solarsync.app.health.AutostartHelp
import com.solarsync.app.health.HealthId
import com.solarsync.app.health.HealthItem
import com.solarsync.app.health.HealthStatus
import com.solarsync.app.health.SystemSettingsLauncher
import com.solarsync.app.health.healthSummary
import com.solarsync.app.health.nearbyPermissions
import com.solarsync.app.ui.components.*
import com.solarsync.app.ui.theme.LocalSpotlight
import com.solarsync.app.viewmodel.ConnectionHealthViewModel
import com.solarsync.app.viewmodel.HealthEvent

@Composable
fun ConnectionHealthScreen(onBack: () -> Unit, viewModel: ConnectionHealthViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val items by viewModel.items.collectAsStateWithLifecycle()
    val saved by viewModel.savedDevice.collectAsStateWithLifecycle()

    // Re-read everything when coming back from a system screen. No polling.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }

    // Pairing finishes in the background; Android tells us when the bond changes.
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                if (intent.action == BluetoothDevice.ACTION_BOND_STATE_CHANGED) viewModel.refresh()
            }
        }
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose { context.unregisterReceiver(receiver) }
    }

    val associationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        viewModel.onAssociationResult(it.resultCode == Activity.RESULT_OK)
    }
    // Ask once; if the user has chosen "don't ask again" Android answers at once and we open the settings page.
    var pendingSettingsFor by remember { mutableStateOf<HealthId?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val activity = context.findActivity()
        val blocked = result.filterValues { !it }.keys.any { activity != null && !ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }
        if (blocked) {
            if (pendingSettingsFor == HealthId.NOTIFICATIONS) SystemSettingsLauncher.notificationSettings(context)
            else SystemSettingsLauncher.appDetails(context)
        }
        viewModel.refresh()
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is HealthEvent.LaunchAssociation -> try {
                    associationLauncher.launch(IntentSenderRequest.Builder(event.sender).build())
                } catch (e: Exception) {
                    Toast.makeText(context, "Android could not show the pairing dialog", Toast.LENGTH_LONG).show()
                }
                is HealthEvent.Message -> Toast.makeText(context, event.text, Toast.LENGTH_LONG).show()
            }
        }
    }

    val fix: (HealthId) -> Unit = { id ->
        when (id) {
            HealthId.COMPANION -> viewModel.registerWithAndroid()
            HealthId.BOND -> viewModel.pair()
            HealthId.OTHER_APPS -> {
                val installed = items?.let { AutostartHelp.otherWatchApps.firstOrNull { p -> context.isInstalled(p) } }
                if (installed != null) SystemSettingsLauncher.appDetails(context, installed)
            }
            HealthId.BATTERY -> SystemSettingsLauncher.batteryOptimization(context)
            HealthId.AUTOSTART -> SystemSettingsLauncher.autostart(context, viewModel.brand)
            HealthId.EXACT_ALARMS -> SystemSettingsLauncher.exactAlarms(context)
            HealthId.NEARBY -> {
                pendingSettingsFor = id
                permissionLauncher.launch(nearbyPermissions())
            }
            HealthId.NOTIFICATIONS -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
                ) {
                    pendingSettingsFor = id
                    permissionLauncher.launch(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS))
                } else {
                    SystemSettingsLauncher.notificationSettings(context)
                }
            }
            HealthId.NOTIFICATION_ACCESS -> SystemSettingsLauncher.notificationAccess(context)
        }
    }

    ConnectionHealthContent(
        items = items,
        brand = viewModel.brand,
        watchName = saved?.name ?: saved?.address,
        onFix = fix,
        onMoreHelp = { SystemSettingsLauncher.url(context, AutostartHelp.helpUrl(viewModel.brand)) },
        onBack = onBack
    )
}

private fun Context.isInstalled(packageName: String) = try {
    packageManager.getPackageInfo(packageName, 0)
    true
} catch (e: android.content.pm.PackageManager.NameNotFoundException) {
    false
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun ConnectionHealthContent(
    /** Null while the first check runs. */
    items: List<HealthItem>?,
    brand: AutostartBrand?,
    onFix: (HealthId) -> Unit,
    onMoreHelp: () -> Unit,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    watchName: String? = null
) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(title = "Connection health", onBack = onBack)
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "summary") { HealthHero(items, watchName) }
            if (items != null) {
                val todo = items.filter { it.status == HealthStatus.OFF }
                val check = items.filter { it.status == HealthStatus.CHECK_MANUALLY }
                val rest = items - todo.toSet() - check.toSet()
                if (todo.isNotEmpty()) item(key = "todo") { ActionSection("To fix", todo, brand, onFix) }
                if (check.isNotEmpty()) item(key = "check") { ActionSection("Check yourself", check, brand, onFix) }
                if (rest.isNotEmpty()) item(key = "rest") { RestSection(rest, brand) }
                item(key = "help") {
                    SettingsCard {
                        ActionRow(
                            title = "dontkillmyapp.com",
                            onClick = onMoreHelp,
                            subtitle = brand?.let { "Steps for ${it.displayName} phones" } ?: "Steps for your phone",
                            icon = Icons.Rounded.Language
                        )
                    }
                }
            }
        }
    }
}

/** The verdict in one sentence under a shape: a warning when something is off, a tick when not. */
@Composable
private fun HealthHero(items: List<HealthItem>?, watchName: String?) {
    val spot = LocalSpotlight.current
    val ok = items?.none { it.status == HealthStatus.OFF } == true
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (items != null) {
            Icon(
                if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                contentDescription = null,
                tint = if (ok) spot.live else spot.warn,
                modifier = Modifier.size(72.dp)
            )
            Spacer(Modifier.height(12.dp))
        }
        Text(
            if (items == null) "Checking…" else healthSummary(items),
            style = SpotType.headline,
            color = spot.text,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() }
        )
        if (watchName != null) {
            Text(watchName, style = SpotType.label, color = spot.muted, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun ActionSection(
    title: String,
    rows: List<HealthItem>,
    brand: AutostartBrand?,
    onFix: (HealthId) -> Unit
) {
    val spot = LocalSpotlight.current
    SettingsCard(title) {
        rows.forEachIndexed { index, item ->
            if (index > 0) SettingsDivider()
            val info = healthRowInfo(item, brand)
            val off = item.status == HealthStatus.OFF
            ActionRow(
                title = info.title,
                subtitle = info.detail,
                onClick = { onFix(item.id) },
                icon = if (off) Icons.Rounded.Warning else Icons.Rounded.Info,
                iconTint = if (off) spot.warn else spot.accentInk
            )
        }
    }
}

/** What needs nothing from the user: folded away, one name per line. */
@Composable
private fun RestSection(rows: List<HealthItem>, brand: AutostartBrand?) {
    val spot = LocalSpotlight.current
    var open by rememberSaveable { mutableStateOf(false) }
    val on = rows.count { it.status == HealthStatus.ON }
    SettingsCard(
        if (on == rows.size) "$on working" else "$on working, ${rows.size - on} other",
        expanded = open,
        onToggle = { open = !open },
        icon = Icons.Rounded.CheckCircle
    ) {
        rows.forEachIndexed { index, item ->
            if (index > 0) SettingsDivider()
            val info = healthRowInfo(item, brand)
            InfoRow(info.title, info.chipLabel, icon = info.icon)
        }
    }
}

/** What a row says. Plain wording: why it matters, in a few words. */
internal data class HealthRowInfo(
    val icon: ImageVector,
    val title: String,
    val detail: String,
    val chipLabel: String,
    val actionLabel: String
)

internal fun healthRowInfo(item: HealthItem, brand: AutostartBrand?): HealthRowInfo {
    val chip = when (item.status) {
        HealthStatus.ON -> if (item.id == HealthId.OTHER_APPS) "None" else "On"
        HealthStatus.OFF -> if (item.id == HealthId.OTHER_APPS) "Installed" else "Off"
        HealthStatus.CHECK_MANUALLY -> "Check manually"
        HealthStatus.NOT_AVAILABLE -> "Not available"
        HealthStatus.NOT_NEEDED -> "Not needed"
        HealthStatus.NO_WATCH -> "No watch"
    }
    return when (item.id) {
        HealthId.COMPANION -> HealthRowInfo(
            Icons.Rounded.Watch, "Register watch",
            if (item.status == HealthStatus.NOT_AVAILABLE) "Not available on this phone"
            else "Keeps the link alive",
            chip, "Register watch with Android"
        )
        HealthId.BOND -> HealthRowInfo(
            Icons.Rounded.Bluetooth, "Bluetooth pairing",
            "Faster, safer reconnects",
            chip, "Pair watch"
        )
        HealthId.OTHER_APPS -> HealthRowInfo(
            Icons.Rounded.Apps, "Other watch apps",
            "Force-stop or uninstall it",
            chip, "Open app info"
        )
        HealthId.BATTERY -> HealthRowInfo(
            Icons.Rounded.BatteryChargingFull, "Battery optimization",
            "Stops Android pausing the link",
            chip, "Turn off battery optimization"
        )
        HealthId.AUTOSTART -> HealthRowInfo(
            Icons.Rounded.PlayCircle, "Background limits",
            brand?.explanation ?: "Let SolarSync start itself",
            chip, "Open background settings"
        )
        HealthId.EXACT_ALARMS -> HealthRowInfo(
            Icons.Rounded.Alarm, "Exact alarms",
            "Syncs on time",
            chip, "Allow exact alarms"
        )
        HealthId.NEARBY -> HealthRowInfo(
            Icons.Rounded.NearMe, "Nearby devices",
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "Needed to find the watch"
            else "Android calls this Location",
            chip, "Allow nearby devices"
        )
        HealthId.NOTIFICATIONS -> HealthRowInfo(
            Icons.Rounded.Notifications, "Notifications",
            "Keeps the app running",
            chip, "Allow notifications"
        )
        HealthId.NOTIFICATION_ACCESS -> HealthRowInfo(
            Icons.Rounded.NotificationsActive, "Notification access",
            "Needed to forward notifications",
            chip, "Allow notification access"
        )
    }
}
