package app.tourdeck.utils

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.TelephonyManager
import app.tourdeck.app.RemoteControlReceiver
import app.tourdeck.connection.carkey.CarKeyBroadcastReceiver

/**
 * The receiver also runs in built-in car units. Those report wheel buttons and the ignition with broadcasts that any app
 * can send. On a phone nothing sends them for real, so there they are not listened to.
 */
object CarUnit {
    /** A phone can make calls by itself, a car unit cannot. */
    fun isOne(context: Context): Boolean =
        (context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager)?.isVoiceCapable != true

    /** Android remembers this, also over an update, so it is only written when it changes. */
    fun openButtons(context: Context) {
        val wanted = if (isOne(context)) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        for (receiver in listOf(RemoteControlReceiver::class.java, CarKeyBroadcastReceiver::class.java)) {
            val name = ComponentName(context, receiver)
            if (context.packageManager.getComponentEnabledSetting(name) == wanted) continue
            context.packageManager.setComponentEnabledSetting(name, wanted, PackageManager.DONT_KILL_APP)
        }
    }
}
