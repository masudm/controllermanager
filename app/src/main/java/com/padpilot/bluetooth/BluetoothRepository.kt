package com.padpilot.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.padpilot.controllers.ControllerCatalog
import com.padpilot.input.ConnectedController
import com.padpilot.platform.AppLog
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class FoundDevice(
    val address: String,
    val name: String?,
    val rssi: Int?,
    val isGamepadClass: Boolean,
    val isLowEnergy: Boolean,
    val profileId: String?,
) {
    val label get() = name ?: address
}

data class BondedDevice(
    val address: String,
    val name: String?,
    val isGamepadClass: Boolean,
    val profileId: String?,
    val connected: Boolean?,
) {
    val label get() = name ?: address
}

/**
 * The pairings that belong to one input device. Android 11 and older don't expose an input
 * device's Bluetooth address, so several same-name controllers can be indistinguishable and
 * more than one result is possible.
 */
fun matchingPairings(bonded: List<BondedDevice>, address: String?, name: String): List<BondedDevice> {
    if (address != null) return bonded.filter { it.address.equals(address, ignoreCase = true) }
    val sameName = bonded.filter { it.name == name }
    return sameName.filter { it.connected == true }.ifEmpty { sameName }
}

/** Addresses of the pairings that [controllers] are using right now. */
fun addressesInUse(bonded: List<BondedDevice>, controllers: List<ConnectedController>): Set<String> =
    controllers.flatMap { matchingPairings(bonded, it.bluetoothAddress, it.name) }.map { it.address }.toSet()

data class BondEvent(val address: String, val name: String?, val state: Int, val previous: Int)

data class BluetoothState(
    val available: Boolean = false,
    val enabled: Boolean = false,
    val discovering: Boolean = false,
    val found: Map<String, FoundDevice> = emptyMap(),
    val bonded: List<BondedDevice> = emptyList(),
    val connectedAddresses: Set<String> = emptySet(),
    val pairingRequest: String? = null,
    /**
     * Unpaired devices that keep connecting and dropping within a second, address to name.
     * Usually the controller remembers an old pairing that this device has deleted.
     */
    val reconnectLoops: Map<String, String> = emptyMap(),
)

/**
 * Wraps the public Bluetooth API and its broadcasts. Everything here works for a normal app;
 * anything needing hidden APIs or privileges lives in [BondManager].
 */
@SuppressLint("MissingPermission")
class BluetoothRepository(private val context: Context) {
    val adapter: BluetoothAdapter? = context.getSystemService(BluetoothManager::class.java)?.adapter

    private val _state = MutableStateFlow(BluetoothState(available = adapter != null))
    val state: StateFlow<BluetoothState> = _state.asStateFlow()

    private val _bondEvents = MutableSharedFlow<BondEvent>(extraBufferCapacity = 32)
    val bondEvents: SharedFlow<BondEvent> = _bondEvents.asSharedFlow()

    private var leScanning = false

    private val connectedSince = HashMap<String, Long>()
    private val quickDrops = HashMap<String, MutableList<Long>>()

    // ---------- permissions ----------

    fun requiredPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

    fun hasScanPermission(): Boolean = requiredPermissions().all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    fun hasConnectPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED

