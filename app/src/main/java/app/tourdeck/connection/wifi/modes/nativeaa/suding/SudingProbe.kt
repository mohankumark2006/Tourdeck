package app.tourdeck.connection.wifi.modes.nativeaa.suding

import android.os.SystemClock
import app.tourdeck.connection.wifi.modes.nativeaa.hct.HctLocalSocket
import app.tourdeck.connection.wifi.modes.nativeaa.zjsocket.ZjSocketConnector
import app.tourdeck.connection.wifi.modes.nativeaa.zjsocket.ZjSocketPolicy
import app.tourdeck.utils.AppLog
import app.tourdeck.utils.ExternalBtPolicy
import java.io.File

/**
 * The connect answer for Suding's `/dev/socket/goc_rfcom` RFCOMM socket.
 *
 * [answer] is the only read a UI path may make and never connects; [measure] connects and closes
 * immediately without writing any bytes (so `sdsdk816` observes EOF and exits the client thread
 * cleanly without attempting an outbound iAP2 connection), running on the IO dispatcher at bring-up.
 */
object SudingProbe {

    @Volatile private var verdict: ZjSocketPolicy.Verdict? = null
    @Volatile private var connectedPath: String? = null

    private fun exists(path: String): Boolean = try { File(path).exists() } catch (e: Exception) { false }

    /** False when the control node or socket file is absent, else the cached answer; null = unmeasured. */
    fun answer(): Boolean? {
        if (!exists(ExternalBtPolicy.SUDING_CONTROL_NODE) ||
            ExternalBtPolicy.SUDING_SOCKET_PATHS.none { exists(it) }
        ) {
            return false
        }
        return SudingPolicy.cachedAnswer(verdict, SystemClock.elapsedRealtime())
    }

    /** The socket the carrier dials: the one that connected, else the first present, else the first. */
    fun path(): String = connectedPath
        ?: ExternalBtPolicy.SUDING_SOCKET_PATHS.firstOrNull { exists(it) }
        ?: ExternalBtPolicy.SUDING_SOCKET_PATHS.first()

    /** Connects once per path, closes at once without writing, caches the answer and logs one line. */
    fun measure(): ZjSocketPolicy.Probe {
        var detail: String? = null
        val result = SudingPolicy.probe(
            controlNodeExists = exists(ExternalBtPolicy.SUDING_CONTROL_NODE),
            socketPaths = ExternalBtPolicy.SUDING_SOCKET_PATHS,
            exists = ::exists
        ) { path ->
            val attempt = ZjSocketConnector.connect(path, SudingPolicy.CONNECT_DEADLINE_MS)
            detail = attempt.detail
            attempt.socket?.let { HctLocalSocket.close(it) }
            attempt.outcome
        }
        val connects = SudingPolicy.connects(result.outcome)
        verdict = ZjSocketPolicy.Verdict(connects, SystemClock.elapsedRealtime())
        connectedPath = result.path.takeIf { connects }
        val shown = result.path ?: ExternalBtPolicy.SUDING_RFCOMM_SOCKET
        AppLog.i("NativeAA: [Suding] probe $shown: ${result.outcome}" + (detail?.let { " ($it)" } ?: ""))
        return result
    }

    /** A fresh arming keeps a positive answer and asks a negative one again. */
    fun beginArming() {
        if (!SudingPolicy.keptAtArming(verdict)) forgetNegative()
    }

    fun forgetNegative() {
        if (verdict?.connects == false) verdict = null
    }
}
