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

## Tech Stack

- **UI**: Jetpack Compose for TV + Material Design 3
- **Architecture**: Clean Architecture + MVVM (multi-module)
- **Network**: Retrofit 2 + OkHttp 4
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
3. Build and run on an Android TV device or emulator (API 24+)
4. On first launch, authenticate with your Real-Debrid account

## Development

See [CONTRIBUTING.md](CONTRIBUTING.md) for branch strategy, commit conventions, and code standards.

## API

This app uses the [Real-Debrid API](https://api.real-debrid.com/).
