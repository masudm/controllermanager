package com.padpilot.ui.tester

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.os.Build
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.padpilot.bluetooth.BluetoothRepository
import com.padpilot.bluetooth.Outcome
import com.padpilot.bluetooth.addressesInUse
import com.padpilot.bluetooth.matchingPairings
import com.padpilot.controllers.ControllerCatalog
import com.padpilot.controllers.ControllerFeature
import com.padpilot.features.Battery
import com.padpilot.features.Lights
import com.padpilot.features.Motion
import com.padpilot.features.PlayStationRawHid
import com.padpilot.features.Rumble
import com.padpilot.features.Support
import com.padpilot.input.ConnectedController
import com.padpilot.ui.LocalBridge
import com.padpilot.ui.guide.GuideViewModel
import com.padpilot.ui.guide.RepairRequest
import com.padpilot.ui.theme.PP
import com.padpilot.ui.theme.PrimaryButton
import com.padpilot.ui.theme.SecondaryButton
import com.padpilot.ui.theme.focusRing
import com.padpilot.ui.theme.scrollWithRemote
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The "connected controllers" side of the screen: one live tester row per controller. */
@Composable
fun ControllersPanel(vm: GuideViewModel, compact: Boolean, modifier: Modifier = Modifier) {
    val graph = LocalBridge.current.graph
    val controllers by graph.input.controllers.collectAsState()
    val otherDevices by graph.input.otherDevices.collectAsState()
    val bt by graph.bluetooth.state.collectAsState()
    var locked by graph.inputLock

    // Hold Start + Select for 2 s on any controller to leave locked mode.
    LaunchedEffect(locked) {
        var since = 0L
        while (locked) {
            val held = graph.input.controllers.value.any {
                it.live.isDown(KeyEvent.KEYCODE_BUTTON_START) && it.live.isDown(KeyEvent.KEYCODE_BUTTON_SELECT)
            }
            val now = System.currentTimeMillis()
            if (held) { if (since == 0L) since = now; if (now - since > 2000) locked = false } else since = 0L
            delay(100)
        }
    }

    val addressesInUse = addressesInUse(bt.bonded, controllers)
    val idle = bt.bonded.filter { (it.isGamepadClass || it.profileId != null) && it.address !in addressesInUse }

    Column(modifier.background(PP.bg).padding(if (compact) 10.dp else 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Controllers", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = PP.text)
                Text("${controllers.size} connected", color = PP.textDim, style = MaterialTheme.typography.labelMedium)
            }
            Text("Lock input to tester", color = PP.textDim, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.width(6.dp))
            Switch(checked = locked, onCheckedChange = { locked = it }, modifier = Modifier.focusRing(RoundedCornerShape(50)))
        }
        if (locked) {
            Text(
                "Controller input only goes to the tester now (B won't go back). Unlock: hold Start + Select for 2 s, or press Back on the remote.",
                color = PP.highlight, style = MaterialTheme.typography.bodySmall,
            )
        }
        if (controllers.size >= graph.caps.softControllerLimit) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Bluetooth is getting full.", color = PP.warn, modifier = Modifier.weight(1f))
                SecondaryButton("Why?", { vm.openTroubleshoot("bluetooth-limit") })
            }
        }
        Spacer(Modifier.height(8.dp))
        val listState = rememberLazyListState()
        LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f).scrollWithRemote(listState)) {
            if (controllers.isEmpty()) item {
                Text(
                    "No controllers yet. Connect one with the guide and it appears here as a live tester.",
                    color = PP.textDim, modifier = Modifier.padding(vertical = 12.dp),
                )
            }
            items(controllers, key = { it.descriptor }) { ControllerRow(it, compact, vm) }
            if (idle.isNotEmpty()) {
                item { Text("Paired but not connected", color = PP.textDim, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp)) }
                items(idle, key = { "idle-" + it.address }) { d ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(d.label, color = PP.text, modifier = Modifier.weight(1f))
                        SecondaryButton("Fix", {
                            val profile = ControllerCatalog.get(d.profileId ?: "generic") ?: ControllerCatalog.get("generic")!!
                            val variantId = profile.variantFor(d.label)?.id
                            vm.askRepair(RepairRequest(profile, d.label, setOf(d.address), wasConnected = false, variantId))
                        })
                    }
                }
            }
            if (otherDevices.isNotEmpty()) {
                item { Text("Other input devices", color = PP.textDim, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp)) }
                items(otherDevices, key = { "other-" + it.name }) { d ->
                    Text("${d.kind.label} · ${d.name}", color = PP.textDim, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ControllerRow(c: ConnectedController, compact: Boolean, vm: GuideViewModel) {
    val graph = LocalBridge.current.graph
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(false) }
    val spec = (c.profile ?: ControllerCatalog.get("generic")!!).art
    val bt by graph.bluetooth.state.collectAsState()
    val pairings = matchingPairings(bt.bonded, c.name)
    // Unknown when several match: "Forget" could otherwise remove the wrong controller.
    val address = pairings.singleOrNull()?.address

    Card(colors = CardDefaults.cardColors(containerColor = PP.card), shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // Line 1: number, type, battery, last input
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Controller ${c.number}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = PP.accent)
                Text(c.typeLabel, color = PP.text, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                BatteryLine(c.deviceId)
            }
            // Line 2: every button as a small outline that lights up
            InputStrip(spec, c.live, height = if (compact) 30.dp else 38.dp)
            // Line 3: rumble prompt + actions
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.weight(1f)) { RumbleHoldTest(c) }
                SmallAction(if (expanded) "Less" else "Tests") { expanded = !expanded }
                c.profile?.let { p ->
                    SmallAction("Re-pair") {
                        val addresses = pairings.map { it.address }.toSet()
                        vm.askRepair(RepairRequest(p, c.name, addresses, wasConnected = true, p.variantFor(c.name)?.id))
                    }
                }
                if (address != null) SmallAction("Forget") {
                    scope.launch {
                        val o = graph.bonds.forget(address, c.name)
                        vm.status = when (o) {
                            Outcome.Done -> "${c.name} forgotten."
                            is Outcome.NeedsUser -> o.instruction
                            is Outcome.Failed -> "Couldn't forget ${c.name}: ${o.reason}"
                        }
                    }
                }
            }
            if (expanded) {
                val last = c.live.lastEvent
                Text(if (last.isEmpty()) "${c.name} · ${c.idLabel}" else "${c.name} · ${c.idLabel} · last: $last",
                    color = PP.textDim, style = MaterialTheme.typography.bodySmall)
                AdvancedTests(c, address, vm)
            }
        }
    }
}

