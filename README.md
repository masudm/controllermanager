# PadPilot: controller pairing guide for Android TV / NVIDIA SHIELD

Pick your controller, follow a step-by-step guide, and PadPilot handles the Bluetooth work in the background:
- clearing stale pairings
- searching and pairing
- connecting
- checking that the controller actually sends input

Connected controllers appear as live testers: buttons, sticks, triggers, rumble, lights, touchpad and motion.

> **Status: prototype, not yet compiled.** It was written in an environment that couldn't reach
> `dl.google.com`, so the first build will probably surface a handful of small compile errors. Fix
> them in Android Studio before installing.

## Build & install

Requirements: Android Studio (Ladybug or newer) or the Android SDK command-line tools, JDK 17+,
and SDK platform 35.

```bash
cd padpilot
./gradlew assembleDebug          # APK at app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # catalog consistency tests (JVM, no device)
```

Install on a SHIELD:
1. On the SHIELD, open Settings → Device Preferences → About and click Build 7 times to enable developer options.
2. Turn on Developer options → Network debugging.
3. Then run:

```bash
adb connect <shield-ip>:5555
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The app shows up in the Android TV launcher (it declares a leanback banner) and also works on phones and tablets.

## Layout

- **Landscape (TV):** controllers on the left 40%, guide on the right 60%.
- **Portrait:** guide on top 70%, controllers below 30%.

Every guide page has a **This isn't happening** button. It lists the known scenarios for that
step, with one-click fixes. If none of them match, it builds a report: a file saved on the device,
plus a QR code that opens a pre-filled GitHub issue on your phone. Set where reports go with
`-PreportUrl=https://github.com/<you>/<repo>/issues/new` (the default is this repo, which is private).

## How it's organised

```
controllers/            ControllerProfile model, matcher, drawing spec, catalog
controllers/profiles/   One file per family (PlayStation, Xbox/Nintendo, Others)
guide/GuideStep.kt      Step types: Info, ButtonCombo, ChooseVariant, Question, ForgetOld, Pair, Verify, Done
scenarios/              "This isn't happening" situations and their fixes
bluetooth/              Public API wrapper, hidden API calls, Companion Device Manager, BondManager (fallback chains)
privileged/             Root / Shizuku backends + an app_process helper (PrivilegedMain)
input/                  Gamepad tracking and live input state (no Bluetooth permission needed)
features/               Rumble, lights, battery, motion, PlayStation raw HID (root)
ui/                     Compose UI: guide panel, tester panel, power tools
```

### Add a controller
1. Create a `ControllerProfile` in `controllers/profiles/`. Copy a similar one and change the name matcher, drawing, quirks and steps.
2. Add it to `ControllerCatalog.all`.
3. Run `./gradlew testDebugUnitTest`. The tests check that scenario ids exist, variants are chosen before they're used, every path ends properly, and name matching works.

### Add a scenario
1. Add a `Scenario` to `ScenarioCatalog.all`.
2. Reference its id from a step's `troubleshooting` list or a profile's `extraScenarios`.
3. If it needs an automatic fix, add a `FixAction` and handle it in `GuideViewModel.perform`.

### Quirks change behaviour, not just text
For example, `FORGET_BEFORE_EVERY_PAIR` (Stadia) makes the "clear old pairings" step run automatically
and adds a "next time" reminder. `REMEMBERS_ONE_HOST` and `WAKES_CONSOLE` add console-related scenarios.

## Fallbacks by system capability

| Task | Tried in order |
|---|---|
| Forget a controller | Companion Device API `removeBond(associationId)` (Android 16+, if PadPilot paired it) → hidden `BluetoothDevice.removeBond()` (expected to work up to Android 12L, so on SHIELD) → root helper → Shizuku helper → open Bluetooth settings and watch for the unpair |
| Pair | Companion Device chooser (Android 16+) or in-app discovery + `createBond()` → Android TV "Add accessory" screen → Bluetooth settings. Success is detected from real input, whatever path was used |
| Connect after pairing | wait for Android → hidden HID-host `connect()` → Bluetooth settings |
| Restart Bluetooth | `disable()/enable()` (≤ Android 12) → `cmd bluetooth_manager` via root/Shizuku → manual |
| Rumble | `InputDevice.vibratorManager` (12+) / `vibrator` (older) → raw HID report (root, PlayStation) |
| Lights / battery / motion | Android 12+ `InputDevice` APIs → raw HID light bar (root, PlayStation) |
| Adaptive triggers | Root only (raw HID, experimental) |

Power tools (⚙ in the guide header) shows which of these work on the current device, and lets you
enable root or Shizuku. Nothing privileged runs unless you turn it on there.

## Things to verify on real hardware first

1. Whether hidden `removeBond()` works on SHIELD Experience 9.x. This decides fully automatic Stadia re-pairing without root.
2. Whether controllers auto-connect after an app-initiated `createBond()`, or need the HID-host nudge.
3. Whether the Android TV `CONNECT_INPUT` pairing screen resolves on SHIELD.
4. How the touchpad events of DualSense/DS4 arrive on Android 11 (pointer capture vs. mouse).
5. Whether the root helper (`app_process` + `PrivilegedMain`) can get a `BluetoothAdapter` without a Context on Android 12+.

Reports from the in-app button include the method log, which shows which fallback was used.
