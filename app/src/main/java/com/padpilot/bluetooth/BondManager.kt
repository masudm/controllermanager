package com.padpilot.bluetooth

import android.bluetooth.BluetoothDevice
import android.content.Context
import com.padpilot.platform.AppLog
import com.padpilot.platform.SystemCapabilities
import com.padpilot.platform.SystemScreens
import com.padpilot.privileged.PrivBackend
import com.padpilot.privileged.PrivilegedManager
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

private const val BOND_TIMEOUT_MS = 45_000L
private const val BOND_RETRY_DELAY_MS = 1_000L

/** One way of doing something. Methods are tried in order until one works. */
interface Method {
    val id: String
    val label: String
    /** null = available; otherwise the reason it can't be used here. */
    fun unavailableReason(): String?
}

sealed interface Outcome {
    data object Done : Outcome
    data class Failed(val reason: String) : Outcome
    /** The user must finish it in a system screen; we keep watching for the result. */
    data class NeedsUser(val instruction: String) : Outcome
}

data class Attempt(val method: String, val outcome: String)

/**
 * Forget / connect / restart with automatic fallbacks, best method first:
 *
 *  Forget:  Companion Device API (Android 16+) → hidden removeBond → root helper
 *           → Shizuku helper → user does it in Bluetooth settings
 *  Connect: Android connects by itself → hidden HID-host connect → user does it in settings
 *  Restart: public enable/disable (≤ Android 12) → root/Shizuku → user toggles it
 */
