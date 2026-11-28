# Dingo IPTV

[![CI](https://github.com/diazrony/DingoIPTV/actions/workflows/ci.yml/badge.svg)](https://github.com/diazrony/DingoIPTV/actions/workflows/ci.yml)
[![License: Apache 2.0](https://img.shields.io/badge/license-Apache%202.0-blue.svg)](LICENSE)
![Platform: Android](https://img.shields.io/badge/platform-Android%207.0%2B-3DDC84.svg)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF.svg)

> [Español](README.md) · English

**Dingo IPTV** is an open-source player for **Android TV and Android phones**. It turns the IPTV account you already have into an organized TV experience: live channels, movies and series, with search across the whole catalog, profiles, favorites and a memory of what you were watching.

Everything runs **on your device**: your credentials, catalog, profiles and history never go through any server of ours. No accounts, no ads, no analytics.

> The app's interface is currently in **Spanish**. Translations are welcome (see [CONTRIBUTING.md](CONTRIBUTING.md)).

## Legal notice

Dingo IPTV is **only a player**. **It does not include, distribute or recommend channels, playlists, providers or any content.** To use it you need the access details (server, username and password) of an IPTV service you are entitled to use.

The project is not affiliated with any IPTV provider or any brand mentioned. Everyone is responsible for making sure that what they play is legal where they live. The maintainers are not liable for how the app is used.

## Features

- **Connect a provider** compatible with the Xtream API (`player_api.php`). The connection is tested before anything is saved, and only HTTPS addresses are accepted.
- **Profiles**: each person in the household gets their own favorites, "Watch later" list and history.
- **Local catalog**: downloaded once (live TV, movies and series) and stored on the device, so browsing is instant even when the provider is slow. Real download progress is shown, with no blocking loading screens.
- **Search across the whole catalog**, in live TV, movies and series at once. Case- and accent-insensitive, with **voice dictation**.
- **Rich detail pages** for movies and series: artwork, rating, year, duration, genres, cast, director and plot.
- **Episodes** with thumbnail, duration, synopsis and a watched-progress bar; the main button suggests "Continue", "Next" or "Play".
- **Favorites**, **Watch later** (with in-app reminders) and **Recently watched**: each series appears once, with its latest episode.
- **Player** built on Media3/ExoPlayer (HLS and files), with plain-language messages when the signal is slow or fails, and it remembers where you stopped.
- **One app for TV and phone**: remote control (D-pad) on TV, touch on phones, portrait or landscape.
- **Privacy**: the provider password is stored encrypted with the Android Keystore (AES-GCM).

## Download

Get the APK from the [latest release](https://github.com/diazrony/DingoIPTV/releases/latest):

**[dingo-iptv.apk](https://github.com/diazrony/DingoIPTV/releases/latest/download/dingo-iptv.apk)** · [all releases](https://github.com/diazrony/DingoIPTV/releases)

Requires Android 7.0 or newer. Open it on your device and allow installing apps from this source when asked, or use `adb install dingo-iptv.apk`. You can verify it with the `dingo-iptv.apk.sha256` checksum and the [certificate fingerprint](docs/RELEASING.md#huella-del-certificado-oficial).

## Project status

**1.0.0** is the first public release and the project is under active development. The app started as a single Java activity and is being migrated to Kotlin + Jetpack Compose ([ADR 0002](docs/adr/0002-migrar-a-kotlin-y-compose.md), in Spanish).

Roadmap:

- [ ] Program guide (EPG) for live channels
- [ ] Multi-screen (up to four channels at once)
- [ ] ±15 s seeking, audio track selection and signal info in the player
- [ ] Testing and tuning on real TVs and tablets
- [ ] Remove the legacy Java code once everything is migrated

## Build

You need:

- **JDK 17** (the project pins the Java 17 toolchain)
- **Android SDK 36** (Android Studio installs it) and internet access to fetch dependencies

```bash
git clone https://github.com/diazrony/DingoIPTV.git
cd DingoIPTV

# Unit tests
./gradlew testDebugUnitTest

# Debug APK → build/outputs/apk/debug/DingoIPTV-debug.apk
./gradlew assembleDebug
```

On Windows use `gradlew.bat`. If your `JAVA_HOME` points to another Java version, set it first, e.g. `JAVA_HOME=/path/to/jdk-17 ./gradlew assembleDebug`. You can also open the folder in Android Studio.

Install on a device or emulator:

```bash
adb install -r build/outputs/apk/debug/DingoIPTV-debug.apk
```

## Usage

1. Open the app and enter the **server** (with `https://` and the port, if any), **username** and **password** your provider gave you.
2. Create your **profile**. The catalog starts downloading in the meantime.
3. Browse **Home**, **Live TV**, **Movies** and **Series**, or use the magnifier to search. The microphone lets you dictate a name.

## Under the hood

Kotlin, Jetpack Compose (with custom components that behave the same with touch and remote control), Room, WorkManager, Paging 3, Coil and Media3. See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for an overview. Domain vocabulary lives in [GLOSSARY.md](GLOSSARY.md) and product principles in [PRODUCT.md](PRODUCT.md) (both in Spanish).

## Contributing

Contributions are welcome! Read [CONTRIBUTING.md](CONTRIBUTING.md) and the [Code of Conduct](CODE_OF_CONDUCT.md). If you find a vulnerability, **do not open a public issue**: follow [SECURITY.md](SECURITY.md).

> **Important:** never paste your real server, username or password into issues, screenshots or logs.

## License

The code is released under the [Apache License 2.0](LICENSE). See also [NOTICE](NOTICE) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

The **"Dingo IPTV" name and logo** (the [`brand/`](brand) folder and the icons in `res/`) are **not** covered by that license: see [brand/LICENSE.md](brand/LICENSE.md). If you make a derivative version, change the name and icons.
