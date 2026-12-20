package com.padpilot.ui.power

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import com.padpilot.platform.SystemScreens
import com.padpilot.scenarios.FixAction
import com.padpilot.ui.LocalBridge
import com.padpilot.ui.guide.GuideViewModel
import com.padpilot.ui.guide.LinkWithQr
import com.padpilot.ui.theme.PP
import com.padpilot.ui.theme.PrimaryButton
import com.padpilot.ui.theme.SecondaryButton
import com.padpilot.ui.theme.autoFocus
import com.padpilot.ui.theme.remoteVerticalScroll
import kotlinx.coroutines.launch

/**
 * Shows what this device allows and lets power users enable root / Shizuku. Everything
 * here is optional; the guide works without it, with more manual steps.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PowerToolsScreen(vm: GuideViewModel) {
    val bridge = LocalBridge.current
    val graph = bridge.graph
    val caps = graph.caps
    val priv by graph.privileged.state.collectAsState()
    val bt by graph.bluetooth.state.collectAsState()
    val scope = rememberCoroutineScope()
    val log = remember { mutableStateListOf<String>() }
    var rootBusy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { graph.privileged.refresh(); graph.bluetooth.refreshBonded() }

    Column(Modifier.fillMaxSize().remoteVerticalScroll(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Section("This device")
        Line(caps.summary)
        Check("Bluetooth", caps.hasBluetooth)
        Check("Bluetooth Low Energy", caps.hasBle)
        Check("Android TV pairing screen", caps.hasTvPairingScreen)
        Check("Companion device API (official forget on Android 16+)", caps.companionRemoveBondApi)
        Check("Apps can toggle Bluetooth (Android ≤ 12)", caps.canToggleBluetoothDirectly)
        Check("Rumble/lights/battery/motion APIs (Android 12+)", caps.inputDeviceExtras)
        if (caps.scanNeedsLocationServices) Line("Note: Android ${caps.release} needs location turned on to search for Bluetooth devices.")

        Section("How PadPilot forgets a controller here (tried in order)")
        graph.bonds.describe().forEachIndexed { i, (label, reason) ->
            Check("${i + 1}. $label", reason == null, reason)
        }

        Section("Root")
        when {
            priv.rootGranted -> {
                Check("Root access granted", true)
                SecondaryButton("Stop using root", { graph.privileged.disableRoot() })
            }
            priv.suPresent -> {
                Line("A su binary was found. Allow PadPilot root access to forget pairings automatically and test PlayStation adaptive triggers.")
                PrimaryButton(if (rootBusy) "Waiting for your root manager…" else "Enable root features", {
                    rootBusy = true
                    scope.launch { graph.privileged.requestRoot(); rootBusy = false }
                }, enabled = !rootBusy)
            }
            else -> Line("Not rooted (no su found). That's fine. Shizuku below gives most of the same benefits.")
        }

        Section("Shizuku")
        when {
            priv.shizukuGranted -> Check("Shizuku connected (uid ${priv.shizukuUid})", true)
            priv.shizukuRunning -> {
                Line("Shizuku is running. Allow PadPilot to use it:")
                PrimaryButton("Allow PadPilot in Shizuku", { graph.privileged.requestShizuku() })
            }
            priv.shizukuInstalled -> Line("Shizuku is installed but not running. Open Shizuku and start it (wireless debugging or a computer with adb), then come back.")
            else -> {
                Line("Shizuku lets apps use ADB-level access without root. Install it from the Play Store or GitHub, then start it with wireless debugging or adb.")
                LinkWithQr("https://shizuku.rikka.app/guide/setup/")
            }
        }
        priv.lastError?.let { Line("Last error: $it", PP.bad) }

        Section("Bluetooth tools")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Always present, so the remote lands inside this page; Up scrolls back to the text above.
            PrimaryButton("Restart Bluetooth", { vm.perform(FixAction.RESTART_BLUETOOTH) {} }, Modifier.autoFocus(), enabled = !vm.busy)
            SecondaryButton("Forget unused controllers", { vm.perform(FixAction.FORGET_UNUSED) {} }, enabled = !vm.busy)
            SecondaryButton("Bluetooth settings", { SystemScreens.tryStart(graph.app, SystemScreens.bluetoothSettings()) })
            if (caps.hasTvPairingScreen) SecondaryButton("Android pairing screen", { SystemScreens.openPairingFallback(graph.app) })
        }

        Section("Paired devices (${bt.bonded.size})")
        if (!graph.bluetooth.hasConnectPermission()) {
            PrimaryButton("Grant Bluetooth permission to list them", { bridge.requestBluetoothPermissions { graph.bluetooth.refreshBonded() } })
        }
        bt.bonded.sortedByDescending { it.isGamepadClass || it.profileId != null }.forEach { d ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(d.label, color = PP.text)
                    Text(
                        listOfNotNull(
                            BluetoothRepository.mask(d.address),
                            if (d.isGamepadClass || d.profileId != null) "controller" else null,
                            when (d.connected) { true -> "connected"; false -> "not connected"; null -> null },
                        ).joinToString(" · "),
                        color = PP.textDim, style = MaterialTheme.typography.bodySmall,
                    )
                }
                SecondaryButton("Forget", {
                    scope.launch {
                        log.clear()
                        val o = graph.bonds.forget(d.address, d.label) { a -> log += "${a.method}: ${a.outcome}" }
                        log += when (o) {
                            Outcome.Done -> "✓ ${d.label} forgotten"
                            is Outcome.NeedsUser -> o.instruction
                            is Outcome.Failed -> "✗ ${o.reason}"
                        }
                    }
                })
            }
        }
        log.forEach { Text(it, color = PP.textDim, style = MaterialTheme.typography.bodySmall) }

        val credits = remember { com.padpilot.ui.tester.ControllerImages.credits(graph.app) }
        if (credits.isNotEmpty()) {
            Section("Image credits")
            credits.forEach { Text(it, color = PP.textDim, style = MaterialTheme.typography.bodySmall) }
        }

        Section("")
        SecondaryButton("◀ Back", { vm.back() })
    }
}

@Composable
private fun Section(t: String) {
    if (t.isNotEmpty()) Text(t, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = PP.accent)
}

@Composable
private fun Line(t: String, color: androidx.compose.ui.graphics.Color = PP.text) = Text(t, color = color)

@Composable
private fun Check(label: String, ok: Boolean, detail: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (ok) "✓ " else "✗ ", color = if (ok) PP.good else PP.textDim)
        Text(label + (detail?.let { " ($it)" } ?: ""), color = if (ok) PP.text else PP.textDim)
    }
}
