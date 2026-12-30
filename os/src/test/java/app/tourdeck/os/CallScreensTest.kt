package app.tourdeck.os

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import app.tourdeck.os.design.DeckTextScale
import app.tourdeck.os.design.DeckTheme
import app.tourdeck.os.design.DeckType
import org.junit.Assert.*
import org.junit.Test

class CallScreensTest : DrawTest() {
    private val rings = CallNow(
        CallState.Incoming, Caller("+91 98450 12345", "Asha Rao"), tellsCaller = true, canAnswer = true, canReject = true, canEnd = true
    )
    private val did = mutableListOf<String>()
    private val helmet = link(1, "Helmet", "Headset", BluetoothUse.Music, BluetoothUse.Calls)

    /** In the size it has on a phone with 914 × 411 dp, unless said otherwise. */
    private fun card(name: String, now: CallNow, headset: BluetoothLink? = null, width: Float = 914f, height: Float = 411f, scale: Float = 1f): Shown {
        val layout = DeckLayout.of(width, height)
        return show("call-$name", (layout.call.width * 2).toInt(), (layout.call.height * 2).toInt()) {
            TextSize(scale) {
                DeckTheme(layout.unit) {
                    DeckTextScale(DeckType.MOST_ON_DASHBOARD) {
                        IncomingCall(now, headset, Modifier.fillMaxSize(), { did += "answer" }, { did += "reject" }, { did += "phone" })
                    }
                }
            }
        }
    }

    private fun ongoing(name: String, now: CallNow): Shown {
        val layout = DeckLayout.of(914f, 411f)
        return show("call-$name", (layout.weather.width * 2).toInt(), (layout.weather.height * 2).toInt()) {
            DeckTheme(layout.unit) { OngoingCall(now, Modifier.fillMaxSize(), { did += "end" }, { did += "phone" }) }
        }
    }

    private fun Shown.says(text: String) = assertTrue("$text in ${texts().map { it.first }}", texts().any { text in it.first })
    private fun Shown.silent(text: String) = assertFalse(text, texts().any { it.first == text })

    @Test fun nameNumberAndBothButtons() {
        val shown = card("incoming", rings, helmet)
        listOf("Incoming call", "Asha Rao", "+91 98450 12345", "Connected for calls: Helmet").forEach { shown.says(it) }
        shown.tap("Answer")
        shown.tap("Reject")
        assertEquals(listOf("answer", "reject"), did)
        shown.silent("Phone app")
    }

    @Test fun nobodyIsInvented() {
        card("unknown", rings.copy(caller = null, hidden = true)).says("Unknown caller")
        card("not-told", rings.copy(caller = null, tellsCaller = false)).says("Caller not shown")
        card("number", rings.copy(caller = Caller("+91 98450 12345"))).apply {
            assertEquals("the number once", 1, texts().count { "98450" in it.first })
        }
    }

    @Test fun onlyWhatThePhoneCanDo() {
        card("android8", rings.copy(canReject = false, canEnd = false)).apply {
            silent("Reject"); says("Answer"); says("only the phone app reject")
            tap("Phone app")
        }
        card("look-only", rings.copy(canAnswer = false, canReject = false, canEnd = false)).apply {
            silent("Answer"); silent("Reject"); says("with your headset")
            tap("Phone app")
        }
        assertEquals(listOf("phone", "phone"), did)
        card("second", rings.copy(second = true, canReject = false)).apply { says("Second call"); silent("Reject"); says("To refuse it") }
    }

    @Test fun whileThePhoneIsAskedNoButtonWorks() {
        val shown = card("asked", rings.copy(asked = CallWish.Answer))
        shown.tap("Answer")
        shown.tap("Reject")
        assertEquals(emptyList<String>(), did)
    }

    @Test fun aPhoneThatDoesNotReactLeadsToItsOwnScreen() {
        val shown = card("stuck", rings.copy(stuck = true))
        shown.says("did not react")
        shown.tap("Phone app")
        assertEquals(listOf("phone"), did)
    }

