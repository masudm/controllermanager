package com.padpilot.controllers.profiles

import com.padpilot.controllers.ArtSpec
import com.padpilot.controllers.BodyShape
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
import com.padpilot.guide.ChooseVariantStep
import com.padpilot.guide.Control
import com.padpilot.guide.InfoStep
import com.padpilot.guide.QuestionStep

val Stadia = ControllerProfile(
    id = "stadia",
    displayName = "Stadia Controller",
    maker = "Google",
    art = ArtSpec(
        layout = StickLayout.SYMMETRIC, faceLabels = FaceLabels.XBOX,
        bodyColor = 0xFFF3F1EC, accentColor = 0xFFFF6A3D, hasCaptureButton = true,
    ),
    matcher = ControllerMatcher(ids = listOf(HardwareId(0x18D1, 0x9400)), names = names("^Stadia")),
    transport = Transport.LOW_ENERGY,
    features = setOf(RUMBLE, ANALOG_TRIGGERS, CLICKABLE_STICKS, HOME_BUTTON),
    quirks = setOf(
        Quirk.FORGET_BEFORE_EVERY_PAIR, Quirk.GHOST_CONNECTION, Quirk.BLUETOOTH_MODE_MUST_BE_ENABLED,
        Quirk.LOW_ENERGY_ONLY,
    ),
    variants = emptyList(),
    steps = listOf(
        QuestionStep(
            id = "bt-mode",
            title = "Bluetooth mode",
            question = "Has Bluetooth mode been enabled on this controller?",
            detail = "Stadia controllers were Wi-Fi only until Google's one-time Bluetooth update. Not sure? Choose Yes: the next step shows whether it worked.",
            yesLabel = "Yes / not sure",
            noLabel = "No",
            noScenario = "stadia-no-bt-mode",
        ),
        CommonSteps.forgetOld(
            always = true,
            body = "Stadia controllers often don't reconnect properly to SHIELD and other Android TV boxes, so PadPilot always removes the old pairing first.",
        ),
        ButtonComboStep(
            id = "pair-mode",
            title = "Put it in pairing mode",
            buttons = listOf("Y", "Stadia"),
            highlight = setOf(Control.Y, Control.HOME),
            holdSeconds = 2,
            expect = "The status light flashes orange.",
            startFrom = "Controller off",
            troubleshooting = listOf("stadia-no-bt-mode", "not-found", "pairing-mode-timeout"),
        ),
        CommonSteps.pair(),
        CommonSteps.verify(),
        CommonSteps.done(
            "The status light turns solid white when connected.",
            "Stadia controllers usually need pairing again each session here. Open PadPilot, pick Stadia, and it handles the forget + re-pair.",
            "If it ever says connected but does nothing, choose 'Forget it and pair again'.",
        ),
    ),
    notes = listOf(
        "Needs pairing again each time on many Android TV boxes (it connects but sends no input).",
        "PadPilot automatically removes the stale pairing first.",
        "Bluetooth mode had to be enabled with Google's tool (deadline 31 Dec 2024).",
    ),
    extraScenarios = listOf("ghost-connection", "reconnect-fails", "stadia-no-bt-mode"),
    sortOrder = 50,
)

