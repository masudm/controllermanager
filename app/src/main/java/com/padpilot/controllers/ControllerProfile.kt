package com.padpilot.controllers

import com.padpilot.guide.Control
import com.padpilot.guide.GuideStep

/**
 * Everything PadPilot knows about one kind of controller.
 *
 * To add a controller: create a file in `controllers/profiles/`, build a [ControllerProfile]
 * with the [profile] DSL and add it to [ControllerCatalog.all]. Nothing else needs to change.
 */
data class ControllerProfile(
    val id: String,
    val displayName: String,
    val maker: String,
    val art: ArtSpec,
    val matcher: ControllerMatcher,
    val transport: Transport,
    val features: Set<ControllerFeature>,
    val quirks: Set<Quirk>,
    /** Model variants (e.g. 8BitDo SN30 Pro vs Ultimate). Steps can be limited to a variant. */
    val variants: List<Variant>,
    val steps: List<GuideStep>,
    /** Short facts shown on the profile's intro page. */
    val notes: List<String>,
    val switchOn: SwitchOn,
    /** Extra scenario ids offered on every step of this controller's guide. */
    val extraScenarios: List<String> = emptyList(),
    val sortOrder: Int = 100,
) {
    fun stepsFor(variantId: String?): List<GuideStep> =
        steps.filter { it.onlyForVariants.isEmpty() || (variantId != null && variantId in it.onlyForVariants) }

    fun switchOnFor(variantId: String?): SwitchOn = variants.firstOrNull { it.id == variantId }?.switchOn ?: switchOn
    fun variantFor(name: String): Variant? = variants.firstOrNull { variant -> variant.names.any { it.containsMatchIn(name) } }

    fun has(quirk: Quirk) = quirk in quirks
    fun supports(feature: ControllerFeature) = feature in features
}

data class Variant(
    val id: String,
    val label: String,
    val description: String = "",
    /** Overrides the profile's way of switching on. */
    val switchOn: SwitchOn? = null,
    /** Bluetooth names that identify this model. */
    val names: List<Regex> = emptyList(),
)

/** How to switch on an already paired controller so it reconnects. */
data class SwitchOn(
    val buttons: List<String>,
    val highlight: Set<Control> = emptySet(),
    val before: List<String> = emptyList(),
    val tips: List<String> = emptyList(),
) {
    val asText: String
        get() {
            val press = if (buttons.isEmpty()) emptyList() else listOf("Press ${buttons.joinToString(" + ")}.")
            return (before + press).joinToString(" ")
        }
}

enum class Transport { CLASSIC, LOW_ENERGY, EITHER, USB_ONLY, VENDOR_APP }

enum class ControllerFeature(val label: String) {
    RUMBLE("Rumble"),
    TOUCHPAD("Touchpad"),
    LIGHTBAR("Light bar"),
    PLAYER_LEDS("Player LEDs"),
    MOTION("Motion sensors"),
    ADAPTIVE_TRIGGERS("Adaptive triggers"),
    HD_HAPTICS("HD haptics"),
    BATTERY("Battery level"),
    ANALOG_TRIGGERS("Analog triggers"),
    CLICKABLE_STICKS("Stick buttons (L3/R3)"),
    HOME_BUTTON("Home / guide button"),
    PADDLES("Back paddles"),
}

/**
 * Quirks change how the guide engine behaves, not just what it says.
 * Each one maps to scenarios and/or automatic steps.
 */
enum class Quirk(val summary: String) {
    FORGET_BEFORE_EVERY_PAIR(
        "Does not reliably reconnect: the old pairing must be removed and the controller paired again each session."
    ),
    GHOST_CONNECTION(
        "Can show as 'connected' while sending no input. Fix: forget and pair again."
    ),
    REMEMBERS_ONE_HOST(
        "Only remembers one Bluetooth host. Pairing here unpairs it from your console/PC, and vice-versa."
    ),
    WAKES_CONSOLE(
        "Pressing the home button reconnects it to a nearby console if that console was the last host."
    ),
    MODE_SELECT_REQUIRED(
        "Has several input modes chosen by a button combo at power-on. The wrong mode = wrong or missing buttons."
    ),
    FIRMWARE_MAY_BE_REQUIRED(
        "Older firmware may not pair or may mis-map buttons. Firmware updates need a PC/phone app."
    ),
    BLUETOOTH_MODE_MUST_BE_ENABLED(
        "Bluetooth must be permanently switched on with a one-time online tool before it can pair at all."
    ),
    PAIRS_AS_SEPARATE_HALVES("Each half pairs as its own controller."),
    LIMITED_ANDROID_SUPPORT("Works only partly with Android's built-in controller support."),
    VENDOR_APP_PAIRING("Paired through the manufacturer's own app or settings screen instead of Bluetooth settings."),
    KNOWN_INPUT_LAG("Some Android devices report input lag over Bluetooth."),
    PAIRING_CONFIRMATION_POPUP("Android may show a pop-up asking you to confirm pairing."),
    LOW_ENERGY_ONLY("Uses Bluetooth Low Energy. Older Bluetooth stacks may need location services turned on to find it."),
}
