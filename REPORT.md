# ROADGUARD 360 — Module 01 Final Report

**Project:** ROADGUARD 360
**Module:** 01 — Foundation (home screen, offline shell, navigation)
**Package:** `com.roadguard360.app`
**Location:** `C:\Users\manas\RoadGuard360`
**Report date:** 14 December 2026
**Stack:** Native Android, Java 17, XML layouts, Gradle Kotlin DSL

---

## 1. Files created

No Android or Gradle project existed in the workspace before this module, so every file
below is new. Nothing pre-existing was deleted or overwritten.

### Build and configuration (8 files)

| File | Purpose |
| --- | --- |
| `settings.gradle.kts` | Repositories, `:app` module, root name |
| `build.gradle.kts` | AGP 8.7.3 plugin declaration |
| `app/build.gradle.kts` | SDK levels, Java 17, View Binding, dependencies |
| `gradle.properties` | JVM/AndroidX build flags |
| `gradle/wrapper/gradle-wrapper.properties` | Gradle 8.9 distribution |
| `gradle/wrapper/gradle-wrapper.jar` | Wrapper launcher |
| `gradlew`, `gradlew.bat` | Wrapper scripts |
| `local.properties` | Local SDK path (machine-specific, ignored by git) |

Plus `app/proguard-rules.pro`, `.gitignore`, `README.md` and this report.

### Java sources (15 main classes + 1 test class)

| Area | Files |
| --- | --- |
| Application | `RoadGuardApplication` |
| Activity | `MainActivity` |
| UI — home | `ui/home/HomeFragment` |
| UI — placeholders | `ui/common/BasePlaceholderFragment`, `ui/map/MapFragment`, `ui/reports/ReportsFragment`, `ui/profile/ProfileFragment` |
| Adapters | `SafetyFeatureAdapter`, `FeatureGridSpacingDecoration` |
| Models | `SafetyFeature`, `OfflinePackStatus` |
| Services | `ConnectivityMonitor`, `GpsStatusMonitor` |
| Data | `OfflinePackRepository` |
| Utility | `GreetingPeriod` |
| Test | `GreetingPeriodTest` (JUnit 4) |

### Resources

- 5 layouts: `activity_main`, `fragment_home`, `fragment_placeholder`,
  `item_safety_feature`, `dialog_sos`
- 16 original vector icons (navigation, features, status, launcher foreground/monochrome)
- 8 shape drawables (brand mark, pills, badges, dialog icon, dot)
- 6 value files (`colors`, `dimens`, `integers`, `strings`, `styles`, `themes`) plus a
  `values-sw600dp/integers.xml` tablet override
- 1 bottom-navigation menu and 1 colour selector
- Adaptive launcher icons (`mipmap-anydpi-v26`) and legacy PNGs in five densities
- 1 offline asset: `assets/offline/emergency_contacts.json`

### Documentation added

- `README.md` — overview, setup, status, build/test record, credits
- `REPORT.md` — this document
- `docs/screenshots/01-home-offline.png`, `02-sos-dialog.png`,
  `03-map-placeholder.png` — captured during emulator verification

---

## 2. Architecture

The app uses a small, deliberately layered structure so later modules can extend it
without rewrites.

```
UI (activities, fragments, adapters)
        │ observes LiveData / callbacks
Services (ConnectivityMonitor, GpsStatusMonitor)     Data (OfflinePackRepository)
        │ owns one system callback                    │ reads bundled assets
        └────────────── RoadGuardApplication ─────────┘
                     (composition root, app scope)
```

**Key decisions**

1. **App-scoped composition root.** `RoadGuardApplication` creates the connectivity
   monitor, GPS monitor and offline repository once. Fragments never register system
   callbacks, so no observer can outlive a destroyed view.
2. **Connectivity means validated internet.** `ConnectivityMonitor` checks the active
   network for `NET_CAPABILITY_INTERNET` and `NET_CAPABILITY_VALIDATED`, then publishes
   a `LiveData<Boolean>` from a single default-network callback. A Wi-Fi link alone is
   not reported as online.
3. **GPS awareness without location.** `GpsStatusMonitor` queries provider presence and
   enabled state only. It never requests a fix, never holds a location listener and never
   exposes coordinates.
