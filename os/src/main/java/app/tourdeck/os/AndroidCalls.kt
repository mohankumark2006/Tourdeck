package app.tourdeck.os

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract.PhoneLookup
import android.telecom.TelecomManager
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat

/**
 * Reads and answers calls through Android's public functions only. TOUR DECK is not the phone app and does not ask to
 * become it. Calls of other apps, such as WhatsApp, are not told to anyone here.
 */
@SuppressLint("MissingPermission") // Asked first, and a refusal in between is caught.
@Suppress("DEPRECATION") // Android names no other way for an app that is not the phone app.
internal class AndroidCalls(private val context: Context) : CallLine {
    private val telephony: TelephonyManager? = context.getSystemService(TelephonyManager::class.java)
    private val telecom: TelecomManager? = context.getSystemService(TelecomManager::class.java)
    private val audio = context.getSystemService(AudioManager::class.java)
    private var onState: ((LineState) -> Unit)? = null
    private var onNumber: ((String?) -> Unit)? = null
    /** Takes back what [listen] has registered. */
    private var undo: () -> Unit = {}

    override val exists get() = telephony?.isVoiceCapable == true && telecom != null
    override val allowed get() = Access.has(context, STATE)
    override val tellsCaller get() = tellsCaller(context)
    override val canAnswer get() = Access.has(context, ANSWER)
    override val canEnd get() = canAnswer && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
    override val talking get() = audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION

    /** Android sends the number only here, and only to those who may know it. No other app can send this message. */
    private val messages = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED || !tellsCaller) return
            if (intent.getStringExtra(TelephonyManager.EXTRA_STATE) != TelephonyManager.EXTRA_STATE_RINGING) return
            // The same message also comes a second time without a number, for apps that may not know it.
            if (intent.hasExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)) {
                onNumber?.invoke(intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER))
            }
        }
    }

    private fun heard(state: Int) {
        onState?.invoke(
            when (state) {
                TelephonyManager.CALL_STATE_RINGING -> LineState.Ringing
                TelephonyManager.CALL_STATE_OFFHOOK -> LineState.OffHook
                else -> LineState.Idle
            }
        )
    }

    override fun listen(onState: (LineState) -> Unit, onNumber: (String?) -> Unit): Boolean {
        val telephony = telephony ?: return false
        this.onState = onState
        this.onNumber = onNumber
        ContextCompat.registerReceiver(
            context, messages, IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED), ContextCompat.RECEIVER_EXPORTED
        )
        return try {
            undo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) listenNow(telephony) else listenBefore(telephony)
            true
        } catch (_: SecurityException) {
            letGo()
            false
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun listenNow(telephony: TelephonyManager): () -> Unit {
        val callback = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
            override fun onCallStateChanged(state: Int) = heard(state)
        }
        telephony.registerTelephonyCallback(context.mainExecutor, callback)
        return { telephony.unregisterTelephonyCallback(callback) }
    }

    private fun listenBefore(telephony: TelephonyManager): () -> Unit {
        val listener = object : PhoneStateListener() {
            @Deprecated("Until Android 11")
            override fun onCallStateChanged(state: Int, number: String?) {
                heard(state)
                // Also for a call that rang before we listened. Empty can mean hidden or not allowed, so it says nothing.
                if (state == TelephonyManager.CALL_STATE_RINGING && tellsCaller && !number.isNullOrBlank()) onNumber?.invoke(number)
            }
        }
        telephony.listen(listener, PhoneStateListener.LISTEN_CALL_STATE)
        return { telephony.listen(listener, PhoneStateListener.LISTEN_NONE) }
    }

    override fun nameOf(number: String): String? {
        if (!Access.has(context, Manifest.permission.READ_CONTACTS)) return null
        return try {
            val person = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            context.contentResolver.query(person, arrayOf(PhoneLookup.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0)?.trim()?.ifEmpty { null } else null
            }
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            // A number the contacts cannot search for.
            null
        }
    }

    override fun answer() = try {
        telecom?.acceptRingingCall()
        telecom != null
    } catch (_: SecurityException) {
        false
    }

    override fun end() = try {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && telecom?.endCall() == true
    } catch (_: SecurityException) {
        false
    }

    override fun showPhone() = try {
        telecom?.showInCallScreen(false) ?: Unit
    } catch (_: SecurityException) {
    }

    override fun letGo() {
        undo()
        undo = {}
        if (onState != null) context.unregisterReceiver(messages)
        onState = null
        onNumber = null
    }

    companion object {
        const val STATE = Manifest.permission.READ_PHONE_STATE
        const val ANSWER = Manifest.permission.ANSWER_PHONE_CALLS
        /** Android 9 and later give the number of a caller only together with this. The call history itself is never read. */
        const val CALLER = Manifest.permission.READ_CALL_LOG

        fun tellsCaller(context: Context) =
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) Access.has(context, STATE) else Access.has(context, CALLER)

        /** False in a build that leaves the permission out, such as one for Google Play, which restricts it. */
        fun canAskForCaller(context: Context) = try {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && CALLER in context.packageManager
                .getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }
}
