package com.padpilot

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.IntentSender
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.lifecycleScope
import com.padpilot.platform.AppLog
import com.padpilot.ui.ActivityBridge
import com.padpilot.ui.LocalBridge
import com.padpilot.ui.MainScreen
import com.padpilot.ui.theme.PadPilotTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity(), ActivityBridge {
    override val graph: AppGraph get() = (application as PadPilotApp).graph

    private var permissionCallback: ((Boolean) -> Unit)? = null
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        val ok = res.values.all { it }
        AppLog.i("Perm", "bluetooth permissions -> $ok")
        graph.bluetooth.refreshBonded()
        permissionCallback?.invoke(ok); permissionCallback = null
    }
    private val enableBtLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        AppLog.i("BT", "enable request result ${it.resultCode}")
    }
    private var senderCallback: ((Boolean) -> Unit)? = null
    private val senderLauncher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        senderCallback?.invoke(it.resultCode == RESULT_OK); senderCallback = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val systemBars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(systemBars, systemBars)
        super.onCreate(savedInstanceState)
        setContent {
            CompositionLocalProvider(LocalBridge provides this) {
                PadPilotTheme { MainScreen() }
            }
        }
        if (BuildConfig.DEBUG && intent.getBooleanExtra("demo", false)) graph.input.startDemo(lifecycleScope)
        // Pointer capture lets the tester read controller touchpads directly while locked.
        lifecycleScope.launch {
            snapshotFlow { graph.inputLock.value }.collect { locked -> updatePointerCapture(locked) }
        }
    }

    override fun onResume() {
        super.onResume()
        graph.bluetooth.refreshBonded()
        graph.privileged.refresh()
        graph.input.refresh()
    }

    private fun updatePointerCapture(locked: Boolean) {
        if (Build.VERSION.SDK_INT < 26) return
        val v = window.decorView
        if (locked) {
            v.setOnCapturedPointerListener { _, e -> graph.input.onMotion(e) }
            v.post { v.requestPointerCapture() }
        } else {
            v.releasePointerCapture()
        }
    }

    // ---------------- input routing ----------------
    // RestrictedApi on super.dispatch*: a known lint false positive with ComponentActivity
    // (it sees androidx.core's KeyEventDispatcher overload); overriding Activity's is fine.

    private fun isController(device: InputDevice?) = device != null && graph.input.controllerFor(device.id) != null

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val fromController = graph.input.onKey(event)
        val locked = graph.inputLock.value
        if (locked && !fromController && event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP) graph.inputLock.value = false
            return true
        }
        if (locked && fromController) return true
        return super.dispatchKeyEvent(event)
    }

    @SuppressLint("RestrictedApi")
    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        val tracked = graph.input.onMotion(event)
        if (tracked && graph.inputLock.value) return true
        return super.dispatchGenericMotionEvent(event)
    }

    @SuppressLint("RestrictedApi")
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        // Controller touchpads acting as a mouse arrive here when pressed.
        if (isController(event.device)) {
            graph.input.onMotion(event)
            if (graph.inputLock.value) return true
        }
        return super.dispatchTouchEvent(event)
    }

    // ---------------- ActivityBridge ----------------

    override fun requestBluetoothPermissions(onResult: (Boolean) -> Unit) {
        if (graph.bluetooth.hasScanPermission()) { onResult(true); return }
        permissionCallback = onResult
        permissionLauncher.launch(graph.bluetooth.requiredPermissions())
    }

    override fun requestEnableBluetooth() {
        try {
            enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        } catch (e: SecurityException) {
            requestBluetoothPermissions { if (it) requestEnableBluetooth() }
        } catch (e: Exception) {
            AppLog.w("BT", "no enable screen", e)
        }
    }

    override fun launchIntentSender(sender: IntentSender, onResult: (Boolean) -> Unit) {
        senderCallback = onResult
        senderLauncher.launch(IntentSenderRequest.Builder(sender).build())
    }
}
