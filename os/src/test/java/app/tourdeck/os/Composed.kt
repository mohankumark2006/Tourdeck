package app.tourdeck.os

import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi

/** Counts which of our own screens parts Compose works out again. It is the hook that Android Studio's own tracing uses. */
@OptIn(InternalComposeTracingApi::class)
internal object Composed {
    private val names = mutableListOf<String>()

    /** Runs [what] and returns how often each of our composables ran meanwhile, by its plain name. */
    fun during(what: () -> Unit): Map<String, Int> {
        names.clear()
        Composer.setTracer(object : CompositionTracer {
            override fun isTraceInProgress() = true
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) { names += info }
            override fun traceEventEnd() = Unit
        })
        try { what() } finally {
            Composer.setTracer(object : CompositionTracer {
                override fun isTraceInProgress() = false
                override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) = Unit
                override fun traceEventEnd() = Unit
            })
        }
        return names.filter { it.startsWith("app.tourdeck.") }.groupingBy {
            it.substringBefore(" (").substringBefore(".<anonymous>").substringAfterLast('.')
        }.eachCount()
    }
}
