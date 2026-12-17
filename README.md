# ROADGUARD 360

ROADGUARD 360 is an offline-first Android road-safety application for two-wheeler
riders and pedestrians. The Android app keeps reports and preferences on-device,
uses GPS/camera/Bluetooth only in relevant foreground flows, and does not request
`INTERNET` or depend on an account or cloud service.

The separate `web-demo/` directory is a static browser workspace. It uses browser
storage and does not synchronize with Android.

## 1. Honest final classification

Overall project: **PARTIALLY COMPLETED**.

| Area | Classification | Basis |
| --- | --- | --- |
| Clean Android build, debug APK, JVM tests, lint, instrumentation-source compilation | **PASSED** | Executed in this workspace; exact results in section 8. |
| Web workspace production build | **PASSED** | `npm.cmd run build` completed; browser camera is not implemented. |
| Modules 01-05, 07, 08, 10 | **PARTIALLY COMPLETED** | Real code and local tests exist, but hardware behavior is not validated. |
| Module 06 Helmet Safety / Module 09 rider-session integration | **PARTIALLY COMPLETED** | Bundled model, real front-camera flow, shared session, gating and JVM decoder tests are implemented; on-device inference/accuracy is untested. |
| Safe Route, Voice Help, cloud/online sync, guaranteed BLE delivery | **BLOCKED** | No implemented backend/service or validated two-device delivery. |
| Physical-device, real GPS, real camera, airplane-mode, two-device BLE, crash, TTS and dialer/SMS runtime QA | **NOT TESTED** | No device/emulator was connected to `adb` in this pass. |

Do not interpret compilation or JVM tests as proof of real-world detection,
crash recognition, navigation safety, relay delivery or emergency dispatch.

## 2. Problem, theme and solution

Riders need useful safety information when mobile data is unavailable. The
project addresses road hazards, speed awareness, pedestrians, helmet checking,
emergency preparation and peer-to-peer relay under the road-safety and resilient
low-connectivity theme of the Road Safety Innovation Challenge & Hackathon 2027.

GPS, camera, Bluetooth and internet connectivity are independent: one does not
imply another. Emergency help remains reachable in either entry mode.

## 3. First-run modes and shared riding session

The launcher opens `WelcomeActivity` on first launch:

- **I'm a Rider** explains the helmet check, persists the mode choice and opens
  `HelmetSafetyActivity`.
- **Explore App** persists the mode choice and opens the main shell without a
  helmet check. Reports, settings/profile, emergency contacts, Crash/SOS,
  Emergency Relay and general information remain available.

Returning users go straight to the app shell. Rider mode without an active
session shows a locked status and a **Verify helmet** action.

One `RidingSessionManager` held by `RoadGuardApplication` owns the only active
session. The active session is memory-only, so a process restart requires a new
check. The home status bar shows whether riding is active/locked and provides an
obvious **End session** action. Ending the session re-locks Speed Alert, Road
Alerts, People Alert and Helmet Safety; those screens also check the gate on
direct launch and on resume. Emergency/general screens never use this gate.

## 4. Current feature status

| Module | Status |
| --- | --- |
| 01 - Foundation | Implemented; home navigation and connectivity/GPS indicators compile. **PARTIALLY COMPLETED**. |
| 02 - Offline engine | Room 2.6.1 local reports, hazards, profile, contacts, relay and crash records; no cloud sync. **PARTIALLY COMPLETED**. |
| 03 - Speed Alert | Foreground GPS speed, saved thresholds, stale/accuracy checks. Real moving-device testing **NOT TESTED**. |
| 04 - Road Alerts | Local hazards and proximity calculations. Real GPS testing **NOT TESTED**. |
| 05 - People Alert | CameraX and bundled TFLite person detector; camera inference and binary provenance/license not fully verified. **PARTIALLY COMPLETED**. |
| 06 - Helmet Safety | Bundled MIT PPE model, raw YOLO-style decoder, real front-camera frames and explicit confirmation. Device inference/accuracy **NOT TESTED**. **PARTIALLY COMPLETED**. |
| 07 - Crash Detection and SOS | Foreground opt-in heuristic, cancelable countdown, local contacts, user-confirmed external handoff. Not calibrated. **PARTIALLY COMPLETED**. |
| 08 - Emergency Relay | Best-effort BLE nearby relay with validation, dedupe, hop/expiry/rate limits and local events. No delivery guarantee. **PARTIALLY COMPLETED**. |
| 09 - Integration | Welcome flow, single riding session, home status/end action and feature gating implemented; hardware QA **NOT TESTED**. **PARTIALLY COMPLETED**. |
| 10 - Crash/SOS verification | Existing implementation and tests retained. Device QA **NOT TESTED**. **PARTIALLY COMPLETED**. |

Safe Route and Voice Help are placeholders and remain **BLOCKED**.

## 5. Helmet verification behavior

The helmet screen is front-camera-only. It uses CameraX `DEFAULT_FRONT_CAMERA`,
requests the camera permission at runtime, shows a live preview, and analyzes
real `ImageProxy` frames with the bundled on-device model. It has explicit
permission-denied/permanent-denied, missing-front-camera, camera-init-error,
model-load-error, poor-lighting and detection-error states. The analyzer is
single-threaded, throttled, and unbinds the camera on stop, backgrounding,
confirmation and destruction.

A ride unlocks only when a real detected `helmet` object passes the confidence
threshold, is associated with a visible rider by `HelmetDetection`, and the user
taps **Confirm & Start Ride**. Opening the camera, loading the model or a mere
navigation action never unlocks riding features. Detection output is never
fabricated.

**Important limitation:** helmet-object detection does not prove that the helmet
is correctly worn, fitted or fastened. It is advisory only.

