package app.tourdeck

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.tourdeck.App
import app.tourdeck.R
import app.tourdeck.aap.AapProjectionActivity
import app.tourdeck.aap.AapService
import app.tourdeck.connection.CommManager.ConnectionState
import app.tourdeck.main.MainActivity
import app.tourdeck.os.Access
import app.tourdeck.os.Destination
import app.tourdeck.os.SelfAutoState
import app.tourdeck.utils.AppPermissions
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Self Auto. It connects at once when picked on the dashboard, and says plainly what is wrong when it cannot. */
class HomeActivity : TourScreen() {

    private enum class Screen { SAFETY, READY, CONNECTING, RETRYING, RUNNING, SERVER_OFF, FAILED, ENDED }

    private val comm by lazy { App.provide(this).commManager }
    private val settings by lazy { App.provide(this).settings }
    private var screen = Screen.READY
    private var autoStartPending = false
    private var askedToStart = false

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        Access.onAnswer(this, it)
        autoStart()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ConnectMode.prepare(this)
        setContentView(R.layout.tourdeck_home)
        findViewById<View>(R.id.td_main_action).setOnClickListener { onMainAction() }
        findViewById<View>(R.id.td_settings).setOnClickListener { Routes.open(this, Destination.Settings) }
        findViewById<View>(R.id.td_trips).setOnClickListener { Routes.open(this, Destination.Trips) }
        findViewById<View>(R.id.td_fuel).setOnClickListener { Routes.open(this, Destination.Fuel) }
        findViewById<View>(R.id.td_mode_phone).setOnClickListener { choose(ConnectMode.PHONE) }
        findViewById<View>(R.id.td_mode_usb).setOnClickListener { choose(ConnectMode.USB) }
        findViewById<View>(R.id.td_mode_wireless).setOnClickListener { choose(ConnectMode.WIRELESS) }