4. **Genuine offline readiness.** `OfflinePackRepository` opens
   `assets/offline/emergency_contacts.json` on a single-thread executor, validates that
   each contact has a name and number, and posts a summary to the main thread. A
   malformed pack reports `INCOMPLETE`; an I/O or parse failure reports `UNAVAILABLE`.
5. **Lazy fragment shell.** `MainActivity` adds destinations on first selection and uses
   hide/show afterwards, preserving state. Back from any non-home tab returns to Home,
   then delegates to the system.
6. **View Binding throughout.** Layout/type mismatches fail at compile time instead of
   crashing at runtime.
7. **Design tokens over literals.** Colours, spacing, radii and type are resources; the
   six quick-access entries are a Java enum carrying string/icon/colour resource IDs.

---

## 3. Functionality delivered

### Home header
- Original ROADGUARD 360 wordmark with a shield glyph.
- Time-aware greeting (morning / afternoon / evening / night).
- Connectivity pill with both a coloured dot and a text label, so status is never
  conveyed by colour alone.

### Safety status card
- **Application:** Ready whenever the home screen renders.
- **Connection:** Online/Offline from the validated network capability.
- **Offline resources:** `Ready · N helplines`, `Incomplete` or `Unavailable`, based on
  the real bundled JSON.
- **GPS signal:** Available / Turned off / Not available / Checking, from provider state.
- **Summary strip:** green/amber/red with text describing the offline pack state.

### Quick access
Six cards with the exact required labels: **Safe Route, Speed Alert, Road Alerts,
People Alert, Voice Help, My Safety**. Each card describes itself as planned and shows a
Snackbar when tapped. No feature screen, data or result is simulated.

### Emergency
The SOS button opens a confirmation dialog. The dialog states plainly that SOS is not
active, that no alert was sent and that no emergency service was contacted, and points to
the real national number **112**. No call, SMS, notification or dispatch occurs.

### Navigation
Bottom navigation with Home, Map, Reports and Profile. Home is functional; the other
three are labelled placeholders that explicitly say their features arrive later. State
survives configuration changes, and Back from any tab returns Home.

### Offline foundation
- No network request at startup; the manifest requests no `INTERNET` permission.
- Bundled offline pack parsed and validated from the APK.
- All status text and layout rendering work with no connection.
- Edge-to-edge layout with correct insets; the navigation bar stays readable on API
  24–25 by using opaque navy where dark navigation icons are unavailable.

### Explicitly not implemented (by design)
Map/tiles, route calculation, speed detection, hazard reporting, voice recognition,
accounts, crash detection, Bluetooth relay, calls/SMS, cloud sync.

---

## 4. Build and test results

Environment: Windows 11 (10.0.26200), Temurin JDK 17.0.21.1, Gradle 8.9 wrapper,
AGP 8.7.3, Android SDK Platform 35, Build-Tools 35.0.0, Platform-Tools 37.0.3.

| Command | Result |
| --- | --- |
| `./gradlew assembleDebug` | **BUILD SUCCESSFUL** in 43 s (incremental) — `app-debug.apk`, 7.05 MB |
| `./gradlew testDebugUnitTest` | **BUILD SUCCESSFUL** — 5 tests, 0 failures, 0 errors |
| `./gradlew lintDebug` | **BUILD SUCCESSFUL** — 0 errors, 14 advisory warnings |
| `./gradlew assembleRelease` | **BUILD SUCCESSFUL** — `app-release-unsigned.apk`, 4.83 MB |

Unit tests cover greeting boundaries at 05, 12, 17 and 21, the night window across
midnight, and rejection of invalid hours.

Lint warnings are limited to:
- `UnusedAttribute` for `accessibilityHeading` (API 28+) and
  `enableOnBackInvokedCallback` (API 33+) — ignored below those levels by design.
- `GradleDependency` notices that newer AndroidX versions exist. Those releases require
  a compile SDK newer than 35, so versions are pinned intentionally.

APK inspection with `aapt` confirmed: `minSdk 24`, `targetSdk 35`, label
`ROADGUARD 360`, packaged offline asset, and a permission list containing
`ACCESS_NETWORK_STATE` only — **no `INTERNET` permission**.

---

## 5. Offline test

The final debug APK was installed on an API 35 Pixel 6 emulator with WHPX acceleration.

1. Airplane mode was enabled; `settings get global airplane_mode_on` returned `1`.
2. The app was started via `am start`.
3. The activity reached `topResumedActivity` with no `AndroidRuntime` errors.

