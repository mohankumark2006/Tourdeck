package app.tourdeck.main

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import app.tourdeck.App
import app.tourdeck.aap.AapProjectionActivity
import app.tourdeck.automation.AutomationCommandPolicy
import app.tourdeck.automation.AutomationEffectRunner
import app.tourdeck.automation.IntentExtras
import app.tourdeck.contract.HeadUnitCommand
import app.tourdeck.utils.AppLog
import app.tourdeck.utils.DisplayTargets
import app.tourdeck.utils.ScreenPower
import app.tourdeck.utils.Settings
import org.json.JSONObject

/**
 * Handles the shortcuts on the app's icon, sharing every decision and action with `AutomationReceiver`. It exists because
 * those can only target an activity, and because the Self Mode pre-launch below needs a foreground window. No other app
 * can open it.
 */
class AutomationActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Invisible activity
        window.setBackgroundDrawableResource(android.R.color.transparent)

        val action = intent.action
        AppLog.i("AutomationActivity: $action")
        if (action != null) runCommand(action)

        finish()
    }

    private fun runCommand(action: String) {
        val effects = AutomationCommandPolicy.effectsFor(
            action,
            IntentExtras(intent),
            AutomationCommandPolicy.State(
                externalConfigAllowed = App.provide(this).settings.allowExternalConfiguration,
                screenOffGranted = ScreenPower.hasLockGrant(this)
            )
        )
        AutomationEffectRunner.run(this, effects, JSONObject())

        if (action == HeadUnitCommand.ACTION_START_SELF_MODE) preLaunchProjection()
    }

    /**
     * [FIX] Launch the projection now, while this activity still has a foreground window: Android 10+
     * silently blocks the background launch AapService would otherwise make once the Self Mode
     * handshake finishes, leaving the user at the launcher. This is the one thing a broadcast cannot
     * do, and the reason this activity is more than a second spelling of the receiver.
     */
    private fun preLaunchProjection() {
        try {
            startActivity(
                AapProjectionActivity.intent(this).apply {
                    addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                    // The session starts after this, so the screen must not take itself for stale.
                    putExtra(AapProjectionActivity.EXTRA_EXPECT_SESSION, true)
                },
                DisplayTargets.projectionLaunchOptions(this, Settings(this)),
            )
        } catch (e: Exception) {
            AppLog.w("AutomationActivity: Could not pre-launch AapProjectionActivity: ${e.message}")
        }
    }
}
