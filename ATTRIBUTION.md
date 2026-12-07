# Attribution

Sentinel Atlas is an independent native Android application by **Enock Mushi**.
It is inspired by the open-source project **God's Eye View** and gratefully
acknowledges its author and the open data community below.

## Original inspiration

**God's Eye View** — MIT License, © 2026 **Bilawal Sidhu**.
Sentinel Atlas is a from-scratch Kotlin/Compose/MapLibre rewrite. It shares no
code, branding, logo, or trademark with the original. *God's Eye View* is a
trademark of its respective owners; Sentinel Atlas is not affiliated with,
sponsored by, or endorsed by them.

## Vendored code

### SGP4 / TLE prediction engine

- Source: `neosensory/tle-prediction-engine`
- License: **Apache License 2.0**
- Location: `app/src/main/java/com/neosensory/tlepredictionengine/`
- Modifications: UTC handling, a corrected geodetic conversion, an
  `epochMillis` overload, and small API clean-ups. See
  [`THIRD_PARTY_TLE_LICENSE.txt`](THIRD_PARTY_TLE_LICENSE.txt).

## Libraries

| Library | License |
| --- | --- |
| Kotlin, Kotlin Coroutines | Apache-2.0 |
| Jetpack Compose, Material 3, Activity, Lifecycle | Apache-2.0 |
| AndroidX WorkManager | Apache-2.0 |
| AndroidX CameraX | Apache-2.0 |
| MapLibre Native for Android | BSD-2-Clause |
| OkHttp | Apache-2.0 |
| GeoJSON for Java (MapLibre) | Apache-2.0 |

## Data & imagery

| Provider | Data | Terms |
| --- | --- | --- |
| adsb.lol | Community ADS-B aircraft positions | Open community feed |
| CelesTrak | Two-line elements for satellites | Public, no key |
| USGS Earthquake Hazards Program | M2.5+ earthquake GeoJSON | Public domain (US Government) |
| RainViewer | Global weather-radar mosaic | Public API |
| AISStream.io | Live AIS vessel positions | Free account key required |
| Transport for London | JamCams JPEG snapshots | TfL open data terms |
| OpenStreetMap / Nominatim | Place search | ODbL / Nominatim usage policy |
| Esri | World Imagery and Reference tiles | Esri terms; attribution shown in-app |
| Mapzen / AWS Open Data | Terrain-RGB / Terrarium elevation tiles | Open data |

All trademarks remain the property of their respective owners. Sentinel Atlas
does not claim ownership of any third-party data.

## Ethics

Sentinel Atlas deliberately excludes named-person search, facial recognition,
individual tracking, and camera-image analysis. Please keep derivative works to
the same standard: observe public systems, not people.