The rendered accessibility hierarchy showed, while offline:

```
Connection        Offline
Offline resources Ready · 7 helplines
GPS signal        Available
Summary           Offline safety pack ready
Safe Route, Speed Alert, Road Alerts, People Alert, Voice Help, My Safety
Home, Map, Reports, Profile
```

Interaction checks on the same run:
- Quick-access tap → Snackbar: “Safe Route is planned for a later module.”
- SOS tap → dialog: “SOS is not active yet … No alert has been sent and no emergency
  service has been contacted.” No call or message was placed.
- Map tab → labelled placeholder; system Back → Home.
- `logcat -s AndroidRuntime:E` was empty after the pass.

The offline pack status is not hard-coded: it is produced by parsing and validating the
packaged JSON, which contains seven public Indian helplines.

---

## 6. Dependencies

| Dependency | Version | Purpose | Licence |
| --- | --- | --- | --- |
| AppCompat | 1.7.0 | App UI, `AppCompatActivity` | Apache 2.0 |
| AndroidX Core | 1.15.0 | Insets, `ViewCompat`, compat helpers | Apache 2.0 |
| Fragment | 1.8.5 | Destination shell | Apache 2.0 |
| Lifecycle LiveData | 2.8.7 | Observable connectivity/GPS state | Apache 2.0 |
| RecyclerView | 1.3.2 | Quick-access grid | Apache 2.0 |
| ConstraintLayout | 2.2.0 | Available for future layouts | Apache 2.0 |
| Material Components | 1.12.0 | Material 3 theme, cards, buttons, nav, dialog | Apache 2.0 |
| JUnit | 4.13.2 | JVM tests | EPL 1.0 |
| Android Gradle Plugin | 8.7.3 | Build tooling | Apache 2.0 |
| Gradle | 8.9 | Build system | Apache 2.0 |

No analytics, ads, map SDK, AI SDK, Firebase or networking library is included.

---

## 7. Originality

- All application code was written for this project; no template, tutorial or
  open-source app was copied.
- All icons are original vector paths authored for ROADGUARD 360. No Material icon font
  or third-party icon set is bundled.
- The hedgehog/road-inspired visual language is expressed through the supplied palette
  and original shapes, not borrowed artwork.
- The offline helpline list is factual public information, not third-party content, and
  the asset tells users to verify numbers locally.
- Standard Android framework patterns (View Binding, LiveData, RecyclerView, Material
  components) are used as intended; using a public library is not plagiarism.
- Similarity risk is limited to conventional layout patterns (bottom navigation, status
  cards, grids), which are generic. No unique third-party screen, copy or asset was
  reproduced.

---

## 8. Known issues and limitations

1. **No physical-device test.** Verification used an API 35 emulator with software
   rendering; OEM skins, real GPS behaviour and low-memory devices were not exercised.
2. **No instrumentation/UI tests.** The interaction pass was manual via ADB and the
   accessibility tree, not an automated Espresso suite.
3. **Tablet layout not visually verified.** The `sw600dp` three-column resource compiles
   but was not screenshotted.
4. **Light theme only.** Dark mode is deferred; the app forces `MODE_NIGHT_NO` for
   outdoor readability.
5. **First cold launch on the emulator is slow** (about 13 s to first frame while the
   ART profile installed) under software rendering. Later launches were immediate; this
   is an emulator artefact, not an observed app defect.
6. **Helpline pack is informational.** It is bundled, dated and asks users to verify
   numbers; it is not a live emergency directory and does not place calls.
7. **Placeholder features are inert.** This is intentional and clearly labelled; no
   fake map, fake GPS trace or fake report data exists.
8. **Connectivity label depends on system validation.** On captive portals the app may
   show Offline even though a Wi-Fi link exists — the intended, conservative behaviour.

---

## 9. Recommended next steps (Module 02)

1. Add a Room database (`database/`) for hazards, saved routes and cached alerts, with
   DAO/repository boundaries matching the existing background-executor pattern.
2. Build the offline map destination: tile strategy, explicit location permission flow,
   and a visible “no GPS” state instead of silent failure.
3. Introduce a foreground location service only when live speed/route features need it,
   with a clear notification and battery rationale.
