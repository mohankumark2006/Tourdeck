package app.tourdeck

import app.tourdeck.app.ProjectionCoverPolicy
import app.tourdeck.app.ProjectionRaiseGate
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.Intent.FLAG_ACTIVITY_NEW_TASK
import android.content.IntentFilter
import android.view.KeyEvent
import app.tourdeck.aap.AapProjectionActivity
import app.tourdeck.aap.protocol.messages.LocationSourceAnnouncementPolicy
import app.tourdeck.aap.protocol.messages.LocationUpdateEvent
import app.tourdeck.connection.CommManager
import app.tourdeck.contract.KeyIntent
import app.tourdeck.contract.LocationUpdateIntent
import app.tourdeck.contract.MediaKeyIntent
import app.tourdeck.contract.ProjectionActivityRequest
import app.tourdeck.location.LastKnownLocationStorePolicy
import android.os.UserManager
import android.os.Build

class AapBroadcastReceiver : BroadcastReceiver() {

    companion object {
        val filter: IntentFilter by lazy {
            val filter = IntentFilter()
            filter.addAction(LocationUpdateIntent.action)
            filter.addAction(MediaKeyIntent.action)
            filter.addAction(ProjectionActivityRequest.action)
            filter
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val isLocked = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && 
                      !(context.getSystemService(Context.USER_SERVICE) as UserManager).isUserUnlocked
        
        if (isLocked) return

        val component = App.provide(context)
        if (intent.action == LocationUpdateIntent.action) {
            val location = LocationUpdateIntent.extractLocation(intent)

            // Feed the single source of truth for geofence / night-by-area evaluation.
            app.tourdeck.location.LocationHolder.update(location)

            if (LocationSourceAnnouncementPolicy.announcesLocation(
                    component.settings.useGpsForNavigation,
                    component.commManager.isLoopbackSession)) {
                component.commManager.send(LocationUpdateEvent(location))
            }

            if (location.latitude != 0.0 && location.longitude != 0.0) {
                // Only after a real move: each write rewrites the whole preferences file, and a
                // fix arrives every second. See LastKnownLocationStorePolicy.
                val stored = component.settings.lastKnownLocation
                if (LastKnownLocationStorePolicy.shouldStore(
                        stored.latitude, stored.longitude, location.latitude, location.longitude)) {
                    component.settings.lastKnownLocation = location
                }
            }
        } else if (intent.action == MediaKeyIntent.action) {
            val event: KeyEvent? = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(KeyIntent.extraEvent, KeyEvent::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(KeyIntent.extraEvent)
            }
            event?.let {
                component.commManager.sendKey(
                    it.keyCode, it.action == KeyEvent.ACTION_DOWN, it.downTime, "media-key-intent"
                )
            }
        } else if (intent.action == ProjectionActivityRequest.action){
            val screenless = app.tourdeck.aap.AapService.screenlessSession
            if (screenless) {
                app.tourdeck.utils.AppLog.i("AapBroadcastReceiver: not raising the projection, this session was asked for with no_ui")
            }
            if (app.tourdeck.aap.ScreenlessSessionPolicy.followsProjectionRequest(
                    screenless, component.commManager.connectionState.value is CommManager.ConnectionState.TransportStarted) &&
                ProjectionRaiseGate.allows(ProjectionCoverPolicy.Trigger.SINK_SETUP, opensProjection = true)
            ) {
                val aapIntent = Intent(context, AapProjectionActivity::class.java)
                aapIntent.putExtra(AapProjectionActivity.EXTRA_FOCUS, true)
                aapIntent.flags = FLAG_ACTIVITY_NEW_TASK
                context.startActivity(aapIntent)
            }
        }
    }
}

