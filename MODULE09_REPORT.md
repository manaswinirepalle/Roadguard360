# ROADGUARD 360 — Module 09 Final Integration and QA Report

**Report date:** 17 December 2026  
**Project:** `C:\Users\manas\RoadGuard360` (no Git repository; uncommitted workspace edits)  
**Scope:** Existing Modules 01-10 were retained. This pass completed the shared
rider-verification/riding-session flow and corrected stale status documentation.

> Earlier Module 09 notes recorded a pre-integration audit and a blocked Helmet
> Safety screen. This report supersedes those historical claims. Current summary
> status is in `README.md`; Module 10 history is in `MODULE10_REPORT.md`.

## 1. Final classification

**Overall: PARTIALLY COMPLETED.**

| Verification item | Classification | Evidence |
| --- | --- | --- |
| Clean build, debug APK, JVM tests, lint, Android-test source compilation | **PASSED** | Executed locally; section 6. |
| Web demo production build | **PASSED** | `node --check` and `npm.cmd run build`; browser camera intentionally absent. |
| Welcome + single session + riding gate implementation | **PARTIALLY COMPLETED** | Code and JVM rule tests pass; UI/hardware flow not device-tested. |
| Bundled helmet model + real front-camera detection pipeline | **PARTIALLY COMPLETED** | Model bundled, decoder unit-tested, runtime tensor shapes validated in code; camera inference untested. |
| Physical-device, GPS, front-camera, BLE peer, crash, TTS, dialer/SMS and airplane-mode QA | **NOT TESTED** | `adb devices` listed no device/emulator. |
| Safe Route, Voice Help, online/cloud sync, guaranteed relay delivery | **BLOCKED** | No implemented service or validated peer demonstration. |

Compilation and JVM tests are not presented as proof of real helmet detection.

## 2. What changed in this pass

1. Added `WelcomeActivity` as the launcher. First launch offers **I'm a Rider**
   and **Explore App**. Returning users enter `MainActivity` directly; the mode
   choice is persisted but the active session is not.
2. Added `AppMode`, `RidingSessionRules`, `RidingSessionManager` and
   `RidingSessionGate`, with one app-wide session owned by `RoadGuardApplication`.
3. Reworked `HelmetSafetyActivity` into a real front-camera verification screen:
   CameraX preview, real frame analysis, bundled model, honest states, retry,
   explicit **Confirm & Start Ride**, and a clear "does not prove correct wearing"
   warning.
4. Replaced the blocked Task-API helmet helper with a raw TFLite interpreter and
   `YoloOutputDecoder`, matching the upstream YOLO-style output layout:
   `[1, classes+4, anchors]`, normalized boxes, confidence filtering and NMS.