@Composable
private fun SmallAction(label: String, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(
        onClick = onClick,
        modifier = Modifier.focusRing(RoundedCornerShape(50)).height(32.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 0.dp),
    ) { Text(label, style = MaterialTheme.typography.labelLarge) }
}

@Composable
private fun BatteryLine(deviceId: Int) {
    var reading by remember { mutableStateOf(Battery.read(deviceId)) }
    LaunchedEffect(deviceId) { while (true) { delay(30_000); reading = Battery.read(deviceId) } }
    reading?.let { r ->
        val pct = r.percent?.let { "$it%" } ?: "?"
        Text("🔋 $pct${if (r.charging == true) "+" else ""}", color = if ((r.percent ?: 100) < 20) PP.warn else PP.textDim, style = MaterialTheme.typography.bodySmall)
    }
}

/** Hold both triggers for 3 s → rumble for 1 s. Falls back to raw HID with root for PlayStation pads. */
@Composable
private fun RumbleHoldTest(c: ConnectedController) {
    val graph = LocalBridge.current.graph
    val support = remember(c.deviceId) { Rumble.support(c.deviceId) }
    val priv by graph.privileged.state.collectAsState()
    val rawPossible = priv.rootGranted && PlayStationRawHid.isSupported(c.vendorId, c.productId)
    var progress by remember { mutableFloatStateOf(0f) }
    var result by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun rumble() {
        result = when {
            support is Support.Yes -> if (Rumble.pulse(c.deviceId, 1000)) "Rumbling for 1 s (${support.how})" else "Android refused the rumble request"
            rawPossible -> if (rawRumble(c, graph)) "Rumbling for 1 s (root, raw HID)" else "Raw HID rumble failed (see report log)"
            else -> "Rumble not available: ${(support as Support.No).why}"
        }
    }

    LaunchedEffect(c.deviceId) {
        var since = 0L
        var armed = true
        while (true) {
            val held = c.live.leftTrigger > 0.7f && c.live.rightTrigger > 0.7f
            val now = System.currentTimeMillis()
            if (held && armed) {
                if (since == 0L) since = now
                progress = ((now - since) / 3000f).coerceAtMost(1f)
                if (progress >= 1f) { armed = false; scope.launch { rumble() } }
            } else if (!held) { since = 0L; progress = 0f; armed = true }
            delay(40)
        }
    }

    Column {
        val unsupported = support is Support.No && !rawPossible
        Text(
            result ?: if (unsupported) "Rumble: not supported" else "Hold L2 + R2 for 3 s to test rumble",
            color = if (result?.startsWith("Rumbling") == true) PP.good else PP.textDim,
            style = MaterialTheme.typography.labelSmall, maxLines = 1,
        )
        if (!unsupported) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(top = 2.dp).height(3.dp))
    }
}