    // ---------- lifecycle ----------

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val s = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                    AppLog.i("BT", "adapter state $s")
                    _state.update { it.copy(enabled = s == BluetoothAdapter.STATE_ON) }
                    if (s == BluetoothAdapter.STATE_ON) refreshBonded()
                }
                BluetoothAdapter.ACTION_DISCOVERY_STARTED -> _state.update { it.copy(discovering = true) }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> _state.update { it.copy(discovering = leScanning) }
                BluetoothDevice.ACTION_FOUND, BluetoothDevice.ACTION_NAME_CHANGED -> {
                    val device = intent.device() ?: return
                    val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE)
                        .takeIf { it != Short.MIN_VALUE }?.toInt()
                    onFound(device, rssi, intent.getStringExtra(BluetoothDevice.EXTRA_NAME))
                }
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                    val device = intent.device() ?: return
                    val st = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR)
                    val prev = intent.getIntExtra(BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE, BluetoothDevice.ERROR)
                    val name = safeName(device)
                    AppLog.i("BT", "bond ${mask(device.address)} ${name ?: ""}: $prev -> $st")
                    _bondEvents.tryEmit(BondEvent(device.address, name, st, prev))
                    if (st == BluetoothDevice.BOND_BONDED) forgetReconnectLoop(device.address)
                    refreshBonded()
                }
                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    val d = intent.device() ?: return
                    AppLog.i("BT", "ACL connected ${mask(d.address)} ${safeName(d) ?: ""}")
                    connectedSince[d.address] = System.currentTimeMillis()
                    _state.update { it.copy(connectedAddresses = it.connectedAddresses + d.address) }
                    refreshBonded()
                }
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    val d = intent.device() ?: return
                    AppLog.i("BT", "ACL disconnected ${mask(d.address)}")
                    noteDisconnect(d)
                    _state.update { it.copy(connectedAddresses = it.connectedAddresses - d.address) }
                    refreshBonded()
                }
                BluetoothDevice.ACTION_PAIRING_REQUEST -> {
                    val d = intent.device() ?: return
                    AppLog.i("BT", "pairing request from ${safeName(d) ?: mask(d.address)}")
                    _state.update { it.copy(pairingRequest = d.address) }
                }
            }
        }
    }

    fun start() {
        val f = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothDevice.ACTION_NAME_CHANGED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothDevice.ACTION_PAIRING_REQUEST)
        }
        ContextCompat.registerReceiver(context, receiver, f, ContextCompat.RECEIVER_EXPORTED)
        _state.update { it.copy(enabled = isEnabled()) }
        refreshBonded()
    }

    fun isEnabled(): Boolean = try { adapter?.isEnabled == true } catch (e: SecurityException) { false }

    // ---------- discovery ----------

    /**
     * Classic inquiry and a full-duty LE scan take radio time from connected controllers and can make
     * them time out: [lowEnergyOnly] skips the inquiry, [shareRadio] lowers the LE duty cycle.
     */
    fun startDiscovery(lowEnergyOnly: Boolean, shareRadio: Boolean): Boolean {
        val a = adapter ?: return false
        if (!hasScanPermission()) return false
        _state.update { it.copy(found = emptyMap()) }
        return try {
            if (a.isDiscovering) a.cancelDiscovery()
            val lowEnergyStarted = startLeScan(shareRadio)
            if (lowEnergyOnly && lowEnergyStarted) return true
            startClassicDiscovery(a)
        } catch (e: SecurityException) {
            AppLog.w("BT", "startDiscovery denied", e); false
        }
    }

    private fun startClassicDiscovery(adapter: BluetoothAdapter): Boolean {
        val started = adapter.startDiscovery()
        AppLog.i("BT", "startDiscovery -> $started")
        return started
    }

    fun stopDiscovery() {
        try { adapter?.cancelDiscovery() } catch (_: SecurityException) {}
        stopLeScan()
        _state.update { it.copy(discovering = false, found = emptyMap()) }
    }

    /** Extra LE scan: catches Low Energy controllers that classic discovery misses on some stacks. */
    private val leCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            onFound(result.device, result.rssi, result.scanRecord?.deviceName, forceLe = true)
        }

        override fun onScanFailed(errorCode: Int) {
            AppLog.w("BT", "LE scan failed: $errorCode")
            leScanning = false
            val classicStarted = try {
                adapter?.let { startClassicDiscovery(it) } == true
            } catch (e: SecurityException) {
                AppLog.w("BT", "startDiscovery denied", e); false
            }
            if (!classicStarted) _state.update { it.copy(discovering = false) }
        }
    }

    private fun startLeScan(shareRadio: Boolean): Boolean {
        stopLeScan()
        val scanner = adapter?.bluetoothLeScanner ?: return false
        val scanMode = if (shareRadio) ScanSettings.SCAN_MODE_BALANCED else ScanSettings.SCAN_MODE_LOW_LATENCY
        return try {
            val settings = ScanSettings.Builder().setScanMode(scanMode).build()
            scanner.startScan(null, settings, leCallback)
            leScanning = true
            _state.update { it.copy(discovering = true) }
            AppLog.i("BT", "LE scan started, mode $scanMode")
            true
        } catch (e: Exception) {
            AppLog.w("BT", "LE scan unavailable", e)
            false
        }
    }

    private fun stopLeScan() {
        if (!leScanning) return
        try { adapter?.bluetoothLeScanner?.stopScan(leCallback) } catch (_: Exception) {}
        leScanning = false
    }

    private fun onFound(device: BluetoothDevice, rssi: Int?, nameHint: String?, forceLe: Boolean = false) {
        val name = nameHint ?: safeName(device)
        val gamepad = isGamepadClass(device)
        // LE scan reports everything nearby (TVs, phones, beacons) — keep only plausible controllers.
        val profile = ControllerCatalog.identify(name)
        if (forceLe && !gamepad && profile == null) return
        if (forceLe && name == null) return
        val type = try { device.type } catch (_: SecurityException) { BluetoothDevice.DEVICE_TYPE_UNKNOWN }
        val fd = FoundDevice(
            address = device.address,
            name = name,
            rssi = rssi,
            isGamepadClass = gamepad,
            isLowEnergy = forceLe || type == BluetoothDevice.DEVICE_TYPE_LE,
            profileId = profile?.id,
        )
        _state.update { s ->
            val old = s.found[fd.address]
            val merged = if (old != null) fd.copy(name = fd.name ?: old.name, rssi = fd.rssi ?: old.rssi) else fd
            s.copy(found = s.found + (fd.address to merged))
        }
    }

    // ---------- bonding ----------

    fun bond(address: String): Boolean {
        val a = adapter ?: return false
        return try {
            a.cancelDiscovery() // discovery slows/blocks bonding on many stacks
            val ok = a.getRemoteDevice(address).createBond()
            AppLog.i("BT", "createBond ${mask(address)} -> $ok")
            ok
        } catch (e: SecurityException) {
            AppLog.w("BT", "createBond denied", e); false
        }
    }

    fun bondState(address: String): Int = try {
        adapter?.getRemoteDevice(address)?.bondState ?: BluetoothDevice.BOND_NONE
    } catch (e: SecurityException) { BluetoothDevice.BOND_NONE }

    fun remoteDevice(address: String): BluetoothDevice? = try { adapter?.getRemoteDevice(address) } catch (_: Exception) { null }

    fun clearPairingRequest() = _state.update { it.copy(pairingRequest = null) }

    fun refreshBonded() {
        val a = adapter ?: return
        val list = try {
            a.bondedDevices.orEmpty().map { d ->
                val name = safeName(d)
                BondedDevice(
                    address = d.address,
                    name = name,
                    isGamepadClass = isGamepadClass(d),
                    profileId = ControllerCatalog.identify(name)?.id,
                    connected = HiddenBluetooth.isConnected(d),
                )
            }
        } catch (e: SecurityException) {
            emptyList()
        }
        _state.update { it.copy(bonded = list) }
    }

    /** Bonded devices that look like controllers (by class or by name). */
    fun bondedControllers(): List<BondedDevice> =
        _state.value.bonded.filter { it.isGamepadClass || it.profileId != null }

    // ---------- helpers ----------

    private fun noteDisconnect(d: BluetoothDevice) {
        val now = System.currentTimeMillis()
        val since = connectedSince.remove(d.address) ?: return
        val quick = now - since < QUICK_DROP_MS
        val bonded = bondState(d.address) == BluetoothDevice.BOND_BONDED
        if (!quick || bonded) return
        val drops = quickDrops.getOrPut(d.address) { mutableListOf() }
        drops += now
        drops.removeAll { now - it > QUICK_DROP_WINDOW_MS }
        if (drops.size < QUICK_DROPS_FOR_LOOP) return
        AppLog.i("BT", "reconnect loop ${mask(d.address)}: ${drops.size} quick drops")
        _state.update { it.copy(reconnectLoops = it.reconnectLoops + (d.address to (safeName(d) ?: d.address))) }
    }

    private fun forgetReconnectLoop(address: String) {
        quickDrops.remove(address)
        _state.update { it.copy(reconnectLoops = it.reconnectLoops - address) }
    }

    private fun safeName(d: BluetoothDevice): String? = try { d.name } catch (_: SecurityException) { null }

    private fun isGamepadClass(d: BluetoothDevice): Boolean = try {
        val cls: BluetoothClass? = d.bluetoothClass
        if (cls == null) false else {
            val dc = cls.deviceClass
            val major = dc and 0x1F00
            val minor = dc and 0x3C
            major == 0x0500 && (minor == 0x04 || minor == 0x08)
        }
    } catch (_: SecurityException) { false }

    @Suppress("DEPRECATION")
    private fun Intent.device(): BluetoothDevice? =
        if (Build.VERSION.SDK_INT >= 33) getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        else getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)

    companion object {
        /** A connection this short that ends unpaired was refused during the security check. */
        private const val QUICK_DROP_MS = 1500L
        private const val QUICK_DROP_WINDOW_MS = 60_000L
        private const val QUICK_DROPS_FOR_LOOP = 2
        /** MACs are personal-ish: keep only the last two bytes in logs and reports. */
        fun mask(address: String) = "**:**:**:**:" + address.takeLast(5)
    }
}