class BondManager(
    private val context: Context,
    private val bt: BluetoothRepository,
    private val priv: PrivilegedManager,
    private val companion: CompanionPairing,
    private val caps: SystemCapabilities,
) {
    // ---------------- forget ----------------

    private inner class CompanionForget : Method {
        override val id = "companion"
        override val label = "Android's Companion Device API"
        override fun unavailableReason() = when {
            !caps.companionRemoveBondApi -> "needs Android 16+ with companion device support"
            else -> null
        }
        fun run(address: String): Outcome {
            val assoc = companion.associationFor(address) ?: return Outcome.Failed("not paired through PadPilot's companion flow")
            return if (companion.removeBond(assoc)) Outcome.Done else Outcome.Failed("removeBond(associationId) refused")
        }
    }

    private inner class HiddenForget : Method {
        override val id = "hidden-api"
        override val label = "Direct Bluetooth call"
        override fun unavailableReason(): String? = null // always worth a try; fails fast if blocked
        fun run(address: String): Outcome {
            val d = bt.remoteDevice(address) ?: return Outcome.Failed("no device")
            val r = HiddenBluetooth.removeBond(d)
            return when {
                r.getOrNull() == true -> Outcome.Done
                r.isFailure -> Outcome.Failed(r.exceptionOrNull()?.let { (it.cause ?: it).javaClass.simpleName } ?: "error")
                else -> Outcome.Failed("refused")
            }
        }
    }

    private inner class PrivilegedForget(val backend: PrivBackend) : Method {
        override val id = "priv-${backend.name.lowercase()}"
        override val label = backend.label
        override fun unavailableReason() = when (backend) {
            PrivBackend.ROOT -> if (priv.state.value.rootGranted) null else "root not enabled"
            PrivBackend.SHIZUKU -> if (priv.state.value.shizukuGranted) null else "Shizuku not running/allowed"
        }
        suspend fun run(address: String): Outcome {
            val r = priv.helper("unbond", address, backend = backend)
            return if (r.ok && r.out.contains("OK")) Outcome.Done else Outcome.Failed(r.out.ifBlank { r.err }.take(120))
        }
    }

    private inner class ManualForget : Method {
        override val id = "manual"
        override val label = "You, in Bluetooth settings"
        override fun unavailableReason(): String? = null
        fun run(name: String): Outcome {
            SystemScreens.openBluetoothSettings(context)
            return Outcome.NeedsUser(
                "Select \"$name\", then choose Forget / Unpair. Come back here when done; PadPilot is watching for it."
            )
        }
    }

    fun forgetMethods(): List<Method> = listOf(
        CompanionForget(), HiddenForget(), PrivilegedForget(PrivBackend.ROOT),
        PrivilegedForget(PrivBackend.SHIZUKU), ManualForget(),
    )

    /**
     * Forget [address]. Each automatic method is verified by watching the bond state; the
     * manual method returns NeedsUser and the caller should call [awaitUnbonded].
     */
    suspend fun forget(address: String, name: String, log: (Attempt) -> Unit = {}): Outcome {
        if (bt.bondState(address) == BluetoothDevice.BOND_NONE) return Outcome.Done
        for (m in forgetMethods()) {
            val reason = m.unavailableReason()
            if (reason != null) { log(Attempt(m.label, "skipped: $reason")); continue }
            val outcome = when (m) {
                is CompanionForget -> m.run(address)
                is HiddenForget -> m.run(address)
                is PrivilegedForget -> m.run(address)
                is ManualForget -> m.run(name)
                else -> Outcome.Failed("unknown")
            }
            if (outcome is Outcome.Done) {
                val gone = awaitUnbonded(address, 6_000)
                log(Attempt(m.label, if (gone) "worked" else "accepted, but the pairing is still there"))
                if (gone) { AppLog.i("Bond", "forgot via ${m.id}"); return Outcome.Done }
                continue
            }
            log(Attempt(m.label, when (outcome) {
                is Outcome.Failed -> "failed: ${outcome.reason}"
                is Outcome.NeedsUser -> "waiting for you"
                else -> ""
            }))
            if (outcome is Outcome.NeedsUser) return outcome
        }
        return Outcome.Failed("no method worked")
    }

    suspend fun awaitUnbonded(address: String, timeoutMs: Long): Boolean {
        if (bt.bondState(address) == BluetoothDevice.BOND_NONE) return true
        return withTimeoutOrNull(timeoutMs) {
            bt.bondEvents.first { it.address == address && it.state == BluetoothDevice.BOND_NONE }
            true
        } ?: (bt.bondState(address) == BluetoothDevice.BOND_NONE)
    }

    // ---------------- bond ----------------

    /** Returns the final bond state, or null on timeout. A failed first attempt often works the second time. */
    suspend fun bondWithRetry(address: String): Int? {
        if (bt.bondState(address) == BluetoothDevice.BOND_BONDED) return BluetoothDevice.BOND_BONDED
        val firstResult = attemptBond(address)
        if (firstResult != BluetoothDevice.BOND_NONE) return firstResult
        delay(BOND_RETRY_DELAY_MS)
        return attemptBond(address)
    }

    private suspend fun attemptBond(address: String): Int? = coroutineScope {
        // Undispatched: listening starts before createBond, so the result can't be missed.
        val result = async(start = CoroutineStart.UNDISPATCHED) {
            withTimeoutOrNull(BOND_TIMEOUT_MS) {
                bt.bondEvents.first { it.address == address && it.state != BluetoothDevice.BOND_BONDING }.state
            }
        }
        if (bt.bond(address)) return@coroutineScope result.await()
        result.cancel()
        BluetoothDevice.BOND_NONE
    }

    // ---------------- connect ----------------

    /**
     * After bonding most controllers connect on their own. If not, nudge the HID host
     * profile (hidden API), then leave it to the user.
     */
    suspend fun ensureConnected(address: String, isInputUp: () -> Boolean, log: (Attempt) -> Unit = {}): Outcome {
        repeat(16) { if (isInputUp()) return Outcome.Done; delay(500) }
        log(Attempt("Wait for Android", "no input device after 8 s"))
        val d = bt.remoteDevice(address)
        if (d != null) {
            val r = HiddenBluetooth.hidHost(context, d, connect = true)
            log(Attempt("HID connect", r.fold({ "returned $it" }, { "failed: ${it.javaClass.simpleName}" })))
            repeat(16) { if (isInputUp()) return Outcome.Done; delay(500) }
        }
        return Outcome.NeedsUser("It paired, but it isn't connecting.")
    }

    suspend fun disconnect(address: String): Boolean {
        val d = bt.remoteDevice(address) ?: return false
        return HiddenBluetooth.hidHost(context, d, connect = false).getOrNull() == true
    }

    // ---------------- restart bluetooth ----------------

    suspend fun restartBluetooth(log: (Attempt) -> Unit = {}): Outcome {
        val adapter = bt.adapter ?: return Outcome.Failed("no Bluetooth")
        if (caps.canToggleBluetoothDirectly) {
            try {
                @Suppress("DEPRECATION")
                if (adapter.disable()) {
                    waitFor { !bt.isEnabled() }
                    delay(1500)
                    @Suppress("DEPRECATION") adapter.enable()
                    if (waitFor { bt.isEnabled() }) { log(Attempt("Direct", "worked")); return Outcome.Done }
                }
            } catch (e: SecurityException) {
                log(Attempt("Direct", "denied"))
            }
        } else log(Attempt("Direct", "skipped: Android 13+ blocks apps from toggling Bluetooth"))

        if (priv.state.value.best != null) {
            val off = priv.exec("cmd bluetooth_manager disable || svc bluetooth disable")
            waitFor { !bt.isEnabled() }
            delay(1500)
            val on = priv.exec("cmd bluetooth_manager enable || svc bluetooth enable")
            if (waitFor { bt.isEnabled() }) { log(Attempt(priv.state.value.best!!.label, "worked")); return Outcome.Done }
            log(Attempt(priv.state.value.best!!.label, "failed: $off / $on"))
        }
        SystemScreens.openBluetoothSettings(context)
        return Outcome.NeedsUser("Turn Bluetooth off, wait 5 seconds, and turn it back on.")
    }

    private suspend fun waitFor(timeoutMs: Long = 8000, cond: () -> Boolean): Boolean =
        withTimeoutOrNull(timeoutMs) { while (!cond()) delay(250); true } ?: false

    fun describe(): List<Pair<String, String?>> = forgetMethods().map { it.label to it.unavailableReason() }
}
