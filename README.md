# RealStream 📺

Android app for streaming your Real-Debrid torrents on your TV, phone or tablet.

[![Build](https://github.com/Momo-ELb/RealStream/actions/workflows/pr-check.yml/badge.svg)](https://github.com/Momo-ELb/RealStream/actions)

## Features

- OAuth2 Device Flow authentication (no keyboard needed on TV; one button on a phone)
- Your Real-Debrid account as a library of movies and shows, with posters and summaries from TMDB
- One page per show, whatever number of torrents it is spread over, with episode names and what you have watched
- Instant search and sort; the last known library stays available offline
- Built-in player (Media3 ExoPlayer): resume, next episode, audio and subtitle tracks; VLC and MX Player also supported
- On TV, everything works with five remote keys, in 10-foot type ([screens, keys and gestures](docs/design/wireframes.md))
- On phones and tablets, touch screens of their own, double tap to skip 10 seconds and picture-in-picture
- Updates itself from the GitHub releases, once you allow it to ([ADR-009](docs/adr/ADR-009-mise-a-jour-integree.md))
- Interface in 8 languages (fr, en, nl, es, it, tr, ru, ar — RTL for Arabic)

## Tech Stack

- **UI**: Jetpack Compose, own TV and touch components in `:core:designsystem`; one APK for every device ([ADR-008](docs/adr/ADR-008-telephones-et-tablettes.md))
- **Architecture**: Clean Architecture + MVVM (multi-module)
- **Network**: Retrofit 3 + OkHttp 5
- **Player**: Media3 / ExoPlayer
- **DI**: Hilt
- **DB**: Room
- **Auth**: OAuth2 Device Flow → EncryptedSharedPreferences

## Project Structure

```
:app
:core:domain         ← Library, use cases, domain models (plain Kotlin)
:core:network        ← Retrofit client, AuthInterceptor
:core:data           ← Repositories, Room, DataStore, Android TV home row
:core:metadata       ← TMDB
:core:designsystem   ← Theme and TV components
:feature:auth        ← First login
:feature:torrents    ← Library, search, details, settings
:feature:player      ← Player
```

## Getting Started

1. Clone the repo
2. Open in Android Studio Ladybug or later
3. For posters and summaries, add your [TMDB](https://www.themoviedb.org/settings/api) API key to `local.properties`: `TMDB_API_KEY=…` (never commit it)
4. Build and run on an Android TV, a phone, a tablet or an emulator (API 24+)
5. On first launch, authenticate with your Real-Debrid account

## Development

See [CONTRIBUTING.md](CONTRIBUTING.md) for branch strategy, commit conventions, and code standards.

Toolchain: AGP 9.5.3, Gradle 9.9.4, Kotlin 2.3.21, JDK 21, compileSdk 37.2, targetSdk 36, minSdk 24.

### Checks

| Workflow | What it runs |
|---|---|
| `pr-check.yml` | lint, debug APK |
| `e2e.yml` | end-to-end scenarios on an Android TV 14 emulator and on a phone's, with a local fake Real-Debrid (`app/src/androidTest`); then the release APK updates itself on Android TV 9 and on a phone (`.github/scripts/self_update.py`) |
| `libraries.yml` | when a Gradle file changes on `main` or `develop`, and twice a week: fills the library cache that every other workflow reads through `.github/actions/gradle`, so that they no longer download everything from Maven Central |
| `codeql.yml` | CodeQL static security analysis (java-kotlin, security-extended) |
| `sonarqube.yml` | JVM unit tests with coverage (incl. `ResourcesConsistencyTest` for the 8 languages), then SonarQube Community Build on a throwaway server: bugs, vulnerabilities, code smells, duplication, coverage; rules and thresholds in `.github/scripts/sonarqube.py` |
| `security.yml` | gitleaks on the whole git history, OSV check of every shipped dependency, audit of the release APK (`.github/scripts/apk_audit.py`), then its first launch on an Android TV emulator and on a phone's (`.github/scripts/release_smoke.py`) |
| `release.yml` | on tag `v*`: release APK. Needs the `KEYSTORE_B64` / `KEYSTORE_PASSWORD` / `KEY_ALIAS` / `KEY_PASSWORD` and `TMDB_API_KEY` secrets; stops if one is missing, if TMDB refuses its key, or if the APK is not signed with the permanent key. Last, it attaches `update.json`, which offers the version to installed apps; the tag must be `v` + `versionName` |

Each check runs once, on the pull request; a merge back from `main` to `develop` is not checked again. Merge only when green.

Store listing (en, es, fr, nl, fastlane layout): `store/metadata/<locale>/`. Google Play risk assessment: `store/play-risk.md`.

## API

This app uses the [Real-Debrid API](https://api.real-debrid.com/).
