package com.padpilot.controllers.profiles

import com.padpilot.controllers.ArtSpec
import com.padpilot.controllers.ControllerFeature.*
import com.padpilot.controllers.ControllerMatcher
import com.padpilot.controllers.ControllerProfile
import com.padpilot.controllers.FaceLabels
import com.padpilot.controllers.HardwareId
import com.padpilot.controllers.Quirk
import com.padpilot.controllers.SwitchOn
import com.padpilot.controllers.Transport
import com.padpilot.controllers.Variant
import com.padpilot.controllers.names
import com.padpilot.guide.ButtonComboStep
import com.padpilot.guide.Control
import com.padpilot.guide.InfoStep

private const val SONY = 0x054C

private val playStationSwitchOn = SwitchOn(
    buttons = listOf("PS"),
    highlight = setOf(Control.HOME),
    tips = listOf(CommonSteps.PAIRING_LOST_TIP),
)

val DualSense = ControllerProfile(
    id = "dualsense",
    switchOn = playStationSwitchOn,
    displayName = "PlayStation 5 DualSense",
    maker = "Sony",
    art = ArtSpec(faceLabels = FaceLabels.SHAPES, hasTouchpad = true),
    matcher = ControllerMatcher(
        ids = listOf(HardwareId(SONY, 0x0CE6), HardwareId(SONY, 0x0DF2)),
        names = names("DualSense"),
    ),
    transport = Transport.CLASSIC,
    features = setOf(RUMBLE, TOUCHPAD, LIGHTBAR, PLAYER_LEDS, MOTION, ADAPTIVE_TRIGGERS, HD_HAPTICS, BATTERY,
        ANALOG_TRIGGERS, CLICKABLE_STICKS, HOME_BUTTON),
    quirks = setOf(Quirk.REMEMBERS_ONE_HOST, Quirk.WAKES_CONSOLE, Quirk.PAIRING_CONFIRMATION_POPUP),
    variants = emptyList(),
    steps = listOf(
        CommonSteps.charge("Turn your PS5 fully off."),
        CommonSteps.forgetOld(),
        ButtonComboStep(
            id = "pair-mode",
            title = "Put it in pairing mode",
            buttons = listOf("Create", "PS"),
            highlight = setOf(Control.CAPTURE, Control.HOME),
            holdSeconds = 3,
            expect = "the light bar flashes quickly.",
            before = listOf("Turn the controller OFF first. Hold PS for 10 seconds, until the light goes out."),
            tips = listOf("Create is the small button left of the touchpad."),
            troubleshooting = listOf("not-found", "wakes-console", "pairing-mode-timeout"),
        ),
        CommonSteps.pair(),
        CommonSteps.verify(),
        CommonSteps.done(
            "This controller remembers one host. To use it on a PS5 again, plug it into the PS5 with a USB cable and press PS.",
            "Next time here, press PS and it reconnects. If it doesn't, run this guide again.",
            "Adaptive triggers and HD haptics aren't available to Android apps over Bluetooth. With root, PadPilot can test the triggers.",
        ),
    ),
    notes = listOf(
        "Pairs over normal Bluetooth.",
        "Touchpad, motion and light bar need Android 12+ to be visible to apps.",
        "Pairing here disconnects it from your PS5 until you plug it back in.",
        "DualSense Edge pairs exactly the same way.",
    ),
    extraScenarios = listOf("console-lost-pairing", "firmware", "touchpad-not-working", "rumble-not-working"),
    sortOrder = 10,
)

val DualShock4 = ControllerProfile(
    id = "dualshock4",
    switchOn = playStationSwitchOn,
    displayName = "PlayStation 4 DualShock 4",
    maker = "Sony",
    art = ArtSpec(faceLabels = FaceLabels.SHAPES, hasTouchpad = true),
    matcher = ControllerMatcher(
        ids = listOf(HardwareId(SONY, 0x05C4), HardwareId(SONY, 0x09CC), HardwareId(SONY, 0x0BA0)),
        names = names("^Wireless Controller$", "DUALSHOCK ?4"),
    ),
    transport = Transport.CLASSIC,
    features = setOf(RUMBLE, TOUCHPAD, LIGHTBAR, MOTION, BATTERY, ANALOG_TRIGGERS, CLICKABLE_STICKS, HOME_BUTTON),
    quirks = setOf(Quirk.REMEMBERS_ONE_HOST, Quirk.WAKES_CONSOLE, Quirk.KNOWN_INPUT_LAG, Quirk.PAIRING_CONFIRMATION_POPUP),
    variants = emptyList(),
    steps = listOf(
        CommonSteps.charge("Turn off any PS4 nearby."),
        CommonSteps.forgetOld(),
        ButtonComboStep(
            id = "pair-mode",
            title = "Put it in pairing mode",
            buttons = listOf("Share", "PS"),
            highlight = setOf(Control.CAPTURE, Control.HOME),
            holdSeconds = 3,
            expect = "the light bar flashes white twice, again and again.",
            before = listOf("Turn the controller OFF first. Hold PS for 10 seconds, until the light goes out."),
            tips = listOf("Share is the small button left of the touchpad."),
            troubleshooting = listOf("not-found", "wakes-console", "pairing-mode-timeout"),
        ),
        CommonSteps.pair(),
        CommonSteps.verify(),
        CommonSteps.done(
            "To use it on a PS4 again, plug it in with a USB cable and press PS.",
            "If you notice lag, see 'Input is laggy' in This isn't happening.",
        ),
    ),
    notes = listOf("Shows up as \"Wireless Controller\".", "Some Android devices report input lag over Bluetooth."),
    extraScenarios = listOf("console-lost-pairing", "lag"),
    sortOrder = 20,
)

val DualShock3 = ControllerProfile(
    id = "dualshock3",
    switchOn = playStationSwitchOn,
    displayName = "PlayStation 3 DualShock 3",
    maker = "Sony",
    art = ArtSpec(faceLabels = FaceLabels.SHAPES),
    matcher = ControllerMatcher(ids = listOf(HardwareId(SONY, 0x0268)), names = names("PLAYSTATION\\(R\\)3", "Sony PLAYSTATION")),
    transport = Transport.CLASSIC,
    features = setOf(RUMBLE, ANALOG_TRIGGERS, CLICKABLE_STICKS, HOME_BUTTON, MOTION),
    quirks = setOf(Quirk.LIMITED_ANDROID_SUPPORT, Quirk.REMEMBERS_ONE_HOST),
    variants = emptyList(),
    steps = listOf(
        InfoStep(
            id = "ds3-intro",
            title = "DualShock 3 pairs by cable",
            body = "The PS3 controller pairs with a USB cable, not with buttons.",
            bullets = listOf(
                "It works on NVIDIA SHIELD. Most other Android devices only support it by cable.",
                "Use a mini-USB cable that carries data, not a charge-only one.",
                "Copies of the Sony controller often won't pair.",
            ),
            troubleshooting = listOf("wired-alternative"),
        ),
        InfoStep(
            id = "ds3-plug",
            title = "Plug it in, then unplug",
            body = "",
            bullets = listOf("Plug the controller into the TV box.", "Wait 5 seconds.", "Unplug it.", "Press the PS button."),
            highlight = setOf(Control.HOME),
            troubleshooting = listOf("pair-failed", "wired-alternative"),
        ),
        CommonSteps.verify(),
        CommonSteps.done("If it stops connecting wirelessly, plug it in once more to re-learn this box."),
    ),
    notes = listOf("Pairs via USB cable, not a button combo.", "Wireless support varies outside SHIELD."),
    sortOrder = 25,
)
