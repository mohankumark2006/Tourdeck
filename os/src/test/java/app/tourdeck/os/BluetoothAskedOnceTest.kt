package app.tourdeck.os

import android.Manifest
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowBluetoothAdapter

/** An Android that says yes to every kind and opens it only when the test says so. */
@Implements(BluetoothAdapter::class)
class SlowAdapter : ShadowBluetoothAdapter() {
    @Implementation
    override fun getProfileProxy(context: Context, listener: BluetoothProfile.ServiceListener, profile: Int): Boolean {
        asked.getOrPut(profile) { mutableListOf() } += listener
        return true
    }

    @Implementation
    override fun closeProfileProxy(profile: Int, proxy: BluetoothProfile?) { closed += profile to proxy }

    companion object {
        val asked = mutableMapOf<Int, MutableList<BluetoothProfile.ServiceListener>>()
        val closed = mutableListOf<Pair<Int, BluetoothProfile?>>()
    }
}

/** What Android was asked for stays with Android until it is given back, so nothing may be asked for twice. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 33, 36], shadows = [SlowAdapter::class])
class BluetoothAskedOnceTest {
    private val app = RuntimeEnvironment.getApplication()
    private val kind = BluetoothProfile.A2DP
    private val music = Shadow.newInstanceOf(BluetoothA2dp::class.java)

    @Before fun phone() {
        SlowAdapter.asked.clear()
        SlowAdapter.closed.clear()
        shadowOf(app).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT)
        shadowOf(app.getSystemService(BluetoothManager::class.java).adapter).setEnabled(true)
    }

    /** Answers what is still open, or the next test would take it over. */
    @After fun answer() = SlowAdapter.asked.forEach { (kind, all) -> all.forEach { it.onServiceConnected(kind, music) } }

    private fun visit() = AndroidBluetooth(app).also { it.listen { } }

    @Test fun aKindThatNeverOpensIsAskedForOnce() {
        repeat(5) { visit().letGo() }
        assertEquals("each kind once", setOf(1), SlowAdapter.asked.values.map { it.size }.toSet())
    }

    @Test fun theNextScreenGetsTheLateAnswer() {
        visit().letGo()
        val second = visit()
        SlowAdapter.asked.getValue(kind).single().onServiceConnected(kind, music)
        SlowAdapter.asked.getValue(BluetoothProfile.HEADSET).single().onServiceConnected(BluetoothProfile.HEADSET, music)
        assertNotNull("music and calls have answered", second.links())
        second.letGo()
        assertSame(music, SlowAdapter.closed.single { it.first == kind }.second)
    }

    @Test fun anAnswerThatNobodyWaitsForIsGivenBack() {
        visit().letGo()
        SlowAdapter.asked.getValue(kind).single().onServiceConnected(kind, music)
        assertSame(music, SlowAdapter.closed.single().second)
        visit().letGo()
        assertEquals("asked again", 2, SlowAdapter.asked.getValue(kind).size)
    }

    @Test fun aNewScreenReadsWhatIsAlreadyOpen() {
        val old = visit()
        listOf(kind, BluetoothProfile.HEADSET).forEach { SlowAdapter.asked.getValue(it).single().onServiceConnected(it, music) }
        val new = visit()
        assertNotNull(new.links())
        old.letGo()
        assertNotNull(new.links())
        new.letGo()
        assertEquals(2, SlowAdapter.closed.size)
    }

    @Test fun afterTheRadioWentOffItIsStillGivenBack() {
        val radio = visit()
        SlowAdapter.asked.getValue(kind).single().run { onServiceConnected(kind, music); onServiceDisconnected(kind) }
        radio.letGo()
        assertSame(music, SlowAdapter.closed.single().second)
    }

    @Test fun aScreenThatLeftLateTakesNothingFromTheNew() {
        val old = visit()
        val new = visit()
        SlowAdapter.asked.getValue(kind).single().onServiceConnected(kind, music)
        old.letGo()
        assertEquals("the new one still has it", 0, SlowAdapter.closed.size)
        new.letGo()
        assertEquals(1, SlowAdapter.closed.size)
    }
}
