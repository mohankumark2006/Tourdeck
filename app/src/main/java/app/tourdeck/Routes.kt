package app.tourdeck

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import app.tourdeck.aap.AapProjectionActivity
import app.tourdeck.connection.CommManager.ConnectionState
import app.tourdeck.main.SettingsActivity
import app.tourdeck.os.DeckDisplay
import app.tourdeck.os.Destination
import app.tourdeck.os.TourDeckOs
import app.tourdeck.utils.AppLog

/** The one table from a destination to the screen that shows it. */
object Routes {
    fun intent(context: Context, to: Destination): Intent = when (to) {
        Destination.Settings -> page(context, SettingsActivity::class.java)
        Destination.Trips -> page(context, TripsActivity::class.java)
        Destination.Fuel -> page(context, FuelActivity::class.java)
        Destination.About -> page(context, AboutActivity::class.java)
        Destination.SelfAuto -> selfAuto(context)
        // The dashboard draws these itself. There is only ever one dashboard, so it comes forward as it was left.
        Destination.Home, Destination.Navigation, Destination.Music, Destination.Apps, Destination.Phone,
        Destination.Weather, Destination.Bluetooth ->
            TourDeckOs.intent(context, to.takeIf { it in FROM_SETTINGS }).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }

    /** Pages of the dashboard that another screen may ask for. */
    private val FROM_SETTINGS = setOf(Destination.Bluetooth, Destination.Weather)

    fun open(activity: Activity, to: Destination): Boolean = try {
        activity.startActivity(intent(activity, to))
        if (to.page) DeckDisplay.turnBack(activity)
        true
    } catch (e: ActivityNotFoundException) {
        AppLog.e("Routes: $to is not there", e)
        false
    }

    /** A second quick tap must not lay the same page on itself. */
    private fun page(context: Context, screen: Class<out Activity>) =
        Intent(context, screen).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)

    /** Back into a running session, or to the page that connects. */
    private fun selfAuto(context: Context) =
        if (App.provide(context).commManager.connectionState.value is ConnectionState.TransportStarted)
            AapProjectionActivity.intent(context)
        else HomeActivity.connectIntent(context)
}
