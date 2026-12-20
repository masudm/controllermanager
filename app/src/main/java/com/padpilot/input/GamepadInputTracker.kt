package com.padpilot.input

import android.content.Context
import android.hardware.input.InputManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.padpilot.bluetooth.HiddenBluetooth
import com.padpilot.controllers.ControllerCatalog
import com.padpilot.controllers.ControllerProfile
import com.padpilot.platform.AppLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class TouchPoint(val id: Int, val x: Float, val y: Float)

/**
 * Live input for one controller, as Compose snapshot state so only the drawing that reads a
 * value redraws when it changes (axis events can arrive hundreds of times a second).
 */
class LiveInput {
    val pressed = mutableStateMapOf<Int, Boolean>()
    var lx by mutableFloatStateOf(0f)
    var ly by mutableFloatStateOf(0f)
    var rx by mutableFloatStateOf(0f)
    var ry by mutableFloatStateOf(0f)
    var lt by mutableFloatStateOf(0f)
    var rt by mutableFloatStateOf(0f)
    var hatX by mutableFloatStateOf(0f)
    var hatY by mutableFloatStateOf(0f)
    var touches by mutableStateOf(emptyList<TouchPoint>())
    var lastEvent by mutableStateOf("")
    var lastEventAt by mutableLongStateOf(0L)
    var anyInput by mutableStateOf(false)

    fun isDown(keyCode: Int) = pressed[keyCode] == true

    /** Trigger value combining analog axis and digital L2/R2 buttons. */
    val leftTrigger get() = maxOf(lt, if (isDown(KeyEvent.KEYCODE_BUTTON_L2)) 1f else 0f)
    val rightTrigger get() = maxOf(rt, if (isDown(KeyEvent.KEYCODE_BUTTON_R2)) 1f else 0f)
}

/** Which axes this particular device uses (they vary by driver). */
data class AxisMap(val rightX: Int, val rightY: Int, val leftTrigger: Int?, val rightTrigger: Int?)

/** An input device that isn't a gamepad, such as a TV remote, keyboard or mouse. */
data class OtherInputDevice(val name: String, val kind: InputKind)

enum class InputKind(val label: String) {
    REMOTE("Remote"),
    KEYBOARD_AND_MOUSE("Keyboard and mouse"),
    MOUSE("Mouse"),
    KEYBOARD("Keyboard"),
    BUTTONS("Buttons"),
}

data class ConnectedController(
    val deviceId: Int,
    val descriptor: String,
    val name: String,
    val vendorId: Int,
    val productId: Int,
    val number: Int,
    val profile: ControllerProfile?,
    val siblingIds: Set<Int>,
    val bluetoothAddress: String?,
    val axisMap: AxisMap,
    val live: LiveInput,
) {
    val typeLabel get() = profile?.displayName ?: "Gamepad"
    val idLabel get() = "%04X:%04X".format(vendorId, productId)
}

/**
 * Tracks connected gamepads (InputManager) and their live input (fed by MainActivity's
 * dispatch methods). This needs no Bluetooth permission, so it's the source of truth for
 * "is it actually working?".
 */
class GamepadInputTracker(private val context: Context) : InputManager.InputDeviceListener {
    private val im = context.getSystemService(InputManager::class.java)
    private val lives = HashMap<String, LiveInput>()
    private val firstSeen = LinkedHashMap<String, Long>()

    private val _controllers = MutableStateFlow<List<ConnectedController>>(emptyList())
    val controllers: StateFlow<List<ConnectedController>> = _controllers.asStateFlow()

    private val _otherDevices = MutableStateFlow<List<OtherInputDevice>>(emptyList())
    val otherDevices: StateFlow<List<OtherInputDevice>> = _otherDevices.asStateFlow()

    private var byDeviceId: Map<Int, ConnectedController> = emptyMap()

    fun start() {
        im.registerInputDeviceListener(this, Handler(Looper.getMainLooper()))
        refresh()
    }

