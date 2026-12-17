# ROADGUARD 360 Browser Workspace

This directory is a static browser workspace that complements the Android app.
It is not a second Android app, does not connect to Android Room, and does not
have a backend or cloud synchronization.

## What works in the browser

- The 12 workspace routes render as a single-page application.
- Hazard reports and emergency contacts can be stored in this browser's
  localStorage and remain after reload.
- Hazard locations are optional. If location is available, the UI shows an
  approximate distance and keeps the location accuracy limitation visible.
- Speed monitoring is opt-in and uses the browser Geolocation API. It rejects
  stale or low-quality readings and stops on route exit, hidden page or page
  close. It has not been verified on a real GPS device.
- SOS is a local preparation/preview flow; cancelling it does not contact anyone.
- Reports display locally saved report data. Reset clears browser-local data.

## Explicit limitations

- No Bluetooth discovery or message relay is implemented in the browser.
- No camera-based people/helmet detection or crash sensor detection is available in the browser. The Android build bundles on-device models; on-device helmet inference has not been verified on a physical device here.
- The browser does not synchronize with the Android app or any service.
- `navigator.onLine` is only a browser network hint, not proof of internet access.
- GPS availability is separate from network connectivity. Browser permission and
  device GPS behavior depend on the browser and operating system.
- This is a local workspace demonstration, not an emergency service.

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
file server; GPS generally requires a secure context such as HTTPS or localhost.

## Verification

The latest production build succeeded. Browser checks against the built site
covered all 12 routes, local report/contact persistence across reloads, SOS
preview cancellation, clearing activity after reset, and responsive layout widths
at 1440, 768 and 375 pixels. No page or console errors were reported in those
checks. Browser GPS permission control was unavailable in the test harness, so
live GPS and hardware behavior were not verified.

Browser state is stored under `roadguard360.webapp.v3`, with migration support
from `roadguard360.webdemo.v2`. Clearing site data removes those browser-local
records.