private suspend fun findRawNode(c: ConnectedController, graph: com.padpilot.AppGraph): String? =
    PlayStationRawHid.findNode(graph.privileged, c.vendorId, c.productId)

private suspend fun rawRumble(c: ConnectedController, graph: com.padpilot.AppGraph): Boolean {
    val node = findRawNode(c, graph) ?: return false
    val ds = c.productId in PlayStationRawHid.DUALSENSE_PIDS
    val on = if (ds) PlayStationRawHid.dualSenseReport(rumbleLeft = 200, rumbleRight = 200) else PlayStationRawHid.dualShock4Report(200, 200)
    val off = if (ds) PlayStationRawHid.dualSenseReport() else PlayStationRawHid.dualShock4Report()
    if (!PlayStationRawHid.send(graph.privileged, node, on)) return false
    delay(1000)
    PlayStationRawHid.send(graph.privileged, node, off)
    return true
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdvancedTests(c: ConnectedController, address: String?, vm: GuideViewModel) {
    val graph = LocalBridge.current.graph
    val priv by graph.privileged.state.collectAsState()
    val scope = rememberCoroutineScope()
    val profile = c.profile
    val sony = PlayStationRawHid.isSupported(c.vendorId, c.productId)
    var msg by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxWidth().background(PP.panel, RoundedCornerShape(12.dp)).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // --- rumble per motor ---
        val motors = remember(c.deviceId) { Rumble.motorCount(c.deviceId) }
        Label("Rumble")
        if (motors >= 2) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("Left motor", { Rumble.pulse(c.deviceId, 600, Rumble.Motor.LEFT) })
            SecondaryButton("Right motor", { Rumble.pulse(c.deviceId, 600, Rumble.Motor.RIGHT) })
            SecondaryButton("Both", { Rumble.pulse(c.deviceId, 600) })
        } else Info(when (val s = Rumble.support(c.deviceId)) { is Support.Yes -> "Single rumble (${s.how})"; is Support.No -> s.why })

        // --- lights ---
        Label("Lights")
        val lightSupport = remember(c.deviceId) { Lights.support(c.deviceId) }
        when {
            lightSupport is Support.Yes && Build.VERSION.SDK_INT >= 31 -> LightsTest(c.deviceId, lightSupport.how)
            sony && priv.rootGranted -> SecondaryButton("Cycle light bar (root)", {
                scope.launch {
                    val node = findRawNode(c, graph) ?: run { msg = "No hidraw node found"; return@launch }
                    for (rgb in listOf(0xFF0000, 0x00FF00, 0x0000FF, 0x4040FF)) {
                        val r = if (c.productId in PlayStationRawHid.DUALSENSE_PIDS) PlayStationRawHid.dualSenseReport(rgb = rgb) else PlayStationRawHid.dualShock4Report(rgb = rgb)
                        PlayStationRawHid.send(graph.privileged, node, r); delay(600)
                    }
                }
            })
            else -> Info((lightSupport as? Support.No)?.why ?: "Not available")
        }

        // --- touchpad ---
        if (profile?.supports(ControllerFeature.TOUCHPAD) == true || c.siblingIds.isNotEmpty()) {
            Label("Touchpad")
            Info(
                if (c.siblingIds.isNotEmpty()) "Touchpad found as a separate input device ✓. Turn on 'Lock input to tester' and touch it: dots appear on the drawing."
                else "Android isn't exposing the touchpad as an input device on this system (common before Android 12). The touchpad click may still work as a button."
            )
        }

        // --- motion ---
        Label("Motion sensors")
        when (val m = remember(c.deviceId) { Motion.support(c.deviceId) }) {
            is Support.Yes -> MotionTest(c.deviceId, m.how)
            is Support.No -> Info(m.why)
        }

        // --- PlayStation extras ---
        if (profile?.supports(ControllerFeature.ADAPTIVE_TRIGGERS) == true) {
            Label("Adaptive triggers")
            if (priv.rootGranted) {
                Info("Experimental, sent directly to the controller over Bluetooth. Press L2/R2 to feel each effect.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayStationRawHid.TriggerEffect.entries.forEach { e ->
                        SecondaryButton(e.label, {
                            scope.launch {
                                val node = findRawNode(c, graph) ?: run { msg = "No hidraw node found"; return@launch }
                                val ok = PlayStationRawHid.send(graph.privileged, node, PlayStationRawHid.dualSenseReport(rightTrigger = e, leftTrigger = e))
                                msg = if (ok) "Trigger effect: ${e.label}" else "Couldn't write to $node"
                            }
                        })
                    }
                }
            } else {
                Info("Android has no API for adaptive triggers over Bluetooth. With root, PadPilot can send them directly.")
                SecondaryButton("Open power tools", vm::openPowerTools)
            }
        }
        if (profile?.supports(ControllerFeature.HD_HAPTICS) == true) {
            Label("Haptic feedback")
            Info("Over Bluetooth, Android drives the DualSense haptics as classic rumble (test above). Full HD haptics use an audio channel only available over USB on a PS5/PC.")
        }

        // --- raw info ---
        Label("Details")
        Info(
            "Input device ${c.deviceId} · ${c.idLabel} · right stick axes ${axisName(c.axisMap.rightX)}/${axisName(c.axisMap.rightY)} · " +
                "triggers ${c.axisMap.leftTrigger?.let(::axisName) ?: "digital"}/${c.axisMap.rightTrigger?.let(::axisName) ?: "digital"}" +
                (address?.let { " · ${BluetoothRepository.mask(it)}" } ?: " · USB or unknown address")
        )
        val held = c.live.pressed.filterValues { it }.keys.map { KeyEvent.keyCodeToString(it).removePrefix("KEYCODE_") }
        Info("Held now: " + (held.joinToString().ifEmpty { "nothing" }))
        msg?.let { Text(it, color = PP.highlight, style = MaterialTheme.typography.bodySmall) }
    }
}