    override fun onInputDeviceAdded(deviceId: Int) { refresh(); log("added", deviceId) }
    override fun onInputDeviceRemoved(deviceId: Int) { AppLog.i("Input", "removed $deviceId"); refresh() }
    override fun onInputDeviceChanged(deviceId: Int) = refresh()

    private fun log(what: String, id: Int) {
        val d = InputDevice.getDevice(id) ?: return
        AppLog.i("Input", "$what $id '${d.name}' %04X:%04X src=0x%X".format(d.vendorId, d.productId, d.sources))
    }

    fun refresh() {
        val devices = im.inputDeviceIds.toList().mapNotNull { InputDevice.getDevice(it) }
        val pads = devices.filter { isGamepad(it) }
        val seenDescriptors = pads.map { it.descriptor }.toSet()
        firstSeen.keys.retainAll(seenDescriptors)
        pads.forEach { firstSeen.getOrPut(it.descriptor) { System.nanoTime() } }

        val ordered = pads.sortedWith(compareBy<InputDevice> {
            it.controllerNumber.takeIf { n -> n > 0 } ?: Int.MAX_VALUE
        }.thenBy { firstSeen[it.descriptor] ?: 0L })

        val list = ordered.mapIndexed { index, d ->
            val siblings = devices.filter { other ->
                other.id != d.id && !isGamepad(other) && other.vendorId == d.vendorId &&
                    other.productId == d.productId && other.vendorId != 0 &&
                    (other.supportsSource(InputDevice.SOURCE_TOUCHPAD) || other.supportsSource(InputDevice.SOURCE_MOUSE) ||
                        other.name.startsWith(d.name))
            }.map { it.id }.toSet()
            ConnectedController(
                deviceId = d.id,
                descriptor = d.descriptor,
                name = d.name,
                vendorId = d.vendorId,
                productId = d.productId,
                number = index + 1,
                profile = ControllerCatalog.identify(d.name, d.vendorId, d.productId),
                siblingIds = siblings,
                bluetoothAddress = HiddenBluetooth.inputDeviceAddress(d),
                axisMap = axisMapFor(d),
                live = lives.getOrPut(d.descriptor) { LiveInput() },
            )
        }
        lives.keys.retainAll(seenDescriptors)
        byDeviceId = buildMap {
            list.forEach { c -> put(c.deviceId, c); c.siblingIds.forEach { put(it, c) } }
        }
        _controllers.value = list + listOfNotNull(demo)
        _otherDevices.value = devices
            .filter { !isGamepad(it) && it.id !in byDeviceId && isUserFacing(it) }
            .groupBy { it.name }
            .map { (name, parts) -> OtherInputDevice(name, kindOf(name, parts)) }
    }

    fun controllerFor(deviceId: Int): ConnectedController? = byDeviceId[deviceId]

    // ---------- debug demo controller (UI work without hardware) ----------

    private var demo: ConnectedController? = null

    /**
     * Debug builds only: adds a fake DualSense with animated input. Start with
     * `adb shell am start -n com.padpilot/.MainActivity --ez demo true`.
     */
    fun startDemo(scope: kotlinx.coroutines.CoroutineScope) {
        if (demo != null) return
        val live = LiveInput()
        demo = ConnectedController(
            deviceId = -1, descriptor = "demo", name = "DualSense Wireless Controller (demo)",
            vendorId = 0x054C, productId = 0x0CE6, number = 1,
            profile = ControllerCatalog.get("dualsense"), siblingIds = emptySet(), bluetoothAddress = null,
            axisMap = AxisMap(MotionEvent.AXIS_Z, MotionEvent.AXIS_RZ, MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_RTRIGGER),
            live = live,
        )
        _controllers.value = _controllers.value + demo!!
        scope.launch {
            var t = 0
            val keys = listOf(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_DPAD_UP)
            while (true) {
                val a = t / 10.0
                live.lx = kotlin.math.cos(a).toFloat() * 0.8f; live.ly = kotlin.math.sin(a).toFloat() * 0.8f
                live.rx = -0.6f; live.ry = 0.3f
                live.lt = ((kotlin.math.sin(a / 2) + 1) / 2).toFloat(); live.rt = 0.25f
                keys.forEachIndexed { i, k -> live.pressed[k] = (t / 15) % keys.size == i }
                live.touches = listOf(TouchPoint(0, 0.3f + 0.4f * ((t % 40) / 40f), 0.5f))
                live.note("demo")
                t++
                kotlinx.coroutines.delay(100)
            }
        }
    }

