package app.tourdeck.os

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings

/** What the user allows, and what is left to do after a no. */
internal object Access {
    private fun prefs(context: Context) = context.getSharedPreferences("access", Context.MODE_PRIVATE)

    fun has(context: Context, permission: String) =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    /** Remembers which questions were answered. An interrupted one comes back empty and was not. */
    fun onAnswer(context: Context, answer: Map<String, Boolean>) {
        if (answer.isEmpty()) return
        prefs(context).edit().apply { answer.keys.forEach { putBoolean(it, true) } }.apply()
    }

    fun wasAnswered(context: Context, permission: String) = prefs(context).getBoolean(permission, false)

    /** After repeated refusals Android shows no question any more. Then only its own settings page helps. */
    fun onlyInSettings(activity: Activity, permission: String) = !has(activity, permission) &&
        wasAnswered(activity, permission) && !activity.shouldShowRequestPermissionRationale(permission)

    fun openSettings(context: Context) = context.tryOpen(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    )
}

/** Not every phone has every page of Android's settings. */
internal fun Context.tryOpen(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}
