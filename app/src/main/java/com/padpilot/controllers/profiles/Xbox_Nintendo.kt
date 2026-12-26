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

val XboxWireless = ControllerProfile(
    id = "xbox",
    switchOn = SwitchOn(listOf("Xbox"), setOf(Control.HOME)),
    displayName = "Xbox Wireless Controller",
    maker = "Microsoft",
    art = ArtSpec(faceLabels = FaceLabels.XBOX),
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
        ChooseVariantStep("which", "Which Xbox controller?", "Pick the one that looks like yours."),
        InfoStep(
            id = "no-bt",
            title = "This controller has no Bluetooth",
            body = "This controller can't connect without a cable.",
            bullets = listOf(
                "Plug it in with a USB cable. That works on Android.",
                "Not sure it's this one? On Bluetooth models, the plastic around the Xbox button is part of the front.",
                "On models without Bluetooth, that plastic is part of the top edge.",
            ),
            onlyForVariants = setOf("original"),
            troubleshooting = listOf("xbox-no-bluetooth", "wired-alternative"),
        ),
        QuestionStep(
            id = "firmware",
            title = "Firmware",
            question = "Has this controller been updated in the last couple of years?",
            detail = "Old software on the controller can stop it pairing. Updating needs a Windows PC or an Xbox.",
            yesLabel = "Yes / not sure, continue",
            noLabel = "No, how do I update?",
            noScenario = "firmware",
            onlyForVariants = setOf("series", "one-s", "elite2"),
        ),
        CommonSteps.charge("Turn off any Xbox nearby.")
            .copy(onlyForVariants = setOf("series", "one-s", "elite2")),
        CommonSteps.forgetOld().copy(onlyForVariants = setOf("series", "one-s", "elite2")),
        ButtonComboStep(
            id = "pair-mode",
            title = "Put it in pairing mode",
            buttons = listOf("Pair"),
            highlight = setOf(Control.HOME, Control.PAIR),
            holdSeconds = 3,
            expect = "the Xbox button flashes quickly.",
            before = listOf("Press the Xbox button to turn it on."),
            tips = listOf("Pair is the small button on the top edge, next to the USB port."),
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
    switchOn = SwitchOn(listOf("Home"), setOf(Control.HOME), tips = listOf(CommonSteps.PAIRING_LOST_TIP)),
    displayName = "Nintendo Switch Pro Controller",
    maker = "Nintendo",
    art = ArtSpec(faceLabels = FaceLabels.NINTENDO),
    matcher = ControllerMatcher(ids = listOf(HardwareId(0x057E, 0x2009)), names = names("^Pro Controller$")),
    transport = Transport.CLASSIC,
    features = setOf(RUMBLE, MOTION, PLAYER_LEDS, CLICKABLE_STICKS, HOME_BUTTON),
    quirks = setOf(Quirk.REMEMBERS_ONE_HOST, Quirk.WAKES_CONSOLE),
    variants = emptyList(),
    steps = listOf(
        CommonSteps.charge("Turn off your Switch, or put it to sleep."),
        CommonSteps.forgetOld(),
        ButtonComboStep(
            id = "pair-mode",
            title = "Press the sync button",
            buttons = listOf("Sync"),
            highlight = setOf(Control.PAIR),
            holdSeconds = 2,
            expect = "the four lights run back and forth.",
            tips = listOf("Sync is the small round button on the top edge, next to the USB port."),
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
    switchOn = SwitchOn(
        buttons = listOf("Any button"),
        before = listOf("Take it off the console or grip."),
        tips = listOf(CommonSteps.PAIRING_LOST_TIP),
    ),
    displayName = "Nintendo Joy-Con (single)",
    maker = "Nintendo",
    art = ArtSpec(faceLabels = FaceLabels.NINTENDO),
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
            body = "",
            bullets = listOf(
                "Each Joy-Con pairs on its own.",
                "Android can't join two into one controller.",
                "Do this guide once for each Joy-Con.",
            ),
            troubleshooting = listOf("joycon-halves", "switch2-unsupported"),
        ),
        CommonSteps.forgetOld(),
        ButtonComboStep(
            id = "pair-mode",
            title = "Press the sync button",
            buttons = listOf("Sync"),
            highlight = setOf(Control.PAIR),
            holdSeconds = 2,
            expect = "the green lights run back and forth.",
            before = listOf("Slide the Joy-Con off the console or grip."),
            tips = listOf("Sync is the tiny round button on the rail, between SL and SR."),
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
    switchOn = SwitchOn(listOf("Any button")),
    displayName = "Switch 2 Pro / Joy-Con 2",
    maker = "Nintendo",
    art = ArtSpec(faceLabels = FaceLabels.NINTENDO),
    matcher = ControllerMatcher(names = names("Joy-Con 2", "Switch 2")),
    transport = Transport.LOW_ENERGY,
    features = emptySet(),
    quirks = setOf(Quirk.LIMITED_ANDROID_SUPPORT),
    variants = emptyList(),
    steps = listOf(
        InfoStep(
            id = "unsupported",
            title = "Not supported by Android yet",
            body = "Android can't connect to Switch 2 controllers yet.",
            bullets = listOf(
                "The first Switch Pro Controller works.",
                "So do most other Bluetooth controllers.",
            ),
            troubleshooting = listOf("switch2-unsupported", "wired-alternative"),
        ),
    ),
    notes = listOf("Not supported by Android's built-in Bluetooth gamepad support."),
    sortOrder = 48,
)
