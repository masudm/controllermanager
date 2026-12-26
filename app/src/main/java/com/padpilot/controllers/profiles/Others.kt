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
import com.padpilot.guide.ChooseVariantStep
import com.padpilot.guide.Control
import com.padpilot.guide.InfoStep
import com.padpilot.guide.QuestionStep

val Stadia = ControllerProfile(
    id = "stadia",
    switchOn = SwitchOn(listOf("Stadia"), setOf(Control.HOME)),
    displayName = "Stadia Controller",
    maker = "Google",
    art = ArtSpec(faceLabels = FaceLabels.XBOX),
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
            detail = "Stadia controllers needed a one-time update for Bluetooth. Not sure? Pick Yes: the next steps show if it worked.",
            yesLabel = "Yes / not sure",
            noLabel = "No",
            noScenario = "stadia-no-bt-mode",
        ),
        CommonSteps.forgetOld(
            always = true,
            body = "Stadia controllers often fail to reconnect, so PadPilot removes the old pairing first.",
        ),
        ButtonComboStep(
            id = "pair-mode",
            title = "Put it in pairing mode",
            buttons = listOf("Y", "Stadia"),
            highlight = setOf(Control.Y, Control.HOME),
            holdSeconds = 2,
            expect = "the light flashes orange.",
            before = listOf("Turn the controller OFF first."),
            tips = listOf("Other controllers may disconnect while this one pairs. Just turn them back on after."),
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
    switchOn = SwitchOn(listOf("B", "Start"), setOf(Control.B, Control.START)),
    displayName = "8BitDo controllers",
    maker = "8BitDo",
    art = ArtSpec(faceLabels = FaceLabels.NINTENDO),
    matcher = ControllerMatcher(ids = listOf(HardwareId(0x2DC8)), names = names("8BitDo", "8Bitdo")),
    transport = Transport.CLASSIC,
    features = setOf(RUMBLE, ANALOG_TRIGGERS, CLICKABLE_STICKS, HOME_BUTTON, MOTION),
    quirks = setOf(Quirk.MODE_SELECT_REQUIRED, Quirk.FIRMWARE_MAY_BE_REQUIRED),
    variants = listOf(
        Variant("sn30pro", "SN30 Pro / SN30 Pro+", "Start + button combo picks the mode", names = names("SN30 Pro")),
        Variant(
            "pro2", "Pro 2", "Mode switch on the back (S / A / X / D)",
            switchOn = SwitchOn(listOf("Start"), setOf(Control.START), before = listOf("Set the switch on the back to D.")),
            names = names("Pro ?2"),
        ),
        Variant(
            "ultimate", "Ultimate (Bluetooth) / Ultimate 2", "Mode switch or dock",
            switchOn = SwitchOn(listOf("Home"), setOf(Control.HOME)),
            names = names("Ultimate"),
        ),
        Variant("other", "Other 8BitDo", "Lite, Zero, SN30, M30…"),
    ),
    steps = listOf(
        ChooseVariantStep("which", "Which 8BitDo?", "Pick yours. The buttons to press are different for each."),
        CommonSteps.charge(),
        ButtonComboStep(
            id = "mode-sn30",
            title = "Power on in Android mode",
            buttons = listOf("B", "Start"),
            highlight = setOf(Control.START, Control.B),
            holdSeconds = 2,
            expect = "the lights come on.",
            before = listOf("Turn the controller OFF first. Hold Start for about 6 seconds."),
            onlyForVariants = setOf("sn30pro"),
            troubleshooting = listOf("wrong-buttons"),
        ),
        InfoStep(
            id = "mode-pro2",
            title = "Set the mode switch",
            body = "",
            bullets = listOf(
                "Slide the switch on the back to D.",
                "Press Start to turn it on.",
                "Buttons mixed up later? Try X instead of D.",
            ),
            onlyForVariants = setOf("pro2"),
            troubleshooting = listOf("wrong-buttons"),
        ),
        InfoStep(
            id = "mode-ultimate",
            title = "Choose Bluetooth / D-input",
            body = "",
            bullets = listOf(
                "Set the switch to Bluetooth. On an Ultimate 2, pick Android / D-input mode.",
                "Press Home to turn it on.",
                "Using the USB dongle instead? Plug it into the TV box. It needs no pairing.",
            ),
            onlyForVariants = setOf("ultimate"),
            troubleshooting = listOf("wrong-buttons", "wired-alternative"),
        ),
        InfoStep(
            id = "mode-other",
            title = "Choose Android / D-input mode",
            body = "",
            bullets = listOf(
                "Turn the controller off.",
                "Press Start + B to turn it on in Android mode.",
                "Nothing happens? Check the manual for Android or D-input mode.",
            ),
            onlyForVariants = setOf("other"),
            troubleshooting = listOf("wrong-buttons"),
        ),
        CommonSteps.forgetOld(body = "Old pairings can make it connect in the wrong mode, so PadPilot removes them first."),
        ButtonComboStep(
            id = "pair-mode",
            title = "Pairing mode",
            buttons = listOf("Pair"),
            highlight = setOf(Control.PAIR),
            holdSeconds = 3,
            expect = "the light flashes quickly.",
            tips = listOf("Pair is a small button on the top or back."),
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

/** GameSir's Home + A only reconnects; Home + Screenshot forces pairing (official manual). */
private fun gameSirPairingStep(id: String, holdSeconds: Int, variant: String, extraTip: String? = null) = ButtonComboStep(
    id = id,
    title = "Start pairing",
    buttons = listOf("Home", "Screenshot"),
    highlight = setOf(Control.HOME, Control.CAPTURE),
    holdSeconds = holdSeconds,
    expect = "the Home light flashes FAST.",
    tips = listOfNotNull(
        "Slow flashing means it's only looking for its old device. Hold the buttons again.",
        "Screenshot may be labelled Share.",
        extraTip,
    ),
    onlyForVariants = setOf(variant),
    troubleshooting = listOf("not-found", "wrong-buttons"),
)

val GameSir = ControllerProfile(
    id = "gamesir",
    switchOn = SwitchOn(listOf("Home", "A"), setOf(Control.HOME, Control.A)),
    displayName = "GameSir controllers",
    maker = "GameSir",
    art = ArtSpec(faceLabels = FaceLabels.XBOX),
    matcher = ControllerMatcher(names = names("GameSir", "Gamesir")),
    transport = Transport.EITHER,
    features = setOf(RUMBLE, ANALOG_TRIGGERS, CLICKABLE_STICKS, HOME_BUTTON, MOTION),
    quirks = setOf(Quirk.MODE_SELECT_REQUIRED, Quirk.FIRMWARE_MAY_BE_REQUIRED),
    variants = listOf(
        Variant("t4pro", "T4 Pro", "", names = names("T4 ?Pro")),
        Variant(
            "g7pro", "G7 Pro", "Mode switch on the back",
            switchOn = SwitchOn(listOf("Home"), setOf(Control.HOME), before = listOf("Set the switch on the back to Bluetooth.")),
            names = names("G7 ?Pro"),
        ),
        Variant(
            "x2s", "X2s Bluetooth (phone clip)", "",
            switchOn = SwitchOn(listOf("Home"), setOf(Control.HOME)),
            names = names("X2s"),
        ),
        Variant("nova", "Nova Lite / Nova 2 Lite", "", names = names("Nova.*Lite")),
        Variant("cyclone2", "Cyclone 2 / Super Nova", "", names = names("Cyclone ?2", "Super ?Nova")),
        Variant("other", "Other GameSir", ""),
    ),
    steps = listOf(
        ChooseVariantStep("which", "Which GameSir?", "Pick yours. The buttons to press are different for each."),
        CommonSteps.charge(),
        CommonSteps.forgetOld(),
        ButtonComboStep(
            id = "t4pro", title = "Power on in Android mode", buttons = listOf("A", "Home"),
            highlight = setOf(Control.A, Control.HOME), holdSeconds = 2,
            expect = "the lights flash. It shows up as \"GameSir-T4 Pro\".",
            before = listOf("Turn the controller OFF first."), onlyForVariants = setOf("t4pro"),
            troubleshooting = listOf("not-found", "wrong-buttons"),
        ),
        ButtonComboStep(
            id = "g7pro", title = "Bluetooth mode", buttons = listOf("Pair"),
            // The drawing has no Pair button; Home is the light to watch.
            highlight = setOf(Control.HOME), holdSeconds = 3,
            expect = "the light around Home spins.",
            before = listOf("Set the switch on the back to Bluetooth.", "Press Home to turn it on."),
            tips = listOf(
                "Pair is the small button to the left of the headphone jack.",
                "A slowly pulsing light means it's looking for its old device. Hold Pair again.",
            ),
            onlyForVariants = setOf("g7pro"),
            troubleshooting = listOf("not-found"),
        ),
        ButtonComboStep(
            id = "x2s", title = "Power on in HID mode", buttons = listOf("Pairing", "A"),
            highlight = setOf(Control.PAIR, Control.A), holdSeconds = 2,
            expect = "the light flashes.",
            before = listOf("Turn the controller OFF first."),
            tips = listOf("Don't use Pairing + B or Pairing + X here. Those are other modes."),
            onlyForVariants = setOf("x2s"),
            troubleshooting = listOf("not-found", "wrong-buttons"),
        ),
        ButtonComboStep(
            id = "nova-mode", title = "Turn it on in Android mode", buttons = listOf("Home", "A"),
            highlight = setOf(Control.HOME, Control.A), holdSeconds = 2,
            expect = "the Home light flashes yellow.",
            before = listOf("Turn the controller OFF first."),
            tips = listOf("Slow or fast flashing are both fine. The next step starts pairing."),
            onlyForVariants = setOf("nova", "cyclone2"),
            troubleshooting = listOf("not-found", "wrong-buttons"),
        ),
        gameSirPairingStep(
            id = "nova-pair", holdSeconds = 3, variant = "nova",
            extraTip = "Still connects and drops straight away? Turn it off, hold Home + B until it flashes blue, " +
                "then do this step again. It shows up as \"Wireless Controller\".",
        ),
        gameSirPairingStep(id = "cyclone2-pair", holdSeconds = 2, variant = "cyclone2"),
        ButtonComboStep(
            id = "other", title = "Turn it on in Android mode", buttons = listOf("Home", "A"),
            highlight = setOf(Control.HOME, Control.A), holdSeconds = 2,
            expect = "the light flashes.",
            before = listOf("Turn the controller OFF first."),
            tips = listOf("Nothing happens? Check the manual for Android or HID mode."),
            onlyForVariants = setOf("other"),
            troubleshooting = listOf("not-found", "wrong-buttons"),
        ),
        gameSirPairingStep(
            id = "other-pair", holdSeconds = 3, variant = "other",
            extraTip = "No Screenshot button? Look for a small Pair button and hold that.",
        ),
        CommonSteps.pair(),
        CommonSteps.verify(),
        CommonSteps.done("Next time, turn it on with the same buttons and it reconnects."),
    ),
    notes = listOf("Combos vary by model. Pick yours.", "G-Touch mode is for GameSir's phone app, not Android TV."),
    extraScenarios = listOf("wrong-buttons", "firmware"),
    sortOrder = 70,
)

val ShieldController = ControllerProfile(
    id = "shield",
    switchOn = SwitchOn(listOf("NVIDIA"), setOf(Control.HOME)),
    displayName = "NVIDIA SHIELD controller",
    maker = "NVIDIA",
    art = ArtSpec(faceLabels = FaceLabels.XBOX),
    matcher = ControllerMatcher(ids = listOf(HardwareId(0x0955)), names = names("NVIDIA Controller", "SHIELD Controller")),
    transport = Transport.VENDOR_APP,
    features = setOf(RUMBLE, ANALOG_TRIGGERS, CLICKABLE_STICKS, HOME_BUTTON),
    quirks = setOf(Quirk.VENDOR_APP_PAIRING),
    variants = emptyList(),
    steps = listOf(
        InfoStep(
            id = "shield-app",
            title = "Use the SHIELD accessories app",
            body = "Pair it with NVIDIA's own app:",
            bullets = listOf(
                "Open SHIELD accessories from the home screen.",
                "Choose Pair an accessory.",
                "Follow the steps on screen.",
                "Or plug the controller in with a USB cable.",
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
    switchOn = SwitchOn(listOf("Steam"), setOf(Control.HOME)),
    displayName = "Steam Controller (2015)",
    maker = "Valve",
    art = ArtSpec(faceLabels = FaceLabels.XBOX, hasTouchpad = true),
    matcher = ControllerMatcher(ids = listOf(HardwareId(0x28DE)), names = names("SteamController", "Steam Controller")),
    transport = Transport.LOW_ENERGY,
    features = setOf(RUMBLE, TOUCHPAD, MOTION, ANALOG_TRIGGERS),
    quirks = setOf(Quirk.LIMITED_ANDROID_SUPPORT, Quirk.LOW_ENERGY_ONLY, Quirk.FIRMWARE_MAY_BE_REQUIRED),
    variants = emptyList(),
    steps = listOf(
        InfoStep(
            id = "steam-intro",
            title = "Limited Android support",
            body = "This controller only partly works on Android.",
            bullets = listOf("It needs a Bluetooth update first, done with Steam on a PC.", "It works best in the Steam Link app."),
            troubleshooting = listOf("steam-limited", "firmware"),
        ),
        CommonSteps.forgetOld(),
        ButtonComboStep(
            id = "pair-mode", title = "Bluetooth pairing mode", buttons = listOf("Y", "Steam"),
            highlight = setOf(Control.Y, Control.HOME), holdSeconds = 2,
            expect = "the Steam button flashes quickly.",
            before = listOf("Turn the controller OFF first."),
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
    switchOn = SwitchOn(emptyList(), before = listOf("Turn it on the way you normally do. Often that's a Home or power button.")),
    displayName = "Other Bluetooth controller",
    maker = "Any brand",
    art = ArtSpec(faceLabels = FaceLabels.XBOX),
    matcher = ControllerMatcher(),
    transport = Transport.EITHER,
    features = setOf(RUMBLE, ANALOG_TRIGGERS, CLICKABLE_STICKS, HOME_BUTTON),
    quirks = setOf(Quirk.MODE_SELECT_REQUIRED),
    variants = emptyList(),
    steps = listOf(
        InfoStep(
            id = "generic-mode",
            title = "Find the Android mode",
            body = "",
            bullets = listOf(
                "Look in the manual for Android, HID or D-input mode.",
                "Often you turn it on with Home + A or Home + X, or with a switch.",
                "Then start pairing: usually hold a Pair button for 3 seconds.",
                "A light that flashes fast means it's ready.",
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
    switchOn = SwitchOn(emptyList(), before = listOf("Plug it in with its USB cable.")),
    displayName = "Wired / USB controller",
    maker = "Any brand",
    art = ArtSpec(faceLabels = FaceLabels.XBOX),
    matcher = ControllerMatcher(),
    transport = Transport.USB_ONLY,
    features = setOf(RUMBLE, ANALOG_TRIGGERS, CLICKABLE_STICKS, HOME_BUTTON),
    quirks = emptySet(),
    variants = emptyList(),
    steps = listOf(
        InfoStep(
            id = "plug",
            title = "Plug it in",
            body = "",
            bullets = listOf(
                "Plug the controller into a USB port on the TV box.",
                "It works straight away. No pairing needed.",
                "Nothing happens? Try another cable. Some only charge.",
                "Wireless USB dongles plug in here too.",
            ),
            troubleshooting = listOf("wired-alternative"),
        ),
        CommonSteps.verify(),
        CommonSteps.done(),
    ),
    notes = listOf("Best for extra players when Bluetooth is full."),
    sortOrder = 210,
)
