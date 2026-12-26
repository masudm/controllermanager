package com.padpilot.guide

/** Controls on a controller drawing that a step can highlight. */
enum class Control(val label: String) {
    DPAD("D-pad"), A("bottom face button"), B("right face button"), X("left face button"), Y("top face button"),
    L1("L1/LB"), R1("R1/RB"), L2("L2/LT"), R2("R2/RT"), L3("left stick"), R3("right stick"),
    START("Start/Menu"), SELECT("Select/View"), HOME("Home/Guide"), CAPTURE("Share/Create/Capture"),
    PAIR("Pair/Sync button"), TOUCHPAD("Touchpad"),
}

/**
 * One page of a guide. Steps are plain data so profiles stay declarative; each type has a
 * matching composable in `ui/guide/StepContent.kt`.
 *
 * [troubleshooting] lists scenario ids (see ScenarioCatalog) offered by the
 * "This isn't happening" button on this page, before the global ones.
 */
sealed interface GuideStep {
    val id: String
    val title: String
    val troubleshooting: List<String>
    val onlyForVariants: Set<String>
}

/** Plain instructions, optionally with a drawing that highlights controls. */
data class InfoStep(
    override val id: String,
    override val title: String,
    val body: String,
    val bullets: List<String> = emptyList(),
    val highlight: Set<Control> = emptySet(),
    /** Shown as text plus a QR code (TVs have no browser). */
    val link: String? = null,
    override val troubleshooting: List<String> = emptyList(),
    override val onlyForVariants: Set<String> = emptySet(),
) : GuideStep

/** "Hold these buttons until the light does X" — the core of most pairing guides. */
data class ButtonComboStep(
    override val id: String,
    override val title: String,
    val buttons: List<String>,
    val highlight: Set<Control>,
    val holdSeconds: Int,
    val expect: String,
    /** What to do before holding the buttons, one short action each. */
    val before: List<String> = emptyList(),
    val tips: List<String> = emptyList(),
    override val troubleshooting: List<String> = emptyList(),
    override val onlyForVariants: Set<String> = emptySet(),
) : GuideStep

/** Earlier combos pick the controller's mode; the last one starts pairing. */
fun pairingCombo(steps: List<GuideStep>): ButtonComboStep? = steps.filterIsInstance<ButtonComboStep>().lastOrNull()

/** Pick a model / mode variant; later steps can be limited to a variant. */
data class ChooseVariantStep(
    override val id: String,
    override val title: String,
    val body: String,
    override val troubleshooting: List<String> = emptyList(),
    override val onlyForVariants: Set<String> = emptySet(),
) : GuideStep

/** Yes/No check. "No" opens the troubleshooting panel on [noScenario]. */
data class QuestionStep(
    override val id: String,
    override val title: String,
    val question: String,
    val detail: String = "",
    val yesLabel: String = "Yes",
    val noLabel: String = "No",
    val noScenario: String,
    override val troubleshooting: List<String> = emptyList(),
    override val onlyForVariants: Set<String> = emptySet(),
) : GuideStep

/** Remove stale pairings for this controller. Engine-driven. */
data class ForgetOldPairingStep(
    override val id: String = "forget-old",
    override val title: String = "Clear old pairings",
    /** true = always forget (e.g. Stadia), false = offer it but allow skipping. */
    val always: Boolean = false,
    val body: String = "",
    override val troubleshooting: List<String> = listOf("forget-failed", "pair-failed"),
    override val onlyForVariants: Set<String> = emptySet(),
) : GuideStep

/** Scan + pair + connect. Engine-driven, picks the best method for this device. */
data class PairStep(
    override val id: String = "pair",
    override val title: String = "Pair",
    val body: String = "",
    override val troubleshooting: List<String> = listOf(
        "not-found", "pairing-mode-timeout", "pair-failed", "confirm-popup", "pin-prompt",
        "pairs-then-drops", "connects-elsewhere", "location-off", "permission-denied", "bluetooth-limit",
    ),
    override val onlyForVariants: Set<String> = emptySet(),
) : GuideStep

/** Wait for real input from the controller. Engine-driven. */
data class VerifyInputStep(
    override val id: String = "verify",
    override val title: String = "Test it",
    override val troubleshooting: List<String> = listOf(
        "ghost-connection", "wrong-buttons", "some-buttons-missing", "pairs-then-drops", "lag",
    ),
    override val onlyForVariants: Set<String> = emptySet(),
) : GuideStep

/** Final page. [afterNotes] are things to remember next time. */
data class DoneStep(
    override val id: String = "done",
    override val title: String = "Connected",
    val afterNotes: List<String> = emptyList(),
    override val troubleshooting: List<String> = listOf(
        "reconnect-fails", "random-disconnects", "lag", "rumble-not-working", "touchpad-not-working",
    ),
    override val onlyForVariants: Set<String> = emptySet(),
) : GuideStep
