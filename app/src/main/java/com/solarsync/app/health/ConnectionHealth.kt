package com.solarsync.app.health

/** The things that decide whether Android keeps the watch connection alive in the background. */
enum class HealthId { COMPANION, BOND, OTHER_APPS, BATTERY, AUTOSTART, EXACT_ALARMS, NEARBY, NOTIFICATIONS, NOTIFICATION_ACCESS }

enum class HealthStatus {
    /** Set up. */
    ON,

    /** Not set up; the user can fix it. Counts as something to fix. */
    OFF,

    /** Android gives no way to read this; the user has to look. */
    CHECK_MANUALLY,

    /** This phone does not have the feature. */
    NOT_AVAILABLE,

    /** Not set up, but nothing the user has turned on needs it. */
    NOT_NEEDED,

    /** Needs a saved watch first. */
    NO_WATCH
}

data class HealthItem(val id: HealthId, val status: HealthStatus)

/** Facts about this phone. Android-backed in [AndroidSystemStatusReader]; faked in tests. Calls may block briefly. */
interface SystemStatusReader {
    val manufacturer: String
    fun companionAvailable(): Boolean
    fun isCompanionAssociated(address: String): Boolean
    fun isBonded(address: String): Boolean
    fun isIgnoringBatteryOptimizations(): Boolean
    fun canScheduleExactAlarms(): Boolean
    fun hasNearbyPermission(): Boolean
    fun areNotificationsEnabled(): Boolean
    fun hasNotificationAccess(): Boolean

    /** Package names of other watch apps installed on this phone that may hold a connection to the watch. */
    fun installedOtherWatchApps(): List<String>
}

/** Turns the facts into a list of rows. No Android classes, so it is unit-tested directly. */
class ConnectionHealth(private val reader: SystemStatusReader) {

    fun evaluate(address: String?, forwardingEnabled: Boolean): List<HealthItem> = buildList {
        add(HealthItem(HealthId.COMPANION, when {
            !reader.companionAvailable() -> HealthStatus.NOT_AVAILABLE
            address == null -> HealthStatus.NO_WATCH
            reader.isCompanionAssociated(address) -> HealthStatus.ON
            else -> HealthStatus.OFF
        }))
        add(HealthItem(HealthId.BOND, when {
            address == null -> HealthStatus.NO_WATCH
            reader.isBonded(address) -> HealthStatus.ON
            else -> HealthStatus.OFF
        }))
        add(HealthItem(HealthId.OTHER_APPS, if (reader.installedOtherWatchApps().isEmpty()) HealthStatus.ON else HealthStatus.OFF))
        add(HealthItem(HealthId.BATTERY, on(reader.isIgnoringBatteryOptimizations())))
        if (AutostartHelp.forManufacturer(reader.manufacturer) != null) {
            add(HealthItem(HealthId.AUTOSTART, HealthStatus.CHECK_MANUALLY))
        }
        add(HealthItem(HealthId.EXACT_ALARMS, on(reader.canScheduleExactAlarms())))
        add(HealthItem(HealthId.NEARBY, on(reader.hasNearbyPermission())))
        add(HealthItem(HealthId.NOTIFICATIONS, on(reader.areNotificationsEnabled())))
        add(HealthItem(HealthId.NOTIFICATION_ACCESS, when {
            reader.hasNotificationAccess() -> HealthStatus.ON
            forwardingEnabled -> HealthStatus.OFF
            else -> HealthStatus.NOT_NEEDED
        }))
    }

    private fun on(ok: Boolean) = if (ok) HealthStatus.ON else HealthStatus.OFF
}

fun List<HealthItem>.statusOf(id: HealthId): HealthStatus? = firstOrNull { it.id == id }?.status

/** "All set" or "2 things to fix". Rows that cannot be read, or do not apply, are not counted. */
fun healthSummary(items: List<HealthItem>): String {
    val n = items.count { it.status == HealthStatus.OFF }
    return when (n) {
        0 -> "All set"
        1 -> "1 thing to fix"
        else -> "$n things to fix"
    }
}

private val BANNER_IDS = setOf(HealthId.COMPANION, HealthId.BATTERY, HealthId.NEARBY, HealthId.OTHER_APPS)

