package app.tourdeck.utils

/** Keeps the log useful for finding a fault without telling whose phone, network or device it was. */
object LogPrivacy {
    private val hardwareAddress = Regex("(?<![0-9A-Fa-f:])(?:[0-9A-Fa-f]{2}:){4}([0-9A-Fa-f]{2}:[0-9A-Fa-f]{2})(?![0-9A-Fa-f:])")

    /** New with every start, so the marks of two logs cannot be compared, nor guessed from a list of names. */
    private val salt = java.security.SecureRandom().nextLong()

    /** Leaves the last two parts of a Bluetooth or Wi-Fi address, enough to tell two devices apart. */
    fun hideAddresses(text: String): String =
        if (text.indexOf(':') < 0) text else hardwareAddress.replace(text, "**:$1")

    /** The same name always gets the same mark while the app runs. */
    fun mark(name: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest("$salt$name".toByteArray())
        return "#%02x%02x".format(digest[0], digest[1])
    }
}

/** For the name of a device or a network inside a log line. */
fun String?.forLog(): String = if (isNullOrEmpty()) "(no name)" else LogPrivacy.mark(this)
