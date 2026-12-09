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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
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
import com.solarsync.app.ui.theme.BatteryColor
import com.solarsync.app.ui.theme.SolarAmber
import com.solarsync.app.ui.theme.TextSecondary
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

private val keepAliveIds = listOf(
    HealthId.COMPANION, HealthId.BOND, HealthId.OTHER_APPS, HealthId.BATTERY, HealthId.AUTOSTART, HealthId.EXACT_ALARMS
)
private val permissionIds = listOf(HealthId.NEARBY, HealthId.NOTIFICATIONS, HealthId.NOTIFICATION_ACCESS)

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
        ScreenHeader(title = "Connection health", accent = TextSecondary, onBack = onBack)
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = ScreenGutter, end = ScreenGutter, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "summary") {
                Text(
                    text = when {
                        items == null -> "Checking…"
                        else -> healthSummary(items) + if (watchName != null) " · $watchName" else ""
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
            if (items != null) {
                item(key = "keepAlive") {
                    HealthSection("Keep the connection alive", keepAliveIds, items, brand, onFix)
                }
                item(key = "permissions") {
                    HealthSection("Permissions", permissionIds, items, brand, onFix)
                }
                item(key = "help") {
                    SettingsCard("More help", note = "Phone makers handle background apps differently. This site lists what works on each phone.") {
                        ActionRow(
                            title = "dontkillmyapp.com",
                            onClick = onMoreHelp,
                            subtitle = brand?.let { "Steps for ${it.displayName} phones" } ?: "Steps for all phone brands"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthSection(
    title: String,
    ids: List<HealthId>,
    items: List<HealthItem>,
    brand: AutostartBrand?,
    onFix: (HealthId) -> Unit
) {
    val rows = ids.mapNotNull { id -> items.firstOrNull { it.id == id } }
    SolarCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 18.dp)) {
        SectionTitle(title, modifier = Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(6.dp))
        rows.forEachIndexed { index, item ->
            if (index > 0) SettingsDivider()
            HealthRow(item, brand, onClick = { onFix(item.id) })
        }
    }
}

@Composable
private fun HealthRow(item: HealthItem, brand: AutostartBrand?, onClick: () -> Unit) {
    val info = healthRowInfo(item, brand)
    val actionable = item.status == HealthStatus.OFF || item.status == HealthStatus.CHECK_MANUALLY
    val rowModifier = Modifier
        .fillMaxWidth()
        .let { if (actionable) it.clickable(onClickLabel = info.actionLabel, role = Role.Button, onClick = onClick) else it }
        .heightIn(min = 56.dp)
        .padding(horizontal = 20.dp, vertical = 12.dp)
    Row(modifier = rowModifier, verticalAlignment = Alignment.CenterVertically) {
        IconChip(info.icon, MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(info.title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(
                info.detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 5,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(12.dp))
        StatusChip(info.chipLabel, statusColor(item.status))
        if (actionable) {
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StatusChip(label: String, color: Color) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = color,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 5.dp)
    )
}

private fun statusColor(status: HealthStatus) = when (status) {
    HealthStatus.ON -> BatteryColor
    HealthStatus.OFF -> SolarAmber
    else -> TextSecondary
}

/** What a row says. Plain wording: why it matters, in one line. */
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
            Icons.Rounded.Watch, "Register watch with Android",
            if (item.status == HealthStatus.NOT_AVAILABLE) "Not available on this phone"
            else "Lets Android keep SolarSync running and reconnect when the watch comes back in range.",
            chip, "Register watch with Android"
        )
        HealthId.BOND -> HealthRowInfo(
            Icons.Rounded.Bluetooth, "Bluetooth pairing",
            "Pairing lets the watch and phone reconnect quickly and securely. A watch paired in Android settings counts.",
            chip, "Pair watch"
        )
        HealthId.OTHER_APPS -> HealthRowInfo(
            Icons.Rounded.Apps, "Other watch apps",
            "Another watch app is connected to your watch. Two apps talking to the watch at once can cause missed data and disconnects. Force-stop or uninstall it.",
            chip, "Open app info"
        )
        HealthId.BATTERY -> HealthRowInfo(
            Icons.Rounded.BatteryChargingFull, "Battery optimization",
            "Stops Android pausing the connection when the phone is idle.",
            chip, "Turn off battery optimization"
        )
        HealthId.AUTOSTART -> HealthRowInfo(
            Icons.Rounded.PlayCircle, brand?.let { "${it.displayName} background limits" } ?: "Autostart",
            brand?.explanation ?: "Allow SolarSync to start in the background.",
            chip, "Open background settings"
        )
        HealthId.EXACT_ALARMS -> HealthRowInfo(
            Icons.Rounded.Alarm, "Exact alarms",
            "Wakes SolarSync on time to sync, even when the phone is idle.",
            chip, "Allow exact alarms"
        )
        HealthId.NEARBY -> HealthRowInfo(
            Icons.Rounded.NearMe, "Nearby devices",
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "Needed to find and connect to the watch."
            else "Needed to find the watch. Android calls this Location.",
            chip, "Allow nearby devices"
        )
        HealthId.NOTIFICATIONS -> HealthRowInfo(
            Icons.Rounded.Notifications, "Notifications",
            "Shows the connection status. Android keeps an app running longer when it shows one.",
            chip, "Allow notifications"
        )
        HealthId.NOTIFICATION_ACCESS -> HealthRowInfo(
            Icons.Rounded.NotificationsActive, "Notification access",
            "Needed to send phone notifications to the watch.",
            chip, "Allow notification access"
        )
    }
}