/** The Today banner: a saved watch, and Android is likely to stop the connection. */
fun needsHealthBanner(items: List<HealthItem>, hasWatch: Boolean): Boolean =
    hasWatch && items.any { it.id in BANNER_IDS && it.status == HealthStatus.OFF }

/** A phone maker's background-start screen: where to send the user, and the dontkillmyapp.com page. */
data class AutostartBrand(
    val displayName: String,
    val helpSlug: String,
    /** Candidate screens as "package/class", tried in order; the first one this phone has is opened. */
    val components: List<String>,
    /** One line for the Connection health row. */
    val explanation: String = "Some $displayName phones block apps from restarting. Allow SolarSync in $displayName's app launch settings."
)

object AutostartHelp {
    private val xiaomi = AutostartBrand(
        "Xiaomi", "xiaomi",
        listOf("com.miui.securitycenter/com.miui.permcenter.autostart.AutoStartManagementActivity")
    )
    private val coloros = listOf(
        "com.coloros.safecenter/com.coloros.safecenter.permission.startup.StartupAppListActivity",
        "com.coloros.safecenter/com.coloros.safecenter.startupapp.StartupAppListActivity",
        "com.oplus.safecenter/com.oplus.safecenter.permission.startup.StartupAppListActivity",
        "com.oppo.safe/com.oppo.safe.permission.startup.StartupAppListActivity"
    )
    private val oppo = AutostartBrand("Oppo", "oppo", coloros)
    private val realme = AutostartBrand("Realme", "realme", coloros)
    private val oneplus = AutostartBrand(
        "OnePlus", "oneplus",
        listOf("com.oneplus.security/com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity") + coloros
    )
    private val vivo = AutostartBrand(
        "Vivo", "vivo",
        listOf(
            "com.vivo.permissionmanager/com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
            "com.iqoo.secure/com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"
        )
    )
    private val huawei = AutostartBrand(
        "Huawei", "huawei",
        listOf(
            "com.huawei.systemmanager/com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
            "com.huawei.systemmanager/com.huawei.systemmanager.optimize.process.ProtectActivity"
        )
    )
    private val honor = huawei.copy(displayName = "Honor", helpSlug = "honor")
    private val samsung = AutostartBrand(
        "Samsung", "samsung",
        listOf(
            "com.samsung.android.lool/com.samsung.android.sm.battery.ui.BatteryActivity",
            "com.samsung.android.lool/com.samsung.android.sm.ui.battery.BatteryActivity"
        ),
        "Samsung may put SolarSync to sleep. In Battery settings, add it to Never auto sleeping apps."
    )
    private val asus = AutostartBrand(
        "Asus", "asus",
        listOf(
            "com.asus.mobilemanager/com.asus.mobilemanager.autostart.AutoStartActivity",
            "com.asus.mobilemanager/com.asus.mobilemanager.powersaver.PowerSaverSettings"
        )
    )
    private val letv = AutostartBrand(
        "LeEco", "letv",
        listOf("com.letv.android.letvsafe/com.letv.android.letvsafe.AutobootManageActivity")
    )

    /** The packages that hold these screens; the manifest `queries` list must name each of them. */
    val packages: Set<String> = listOf(xiaomi, oppo, realme, oneplus, vivo, huawei, honor, samsung, asus, letv)
        .flatMap { it.components }.map { it.substringBefore('/') }.toSet()

    /** Null for phones without a known background-start screen (Pixel, Motorola, ...). */
    fun forManufacturer(manufacturer: String): AutostartBrand? = when (manufacturer.trim().lowercase()) {
        "xiaomi", "redmi", "poco" -> xiaomi
        "oppo" -> oppo
        "realme" -> realme
        "oneplus" -> oneplus
        "vivo", "iqoo" -> vivo
        "huawei" -> huawei
        "honor" -> honor
        "samsung" -> samsung
        "asus" -> asus
        "letv", "leeco" -> letv
        else -> null
    }

    /** Other apps for this watch. Two apps connected to it at once cause missed data and disconnects. */
    val otherWatchApps = listOf("hu.tiborsosdevs.haylou.hello", "com.liesheng.haylou", "com.haylou.fun")

    const val HELP_HOME = "https://dontkillmyapp.com/"

    fun helpUrl(brand: AutostartBrand?): String = if (brand == null) HELP_HOME else "$HELP_HOME${brand.helpSlug}"
}
