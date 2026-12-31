package app.tourdeck

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.ComponentInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.telephony.TelephonyManager
import org.robolectric.RuntimeEnvironment
import app.tourdeck.aap.AapProjectionActivity
import app.tourdeck.aap.AapService
import app.tourdeck.app.RemoteControlReceiver
import app.tourdeck.automation.AutomationReceiver
import app.tourdeck.connection.carkey.CarKeyBroadcastReceiver
import app.tourdeck.location.GpsLocationService
import app.tourdeck.main.AutomationActivity
import app.tourdeck.main.MainActivity
import app.tourdeck.os.Access
import app.tourdeck.utils.AppLog
import app.tourdeck.utils.AppPermissions
import app.tourdeck.utils.CarUnit
import app.tourdeck.utils.LogPrivacy
import app.tourdeck.utils.Settings
import app.tourdeck.utils.forLog
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** What other apps, web pages, the log and the backup can get at. The manifest here is the merged one of the real app. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [29, 33])
class SecurityTest {
    private val app = RuntimeEnvironment.getApplication()
    private val packages = app.packageManager
    private val everything = PackageManager.GET_PERMISSIONS or PackageManager.GET_ACTIVITIES or PackageManager.GET_SERVICES or
        PackageManager.GET_RECEIVERS or PackageManager.GET_PROVIDERS or PackageManager.MATCH_DISABLED_COMPONENTS
    private val info = packages.getPackageInfo(app.packageName, everything)

    @Test fun onlyTheKnownDoorsAreOpen() {
        val open = listOf<ComponentInfo>(*info.activities.orEmpty(), *info.services.orEmpty(), *info.receivers.orEmpty())
            .filter { it.exported && it.name.startsWith("app.tourdeck") }.map { it.name }.toSet()
        assertEquals(
            "a new door needs a reason in TOUR_DECK_SECURITY.md",
            setOf(
                "app.tourdeck.os.DashboardActivity", "app.tourdeck.app.UsbAttachedActivity", "app.tourdeck.CarLauncherAlias",
                "app.tourdeck.app.AutoStartReceiver", "app.tourdeck.app.ScreenOffAdminReceiver",
                "app.tourdeck.app.RemoteControlReceiver", "app.tourdeck.connection.carkey.CarKeyBroadcastReceiver"
            ), open
        )
    }

    @Test fun otherAppsCannotOpenSelfAuto() {
        val all = listOf<ComponentInfo>(*info.activities.orEmpty(), *info.services.orEmpty(), *info.receivers.orEmpty())
        for (inside in listOf(
            HomeActivity::class.java, MainActivity::class.java, AapProjectionActivity::class.java, AutomationActivity::class.java,
            AutomationReceiver::class.java, AapService::class.java, GpsLocationService::class.java
        )) assertFalse(inside.name, all.single { it.name == inside.name }.exported)
    }

    @Test fun openProvidersAskForAPermissionNoAppCanGet() {
        info.providers.orEmpty().filter { it.exported }.forEach {
            assertEquals(it.name, "android.permission.INTERACT_ACROSS_USERS_FULL", it.readPermission)
        }
    }

    @Test fun linksFromAWebPageReachNothing() {
        for (link in listOf(
            "tourdeck://connect?ip=203.0.113.5", "tourdeck://selfmode", "tourdeck://exit", "tourdeck://disconnect",
            "geo:12.9,77.6", "google.navigation:q=x", "https://maps.google.com/?q=x", "http://maps.google.com/"
        )) {
            val tap = Intent(Intent.ACTION_VIEW, Uri.parse(link)).addCategory(Intent.CATEGORY_BROWSABLE)
            assertTrue(link, packages.queryIntentActivities(tap, 0).none { it.activityInfo.packageName == app.packageName })
        }
    }

    @Test fun permissionsNobodyUsesStayAway() {
        val asked = info.requestedPermissions.orEmpty().toSet()
        for (gone in listOf(
            "ACCESS_BACKGROUND_LOCATION", "READ_LOGS", "WRITE_SETTINGS", "WRITE_EXTERNAL_STORAGE", "READ_EXTERNAL_STORAGE",
            "RECEIVE_BOOT_COMPLETED", "ACCESS_SUPERUSER", "BROADCAST_STICKY", "WRITE_CALL_LOG", "WRITE_CONTACTS", "READ_SMS",
            "QUERY_ALL_PACKAGES", "REQUEST_INSTALL_PACKAGES", "BIND_ACCESSIBILITY_SERVICE"
        )) assertFalse(gone, "android.permission.$gone" in asked)
    }

    @Test fun unencryptedInternetIsForbidden() {
        assertEquals(0, app.applicationInfo.flags and ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC)
    }

    @Test fun buttonsOfACarUnitAreDeafOnAPhone() {
        val names = listOf(RemoteControlReceiver::class.java, CarKeyBroadcastReceiver::class.java).map { ComponentName(app, it) }
        fun on() = names.map { packages.getComponentEnabledSetting(it) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED }
        val phone = shadowOf(app.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager)
        phone.setVoiceCapable(true)
        CarUnit.openButtons(app)
        assertEquals(listOf(false, false), on())
        assertFalse(CarKeyBroadcastReceiver().isSupportedOn(app))
        assertTrue("off in the manifest", info.receivers.orEmpty().filter { it.name in names.map(ComponentName::getClassName) }.none { it.enabled })
        phone.setVoiceCapable(false)
        CarUnit.openButtons(app)
        assertEquals("a car unit still has them", listOf(true, true), on())
        assertTrue(CarKeyBroadcastReceiver().isSupportedOn(app))
        phone.setVoiceCapable(true)
        CarUnit.openButtons(app)
        assertEquals(listOf(false, false), on())
    }