    @Test fun theButtonsAreLargeAndApart() {
        val shown = card("size", rings)
        val answer = shown.node("Answer").boundsInRoot
        val reject = shown.node("Reject").boundsInRoot
        listOf(answer, reject).forEach { assertTrue("$it", it.height >= 60 * 2 - 1 && it.width >= 80 * 2) }
        assertTrue(answer.left - reject.right >= 8 * 2)
    }

    @Test fun nothingIsCutOnSmallScreensAndWithLargeText() {
        val long = rings.copy(caller = Caller("+91 98450 12345", "Dr. Venkatesh Subramaniam"))
        listOf(914f to 411f, 740f to 360f, 640f to 360f, 1280f to 800f).forEach { (w, h) ->
            listOf(1f, 1.3f).forEach { scale ->
                listOf(long, long.copy(canReject = false), long.copy(stuck = true)).forEach { now ->
                    val shown = card("fit-${w.toInt()}-$scale-${now.canReject}-${now.stuck}", now, helmet, w, h, scale)
                    shown.texts().forEach { (text, laid) -> assertFalse("$text cut at $w × $h, $scale", cut(laid)) }
                    val buttons = shown.node("Answer").boundsInRoot
                    assertTrue(buttons.bottom <= shown.picture.height && buttons.right <= shown.picture.width)
                }
            }
        }
    }

    @Test fun aCallThatIsOn() {
        val on = CallNow(CallState.Active, rings.caller, true, canAnswer = true, canEnd = true)
        ongoing("active", on).apply { says("On a call"); says("Asha Rao"); tap("End") }
        assertEquals(listOf("end"), did)
        ongoing("outgoing", on.copy(state = CallState.Outgoing, caller = null)).says("Outgoing call")
        ongoing("no-end", on.copy(canEnd = false)).apply { silent("End"); tap("Phone app") }
        for ((state, words) in listOf(
            CallState.Ended to "Call ended", CallState.Rejected to "Call rejected", CallState.NotAnswered to "Not answered here"
        )) ongoing("$state", on.copy(state = state)).apply { says(words); silent("End"); silent("Phone app") }
    }

    @Test fun setupOffersOneThingAtATimeAndThenNothing() {
        fun setup(now: CallNow, canAsk: Boolean = true) = show("call-setup-${now.state}-${now.tellsCaller}-$canAsk", 800, 130) {
            DeckTheme { CallSetup(now, canAsk, onCalls = { did += "calls" }) { did += "caller" } }
        }
        setup(CallNow(CallState.NotAllowed)).tap("Show calls on the dashboard")
        val idle = CallNow(CallState.Idle, canAnswer = true)
        setup(idle).tap("Show who is calling")
        assertEquals(listOf("calls", "caller"), did)
        assertTrue("not in this build", setup(idle, false).texts().isEmpty())
        assertTrue(setup(idle.copy(tellsCaller = true)).texts().isEmpty())
        assertTrue(setup(CallNow(CallState.Unavailable)).texts().isEmpty())
    }

    @Test fun theReasonComesBeforeTheQuestion() {
        val shown = show("call-question", 1600, 700) {
            DeckTheme { CallQuestionDialog(CallQuestion.Caller, onNo = { did += "no" }) { did += "yes" } }
        }
        shown.says("does not read your call history")
        shown.tap("Not now")
        shown.tap("Continue")
        assertEquals(listOf("no", "yes"), did)
    }

    @Test fun aScreenReaderHearsWhoIsCalling() {
        val shown = card("spoken", rings)
        assertTrue(shown.nodes().any { it.config.getOrNull(SemanticsProperties.LiveRegion) != null })
        assertTrue(shown.nodes().any { it.config.getOrNull(SemanticsProperties.PaneTitle) == "Incoming call" })
    }
}
