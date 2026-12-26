package com.padpilot.ui.guide

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.padpilot.bluetooth.matchingPairings
import com.padpilot.controllers.Quirk
import com.padpilot.controllers.SwitchOn
import com.padpilot.guide.ForgetOldPairingStep
import com.padpilot.ui.LocalBridge
import com.padpilot.ui.theme.PP
import com.padpilot.ui.theme.PrimaryButton
import com.padpilot.ui.theme.SecondaryButton

/** Shows how to reconnect first, then says what pairing again will do before anything is forgotten. */
@Composable
fun RepairIntro(request: RepairRequest, vm: GuideViewModel) {
    val graph = LocalBridge.current.graph
    val controllers by graph.input.controllers.collectAsState()
    val bt by graph.bluetooth.state.collectAsState()
    val connectedNow = controllers.any { controller ->
        matchingPairings(bt.bonded, controller.bluetoothAddress, controller.name).any { it.address in request.addresses }
    }
    val reconnectFirst = !request.wasConnected && !request.profile.has(Quirk.FORGET_BEFORE_EVERY_PAIR)
    var showReconnect by remember(request) { mutableStateOf(reconnectFirst) }
    val reconnected = !request.wasConnected && connectedNow

    // Keyed so the new buttons get focus when the screen changes.
    key(reconnected, showReconnect) {
        when {
            reconnected -> GuidePage(actions = { PrimaryButton("Done", vm::cancelRepair) }) {
                Text("✓ ${request.label} is connected again. Nothing to fix.", color = PP.good, style = MaterialTheme.typography.titleMedium)
            }
            showReconnect -> ReconnectScreen(request, onStillOff = { showReconnect = false }, onCancel = vm::cancelRepair)
            else -> PairAgainScreen(request, onPair = vm::confirmRepair, onCancel = vm::cancelRepair)
        }
    }
}

@Composable
private fun ReconnectScreen(request: RepairRequest, onStillOff: () -> Unit, onCancel: () -> Unit) {
    val switchOn = request.profile.switchOnFor(request.variantId)
    GuidePage(actions = {
        PrimaryButton("It didn't connect", onStillOff)
        SecondaryButton("Cancel", onCancel)
    }) {
        BesideArt(request.profile, switchOn.highlight, request.variantId) { ReconnectInstructions(switchOn) }
    }
}

@Composable
private fun ReconnectInstructions(switchOn: SwitchOn) {
    val pressNumber = switchOn.before.size + 1
    val waitNumber = if (switchOn.buttons.isEmpty()) pressNumber else pressNumber + 1
    val press = if (switchOn.buttons.size > 1) "Hold together:" else "Press:"
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Heading("First, try turning it on")
        switchOn.before.forEachIndexed { index, action -> MarkedItem("${index + 1}.") { ActionText(action) } }
        if (switchOn.buttons.isNotEmpty()) {
            MarkedItem("$pressNumber.") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(press, style = MaterialTheme.typography.titleMedium, color = PP.text)
                    ButtonChips(switchOn.buttons)
                }
            }
        }
        MarkedItem("$waitNumber.") {
            Text("Wait a few seconds. This page tells you when it's connected.", color = PP.good, style = MaterialTheme.typography.titleMedium)
        }
        switchOn.tips.forEach { tip -> MarkedItem("•") { Text(tip, color = PP.textDim) } }
    }
}

@Composable
private fun PairAgainScreen(request: RepairRequest, onPair: () -> Unit, onCancel: () -> Unit) {
    val canForget = request.profile.steps.any { it is ForgetOldPairingStep }
    val pairLabel = if (canForget) "Pair it again" else "Open the guide"
    GuidePage(actions = {
        // Cancel comes first for a connected controller, so a double press can't forget it.
        if (request.wasConnected) SecondaryButton("Cancel", onCancel)
        PrimaryButton(pairLabel, onPair)
        if (!request.wasConnected) SecondaryButton("Cancel", onCancel)
    }) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            PairAgainHeading(request)
            Bullets(repairOutline(request, canForget))
        }
    }
}

@Composable
private fun PairAgainHeading(request: RepairRequest) {
    if (request.wasConnected) {
        Heading("Connected, but not working properly?")
        Body("If its buttons do nothing, pairing it again usually fixes that. It will disconnect while this happens.")
        return
    }
    if (request.profile.has(Quirk.FORGET_BEFORE_EVERY_PAIR)) {
        Heading("This controller needs pairing again")
        Body("${request.profile.displayName}s don't reconnect by themselves. You need to pair them each time.")
        return
    }
    Heading("Let's pair it again")
}

@Composable
private fun Heading(text: String) = Text(text, style = MaterialTheme.typography.titleLarge, color = PP.text)

private fun repairOutline(request: RepairRequest, canForget: Boolean): List<String> {
    if (!canForget) return listOf("PadPilot opens the guide for this controller. No pairing is removed.")
    return listOf(forgetOutline(request), "The next pages show you which buttons to hold.")
}

private fun forgetOutline(request: RepairRequest): String = when (request.addresses.size) {
    0 -> "PadPilot removes every ${request.profile.displayName} pairing on this device."
    1 -> "PadPilot removes the pairing for ${request.label} from this device. Your other controllers stay paired."
    else -> "PadPilot removes the pairings of all ${request.addresses.size} controllers named ${request.label}, " +
        "because this Android version can't tell them apart. Each needs pairing again."
}
