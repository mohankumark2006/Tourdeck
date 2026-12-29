package app.tourdeck.connection.self

import app.tourdeck.App

abstract class SelfLauncher(
    val manager: SelfLauncherManager,
    val services: SelfLauncherServices
) {

    val commManager
        get() = App.provide(services.aap).commManager

    abstract val name: String

    abstract suspend fun run(): Boolean
}
