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

val XboxWireless = ControllerProfile(
    id = "xbox",
    displayName = "Xbox Wireless Controller",
    maker = "Microsoft",
    art = ArtSpec(
        layout = StickLayout.OFFSET, faceLabels = FaceLabels.XBOX,
        bodyColor = 0xFF33373D, accentColor = 0xFFB9C2CC, hasCaptureButton = true,
    ),
    matcher = ControllerMatcher(
        ids = listOf(HardwareId(0x045E)),
        names = names("Xbox Wireless Controller", "Xbox Elite", "Xbox Adaptive"),
    ),
    transport = Transport.EITHER,
    features = setOf(RUMBLE, BATTERY, ANALOG_TRIGGERS, CLICKABLE_STICKS, HOME_BUTTON, PADDLES),
    quirks = setOf(Quirk.FIRMWARE_MAY_BE_REQUIRED, Quirk.WAKES_CONSOLE, Quirk.LOW_ENERGY_ONLY),
    variants = listOf(
        Variant("series", "Series X|S controller", "2020 onwards, has a Share button in the middle"),
        Variant("one-s", "Xbox One S / One X controller", "2016–2020, no Share button"),
        Variant("elite2", "Elite Series 2", "Back paddles, rubber grips"),
        Variant("original", "Original Xbox One controller", "2013–2016. Has no Bluetooth"),
    ),
    steps = listOf(
        ChooseVariantStep("which", "Which Xbox controller?", "The steps are the same for most. The first Xbox One controllers have no Bluetooth."),
        InfoStep(
            id = "no-bt",
            title = "This controller has no Bluetooth",
            body = "The original Xbox One controller only talks to Xbox consoles and Microsoft's wireless adapter, which Android doesn't support.",
            bullets = listOf(
                "Bluetooth models: the plastic around the Xbox button is part of the front face.",
                "Non-Bluetooth models: that plastic is part of the top section with the bumpers.",
                "You can still plug it in with a USB cable. Android supports wired Xbox controllers.",
            ),
            onlyForVariants = setOf("original"),
            troubleshooting = listOf("xbox-no-bluetooth", "wired-alternative"),
        ),
        QuestionStep(
            id = "firmware",
            title = "Firmware",
            question = "Has this controller been updated in the last couple of years?",
            detail = "Older firmware can't pair over Bluetooth Low Energy and may map the Xbox button wrong. You need a Windows PC (Xbox Accessories app) or an Xbox console to update it.",
            yesLabel = "Yes / not sure, continue",
            noLabel = "No, how do I update?",
            noScenario = "firmware",
            onlyForVariants = setOf("series", "one-s", "elite2"),
        ),
        CommonSteps.charge(" If an Xbox console is nearby, turn it off so the controller doesn't wake it.")
            .copy(onlyForVariants = setOf("series", "one-s", "elite2")),
        CommonSteps.forgetOld().copy(onlyForVariants = setOf("series", "one-s", "elite2")),
        ButtonComboStep(
            id = "pair-mode",
            title = "Put it in pairing mode",
            buttons = listOf("Xbox (press once)", "then hold Pair"),
            highlight = setOf(Control.HOME, Control.PAIR),
            holdSeconds = 3,
            expect = "The Xbox button flashes quickly.",
            body = "Turn the controller on with the Xbox button. Then hold the small Pair button on the top edge, next to the USB port.",
            onlyForVariants = setOf("series", "one-s", "elite2"),
            troubleshooting = listOf("not-found", "ble-hidden", "wakes-console", "firmware", "xbox-no-bluetooth"),
        ),
        CommonSteps.pair().copy(onlyForVariants = setOf("series", "one-s", "elite2")),
        CommonSteps.verify().copy(onlyForVariants = setOf("series", "one-s", "elite2")),
        CommonSteps.done(
            "Xbox controllers remember one Xbox and one Bluetooth device, so your console pairing is kept.",
            "Next time, press the Xbox button. If it connects to the console instead, turn the console off or pair here again.",
            "Controllers sleep after about 15 minutes idle. Press Xbox to wake.",
        ).copy(onlyForVariants = setOf("series", "one-s", "elite2")),
    ),
    notes = listOf(
        "Series X|S controllers use Bluetooth Low Energy.",
        "Firmware updates need Windows or an Xbox.",
        "Keeps its Xbox pairing, so you don't need to re-pair it with the console.",
    ),
    extraScenarios = listOf("firmware", "ble-hidden"),
    sortOrder = 30,
)

