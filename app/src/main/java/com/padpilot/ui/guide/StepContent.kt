package com.padpilot.ui.guide

import android.bluetooth.BluetoothDevice
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.padpilot.bluetooth.Attempt
import com.padpilot.bluetooth.CompanionPairing
import com.padpilot.bluetooth.FoundDevice
import com.padpilot.bluetooth.Outcome
import com.padpilot.controllers.ControllerCatalog
import com.padpilot.controllers.ControllerProfile
import com.padpilot.controllers.Quirk
import com.padpilot.controllers.Transport
import com.padpilot.guide.ButtonComboStep
import com.padpilot.guide.ChooseVariantStep
import com.padpilot.guide.DoneStep
import com.padpilot.guide.ForgetOldPairingStep
import com.padpilot.guide.GuideStep
import com.padpilot.guide.InfoStep
import com.padpilot.guide.PairStep
import com.padpilot.guide.QuestionStep
import com.padpilot.guide.VerifyInputStep
import com.padpilot.input.ConnectedController
import com.padpilot.platform.AppLog
import com.padpilot.platform.SystemCapabilities
import com.padpilot.platform.SystemScreens
import com.padpilot.report.ReportBuilder
import com.padpilot.ui.LocalBridge
import com.padpilot.ui.tester.ControllerArt
import com.padpilot.ui.tester.InputStrip
import com.padpilot.ui.theme.PP
import com.padpilot.ui.theme.PrimaryButton
import com.padpilot.ui.theme.SecondaryButton
import com.padpilot.ui.theme.autoFocus
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** One composable per step type. Add a new step type → add a branch here. */
@Composable
fun StepContent(step: GuideStep, vm: GuideViewModel) {
    val profile = vm.profile ?: return
    when (step) {
        is InfoStep -> InfoStepView(step, profile, vm)
        is ButtonComboStep -> ComboStepView(step, profile, vm)
        is ChooseVariantStep -> VariantStepView(step, profile, vm)
        is QuestionStep -> QuestionStepView(step, vm)
        is ForgetOldPairingStep -> ForgetStepView(step, profile, vm)
        is PairStep -> PairStepView(step, profile, vm)
        is VerifyInputStep -> VerifyStepView(profile, vm)
        is DoneStep -> DoneStepView(step, profile, vm)
    }
}

// ---------------------------------------------------------------- simple steps

@Composable
private fun Body(text: String) {
    if (text.isNotBlank()) Text(text, style = MaterialTheme.typography.bodyLarge, color = PP.text)
}

@Composable
private fun Bullets(items: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { Row { Text("•  ", color = PP.accent); Text(it, color = PP.text) } }
    }
}

@Composable
private fun InfoStepView(step: InfoStep, profile: ControllerProfile, vm: GuideViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Body(step.body)
        Bullets(step.bullets)
        if (step.highlight.isNotEmpty()) ControllerArt(profile, Modifier.widthIn(max = 320.dp), highlight = step.highlight, variantId = vm.variantId)
        step.link?.let { LinkWithQr(it) }
        // An info page can end a guide (e.g. "this controller has no Bluetooth").
        if (vm.stepIndex >= vm.steps.lastIndex) PrimaryButton("Done", vm::home, Modifier.autoFocus()) else PrimaryButton("Next", vm::next, Modifier.autoFocus())
    }
}

@Composable
fun LinkWithQr(url: String) {
    val bmp = remember(url) { ReportBuilder.qr(url, 360).asImageBitmap() }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Image(bmp, contentDescription = "QR code for $url", Modifier.size(120.dp))
        Text("Scan with your phone:\n$url", color = PP.textDim)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ComboStepView(step: ButtonComboStep, profile: ControllerProfile, vm: GuideViewModel) {
    val instructions: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            step.startFrom?.let { Text("Start with: $it", color = PP.textDim) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                step.buttons.forEachIndexed { i, b ->
                    if (i > 0) Text("+", style = MaterialTheme.typography.headlineSmall, color = PP.textDim)
                    Text(
                        b, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = PP.bg,
                        modifier = Modifier.background(PP.highlight, RoundedCornerShape(10.dp)).padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }
            Text("Hold for about ${step.holdSeconds} s", style = MaterialTheme.typography.titleMedium, color = PP.text)
            Body(step.body)
            Text("You should see: ${step.expect}", color = PP.good, style = MaterialTheme.typography.titleMedium)
            PrimaryButton("It's doing that, next", vm::next, Modifier.autoFocus())
        }
    }
    // Side by side on wide panels (TV), stacked on narrow ones, so everything fits on one screen.
    BoxWithConstraints {
        if (maxWidth > 520.dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                ControllerArt(profile, Modifier.weight(0.45f), highlight = step.highlight, variantId = vm.variantId)
                Box(Modifier.weight(0.55f)) { instructions() }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ControllerArt(profile, Modifier.widthIn(max = 300.dp), highlight = step.highlight, variantId = vm.variantId)
                instructions()
            }
        }
    }
}

