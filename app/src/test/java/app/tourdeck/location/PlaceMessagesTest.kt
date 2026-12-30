package app.tourdeck.location

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Who gets a message about a new place. Trip, dial and guidance do not depend on it: they are called directly. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28, 33, 36])
class PlaceMessagesTest {
    private val gps = GpsLocation(RuntimeEnvironment.getApplication())

    private fun messages(from: Long, seconds: Int) = (0 until seconds).count { gps.tells(from + it * 1_000L) }

    @Test fun withoutSelfAutoOnceAMinute() {
        assertTrue("the first place at once", gps.tells(5_000))
        assertEquals(2, messages(6_000, 120))
    }

    @Test fun selfAutoGetsEveryPlaceFromTheFirstSecond() {
        gps.tells(5_000)
        gps.serveSelfAuto(true)
        assertEquals(30, messages(6_000, 30))
        gps.serveSelfAuto(false)
        assertEquals(1, messages(36_000, 60))
    }
}
