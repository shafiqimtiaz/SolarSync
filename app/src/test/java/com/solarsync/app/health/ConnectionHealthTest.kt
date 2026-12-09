package com.solarsync.app.health

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeReader(
    override var manufacturer: String = "Google",
    var companionAvailable: Boolean = true,
    var associated: Boolean = true,
    var bonded: Boolean = true,
    var batteryIgnored: Boolean = true,
    var exactAlarms: Boolean = true,
    var nearby: Boolean = true,
    var notifications: Boolean = true,
    var notificationAccess: Boolean = true,
    var otherApps: List<String> = emptyList()
) : SystemStatusReader {
    override fun companionAvailable() = companionAvailable
    override fun isCompanionAssociated(address: String) = associated
    override fun isBonded(address: String) = bonded
    override fun isIgnoringBatteryOptimizations() = batteryIgnored
    override fun canScheduleExactAlarms() = exactAlarms
    override fun hasNearbyPermission() = nearby
    override fun areNotificationsEnabled() = notifications
    override fun hasNotificationAccess() = notificationAccess
    override fun installedOtherWatchApps() = otherApps
}

class ConnectionHealthTest {
    private val address = "78:02:B7:07:A3:81"

    private fun eval(reader: FakeReader, address: String? = this.address, forwarding: Boolean = false) =
        ConnectionHealth(reader).evaluate(address, forwarding)

    @Test fun allGoodOnAPixelIsAllSet() {
        val items = eval(FakeReader())
        assertEquals("All set", healthSummary(items))
        assertNull(items.statusOf(HealthId.AUTOSTART)) // no known maker screen
        assertFalse(needsHealthBanner(items, hasWatch = true))
    }

    @Test fun summaryCountsOnlyThingsToFix() {
        val items = eval(FakeReader(associated = false, batteryIgnored = false, manufacturer = "samsung"))
        assertEquals(HealthStatus.CHECK_MANUALLY, items.statusOf(HealthId.AUTOSTART))
        assertEquals("2 things to fix", healthSummary(items))
        assertEquals("1 thing to fix", healthSummary(eval(FakeReader(exactAlarms = false))))
    }

    @Test fun companionNotAvailableIsNotCounted() {
        val items = eval(FakeReader(companionAvailable = false, associated = false))
        assertEquals(HealthStatus.NOT_AVAILABLE, items.statusOf(HealthId.COMPANION))
        assertEquals("All set", healthSummary(items))
        assertFalse(needsHealthBanner(items, hasWatch = true))
    }

    @Test fun noWatchNeedsAWatchFirst() {
        val items = eval(FakeReader(associated = false, bonded = false), address = null)
        assertEquals(HealthStatus.NO_WATCH, items.statusOf(HealthId.COMPANION))
        assertEquals(HealthStatus.NO_WATCH, items.statusOf(HealthId.BOND))
        assertEquals("All set", healthSummary(items))
    }

    @Test fun bannerForCompanionBatteryNearbyAndOtherApps() {
        assertTrue(needsHealthBanner(eval(FakeReader(associated = false)), true))
        assertTrue(needsHealthBanner(eval(FakeReader(batteryIgnored = false)), true))
        assertTrue(needsHealthBanner(eval(FakeReader(nearby = false)), true))
        assertTrue(needsHealthBanner(eval(FakeReader(otherApps = listOf("com.liesheng.haylou"))), true))
        // Bond, alarms and notifications alone do not trigger it.
        assertFalse(needsHealthBanner(eval(FakeReader(bonded = false, exactAlarms = false, notifications = false)), true))
        // No saved watch: never.
        assertFalse(needsHealthBanner(eval(FakeReader(batteryIgnored = false), address = null), false))
    }

    @Test fun otherWatchAppsAreOffWhenInstalled() {
        assertEquals(HealthStatus.ON, eval(FakeReader()).statusOf(HealthId.OTHER_APPS))
        assertEquals(HealthStatus.OFF, eval(FakeReader(otherApps = listOf("hu.tiborsosdevs.haylou.hello"))).statusOf(HealthId.OTHER_APPS))
    }

