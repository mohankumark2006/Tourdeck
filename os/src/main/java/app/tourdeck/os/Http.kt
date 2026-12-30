package app.tourdeck.os

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** One question to a server. Android asks for a packed answer and unpacks it by itself. */
internal object Http {
    /** The services only answer apps that identify themselves. */
    const val APP = "TourDeck (Android)"

    class Answer(val code: Int, val body: String, private val headers: Map<String, String>) {
        fun header(name: String) = headers[name.lowercase()]
    }

    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): Answer = withContext(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpURLConnection
        if (connection is HttpsURLConnection) TourDeckOs.secureSockets()?.let { connection.sslSocketFactory = it }
        connection.setRequestProperty("User-Agent", APP)
        headers.forEach(connection::setRequestProperty)
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        coroutineScope {
            // Reading does not notice a cancelled request by itself. Closing the connection ends it.
            val closer = launch(start = CoroutineStart.UNDISPATCHED) {
                try { awaitCancellation() } finally { connection.disconnect() }
            }
            try {
                val code = connection.responseCode
                val stream = if (code < 400) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val told = connection.headerFields.entries.mapNotNull { (name, value) ->
                    // The status line has no name.
                    @Suppress("USELESS_ELVIS") val key = name ?: return@mapNotNull null
                    key.lowercase() to value.joinToString()
                }
                Answer(code, body, told.toMap())
            } finally {
                closer.cancel()
            }
        }
    }
}
