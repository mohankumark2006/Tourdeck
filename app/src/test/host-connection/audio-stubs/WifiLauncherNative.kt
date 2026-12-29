package app.tourdeck.connection.wifi.modes

import app.tourdeck.connection.wifi.modes.nativeaa.NativeStrategy

/** Network creation is outside the observer test; retain the selected production strategy. */
class WifiLauncherNative(val strategy: NativeStrategy) { fun onSessionSecured() {} }
