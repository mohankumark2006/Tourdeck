package app.tourdeck.utils

import android.content.IntentFilter
import app.tourdeck.contract.KeyIntent

object IntentFilters {
    val keyEvent = IntentFilter(KeyIntent.action)
}