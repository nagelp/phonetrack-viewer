# PhoneTrack Viewer

A small, fast Android app for browsing your location history from the
[Nextcloud PhoneTrack](https://github.com/julien-nc/phonetrack) app. Pick a
date range and see where you were on a detailed OpenStreetMap-based map.

PhoneTrack Viewer only *reads* your data. Logging stays with a logger app such
as [PhoneTrack for Android](https://gitlab.com/eneiluj/phonetrack-android),
GPSLogger, OwnTracks or Colota.

**Status:** early development, not usable yet.

## Planned features

- Sign in with Nextcloud's standard app login (Login Flow v2): enter your
  server address and log in in the browser. The app never sees your password.
- Date range filter with quick choices (today, yesterday, last 7 days, custom).
- All of your devices merged into one timeline, with an optional device filter.
- Smooth vector map (MapLibre) using free OpenStreetMap data.
- Local cache, so browsing your history is fast and works offline.
- No location permission, no tracking, no Google services.

## Requirements

- A Nextcloud server with the PhoneTrack app (tested with PhoneTrack 1.8.1).
- Android 8.0 or newer.

## License

MIT. See [LICENSE](LICENSE).

Map data © [OpenStreetMap](https://www.openstreetmap.org/copyright) contributors.
