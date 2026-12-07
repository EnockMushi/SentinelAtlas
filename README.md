# Sentinel Atlas

**A native Android observation console for the whole planet.**
Built by **Enock Mushi** with Kotlin, Jetpack Compose, and MapLibre Native.

Sentinel Atlas is a ground-up mobile rewrite of the open-source *God's Eye View*
idea: a single globe that fuses live aircraft, satellites, earthquakes, weather
radar, ships, and street cameras into one instrument panel. It does **not** use a
WebView, CesiumJS, or a cross-platform runtime — the globe, HUD, and AR sky finder
are native Android.

> **Ethics:** Sentinel Atlas is for observing public systems, not people. It has
> no named-person search, no facial recognition, no individual tracking, and no
> camera-image analysis. Every feed is a public broadcast or open dataset.

---

## Features

### Air & orbit core
- **Live aircraft** from the adsb.lol community ADS-B network, queried around the
  current map view with zoom-aware radii.
- **Flight search** by callsign, registration, or ICAO hex (matches loaded traffic
  and performs a live lookup), then centers/selects the aircraft.
- **Satellite tracking** from CelesTrak TLEs with a vendored, patched SGP4
  propagator (including a corrected geodetic conversion).
- **Orbit groups**: space stations, weather, GPS, science, and more.
- **Ground-track ribbon** for the selected satellite.
- **Selection cards** with altitude, speed, heading, squawk, vertical rate, pass
  geometry, and distance from the observer.
- **Follow mode** that keeps a moving target centred.

### Planetary events
- **Earthquakes** (USGS M2.5+, past 24 hours) sized and coloured by magnitude.
- **Weather radar loop** from RainViewer's global mosaic, animated frame by frame.
- **Day/night independent** rendering — the app works wherever the device is.

### Ships & cameras
- **Live AIS ships** through AISStream.io (bring your own free API key; the key
  stays on the device).
- **Transport for London JamCams** shown on the map, with auto-refreshing public
  snapshots and an "open clip" action when a clip URL is available (not a
  continuous CCTV stream).

### Mobile extras
- **Sky Finder AR**: CameraX preview plus a sensor-fused overlay that projects
  satellites and nearby aircraft onto the real sky. The camera is a backdrop
  only — frames are never stored, analysed, or uploaded.
- **ISS pass alerts** via WorkManager, with a notification when the station will
  clear 25° elevation.
- **Offline resilience**: every feed keeps its last good payload on disk and is
  marked `cached` in the HUD when the network is unavailable.
- **Globe controls**: reset, zoom, auto-rotate, observer recentre, target follow.
- **Place + flight search**: place/coordinate search via OpenStreetMap Nominatim,
  plus aircraft search by callsign/registration/ICAO hex.
- **Directions**: open route navigation to a selected public target (place,
  aircraft, satellite ground point, ship, camera, or quake).

---

## Screens at a glance

| Area | What it does |
| --- | --- |
| Globe | MapLibre raster style with Esri imagery, AWS terrain tiles, hillshade, graticule, and atmosphere |
| Top bar | UTC clock, observer label, live/partial status, search, layers, settings |
| Stats rail | Counts for air, orbit, quakes, sea, cameras, radar frames |
| Bottom console | Layer pills, Sky Finder, refresh, selection detail card |
| Sheets | Observation layers, console settings, place search |

---

## Build

Requirements:
- Windows, macOS, or Linux
- JDK 17
- Android SDK with **compileSdk 37** (Android Studio current can install it)
- A device or emulator running **Android 8.0 (API 26)** or newer

```bash
# Debug build
./gradlew :app:assembleDebug

# Release build (signed with the local debug key for sideloading)
./gradlew :app:assembleRelease
```

On Windows:

```bat
gradlew.bat :app:assembleDebug
gradlew.bat :app:assembleRelease
```

Outputs:
- `app/build/outputs/apk/debug/app-debug.apk`
- `app/build/outputs/apk/release/app-release.apk`
- ready-to-sideload copies in [`dist/`](dist/)

> The release APK is intentionally signed with the debug key so it can be
> installed locally. Generate a private keystore before publishing anywhere.

### Install

```bash
adb install -r dist/SentinelAtlas-1.0.2-release.apk
```

Or copy the APK to the phone and open it (allow installs from unknown sources).

---

## Data sources & attribution

| Feed | Source | Notes |
| --- | --- | --- |
| Aircraft | [adsb.lol](https://adsb.lol) | Community ADS-B, no key |
| Satellites | [CelesTrak](https://celestrak.org) | TLEs, no key |
| Earthquakes | [USGS](https://earthquake.usgs.gov) | GeoJSON, no key |
| Radar | [RainViewer](https://www.rainviewer.com) | Public mosaic, no key |
| Ships | [AISStream.io](https://aisstream.io) | Free API key required |
| Cameras | [TfL JamCams](https://www.tfl.gov.uk) | Public JPEG snapshots |
| Search | [OpenStreetMap Nominatim](https://nominatim.org) | Place names only |
| Imagery | Esri World Imagery / Esri Reference | Raster tiles |
| Elevation | Mapzen / AWS Terrain Tiles | Terrarium DEM |
| SGP4 | neosensory/tle-prediction-engine | Apache-2.0, patched and vendored |

See [`ATTRIBUTION.md`](ATTRIBUTION.md) for full notices.

---

## Project layout

```
app/src/main/java/com/sentinelatlas/app/
├── core/        # networking, disk cache, geodesy, prefs, sky bridge
├── data/        # repositories + satellite tracker
├── map/         # style JSON + MapLibre layer controller
├── ui/          # Compose console, theme, map host, view model
├── ar/          # CameraX sky finder activity
├── alerts/      # notification channel + ISS pass worker
├── MainActivity.kt
└── SentinelAtlasApp.kt
app/src/main/java/com/neosensory/tlepredictionengine/   # vendored SGP4 (Apache-2.0)
```

---

## Known limitations

- The `2026.11.2-globe` MapLibre build renders a globe where supported and falls
  back to Mercator otherwise.
- AISStream requires a free user key; ships stay off until one is entered.
- TfL cameras are London-only public snapshots/clips (not continuous live CCTV).
  Camera coverage is expanded by adding public sources to `CamerasRepository`.
- Aircraft visibility depends on ADS-B coverage for the viewed area.
- The release APK uses the debug signing key and is for local sideload/testing.
- AR accuracy depends on the device magnetometer; recalibrate by moving the phone
  in a figure-eight if markers drift.

---

## License & credit

Sentinel Atlas is **MIT licensed**, © 2026 **Enock Mushi**.
It is inspired by *God's Eye View*, MIT © 2026 **Bilawal Sidhu**.
Sentinel Atlas is an independent project with its own name, branding, and
codebase; it is not affiliated with or endorsed by the original project or its
trademark holders.

The vendored SGP4 sources remain under the Apache License 2.0; see
[`THIRD_PARTY_TLE_LICENSE.txt`](THIRD_PARTY_TLE_LICENSE.txt).
