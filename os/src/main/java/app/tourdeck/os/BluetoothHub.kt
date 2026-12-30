package app.tourdeck.os

import android.content.Context
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The phone's Bluetooth behind a small interface, so that tests can bring a made-up one. */
internal interface BluetoothRadio {
    val power: BluetoothPower
    val allowed: Boolean
    val soundDevice: Boolean
    val output: SoundOutput

    /** Calls [onChange] on the main thread whenever something may be different. */
    fun listen(onChange: () -> Unit)
    /** What is connected, or null when Android does not say. Asks another process, so never on the main thread. */
    fun links(): List<BluetoothLink>?
    fun letGo()
}

/**
 * The only place in the dashboard that knows Bluetooth. It looks and never acts: it does not search, pair, connect,
 * disconnect, switch the radio or touch the music. Android Auto has its own Bluetooth code in the app, which this neither
 * uses nor replaces.
 *
 * It works while a screen of TOUR DECK shows it. Afterwards everything is forgotten, so nothing old can be shown later.
 */
object BluetoothHub {
    private val state = MutableStateFlow(BluetoothNow())
    /** Tells only real changes: the same news twice is one. */
    val now: StateFlow<BluetoothNow> = state.asStateFlow()

    internal var radioOf: (Context) -> BluetoothRadio = ::AndroidBluetooth
    internal var reading: CoroutineDispatcher = Dispatchers.IO
    internal var clock: () -> Long = System::currentTimeMillis

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var radio: BluetoothRadio? = null
    private var job: Job? = null
    /** The screen this runs for. A new one can start before the old one stops. */
    private var owner: Any? = null

    fun start(from: Context) {
        owner = from
        // Also after a visit to Android's settings, where the permission may have changed.
        if (radio != null) return check()
        val radio = radioOf(from.applicationContext).also { radio = it }
        // The quick part at once, so that the header does not begin with a guess.
        state.value = quick(radio, BluetoothNow())
        // One connection brings several reports at the same time. Whatever comes while reading leads to one more look.
        val news = Channel<Unit>(Channel.CONFLATED)
        ask = { news.trySend(Unit) }
        job = scope.launch {
            for (one in news) {
                val before = quick(radio, state.value).also { state.value = it }
                val see = before.power == BluetoothPower.On && before.allowed
                val links = if (see) withContext(reading) { radio.links() } else null
                // Read again: the radio may have gone off meanwhile.
                state.value = quick(radio, state.value).let { if (see) it.with(links) else it }
            }
        }
        radio.listen(::check)
        check()
    }

    private var ask: () -> Unit = {}

    /** Looks again, for example after an answer about the permission. */
    fun check() = ask()

    fun stop(from: Context) {
        if (owner !== from) return
        owner = null
        ask = {}
        job?.cancel()
        job = null
        radio?.letGo()
        radio = null
        state.value = BluetoothNow()
    }

    private fun quick(radio: BluetoothRadio, old: BluetoothNow): BluetoothNow {
        val on = radio.power == BluetoothPower.On
        val new = old.copy(
            power = radio.power, allowed = radio.allowed, soundDevice = on && radio.soundDevice, output = radio.output
        )
        return when {
            // Without the radio there is no connection, whatever was reported last.
            new.power == BluetoothPower.Off -> new.with(emptyList())
            !on || !new.allowed -> new.copy(links = null, lost = null)
            // Just switched on: the empty list of before says nothing any more.
            old.power != BluetoothPower.On -> new.copy(links = null)
            else -> new
        }
    }

    private fun BluetoothNow.with(new: List<BluetoothLink>?): BluetoothNow {
        if (new == null) return copy(links = null)
        val gone = links.orEmpty().lastOrNull { old -> new.none { it.id == old.id } }
        return copy(
            links = new,
            lost = if (gone != null) BluetoothLost(gone, clock()) else lost?.takeIf { l -> new.none { it.id == l.device.id } }
        )
    }
}
