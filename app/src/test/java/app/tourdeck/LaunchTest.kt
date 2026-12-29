package app.tourdeck

import android.app.Application
import android.content.Context
import android.content.Intent
import app.tourdeck.os.DashboardActivity
import app.tourdeck.os.TourDeckOs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
}