private fun axisName(a: Int) = android.view.MotionEvent.axisToString(a).removePrefix("AXIS_")

@Composable
private fun LightsTest(deviceId: Int, how: String) {
    if (Build.VERSION.SDK_INT < 31) return
    val session = remember(deviceId) { Lights.Session(deviceId) }
    DisposableEffect(session) { onDispose { session.close() } }
    var i by remember { mutableIntStateOf(0) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PrimaryButton("Next colour / player", {
            i++
            session.set(Lights.demoColors[i % Lights.demoColors.size], (i % 4) + 1)
        })
        Info(how)
    }
}

@Composable
private fun MotionTest(deviceId: Int, how: String) {
    var acc by remember { mutableStateOf(floatArrayOf(0f, 0f, 0f)) }
    var gyro by remember { mutableStateOf(floatArrayOf(0f, 0f, 0f)) }
    DisposableEffect(deviceId) {
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                if (e.sensor.type == Sensor.TYPE_ACCELEROMETER) acc = e.values.copyOf() else gyro = e.values.copyOf()
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        val stop = Motion.listen(deviceId, l)
        onDispose { stop() }
    }
    Info("$how · tilt: x=%.1f y=%.1f z=%.1f · spin: %.1f %.1f %.1f".format(acc[0], acc[1], acc[2], gyro[0], gyro[1], gyro[2]))
    LinearProgressIndicator(progress = { ((acc[0] / 9.81f) + 1f) / 2f }, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun Label(t: String) = Text(t, color = PP.accent, style = MaterialTheme.typography.titleSmall)

@Composable
private fun Info(t: String) = Text(t, color = PP.textDim, style = MaterialTheme.typography.bodySmall)
