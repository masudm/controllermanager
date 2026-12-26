package com.padpilot.platform

import android.app.UiModeManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.location.LocationManager
import android.os.Build
import android.provider.Settings

/**
 * What this device can do. Everything that behaves differently per Android version or per
 * device reads from here, so fallbacks are decided in one place.
 */
data class SystemCapabilities(
    val sdk: Int,
    val release: String,
    val manufacturer: String,
    val model: String,
    val isTv: Boolean,
    val isShield: Boolean,
    val hasBluetooth: Boolean,
    val hasBle: Boolean,
    val hasCompanionDeviceSetup: Boolean,
    val hasTvPairingScreen: Boolean,
    val hasBluetoothSettingsScreen: Boolean,
) {
    /** Android 12+ uses BLUETOOTH_SCAN / BLUETOOTH_CONNECT runtime permissions. */
    val usesNewBluetoothPermissions get() = sdk >= Build.VERSION_CODES.S

    /** Android 11 and lower need location services ON to see scan results. */
    val scanNeedsLocationServices get() = sdk in Build.VERSION_CODES.Q..Build.VERSION_CODES.R

    /** BluetoothAdapter.enable()/disable() stopped working for apps targeting Android 13. */
    val canToggleBluetoothDirectly get() = sdk < Build.VERSION_CODES.TIRAMISU

    /** Hidden removeBond() needs only normal permissions up to Android 12L. */
    val hiddenRemoveBondLikely get() = sdk <= Build.VERSION_CODES.S_V2

    /** CompanionDeviceManager.removeBond(associationId) — Android 16 (API 36), flag-gated. */
    val companionRemoveBondApi get() = sdk >= 36 && hasCompanionDeviceSetup

    /** InputDevice vibrator manager / lights / battery / sensors arrived in Android 12. */
    val inputDeviceExtras get() = sdk >= Build.VERSION_CODES.S

    /** Player-number lights (LightState.setPlayerId) arrived in Android 13. */
    val playerIdLights get() = sdk >= Build.VERSION_CODES.TIRAMISU

    /**
     * How many Bluetooth controllers we treat as "full". NVIDIA documents 4 SHIELD controllers;
     * other TV boxes share one radio with remotes/headphones, so 4 is a sensible warning level.
     */
    val softControllerLimit get() = 4

    val summary get() = "$manufacturer $model · Android $release (API $sdk)${if (isTv) " · TV" else ""}"

    companion object {
        fun probe(context: Context): SystemCapabilities {
            val pm = context.packageManager
            val ui = context.getSystemService(UiModeManager::class.java)
            val isTv = ui?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
                pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
            val manufacturer = Build.MANUFACTURER ?: "?"
            val model = Build.MODEL ?: "?"
            val shield = manufacturer.contains("nvidia", true) || model.contains("shield", true)
            val btManager = context.getSystemService(BluetoothManager::class.java)
            return SystemCapabilities(
                sdk = Build.VERSION.SDK_INT,
                release = Build.VERSION.RELEASE ?: "?",
                manufacturer = manufacturer,
                model = model,
                isTv = isTv,
                isShield = shield,
                hasBluetooth = btManager?.adapter != null && pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH),
                hasBle = pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE),
                hasCompanionDeviceSetup = Build.VERSION.SDK_INT >= 26 &&
                    pm.hasSystemFeature(PackageManager.FEATURE_COMPANION_DEVICE_SETUP),
                hasTvPairingScreen = SystemScreens.tvPairing().resolveActivity(pm) != null,
                hasBluetoothSettingsScreen = SystemScreens.bluetoothSettings().resolveActivity(pm) != null,
            )
        }

        fun isLocationEnabled(context: Context): Boolean {
            val lm = context.getSystemService(LocationManager::class.java) ?: return true
            return if (Build.VERSION.SDK_INT >= 28) lm.isLocationEnabled
            else @Suppress("DEPRECATION") Settings.Secure.getInt(
                context.contentResolver, Settings.Secure.LOCATION_MODE, 0
            ) != 0
        }
    }
}

/** Intents for system screens we fall back to. */
object SystemScreens {
    /** Android TV / Google TV "Add accessory" screen. */
    fun tvPairing() = Intent("com.google.android.intent.action.CONNECT_INPUT")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun bluetoothSettings() = Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun locationSettings() = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun appSettings(context: Context) = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        android.net.Uri.fromParts("package", context.packageName, null)
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Try the TV pairing screen first, then Bluetooth settings. Returns false if neither opened. */
    fun openPairingFallback(context: Context): Boolean =
        tryStart(context, tvPairing()) || openBluetoothSettings(context)

    /** SHIELD has no Bluetooth settings activity, so fall back to the main settings screen. */
    fun openBluetoothSettings(context: Context): Boolean =
        tryStart(context, bluetoothSettings()) || tryStart(context, mainSettings())

    private fun mainSettings() = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun tryStart(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent); true
    } catch (e: Exception) {
        AppLog.w("Screens", "Could not open ${intent.action}", e); false
    }
}
