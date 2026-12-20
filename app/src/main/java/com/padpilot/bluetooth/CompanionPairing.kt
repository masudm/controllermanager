package com.padpilot.bluetooth

import android.annotation.SuppressLint
import android.companion.AssociationInfo
import android.companion.AssociationRequest
import android.companion.BluetoothDeviceFilter
import android.companion.CompanionDeviceManager
import android.content.Context
import android.content.IntentSender
import android.os.Build
import androidx.annotation.RequiresApi
import com.padpilot.platform.AppLog
import com.padpilot.platform.SystemCapabilities
import java.util.concurrent.Executor
import java.util.regex.Pattern

/**
 * Companion Device Manager path. On Android 16+ an app may remove the pairing of a device it
 * associated with (CompanionDeviceManager.removeBond(associationId)), which is the only
 * official way for a normal app to "forget" a controller. So on those versions PadPilot
 * pairs through CDM; elsewhere it uses plain discovery.
 */
class CompanionPairing(private val context: Context, private val caps: SystemCapabilities) {
    private val prefs = context.getSharedPreferences("companion", Context.MODE_PRIVATE)

    /** Use CDM for pairing only where it buys us the official forget API. */
    val preferred: Boolean get() = caps.companionRemoveBondApi

    private val cdm: CompanionDeviceManager?
        get() = if (Build.VERSION.SDK_INT >= 26) context.getSystemService(CompanionDeviceManager::class.java) else null

    fun associationFor(address: String): Int? =
        prefs.getInt(address.uppercase(), -1).takeIf { it >= 0 }

    sealed interface Event {
        data class Chooser(val sender: IntentSender) : Event
        data class Associated(val address: String, val associationId: Int) : Event
        data class Failed(val reason: String) : Event
    }

    /** Starts a CDM association filtered by [namePattern]. */
    @RequiresApi(33)
    fun associate(namePattern: String?, onEvent: (Event) -> Unit) {
        val manager = cdm ?: return onEvent(Event.Failed("no companion device manager"))
        val filter = BluetoothDeviceFilter.Builder().apply {
            if (namePattern != null) setNamePattern(Pattern.compile(namePattern, Pattern.CASE_INSENSITIVE))
        }.build()
        val request = AssociationRequest.Builder().addDeviceFilter(filter).setSingleDevice(false).build()
        val executor = Executor { it.run() }
        manager.associate(request, executor, object : CompanionDeviceManager.Callback() {
            override fun onAssociationPending(intentSender: IntentSender) = onEvent(Event.Chooser(intentSender))
            override fun onAssociationCreated(info: AssociationInfo) {
                val mac = info.deviceMacAddress?.toString()?.uppercase()
                if (mac == null) { onEvent(Event.Failed("association has no address")); return }
                prefs.edit().putInt(mac, info.id).apply()
                AppLog.i("CDM", "associated ${BluetoothRepository.mask(mac)} id=${info.id}")
                onEvent(Event.Associated(mac, info.id))
            }
            override fun onFailure(error: CharSequence?) = onEvent(Event.Failed(error?.toString() ?: "cancelled"))
        })
    }

    /** CompanionDeviceManager.removeBond(int) — API 36, called reflectively so we compile on SDK 35. */
    @SuppressLint("MissingPermission")
    fun removeBond(associationId: Int): Boolean = if (Build.VERSION.SDK_INT < 36) false else try {
        val m = CompanionDeviceManager::class.java.getMethod("removeBond", Int::class.javaPrimitiveType)
        (m.invoke(cdm, associationId) as Boolean).also { AppLog.i("CDM", "removeBond($associationId) -> $it") }
    } catch (t: Throwable) {
        AppLog.w("CDM", "removeBond unavailable", t); false
    }
}