5. Added a visible session bar in `MainActivity` with active/locked status, a
   **Verify helmet**/**Switch mode** action and an obvious **End session** action.
6. Marked Speed Alert, Road Alerts, People Alert and Helmet Safety as locked in
   the home grid until the shared session is active. Those four activities also
   gate direct launches and resume. Emergency SOS, contacts, Crash/SOS, relay,
   reports, settings/profile and general information were not gated.
7. Bundled the MIT-licensed PPE model, labels and license notice.
8. Changed the relay event log label from "Sent" to **Created locally** for
   locally originated records, because no delivery is claimed.
9. Updated Android, web and report documentation to remove stale "no helmet
   model", "53 tests", "47 warnings", "schema 3", and device/emulator claims that
   conflicted with recorded evidence.

## 3. Session semantics

- `RidingSessionRules.isRidingUnlocked()` requires `RIDER` mode **and** an active
  session. Any other combination is locked.
- `requiredAction()` maps state to `VERIFY_HELMET`, `SWITCH_MODE` or
  `END_SESSION`; the same rules drive the home bar and JVM tests.
- `startSession(note)` is called only after a real detection result and explicit
  confirmation. It sets mode to `RIDER`, stores a note and timestamp in memory,
  and notifies listeners.
- `endSession()` clears the active session and re-locks riding features.
- The mode choice survives process restart via `SharedPreferences`; the active
  session deliberately does not. Backgrounding stops camera scanning, and
  returning requires a fresh start.

## 4. Helmet verification honesty

The screen requests `CAMERA` at runtime and uses `CameraSelector.DEFAULT_FRONT_CAMERA`
with no silent back-camera fallback. It validates the bundled asset, label count,
float tensor types and tensor shapes before enabling Start. It checks
`FEATURE_CAMERA_FRONT`, shows permanent-denial/settings guidance, camera-init
errors, model-load errors, detection errors and poor-lighting guidance.

A detection is accepted only when:

- the raw decoder finds a class score at or above `0.45f`;
- NMS leaves a usable candidate;
- `HelmetDetection` associates a `helmet` object with a visible rider at or
  above `0.55f`;
- the user taps **Confirm & Start Ride**.

No detection is synthesized; opening the preview or merely loading the model
never unlocks anything. The UI repeatedly states that helmet-object detection
does not prove correct wearing, fit or fastening.

## 5. Model provenance and license

- Files: `app/src/main/assets/helmet_ppe_model.tflite`,
  `helmet_ppe_labels.txt`, `helmet_ppe_LICENSE.txt`.
- Source: <https://github.com/spritlesoftware/ppe-detection-android>.
- Labels: `helmet`, `no-helmet`, `no-vest`, `person`, `vest`.
- SHA-256: `39F9220D20F25CCC55F20361932C63E92D0B3DEDA13B16DFE76353C428DC8661`.
- License: MIT, copyright (c) 2024-2026 Surendra Maran and contributors.
  Full notice: `THIRD_PARTY_NOTICES.md`.
- Training-data provenance is not documented upstream. On-device accuracy is
  **NOT TESTED**.

## 6. Exact verification results

Command:

```powershell
$env:JAVA_HOME = 'C:\Users\manas\Android\jdk17'
$env:ANDROID_HOME = 'C:\Users\manas\Android\sdk'
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
.\gradlew.bat clean :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:compileDebugAndroidTestJavaWithJavac --no-daemon
```

Result: **BUILD SUCCESSFUL in 1m 28s**; 63 actionable tasks (49 executed,
14 from cache).

- Debug APK: **100,134,164 bytes**.
- JVM tests: **18 suites, 66 tests, 0 failures, 0 errors, 0 skipped**.
- Lint: **0 errors, 53 advisory warnings**.
- Instrumentation Java compilation: **PASSED**; tests were **not executed**.
- Web: `node --check app.js` passed; `npm.cmd --prefix web-demo run build`
  produced 7 files in `web-demo/dist`.

New/changed JVM suites in this pass: `RidingSessionRulesTest` (3),
`YoloOutputDecoderTest` (4), plus a hyphenated `no-helmet` case in
`HelmetDetectionTest`. They test pure rules and output decoding only.

## 7. Offline-first and capability status

No `INTERNET`, `SEND_SMS` or `CALL_PHONE` permission was added. The app remains
local-only. Connectivity, GPS, camera and Bluetooth availability are shown as
independent conditions. Reports are stored locally with duplicate suppression,
but there is no upload service and no claim of synchronization or delivery.
The browser workspace has no camera API usage; its text now says so explicitly.

## 8. Remaining work and limitations

- Run the full manual checklist in `README.md` section 9 on a real device.
- Validate real helmet/no-helmet inference, false positives, lighting and rotation.
- Review the pre-existing people model's exact binary provenance/license.
- Run instrumentation tests on a device/emulator.
- Calibrate crash thresholds and validate BLE with consenting peers.
- Implement Safe Route, Voice Help and any backend only as separately reviewed work.

## 9. Originality

The session state, gate, decoder, layouts, UI copy and tests were written for
this project. View Binding inflation, permission launchers, RecyclerView adapters
and Room DAO/repository scaffolding are conventional Android boilerplate following
AndroidX patterns. Third-party libraries and the MIT-licensed PPE model are
credited in `THIRD_PARTY_NOTICES.md`. This is not a global similarity/plagiarism
scan and does not guarantee uniqueness.
