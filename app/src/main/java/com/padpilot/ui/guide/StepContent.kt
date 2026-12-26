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
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.key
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
import com.padpilot.bluetooth.BondedDevice
import com.padpilot.bluetooth.addressesInUse
import com.padpilot.bluetooth.CompanionPairing
import com.padpilot.bluetooth.FoundDevice
import com.padpilot.bluetooth.Outcome
import com.padpilot.controllers.ControllerCatalog
import com.padpilot.controllers.ControllerProfile
import com.padpilot.controllers.Quirk
import com.padpilot.controllers.Transport
import com.padpilot.guide.ButtonComboStep
import com.padpilot.guide.ChooseVariantStep
import com.padpilot.guide.Control
import com.padpilot.guide.DoneStep
import com.padpilot.guide.ForgetOldPairingStep
import com.padpilot.guide.GuideStep
import com.padpilot.guide.InfoStep
import com.padpilot.guide.PairStep
import com.padpilot.guide.QuestionStep
import com.padpilot.guide.VerifyInputStep
import com.padpilot.guide.pairingCombo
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val LIST_MARKER_WIDTH = 28.dp
private val SIDE_BY_SIDE_MIN_WIDTH = 520.dp
private const val INSTRUCTIONS_WEIGHT = 0.55f
private const val ART_WEIGHT = 0.45f
private const val SEARCH_TIMEOUT_MS = 120_000L
private const val ANDROID_HELP_AFTER_MS = 20_000L
private const val OPEN_ANDROID_PAIRING = "Open Android's pairing screen"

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
internal fun Body(text: String) {
    if (text.isNotBlank()) Text(text, style = MaterialTheme.typography.bodyLarge, color = PP.text)
}

@Composable
internal fun Bullets(items: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { item -> MarkedItem("•") { Text(item, color = PP.text) } }
    }
}

/** One list entry whose wrapped lines stay indented past the bullet or number. */
@Composable
internal fun MarkedItem(marker: String, content: @Composable () -> Unit) {
    Row {
        Text(marker, Modifier.width(LIST_MARKER_WIDTH), color = PP.accent)
        Box(Modifier.weight(1f)) { content() }
    }
}

@Composable
private fun InfoStepView(step: InfoStep, profile: ControllerProfile, vm: GuideViewModel) {
    StepPage(vm, actions = {
        // An info page can end a guide (e.g. "this controller has no Bluetooth").
        if (vm.stepIndex >= vm.steps.lastIndex) PrimaryButton("Done", vm::home) else PrimaryButton("Next", vm::next)
    }) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Body(step.body)
            Bullets(step.bullets)
            if (step.highlight.isNotEmpty()) ControllerArt(profile, Modifier.widthIn(max = 320.dp), highlight = step.highlight, variantId = vm.variantId)
            step.link?.let { LinkWithQr(it) }
        }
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

@Composable
private fun ComboStepView(step: ButtonComboStep, profile: ControllerProfile, vm: GuideViewModel) {
    StepPage(vm, actions = { PrimaryButton("It worked, next", vm::next) }) {
        BesideArt(profile, step.highlight, vm.variantId) { ComboInstructions(step) }
    }
}

/** Instructions with the controller drawing beside them on wide panels, below on narrow ones. */
@Composable
internal fun BesideArt(profile: ControllerProfile, highlight: Set<Control>, variantId: String?, instructions: @Composable () -> Unit) {
    BoxWithConstraints {
        if (maxWidth > SIDE_BY_SIDE_MIN_WIDTH) {
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.Top) {
                Box(Modifier.weight(INSTRUCTIONS_WEIGHT)) { instructions() }
                ControllerArt(profile, Modifier.weight(ART_WEIGHT), highlight = highlight, variantId = variantId)
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                instructions()
                ControllerArt(profile, Modifier.widthIn(max = 300.dp), highlight = highlight, variantId = variantId)
            }
        }
    }
}

