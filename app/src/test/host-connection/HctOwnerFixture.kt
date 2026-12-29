package hctowner

import kotlinx.coroutines.*
import java.util.concurrent.CopyOnWriteArrayList

class Notifications : CoroutineDispatcher() {
    val tasks = java.util.concurrent.ConcurrentLinkedQueue<Runnable>()
    override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) { tasks.add(block) }
    fun drain() { while (true) (tasks.poll() ?: return).run() }
}
class AapService {
    var isStopping = false
    var wirelessPausedForSettings = false
    val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    var wirelessRearmPendingForSettings = false
    val commManager = object : CancelRestart {}
    val wifiLauncherManager = RecordingLauncher()
    var releaseParked: () -> Unit = {}
    fun releaseParkedHct() = releaseParked()
    val carPlayWirelessManagerIfMade: CarPlayWirelessStub? = null
    val carPlayWirelessManager: CarPlayWirelessStub? = null
    companion object {
        var instance: AapService? = null
    }
    // STOP_WIRELESS
}
class CarPlayWirelessStub { fun close() = Unit; suspend fun start() = Unit }
object CarPlayNativeWiring { fun enabled(context: AapService) = false }
interface CancelRestart { fun cancelPendingSettingsRestart() = Unit }
class RecordingLauncher { var onStop: () -> Unit = {}; fun stop() = onStop() }
object Wireless { data class WifiVersionRequest(val tag: Int) }
interface HandshakeLink
interface ExternalModuleCarrier { val sendsWake: Boolean; fun requestWake(userAsked: Boolean); fun close() }
object AppLog { fun i(s: String) {}; fun w(s: String) {} }
object BluetoothPeerInventory { fun normalizeAddress(s: String): String? = s.takeIf { it.length == 17 } }
object HctWakePolicy { enum class Result { UNUSED } }
class HctAaCarrier(
    service: AapService, val openingRequest: () -> Wireless.WifiVersionRequest,
    val serve: suspend (HandshakeLink) -> Unit, val mayServe: () -> Boolean,
    val acceptPeer: (String) -> Boolean, val onPhoneEvidence: () -> Unit,
    val onUnavailable: (HctWakePolicy.Result?, () -> Boolean) -> Unit
) {
    companion object { val all = CopyOnWriteArrayList<HctAaCarrier>() }
    val requested = mutableListOf<String>()
    val ended = CompletableDeferred<Unit>()
    init { all.add(this) }
    suspend fun run() { ended.await() }
    val replacementGrants = mutableListOf<Boolean>()
    fun requestWakeFor(mac: String, allowReplacePending: Boolean, selected: () -> Unit): Boolean {
        requested.add(mac); replacementGrants.add(allowReplacePending); selected(); return true
    }
    fun close() { ended.complete(Unit) }
}
class HctRetainedChannel(link: HandshakeLink, scope: CoroutineScope) {
    companion object { lateinit var latest: HctRetainedChannel }
    init { latest = this }
    val peer = "11:22:33:44:55:66"
    var isOpen = true
    var isParked = false
    var canRetain = true
    val ended = CompletableDeferred<Unit>()
    fun lease(onReserved: () -> Unit = {}): HandshakeLink? {
        if (!isOpen) return null
        onReserved()
        isParked = false
        return object : HandshakeLink {}
    }
    suspend fun run() { ended.await() }
    fun park() { isParked = true }
    fun close() { isOpen = false; ended.complete(Unit) }
}
fun HandshakeLink.close() {}

