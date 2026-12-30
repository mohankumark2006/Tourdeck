package app.tourdeck.os

import android.app.Activity
import android.os.Looper
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import kotlin.coroutines.CoroutineContext

/** A made-up phone. It obeys nothing by itself: a test says what happens. */
internal class FakeLine : CallLine {
    override var exists = true
    override var allowed = true
    override var tellsCaller = true
    override var canAnswer = true
    override var canEnd = true
    override var talking = false
    var refusesToListen = false
    /** What Android answers when it is asked to answer or end a call. */
    var obeys = true
    var state = LineState.Idle
    val names = mutableMapOf<String, String>()
    val did = mutableListOf<String>()
    var listens = 0
    private var onState: ((LineState) -> Unit)? = null
    private var onNumber: ((String?) -> Unit)? = null
    val heard get() = onState != null

    override fun listen(onState: (LineState) -> Unit, onNumber: (String?) -> Unit): Boolean {
        if (refusesToListen) return false
        listens++
        this.onState = onState
        this.onNumber = onNumber
        onState(state)
        return true
    }
    override fun nameOf(number: String) = names[number].also { did += "name" }
    override fun answer() = obeys.also { did += "answer" }
    override fun end() = obeys.also { did += "end" }
    override fun showPhone() { did += "phone" }
    override fun letGo() { onState = null; onNumber = null }

    fun becomes(new: LineState) { state = new; onState?.invoke(new); idle() }
    fun number(number: String?) { onNumber?.invoke(number); idle() }
    fun rings(number: String? = "+911234") { becomes(LineState.Ringing); number(number) }
}

private fun idle() = shadowOf(Looper.getMainLooper()).idle()
private fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