4. Add Espresso instrumentation tests for offline launch, tab switching, back handling
   and the SOS dialog; add screenshot tests for phone and tablet.
5. Add a Hindi localisation pass and a proper dark theme once content is stable.
6. Replace the informational helpline pack with a versioned, verified resource pipeline
   before any calling feature is added.

---

## 10. Module 03 implementation report

### Files and architecture

Module 03 was added inside the existing project; Modules 01 and 02 were not
rewritten. New production files are services/SpeedMonitor.java,
models/SpeedLimitPreference.java, ui/speed/SpeedAlertActivity.java,
es/layout/activity_speed_alert.xml and es/drawable/ic_arrow_back.xml.
JVM tests were added for limit sanitising and monitor state helpers.

Speed Alert is a foreground activity. SpeedMonitor owns the LocationManager
listener and publishes immutable Reading objects through LiveData. The
activity owns the permission request, threshold preference, warning cooldown
state, TTS lifecycle and rendering. Nothing is placed in a background service
and no location history is written to Room or a file.

### Functionality delivered

- Real GPS speed from Location.getSpeed() converted from m/s to km/h.
- No network location, internet speed service or map SDK.
- Freshness, accuracy, plausibility and jump checks; no fabricated or forced-zero
  speed when a reading is missing or weak.
- Statuses for idle, permission needed, location off, GPS unavailable, waiting,
  weak, safe and over limit; GPS signal and last-fix time are displayed.
- Preset and custom warning limits persisted locally; thresholds are explicitly
  personal warnings, not legal limits.
- Visual and offline TTS warnings with a 12-second cooldown and reset below the
  limit.
- Runtime permission requested only after the user presses Start monitoring;
  granted, denied, permanently denied and location-off cases are handled.
- Listener and TTS released on Stop, leaving the screen and activity destruction.

### Build and test results actually run

- 	estDebugUnitTest assembleDebug lintDebug --no-daemon: **BUILD SUCCESSFUL**.
- ssembleRelease --no-daemon: **BUILD SUCCESSFUL**.
- Unit tests: 20 tests across 5 suites, 0 failures, 0 errors.
- Lint: 0 errors, 26 advisory warnings.
- Instrumentation sources compiled with
  :app:compileDebugAndroidTestJavaWithJavac; the connected suite was not run.
- apt dump permissions: ACCESS_NETWORK_STATE, ACCESS_FINE_LOCATION,
  ACCESS_COARSE_LOCATION and the AndroidX dynamic-receiver permission. No
  INTERNET permission.
- apt dump badging: versionCode 3, versionName 1.2.0-module03, minSdk 24,
  targetSdk 35.

### Device/emulator check actually run

On a booted API 35 Google APIs x86_64 emulator, the Module 03 APK was installed
and launched. The Home Speed Alert card opened the new screen. The initial UI
showed --, Not monitoring, 50 km/h and the GPS/offline explanation. Pressing
Start invoked the Android runtime location dialog; after choosing Precise and
While using the app, the screen moved through Waiting for GPS to a real GPS
fix showing   km/h, Safe, Good and a last-update time. Back returned to
Home. Filtered AndroidRuntime logcat was empty. No mock-location injection was
used and no over-limit drive was simulated.

### Originality and similarity review

All Module 03 Java, XML, strings and the back-arrow vector were authored for this
project. The module uses documented public Android APIs (LocationManager,
TextToSpeech, Activity Result and Material Components) and does not copy a
tutorial project, template, third-party speedometer UI or icon pack. Similarity
is limited to conventional Android patterns: a toolbar, cards, chips and a start
button. No AI/ML model, crash detection, community feed, cloud sync, fake data
or actual SOS delivery was introduced.

### Known limitations

- No physical-device test or moving over-limit drive was performed.
- TTS init and warning paths were exercised in code/UI but voice audibility was
  not acoustically verified.
- GPS accuracy indoors or in cities can be poor; the UI intentionally hides
  speed in those cases rather than guessing.
- The threshold remains a personal warning and is not legal advice.

---
## Summary

Module 01 delivers a complete, honest foundation: it builds in debug and release, its
unit tests and lint pass, and it launches and operates with airplane mode enabled,
showing live connectivity, GPS and offline-pack status from real device and asset state.
Every unimplemented feature is explicitly labelled, and no network, location, emergency
or fabricated data path exists yet.
