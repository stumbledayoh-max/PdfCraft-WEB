# BoardCraft

BoardCraft is an Android controller and Cardboard workspace based on the
open-source QCXR-XR-Wrapper and pojlib projects. It is **not** a complete QCXR
Minecraft player.

## Installable artifact

- **APK:** `dist/BoardCraft-1.0.0.apk`
- **Application name:** BoardCraft
- **Package:** `com.fkxstudios.boardcraft.pojlib`
- **Android:** API 29+ (Android 10), arm64-v8a
- **Size:** 11,008,976 bytes
- **SHA-256:** `ef50a5426d152c22e9015b6f4296d8a27bd13dc1955dfcac18bda6c533103542`
- **Signing:** local BoardCraft development certificate (`CN=BoardCraft`)

The APK is intended for Android's normal installer or `adb install`. It has not
been installation-tested in this environment. If a different BoardCraft build
with the same package is already installed, Android may require it to be
uninstalled first because the signing certificate differs. The development
keystore is not included in the repository.

The APK retains v1, v2 and v3 signatures. Since its manifest declares minSdk
29, Android 9+ uses v3; verification across API 18–34 reports all three schemes
as valid. The `false` lines from a single-range `apksigner verify` are scheme
selection results, not a missing signature.

## Included functionality

- BoardCraft launcher and controller/motion diagnostic screens.
- Android `InputDevice` normalization for Joy-Con, PlayStation/DualShock/
  DualSense and Xbox-style gamepads using Android's standardized gamepad
  keycodes: buttons, D-pad/hat, sticks, triggers, stick clicks, Start/Select,
  Home and Capture where supplied by the report.
- Joy-Con report decoding for `0x21`, `0x30`, `0x31`, `0x32`, `0x33` and the
  compact `0x3f` report. Full reports include three accelerometer/gyroscope
  samples; compact reports use their side-specific button layout. Raw samples
  and nominal uncalibrated m/s² and rad/s values are exposed separately.
- An optional Joy-Con HID-host L2CAP connection that requests full report mode
  and enables the IMU. This depends on the phone's Bluetooth stack exposing
  those channels; the normal Android gamepad path remains available when it
  does not.
- Cardboard mode with separate left/right eye viewports, a perspective grid
  and cube, touch look controls, phone rotation/gyro input, and Joy-Con gyro
  integration when no phone rotation-vector sensor is available.
- The QCXR pojlib AAR classes, assets and arm64 native libraries are bundled.

## Verification performed

- Host-side Joy-Con report parser regression tests pass, including packed
  sticks, compact left/right buttons, hats, IMU averaging and malformed input.
- Host-side standardized gamepad mapping tests pass, including PlayStation and
  Xbox device-name classification.
- Manual API-34 Java compilation, DEX generation, packaging and signing pass.
- `aapt2` badging reports package `com.fkxstudios.boardcraft.pojlib`, label
  `BoardCraft`, minSdk 29 and targetSdk 34.
- Apktool 2.9.3 successfully decoded the manifest, resources and DEX.
- `apksigner` verifies v1/v2/v3 across API 18–34 and v3 for the declared
  API-29+ range.

No physical Android device or emulator was available for an installation or
hardware-controller test in the build environment. Controller, Cardboard,
L2CAP and IMU behavior therefore still requires on-device validation.

## Rebuild

`tools/build-apk.sh` is the manual API-34 build route used for this artifact.
It requires `JAVA`, `ANDROID_JAR`, `AAPT2`, `DX_JAR`, `JAVAC_TOOLS_JAR`,
`APKSIGNER_JAR`, `KEYSTORE` and `KEYSTORE_PASSWORD`; `KEY_ALIAS` defaults to
`boardcraft`. The script cleans generated outputs without deleting the
keystore, signs v1/v2/v3, and runs the signature and badging checks.

```bash
JAVA=/path/to/java \
ANDROID_JAR=/path/to/android-34/android.jar \
AAPT2=/path/to/aapt2 \
DX_JAR=/path/to/dx.jar \
JAVAC_TOOLS_JAR=/path/to/tools.jar \
APKSIGNER_JAR=/path/to/apksigner.jar \
KEYSTORE=/path/to/boardcraft.jks \
KEYSTORE_PASSWORD=... \
bash tools/build-apk.sh
```

The regression suites can be run with `tools/test-parser.sh` and
`tools/test-controller.sh` using `JAVA`, `JAVAC_TOOLS_JAR` and `ANDROID_JAR`
when no system JDK is installed.

## Runtime limitations

This is a controller/Cardboard build, **not a complete QCXR Minecraft player**.
The open-source wrapper does not contain the Unity player native libraries
(`libunity`/`libmain`), and a legitimate QCXR base APK could not be downloaded
in this environment. The `pojlib runtime` screen therefore does not attempt a
Minecraft launch that would crash. A full game build requires a legitimate QCXR
base APK to patch or a complete Unity/Gradle build with those player libraries.
Optional upstream pojlib dependencies are not all resolved by the manual build;
the included classes are bundled for diagnostics, not as a complete launcher.

Joy-Con motion also depends on the Android device exposing HID control and
interrupt L2CAP channels to apps. Many stock ROMs reserve those channels for the
system Bluetooth service. In that case BoardCraft reports the limitation and
uses standard Android gamepad input instead of presenting phone sensors as if
they were Joy-Con sensors.

## Source layout

- `app/src/main/java/com/fkxstudios/boardcraft/pojlib/`: BoardCraft activities,
  controller normalization, Joy-Con protocol code and Cardboard renderer.
- `app/src/main/AndroidManifest.xml`: package, permissions and activities.
- `app/libs/`: upstream pojlib AAR and local compile dependencies.
- `tests/JoyConReportParserTest.java`: host-side protocol regression tests.
- `tests/ControllerMappingTest.java`: host-side gamepad mapping tests.
- `tools/build-apk.sh`: reproducible manual APK build and verification.
- `upstream/`: upstream license and provenance information.

See `UPSTREAM.md` for source commits and protocol references.