/** Everything here is simulated. No real call takes place. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 29, 30, 31, 33, 34, 35, 36])
class CallHubTest {
    private val line = FakeLine()
    private val first = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val second = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val now get() = CallHub.now.value

    @Before fun fake() {
        CallHub.lineOf = { line }
        CallHub.working = Dispatchers.Main
        line.names["+911234"] = "Asha"
    }

    @After fun end() {
        listOf(first, second).forEach { CallHub.stop(it); MediaHub.stop(it); BluetoothHub.stop(it) }
        MediaHub.forget()
        CallHub.lineOf = ::AndroidCalls
        CallHub.working = Dispatchers.IO
        BluetoothHub.radioOf = ::AndroidBluetooth
        BluetoothHub.reading = Dispatchers.IO
    }

    private fun start() { CallHub.start(first); idle() }

    @Test fun nothingGoesOn() {
        start()
        assertEquals(CallState.Idle, now.state)
        assertFalse(now.ringing || now.ongoing)
    }

    @Test fun aDeviceWithoutPhone() {
        line.exists = false
        start()
        assertEquals(CallState.Unavailable, now.state)
        assertEquals(0, line.listens)
    }

    @Test fun anIncomingCallWithItsName() {
        start()
        line.rings()
        assertEquals(CallState.Incoming, now.state)
        assertEquals("Asha", now.who)
        assertEquals("+911234", now.caller!!.number)
        assertTrue(now.canAnswer && now.canReject)
    }

    @Test fun theNumberMayComeBeforeTheRinging() {
        start()
        line.number("+911234")
        assertEquals(CallState.Idle, now.state)
        line.becomes(LineState.Ringing)
        assertEquals("Asha", now.who)
    }

    @Test fun anOldNumberIsNotGivenToTheNextCaller() {
        start()
        line.number("+911234")
        pass(2_500)
        line.becomes(LineState.Ringing)
        assertNull(now.caller)
        line.becomes(LineState.Idle)
        line.rings("+915555")
        line.becomes(LineState.Idle)
        line.becomes(LineState.Ringing)
        assertNull("nothing left of the call before", now.caller)
    }

    @Test fun aNumberWithoutContactIsShownAsItIs() {
        start()
        line.rings("+915555")
        assertEquals("+915555", now.who)
        assertNull(now.caller!!.name)
    }

    @Test fun aHiddenNumberIsAnUnknownCaller() {
        start()
        for (hidden in listOf(null, "", " ")) {
            line.rings(hidden)
            assertEquals("Unknown caller", now.who)
            assertNull(now.caller)
            line.becomes(LineState.Idle)
        }
        assertFalse("nobody looked for", "name" in line.did)
    }

    @Test fun withoutTheRightToKnowItIsNotCalledUnknown() {
        line.tellsCaller = false
        start()
        line.becomes(LineState.Ringing)
        assertEquals("Caller not shown", now.who)
        assertTrue(now.canAnswer)
    }

    @Test fun answeringWaitsForThePhone() {
        start()
        line.rings()
        CallHub.answer()
        idle()
        assertEquals(listOf("name", "answer"), line.did)
        assertEquals("not ahead of the phone", CallState.Incoming, now.state)
        assertEquals(CallWish.Answer, now.asked)
        line.becomes(LineState.OffHook)
        assertEquals(CallState.Active, now.state)
        assertEquals("Asha", now.who)
        assertNull(now.asked)
        pass(CallHub.PATIENCE_MS + 1)
        assertFalse(now.stuck)
    }

    @Test fun rejecting() {
        start()
        line.rings()
        CallHub.reject()
        idle()
        assertEquals("end", line.did.last())
        assertEquals(CallState.Incoming, now.state)
        line.becomes(LineState.Idle)
        assertEquals(CallState.Rejected, now.state)
        pass(CallHub.SHOWN_MS + 1)
        assertEquals(CallState.Idle, now.state)
        assertNull(now.caller)
    }

    @Test fun manyTapsAreOne() {
        start()
        line.rings()
        repeat(3) { CallHub.reject(); CallHub.answer() }
        idle()
        assertEquals(1, line.did.count { it == "end" })
        assertEquals(0, line.did.count { it == "answer" })
    }

    @Test fun aPhoneThatDoesNotReact() {
        start()
        line.rings()
        CallHub.answer()
        pass(CallHub.PATIENCE_MS + 1)
        assertTrue(now.stuck)
        assertNull("another try is possible", now.asked)
        assertTrue(now.ringing)
        line.becomes(LineState.Idle)
        assertEquals(CallState.NotAnswered, now.state)
        assertFalse(now.stuck)
    }

    @Test fun aPhoneThatRefusesAtOnce() {
        line.obeys = false
        start()
        line.rings()
        CallHub.reject()
        idle()
        assertTrue(now.stuck)
    }

    @Test fun missedOrRefusedElsewhere() {
        start()
        line.rings()
        line.becomes(LineState.Idle)
        assertEquals("not called rejected or missed", CallState.NotAnswered, now.state)
        assertEquals("Asha", now.who)
    }

    @Test fun answeredWithTheHeadset() {
        start()
        line.rings()
        line.becomes(LineState.OffHook)
        assertEquals(CallState.Active, now.state)
        assertFalse("the overlay is gone", now.ringing)
        assertFalse("answer" in line.did)
    }

    @Test fun anOutgoingCallAndItsEnd() {
        start()
        line.becomes(LineState.OffHook)
        assertEquals(CallState.Outgoing, now.state)
        CallHub.end()
        idle()
        assertEquals(CallWish.End, now.asked)
        line.becomes(LineState.Idle)
        assertEquals(CallState.Ended, now.state)
        pass(CallHub.SHOWN_MS + 1)
        assertEquals(CallState.Idle, now.state)
    }

    @Test fun aCallThatWasAlreadyOnHasNoDirection() {
        line.state = LineState.OffHook
        start()
        assertEquals(CallState.Active, now.state)
        assertNull(now.caller)
    }

    @Test fun aSecondCallCanBeAnsweredButNotRejectedHere() {
        start()
        line.rings()
        line.becomes(LineState.OffHook)
        line.rings("+915555")
        assertEquals("Second call", now.summary)
        assertTrue(now.canAnswer)
        assertFalse("it could end the first call", now.canReject)
        CallHub.reject()
        idle()
        assertFalse("end" in line.did)
        CallHub.answer()
        idle()
        line.becomes(LineState.OffHook)
        assertEquals("+915555", now.who)
    }

    @Test fun aSecondCallThatStopsLeavesNoWrongName() {
        start()
        line.rings()
        line.becomes(LineState.OffHook)
        line.rings("+915555")
        line.becomes(LineState.OffHook)
        assertEquals(CallState.Active, now.state)
        assertNull(now.caller)
    }

    @Test fun aSecondCallIsRecognisedAfterAReturn() {
        line.state = LineState.Ringing
        line.talking = true
        start()
        assertTrue(now.second)
        assertFalse(now.canReject)
    }

    @Test fun theSameNewsTwiceIsOneCall() {
        start()
        val seen = mutableListOf<CallNow>()
        line.rings()
        val before = now
        repeat(5) { line.rings(); seen += now }
        assertTrue(seen.all { it === before })
        assertEquals("looked up once", 1, line.did.count { it == "name" })
    }

    @Test fun quickChangesEndInTheRightState() {
        start()
        repeat(20) {
            line.rings("+9100$it")
            line.becomes(LineState.OffHook)
            line.becomes(LineState.Idle)
        }
        line.rings("+915555")
        assertEquals("+915555", now.who)
        // The end of the last call must not wipe the one that rings now.
        pass(CallHub.SHOWN_MS * 2)
        assertEquals(CallState.Incoming, now.state)
        line.becomes(LineState.Idle)
        pass(CallHub.SHOWN_MS + 1)
        assertEquals(CallState.Idle, now.state)
    }

    @Test fun aSlowNameDoesNotReachTheNextCaller() {
        val waiting = mutableListOf<Runnable>()
        CallHub.working = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) { waiting += block }
        }
        start()
        line.rings()
        line.becomes(LineState.Idle)
        line.rings("+915555")
        waiting.toList().forEach { it.run() }
        idle()
        assertEquals("+915555", now.who)
    }

    @Test fun thePermissionGivenAndTakenBack() {
        line.allowed = false
        start()
        assertEquals(CallState.NotAllowed, now.state)
        assertEquals("not even asked", 0, line.listens)
        line.allowed = true
        CallHub.check()
        assertEquals(CallState.Idle, now.state)
        line.rings()
        line.allowed = false
        CallHub.check()
        assertEquals(CallState.NotAllowed, now.state)
        assertNull(now.caller)
        assertFalse(line.heard)
    }

    @Test fun aRefusalWhileListening() {
        line.refusesToListen = true
        start()
        assertEquals(CallState.NotAllowed, now.state)
    }

    @Test fun seeingACallWithoutTheRightToAnswerIt() {
        line.canAnswer = false
        line.canEnd = false
        start()
        line.rings()
        CallHub.answer()
        CallHub.reject()
        idle()
        assertEquals(listOf("name"), line.did)
        line.canAnswer = true
        CallHub.check()
        assertTrue("the rider allowed it meanwhile", now.canAnswer)
        assertEquals("Asha", now.who)
    }

    @Test fun buttonsWithoutACallDoNothing() {
        start()
        CallHub.answer(); CallHub.reject(); CallHub.end()
        idle()
        assertEquals(emptyList<String>(), line.did)
    }

    @Test fun afterTheBackgroundNothingOldIsLeft() {
        start()
        line.rings()
        // Self Auto, another app or the phone's own screen comes to the front.
        CallHub.stop(first)
        assertFalse(line.heard)
        assertEquals(CallNow(), now)
        line.state = LineState.Idle
        start()
        assertEquals(CallState.Idle, now.state)
        pass(60_000)
        assertEquals(CallState.Idle, now.state)
    }

    @Test fun aCallThatStillRingsIsThereAfterTheReturn() {
        start()
        line.rings()
        CallHub.stop(first)
        start()
        assertEquals(CallState.Incoming, now.state)
        assertEquals("the number was missed, which is not hidden", "Caller not shown", now.who)
        CallHub.stop(first)
        line.state = LineState.OffHook
        start()
        assertEquals(CallState.Active, now.state)
    }

    @Test fun anOldScreenDoesNotSwitchOffTheNewOne() {
        CallHub.start(first)
        CallHub.start(second)
        CallHub.stop(first)
        assertTrue(line.heard)
        assertEquals("one listener for both", 1, line.listens)
        line.rings()
        assertTrue(now.ringing)
        CallHub.stop(second)
        assertFalse(line.heard)
    }

    @Test fun aTapThatIsStillWaitingDiesWithTheScreen() {
        start()
        line.rings()
        CallHub.answer()
        CallHub.stop(first)
        pass(CallHub.PATIENCE_MS * 2)
        assertEquals(CallNow(), now)
    }

    /** Android tells the music app itself to pause. The dashboard must neither help nor undo it. */
    @Test fun theMusicIsLeftAloneFromTheFirstRingToTheEnd() {
        MediaHub.start(first)
        val player = FakePlayer()
        MediaHub.follow(listOf(player))
        player.song("Song").plays()
        start()
        repeat(3) {
            line.rings()
            player.pauses(1_000)
            assertFalse(MediaHub.playing)
            CallHub.answer()
            idle()
            line.becomes(LineState.OffHook)
            line.becomes(LineState.Idle)
            pass(CallHub.SHOWN_MS + 1)
            assertFalse("not started by the dashboard", MediaHub.playing)
            // The music app goes on by itself, or not.
            player.plays(1_000)
            assertTrue(MediaHub.playing)
            assertEquals("Song", MediaHub.title)
        }
        assertEquals("no command at all", emptyList<String>(), player.did)
    }

    @Test fun musicThatWasPausedStaysPaused() {
        MediaHub.start(first)
        val player = FakePlayer()
        MediaHub.follow(listOf(player))
        player.song("Song").pauses()
        start()
        line.rings()
        CallHub.reject()
        idle()
        line.becomes(LineState.Idle)
        pass(10_000)
        assertFalse(MediaHub.playing)
        assertEquals(emptyList<String>(), player.did)
    }

    @Test fun aHeadsetThatComesAndGoesDoesNotChangeTheCall() {
        val radio = FakeRadio()
        BluetoothHub.radioOf = { radio }
        BluetoothHub.reading = Dispatchers.Main
        BluetoothHub.start(first)
        start()
        line.rings()
        val before = now
        assertNull(BluetoothHub.now.value.forCalls)
        radio.connected = listOf(link(1, "Speaker", "Speaker", BluetoothUse.Music))
        radio.tell()
        assertNull("connected for music is not connected for calls", BluetoothHub.now.value.forCalls)
        radio.connected = listOf(link(2, "Helmet", "Headset", BluetoothUse.Music, BluetoothUse.Calls))
        radio.tell()
        assertNotNull(BluetoothHub.now.value.forCalls)
        radio.connected = emptyList()
        radio.tell()
        assertNull(BluetoothHub.now.value.forCalls)
        assertTrue(now === before)
    }

    @Test fun nothingAboutTheCallerGetsIntoALog() {
        start()
        line.rings()
        assertFalse("$now", "1234" in "$now" || "Asha" in "$now")
    }
}