val EightBitDo = ControllerProfile(
    id = "8bitdo",
    displayName = "8BitDo controllers",
    maker = "8BitDo",
    art = ArtSpec(
        layout = StickLayout.RETRO, faceLabels = FaceLabels.NINTENDO,
        bodyColor = 0xFFD9D6CF, accentColor = 0xFF6D5BA6, bodyShape = BodyShape.ROUNDED_RECT,
    ),
    matcher = ControllerMatcher(ids = listOf(HardwareId(0x2DC8)), names = names("8BitDo", "8Bitdo")),
    transport = Transport.CLASSIC,
    features = setOf(RUMBLE, ANALOG_TRIGGERS, CLICKABLE_STICKS, HOME_BUTTON, MOTION),
    quirks = setOf(Quirk.MODE_SELECT_REQUIRED, Quirk.FIRMWARE_MAY_BE_REQUIRED),
    variants = listOf(
        Variant("sn30pro", "SN30 Pro / SN30 Pro+", "Start + button combo picks the mode"),
        Variant("pro2", "Pro 2", "Mode switch on the back (S / A / X / D)"),
        Variant("ultimate", "Ultimate (Bluetooth) / Ultimate 2", "Mode switch or dock"),
        Variant("other", "Other 8BitDo", "Lite, Zero, SN30, M30…"),
    ),
    steps = listOf(
        ChooseVariantStep("which", "Which 8BitDo?", "8BitDo controllers have several modes. Android needs Android (D-input) mode."),
        CommonSteps.charge(),
        ButtonComboStep(
            id = "mode-sn30",
            title = "Power on in Android mode",
            buttons = listOf("Start", "B"),
            highlight = setOf(Control.START, Control.B),
            holdSeconds = 2,
            expect = "The LEDs light up. Turn it off first (hold Start ~6 s) if it was on.",
            startFrom = "Controller off",
            body = "Hold B and press Start to power on in Android/D-input mode.",
            onlyForVariants = setOf("sn30pro"),
            troubleshooting = listOf("wrong-buttons"),
        ),
        InfoStep(
            id = "mode-pro2",
            title = "Set the mode switch",
            body = "Slide the switch on the back to D (D-input / Android), then press Start to turn it on.",
            bullets = listOf("If buttons are mixed up later, try X (X-input). Some apps prefer it."),
            onlyForVariants = setOf("pro2"),
            troubleshooting = listOf("wrong-buttons"),
        ),
        InfoStep(
            id = "mode-ultimate",
            title = "Choose Bluetooth / D-input",
            body = "Set the switch to Bluetooth (or the Android/D-input mode for Ultimate 2), then press Home to turn it on.",
            bullets = listOf("2.4 GHz dongle mode doesn't use Bluetooth. You can plug the dongle into the TV box's USB port instead."),
            onlyForVariants = setOf("ultimate"),
            troubleshooting = listOf("wrong-buttons", "wired-alternative"),
        ),
        InfoStep(
            id = "mode-other",
            title = "Choose Android / D-input mode",
            body = "Most 8BitDo controllers power on in Android/D-input mode with Start + B. Check the manual for your model.",
            bullets = listOf("Start + X is usually X-input, Start + Y Switch, Start + A macOS."),
            onlyForVariants = setOf("other"),
            troubleshooting = listOf("wrong-buttons"),
        ),
        CommonSteps.forgetOld(body = "8BitDo stores one pairing per mode. Removing old pairings avoids connecting in the wrong mode."),
        ButtonComboStep(
            id = "pair-mode",
            title = "Pairing mode",
            buttons = listOf("Pair"),
            highlight = setOf(Control.PAIR),
            holdSeconds = 3,
            expect = "The LED blinks quickly.",
            body = "The Pair button is a small button on the top or back of the controller.",
            troubleshooting = listOf("not-found", "pairing-mode-timeout"),
        ),
        CommonSteps.pair(),
        CommonSteps.verify(),
        CommonSteps.done(
            "Next time, turn it on in the same mode and it reconnects.",
            "If one app (e.g. an emulator) gets the buttons wrong, try X-input mode for that app.",
        ),
    ),
    notes = listOf("Needs Android/D-input mode.", "Firmware updates fix many Android issues (8BitDo Ultimate Software)."),
    extraScenarios = listOf("wrong-buttons", "firmware"),
    sortOrder = 60,
)