    /** Returns true if the event came from a tracked controller. */
    fun onKey(e: KeyEvent): Boolean {
        val c = byDeviceId[e.deviceId] ?: return false
        if (e.repeatCount > 0) return true
        val down = e.action == KeyEvent.ACTION_DOWN
        c.live.pressed[e.keyCode] = down
        if (down) c.live.note(KeyEvent.keyCodeToString(e.keyCode).removePrefix("KEYCODE_"))
        return true
    }

    fun onMotion(e: MotionEvent): Boolean {
        val c = byDeviceId[e.deviceId] ?: return false
        val live = c.live
        if (e.deviceId != c.deviceId || !e.isFromSource(InputDevice.SOURCE_JOYSTICK)) {
            onTouchpad(c, e)
            return true
        }
        val dev = e.device
        fun axis(a: Int) = centered(dev, e, a)
        live.lx = axis(MotionEvent.AXIS_X)
        live.ly = axis(MotionEvent.AXIS_Y)
        live.rx = axis(c.axisMap.rightX)
        live.ry = axis(c.axisMap.rightY)
        live.lt = c.axisMap.leftTrigger?.let { trigger(dev, e, it) } ?: 0f
        live.rt = c.axisMap.rightTrigger?.let { trigger(dev, e, it) } ?: 0f
        live.hatX = e.getAxisValue(MotionEvent.AXIS_HAT_X)
        live.hatY = e.getAxisValue(MotionEvent.AXIS_HAT_Y)
        // Only count deliberate movement as "input" (sticks can drift a little at rest).
        val moved = listOf(live.lx, live.ly, live.rx, live.ry, live.lt, live.rt, live.hatX, live.hatY)
            .any { kotlin.math.abs(it) > 0.35f }
        if (moved) live.note("axes")
        return true
    }

    private var relX = 0.5f
    private var relY = 0.5f

    private fun onTouchpad(c: ConnectedController, e: MotionEvent) {
        val live = c.live
        val dev = e.device
        if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) {
            live.touches = emptyList(); live.note("touch up"); return
        }
        val relative = e.isFromSource(InputDevice.SOURCE_MOUSE_RELATIVE)
        if (relative) {
            relX = (relX + e.getAxisValue(MotionEvent.AXIS_RELATIVE_X) / 400f).coerceIn(0f, 1f)
            relY = (relY + e.getAxisValue(MotionEvent.AXIS_RELATIVE_Y) / 300f).coerceIn(0f, 1f)
            live.touches = listOf(TouchPoint(0, relX, relY))
        } else {
            val xr = dev?.getMotionRange(MotionEvent.AXIS_X, e.source)
            val yr = dev?.getMotionRange(MotionEvent.AXIS_Y, e.source)
            val dm = context.resources.displayMetrics
            live.touches = (0 until e.pointerCount).map { i ->
                val x = xr?.let { (e.getX(i) - it.min) / it.range } ?: (e.getX(i) / dm.widthPixels)
                val y = yr?.let { (e.getY(i) - it.min) / it.range } ?: (e.getY(i) / dm.heightPixels)
                TouchPoint(e.getPointerId(i), x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
            }
        }
        live.note("touchpad")
    }

    private fun LiveInput.note(what: String) {
        lastEvent = what
        lastEventAt = System.currentTimeMillis()
        anyInput = true
    }

