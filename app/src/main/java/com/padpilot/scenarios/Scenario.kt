package com.padpilot.scenarios

import com.padpilot.controllers.ControllerProfile
import com.padpilot.platform.SystemCapabilities

/**
 * A "this isn't happening" situation: a symptom the user recognises, why it happens and
 * what to do. Fixes can carry an [FixAction] the app performs for the user.
 *
 * To add one: add it to [ScenarioCatalog.all] and reference its id from a step's
 * `troubleshooting` list or a profile's `extraScenarios`.
 */
data class Scenario(
    val id: String,
    val symptom: String,
    val why: String,
    val fixes: List<Fix>,
    /** Hide when it cannot apply (e.g. location-services advice on Android 12+). */
    val relevantWhen: (ScenarioContext) -> Boolean = { true },
)

data class Fix(val text: String, val action: FixAction? = null)

enum class FixAction(val label: String) {
    FORGET_AND_REPAIR("Forget it and pair again"),
    RESTART_SCAN("Search again"),
    OPEN_TV_PAIRING("Open Android's pairing screen"),
    OPEN_BLUETOOTH_SETTINGS("Open Bluetooth settings"),
    RESTART_BLUETOOTH("Restart Bluetooth"),
    FORGET_UNUSED("Forget controllers that aren't connected"),
    OPEN_LOCATION_SETTINGS("Open location settings"),
    GRANT_PERMISSIONS("Grant permissions"),
    OPEN_POWER_TOOLS("Open power tools"),
}

data class ScenarioContext(
    val profile: ControllerProfile?,
    val caps: SystemCapabilities,
    val connectedControllers: Int,
    val locationEnabled: Boolean,
    val hasPermissions: Boolean,
)