val GameSir = ControllerProfile(
    id = "gamesir",
    displayName = "GameSir controllers",
    maker = "GameSir",
    art = ArtSpec(
        layout = StickLayout.OFFSET, faceLabels = FaceLabels.XBOX,
        bodyColor = 0xFF1F2227, accentColor = 0xFFFF8A00,
    ),
    matcher = ControllerMatcher(names = names("GameSir", "Gamesir")),
    transport = Transport.EITHER,
    features = setOf(RUMBLE, ANALOG_TRIGGERS, CLICKABLE_STICKS, HOME_BUTTON, MOTION),
    quirks = setOf(Quirk.MODE_SELECT_REQUIRED, Quirk.FIRMWARE_MAY_BE_REQUIRED),
    variants = listOf(
        Variant("t4pro", "T4 Pro", ""),
        Variant("g7pro", "G7 Pro", "Mode switch on the back"),
        Variant("x2s", "X2s Bluetooth (phone clip)", ""),
        Variant("nova", "Nova / Nova Lite / Nova 2 Lite", ""),
        Variant("other", "Other GameSir", ""),
    ),
    steps = listOf(
        ChooseVariantStep("which", "Which GameSir?", "GameSir controllers pick their mode with a button combo or switch. Android TV needs the Android / HID mode, not G-Touch or X-input."),
        CommonSteps.charge(),
        CommonSteps.forgetOld(),
        ButtonComboStep(
            id = "t4pro", title = "Power on in Android mode", buttons = listOf("A", "Home"),
            highlight = setOf(Control.A, Control.HOME), holdSeconds = 2,
            expect = "The LEDs flash: it's in pairing mode and appears as \"GameSir-T4 Pro\".",
            startFrom = "Controller off", onlyForVariants = setOf("t4pro"),
            troubleshooting = listOf("not-found", "wrong-buttons"),
        ),
        ButtonComboStep(
            id = "g7pro", title = "Bluetooth mode", buttons = listOf("Switch → Bluetooth", "then hold Home"),
            highlight = setOf(Control.HOME), holdSeconds = 3,
            expect = "The ring around the home button spins.",
            body = "Set the switch on the back to Bluetooth. Its Bluetooth mode is Android HID.",
            onlyForVariants = setOf("g7pro"),
            troubleshooting = listOf("not-found"),
        ),
        ButtonComboStep(
            id = "x2s", title = "Power on in HID mode", buttons = listOf("Pairing", "A"),
            highlight = setOf(Control.PAIR, Control.A), holdSeconds = 2,
            expect = "The LED flashes. HID mode is for Android 8+.",
            body = "Pairing + B is DS4 mode, and Pairing + X is G-Touch. Don't use those here.",
            startFrom = "Controller off", onlyForVariants = setOf("x2s"),
            troubleshooting = listOf("not-found", "wrong-buttons"),
        ),
        ButtonComboStep(
            id = "nova", title = "Force pairing mode", buttons = listOf("Logo/Home", "Screenshot"),
            highlight = setOf(Control.HOME, Control.CAPTURE), holdSeconds = 3,
            expect = "The light flashes quickly.",
            body = "To change mode, hold View + Menu to cycle XInput → Switch → Android until the Android colour shows (see the manual).",
            onlyForVariants = setOf("nova"),
            troubleshooting = listOf("not-found", "wrong-buttons"),
        ),
        ButtonComboStep(
            id = "other", title = "Power on in Android / HID mode", buttons = listOf("Home", "A"),
            highlight = setOf(Control.HOME, Control.A), holdSeconds = 2,
            expect = "The LED flashes quickly.",
            body = "Many GameSir controllers use Home + A for Android/HID mode, but combos vary by model and firmware. Check your manual if this does nothing.",
            startFrom = "Controller off", onlyForVariants = setOf("other"),
            troubleshooting = listOf("not-found", "wrong-buttons"),
        ),
        CommonSteps.pair(),
        CommonSteps.verify(),
        CommonSteps.done("Next time, power on the same way (same mode) and it reconnects."),
    ),
    notes = listOf("Combos vary by model. Pick yours.", "G-Touch mode is for GameSir's phone app, not Android TV."),
    extraScenarios = listOf("wrong-buttons", "firmware"),
    sortOrder = 70,
)

val ShieldController = ControllerProfile(
    id = "shield",
    displayName = "NVIDIA SHIELD controller",
    maker = "NVIDIA",
    art = ArtSpec(
        layout = StickLayout.SYMMETRIC, faceLabels = FaceLabels.XBOX,
        bodyColor = 0xFF15171A, accentColor = 0xFF7AC943, bodyShape = BodyShape.GRIPS,
    ),
    matcher = ControllerMatcher(ids = listOf(HardwareId(0x0955)), names = names("NVIDIA Controller", "SHIELD Controller")),
    transport = Transport.VENDOR_APP,
    features = setOf(RUMBLE, ANALOG_TRIGGERS, CLICKABLE_STICKS, HOME_BUTTON),
    quirks = setOf(Quirk.VENDOR_APP_PAIRING),
    variants = emptyList(),
    steps = listOf(
        InfoStep(
            id = "shield-app",
            title = "Use the SHIELD accessories app",
            body = "SHIELD controllers pair through NVIDIA's own app rather than the Bluetooth list.",
            bullets = listOf(
                "From the SHIELD home screen open 'SHIELD accessories'.",
                "Choose 'Pair an accessory' and follow the prompts.",
                "Or plug the controller in with a USB cable to pair it.",
                "Up to four SHIELD controllers can be connected.",
            ),
            troubleshooting = listOf("shield-controller-app", "bluetooth-limit"),
        ),
        CommonSteps.verify(),
        CommonSteps.done(),
    ),
    notes = listOf("Pairs with NVIDIA's app. Works with SHIELD devices only."),
    extraScenarios = listOf("shield-controller-app"),
    sortOrder = 80,
)

