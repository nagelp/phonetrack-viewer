# PhoneTrack Viewer

A simple Android app for browsing your location history from the
[Nextcloud PhoneTrack](https://github.com/julien-nc/phonetrack) app. Pick a
date range and see where you were on a detailed OpenStreetMap-based map.

PhoneTrack Viewer only *reads* your data. Logging stays with a logger app such
as [PhoneTrack for Android](https://gitlab.com/eneiluj/phonetrack-android),
GPSLogger, OwnTracks or Colota.

**Status:** early development, but quite useful already.

## Features

- **Days and ranges:** today, yesterday, any day or range, or a random day with a trip.
- **All your devices on one map,** each in its PhoneTrack colour. If you changed phones
  during a trip, you still see the whole trip.
- **Stops** are marked and show how long you stayed.
- **Replay:** a dot runs along your track in a few seconds, faster where you were faster,
  with a clock at the longer stops.
- **Last known position** of your current phone.
- Light and dark map, Material You colours.

## Privacy

- No ads, no tracking, no Google services, and no location permission.
- You log in with Nextcloud's own login page in the browser. The app never sees your
  password; it gets an app password, which you can revoke in Nextcloud at any time.
- Your positions go from your server to the app and nowhere else. But the map is loaded
  from [OpenFreeMap](https://openfreemap.org), so that server can see which areas of the map
  you look at.

## Requirements

- A Nextcloud server with the PhoneTrack app, reachable over HTTPS with a certificate
  that Android trusts. Tested with PhoneTrack 1.8.1 on Nextcloud 35.
- Android 8.0 or newer.

This is an independent project, not an official part of PhoneTrack or Nextcloud. PhoneTrack
has no official interface for apps like this one, so a new PhoneTrack version may break it
until the app is updated.

## Building

Needs JDK 21 and the Android SDK (command-line tools are enough). Point Gradle at the
SDK with `ANDROID_HOME` or a `local.properties` file containing `sdk.dir=/path/to/sdk`.

```sh
./gradlew :androidApp:assembleDebug          # APK in androidApp/build/outputs/apk/debug/
./gradlew :androidApp:installDebug           # build and install on the connected phone
./gradlew :shared:testAndroidHostTest        # unit tests
./gradlew :androidApp:assembleRelease        # release APK, see below
```

The release APK is only signed if there is a `keystore.properties` file in this directory:

```properties
storeFile=/path/to/key.jks
storePassword=...
keyAlias=...
keyPassword=...
```

## License

MIT. See [LICENSE](LICENSE).

The pin in the app icon is from the icon of [PhoneTrack](https://github.com/julien-nc/phonetrack),
changed; some icons inside the app are Google's Material Icons. Both are licensed under the
[Apache License 2.0](LICENSES/Apache-2.0.txt).

Map data © [OpenStreetMap](https://www.openstreetmap.org/copyright) contributors.
