package app.tourdeck.os

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * Something Android Auto is told when it starts. The receiver owns and stores it; this only shows it on the Settings page.
 * [read] gives the place in [options], or -1 for a value that is not offered here.
 */
class ReceiverChoice(
    val title: String, val options: List<String>, private val default: Int, private val read: () -> Int,
    private val write: (Int) -> Unit
) {
    var chosen by mutableIntStateOf(read())
        private set

    fun choose(at: Int) {
        write(at)
        chosen = read()
    }

    fun reset() = choose(default)
}
