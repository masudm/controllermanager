package com.padpilot.ui.guide

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.padpilot.AppGraph
import com.padpilot.bluetooth.Attempt
import com.padpilot.bluetooth.Outcome
import com.padpilot.controllers.ControllerCatalog
import com.padpilot.controllers.ControllerProfile
import com.padpilot.guide.ForgetOldPairingStep
import com.padpilot.guide.GuideStep
import com.padpilot.guide.PairStep
import com.padpilot.platform.AppLog
import com.padpilot.platform.SystemCapabilities
import com.padpilot.platform.SystemScreens
import com.padpilot.scenarios.FixAction
import com.padpilot.scenarios.ScenarioContext
import kotlinx.coroutines.launch

enum class Page { PICKER, GUIDE, POWER_TOOLS }

/**
 * Guide navigation and fix actions. Step *behaviour* lives in the step composables
 * (StepContent.kt); this class only knows where we are.
 */
class GuideViewModel(val graph: AppGraph) : ViewModel() {
    var page by mutableStateOf(Page.PICKER)
        private set
    var profile by mutableStateOf<ControllerProfile?>(null)
        private set
    var variantId by mutableStateOf<String?>(null)
        private set
    var stepIndex by mutableIntStateOf(0)
        private set
    /** Started from "Fix"/"Forget and pair again": forget steps always run. */
    var repairMode by mutableStateOf(false)
        private set
    /** Bumped to make the pair step restart its search. */
    var scanNonce by mutableIntStateOf(0)
        private set
    var guideStartedAt by mutableStateOf(0L)
        private set

    var troubleshootOpen by mutableStateOf(false)
    var expandedScenario by mutableStateOf<String?>(null)
    var reportOpen by mutableStateOf(false)
    var status by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
        private set

    val steps: List<GuideStep> get() = profile?.stepsFor(variantId) ?: emptyList()
    val step: GuideStep? get() = if (page == Page.GUIDE) steps.getOrNull(stepIndex) else null

    fun start(p: ControllerProfile, repair: Boolean = false, chosenVariantId: String? = null) {
        AppLog.i("Guide", "start ${p.id} repair=$repair")
        profile = p; variantId = null; stepIndex = 0; repairMode = repair
        guideStartedAt = System.currentTimeMillis()
        page = Page.GUIDE
        closeOverlays()
        // With model variants, the variant chooser comes first; chooseVariant() then jumps.
        if (repair && p.variants.isEmpty()) jumpToRepair()
        // A favourite already says which variant: skip the chooser.
        chosenVariantId?.let(::chooseVariant)
    }

    private fun jumpToRepair() {
        if (!jumpTo<ForgetOldPairingStep>() && !jumpTo<PairStep>()) next()
    }

    fun chooseVariant(id: String) {
        variantId = id
        AppLog.i("Guide", "variant $id")
        if (repairMode) { closeOverlays(); jumpToRepair() } else next()
    }

    fun next() {
        if (stepIndex < steps.lastIndex) stepIndex++
        closeOverlays()
        step?.let { AppLog.i("Guide", "step ${it.id}") }
    }

    /** Returns false when there is nothing to go back to (let the system handle Back). */
    fun back(): Boolean {
        when {
            reportOpen -> reportOpen = false
            troubleshootOpen -> troubleshootOpen = false
            page == Page.POWER_TOOLS -> page = if (profile != null) Page.GUIDE else Page.PICKER
            page == Page.GUIDE && stepIndex > 0 -> stepIndex--
            page == Page.GUIDE -> home()
            else -> return false
        }
        return true
    }

    fun home() {
        page = Page.PICKER; profile = null; variantId = null; stepIndex = 0; repairMode = false
        closeOverlays()
    }

    fun openPowerTools() { closeOverlays(); page = Page.POWER_TOOLS }

    fun openTroubleshoot(scenarioId: String? = null) {
        expandedScenario = scenarioId
        troubleshootOpen = true
    }

    private fun closeOverlays() { troubleshootOpen = false; reportOpen = false; expandedScenario = null }

    private inline fun <reified T : GuideStep> jumpTo(): Boolean {
        val i = steps.indexOfFirst { it is T }
        if (i >= 0) { stepIndex = i; return true }
        return false
    }

    fun scenarioContext(caps: SystemCapabilities, hasPermissions: Boolean, locationEnabled: Boolean) = ScenarioContext(
        profile = profile,
        caps = caps,
        connectedControllers = graph.input.controllers.value.size,
        locationEnabled = locationEnabled,
        hasPermissions = hasPermissions,
    )

    /** Performs a troubleshooting fix. Some need the Activity (permissions) — passed in. */
    fun perform(action: FixAction, requestPermissions: () -> Unit) {
        AppLog.i("Guide", "fix ${action.name}")
        val ctx = graph.app
        when (action) {
            FixAction.FORGET_AND_REPAIR -> {
                val p = profile ?: ControllerCatalog.get("generic")!!
                start(p, repair = true)
                if (p.variants.isNotEmpty()) status = "Pick your model, then PadPilot will forget and re-pair it."
            }
            FixAction.RESTART_SCAN -> {
                closeOverlays()
                if (!jumpTo<PairStep>()) status = "This guide has no search step."
                scanNonce++
            }
            FixAction.OPEN_TV_PAIRING -> if (!SystemScreens.openPairingFallback(ctx)) status = "No system pairing screen on this device."
            FixAction.OPEN_BLUETOOTH_SETTINGS -> SystemScreens.tryStart(ctx, SystemScreens.bluetoothSettings())
            FixAction.OPEN_LOCATION_SETTINGS -> SystemScreens.tryStart(ctx, SystemScreens.locationSettings())
            FixAction.GRANT_PERMISSIONS -> requestPermissions()
            FixAction.OPEN_POWER_TOOLS -> openPowerTools()
            FixAction.RESTART_BLUETOOTH -> runTask("Restarting Bluetooth…") { log ->
                when (val o = graph.bonds.restartBluetooth(log)) {
                    Outcome.Done -> "Bluetooth restarted."
                    is Outcome.NeedsUser -> o.instruction
                    is Outcome.Failed -> "Couldn't restart Bluetooth: ${o.reason}"
                }
            }
            FixAction.FORGET_UNUSED -> runTask("Forgetting unused controllers…") { log -> forgetUnused(log) }
        }
    }

    suspend fun forgetUnused(log: (Attempt) -> Unit): String {
        val connectedNames = graph.input.controllers.value.map { it.name }.toSet()
        val connectedAddrs = graph.input.controllers.value.mapNotNull { it.bluetoothAddress?.uppercase() }.toSet()
        val unused = graph.bluetooth.bondedControllers().filter {
            it.connected != true && it.name !in connectedNames && it.address.uppercase() !in connectedAddrs
        }
        if (unused.isEmpty()) return "No unused controllers to forget."
        var done = 0
        for (d in unused) {
            when (val o = graph.bonds.forget(d.address, d.label, log)) {
                Outcome.Done -> done++
                is Outcome.NeedsUser -> return "Forgot $done. ${o.instruction}"
                is Outcome.Failed -> {}
            }
        }
        return "Forgot $done of ${unused.size} unused controllers."
    }

    private fun runTask(label: String, block: suspend ((Attempt) -> Unit) -> String) {
        if (busy) return
        busy = true; status = label
        viewModelScope.launch {
            val lines = mutableListOf<String>()
            val result = try {
                block { a -> lines += "${a.method}: ${a.outcome}"; status = "$label\n${lines.takeLast(3).joinToString("\n")}" }
            } catch (t: Throwable) { "Failed: ${t.message}" }
            status = result
            busy = false
        }
    }
}