@Composable
private fun VariantStepView(step: ChooseVariantStep, profile: ControllerProfile, vm: GuideViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Body(step.body)
        profile.variants.forEachIndexed { i, v ->
            SecondaryButton(
                if (v.description.isBlank()) v.label else "${v.label}  ·  ${v.description}", { vm.chooseVariant(v.id) },
                Modifier.fillMaxWidth().then(if (i == 0) Modifier.autoFocus() else Modifier),
            )
        }
    }
}

@Composable
private fun QuestionStepView(step: QuestionStep, vm: GuideViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(step.question, style = MaterialTheme.typography.titleLarge, color = PP.text)
        Body(step.detail)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PrimaryButton(step.yesLabel, vm::next, Modifier.autoFocus())
            SecondaryButton(step.noLabel, { vm.openTroubleshoot(step.noScenario) })
        }
    }
}

// ---------------------------------------------------------------- forget step

private fun ControllerProfile.isGenericLike() = id == "generic" || id == "usb"

@Composable
private fun ForgetStepView(step: ForgetOldPairingStep, profile: ControllerProfile, vm: GuideViewModel) {
    val bridge = LocalBridge.current
    val graph = bridge.graph
    val bt by graph.bluetooth.state.collectAsState()
    val scope = rememberCoroutineScope()
    val log = remember { mutableStateListOf<String>() }
    var running by remember { mutableStateOf(false) }
    var waitingForUser by remember { mutableStateOf<String?>(null) }
    var permissionAsked by remember { mutableStateOf(false) }

    val hasPerm = graph.bluetooth.hasConnectPermission()
    val stale = bt.bonded.filter { d ->
        if (profile.isGenericLike()) false
        else d.profileId == profile.id || profile.matcher.matchesName(d.name)
    }
    val mustForget = step.always || vm.repairMode || profile.has(Quirk.FORGET_BEFORE_EVERY_PAIR)

    fun runForget() {
        if (running) return
        running = true; log.clear(); waitingForUser = null
        scope.launch {
            for (d in stale) {
                log += "Removing ${d.label}…"
                when (val o = graph.bonds.forget(d.address, d.label) { a: Attempt -> log += "  ${a.method}: ${a.outcome}" }) {
                    Outcome.Done -> log += "  ✓ ${d.label} forgotten"
                    is Outcome.NeedsUser -> { waitingForUser = o.instruction; break }
                    is Outcome.Failed -> log += "  ✗ ${o.reason}"
                }
            }
            running = false
        }
    }

    // Ask for permission (needed to read the pairing list on Android 12+).
    LaunchedEffect(hasPerm) {
        if (!hasPerm && !permissionAsked) { permissionAsked = true; bridge.requestBluetoothPermissions { graph.bluetooth.refreshBonded() } }
    }
    // Auto-run when this controller always needs a fresh pairing.
    LaunchedEffect(stale.size, mustForget, hasPerm) {
        if (hasPerm && mustForget && stale.isNotEmpty() && !running && waitingForUser == null) runForget()
    }
    // Continue automatically once everything is gone. Without the permission the pairing
    // list just reads as empty, so never treat that as "nothing to forget".
    LaunchedEffect(stale.isEmpty(), log.size, hasPerm) {
        if (hasPerm && stale.isEmpty() && (log.isNotEmpty() || waitingForUser != null || mustForget)) { delay(1200); vm.next() }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Body(step.body.ifBlank { "Old pairings can stop a controller connecting. PadPilot removes them first." })
        when {
            !hasPerm -> {
                Text("PadPilot needs the Bluetooth permission to see existing pairings.", color = PP.warn)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PrimaryButton("Grant permission", { bridge.requestBluetoothPermissions { graph.bluetooth.refreshBonded() } }, Modifier.autoFocus())
                    SecondaryButton("Skip", vm::next)
                }
            }
            stale.isEmpty() && log.isEmpty() -> {
                Text("✓ No old pairing for this controller.", color = PP.good, style = MaterialTheme.typography.titleMedium)
                PrimaryButton("Next", vm::next, Modifier.autoFocus())
            }
            else -> {
                if (stale.isNotEmpty()) Text("Found: " + stale.joinToString { it.label }, color = PP.text)
                log.takeLast(8).forEach { Text(it, color = PP.textDim, style = MaterialTheme.typography.bodySmall) }
                waitingForUser?.let {
                    Text(it, color = PP.warn, style = MaterialTheme.typography.titleMedium)
                    SecondaryButton("Open Bluetooth settings", { SystemScreens.tryStart(graph.app, SystemScreens.bluetoothSettings()) })
                }
                if (running) CircularProgressIndicator(Modifier.size(28.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (stale.isNotEmpty() && !running) PrimaryButton(if (log.isEmpty()) "Forget ${stale.size} old pairing(s)" else "Try again", ::runForget)
                    if (!mustForget || stale.isEmpty()) SecondaryButton(if (stale.isEmpty()) "Next" else "Skip", vm::next)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- pair step

private sealed interface PairPhase {
    data object NoBluetooth : PairPhase
    data object BluetoothOff : PairPhase
    data object NeedsPermission : PairPhase
    data object NeedsLocation : PairPhase
    data object CompanionReady : PairPhase
    data object Searching : PairPhase
    data class Bonding(val device: FoundDevice) : PairPhase
    data class Connecting(val name: String) : PairPhase
    data class Connected(val c: ConnectedController) : PairPhase
    data class Failed(val reason: String) : PairPhase
    data class WaitingForUser(val instruction: String) : PairPhase
}

private fun candidateScore(d: FoundDevice, profile: ControllerProfile): Int = when {
    d.profileId == profile.id -> 3
    profile.isGenericLike() && d.isGamepadClass -> 2
    d.isGamepadClass -> 1
    d.profileId != null -> 1
    else -> 0
}

private fun matchesNew(c: ConnectedController, profile: ControllerProfile, before: Set<String>): Boolean =
    c.descriptor !in before && (profile.isGenericLike() || c.profile == null || c.profile.id == profile.id)

@Composable
private fun PairStepView(step: PairStep, profile: ControllerProfile, vm: GuideViewModel) {
    val bridge = LocalBridge.current
    val graph = bridge.graph
    val caps: SystemCapabilities = graph.caps
    val bt by graph.bluetooth.state.collectAsState()
    val controllers by graph.input.controllers.collectAsState()
    val scope = rememberCoroutineScope()

    val before = remember(vm.scanNonce) { controllers.map { it.descriptor }.toSet() }
    val alreadyConnected = remember(vm.scanNonce) {
        controllers.firstOrNull { !profile.isGenericLike() && it.profile?.id == profile.id }
    }
    var phase by remember(vm.scanNonce) { mutableStateOf<PairPhase>(PairPhase.Searching) }
    var ignoreAlready by remember(vm.scanNonce) { mutableStateOf(false) }
    var autoBonded by remember(vm.scanNonce) { mutableStateOf(false) }
    var permissionDenied by remember { mutableStateOf(false) }
    val attempts = remember(vm.scanNonce) { mutableStateListOf<String>() }

    fun decide(): PairPhase = when {
        !bt.available -> PairPhase.NoBluetooth
        !bt.enabled -> PairPhase.BluetoothOff
        graph.companion.preferred && Build.VERSION.SDK_INT >= 33 -> PairPhase.CompanionReady
        !graph.bluetooth.hasScanPermission() -> PairPhase.NeedsPermission
        caps.scanNeedsLocationServices && !SystemCapabilitiesLocation.enabled(graph.app) -> PairPhase.NeedsLocation
        else -> PairPhase.Searching
    }

    fun bondTo(d: FoundDevice) {
        graph.bluetooth.stopDiscovery()
        phase = PairPhase.Bonding(d)
        scope.launch {
            if (!graph.bluetooth.bond(d.address)) {
                phase = PairPhase.Failed("Android refused to start pairing with ${d.label}.")
                return@launch
            }
            val ev = withTimeoutOrNull(45_000) {
                graph.bluetooth.bondEvents.first { it.address == d.address && it.state != BluetoothDevice.BOND_BONDING }
            }
            when (ev?.state) {
                BluetoothDevice.BOND_BONDED -> {
                    phase = PairPhase.Connecting(d.label)
                    val o = graph.bonds.ensureConnected(
                        d.address,
                        isInputUp = { graph.input.controllers.value.any { matchesNew(it, profile, before) } },
                    ) { a -> attempts += "${a.method}: ${a.outcome}" }
                    if (o is Outcome.NeedsUser) phase = PairPhase.WaitingForUser(o.instruction)
                }
                BluetoothDevice.BOND_NONE -> phase = PairPhase.Failed("Pairing with ${d.label} failed.")
                else -> phase = PairPhase.Failed("Pairing timed out. The controller may have left pairing mode.")
            }
        }
    }

    // Entry / re-evaluation when Bluetooth state or permissions change.
    LaunchedEffect(vm.scanNonce, bt.enabled, bt.available, permissionDenied) {
        val p = decide()
        if (phase is PairPhase.Searching || phase is PairPhase.BluetoothOff || phase is PairPhase.NeedsPermission ||
            phase is PairPhase.NoBluetooth || phase is PairPhase.NeedsLocation) phase = p
        if (p == PairPhase.NeedsPermission && !permissionDenied) {
            bridge.requestBluetoothPermissions { granted -> if (granted) phase = decide() else permissionDenied = true }
        }
    }
    // Keep discovery running while searching (each run lasts ~12 s).
    LaunchedEffect(phase is PairPhase.Searching, vm.scanNonce) {
        if (phase !is PairPhase.Searching) return@LaunchedEffect
        val started = System.currentTimeMillis()
        while (phase is PairPhase.Searching && System.currentTimeMillis() - started < 120_000) {
            if (!graph.bluetooth.state.value.discovering) graph.bluetooth.startDiscovery()
            delay(2000)
        }
        graph.bluetooth.stopDiscovery()
    }
    // Auto-pick an exact match.
    LaunchedEffect(bt.found, phase) {
        if (phase !is PairPhase.Searching || autoBonded || profile.isGenericLike()) return@LaunchedEffect
        bt.found.values.firstOrNull { it.profileId == profile.id }?.let { autoBonded = true; bondTo(it) }
    }
    // Success from ANY path (our pairing, Android's screen, USB…).
    LaunchedEffect(controllers) {
        controllers.firstOrNull { matchesNew(it, profile, before) }?.let {
            graph.bluetooth.stopDiscovery()
            phase = PairPhase.Connected(it)
            AppLog.i("Pair", "connected: ${it.name}")
            delay(1500); vm.next()
        }
    }
    // Pairing finished but stuck → ghost connection hint.
    LaunchedEffect(phase) {
        if (phase is PairPhase.Failed) vm.expandedScenario = "pair-failed"
    }

    val connectedCount = controllers.size
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Body(step.body)
        if (connectedCount >= caps.softControllerLimit) {
            Text(
                "You already have $connectedCount controllers connected. Bluetooth may be full: disconnect one if pairing fails.",
                color = PP.warn,
            )
        }
        if (alreadyConnected != null && !ignoreAlready && phase !is PairPhase.Connected) {
            Text("Controller ${alreadyConnected.number} (${alreadyConnected.name}) is already connected.", color = PP.good, style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PrimaryButton("It's working, continue", vm::next)
                SecondaryButton("Pair another one", { ignoreAlready = true })
            }
            return@Column
        }
        when (val p = phase) {
            PairPhase.NoBluetooth -> Text("This device has no Bluetooth. Use a USB controller instead.", color = PP.bad)
            PairPhase.BluetoothOff -> {
                Text("Bluetooth is off.", color = PP.warn, style = MaterialTheme.typography.titleMedium)
                PrimaryButton("Turn Bluetooth on", bridge::requestEnableBluetooth)
            }
            PairPhase.NeedsPermission -> {
                Text("PadPilot needs permission to search for Bluetooth devices.", color = PP.warn)
                PrimaryButton("Grant permission", { bridge.requestBluetoothPermissions { if (it) phase = decide() else permissionDenied = true } })
                if (permissionDenied) SecondaryButton("Open app settings", { SystemScreens.tryStart(graph.app, SystemScreens.appSettings(graph.app)) })
            }
            PairPhase.NeedsLocation -> {
                Text("Android ${caps.release} only shows Bluetooth search results with location turned on.", color = PP.warn)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PrimaryButton("Open location settings", { SystemScreens.tryStart(graph.app, SystemScreens.locationSettings()) })
                    SecondaryButton("Check again", { phase = decide() })
                }
            }
            PairPhase.CompanionReady -> {
                Text("Android will show a list of nearby controllers. Pick yours.", color = PP.text)
                PrimaryButton("Find my controller", {
                    if (Build.VERSION.SDK_INT >= 33) graph.companion.associate(profile.matcher.names.firstOrNull()?.pattern) { ev ->
                        when (ev) {
                            is CompanionPairing.Event.Chooser -> bridge.launchIntentSender(ev.sender) {}
                            is CompanionPairing.Event.Associated -> bondTo(FoundDevice(ev.address, null, null, true, false, profile.id))
                            is CompanionPairing.Event.Failed -> { attempts += "Companion: ${ev.reason}"; phase = PairPhase.Searching }
                        }
                    }
                })
            }
            PairPhase.Searching -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                    Text("Searching… keep the controller flashing.", style = MaterialTheme.typography.titleMedium, color = PP.text)
                }
                val candidates = bt.found.values.filter { candidateScore(it, profile) > 0 }.sortedByDescending { candidateScore(it, profile) * 1000 + (it.rssi ?: -200) }
                val others = bt.found.values.filter { candidateScore(it, profile) == 0 && it.name != null }
                if (candidates.isEmpty()) Text("Nothing that looks like a controller yet.", color = PP.textDim)
                candidates.take(6).forEach { d ->
                    val type = ControllerCatalog.get(d.profileId ?: "")?.displayName ?: if (d.isGamepadClass) "Gamepad" else "Device"
                    SecondaryButton("Pair  ${d.label}  ·  $type", { bondTo(d) }, Modifier.fillMaxWidth())
                }
                if (others.isNotEmpty()) {
                    Text("Other devices nearby (${others.size}): " + others.take(5).joinToString { it.label }, color = PP.textDim, style = MaterialTheme.typography.bodySmall)
                    if (profile.isGenericLike()) others.take(4).forEach { d -> SecondaryButton("Pair  ${d.label}", { bondTo(d) }, Modifier.fillMaxWidth()) }
                }
            }
            is PairPhase.Bonding -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                    Text("Pairing with ${p.device.label}…", style = MaterialTheme.typography.titleMedium)
                }
                if (bt.pairingRequest == p.device.address || profile.has(Quirk.PAIRING_CONFIRMATION_POPUP)) {
                    Text("If a pop-up appears, choose Pair / OK (use the TV remote).", color = PP.highlight)
                }
            }
            is PairPhase.Connecting -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                    Text("Paired. Waiting for ${p.name} to connect…", style = MaterialTheme.typography.titleMedium)
                }
            }
            is PairPhase.Connected -> Text("✓ Connected as Controller ${p.c.number}", color = PP.good, style = MaterialTheme.typography.headlineSmall)
            is PairPhase.Failed -> {
                Text(p.reason, color = PP.bad, style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PrimaryButton("Try again", { vm.perform(com.padpilot.scenarios.FixAction.RESTART_SCAN) {} })
                    SecondaryButton("What went wrong?", { vm.openTroubleshoot("pair-failed") })
                }
            }
            is PairPhase.WaitingForUser -> {
                Text(p.instruction, color = PP.warn, style = MaterialTheme.typography.titleMedium)
                Text("PadPilot moves on as soon as the controller sends input.", color = PP.textDim)
            }
        }
        if (phase !is PairPhase.Connected) ReconnectLoopHint(bt.reconnectLoops, vm.steps)
        attempts.takeLast(4).forEach { Text(it, color = PP.textDim, style = MaterialTheme.typography.bodySmall) }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (phase is PairPhase.Searching || phase is PairPhase.Failed) SecondaryButton("Search again", { vm.perform(com.padpilot.scenarios.FixAction.RESTART_SCAN) {} })
            if (caps.hasTvPairingScreen || caps.hasBluetoothSettingsScreen) SecondaryButton("Use Android's pairing screen", { SystemScreens.openPairingFallback(graph.app) }, Modifier.autoFocus())
        }
        if (profile.transport == Transport.LOW_ENERGY) Text("Tip: this controller uses Bluetooth Low Energy. If it never appears here, Android's pairing screen often finds it.", color = PP.textDim, style = MaterialTheme.typography.bodySmall)
    }
}

