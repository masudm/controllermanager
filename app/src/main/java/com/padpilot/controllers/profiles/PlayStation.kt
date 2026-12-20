package com.padpilot.controllers.profiles

import com.padpilot.controllers.ArtSpec
import com.padpilot.controllers.ControllerFeature.*
import com.padpilot.controllers.ControllerMatcher
import com.padpilot.controllers.ControllerProfile
import com.padpilot.controllers.FaceLabels
import com.padpilot.controllers.HardwareId
import com.padpilot.controllers.Quirk
import com.padpilot.controllers.StickLayout
import com.padpilot.controllers.Transport
import com.padpilot.controllers.Variant
import com.padpilot.controllers.names
import com.padpilot.guide.ButtonComboStep
import com.padpilot.guide.Control
import com.padpilot.guide.InfoStep

private const val SONY = 0x054C

val DualSense = ControllerProfile(
    id = "dualsense",
    displayName = "PlayStation 5 DualSense",
    maker = "Sony",
    art = ArtSpec(
        layout = StickLayout.SYMMETRIC, faceLabels = FaceLabels.SHAPES,
        bodyColor = 0xFFECEEF2, accentColor = 0xFF1B1E24, hasTouchpad = true, hasLightbar = true,
        hasCaptureButton = true,
    ),
    matcher = ControllerMatcher(
        ids = listOf(HardwareId(SONY, 0x0CE6), HardwareId(SONY, 0x0DF2)),
        names = names("DualSense"),
    ),
    transport = Transport.CLASSIC,
    features = setOf(RUMBLE, TOUCHPAD, LIGHTBAR, PLAYER_LEDS, MOTION, ADAPTIVE_TRIGGERS, HD_HAPTICS, BATTERY,
        ANALOG_TRIGGERS, CLICKABLE_STICKS, HOME_BUTTON),
    quirks = setOf(Quirk.REMEMBERS_ONE_HOST, Quirk.WAKES_CONSOLE, Quirk.PAIRING_CONFIRMATION_POPUP),
    variants = listOf(
        Variant("standard", "DualSense"),
        Variant("edge", "DualSense Edge", "Has back paddles and swappable sticks"),
    ),
    steps = listOf(
        CommonSteps.charge(" If it was last used with a PS5, turn the PS5 fully off so the controller doesn't reconnect to it."),
        ButtonComboStep(
            id = "power-off",
            title = "Turn the controller off",
            buttons = listOf("PS"),
            highlight = setOf(Control.HOME),
            holdSeconds = 10,
            expect = "The light bar goes dark.",
            body = "Skip this if it's already off.",
            troubleshooting = listOf("wakes-console"),
        ),
        CommonSteps.forgetOld(),
        ButtonComboStep(
            id = "pair-mode",
            title = "Put it in pairing mode",
            buttons = listOf("Create", "PS"),
            highlight = setOf(Control.CAPTURE, Control.HOME),
            holdSeconds = 3,
            expect = "The light bar starts blinking quickly (double-flashes).",
            startFrom = "Controller off",
            body = "Create is the small button to the left of the touchpad. Hold both until the light bar blinks.",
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
    ),
    extraScenarios = listOf("console-lost-pairing", "firmware", "touchpad-not-working", "rumble-not-working"),
    sortOrder = 10,
)

val DualShock4 = ControllerProfile(
    id = "dualshock4",
    displayName = "PlayStation 4 DualShock 4",
    maker = "Sony",
    art = ArtSpec(
        layout = StickLayout.SYMMETRIC, faceLabels = FaceLabels.SHAPES,
        bodyColor = 0xFF2A2E36, accentColor = 0xFF8FA3BF, hasTouchpad = true, hasLightbar = true,
        hasCaptureButton = true,
    ),
    matcher = ControllerMatcher(
        ids = listOf(HardwareId(SONY, 0x05C4), HardwareId(SONY, 0x09CC), HardwareId(SONY, 0x0BA0)),
        names = names("^Wireless Controller$", "DUALSHOCK ?4"),
    ),
    transport = Transport.CLASSIC,
    features = setOf(RUMBLE, TOUCHPAD, LIGHTBAR, MOTION, BATTERY, ANALOG_TRIGGERS, CLICKABLE_STICKS, HOME_BUTTON),
    quirks = setOf(Quirk.REMEMBERS_ONE_HOST, Quirk.WAKES_CONSOLE, Quirk.KNOWN_INPUT_LAG, Quirk.PAIRING_CONFIRMATION_POPUP),
    variants = emptyList(),
    steps = listOf(
        CommonSteps.charge(" Turn off any PS4 nearby."),
        ButtonComboStep(
            id = "power-off", title = "Turn the controller off", buttons = listOf("PS"),
            highlight = setOf(Control.HOME), holdSeconds = 10, expect = "The light bar goes dark.",
            body = "Skip this if it's already off.",
        ),
        CommonSteps.forgetOld(),
        ButtonComboStep(
            id = "pair-mode",
            title = "Put it in pairing mode",
            buttons = listOf("Share", "PS"),
            highlight = setOf(Control.CAPTURE, Control.HOME),
            holdSeconds = 3,
            expect = "The light bar double-flashes white/blue repeatedly.",
            startFrom = "Controller off",
            body = "Share is the small button left of the touchpad.",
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
    displayName = "PlayStation 3 DualShock 3",
    maker = "Sony",
    art = ArtSpec(
        layout = StickLayout.SYMMETRIC, faceLabels = FaceLabels.SHAPES,
        bodyColor = 0xFF1E2026, accentColor = 0xFF9AA0A6,
    ),
    matcher = ControllerMatcher(ids = listOf(HardwareId(SONY, 0x0268)), names = names("PLAYSTATION\\(R\\)3", "Sony PLAYSTATION")),
    transport = Transport.CLASSIC,
    features = setOf(RUMBLE, ANALOG_TRIGGERS, CLICKABLE_STICKS, HOME_BUTTON, MOTION),
    quirks = setOf(Quirk.LIMITED_ANDROID_SUPPORT, Quirk.REMEMBERS_ONE_HOST),
    variants = emptyList(),
    steps = listOf(
        InfoStep(
            id = "ds3-intro",
            title = "DualShock 3 pairs by cable",
            body = "The PS3 controller doesn't have a pairing mode. It learns its host over USB. NVIDIA SHIELD supports this. Most other Android devices don't support it wirelessly.",
            bullets = listOf(
                "Use a USB data cable (mini-USB).",
                "Genuine Sony controllers work best. Many clones don't pair wirelessly at all.",
            ),
            troubleshooting = listOf("wired-alternative"),
        ),
        InfoStep(
            id = "ds3-plug",
            title = "Plug it in, then unplug",
            body = "Plug the controller into the TV box. Wait 5 seconds, unplug it, then press the PS button.",
            highlight = setOf(Control.HOME),
            troubleshooting = listOf("pair-failed", "wired-alternative"),
        ),
        CommonSteps.verify(),
        CommonSteps.done("If it stops connecting wirelessly, plug it in once more to re-learn this box."),
    ),
    notes = listOf("Pairs via USB cable, not a button combo.", "Wireless support varies outside SHIELD."),
    sortOrder = 25,
)
