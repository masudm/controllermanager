package com.padpilot.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import com.padpilot.platform.AppLog
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.lsposed.hiddenapibypass.HiddenApiBypass
import kotlin.coroutines.resume

/**
 * Non-SDK Bluetooth calls. Each one may fail on any Android version — callers must treat
 * every result as "maybe" and fall back. Results are logged for reports.
 */
@SuppressLint("MissingPermission", "PrivateApi", "DiscouragedPrivateApi")
object HiddenBluetooth {
    /** Hidden constant BluetoothProfile.HID_HOST. */
    private const val PROFILE_HID_HOST = 4

    private var exempted = false

    /** Lift reflection restrictions for android.bluetooth (Android 9+). Harmless if it fails. */
    fun ensureExempt() {
        if (exempted || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        exempted = try {
            HiddenApiBypass.addHiddenApiExemptions("Landroid/bluetooth/")
        } catch (t: Throwable) {
            AppLog.w("Hidden", "exemption failed", t); false
        }
    }

    fun isConnected(device: BluetoothDevice): Boolean? = try {
        ensureExempt()
        BluetoothDevice::class.java.getMethod("isConnected").invoke(device) as? Boolean
    } catch (_: Throwable) { null }

    /** BluetoothDevice.removeBond(). Returns true if the call was accepted. */
    fun removeBond(device: BluetoothDevice): Result<Boolean> = runCatching {
        ensureExempt()
        BluetoothDevice::class.java.getMethod("removeBond").invoke(device) as Boolean
    }.onFailure { AppLog.w("Hidden", "removeBond failed", it.unwrap()) }

    /** BluetoothHidHost.connect/disconnect via a profile proxy. */
    suspend fun hidHost(context: Context, device: BluetoothDevice, connect: Boolean): Result<Boolean> {
        ensureExempt()
        val adapter = BluetoothAdapter.getDefaultAdapter() ?: return Result.failure(IllegalStateException("no adapter"))
        val proxy = withTimeoutOrNull(3000) {
            suspendCancellableCoroutine<BluetoothProfile?> { cont ->
                val ok = try {
                    adapter.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
                        override fun onServiceConnected(profile: Int, p: BluetoothProfile) { if (cont.isActive) cont.resume(p) }
                        override fun onServiceDisconnected(profile: Int) {}
                    }, PROFILE_HID_HOST)
                } catch (t: Throwable) { false }
                if (!ok && cont.isActive) cont.resume(null)
            }
        } ?: return Result.failure(IllegalStateException("HID host profile proxy unavailable"))
        return runCatching {
            val m = proxy.javaClass.getMethod(if (connect) "connect" else "disconnect", BluetoothDevice::class.java)
            m.invoke(proxy, device) as Boolean
        }.also {
            AppLog.i("Hidden", "HidHost.${if (connect) "connect" else "disconnect"} -> ${it.getOrNull() ?: it.exceptionOrNull()?.unwrap()}")
            try { adapter.closeProfileProxy(PROFILE_HID_HOST, proxy) } catch (_: Throwable) {}
        }
    }

    /** InputDevice.getBluetoothAddress() (hidden, Android 12+) to link an input device to its pairing. */
    fun inputDeviceAddress(device: android.view.InputDevice): String? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) HiddenApiBypass.addHiddenApiExemptions("Landroid/view/InputDevice;")
        android.view.InputDevice::class.java.getMethod("getBluetoothAddress").invoke(device) as? String
    } catch (_: Throwable) { null }

    private fun Throwable.unwrap(): Throwable =
        if (this is java.lang.reflect.InvocationTargetException) targetException ?: this else this
}
