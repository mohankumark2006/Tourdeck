package app.tourdeck.os

/**
 * Every place a user can go to in TOUR DECK. There is no other list of them.
 *
 * A [page] is drawn by the dashboard. The others are screens of the app around it, which opens them through
 * [OsHost.open].
 */
enum class Destination(val label: String, val icon: Int, val page: Boolean = true, val inRail: Boolean = false) {
    Home("Home", R.drawable.os_ic_home, inRail = true),
    Navigation("Navigation", R.drawable.os_ic_navigate, inRail = true),
    Music("Music", R.drawable.os_ic_music, inRail = true),
    Apps("Apps", R.drawable.os_ic_apps, inRail = true),
    Settings("Settings", R.drawable.os_ic_settings, page = false, inRail = true),
    Phone("Phone", R.drawable.os_ic_phone),
    Weather("Weather", R.drawable.os_ic_cloud),
    Bluetooth("Bluetooth", R.drawable.os_ic_bluetooth),
    Trips("Trips", R.drawable.os_ic_route, page = false),
    Fuel("Fuel", R.drawable.os_ic_fuel, page = false),
    About("About", R.drawable.os_ic_info, page = false),
    SelfAuto("Self Auto", R.drawable.os_ic_car, page = false);

    /** Where Back leads from a page. The other screens lie on top of the one that opened them. */
    val parent: Destination?
        get() = when (this) {
            Phone -> Apps
            Navigation, Music, Apps, Weather, Bluetooth -> Home
            else -> null
        }

    val hasMap: Boolean get() = this == Home || this == Navigation

    /** The button of the rail that is lit. */
    val railItem: Destination get() = if (inRail) this else if (this == Bluetooth) Settings else parent ?: Home

    companion object {
        /** The page with this name. Home for a name nobody knows, such as one saved by an older version. */
        fun pageOf(name: String?): Destination = entries.firstOrNull { it.name == name && it.page } ?: Home
    }
}