    @Test fun notificationAccessOnlyMattersWhenForwarding() {
        val reader = FakeReader(notificationAccess = false)
        assertEquals(HealthStatus.NOT_NEEDED, eval(reader, forwarding = false).statusOf(HealthId.NOTIFICATION_ACCESS))
        assertEquals(HealthStatus.OFF, eval(reader, forwarding = true).statusOf(HealthId.NOTIFICATION_ACCESS))
        assertEquals(HealthStatus.ON, eval(FakeReader(), forwarding = true).statusOf(HealthId.NOTIFICATION_ACCESS))
    }
}

class AutostartHelpTest {
    @Test fun brandsMapFromManufacturer() {
        assertEquals("Xiaomi", AutostartHelp.forManufacturer("Xiaomi")?.displayName)
        assertEquals("Xiaomi", AutostartHelp.forManufacturer("POCO")?.displayName)
        assertEquals("Xiaomi", AutostartHelp.forManufacturer("redmi")?.displayName)
        assertEquals("OnePlus", AutostartHelp.forManufacturer("OnePlus")?.displayName)
        assertEquals("Vivo", AutostartHelp.forManufacturer("iQOO")?.displayName)
        assertEquals("Honor", AutostartHelp.forManufacturer("HONOR")?.displayName)
        assertNull(AutostartHelp.forManufacturer("Google"))
        assertNull(AutostartHelp.forManufacturer(""))
    }

    @Test fun xiaomiAndOppoIntents() {
        assertEquals(
            listOf("com.miui.securitycenter/com.miui.permcenter.autostart.AutoStartManagementActivity"),
            AutostartHelp.forManufacturer("xiaomi")!!.components
        )
        val oppo = AutostartHelp.forManufacturer("oppo")!!.components
        assertEquals("com.coloros.safecenter/com.coloros.safecenter.permission.startup.StartupAppListActivity", oppo.first())
        assertTrue("com.oplus.safecenter/com.oplus.safecenter.permission.startup.StartupAppListActivity" in oppo)
    }

    @Test fun samsungTriesBothBatteryScreensAndHasItsOwnWording() {
        val samsung = AutostartHelp.forManufacturer("samsung")!!
        assertEquals(
            listOf(
                "com.samsung.android.lool/com.samsung.android.sm.battery.ui.BatteryActivity",
                "com.samsung.android.lool/com.samsung.android.sm.ui.battery.BatteryActivity"
            ),
            samsung.components
        )
        assertEquals("Samsung may put SolarSync to sleep. In Battery settings, add it to Never auto sleeping apps.", samsung.explanation)
        assertEquals("https://dontkillmyapp.com/samsung", AutostartHelp.helpUrl(samsung))
    }

    @Test fun genericWordingAndHelpLinks() {
        val xiaomi = AutostartHelp.forManufacturer("xiaomi")!!
        assertEquals("Some Xiaomi phones block apps from restarting. Allow SolarSync in Xiaomi's app launch settings.", xiaomi.explanation)
        assertEquals("https://dontkillmyapp.com/xiaomi", AutostartHelp.helpUrl(xiaomi))
        assertEquals("https://dontkillmyapp.com/", AutostartHelp.helpUrl(null))
    }

    @Test fun everyComponentIsWellFormedAndItsPackageIsQueryable() {
        val manifest = java.io.File("src/main/AndroidManifest.xml").readText()
        assertTrue(AutostartHelp.packages.isNotEmpty())
        AutostartHelp.packages.forEach { assertTrue("$it missing from <queries>", "android:name=\"$it\"" in manifest) }
        AutostartHelp.otherWatchApps.forEach { assertTrue("$it missing from <queries>", "android:name=\"$it\"" in manifest) }
        listOf("xiaomi", "oppo", "realme", "oneplus", "vivo", "huawei", "honor", "samsung", "asus", "letv").forEach {
            AutostartHelp.forManufacturer(it)!!.components.forEach { c -> assertNotNull(c.substringAfter('/', "")); assertTrue('/' in c) }
        }
    }
}
