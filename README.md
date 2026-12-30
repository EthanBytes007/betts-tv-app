# Betts.TV for Android TV

The Betts.TV app for onn, Google TV, Shield and Fire TV boxes. It is [Jellyfin for Android TV](https://github.com/jellyfin/jellyfin-androidtv) 0.20.3 with the Betts.TV look, and it installs beside the official app. It is not made or supported by the Jellyfin project.

The look isn't in here. It comes from the [betts-tv-theme](https://github.com/EthanBytes007/betts-tv-theme/tree/main/tv) repository: holidays, dates, greetings, logos, colors, pictures and animated scenes. TVs pick up changes by themselves. The app only keeps a copy for its first start and for when GitHub can't be reached.

The star at the top of the sign-in screen steps through the looks.

## Install

On the TV, open **Downloader** and enter `raw.githubusercontent.com/EthanBytes007/betts-tv-app/apk/betts-tv.apk` or  `download.betts.tv`. It is always the newest version.

## Publish a version

Open [**Actions > Betts.TV**](https://github.com/EthanBytes007/betts-tv-app/actions/workflows/betts-tv.yaml), choose **Run workflow**, and fill in the version (such as `1.0.1`) and what's new. The version has to be higher than the last one.

Write what's new under headings, with a line for each change that starts with `•`. TVs show it that way:

```
New
• Search by voice

Fixed
• A crash while choosing a profile
```

GitHub tests it, builds it, publishes it and updates the download link above. Each TV offers it the next time the app is opened, or from **Settings > About > Check for updates**.

### Try it as a beta first

An administrator can turn on **Settings > About > Beta updates** on a TV. That TV then gets betas of the app and the looks from the theme repository's `beta` branch. Other TVs are never offered a beta.

1. Push the change to the `beta` branch and run the same workflow there with a version such as `1.2.0-beta.1`, named after the version it will become.
2. When it's good, merge `beta` into `main` and publish `1.2.0` from there. TVs on the beta move to it like everyone else.

Turning beta updates off offers the normal version again. Android only installs upwards by build number, not by name, so each beta is published together with the normal version under a higher number. The workflow does this and counts the numbers itself. A TV that went back joins again from the next beta.

A fix published for everyone while a beta is out has to go into the next beta too.

Android only accepts an update signed with the same key as the installed app. The key is in two repository secrets, `KEYSTORE_BASE64` and `KEYSTORE_PASSWORD`. [`tools/make-signing-key.ps1`](tools/make-signing-key.ps1) makes one on Windows. **Keep a backup of the key and its password.** Without them, every TV has to uninstall the app to get a new version.

## Where things are

- `app/src/main/java/org/jellyfin/androidtv/betts`: reads and draws the look, the home banner and the updater
- `app/src/main/assets/look`: the copy of the look that comes with the app

## License

GPL-2.0, the same as Jellyfin for Android TV. Anyone you give the app to is entitled to this source code.
