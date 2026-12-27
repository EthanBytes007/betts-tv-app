# Betts.TV for Android TV

The Betts.TV app for onn, Google TV, Shield and Fire TV boxes. It is [Jellyfin for Android TV](https://github.com/jellyfin/jellyfin-androidtv) 0.20.3 with the Betts.TV look, and it installs beside the official app. It is not made or supported by the Jellyfin project.

The look isn't in here. It comes from the [betts-tv-theme](https://github.com/EthanBytes007/betts-tv-theme/tree/main/tv) repository: holidays, dates, greetings, logos, colors, pictures and animated scenes. TVs pick up changes by themselves. The app only keeps a copy for its first start and for when GitHub can't be reached.

The star at the top of the sign-in screen steps through the looks.

## Install

On the TV, open **Downloader** and enter `raw.githubusercontent.com/EthanBytes007/betts-tv-app/apk/betts-tv.apk`. It is always the newest version.

## Publish a version

Open [**Actions > Betts.TV**](https://github.com/EthanBytes007/betts-tv-app/actions/workflows/betts-tv.yaml), choose **Run workflow**, and fill in the version (such as `1.0.1`) and what's new. The version has to be higher than the last one.

GitHub tests it, builds it, publishes it and updates the download link above. Each TV offers it the next time the app is opened, or from **Settings > About > Check for updates**.

Android only accepts an update signed with the same key as the installed app. The key is in two repository secrets, `KEYSTORE_BASE64` and `KEYSTORE_PASSWORD`. [`tools/make-signing-key.ps1`](tools/make-signing-key.ps1) makes one on Windows. **Keep a backup of the key and its password.** Without them, every TV has to uninstall the app to get a new version.

## Where things are

- `app/src/main/java/org/jellyfin/androidtv/betts`: reads and draws the look, the home banner and the updater
- `app/src/main/assets/look`: the copy of the look that comes with the app

## License

GPL-2.0, the same as Jellyfin for Android TV. Anyone you give the app to is entitled to this source code.
