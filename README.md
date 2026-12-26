# Betts.TV for Android TV

The Betts.TV app for onn, Google TV, Shield and Fire TV boxes. It is [Jellyfin for Android TV](https://github.com/jellyfin/jellyfin-androidtv) 0.20.3 with the Betts.TV look, and it installs beside the official app. It is not made or supported by the Jellyfin project.

| Look | Dates |
|---|---|
| New Year's | Dec 31 to Jan 1 |
| Christmas | Dec 1 to Dec 30 |
| Movie theatre | The rest of the year |

The star at the top of the sign-in screen steps through the looks.

## Install

On the TV, open **Downloader** and enter `github.com/EthanBytes007/betts-tv-app/releases/latest/download/betts-tv.apk`.

## Publish a version

Push a tag such as `v1.0.0`. GitHub tests it, builds it and publishes the APK.

Releases need a permanent signing key, or updates won't install over older versions. Make one once, back it up, and never commit it:

```
keytool -genkeypair -keystore betts.jks -alias betts -keyalg RSA -keysize 4096 -validity 10000
```

Add these under **Settings > Secrets and variables > Actions**: `KEYSTORE_BASE64` (the file, base64 encoded), `KEYSTORE_PASSWORD`, `SIGNING_KEY_ALIAS` and `SIGNING_KEY_PASSWORD`.

## Where things are

- `app/src/main/java/org/jellyfin/androidtv/betts`: season dates, scenes and fireworks
- `app/src/main/res/drawable-nodpi/betts_*`: artwork, made from the betts-tv-theme repository
- `app/src/main/res/values/theme_betts.xml` and `ui/base/colorScheme.kt`: colors

## License

GPL-2.0, the same as Jellyfin for Android TV. Anyone you give the app to is entitled to this source code.
