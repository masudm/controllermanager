# PadPilot: controller pairing guide for Android TV / NVIDIA SHIELD

Pick your controller, follow a step-by-step guide, and PadPilot handles the Bluetooth work in the background:
- clearing stale pairings
- searching and pairing
- connecting
- checking that the controller actually sends input

Connected controllers appear as live testers: buttons, sticks, triggers, rumble, lights, touchpad and motion.

> **Status: early release.** Pairing has been tried on an NVIDIA SHIELD (Android 11) with DualSense,
> GameSir Nova 2 Lite and Stadia controllers. Other controllers and devices are untested.

## Build & install

Requirements: Android Studio (Meerkat 2024.3.1 Patch 1 or newer) or the Android SDK command-line tools, JDK 17+,
and SDK platform 36.

```bash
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

## Releasing

### One-time key setup

Create the signing key in PowerShell and keep it outside the repository:

```powershell
keytool -genkeypair -v -storetype PKCS12 -keystore "$HOME\padpilot-release.p12" -alias padpilot -keyalg RSA -keysize 4096 -validity 10000
```

Back up the key file and its password offline. If you lose either one, installed apps can't be updated.

Then store both as secrets on the `release` environment. The second command prompts for the password.

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME\padpilot-release.p12")) | gh secret set RELEASE_KEYSTORE_BASE64 --env release
gh secret set RELEASE_KEYSTORE_PASSWORD --env release
```

### APK release

From `main`, create and push a tag, then approve the run under Actions.

```bash
git tag v1.2.3
git push origin v1.2.3
```

Tags are `vMAJOR.MINOR.PATCH`, where each number is 0-99. A tag must point to a commit on `main`.

### Google Play bundle

Build the AAB locally from the same tag, then sign it. `jarsigner` prompts for the password.

```powershell
git switch --detach v1.2.3
./gradlew bundleRelease -PreleaseVersion=1.2.3
jarsigner -keystore "$HOME\padpilot-release.p12" app\build\outputs\bundle\release\app-release.aab padpilot
```

When you first set up the app in Play Console, choose to use your own app signing key and supply this same
one. Otherwise Google generates another key, and people can't switch between the GitHub and Play versions
without uninstalling.

### Verifying a download

```bash
gh attestation verify padpilot-v1.2.3.apk --repo masudm/controllermanager
```

## Controller photos

The picker shows a photo for a controller if `app/src/main/assets/controllers/<profile id>.jpg|png|webp`
exists. Otherwise it shows the built-in drawing. Guide steps keep the drawing, because it can highlight
which buttons to press.

The drawings are original vector art, made by `python3 tools/draw_controllers.py`. Edit that script and run it
again to change them: it writes the app's images, the button positions used for highlights, and SVG copies in
`art/controllers/`. A model variant can have its own drawing, with the id `<profile id>/<variant id>`
(for example `gamesir/t4pro`); variants without one use the controller's drawing.

Pick a controller (and its model) in the guide and press "Add to favourites" to list it first in the picker.

```bash
python3 tools/fetch_controller_images.py          # pick freely licensed photos from Wikimedia Commons
python3 tools/fetch_controller_images.py --manual dualsense ds.png "Sony, used with permission"
```

The script keeps only CC0 / CC BY / CC BY-SA / public-domain files and writes attribution to
`assets/controllers/CREDITS.txt`, which the app shows under Power tools → Image credits (CC BY needs
that). Manufacturer press photos are copyrighted, and press-kit terms usually cover editorial use only.
Use `--manual` for those only if you have permission to ship them in an app.

## Developing without a controller

Debug builds can show a demo DualSense with animated input:

```bash
adb shell am start -n com.padpilot/.MainActivity --ez demo true
```

## Layout

- **Landscape (TV):** controllers on the left 40%, guide on the right 60%.
- **Portrait:** guide on top 70%, controllers below 30%.

Each connected controller is a compact row:
- line 1: number, type and battery
- line 2: one line of outline icons (L2 L1, D-pad, left stick, Select, touchpad, Home, Start, right stick, face buttons, R1 R2) that light up, fill or move with live input
- line 3: the "hold L2 + R2 for 3 s" rumble test

"Tests" expands per-motor rumble, lights, motion, touchpad, adaptive triggers and raw details.

Every guide page has a **This isn't happening** button. It lists the known scenarios for that
step, with one-click fixes. If none of them match, it builds a report: a file saved on the device,
plus a QR code that opens a pre-filled GitHub issue on your phone. Set where reports go with
`-PreportUrl=https://github.com/<you>/<repo>/issues/new` (the default is this repo).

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
ui/                     Compose UI: guide panel, tester panel (InputStrip), power tools
tools/                  draw_controllers.py, fetch_controller_images.py
```

### Add a controller
1. Create a `ControllerProfile` in `controllers/profiles/`. Copy a similar one and change the name matcher, quirks and steps.
2. Add it to `ControllerCatalog.all`.
3. Add a `draw_*` function with the same id to `tools/draw_controllers.py` (and one per variant that looks different) and run it.
4. Run `./gradlew testDebugUnitTest`. The tests check that scenario ids exist, variants are chosen before they're used, every path ends properly, and name matching works.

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
| Connect after pairing | wait for Android → hidden HID-host `connect()` → a card that opens Android's pairing screen |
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