val SwitchPro = ControllerProfile(
    id = "switch-pro",
    displayName = "Nintendo Switch Pro Controller",
    maker = "Nintendo",
    art = ArtSpec(
        layout = StickLayout.OFFSET, faceLabels = FaceLabels.NINTENDO,
        bodyColor = 0xFF2B2D31, accentColor = 0xFF6B7380, hasCaptureButton = true,
    ),
    matcher = ControllerMatcher(ids = listOf(HardwareId(0x057E, 0x2009)), names = names("^Pro Controller$")),
    transport = Transport.CLASSIC,
    features = setOf(RUMBLE, MOTION, PLAYER_LEDS, CLICKABLE_STICKS, HOME_BUTTON),
    quirks = setOf(Quirk.REMEMBERS_ONE_HOST, Quirk.WAKES_CONSOLE),
    variants = emptyList(),
    steps = listOf(
        CommonSteps.charge(" Put your Switch to sleep or turn it off. Pressing Home can wake it."),
        CommonSteps.forgetOld(),
        ButtonComboStep(
            id = "pair-mode",
            title = "Press the sync button",
            buttons = listOf("Sync"),
            highlight = setOf(Control.PAIR),
            holdSeconds = 2,
            expect = "The four player lights run back and forth.",
            body = "The sync button is the small round button on the top edge, next to the USB-C port.",
            troubleshooting = listOf("not-found", "wakes-console"),
        ),
        CommonSteps.pair(),
        CommonSteps.verify(),
        CommonSteps.done(
            "To use it on your Switch again, connect it to the Switch (dock + USB cable) once.",
            "Android maps buttons by position, so Nintendo's A and B labels are swapped compared with Xbox.",
            "ZL/ZR are digital (on/off), not analog.",
        ),
    ),
    notes = listOf(
        "Supported natively since Android 10. Users report Android 11 can be less consistent than 12+.",
        "Triggers are digital.",
    ),
    extraScenarios = listOf("console-lost-pairing", "wrong-buttons", "switch2-unsupported"),
    sortOrder = 40,
)

val JoyCon = ControllerProfile(
    id = "joycon",
    displayName = "Nintendo Joy-Con (single)",
    maker = "Nintendo",
    art = ArtSpec(
        layout = StickLayout.HALF, faceLabels = FaceLabels.NINTENDO,
        bodyColor = 0xFFE8505B, accentColor = 0xFF2C3240, bodyShape = BodyShape.SLIM,
    ),
    matcher = ControllerMatcher(
        ids = listOf(HardwareId(0x057E, 0x2006), HardwareId(0x057E, 0x2007)),
        names = names("^Joy-Con \\((L|R)\\)"),
    ),
    transport = Transport.CLASSIC,
    features = setOf(RUMBLE, MOTION, PLAYER_LEDS),
    quirks = setOf(Quirk.PAIRS_AS_SEPARATE_HALVES, Quirk.REMEMBERS_ONE_HOST),
    variants = emptyList(),
    steps = listOf(
        InfoStep(
            id = "joycon-intro",
            title = "Each Joy-Con is its own controller",
            body = "Android pairs each Joy-Con separately and can't combine two into one controller. Run this guide once per Joy-Con.",
            troubleshooting = listOf("joycon-halves", "switch2-unsupported"),
        ),
        CommonSteps.forgetOld(),
        ButtonComboStep(
            id = "pair-mode",
            title = "Press the sync button",
            buttons = listOf("Sync"),
            highlight = setOf(Control.PAIR),
            holdSeconds = 2,
            expect = "The green lights on the rail run back and forth.",
            body = "Slide the Joy-Con off the console or grip. The sync button is the tiny round button on the rail between SL and SR.",
            troubleshooting = listOf("not-found"),
        ),
        CommonSteps.pair(),
        CommonSteps.verify(),
        CommonSteps.done("Reattach it to the Switch to pair it back to the console."),
    ),
    notes = listOf("Left and right halves pair separately.", "Switch 2 Joy-Con are not supported by Android."),
    extraScenarios = listOf("joycon-halves"),
    sortOrder = 45,
)

val Switch2 = ControllerProfile(
    id = "switch2",
    displayName = "Switch 2 Pro / Joy-Con 2",
    maker = "Nintendo",
    art = ArtSpec(layout = StickLayout.OFFSET, faceLabels = FaceLabels.NINTENDO, bodyColor = 0xFF24262B, accentColor = 0xFF5BC0EB),
    matcher = ControllerMatcher(names = names("Joy-Con 2", "Switch 2")),
    transport = Transport.LOW_ENERGY,
    features = emptySet(),
    quirks = setOf(Quirk.LIMITED_ANDROID_SUPPORT),
    variants = emptyList(),
    steps = listOf(
        InfoStep(
            id = "unsupported",
            title = "Not supported by Android yet",
            body = "Switch 2 controllers use Nintendo's own Bluetooth Low Energy protocol instead of standard Bluetooth gamepad mode. Android can't pair them from its Bluetooth settings.",
            bullets = listOf(
                "Some third-party phone apps bridge them, but not system-wide on Android TV.",
                "A first-generation Switch Pro Controller or any other gamepad will work.",
            ),
            troubleshooting = listOf("switch2-unsupported", "wired-alternative"),
        ),
    ),
    notes = listOf("Not supported by Android's built-in Bluetooth gamepad support."),
    sortOrder = 48,
)
