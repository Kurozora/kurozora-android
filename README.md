<p></p>

<p align="center"><img src=".github/Assets/Kurozora.png" width="200px"></p>

<p align="center">
    <sup><em>Your one-stop shop for everything anime on Android!</em></sup>
</p>

# Kurozora

[![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF?style=flat&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Android Platform](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat&logo=android&logoColor=black)](https://developer.android.com)
[![Discord](https://img.shields.io/discord/449250093623934977?style=flat&label=Discord&logo=discord&logoColor=white&color=5865F2)](https://discord.gg/f3QFzGqsah)
[![License](https://img.shields.io/badge/License-GPLv3-blue.svg?style=flat)](LICENSE)

[Kurozora](https://kurozora.app) is your one-stop shop for everything anime!
The native Kurozora Android client gives you full access to Kurozora's catalog of anime, manga, games, episodes, songs, characters, people, studios, social feed, Re:CAP, and personal tracking library. It is designed to be:

* **🏃🏻‍♂️ Native & Adaptive:** Built with Kotlin 2.2, Jetpack Compose, Material 3, and [KurozoraKit](https://github.com/Kurozora/kurozorakit-android) `2.0.0` with responsive layouts for phones, tablets, and large screens.
* **🎨 Chameleon:** Includes built-in themes, live Theme Store support, an interactive Custom Theme Studio, 78 official app icons, and per-account settings isolation.
* **🌍 Multilingual & Offline-First:** Supports 7 languages (including RTL Arabic), on-device ML Kit translation, offline snapshot caching with automatic sync queuing, episode broadcast reminders, and a Jetpack Glance home-screen schedule widget.
* **💕 Powered by Kurozora API v1:** Directly integrated with [Kurozora Web & API](https://github.com/kurozora/kurozora-web) via `app.kurozora:kurozorakit:2.0.0`.

# Requirements

* Android 8.0 (API 26) or higher
* JDK 17+ and Android Studio Ladybug / Meerkat or newer for development

# Tools & Tech Stack

* **Jetpack Compose & Material 3** — 100% declarative native Android UI
* **KurozoraKit (`app.kurozora:kurozorakit:2.0.0`)** — Official Kotlin SDK for Kurozora API v1
* **Koin** — Lightweight dependency injection
* **Coil 3** — Async image & animated GIF loading
* **WorkManager & Jetpack Glance** — Background episode notifications and home-screen widget
* **ML Kit** — On-device language identification and translation

# Getting Started

1. Clone the repository and open it in Android Studio.
2. *(Optional)* Copy [`local.properties.example`](local.properties.example) keys into your `local.properties` to connect to the live Kurozora API v1:
   ```properties
   KUROZORA_API_KEY=your_kurozora_api_key_here
   KUROZORA_USE_MOCK=false
   ```
   When `KUROZORA_API_KEY` is omitted, debug builds automatically run against KurozoraKit's built-in stateful offline Mock Mode.

### Build & Test

* **macOS / Linux**
  ```shell
  ./gradlew :app:testDebugUnitTest
  ./gradlew :app:assembleDebug
  ```
* **Windows**
  ```shell
  .\gradlew.bat :app:testDebugUnitTest
  .\gradlew.bat :app:assembleDebug
  ```

# Contributing

Issues and pull requests are welcome on [GitHub](https://github.com/Kurozora/kurozora-android/issues). Please follow our [Code of Conduct](CODE_OF_CONDUCT.md).

# Security

Read our [Security Policy](SECURITY.md) to learn about reporting security issues.

# Getting in Touch

If you have any questions or just want to say hi, join the Kurozora [Discord](https://discord.gg/f3QFzGqsah) and drop a message on the `#development` channel.

# More by Kurozora

- [Kurozora Discord Bot](https://github.com/Kurozora/kurozora-discord-bot) — A versatile Discord bot with access to Kurozora services
- [Kurozora iOS App](https://github.com/Kurozora/kurozora-app) — iOS/iPadOS/macOS client app
- [KurozoraKit (Swift)](https://github.com/Kurozora/KurozoraKit) — Framework for interacting with the Kurozora API on Apple platforms
- [KurozoraKit (Kotlin)](https://github.com/Kurozora/kurozorakit-android) — Framework for interacting with the Kurozora API on Android & JVM
- [Kurozora Linux App](https://github.com/Kurozora/kurozora-linux) — Linux client app
- [Kurozora Web](https://github.com/Kurozora/kurozora-web) — Home to the Kurozora website and API
- [Kurozora Web Extension](https://github.com/Kurozora/kurozora-extension) — Anime, Manga and Game search engine for Firefox and Chrome

# License

Kurozora Android is an Open Source project covered by
the [GNU General Public License v3.0](LICENSE).