/** Something to do before pressing the buttons. */
@Composable
internal fun ActionText(text: String) =
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = PP.text)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ButtonChips(buttons: List<String>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        buttons.forEachIndexed { index, button ->
            if (index > 0) Text("+", style = MaterialTheme.typography.headlineSmall, color = PP.textDim)
            Text(
                button, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = PP.bg,
                modifier = Modifier.background(PP.highlight, RoundedCornerShape(10.dp)).padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun ComboInstructions(step: ButtonComboStep) {
    val holdNumber = step.before.size + 1
    val hold = if (step.buttons.size > 1) "Hold together" else "Hold"
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        step.before.forEachIndexed { index, action -> MarkedItem("${index + 1}.") { ActionText(action) } }
        MarkedItem("$holdNumber.") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("$hold for about ${step.holdSeconds} seconds:", style = MaterialTheme.typography.titleMedium, color = PP.text)
                ButtonChips(step.buttons)
            }
        }
        MarkedItem("${holdNumber + 1}.") {
            Text("Wait until: ${step.expect}", color = PP.good, style = MaterialTheme.typography.titleMedium)
        }
        step.tips.forEach { tip -> MarkedItem("•") { Text(tip, color = PP.textDim) } }
    }
}

@Composable
private fun VariantStepView(step: ChooseVariantStep, profile: ControllerProfile, vm: GuideViewModel) {
    StepPage(vm, focusActions = false) {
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
}

@Composable
private fun QuestionStepView(step: QuestionStep, vm: GuideViewModel) {
    StepPage(vm, actions = {
        PrimaryButton(step.yesLabel, vm::next)
        SecondaryButton(step.noLabel, { vm.openTroubleshoot(step.noScenario) })
    }) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(step.question, style = MaterialTheme.typography.titleLarge, color = PP.text)
            Body(step.detail)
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

    val controllers by graph.input.controllers.collectAsState()
    val inUse = addressesInUse(bt.bonded, controllers)
    val hasPerm = graph.bluetooth.hasConnectPermission()
    val targetedAddresses = vm.repairTarget?.addresses.orEmpty()
    fun isStale(d: BondedDevice): Boolean {
        if (targetedAddresses.isNotEmpty()) return d.address in targetedAddresses
        if (d.address in inUse) return false
        if (profile.isGenericLike()) return false
        return d.profileId == profile.id || profile.matcher.matchesName(d.name)
    }
    val stale = bt.bonded.filter(::isStale)
    val keptConnected = controllers.filter { it.profile?.id == profile.id && targetedAddresses.isEmpty() }
    val mustForget = step.always || vm.repairMode || profile.has(Quirk.FORGET_BEFORE_EVERY_PAIR)

    // The pairing may belong to a controller that is only switched off, so forgetting is never the default.
    val asksWhichOne = hasPerm && stale.isNotEmpty() && !mustForget && !running && log.isEmpty()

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

    StepPage(vm, actions = {
        when {
            !hasPerm -> {
                PrimaryButton("Grant permission", { bridge.requestBluetoothPermissions { graph.bluetooth.refreshBonded() } }, Modifier.autoFocus())
                SecondaryButton("Skip", vm::next)
            }
            stale.isEmpty() && log.isEmpty() -> PrimaryButton("Next", vm::next, Modifier.autoFocus())
            asksWhichOne -> {
                PrimaryButton("No, a different one", vm::next, Modifier.autoFocus())
                SecondaryButton(if (stale.size == 1) "Yes, forget it first" else "Yes, forget them first", ::runForget)
            }
            else -> {
                if (stale.isNotEmpty() && !running) PrimaryButton(if (log.isEmpty()) "Forget ${stale.size} old pairing(s)" else "Try again", ::runForget, Modifier.autoFocus())
                if (!mustForget || stale.isEmpty()) SecondaryButton(if (stale.isEmpty()) "Next" else "Skip", vm::next)
                if (waitingForUser != null) SecondaryButton("Open Bluetooth settings", { SystemScreens.openBluetoothSettings(graph.app) })
            }
        }
    }) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!asksWhichOne) Body(step.body.ifBlank { "Old pairings can block a new one. PadPilot removes them first." })
            if (keptConnected.isNotEmpty()) StaysConnected(keptConnected)
            when {
                !hasPerm -> Text("PadPilot needs the Bluetooth permission to see existing pairings.", color = PP.warn)
                asksWhichOne -> {
                    Text("Paired here before, but not connected now:", color = PP.text)
                    Bullets(stale.map { it.label })
                    Text(
                        if (stale.size == 1) "Is this the controller you're pairing now?" else "Are you pairing one of these now?",
                        color = PP.text, style = MaterialTheme.typography.titleMedium,
                    )
                }
                stale.isEmpty() && log.isEmpty() -> Text("✓ No old pairing for this controller.", color = PP.good, style = MaterialTheme.typography.titleMedium)
                else -> {
                    if (stale.isNotEmpty()) Text("Found: " + stale.joinToString { it.label }, color = PP.text)
                    log.takeLast(8).forEach { Text(it, color = PP.textDim, style = MaterialTheme.typography.bodySmall) }
                    waitingForUser?.let { Text(it, color = PP.warn, style = MaterialTheme.typography.titleMedium) }
                    if (running) CircularProgressIndicator(Modifier.size(28.dp))
                }
            }
        }
    }
}

