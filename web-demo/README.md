# ROADGUARD 360 Web Application

This directory contains the static ROADGUARD 360 browser application. It runs
independently of Android, stores its records in this browser profile, and has no
backend or cross-device synchronization.

## Browser application features

- A single-screen desktop landing page opens the application dashboard using
  **Get Started**; mobile layouts adapt to smaller viewports.
- One application interface uses a compact sidebar to switch between Dashboard,
  Speed Monitor, Road Hazards, Pedestrian Alert, Helmet Safety, Crash Detection,
  Emergency SOS, Emergency Contacts, Emergency Relay, Reports, Settings and About
  inside the main area. Features do not get separate pages or URLs.
- Emergency contacts and an optional local rider profile (name and vehicle
  note) are stored in this browser and remain after reload or offline reopening.
  The selected saved contact is used for SOS SMS and phone-app links.
- Hazard reports and emergency contacts can be stored in this browser and remain
  after reload.
- Hazard locations are optional. If location is available, the UI shows an
  approximate distance and keeps the location accuracy limitation visible.
- Speed monitoring is opt-in and uses the browser Geolocation API. It rejects
  stale or low-quality readings and stops when you switch away, hide the page or
  close it. It has not been verified on a real GPS device.
- Pedestrian Alert opens a real rear-preferred camera preview after browser
  permission. Helmet Safety opens a real front-preferred camera preview so you
  can check your helmet yourself. The browser shows the live view only and never
  claims to detect people or helmets; detection runs in the Android app.
- Crash Detection can show live `DeviceMotionEvent` readings where the browser
  and device expose them. This is a device check only, not crash detection.
- Settings contains only Language, Notifications and Status pop-ups. The
  searchable language list offers English, తెలుగు, हिन्दी and தமிழ் (matching
  both native names and English names while searching) and translates
  navigation, buttons, messages, alerts and settings; the choice is saved
  locally.
  The page can open a saved contact's SMS or dialer app, or the 112 dialer, but
  only after a separate explicit confirmation. The browser cannot send a message
  or place a call, and cannot confirm that the user completed either action.
- Reports display locally saved report data. Reset clears browser-local data.

## Explicit limitations

- No Bluetooth discovery or message relay is implemented in the browser.
- Camera-based pedestrian/helmet detection and crash detection require the
  Android application. The browser camera preview and motion readings do not run
  detection. The Android helmet model is bundled, but on-device inference has not
  been verified on a physical device.
- The browser does not synchronize with the Android app or any service. The
  About section clearly separates features that work offline from actions that
  need internet, phone apps, or the Android app. After the first online load,
  the service worker caches the app shell so it can reopen offline with locally
  saved profile, contacts, settings and reports intact.
- The Online/Offline chip reflects the browser's network hint. It is not proof of
  internet access, but saved records remain usable when it shows Offline.
- GPS availability is separate from network connectivity. Browser permission and
  device GPS behavior depend on the browser and operating system.
- This application is not an emergency service. In immediate danger, call the
  local emergency number directly.

## Run locally

The project has no runtime npm dependencies. From the project root:

```powershell
npm.cmd --prefix .\web-demo run dev
```

Or build the static bundle:

```powershell
npm.cmd --prefix .\web-demo run build
```

The production files are written to `web-demo/dist`. Serve them using any static
file server; GPS, camera and service workers require a secure context such as
HTTPS or localhost. The manifest and service worker make the site installable as
a PWA. When the browser offers installation, the About panel shows an **Install
this app** button; otherwise its browser menu can add it to the home screen.

## Verification

Run `npm.cmd --prefix .\web-demo run build` to generate the static production
files in `web-demo/dist`. Run `npm.cmd --prefix .\web-demo test` for real-browser
smoke tests (Chrome must be installed at its standard Windows path). Verify
local build output separately from any deployed site: no deployment is performed
by these commands.

Browser state is stored under `roadguard360.webapp.v3`. Legacy browser data is
not imported, so the app never fills empty screens with sample records. Clearing
site data removes those browser-local records.
