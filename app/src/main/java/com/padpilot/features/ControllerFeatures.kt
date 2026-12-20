package com.padpilot.features

import android.annotation.SuppressLint
import android.graphics.Color
import android.hardware.Sensor
import android.hardware.SensorEventListener
import android.hardware.lights.Light
import android.hardware.lights.LightState
import android.hardware.lights.LightsManager
import android.hardware.lights.LightsRequest
import android.os.Build
import android.os.CombinedVibration
import android.os.VibrationEffect
import android.view.InputDevice
import androidx.annotation.RequiresApi
import com.padpilot.platform.AppLog

/**
 * Hardware feature tests for one controller. Each feature reports how (or whether) it can be
 * tested on this system, and falls back where it can.
 */
sealed interface Support {
    data class Yes(val how: String) : Support
    data class No(val why: String) : Support
}

object Rumble {
    enum class Motor { BOTH, LEFT, RIGHT }

    @SuppressLint("MissingPermission")
    fun support(deviceId: Int): Support {
        val d = InputDevice.getDevice(deviceId) ?: return Support.No("controller disconnected")
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val ids = d.vibratorManager.vibratorIds
            if (ids.isNotEmpty()) Support.Yes(if (ids.size >= 2) "${ids.size} motors" else "1 motor")
            else Support.No("Android reports no rumble motors for this controller")
        } else {
            @Suppress("DEPRECATION")
            if (d.vibrator.hasVibrator()) Support.Yes("rumble")
            else Support.No("Android reports no rumble motors for this controller")
        }
    }

    fun motorCount(deviceId: Int): Int {
        val d = InputDevice.getDevice(deviceId) ?: return 0
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) d.vibratorManager.vibratorIds.size
        else @Suppress("DEPRECATION") if (d.vibrator.hasVibrator()) 1 else 0
    }

    @SuppressLint("MissingPermission")
    fun pulse(deviceId: Int, ms: Long = 1000, motor: Motor = Motor.BOTH): Boolean {
        val d = InputDevice.getDevice(deviceId) ?: return false
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = d.vibratorManager
                val ids = vm.vibratorIds
                if (ids.isEmpty()) return false
                val effect = VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE)
                val chosen = when {
                    motor == Motor.BOTH || ids.size < 2 -> ids.toList()
                    motor == Motor.LEFT -> listOf(ids[0])
                    else -> listOf(ids[1])
                }
                val combo = CombinedVibration.startParallel().apply { chosen.forEach { addVibrator(it, effect) } }.combine()
                vm.vibrate(combo)
            } else {
                @Suppress("DEPRECATION")
                val v = d.vibrator
                if (!v.hasVibrator()) return false
                @Suppress("DEPRECATION")
                v.vibrate(ms)
            }
            true
        } catch (t: Throwable) {
            AppLog.w("Rumble", "pulse failed", t); false
        }
    }
}

object Lights {
    fun support(deviceId: Int): Support {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return Support.No("needs Android 12+ (root mode can still set PlayStation lights)")
        val d = InputDevice.getDevice(deviceId) ?: return Support.No("controller disconnected")
        val lights = d.lightsManager.lights
        return if (lights.isEmpty()) Support.No("Android exposes no lights for this controller")
        else Support.Yes(lights.joinToString { describe(it) })
    }

    @RequiresApi(31)
    private fun describe(l: Light) = when {
        l.hasRgbControl() -> "RGB light bar"
        Build.VERSION.SDK_INT >= 33 && l.type == Light.LIGHT_TYPE_PLAYER_ID -> "player LEDs"
        else -> l.name
    }

    /** Holds a lights session open; close() to release the controller's lights back to the system. */
    @RequiresApi(31)
    class Session(deviceId: Int) : AutoCloseable {
        private val device = InputDevice.getDevice(deviceId)
        private val session: LightsManager.LightsSession? = device?.lightsManager?.openSession()

        fun set(color: Int, playerId: Int) {
            val d = device ?: return
            val req = LightsRequest.Builder()
            d.lightsManager.lights.forEach { light ->
                val state = LightState.Builder()
                if (Build.VERSION.SDK_INT >= 33 && light.type == Light.LIGHT_TYPE_PLAYER_ID) state.setPlayerId(playerId)
                else state.setColor(color)
                req.addLight(light, state.build())
            }
            try { session?.requestLights(req.build()) } catch (t: Throwable) { AppLog.w("Lights", "request failed", t) }
        }

        override fun close() { try { session?.close() } catch (_: Throwable) {} }
    }

    val demoColors = intArrayOf(Color.RED, Color.GREEN, Color.BLUE, Color.MAGENTA, Color.WHITE)
}

object Battery {
    data class Reading(val percent: Int?, val charging: Boolean?)

    fun read(deviceId: Int): Reading? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        val d = InputDevice.getDevice(deviceId) ?: return null
        val b = d.batteryState
        if (!b.isPresent) return null
        val pct = b.capacity.takeIf { !it.isNaN() }?.let { (it * 100).toInt() }
        val charging = when (b.status) {
            android.hardware.BatteryState.STATUS_CHARGING -> true
            android.hardware.BatteryState.STATUS_DISCHARGING, android.hardware.BatteryState.STATUS_NOT_CHARGING -> false
            else -> null
        }
        return Reading(pct, charging)
    }
}

object Motion {
    fun support(deviceId: Int): Support {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return Support.No("needs Android 12+")
        val d = InputDevice.getDevice(deviceId) ?: return Support.No("controller disconnected")
        val sm = d.sensorManager
        val acc = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val gyro = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        return if (acc == null && gyro == null) Support.No("Android exposes no motion sensors for this controller")
        else Support.Yes(listOfNotNull(acc?.let { "accelerometer" }, gyro?.let { "gyroscope" }).joinToString(" + "))
    }

    /** Registers [listener] for accelerometer + gyroscope; returns an unregister function. */
    fun listen(deviceId: Int, listener: SensorEventListener): () -> Unit {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return {}
        val sm = InputDevice.getDevice(deviceId)?.sensorManager ?: return {}
        listOfNotNull(sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER), sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE))
            .forEach { sm.registerListener(listener, it, android.hardware.SensorManager.SENSOR_DELAY_GAME) }
        return { sm.unregisterListener(listener) }
    }
}