@Composable
private fun StaysConnected(controllers: List<ConnectedController>) {
    val names = controllers.joinToString { "Controller ${it.number} (${it.name})" }
    val verb = if (controllers.size == 1) "stays" else "stay"
    Text("✓ $names $verb connected. You're adding another one.", color = PP.good, style = MaterialTheme.typography.titleMedium)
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
    data class Connecting(val device: FoundDevice) : PairPhase
    data class Connected(val c: ConnectedController) : PairPhase
    /** [device] is set when one was being paired. */
    data class Failed(val reason: String, val detail: String? = null, val device: FoundDevice? = null) : PairPhase
    data class WaitingForUser(val instruction: String, val device: FoundDevice? = null) : PairPhase
}

private val PairPhase.device: FoundDevice?
    get() = when (this) {
        is PairPhase.Bonding -> device
        is PairPhase.Connecting -> device
        is PairPhase.Failed -> device
        is PairPhase.WaitingForUser -> device
        else -> null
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
        controllers.firstOrNull { !profile.isGenericLike() && it.profile?.id == profile.id && it.descriptor !in vm.connectedAtStart }
    }
    val sameTypeAtStart = controllers.filter { it.profile?.id == profile.id && it.descriptor in vm.connectedAtStart }
    val inUse = addressesInUse(bt.bonded, controllers)
    val available = bt.found.values.filter { it.address !in inUse }
    var phase by remember(vm.scanNonce) { mutableStateOf<PairPhase>(PairPhase.Searching) }
    var ignoreAlready by remember(vm.scanNonce) { mutableStateOf(vm.repairTarget != null) }
    var autoBonded by remember(vm.scanNonce) { mutableStateOf(false) }
    var permissionDenied by remember { mutableStateOf(false) }
    var bondJob by remember(vm.scanNonce) { mutableStateOf<Job?>(null) }
    var searchingForLong by remember(vm.scanNonce) { mutableStateOf(false) }
    val attempts = remember(vm.scanNonce) { mutableStateListOf<String>() }

    fun decide(): PairPhase = when {
        !bt.available -> PairPhase.NoBluetooth
        !bt.enabled -> PairPhase.BluetoothOff
        !graph.bluetooth.hasScanPermission() -> PairPhase.NeedsPermission
        graph.companion.preferred && Build.VERSION.SDK_INT >= 33 -> PairPhase.CompanionReady
        caps.scanNeedsLocationServices && !SystemCapabilitiesLocation.enabled(graph.app) -> PairPhase.NeedsLocation
        else -> PairPhase.Searching
    }

    fun bondTo(d: FoundDevice) {
        graph.bluetooth.stopDiscovery()
        phase = PairPhase.Bonding(d)
        vm.deviceBeingPaired = d
        bondJob = scope.launch {
            val bondState = graph.bonds.bondWithRetry(d.address)
            if (bondState != BluetoothDevice.BOND_BONDED) {
                val reason = if (bondState == null) "Pairing timed out. The controller may have left pairing mode."
                else "Pairing with ${d.label} failed."
                phase = PairPhase.Failed(reason, device = d)
                return@launch
            }
            phase = PairPhase.Connecting(d)
            val o = graph.bonds.ensureConnected(
                d.address,
                isInputUp = { graph.input.controllers.value.any { matchesNew(it, profile, before) } },
            ) { a -> attempts += "${a.method}: ${a.outcome}" }
            if (o is Outcome.NeedsUser) phase = PairPhase.WaitingForUser(o.instruction, d)
        }
    }

    fun openAndroidPairing() {
        bondJob?.cancel()
        // Leaving the Searching phase stops our own search, so both don't pair at once.
        phase = PairPhase.WaitingForUser("Pair the controller in Android's screen, then come back here.", phase.device)
        SystemScreens.openPairingFallback(graph.app)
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
    // The TV box's Bluetooth service can crash and restart while pairing.
    LaunchedEffect(bt.enabled) {
        if (bt.enabled || (phase !is PairPhase.Bonding && phase !is PairPhase.Connecting)) return@LaunchedEffect
        bondJob?.cancel()
        phase = PairPhase.Failed(
            "Bluetooth on this TV box restarted by itself. It's not your fault.",
            detail = "Other controllers may have disconnected. Turn them back on afterwards.",
            device = phase.device,
        )
    }
    // Keep discovery running while searching (classic runs end after ~12 s; LE scans run until stopped).
    LaunchedEffect(phase is PairPhase.Searching, vm.scanNonce) {
        if (phase !is PairPhase.Searching) return@LaunchedEffect
        val started = System.currentTimeMillis()
        try {
            while (phase is PairPhase.Searching && System.currentTimeMillis() - started < SEARCH_TIMEOUT_MS) {
                searchingForLong = System.currentTimeMillis() - started >= ANDROID_HELP_AFTER_MS
                if (!graph.bluetooth.state.value.discovering) {
                    graph.bluetooth.startDiscovery(
                        lowEnergyOnly = profile.transport == Transport.LOW_ENERGY,
                        shareRadio = graph.input.controllers.value.isNotEmpty(),
                    )
                }
                delay(2000)
            }
            if (phase is PairPhase.Searching) phase = PairPhase.Failed("Couldn't find the controller.")
        } finally {
            graph.bluetooth.stopDiscovery()
        }
    }
    // Auto-pick an exact match.
    LaunchedEffect(bt.found, phase) {
        if (phase !is PairPhase.Searching || autoBonded || profile.isGenericLike()) return@LaunchedEffect
        available.firstOrNull { it.profileId == profile.id }?.let { autoBonded = true; bondTo(it) }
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
    val connectedAlready = alreadyConnected.takeIf { !ignoreAlready && phase !is PairPhase.Connected }
    val needsHelp = phase is PairPhase.Failed || phase is PairPhase.WaitingForUser
    val hasAndroidScreen = caps.hasTvPairingScreen || caps.hasBluetoothSettingsScreen
    val androidHelp: @Composable () -> Unit = {
        if (hasAndroidScreen) AndroidPairingHelp(pairingCombo(vm.steps), ::openAndroidPairing)
    }
    val actions: @Composable () -> Unit = actions@{
        if (connectedAlready != null) {
            PrimaryButton("It's working, continue", vm::next)
            SecondaryButton("Pair another one", { ignoreAlready = true })
            return@actions
        }
        if (hasAndroidScreen && needsHelp) PrimaryButton(OPEN_ANDROID_PAIRING, ::openAndroidPairing)
        if (hasAndroidScreen && !needsHelp) SecondaryButton(OPEN_ANDROID_PAIRING, ::openAndroidPairing)
        if (phase is PairPhase.Searching || needsHelp) SecondaryButton("Search again", { vm.perform(com.padpilot.scenarios.FixAction.RESTART_SCAN) {} })
    }
    // Keyed so focus returns to the bar when its buttons are swapped.
    key(connectedAlready != null, needsHelp) {
        StepPage(vm, actions = actions) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Body(step.body)
                if (connectedCount >= caps.softControllerLimit) {
                    Text(
                        "You already have $connectedCount controllers connected. Bluetooth may be full: disconnect one if pairing fails.",
                        color = PP.warn,
                    )
                }
                if (connectedAlready != null) {
                    Text("Controller ${connectedAlready.number} (${connectedAlready.name}) is already connected.", color = PP.good, style = MaterialTheme.typography.titleMedium)
                    return@Column
                }
                if (sameTypeAtStart.isNotEmpty() && phase is PairPhase.Searching) StaysConnected(sameTypeAtStart)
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
                        val candidates = available.filter { candidateScore(it, profile) > 0 }.sortedByDescending { candidateScore(it, profile) * 1000 + (it.rssi ?: -200) }
                        val others = available.filter { candidateScore(it, profile) == 0 && it.name != null }
                        if (candidates.isEmpty() && searchingForLong) androidHelp()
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
                            Text("Paired. Waiting for ${p.device.label} to connect…", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    is PairPhase.Connected -> Text("✓ Connected as Controller ${p.c.number}", color = PP.good, style = MaterialTheme.typography.headlineSmall)
                    is PairPhase.Failed -> {
                        Text(p.reason, color = PP.bad, style = MaterialTheme.typography.titleMedium)
                        p.detail?.let { Text(it, color = PP.text) }
                        androidHelp()
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            val device = p.device
                            if (device != null) PrimaryButton("Pair it again", { vm.pairAgain(device.label, device.address) })
                            else PrimaryButton("Try again", { vm.perform(com.padpilot.scenarios.FixAction.RESTART_SCAN) {} })
                            SecondaryButton("What went wrong?", { vm.openTroubleshoot("pair-failed") })
                        }
                    }
                    is PairPhase.WaitingForUser -> {
                        Text(p.instruction, color = PP.warn, style = MaterialTheme.typography.titleMedium)
                        androidHelp()
                        p.device?.let { device -> PrimaryButton("Pair it again", { vm.pairAgain(device.label, device.address) }) }
                        Text("PadPilot moves on as soon as the controller sends input.", color = PP.textDim)
                    }
                }
                if (phase !is PairPhase.Connected) ReconnectLoopHint(bt.reconnectLoops, vm.steps)
                attempts.takeLast(4).forEach { Text(it, color = PP.textDim, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

@Composable
private fun AndroidPairingHelp(combo: ButtonComboStep?, onOpen: () -> Unit) {
    val pairingMode = if (combo == null) "Put the controller in pairing mode again."
    else "Put the controller in pairing mode again: hold ${combo.buttons.joinToString(" + ")} for about ${combo.holdSeconds} seconds."
    Column(
        Modifier.fillMaxWidth().background(PP.card, RoundedCornerShape(12.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Try Android's pairing screen", style = MaterialTheme.typography.titleMedium, color = PP.text)
        listOf(pairingMode, "Press the button below.", "Pick your controller in the list.").forEachIndexed { index, action ->
            MarkedItem("${index + 1}.") { Text(action, color = PP.text) }
        }
        PrimaryButton(OPEN_ANDROID_PAIRING, onOpen)
    }
}

/** A controller that connects and drops straight away is replaying a pairing this device has forgotten. */
@Composable
private fun ReconnectLoopHint(loops: Map<String, String>, steps: List<GuideStep>) {
    val name = loops.values.firstOrNull() ?: return
    val combo = pairingCombo(steps)?.buttons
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

    val stillMissing = working == null && candidates.isEmpty() && elapsed > 15_000
    val silent = working == null && candidates.isNotEmpty() && elapsed > 12_000

    // No starting focus: the button press that tests the controller would also click it.
    StepPage(vm, focusActions = false, actions = {
        if (stillMissing || silent) PrimaryButton("Forget it and pair again", { vm.perform(com.padpilot.scenarios.FixAction.FORGET_AND_REPAIR) {} })
        if (stillMissing) SecondaryButton("Open Bluetooth settings", { SystemScreens.openBluetoothSettings(graph.app) })
    }) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when {
                working != null -> {
                    Text("✓ Controller ${working.number} is working!", color = PP.good, style = MaterialTheme.typography.headlineSmall)
                    InputStrip((working.profile ?: profile).art, working.live, Modifier.widthIn(max = 520.dp), height = 44.dp)
                }
                candidates.isEmpty() -> {
                    Text("Waiting for the controller to connect…", style = MaterialTheme.typography.titleLarge)
                    Text("${profile.switchOnFor(vm.variantId).asText} It should then appear in the controller list.", color = PP.textDim)
                    if (stillMissing) Text("Still nothing? It may be paired but not connecting.", color = PP.warn)
                }
                else -> {
                    Text("Press any button or move a stick on the controller.", style = MaterialTheme.typography.titleLarge)
                    InputStrip(profile.art, candidates.first().live, Modifier.widthIn(max = 520.dp), height = 44.dp)
                    if (silent) Text("Connected but nothing happens? That's a known Bluetooth glitch.", color = PP.warn)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- done step

@Composable
private fun DoneStepView(step: DoneStep, profile: ControllerProfile, vm: GuideViewModel) {
    StepPage(vm, actions = {
        PrimaryButton("Connect another controller", vm::home)
        SecondaryButton("Start this guide again", { vm.start(profile) })
    }) {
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
        }
    }
}
