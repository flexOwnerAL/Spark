<p align="center">
  <img src="docs/logo.png" width="160" alt="Spark logo">
</p>

<h1 align="center">Spark</h1>

<p align="center">
  Spark by <b>EmyShot</b> — an Android AI agent built around deep customization.
  Material 3 Expressive, no account, no analytics. Bring your own API key.
</p>

<p align="center">
  <a href="https://github.com/flexOwnerAL/Spark/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/flexOwnerAL/Spark?style=flat-square"></a>
  <a href="LICENSE"><img alt="License: GPL v3" src="https://img.shields.io/badge/license-GPLv3-blue?style=flat-square"></a>
  <img alt="Android 10 and up" src="https://img.shields.io/badge/Android-10%2B-3DDC84?style=flat-square&logo=android&logoColor=white">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.4-7F52FF?style=flat-square&logo=kotlin&logoColor=white">
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/Jetpack_Compose-Material_3_Expressive-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white">
</p>

## What it is

Spark started as **MD3 Agent: Customization** — a heavily reworked fork of
MD3 Agent where customization is the whole point. Almost everything about how
the app looks and behaves can be changed, with a live preview of every change:
themes and accent colors (including AMOLED black and your own custom themes),
chat layout, bubbles, header styles, element order, scale and position,
animations and real Material 3 Expressive shape morphing on press.

It talks to the model provider you choose and hands the model 50+ tools: web
search without an API key, weather, files, reminders, screen reading and
control, and more. Every tool has an Off / Ask / Auto switch.

It is only a client. There is no backend, no sign-up and no telemetry. Chats
live in a local database, API keys are encrypted with the Android Keystore,
and the app talks to your provider directly.

## Highlights

- **Customization first**: themes, custom themes, AMOLED, accent colors,
  chat appearance, layout editor (move / scale / shift elements), live
  preview and a floating "before → after" preview of every change.
- **Providers**: OpenAI-compatible, Anthropic and Gemini formats, custom base
  URL and headers, model lists fetched live from your key, several keys per
  provider with rotation.
- **Projects**: chats with shared instructions, files and notes.
- **Prompt presets**: a built-in library, your own presets, search, and
  multiple user repository sources you can add yourself.
- **Plugins**: loadable `.sparkplugin` packages from a file or URL, sandboxed
  with declared permissions.
- **Tools**: 50+ built-in tools, parallel execution with caching, keyless web
  search with fallbacks.
- **Onboarding** with theme choice, animated splash, gesture summon, voice
  input, chat export.

## Build

```bash
./gradlew assembleRelease
```

Requires JDK 17+ and the Android SDK. The release build is signed with the
author's key; build your own with your own keystore.

## License

GPL v3, see [LICENSE](LICENSE). Based on MD3 Agent; see
[THIRD_PARTY.md](THIRD_PARTY.md) for upstream credits.
