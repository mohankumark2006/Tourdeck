package app.tourdeck

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ComponentInfo
import android.content.pm.PackageManager
import app.tourdeck.aap.AapProjectionActivity
import app.tourdeck.aap.AapService
import app.tourdeck.location.GpsLocationService
import app.tourdeck.os.DashboardActivity
import app.tourdeck.os.Destination
import app.tourdeck.os.TourDeckOs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The app opens as TOUR DECK OS, and Self Auto connects only when it is picked. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class LaunchTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test fun theOnlyLauncherIconOpensTheDashboard() {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName)
        val found = context.packageManager.queryIntentActivities(launcher, 0).map { it.activityInfo.name }
        assertEquals(listOf(DashboardActivity::class.java.name), found)
    }

    @Test fun theAppIsCalledTourDeck() {
        assertEquals("TOUR DECK", context.applicationInfo.loadLabel(context.packageManager).toString())
    }

    /** The boot screen plays for the launcher's intent only. */
    @Test fun comingBackFromSelfAutoIsNotAStart() {
        assertNotEquals(Intent.ACTION_MAIN, TourDeckOs.intent(context).action)
    }

    @Test fun onlyThePickedWayInConnects() {
        assertTrue(HomeActivity.connectIntent(context).getBooleanExtra("connect", false))
        assertFalse(HomeActivity.intent(context).getBooleanExtra("connect", false))
    }

    /** Self Auto needs the whole receiver, so its two ways in are checked on their own below. */
    @Test fun everyDestinationHasAScreen() {
        Destination.entries.filter { it != Destination.SelfAuto }.forEach { to ->
            val intent = Routes.intent(context, to)
            assertNotNull("$to", context.packageManager.resolveActivity(intent, 0))
            assertEquals("$to", to.page, intent.component!!.className == DashboardActivity::class.java.name)
            assertTrue("$to twice", intent.flags and Intent.FLAG_ACTIVITY_SINGLE_TOP != 0)
        }
    }

    /** Every other way back finds the dashboard as it was left. */
    @Test fun onlyThePagesThatSettingsLeadsToAreAskedForByName() {
        val named = Destination.entries.filter { it.page && Routes.intent(context, it).extras?.isEmpty == false }
        assertEquals(listOf(Destination.Weather, Destination.Bluetooth), named)
    }

    /** Otherwise the dashboard is destroyed, or a second Self Auto lies on the first. */
    @Test fun selfAutoAndTheDashboardChangePlacesAndStayAlive() {
        val front = Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP
        listOf(
            AapProjectionActivity.intent(context), HomeActivity.connectIntent(context),
            Routes.intent(context, Destination.Home)
        ).forEach { intent ->
            assertEquals("$intent", front, intent.flags and front)
            assertEquals("$intent", 0, intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val mode = context.packageManager.getActivityInfo(intent.component!!, 0).launchMode
            assertEquals("$intent", ActivityInfo.LAUNCH_SINGLE_TOP, mode)
        }
    }

    @Test fun theTripIsStoredWhenTheDashboardLeavesTheScreen() {
        val stored = context.getSharedPreferences("trip", Context.MODE_PRIVATE)
        stored.edit().clear().apply()
        TourHost(context).onDashboardStopped()
        assertEquals(Trip.metres, stored.getFloat("metres", -1f), 0f)
        assertTrue(stored.contains("total"))
    }

    /** Other apps cannot put the picture or the page in front, or hold the connection or the GPS. */
    @Test fun selfAutoIsClosedToOtherApps() {
        val all = PackageManager.GET_ACTIVITIES or PackageManager.GET_SERVICES
        val info = context.packageManager.getPackageInfo(context.packageName, all)
        fun exported(type: Class<*>) =
            (info.activities!!.toList<ComponentInfo>() + info.services!!).single { it.name == type.name }.exported
        listOf(AapProjectionActivity::class.java, HomeActivity::class.java, AapService::class.java, GpsLocationService::class.java)
            .forEach { assertFalse(it.simpleName, exported(it)) }
    }
}