val SteamController = ControllerProfile(
    id = "steam",
    displayName = "Steam Controller (2015)",
    maker = "Valve",
    art = ArtSpec(
        layout = StickLayout.OFFSET, faceLabels = FaceLabels.XBOX,
        bodyColor = 0xFF2C2F33, accentColor = 0xFF9AA4AE, hasTouchpad = true,
    ),
    matcher = ControllerMatcher(ids = listOf(HardwareId(0x28DE)), names = names("SteamController", "Steam Controller")),
    transport = Transport.LOW_ENERGY,
    features = setOf(RUMBLE, TOUCHPAD, MOTION, ANALOG_TRIGGERS),
    quirks = setOf(Quirk.LIMITED_ANDROID_SUPPORT, Quirk.LOW_ENERGY_ONLY, Quirk.FIRMWARE_MAY_BE_REQUIRED),
    variants = emptyList(),
    steps = listOf(
        InfoStep(
            id = "steam-intro",
            title = "Limited Android support",
            body = "The 2015 Steam Controller only has Bluetooth after its BLE firmware update, done through Steam on a PC. It works best inside the Steam Link app.",
            troubleshooting = listOf("steam-limited", "firmware"),
        ),
        CommonSteps.forgetOld(),
        ButtonComboStep(
            id = "pair-mode", title = "Bluetooth pairing mode", buttons = listOf("Y", "Steam"),
            highlight = setOf(Control.Y, Control.HOME), holdSeconds = 2,
            expect = "The Steam button blinks quickly.",
            startFrom = "Controller off",
            troubleshooting = listOf("not-found", "ble-hidden", "steam-limited"),
        ),
        CommonSteps.pair(),
        CommonSteps.verify(),
        CommonSteps.done("If pairing shows an invalid PIN error, restart the TV box and try again (reported by users)."),
    ),
    notes = listOf("Needs BLE firmware.", "Best used with Steam Link."),
    extraScenarios = listOf("steam-limited"),
    sortOrder = 90,
)

val GenericBluetooth = ControllerProfile(
    id = "generic",
    displayName = "Other Bluetooth controller",
    maker = "Any brand",
    art = ArtSpec(layout = StickLayout.OFFSET, faceLabels = FaceLabels.XBOX, bodyColor = 0xFF3A3F47, accentColor = 0xFF58C4DD),
    matcher = ControllerMatcher(),
    transport = Transport.EITHER,
    features = setOf(RUMBLE, ANALOG_TRIGGERS, CLICKABLE_STICKS, HOME_BUTTON),
    quirks = setOf(Quirk.MODE_SELECT_REQUIRED),
    variants = emptyList(),
    steps = listOf(
        InfoStep(
            id = "generic-mode",
            title = "Find the Android mode",
            body = "Many controllers have several modes chosen at power-on. Look in the manual for 'Android', 'HID' or 'D-input'.",
            bullets = listOf(
                "Common combos: Home + A, Home + X, or a mode switch.",
                "Avoid 'iOS', 'Switch', 'X-input' or 'Touch/Mapping' modes for Android TV.",
                "Pairing mode is usually a fast-blinking light. Some have a separate Pair button you hold for 3 seconds.",
            ),
            troubleshooting = listOf("wrong-buttons", "pin-prompt"),
        ),
        CommonSteps.charge(),
        CommonSteps.forgetOld(),
        CommonSteps.pair(),
        CommonSteps.verify(),
        CommonSteps.done(),
    ),
    notes = listOf("Works with standard Bluetooth HID gamepads."),
    sortOrder = 200,
)

val UsbWired = ControllerProfile(
    id = "usb",
    displayName = "Wired / USB controller",
    maker = "Any brand",
    art = ArtSpec(layout = StickLayout.OFFSET, faceLabels = FaceLabels.XBOX, bodyColor = 0xFF4A4F57, accentColor = 0xFFE0E0E0),
    matcher = ControllerMatcher(),
    transport = Transport.USB_ONLY,
    features = setOf(RUMBLE, ANALOG_TRIGGERS, CLICKABLE_STICKS, HOME_BUTTON),
    quirks = emptySet(),
    variants = emptyList(),
    steps = listOf(
        InfoStep(
            id = "plug",
            title = "Plug it in",
            body = "Connect the controller to a USB port on the TV box with a data cable. No pairing is needed, and it doesn't use any Bluetooth bandwidth.",
            bullets = listOf(
                "Charge-only cables won't work. Try another cable if nothing happens.",
                "Wireless dongles (Xbox 360 receiver, 8BitDo adapters) also plug in here.",
                "Some boxes need a powered USB hub for controllers that draw a lot of power.",
            ),
            troubleshooting = listOf("wired-alternative"),
        ),
        CommonSteps.verify(),
        CommonSteps.done(),
    ),
    notes = listOf("Best for extra players when Bluetooth is full."),
    sortOrder = 210,
)
