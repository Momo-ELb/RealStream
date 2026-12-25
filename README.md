# RealStream 📺

Android TV app for streaming your Real-Debrid torrents directly on your TV.

[![Build](https://github.com/Momo-ELb/RealStream/actions/workflows/pr-check.yml/badge.svg)](https://github.com/Momo-ELb/RealStream/actions)

## Features

- OAuth2 Device Flow authentication (no keyboard needed on TV)
- Browse your Real-Debrid torrents and downloads
- Stream directly via ExoPlayer (HLS, DASH, MP4, MKV)
- 10-foot UI designed for D-pad navigation
- Resume playback from where you left off
- Multi-track audio and subtitle support
- Interface in 8 languages (fr, en, nl, es, it, tr, ru, ar — RTL for Arabic)

## Tech Stack

- **UI**: Jetpack Compose for TV + Material Design 3
- **Architecture**: Clean Architecture + MVVM (multi-module)
- **Network**: Retrofit 3 + OkHttp 5
- **Player**: Media3 / ExoPlayer
- **DI**: Hilt
- **DB**: Room
- **Auth**: OAuth2 Device Flow → EncryptedSharedPreferences

## Project Structure

```
:app
:core:network        ← Retrofit client, AuthInterceptor
:core:data           ← Repositories, Room, DataStore
:core:domain         ← Use cases, domain models
:feature:auth        ← OAuth2 Device Flow screen
:feature:torrents    ← Home, torrent list, detail
:feature:player      ← ExoPlayer full-screen player
```

## Getting Started

1. Clone the repo
2. Open in Android Studio Ladybug or later
3. For posters and summaries, add your [TMDB](https://www.themoviedb.org/settings/api) API key to `local.properties`: `TMDB_API_KEY=…` (never commit it)
4. Build and run on an Android TV device or emulator (API 24+)
5. On first launch, authenticate with your Real-Debrid account

## Development

See [CONTRIBUTING.md](CONTRIBUTING.md) for branch strategy, commit conventions, and code standards.

Toolchain: AGP 9.5.3, Gradle 9.9.4, Kotlin 2.3.21, JDK 21, compileSdk/targetSdk 36, minSdk 24.

### Checks

| Workflow | What it runs |
|---|---|
| `pr-check.yml` | lint, debug APK |
| `e2e.yml` | end-to-end scenarios on an Android TV 14 emulator with a local fake Real-Debrid (`app/src/androidTest`) |
| `codeql.yml` | CodeQL static security analysis (java-kotlin, security-extended) |
| `sonarqube.yml` | JVM unit tests with coverage (incl. `ResourcesConsistencyTest` for the 8 languages), then SonarQube Community Build on a throwaway server: bugs, vulnerabilities, code smells, duplication, coverage; rules and thresholds in `.github/scripts/sonarqube.py` |
| `security.yml` | gitleaks on the whole git history, OSV check of every shipped dependency, audit of the release APK (`.github/scripts/apk_audit.py`), then its first launch on an Android TV emulator (`.github/scripts/release_smoke.py`) |
| `release.yml` | on tag `v*`: release APK. Needs the `KEYSTORE_B64` / `KEYSTORE_PASSWORD` / `KEY_ALIAS` / `KEY_PASSWORD` and `TMDB_API_KEY` secrets; stops if one is missing, if TMDB refuses its key, or if the APK is not signed with the permanent key |

Each check runs once, on the pull request; a merge back from `main` to `develop` is not checked again. Merge only when green.

Store listing (8 languages, fastlane layout): `store/metadata/<locale>/`. Google Play risk assessment: `store/play-risk.md`.

## API

This app uses the [Real-Debrid API](https://api.real-debrid.com/).
