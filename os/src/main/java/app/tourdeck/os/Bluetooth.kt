package app.tourdeck.os

/** The radio itself. That it is on says nothing about devices. */
enum class BluetoothPower { Missing, Off, On, Unknown }

/** What can be said about Bluetooth as a whole. Each one is something Android has reported. */
enum class BluetoothState { Unavailable, Off, NotAllowed, Unknown, NoDevice, Connected }

/** What a device is connected for right now. Android calls these profiles. */
enum class BluetoothUse(val label: String) {
    Music("music"), Calls("calls"), LeAudio("LE Audio"), HearingAid("hearing aid"), Data("data")
}

/** Where music comes out. Something else than a connected device: a headset for calls alone plays no music. */
enum class SoundOutput(val label: String) {
    Bluetooth("Bluetooth"), Wired("Headphones or cable"), Speaker("Phone speaker"), Other("Another output"), Unknown("Not known")
}

/** One device that is connected, not only paired. */
data class BluetoothLink(
    /** Tells two devices apart. Never shown and never written down, because it is the address. */
    internal val id: Any,
    /** Null when the device or Android gives none. */
    val name: String?,
    /** "Headset", "Car"; null when the device does not say. */
    val kind: String?,
    val uses: Set<BluetoothUse>,
) {
    /** Without its name where the rider does not want names on the screen. */
    val title get() = shownName ?: kind ?: if (name == null) "Unnamed device" else "Bluetooth device"

    val shownName get() = name?.takeIf { DeckSettings.deviceNames.value }

    /** Without the address. */
    override fun toString() = "BluetoothLink($uses)"
}

/** A device that was connected while TOUR DECK was looking, and is not any more. */
data class BluetoothLost(val device: BluetoothLink, val at: Long)

data class BluetoothNow(
    val power: BluetoothPower = BluetoothPower.Unknown,
    /** Android lets the app see which devices are connected. */
    val allowed: Boolean = false,
    /** Null as long as Android has not said. An empty list means that there is none. */
    val links: List<BluetoothLink>? = null,
    /** A Bluetooth device that can play sound is there. Android tells this without a permission, but not which one. */
    val soundDevice: Boolean = false,
    val output: SoundOutput = SoundOutput.Unknown,
    val lost: BluetoothLost? = null,
) {
    val state: BluetoothState
        get() = when {
            power == BluetoothPower.Missing -> BluetoothState.Unavailable
            power == BluetoothPower.Off -> BluetoothState.Off
            power == BluetoothPower.Unknown -> BluetoothState.Unknown
            soundDevice || !links.isNullOrEmpty() -> BluetoothState.Connected
            !allowed -> BluetoothState.NotAllowed
            links == null -> BluetoothState.Unknown
            else -> BluetoothState.NoDevice
        }

    /** One line for the header, Settings and the page. It never says more than [state] knows. */
    val summary: String
        get() = when (state) {
            BluetoothState.Unavailable -> "No Bluetooth on this phone"
            BluetoothState.Off -> "Bluetooth is off"
            BluetoothState.NotAllowed -> "Bluetooth is on"
            BluetoothState.Unknown -> "Bluetooth state not known"
            BluetoothState.NoDevice -> "No device connected"
            BluetoothState.Connected -> links.orEmpty().let {
                when (it.size) {
                    0 -> "Sound device connected"
                    1 -> "${it[0].title} connected"
                    else -> "${it.size} devices connected"
                }
            }
        }

    /** The place music goes to, with its name only where there can be no mix-up. */
    val outputName: String
        get() = links.orEmpty().filter { BluetoothUse.Music in it.uses || BluetoothUse.LeAudio in it.uses }.singleOrNull()?.shownName
            .takeIf { output == SoundOutput.Bluetooth } ?: output.label
}