fun main() = runBlocking {
    val service = AapService()
    val notifications = Notifications()
    val owner = HctWppOwner(service, notifications)
    var notices = 0
    var selected = 0
    var busy = false
    var prompt = false
    val served = CopyOnWriteArrayList<Int>()
    fun attach(tag: Int) = owner.attach({ Wireless.WifiVersionRequest(tag) },
        { served.add(tag); awaitCancellation() }, { true }, { true }, { notices++ }, { notices++ }, maySelect = { !busy })
    val first = attach(1)
    // Deliberately do not run Client.run: Main selection can precede its IO coroutine.
    check(first.requestWakeFor("11:22:33:44:55:66") { selected++ })
    val physical = HctAaCarrier.all.single()
    check(selected == 1 && physical.requested.size == 1)
    check(physical.replacementGrants == listOf(false))
    val runner = launch { first.run() }
    yield()
    check(HctAaCarrier.all.size == 1 && physical.requested.size == 1)
    val serving = launch { physical.serve(object : HandshakeLink {}) }
    withTimeout(2_000) { while (served.size < 1) delay(1) }
    owner.releaseParked() // Opening settings during active projection cannot disconnect it.
    check(HctRetainedChannel.latest.isOpen && !HctRetainedChannel.latest.isParked)
    owner.park()
    first.close()
    check(HctRetainedChannel.latest.isOpen)
    val second = attach(2)
    check(physical.openingRequest().tag == 2) // No closure retaining the old launcher.
    busy = true
    check(!second.requestWakeFor("11:22:33:44:55:66") { selected++ })
    check(selected == 1 && HctRetainedChannel.latest.isParked)
    busy = false
    check(second.requestWakeFor("11:22:33:44:55:66") { selected++ })
    check(selected == 2)
    withTimeout(2_000) { while (served.size < 2) delay(1) }
    check(HctAaCarrier.all.size == 1 && physical.requested.size == 1)
    first.close() // Retired client cannot close its replacement's physical owner.
    check(HctRetainedChannel.latest.isOpen)
    physical.onUnavailable(null) { true } // Queued for client 2; replacement must invalidate it.
    owner.close()
    val third = attach(3)
    check(third.requestWakeFor("11:22:33:44:55:66", allowReplacePending = true))
    check(HctAaCarrier.all.last().replacementGrants == listOf(true))
    physical.onUnavailable(null) { true } // A retired worker resumes after the replacement was installed.
    physical.onPhoneEvidence()
    notifications.drain()
    check(notices == 0)
    var currentFailure = true
    HctAaCarrier.all.last().onUnavailable(null) { currentFailure }
    currentFailure = false
    notifications.drain()
    check(notices == 0) // Same client, but a new AA event superseded the queued failure.
    HctAaCarrier.all.last().onUnavailable(null) { true }
    notifications.drain()
    check(notices == 1)
    val replacementServing = launch { HctAaCarrier.all.last().serve(object : HandshakeLink {}) }
    withTimeout(2_000) { while (3 !in served) delay(1) }
    owner.park(); third.close()
    check(HctRetainedChannel.latest.isOpen && HctRetainedChannel.latest.isParked)
    // The launcher is already detached when settings/explicit Wi-Fi cancellation arrives.
    service.wirelessPausedForSettings = true
    owner.releaseParked()
    check(!HctRetainedChannel.latest.isOpen)
    owner.releaseParked(); third.close() // Idempotent, with no retained client to find.
    owner.close(); replacementServing.join(); serving.join(); runner.join()

    // Stopping wireless from the app closes the channel for good.
    val fourth = attach(4)
    check(fourth.requestWakeFor("11:22:33:44:55:66"))
    val fourthServing = launch { HctAaCarrier.all.last().serve(object : HandshakeLink {}) }
    withTimeout(2_000) { while (4 !in served) delay(1) }
    service.wirelessPausedForSettings = false
    service.releaseParked = { owner.releaseParked() }
    service.wifiLauncherManager.onStop = { fourth.close() }
    check(HctRetainedChannel.latest.isOpen)
    service.stopWirelessForCommand(fromSettings = true)
    check(!HctRetainedChannel.latest.isOpen)
    owner.park(); fourth.close() // Later Exit cannot resurrect a channel closed by a stop.
    check(!HctRetainedChannel.latest.isOpen)
    fourthServing.join()
    owner.close(); service.serviceScope.cancel()
    println("PASS HCT owner: selection before run, single carrier, retained reuse, current opening callback and stale client close")
}