    companion object {
        private val REMOTE = Regex("remote", RegexOption.IGNORE_CASE)
        private val NOT_A_PAD = Regex("remote|virtual|search|keyboard|ir[ _-]?receiver|hdmi|cec", RegexOption.IGNORE_CASE)

        fun isGamepad(d: InputDevice): Boolean {
            if (d.isVirtual) return false
            val s = d.sources
            val pad = (s and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
            val stick = (s and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
            if (!pad && !stick) return false
            // Remotes, virtual devices and keyboard/mouse receivers often claim gamepad or
            // joystick sources (an HP receiver reports a joystick for its media keys).
            if (NOT_A_PAD.containsMatchIn(d.name)) return false
            if (stick) return true
            val keys = d.hasKeys(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B)
            return keys.all { it }
        }

        /** Devices a person plugged in or paired, not the TV box's own internal inputs. */
        private fun isUserFacing(d: InputDevice): Boolean {
            if (d.isVirtual) return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return d.isExternal
            return d.supportsSource(InputDevice.SOURCE_KEYBOARD) || d.supportsSource(InputDevice.SOURCE_MOUSE)
        }

        /** One receiver often shows up as several devices with the same name: judge them together. */
        private fun kindOf(name: String, parts: List<InputDevice>): InputKind {
            val mouse = parts.any { it.supportsSource(InputDevice.SOURCE_MOUSE) }
            val keyboard = parts.any { it.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC }
            return when {
                REMOTE.containsMatchIn(name) -> InputKind.REMOTE
                mouse && keyboard -> InputKind.KEYBOARD_AND_MOUSE
                mouse -> InputKind.MOUSE
                keyboard -> InputKind.KEYBOARD
                else -> InputKind.BUTTONS
            }
        }

        fun axisMapFor(d: InputDevice): AxisMap {
            fun range(a: Int) = d.getMotionRange(a, InputDevice.SOURCE_JOYSTICK)
            val z = range(MotionEvent.AXIS_Z)
            val rz = range(MotionEvent.AXIS_RZ)
            val hasRx = range(MotionEvent.AXIS_RX) != null && range(MotionEvent.AXIS_RY) != null
            val zBipolar = z != null && rz != null && z.min < -0.5f
            val useZForStick = zBipolar || !hasRx
            val (rX, rY) = if (useZForStick) MotionEvent.AXIS_Z to MotionEvent.AXIS_RZ else MotionEvent.AXIS_RX to MotionEvent.AXIS_RY
            val lt = when {
                range(MotionEvent.AXIS_LTRIGGER) != null -> MotionEvent.AXIS_LTRIGGER
                range(MotionEvent.AXIS_BRAKE) != null -> MotionEvent.AXIS_BRAKE
                !useZForStick && z != null -> MotionEvent.AXIS_Z
                else -> null
            }
            val rt = when {
                range(MotionEvent.AXIS_RTRIGGER) != null -> MotionEvent.AXIS_RTRIGGER
                range(MotionEvent.AXIS_GAS) != null -> MotionEvent.AXIS_GAS
                !useZForStick && rz != null -> MotionEvent.AXIS_RZ
                else -> null
            }
            return AxisMap(rX, rY, lt, rt)
        }

        private fun centered(dev: InputDevice?, e: MotionEvent, axis: Int): Float {
            val v = e.getAxisValue(axis)
            val flat = dev?.getMotionRange(axis, e.source)?.flat ?: 0f
            return if (kotlin.math.abs(v) <= flat) 0f else v.coerceIn(-1f, 1f)
        }

        private fun trigger(dev: InputDevice?, e: MotionEvent, axis: Int): Float {
            val v = e.getAxisValue(axis)
            val r = dev?.getMotionRange(axis, e.source) ?: return v.coerceIn(0f, 1f)
            return if (r.min < -0.5f) ((v - r.min) / r.range).coerceIn(0f, 1f) else v.coerceIn(0f, 1f)
        }
    }
}
