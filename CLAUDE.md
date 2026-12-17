# PhoneTrack Viewer: project notes

An Android app (iOS maybe later) for browsing the location history stored by the
Nextcloud PhoneTrack server app. Read-only: logging stays with separate logger apps.

## Goals and constraints (decided 2026-12-17)

- **Simple and elegant.** The owner is new to Android development and wants to
  understand all of the source code. Prefer few dependencies and small, plain code
  over clever abstractions. Explain non-obvious Android concepts in comments or
  commit messages.
- **Smooth.** No stutter when panning, zooming or changing filters. No network or
  parsing work on the main thread.
- **Look:** Material Design 3 (Material You, dynamic colour) following current Android
  guidelines.
- **License:** MIT. Every dependency must be MIT-compatible and FOSS.
- **Distribution:** F-Droid first, maybe Play Store later. So no Google Play Services,
  Firebase, Google Maps or proprietary analytics or crash reporting.
- **No location permission.** The app only displays server data.
- **Easy setup:** server URL, then Nextcloud Login Flow v2 in the browser.

## Stack

- Kotlin + Jetpack Compose + Material 3.
- Kotlin Multiplatform project layout with only the Android target for now, so an
  iOS target (Compose Multiplatform) can be added later without a rewrite.
- Map: MapLibre Native through `maplibre-compose`. Vector tiles from OpenFreeMap
  (no key, OSM data). The style URL is configurable. MapLibre shows the OSM
  attribution, which must stay visible.
- HTTP: Ktor client + kotlinx.serialization.
- Local cache of points (SQLite, e.g. SQLDelight or Room KMP): first sync loads
  everything, then only new points. Planned storage format: **one compressed
  block per device and day**, not one row per point. Inside a block: points
  delta-encoded against the previous point, zigzag varints, then deflate.
  - lat/lon as integers in 1e-6 degrees (about 0.1 m).
  - Speed in 0.1 m/s; accuracy, altitude and battery rounded to integers.

  Measured on 277k real points (2026): 65 MB JSON, 9.2 MB gzip JSON, 1.6 MB in
  this format with all fields, 0.9 MB with time and position only. About 10 MB
  for six years, and loading a day means reading one small block.
- Repository: GitHub `nagelp/phonetrack-viewer` (private for now), **SHA-256
  object format** on purpose. Check that tools such as F-Droid's build server
  support it before relying on them.
- Development: VS Code + Gradle command line on the owner's PC "vision". Install
  on the phone with `adb` (Wi-Fi debugging). Android Studio is optional.

## Project layout (since 2026-12-17)

- `shared/`: Kotlin Multiplatform module, Android target only. `commonMain` holds the
  server client (`api/`), `AppViewModel` (all app state, one ViewModel) and the Compose UI
  (`ui/`). `androidMain` holds the `actual`s: SharedPreferences account store, OkHttp
  engine, dynamic colour, back handler, date formatting.
- `androidApp/`: `MainActivity`, manifest, resources. AGP 9 built-in Kotlin.
- Versions in `gradle/libs.versions.toml`. compileSdk 37.2 (Compose 1.13 needs ≥ 37.1),
  minSdk 26, JDK 21. maplibre-compose 0.22 uses the new `rememberMapState(baseStyle) {
  layers }` API; check its sources before relying on older examples.
- Android 17 (API 37) blocks connections to LAN addresses unless the user grants
  `ACCESS_LOCAL_NETWORK` (runtime permission; without it connections just time out). The
  owner's server resolves to a LAN address at home, so the login screen asks for it when
  the server is local (`AndroidLocalNetwork`).
- The map overlay (scale bar, attribution, logo) is our own `MapControls` in `DayScreen.kt`,
  built from maplibre-compose's public parts. The OSM attribution must stay visible.
- Toolchain on "vision": JDK 21 from portage (`dev-java/openjdk-bin:21`), Android SDK in
  `~/Android/Sdk`. Use the SDK's `platform-tools/adb`, not the older `/usr/bin/adb`.

## Nextcloud / PhoneTrack API (verified 2026-12-17 against Nextcloud 35, PhoneTrack 1.8.1)

- Always use `<server>/index.php/apps/phonetrack/...`. Some servers have short URLs
  turned off, and then the path without `index.php` returns 404. `index.php`
  works everywhere.
- Auth: HTTP Basic with the login name and an app password from Login Flow v2
  (`POST <server>/index.php/login/v2`, open the returned login URL in the
  browser, poll the endpoint for credentials).
- Every request needs the header `OCS-APIRequest: true`. Without it Nextcloud's
  CSRF check answers **412**.
- `GET /apps/phonetrack/sessions` returns a JSON object keyed by session id. Each
  session has `id`, `name`, `enabled`, `public`, and `devices`: an object keyed by
  device id, each with `id`, `name`, `alias`, `color`, `enabled`. The response
  also contains secret session tokens (`token`, `publicviewtoken`, share tokens):
  never log or display them.
- `GET /apps/phonetrack/session/{sessionId}/device/{deviceId}/points?minTimestamp=&maxTimestamp=&maxPoints=`
  returns an array of points sorted by ascending timestamp, with `id`,
  `deviceid`, `timestamp` (Unix seconds), `lat`, `lon`, `accuracy` (m),
  `altitude`, `speed` (**m/s**), `bearing`, `satellites`, `batterylevel`,
  `useragent`.
  - min/max bounds are exclusive.
  - When the range holds more than `maxPoints`, the server returns the **newest**
    `maxPoints` of them (default 1000). To page, move `maxTimestamp` backwards to
    the oldest timestamp received, and handle equal timestamps.
  - Optional server-side filters: `minAccuracy`/`maxAccuracy`,
    `minSpeed`/`maxSpeed`, `minBatteryLevel`/..., `minSatellites`/...,
    `minAltitude`/..., `minBearing`/....
  - `combine=true` exists (combined device points). Not evaluated yet.
- These endpoints belong to PhoneTrack's own web frontend and are not a documented
  public API, so they may change. Keep all server access in one small, clearly
  separated client and state the supported PhoneTrack versions.
- Measured: one day is about 300 to 1,700 points (75 ms, 80 KB). All of 2026 is
  277k points, 65 MB of JSON (9 MB with gzip), about 6 s. That is why the app keeps
  a local cache.
- Owner's real data for testing: 4 sessions with one device each (phones used
  2021→2026, briefly overlapping at handovers), about 1.7M points in total.

## Not in scope (for now)

- Logging locations: use PhoneTrack Android, GPSLogger, OwnTracks, Colota.
- Editing or deleting points, sessions, sharing, geofences.
