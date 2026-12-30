package app.tourdeck.os

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Looper
import android.telephony.TelephonyManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The reader against Robolectric's simulated Android. No real phone and no real call. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 29, 30, 31, 33, 34, 35, 36])
class AndroidCallsTest {
    private val app = RuntimeEnvironment.getApplication()
    private val telephony = shadowOf(app.getSystemService(TelephonyManager::class.java))
    private val states = mutableListOf<LineState>()
    private val numbers = mutableListOf<String?>()
    private val calls = AndroidCalls(app)

    @After fun leave() = calls.letGo()

    private fun allow(vararg names: String) = shadowOf(app).grantPermissions(*names)
    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
    private fun listen() = calls.listen({ states += it }, { numbers += it }).also { idle() }
    private fun receivers() = shadowOf(app).registeredReceivers.count { it.broadcastReceiver.javaClass.name.contains("AndroidCalls") }

    private fun message(state: String, vararg number: String?) {
        val intent = Intent(TelephonyManager.ACTION_PHONE_STATE_CHANGED).putExtra(TelephonyManager.EXTRA_STATE, state)
        if (number.isNotEmpty()) intent.putExtra(TelephonyManager.EXTRA_INCOMING_NUMBER, number[0])
        app.sendBroadcast(intent)
        idle()
    }

    @Test fun nothingIsAllowedAtFirst() {
        assertFalse(calls.allowed || calls.canAnswer || calls.canEnd || calls.tellsCaller)
    }

    @Test fun eachPermissionOpensOnlyItsOwnPart() {
        allow(AndroidCalls.STATE)
        assertTrue(calls.allowed)
        assertFalse(calls.canAnswer)
        assertFalse("Android 9 and later want more for the number", calls.tellsCaller)
        allow(AndroidCalls.ANSWER)
        assertTrue(calls.canAnswer && calls.canEnd)
        allow(AndroidCalls.CALLER)
        assertTrue(calls.tellsCaller)
    }

    @Test fun aDeviceWithoutPhone() {
        assertTrue(calls.exists)
        telephony.setVoiceCapable(false)
        assertFalse(calls.exists)
    }

    @Test fun theStatesOfACall() {
        allow(AndroidCalls.STATE)
        assertTrue(listen())
        telephony.setCallState(TelephonyManager.CALL_STATE_RINGING, "")
        idle()
        telephony.setCallState(TelephonyManager.CALL_STATE_OFFHOOK, "")
        idle()
        telephony.setCallState(TelephonyManager.CALL_STATE_IDLE, "")
        idle()
        assertEquals(listOf(LineState.Ringing, LineState.OffHook, LineState.Idle), states.takeLast(3))
    }

    @Test fun afterLettingGoNothingIsHeard() {
        allow(AndroidCalls.STATE, AndroidCalls.CALLER)
        listen()
        assertEquals(1, receivers())
        calls.letGo()
        assertEquals(0, receivers())
        states.clear()
        telephony.setCallState(TelephonyManager.CALL_STATE_RINGING, "")
        message(TelephonyManager.EXTRA_STATE_RINGING, "+911234")
        assertEquals(emptyList<LineState>(), states)
        assertEquals(emptyList<String?>(), numbers)
        calls.letGo()
    }

    @Test fun theNumberComesOnlyFromTheMessageThatHasIt() {
        allow(AndroidCalls.STATE, AndroidCalls.CALLER)
        listen()
        message(TelephonyManager.EXTRA_STATE_RINGING)
        assertEquals("without a number it says nothing", emptyList<String?>(), numbers)
        message(TelephonyManager.EXTRA_STATE_RINGING, "+911234")
        message(TelephonyManager.EXTRA_STATE_OFFHOOK, "+911234")
        assertEquals(listOf<String?>("+911234"), numbers)
        message(TelephonyManager.EXTRA_STATE_RINGING, null)
        assertEquals("the caller hides it", null, numbers.last())
        assertEquals(2, numbers.size)
    }

    @Test fun withoutTheRightTheNumberIsNotTaken() {
        allow(AndroidCalls.STATE)
        listen()
        message(TelephonyManager.EXTRA_STATE_RINGING, "+911234")
        assertEquals(emptyList<String?>(), numbers)
    }

    @Test fun contactsAreReadOnlyWhenAllowed() {
        assertNull(calls.nameOf("+911234"))
        allow(Manifest.permission.READ_CONTACTS)
        assertNull("nobody has this number", calls.nameOf("+911234"))
        assertNull(calls.nameOf("#"))
    }

    @Test fun theCallerIsOnlyOfferedWhereTheBuildHasThePermission() {
        val info = shadowOf(app.packageManager).getInternalMutablePackageInfo(app.packageName)
        info.requestedPermissions = arrayOf(AndroidCalls.STATE)
        assertFalse(AndroidCalls.canAskForCaller(app))
        info.requestedPermissions = arrayOf(AndroidCalls.STATE, AndroidCalls.CALLER)
        assertTrue(AndroidCalls.canAskForCaller(app))
        info.requestedPermissions = null
        assertFalse(AndroidCalls.canAskForCaller(app))
    }

    @Test fun tourDeckDoesNotAskToBeThePhoneApp() {
        val info = app.packageManager.getPackageInfo(
            app.packageName, PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES or PackageManager.GET_ACTIVITIES
        )
        val services = info.services.orEmpty().map { it.permission }
        assertFalse(services.any { it == Manifest.permission.BIND_INCALL_SERVICE || it == Manifest.permission.BIND_ACCESSIBILITY_SERVICE })
        val wanted = info.requestedPermissions.orEmpty().toList()
        assertTrue(AndroidCalls.STATE in wanted && AndroidCalls.ANSWER in wanted)
        assertFalse("the dashboard alone does not ask for the call log", AndroidCalls.CALLER in wanted)
    }
}