    @Test fun selfAutoAsksOnlyForWhatItUsesAndOnce() {
        val phone = AppPermissions.toAsk(app, ConnectMode.PHONE)
        assertTrue(Manifest.permission.RECORD_AUDIO in phone && Manifest.permission.ACCESS_FINE_LOCATION in phone)
        assertTrue(phone.none { "BLUETOOTH" in it || "STORAGE" in it || "NEARBY" in it })
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            assertTrue(Manifest.permission.BLUETOOTH_CONNECT in AppPermissions.toAsk(app, ConnectMode.WIRELESS))
        }
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        assertFalse(Manifest.permission.RECORD_AUDIO in AppPermissions.toAsk(app, ConnectMode.PHONE))
        Access.onAnswer(app, phone.associateWith { false })
        assertEquals("a no is a no", emptyList<String>(), AppPermissions.toAsk(app, ConnectMode.PHONE))
        shadowOf(app).denyPermissions(Manifest.permission.RECORD_AUDIO)
        assertEquals("also when Android takes it back", emptyList<String>(), AppPermissions.toAsk(app, ConnectMode.PHONE))
    }

    @Test fun theLogHidesAddressesAndNames() {
        assertEquals("to **:EE:FF at 12:30:45", LogPrivacy.hideAddresses("to AA:BB:CC:DD:EE:FF at 12:30:45"))
        val name = "Mia's phone"
        assertFalse("Mia" in name.forLog())
        assertEquals(name.forLog(), name.forLog())
        assertNotEquals(name.forLog(), "Another phone".forLog())
        assertEquals("(no name)", null.forLog())
        AppLog.e("lost 11:22:33:44:55:66", IllegalStateException("11:22:33:44:55:66"))
        val log = AppLog.recentLogSnapshot()
        assertTrue("**:55:66" in log)
        assertFalse("11:22:33:44" in log)
    }

    @Test fun onlyChoicesGoToTheCloud() {
        fun rules(name: Int, part: String): List<String> {
            val xml = app.resources.getXml(name)
            val found = mutableListOf<String>()
            var inside = false
            while (xml.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) when (xml.eventType) {
                org.xmlpull.v1.XmlPullParser.START_TAG ->
                    if (xml.name == part) inside = true
                    else if (inside && xml.getAttributeValue(null, "requireFlags") == null) found += "${xml.name} ${xml.getAttributeValue(null, "path")}"
                org.xmlpull.v1.XmlPullParser.END_TAG -> if (xml.name == part) inside = false
            }
            return found
        }
        assertEquals(listOf("include tourdeck.xml"), rules(R.xml.data_extraction_rules, "cloud-backup"))
        assertEquals(listOf("include tourdeck.xml"), rules(R.xml.backup_rules, "full-backup-content"))
        assertEquals(listOf("exclude access.xml", "exclude recording.xml", "exclude route.xml"), rules(R.xml.data_extraction_rules, "device-transfer"))
    }

    /**
     * One GPS subscription feeds the dashboard, navigation, the trip and Self Auto. The receiver's old home screen has code
     * for another one, behind a setting that is off and that nothing in the app switches on. The weather asks once for a
     * rough place, and only when there is no other.
     */
    @Test fun onlyOnePlaceAsksForGps() {
        val files = listOf("src/main/java", "../os/src/main/java").flatMap { java.io.File(it).walk().filter { file -> file.extension == "kt" } }
        fun with(what: Regex) = files.filter { file -> file.readLines().any { what.containsMatchIn(it) } }.map { it.name }.toSet()
        assertEquals(setOf("GpsLocation.kt", "HomeFragment.kt"), with(Regex("""requestLocationUpdates\(|requestSingleUpdate\(""")))
        assertEquals(setOf("WeatherHub.kt"), with(Regex("""getCurrentLocation\(""")))
        assertFalse(Settings(app).showHomeSpeed)
        assertEquals("nobody switches it on", emptySet<String>(), with(Regex("""showHomeSpeed\s*=[^=]""")))
        assertTrue("the sources were found", files.size > 200)
    }

    /** `$location` in a text writes the exact place into the log. It did, once, at every start of the GPS service. */
    @Test fun noPositionInTheLog() {
        val place = Regex("""\$\{?(location|loc|fix|point|lastLocation|lastKnownLocation)\b(?!\s*(==|!=|\.(provider|accuracy|time|speed)\b))|\.(latitude|longitude)\b""")
        val bad = java.io.File("src/main/java").walk().filter { it.extension == "kt" }.flatMap { file ->
            file.readLines().filter { "Log." in it && place.containsMatchIn(it) }.map { "${file.name}: ${it.trim()}" }
        }.toList()
        assertEquals(emptyList<String>(), bad)
        assertTrue("the rule still finds it", place.containsMatchIn("AppLog.i(\"Last: ${'$'}{location?.toString()}\")"))
    }
}