        // Only a tap on the dashboard connects by itself. Coming back here from Android Auto does not.
        // A recreation, for example during a permission question, goes on where it was.
        autoStartPending = savedInstanceState?.getBoolean(STATE_PENDING) ?: intent.getBooleanExtra(EXTRA_CONNECT, false)
        askedToStart = savedInstanceState?.getBoolean(STATE_ASKED) ?: false
        findViewById<View>(R.id.td_dashboard).setOnClickListener { leave() }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = leave()
        })
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(comm.connectionState, PhoneLink.problem) { state, problem -> screenFor(state, problem) }
                    .collect { show(it) }
            }
        }
        lifecycleScope.launch {
            // The trip goes on while this page is open.
            repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { showTrip(); delay(1000) } }
        }
    }

    /** Picked again on the dashboard while this page was still underneath. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_CONNECT, false)) autoStartPending = true
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putBoolean(STATE_PENDING, autoStartPending)
        out.putBoolean(STATE_ASKED, askedToStart)
    }

    override fun onResume() {
        super.onResume()
        SelfAuto.onPicked()
        showModes()
        if (autoStartPending && settings.hasAcceptedDisclaimer) askPermissionsThenStart()
    }

    override fun onDestroy() {
        super.onDestroy()
        // Nothing should keep running once the app is left without a session.
        if (isFinishing && !comm.isConnected && AapService.instance != null) {
            stopService(Intent(this, AapService::class.java))
        }
    }

    /** Brings the dashboard to the front itself: the Android Auto screen can be the one underneath. */
    private fun leave() {
        if (isFinishing) return
        Routes.open(this, Destination.Home)
        finish()
    }

    private fun screenFor(state: ConnectionState, problem: PhoneLink.Problem): Screen {
        val phone = ConnectMode.current(this) == ConnectMode.PHONE
        return when {
            !settings.hasAcceptedDisclaimer -> Screen.SAFETY
            else -> when (SelfAuto.stateOf(state, problem, phone)) {
                SelfAutoState.Connected -> Screen.RUNNING
                SelfAutoState.Reconnecting -> Screen.RETRYING
                SelfAutoState.ServerOff -> Screen.SERVER_OFF
                SelfAutoState.Failed -> Screen.FAILED
                SelfAutoState.Starting -> Screen.CONNECTING
                SelfAutoState.Disconnected -> Screen.ENDED
                SelfAutoState.Off ->
                    if (phone && askedToStart && state is ConnectionState.Error) Screen.FAILED else Screen.READY
            }
        }
    }

    private fun show(next: Screen) {
        screen = next
        val (title, detail, action) = when (next) {
            Screen.SAFETY -> Triple(R.string.td_safety_title, R.string.td_safety_detail, R.string.td_safety_action)
            Screen.CONNECTING -> Triple(R.string.td_connecting_title, R.string.td_connecting_detail, R.string.cancel)
            Screen.RETRYING -> Triple(R.string.td_retrying_title, R.string.td_retrying_detail, R.string.cancel)
            Screen.RUNNING -> Triple(R.string.td_running_title, R.string.td_running_detail, R.string.td_running_action)
            Screen.SERVER_OFF -> Triple(R.string.td_server_title, R.string.td_server_detail, R.string.td_server_action)
            Screen.FAILED -> Triple(R.string.td_failed_title, R.string.td_failed_detail, R.string.td_failed_action)
            Screen.READY, Screen.ENDED -> when (ConnectMode.current(this)) {
                ConnectMode.PHONE -> Triple(R.string.td_ready_title, R.string.td_ready_detail, R.string.td_ready_action)
                ConnectMode.USB -> Triple(R.string.td_usb_title, R.string.td_usb_detail, R.string.td_usb_action)
                ConnectMode.WIRELESS ->
                    Triple(R.string.td_wireless_title, R.string.td_wireless_detail, R.string.td_wireless_action)
            }
        }
        findViewById<TextView>(R.id.td_status_title).setText(if (next == Screen.ENDED) R.string.td_ended_title else title)
        findViewById<TextView>(R.id.td_status_detail).setText(detail)
        findViewById<TextView>(R.id.td_main_action).setText(action)
        // After a trip to Android Auto's settings the server is probably on, so offer the start again.
        findViewById<View>(R.id.td_try_again).apply {
            visibility = if (next == Screen.SERVER_OFF) View.VISIBLE else View.GONE
            setOnClickListener { start() }
        }
        findViewById<View>(R.id.td_progress).visibility =
            if (next == Screen.CONNECTING || next == Screen.RETRYING) View.VISIBLE else View.INVISIBLE
        val modes = next != Screen.SAFETY && next != Screen.RUNNING
        for (id in intArrayOf(R.id.td_mode_phone, R.id.td_mode_usb, R.id.td_mode_wireless)) {
            findViewById<View>(id).isEnabled = modes
        }
    }

    private fun onMainAction() {
        when (screen) {
            Screen.SAFETY -> {
                settings.hasAcceptedDisclaimer = true
                show(Screen.READY)
                askPermissionsThenStart()
            }
            Screen.CONNECTING, Screen.RETRYING -> cancel()
            Screen.RUNNING -> startActivity(AapProjectionActivity.intent(this))
            Screen.SERVER_OFF -> if (!openAndroidAutoSettings()) show(Screen.FAILED)
            Screen.READY, Screen.FAILED, Screen.ENDED -> start()
        }
    }

    private fun askPermissionsThenStart() {
        val missing = AppPermissions.toAsk(this, ConnectMode.current(this))
        if (missing.isEmpty()) autoStart() else permissions.launch(missing.toTypedArray())
    }

    /** Picking Self Auto is enough on the phone itself. Another phone is only looked for on request. */
    private fun autoStart() {
        if (!autoStartPending) return
        autoStartPending = false
        val now = screenFor(comm.connectionState.value, PhoneLink.problem.value)
        val onItsWay = now == Screen.CONNECTING || now == Screen.RETRYING
        if (ConnectMode.current(this) == ConnectMode.PHONE && !comm.isConnected && !onItsWay) start()
    }

    private fun start() {
        askedToStart = true
        when (ConnectMode.current(this)) {
            ConnectMode.PHONE -> {
                PhoneLink.onPicked()
                service(AapService.ACTION_START_SELF_MODE)
            }
            ConnectMode.USB -> openConnector(MainActivity.TOURDECK_USB)
            ConnectMode.WIRELESS -> openConnector(MainActivity.TOURDECK_WIRELESS)
        }
    }

    private fun cancel() {
        askedToStart = false
        PhoneLink.onStartedByUser()
        service(AapService.ACTION_STOP_SELF_MODE)
        service(AapService.ACTION_DISCONNECT)
        show(Screen.READY)
    }

    private fun choose(mode: ConnectMode) {
        if (mode == ConnectMode.current(this)) return
        if (screen == Screen.CONNECTING || screen == Screen.RETRYING) cancel()
        askedToStart = false
        PhoneLink.onStartedByUser()
        mode.apply(this)
        showModes()
        show(Screen.READY)
    }

    private fun showModes() {
        val current = ConnectMode.current(this)
        findViewById<View>(R.id.td_mode_phone).isSelected = current == ConnectMode.PHONE
        findViewById<View>(R.id.td_mode_usb).isSelected = current == ConnectMode.USB
        findViewById<View>(R.id.td_mode_wireless).isSelected = current == ConnectMode.WIRELESS
    }

    private fun showTrip() {
        Trip.load(this)
        fun set(id: Int, text: String) {
            val view = findViewById<TextView>(id)
            if (view.text.toString() != text) view.text = text
        }
        set(R.id.td_home_trip, TourPanel.distance(Trip.metres))
        set(R.id.td_home_trip_detail, getString(
            R.string.td_home_trip_detail, TourPanel.duration(this, Trip.movingMs), TourPanel.speedText(this, Trip.average)))
    }

    private fun openConnector(what: String) {
        // Warnings from earlier attempts say nothing about this one; new ones still show.
        settings.connectionIssueDismissedAtEpochMs = System.currentTimeMillis()
        startActivity(Intent(this, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_TOURDECK_CONNECT, what)
            .putExtra(MainActivity.EXTRA_FROM_TOURDECK, true))
    }

    private fun service(action: String) {
        ContextCompat.startForegroundService(this, Intent(this, AapService::class.java).setAction(action))
    }

    companion object {
        private const val EXTRA_CONNECT = "connect"
        private const val STATE_PENDING = "pending"
        private const val STATE_ASKED = "asked"

        /** One page only: a second one would stop the first one's connection when it closes. */
        fun intent(context: Context) = Intent(context, HomeActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        /** For when the user picks Self Auto. */
        fun connectIntent(context: Context) = intent(context).putExtra(EXTRA_CONNECT, true)
    }
}
