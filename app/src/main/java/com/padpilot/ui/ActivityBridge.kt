package com.padpilot.ui

import android.content.IntentSender
import androidx.compose.runtime.staticCompositionLocalOf
import com.padpilot.AppGraph

/** Things only the Activity can do (permission dialogs, system result screens). */
interface ActivityBridge {
    val graph: AppGraph
    fun requestBluetoothPermissions(onResult: (Boolean) -> Unit)
    fun requestEnableBluetooth()
    fun launchIntentSender(sender: IntentSender, onResult: (Boolean) -> Unit)
}

val LocalBridge = staticCompositionLocalOf<ActivityBridge> { error("no bridge") }
