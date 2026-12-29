package app.tourdeck.connection.self.launchers

import app.tourdeck.PhoneLink
import app.tourdeck.connection.self.SelfLauncher
import app.tourdeck.connection.self.SelfLauncherManager
import app.tourdeck.connection.self.SelfLauncherServices
import app.tourdeck.utils.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SelfLauncherV17_4(
    manager: SelfLauncherManager,
    services: SelfLauncherServices) : SelfLauncher(manager, services) {

    override val name = "v17.4+"

    override suspend fun run(): Boolean {
        // Call withContext directly, not on 'service'
        val success = withContext(Dispatchers.IO) {
            commManager.connect("127.0.0.1", 5277, expectedState = services.settingsRestart)
            commManager.isConnected
        }

        if (!success && !commManager.isConnected) {
            AppLog.w("SelfMode: Headunit Server (127.0.0.1:5277) is NOT running.")
            // The home screen explains it and offers the way there; nothing opens by itself.
            PhoneLink.onServerOff()
            return false
        }

        return true
    }
}