## 6. Technology and architecture

- Android: Java 17, SDK 35, Gradle 8.9, AGP 8.7.3; `minSdk 24`.
- UI: XML layouts, View Binding, Material 3, AndroidX fragments/RecyclerView.
- Persistence: one Room database, schema version 4, with explicit migrations.
  Destructive migration fallback is not enabled.
- Device: LocationManager, CameraX 1.4.1, Android sensors, BLE.
- Models: TensorFlow Lite Task Vision 0.4.4 for people; TensorFlow Lite
  runtime/support 2.16.1 with a raw interpreter for the bundled PPE model.
- Tests: JUnit 4.13.2; instrumentation sources compile but were not executed.
- Browser: static HTML/CSS/JavaScript, no runtime npm dependency.

## 7. Offline-first behavior and status honesty

The manifest does not request `INTERNET`. Local Room records, settings, TFLite
inference, GPS speed and BLE relay do not require mobile data or Wi-Fi.

- GPS requires permission, location services and a usable fix.
- Camera requires permission, front-camera hardware and a successfully loaded model.
- Crash monitoring requires compatible sensors and foreground opt-in.
- BLE requires permissions, Bluetooth and consenting nearby participants.
- Connectivity status is not a GPS, camera, Bluetooth or backend status.

Reports are stored locally. There is no upload/sync service, so the app does not
claim queued synchronization or online delivery. Local duplicate suppression is
not presented as successful transmission. The browser reports only the browser
`navigator.onLine` hint; its records remain local.

## 8. Verification record

Final clean Android command, run from `C:\Users\manas\RoadGuard360`:

```powershell
$env:JAVA_HOME = 'C:\Users\manas\Android\jdk17'
$env:ANDROID_HOME = 'C:\Users\manas\Android\sdk'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
.\gradlew.bat clean :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:compileDebugAndroidTestJavaWithJavac --no-daemon
```

Exact result: **BUILD SUCCESSFUL in 1m 28s**; 63 actionable tasks (49 executed,
14 from cache).

- Debug APK: `app\build\outputs\apk\debug\app-debug.apk`, **100,134,164 bytes**.
- JVM tests: **18 suites, 66 tests, 0 failures, 0 errors, 0 skipped**.
- Lint: **0 errors, 53 advisory warnings**.
- Instrumentation sources: **compiled successfully**, not executed.
- `adb devices`: no connected device/emulator; no runtime hardware QA was done.
- Browser: `node --check app.js` and `npm.cmd --prefix web-demo run build`
  succeeded; 7 files were written to `web-demo/dist`.

Advisory build notes: deprecated-API notes and unpackaged TensorFlow Lite JNI
libraries are warnings only. The release APK is unsigned unless signed separately.

## 9. Manual QA still required

1. Fresh launch: confirm welcome choices, returning-user behavior, mode switch,
   session status and **End session**.
2. Deny and permanently deny camera permission; verify honest states and settings link.
3. Use a real front camera in even and poor light; verify preview, real frames,
   retry, rotation/background cleanup, result, confidence and confirmation.
4. Independently test whether helmet/no-helmet detections are accurate; do not
   treat a helmet object as proof of correct wearing.
5. Verify riding features lock after ending the session, including direct launches.
6. Test GPS denial/off/weak fixes, stale readings and speed thresholds while mobile.
7. Test crash countdown cancellation, sensor behavior and external dialer/message
   handoff without staging a dangerous crash.
8. Test BLE only with consenting devices and confirm that no delivery is claimed
   without an acknowledgement.
9. Run the Room instrumentation suite on a device and repeat with airplane mode.

## 10. Known limitations

- On-device helmet inference and accuracy are untested; model training-data
  provenance is not documented upstream.
- People-model binary provenance/license needs a project-side decision.
- Crash thresholds are uncalibrated heuristics.
- No two-device BLE delivery test, real GPS test, physical-device test or
  airplane-mode test is recorded.
- No cloud/backend sync, Safe Route or Voice Help implementation exists.
- Browser camera detection is not implemented.

## 11. Demonstration readiness

Reasonable to demonstrate after installing the debug APK, with caveats:

- Offline launch, welcome/mode selection, shared session status and local records.
- Speed/Road/People feature gating and permission/state UI.
- Front-camera verification UI and bundled model loading state; do not claim
  validated detection accuracy on hardware.
- Crash/SOS countdown cancellation as a heuristic preview.
- Emergency contacts and user-confirmed external dialer/message handoff.
- BLE UI as best-effort, with no delivery claim.

Do not demonstrate as complete: proven helmet compliance, safe routing, voice
help, validated crash detection, guaranteed relay, automatic emergency dispatch,
internet sync or cross-device/shared-backend synchronization.

## 12. Originality and third-party credits

Project-specific Java, XML, browser UI and integration logic are maintained for
ROADGUARD 360. AndroidX, Material Components, Room, CameraX, TensorFlow Lite,
Guava and test libraries retain their upstream licenses.

The bundled PPE model and labels come from
`https://github.com/spritlesoftware/ppe-detection-android` and are MIT licensed;
the notice is recorded in `THIRD_PARTY_NOTICES.md` and
`app/src/main/assets/helmet_ppe_LICENSE.txt`. SHA-256 of the model is
`39F9220D20F25CCC55F20361932C63E92D0B3DEDA13B16DFE76353C428DC8661`.

Common Android boilerplate (View Binding inflation, permission launchers,
RecyclerView adapters and Room DAO/repository scaffolding) follows standard
AndroidX patterns; project-specific rules, decoder, UI copy and integration code
were written for this app. This is an implementation review, not a global
plagiarism or similarity scan, and it does not guarantee uniqueness.
