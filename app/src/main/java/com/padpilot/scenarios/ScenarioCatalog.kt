package com.padpilot.scenarios

import com.padpilot.controllers.Quirk
import com.padpilot.guide.GuideStep
import com.padpilot.scenarios.FixAction.FORGET_AND_REPAIR
import com.padpilot.scenarios.FixAction.FORGET_UNUSED
import com.padpilot.scenarios.FixAction.GRANT_PERMISSIONS
import com.padpilot.scenarios.FixAction.OPEN_BLUETOOTH_SETTINGS
import com.padpilot.scenarios.FixAction.OPEN_LOCATION_SETTINGS
import com.padpilot.scenarios.FixAction.OPEN_POWER_TOOLS
import com.padpilot.scenarios.FixAction.OPEN_TV_PAIRING
import com.padpilot.scenarios.FixAction.RESTART_BLUETOOTH
import com.padpilot.scenarios.FixAction.RESTART_SCAN

/**
 * Every known situation. Wording is for someone holding a controller in front of a TV:
 * short, concrete, one action per line.
 */
object ScenarioCatalog {

    val all: List<Scenario> = listOf(
        // ---------- Finding the controller ----------
        Scenario(
            id = "not-found",
            symptom = "My controller isn't showing up",
            why = "It isn't in pairing mode, it's too far away, or it already connected to another device.",
            fixes = listOf(
                Fix("Check the light is flashing in the pairing pattern this guide described. A normal power-on is not pairing mode."),
                Fix("Turn it fully off first, then use the pairing button combo again."),
                Fix("Bring it within 1–2 metres of the TV box with nothing in between."),
                Fix("Turn off Bluetooth on nearby phones, PCs and consoles it used before. It may be connecting to one of them."),
                Fix("Charge it for 10 minutes. Some controllers won't pair on a low battery."),
                Fix("Search again now that it's flashing.", RESTART_SCAN),
                Fix("Some controllers only show up on Android's own pairing screen.", OPEN_TV_PAIRING),
                Fix("Restart Bluetooth to clear a stuck search.", RESTART_BLUETOOTH),
            ),
        ),
        Scenario(
            id = "pairing-mode-timeout",
            symptom = "The light stopped flashing before it was found",
            why = "Most controllers leave pairing mode after about 30–60 seconds if nothing connects.",
            fixes = listOf(
                Fix("Start the search first, then put the controller into pairing mode.", RESTART_SCAN),
                Fix("If it keeps timing out, restart Bluetooth and try once more.", RESTART_BLUETOOTH),
            ),
        ),
        Scenario(
            id = "location-off",
            symptom = "Nothing is ever found, not even other devices",
            why = "On Android 10 and 11, Bluetooth search results are hidden unless location services are on.",
            fixes = listOf(
                Fix("Turn location on, then come back and search again.", OPEN_LOCATION_SETTINGS),
                Fix("Or use Android's own pairing screen, which doesn't need it.", OPEN_TV_PAIRING),
            ),
            relevantWhen = { it.caps.scanNeedsLocationServices },
        ),
        Scenario(
            id = "permission-denied",
            symptom = "PadPilot says it can't search for Bluetooth devices",
            why = "The Bluetooth (or, on older Android, location) permission was refused.",
            fixes = listOf(
                Fix("Grant the permission.", GRANT_PERMISSIONS),
                Fix("Or pair with Android's own screen; PadPilot will still detect the controller and test it.", OPEN_TV_PAIRING),
            ),
        ),
        Scenario(
            id = "ble-hidden",
            symptom = "My controller still doesn't appear (Bluetooth Low Energy controller)",
            why = "Low Energy controllers (Xbox Series, SHIELD 2017, Steam) advertise differently and some systems only list them on their own pairing screen.",
            fixes = listOf(
                Fix("Use Android's pairing screen while the controller is flashing.", OPEN_TV_PAIRING),
                Fix("Update the controller's firmware. Older Xbox firmware doesn't support Low Energy pairing."),
            ),
        ),

        // ---------- Pairing ----------
        Scenario(
            id = "pair-failed",
            symptom = "It showed up but pairing failed (\"Couldn't pair\")",
            why = "Usually an old pairing key on one side, a missed confirmation pop-up, or the controller timed out.",
            fixes = listOf(
                Fix("Forget any old pairing for this controller and pair again.", FORGET_AND_REPAIR),
                Fix("Put the controller back into pairing mode, then search again.", RESTART_SCAN),
                Fix("Reset the controller: most have a pinhole reset on the back. Hold it for 5 seconds."),
                Fix("Restart Bluetooth.", RESTART_BLUETOOTH),
                Fix("Restart the TV box (unplug for 10 seconds) and try again."),
            ),
        ),
        Scenario(
            id = "confirm-popup",
            symptom = "A pop-up appeared asking me to pair or confirm",
            why = "Android asks you to confirm pairing requests started by an app.",
            fixes = listOf(
                Fix("Choose Pair / OK on the pop-up. Use the TV remote if the controller isn't working yet."),
                Fix("If the pop-up disappeared, search again and accept it quickly.", RESTART_SCAN),
            ),
        ),
        Scenario(
            id = "pin-prompt",
            symptom = "It asks for a PIN or passkey",
            why = "Game controllers almost never need a PIN. A PIN prompt usually means the controller is in the wrong mode, such as keyboard mode.",
            fixes = listOf(
                Fix("Try 0000, then 1234."),
                Fix("Turn the controller off and use this guide's Android/HID mode combo."),
                Fix("Forget it and start again.", FORGET_AND_REPAIR),
            ),
        ),
        Scenario(
            id = "pairs-then-drops",
            symptom = "It pairs, then disconnects straight away",
            why = "The controller jumped back to a device it knew before, the battery is low, or the old pairing is corrupt.",
            fixes = listOf(
                Fix("Turn off Bluetooth on your phone/PC, and turn off any console the controller used before."),
                Fix("Charge it."),
                Fix("Forget it and pair again.", FORGET_AND_REPAIR),
                Fix("Update the controller's firmware if the maker offers it."),
            ),
        ),
        Scenario(
            id = "connects-elsewhere",
            symptom = "It connected to my phone, PC or console instead",
            why = "Controllers reconnect to the last device they knew as soon as they power on.",
            fixes = listOf(
                Fix("Turn off Bluetooth (or the console) on the other device while you pair here."),
                Fix("Use the pairing combo, not a normal power-on, so it searches for a new host."),
            ),
        ),
        Scenario(
            id = "forget-failed",
            symptom = "PadPilot couldn't remove the old pairing",
            why = "Newer Android versions don't let normal apps remove pairings. PadPilot falls back to Android's settings.",
            fixes = listOf(
                Fix("Open Bluetooth settings, choose the controller, then Forget / Unpair. PadPilot continues automatically.", OPEN_BLUETOOTH_SETTINGS),
                Fix("Power users: enable root or Shizuku in power tools so PadPilot can do it automatically.", OPEN_POWER_TOOLS),
            ),
        ),

        // ---------- Connected, but... ----------
        Scenario(
            id = "ghost-connection",
            symptom = "It says connected, but buttons do nothing",
            why = "A known Bluetooth state mismatch (common with Stadia controllers on SHIELD): Android thinks the old link is alive but the controller has moved on.",
            fixes = listOf(
                Fix("Forget it and pair again. This is the reliable fix.", FORGET_AND_REPAIR),
                Fix("On SHIELD, Settings → Remotes & accessories → \"Disconnect Bluetooth accessories\" has helped some users.", OPEN_BLUETOOTH_SETTINGS),
                Fix("Restart Bluetooth.", RESTART_BLUETOOTH),
            ),
        ),
        Scenario(
            id = "wrong-buttons",
            symptom = "Buttons are mixed up (A/B swapped, triggers wrong, stick does d-pad)",
            why = "The controller is in a non-Android mode, or the game maps buttons by label instead of position.",
            fixes = listOf(
                Fix("For 8BitDo/GameSir and similar: turn it off and power on in Android/D-input/HID mode (see the mode step)."),
                Fix("Nintendo-style layouts have A and B swapped by design. Android maps by position, so the bottom button is always 'A'."),
                Fix("If only one app is wrong, remap the controller in that app's settings."),
                Fix("Some emulators work better in X-input mode. Try it if Android mode isn't working in that app."),
            ),
        ),
        Scenario(
            id = "some-buttons-missing",
            symptom = "Some buttons don't register (Home, Share, touchpad, paddles)",
            why = "Android reserves Home for the system, and some buttons aren't passed to apps by every Android version.",
            fixes = listOf(
                Fix("Home/Guide opening the home screen is normal Android behaviour."),
                Fix("Back paddles usually copy other buttons and are set on the controller itself."),
                Fix("Touchpad and Share/Create support depends on the Android version. See the tester on the left to check what arrives."),
            ),
        ),
        Scenario(
            id = "reconnect-fails",
            symptom = "It worked before but won't reconnect now",
            why = "Some controllers lose their pairing state with some TV boxes (Stadia on SHIELD is the best-known case), or it reconnected to another device.",
            fixes = listOf(
                Fix("Switch the controller on the way you normally do, and give it a few moments to reconnect."),
                Fix("Forget it and pair again. PadPilot does this in one step.", FORGET_AND_REPAIR),
                Fix("Turn off the other devices it may have connected to."),
            ),
        ),
        Scenario(
            id = "random-disconnects",
            symptom = "It disconnects randomly",
            why = "Low battery, the controller's sleep timer, interference, or too many Bluetooth devices.",
            fixes = listOf(
                Fix("Charge it. Many controllers get unreliable below 20%."),
                Fix("Many controllers sleep after 10–15 minutes idle. Switch it on again to wake it."),
                Fix("Move USB 3 drives/hubs away from the box. USB 3 causes 2.4 GHz interference."),
                Fix("Disconnect Bluetooth devices you aren't using.", FORGET_UNUSED),
            ),
        ),
        Scenario(
            id = "lag",
            symptom = "Input is laggy or stutters",
            why = "Bluetooth shares the 2.4 GHz band with Wi-Fi, USB 3 and Bluetooth audio.",
            fixes = listOf(
                Fix("Use 5 GHz Wi-Fi or Ethernet for the TV box."),
                Fix("Disconnect Bluetooth headphones/speakers while gaming. Audio uses a lot of Bluetooth bandwidth."),
                Fix("Move USB 3 drives/hubs away from the box, or use a short USB extension cable."),
                Fix("Keep a clear line of sight and stay within about 3 metres."),
                Fix("Turn on your TV's Game mode. Display lag often feels like controller lag."),
            ),
        ),
        Scenario(
            id = "bluetooth-limit",
            symptom = "I can't add another controller, or others drop when I do",
            why = "One Bluetooth radio serves every remote, controller, keyboard and headset. NVIDIA documents up to 4 controllers on SHIELD, and adding Bluetooth audio lowers the practical limit.",
            fixes = listOf(
                Fix("Disconnect controllers and accessories you aren't using.", FORGET_UNUSED),
                Fix("Disconnect Bluetooth headphones while 3–4 controllers are connected."),
                Fix("Connect extra players by USB cable. Wired controllers don't use Bluetooth."),
                Fix("Restart Bluetooth to drop stale connections.", RESTART_BLUETOOTH),
            ),
        ),
        Scenario(
            id = "too-many-paired",
            symptom = "There are lots of old devices in the paired list",
            why = "Old pairings don't use bandwidth, but they make it easy to pick the wrong one and can slow reconnection.",
            fixes = listOf(Fix("Forget the controllers that aren't connected.", FORGET_UNUSED)),
        ),
        Scenario(
            id = "rumble-not-working",
            symptom = "Rumble doesn't work",
            why = "Android only passes rumble to some controllers over Bluetooth, and support grew in Android 12.",
            fixes = listOf(
                Fix("Use the hold-both-triggers test on the left. If it says rumble is unsupported, Android isn't exposing the motors."),
                Fix("With root, PadPilot can send rumble directly to PlayStation controllers. Enable it in power tools.", OPEN_POWER_TOOLS),
                Fix("Some games disable rumble in their own settings."),
            ),
        ),
        Scenario(
            id = "touchpad-not-working",
            symptom = "The touchpad doesn't do anything",
            why = "PlayStation touchpads show up as a separate input device and only some Android versions expose them.",
            fixes = listOf(
                Fix("On the left, choose 'Lock input to tester' and touch the pad. If nothing moves, Android isn't exposing it."),
                Fix("The touchpad click usually still works as a button."),
            ),
        ),
        Scenario(
            id = "home-opens-home",
            symptom = "The home/guide button takes me to the home screen",
            why = "That's normal: Android uses it as the system Home key.",
            fixes = listOf(Fix("Nothing to fix. Use Start/Menu in games instead.")),
        ),

        // ---------- Controller-specific ----------
        Scenario(
            id = "wakes-console",
            symptom = "Pressing the home button turns on my console instead",
            why = "The controller still remembers the console, and the console is in range.",
            fixes = listOf(
                Fix("Fully power off the console (not rest/standby) or unplug it while pairing here."),
                Fix("After pairing here, the controller connects to this box until you pair it with the console again."),
            ),
            relevantWhen = { it.profile?.has(Quirk.WAKES_CONSOLE) != false },
        ),
        Scenario(
            id = "console-lost-pairing",
            symptom = "Now it won't connect to my console",
            why = "This controller remembers only one host. Pairing here replaced the console's pairing.",
            fixes = listOf(
                Fix("PlayStation/Switch: plug it into the console with a USB cable and press the home button."),
                Fix("Xbox: press the pair button on the console, then on the controller."),
                Fix("Pair it here again with PadPilot when you want to use it on this box."),
            ),
            relevantWhen = { it.profile?.has(Quirk.REMEMBERS_ONE_HOST) != false },
        ),
        Scenario(
            id = "firmware",
            symptom = "It still won't pair, or buttons are wrong after trying everything",
            why = "Older controller firmware can lack Bluetooth Low Energy or Android support.",
            fixes = listOf(
                Fix("Xbox: update with the Xbox Accessories app on Windows or an Xbox console."),
                Fix("PlayStation: update on the console, or with Sony's firmware updater on a PC."),
                Fix("8BitDo: Ultimate Software / Firmware Updater on PC or phone."),
                Fix("GameSir: the GameSir app on a phone, or GameSir Connect on PC."),
            ),
        ),
        Scenario(
            id = "stadia-no-bt-mode",
            symptom = "Holding Y + Stadia doesn't make the light flash orange",
            why = "Bluetooth mode was never enabled on this controller. It's a one-time, permanent switch done with Google's online tool, and Google's stated deadline was 31 December 2024.",
            fixes = listOf(
                Fix("If you haven't already, try the tool at stadia.google.com/controller from Chrome on a computer. It may no longer be available."),
                Fix("Without Bluetooth mode, the controller works only by USB cable. Plug it into the TV box."),
            ),
        ),
        Scenario(
            id = "xbox-no-bluetooth",
            symptom = "My Xbox controller never appears",
            why = "The first Xbox One controllers (2013–2016) have no Bluetooth. They need Microsoft's wireless adapter, which Android doesn't support.",
            fixes = listOf(
                Fix("Bluetooth models have the plastic around the Xbox button moulded into the face of the controller. Older ones have it as part of the top section."),
                Fix("Use a USB cable instead. Android supports wired Xbox controllers."),
            ),
        ),
        Scenario(
            id = "joycon-halves",
            symptom = "My two Joy-Cons show up as two controllers",
            why = "Android treats each Joy-Con as its own controller and can't merge them.",
            fixes = listOf(
                Fix("Use them as two single-player controllers, held sideways."),
                Fix("For one full controller, use a Pro Controller or another gamepad."),
            ),
        ),
        Scenario(
            id = "switch2-unsupported",
            symptom = "My Switch 2 controller won't pair",
            why = "Switch 2 Joy-Con and Pro controllers use their own Bluetooth Low Energy protocol, which Android doesn't support.",
            fixes = listOf(Fix("Use it with a USB cable if your app supports it, or use another controller.")),
        ),
        Scenario(
            id = "steam-limited",
            symptom = "My Steam Controller connects but is hard to use",
            why = "Valve built its Bluetooth Low Energy mode for the Steam Link app. Android's own controller support only partly understands it.",
            fixes = listOf(
                Fix("It must have the Bluetooth (BLE) firmware. Update through Steam on a PC."),
                Fix("Use it inside the Steam Link app for full support."),
            ),
        ),
        Scenario(
            id = "shield-controller-app",
            symptom = "My SHIELD controller isn't found",
            why = "NVIDIA SHIELD controllers pair through NVIDIA's own app, not the normal Bluetooth list.",
            fixes = listOf(
                Fix("Open the 'SHIELD accessories' app from the SHIELD home screen and choose 'Pair an accessory'."),
                Fix("Or plug the controller into the SHIELD with a USB cable to pair it."),
            ),
        ),
        Scenario(
            id = "wired-alternative",
            symptom = "I just want it to work",
            why = "Most controllers also work with a USB cable, with no pairing needed.",
            fixes = listOf(Fix("Plug it into the TV box's USB port with a data cable (not a charge-only cable).")),
        ),
        Scenario(
            id = "bluetooth-off",
            symptom = "Bluetooth is off",
            why = "Pairing needs Bluetooth turned on.",
            fixes = listOf(Fix("Turn Bluetooth on.", OPEN_BLUETOOTH_SETTINGS)),
        ),
    )

    private val byId = all.associateBy { it.id }

    fun get(id: String): Scenario? = byId[id]

    /** Always offered on every page, after the page's own scenarios. */
    private val global = listOf("bluetooth-limit", "wired-alternative")

    /** Scenarios for the "This isn't happening" panel on a page. */
    fun forStep(step: GuideStep?, ctx: ScenarioContext): List<Scenario> {
        val ids = LinkedHashSet<String>()
        step?.troubleshooting?.let(ids::addAll)
        ctx.profile?.extraScenarios?.let(ids::addAll)
        if (!ctx.caps.isShield) ids.remove("shield-controller-app")
        ids.addAll(global)
        if (!ctx.hasPermissions) ids.add("permission-denied")
        return ids.mapNotNull(byId::get).filter { it.relevantWhen(ctx) }
    }
}
