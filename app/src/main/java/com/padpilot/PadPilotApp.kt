package com.padpilot

import android.app.Application
import androidx.compose.runtime.mutableStateOf
import com.padpilot.bluetooth.BluetoothRepository
import com.padpilot.bluetooth.BondManager
import com.padpilot.bluetooth.CompanionPairing
import com.padpilot.favourites.FavouritesRepository
import com.padpilot.input.GamepadInputTracker
import com.padpilot.platform.AppLog
import com.padpilot.platform.SystemCapabilities
import com.padpilot.privileged.PrivilegedManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Simple service container. Everything long-lived is created once here. */
class AppGraph(val app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val caps = SystemCapabilities.probe(app)
    val bluetooth = BluetoothRepository(app)
    val privileged = PrivilegedManager(app)
    val companion = CompanionPairing(app, caps)
    val bonds = BondManager(app, bluetooth, privileged, companion, caps)
    val input = GamepadInputTracker(app)
    val favourites = FavouritesRepository(app)

    /** When true, controller input only drives the tester (not the UI). */
    val inputLock = mutableStateOf(false)

    fun start() {
        AppLog.i("App", "start on ${caps.summary}")
        bluetooth.start()
        input.start()
        privileged.start()
        scope.launch { privileged.restore() }
    }
}

class PadPilotApp : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this).also { it.start() }
    }
}