/** A controller that connects and drops straight away is replaying a pairing this device has forgotten. */
@Composable
private fun ReconnectLoopHint(loops: Map<String, String>, steps: List<GuideStep>) {
    val name = loops.values.firstOrNull() ?: return
    val combo = steps.filterIsInstance<ButtonComboStep>().firstOrNull()?.forcePairingButtons
    val action = combo?.let { "Hold ${it.joinToString(" + ")} until the light flashes fast" } ?: "Put it back into pairing mode (fast flashing)"
    Text(
        "$name keeps connecting and dropping straight away. It remembers an old pairing that this TV has deleted. " +
            "$action, then pick it here again.",
        color = PP.warn, style = MaterialTheme.typography.titleMedium,
    )
}

/** Indirection so the location check stays testable. */
private object SystemCapabilitiesLocation {
    fun enabled(ctx: android.content.Context) = SystemCapabilities.isLocationEnabled(ctx)
}

// ---------------------------------------------------------------- verify step

@Composable
private fun VerifyStepView(profile: ControllerProfile, vm: GuideViewModel) {
    val graph = LocalBridge.current.graph
    val controllers by graph.input.controllers.collectAsState()
    val enteredAt = remember { System.currentTimeMillis() }
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (true) { delay(500); elapsed = System.currentTimeMillis() - enteredAt } }

    val candidates = controllers.filter { profile.isGenericLike() || it.profile == null || it.profile.id == profile.id }
    val working = candidates.firstOrNull { it.live.lastEventAt > enteredAt }

    LaunchedEffect(working?.descriptor) { if (working != null) { delay(1800); vm.next() } }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when {
            working != null -> {
                Text("✓ Controller ${working.number} is working!", color = PP.good, style = MaterialTheme.typography.headlineSmall)
                InputStrip((working.profile ?: profile).art, working.live, Modifier.widthIn(max = 520.dp), height = 44.dp)
            }
            candidates.isEmpty() -> {
                Text("Waiting for the controller to connect…", style = MaterialTheme.typography.titleLarge)
                Text("Press its home button once. It should appear in the controller list.", color = PP.textDim)
                if (elapsed > 15_000) {
                    Text("Still nothing? It may be paired but not connecting.", color = PP.warn)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PrimaryButton("Forget it and pair again", { vm.perform(com.padpilot.scenarios.FixAction.FORGET_AND_REPAIR) {} })
                        SecondaryButton("Open Bluetooth settings", { SystemScreens.tryStart(graph.app, SystemScreens.bluetoothSettings()) })
                    }
                }
            }
            else -> {
                Text("Press any button or move a stick on the controller.", style = MaterialTheme.typography.titleLarge)
                InputStrip(profile.art, candidates.first().live, Modifier.widthIn(max = 520.dp), height = 44.dp)
                if (elapsed > 12_000) {
                    Text("Connected but nothing happens? That's a known Bluetooth glitch.", color = PP.warn)
                    PrimaryButton("Forget it and pair again", { vm.perform(com.padpilot.scenarios.FixAction.FORGET_AND_REPAIR) {} })
                }
            }
        }
        Box(Modifier.width(1.dp))
    }
}

// ---------------------------------------------------------------- done step

@Composable
private fun DoneStepView(step: DoneStep, profile: ControllerProfile, vm: GuideViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("🎮  All set!", style = MaterialTheme.typography.headlineMedium, color = PP.good)
        Text("Test every button, rumble and more in the controller list.", color = PP.text)
        if (step.afterNotes.isNotEmpty()) {
            Text("Good to know", style = MaterialTheme.typography.titleMedium, color = PP.accent)
            Bullets(step.afterNotes)
        }
        if (profile.has(Quirk.FORGET_BEFORE_EVERY_PAIR)) {
            Text("Next time it won't respond, open PadPilot → ${profile.displayName}. It will forget and re-pair it for you.", color = PP.highlight)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PrimaryButton("Connect another controller", vm::home, Modifier.autoFocus())
            SecondaryButton("Start this guide again", { vm.start(profile) })
        }
    }
}
