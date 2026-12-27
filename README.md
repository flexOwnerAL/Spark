<h1 align="center">
  Spark
</h1>

<p align="center">
  Spark by EmyShot — personal fork of MD3 Agent. Provider API keys are not included in this source; add your own in the app. (Keys exist only in the author's personal APK.) Summon it by gesture, bring your own API key,<br>
  and it reads the screen and operates your phone. Material 3 Expressive, no account, no analytics.
</p>

<p align="center">
  <a href="https://github.com/huecoder/MD3-Agent/releases/latest">Download APK</a> ·
  <a href="#install">Install</a> ·
  <a href="#build">Build</a>
</p>

<p align="center">
  <a href="https://github.com/omEZZka/MD3-Agent/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/omEZZka/MD3-Agent?style=flat-square"></a>
  <a href="LICENSE"><img alt="License: GPL v3" src="https://img.shields.io/badge/license-GPLv3-blue?style=flat-square"></a>
  <img alt="Android 10 and up" src="https://img.shields.io/badge/Android-10%2B-3DDC84?style=flat-square&logo=android&logoColor=white">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.4-7F52FF?style=flat-square&logo=kotlin&logoColor=white">
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/Jetpack_Compose-Material_3_Expressive-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white">
</p>

<p align="center">
  <img src="docs/screenshots/new-chat.png" width="32%" alt="New chat">
  <img src="docs/screenshots/assistant.png" width="32%" alt="Assistant overlay">
  <img src="docs/screenshots/phone-use.png" width="32%" alt="Phone use">
</p>
<p align="center">
  <img src="docs/screenshots/chats.png" width="32%" alt="Chats">
  <img src="docs/screenshots/chat-code.png" width="32%" alt="Code reply">
  <img src="docs/screenshots/diff.png" width="32%" alt="File diff">
</p>

## What it is

MD3 Agent talks to the model provider you choose and hands the model a set of tools. Ask it to check the weather, read a web page, run a Python script, set a reminder, sort a folder or tap through another app, and it does that on your phone. Every tool has an Off, Ask or Auto switch, and the risky ones ask first by default.

It is only a client. There is no backend, no sign-up and no telemetry. Chats live in a local database, API keys are encrypted with the Android Keystore, and the app talks to your provider directly.

Spark is at version 1.0.0-emy21 (based on MD3 Agent 1.0.0), so expect some rough edges. Bug reports are welcome.

### Spark (EmyShot fork)

Author: **EmyShot**. This build is named **Spark** and installs
under its own `applicationId` (`org.emy.agent`), so it sits next to the original
app instead of replacing it; chats and keys from the original are not migrated.

- **Preset providers on first launch**: Agnes, Bynara and PublicAI are seeded
  exactly once and the default model is picked from the live `/models` list, so
  onboarding never asks for a key. Provider API keys are not included in this
  source; add your own in Settings.
- **Projects**: chats can live in a project with its own instructions (project
  system prompt) and attached text files/notes that are mixed into the context
  of every project chat. Projects sit next to folders on the home screen and in
  the drawer; deleting a project keeps its chats.
- **Provider limits**: Settings → Models shows balance/usage per provider where
  the API allows it (OpenRouter key/credits, ElevenLabs subscription,
  best-effort `/usage` on OpenAI-compatible servers), with a refresh button and
  a cache. Where the API does not expose it (Anthropic, Gemini, a normal OpenAI
  key) the card says so honestly instead of inventing numbers.

### Fork changes (omEZZka/MD3-Agent)

- **Jailbreaks** in Settings: a library of open-source prompt presets plus your own presets, with a smart filter by the current model's capabilities and family.
- **Jailbreak this session** in the chat menu: apply a preset to one chat only; the rest keep their normal prompt.
- **System speech recognition**: voice input can use the Google/system recognizer installed on the phone with no API key (or an offline language pack), alongside the existing provider transcription.
- Updates check this fork's GitHub releases; the fork keeps the original `applicationId` and uses its own signing key.

## Features

**Providers and models**
- Three native API formats: OpenAI-compatible (OpenAI, OpenRouter, Ollama, LM Studio, anything that serves `/chat/completions`), Anthropic Messages and Google Gemini.
- Custom base URL and any number of extra headers for every provider.
- Live model list from the provider, cached on the device, with search and filters for vision, reasoning and image output.
- Streaming in all three formats, including tool calls and token usage.
- Reasoning effort per chat, with the model's thinking shown in a collapsible block. Signed thinking blocks from Anthropic, thought signatures from Gemini and `reasoning_details` from OpenAI-format servers are kept and sent back while the model works through tool calls.
- Prompt caching for Claude models and image output for models that can draw.

**Chats**
- Folders, archive, a trash that empties after 30 days, swipe actions you can change, and long-press or drag to select many chats.
- Search across titles and message text, with highlighted snippets that jump to the message.
- After the first reply a chat gets a title, an icon, a color and a shape (41 icons, 12 colors, 16 shapes). Change them any time or turn automatic naming off.
- Replies keep streaming in the background when you leave the app, and the notification has a Stop button.
- Drafts per chat, regenerate, and attachments: images are resized, text files are inlined.
- Markdown with highlighted code, charts and flow diagrams drawn in the chat, quick-reply chips, and source pills with favicons.

**Agents**
- Make as many agents as you like. Each one has a name, a system prompt, an avatar shape and color (28 shapes, 12 colors), its own tool permissions and, if you add a voice provider, its own voice. One agent is the default for new chats and every chat remembers its own.
- Prompts accept placeholders: `{agent_name}`, `{date}`, `{time}`, `{weekday}`, `{timezone}`, `{device}`, `{android}`, `{battery}` and `{locale}`.
- The avatar is a small animated character. It morphs through the agent's shapes while it works, blinks, follows what you type and reacts when poked. A hidden playground lets you throw the shapes around with real physics.

<p align="center">
  <img src="docs/screenshots/chat-chart.png" width="24%" alt="Chart">
  <img src="docs/screenshots/models.png" width="24%" alt="Model picker">
  <img src="docs/screenshots/agents.png" width="24%" alt="Agents">
  <img src="docs/screenshots/editor-tutor.png" width="24%" alt="Agent editor">
</p>

## Features

- **Phone use**: lets models operate your phone with screenshots and pauses for user input, through accessibility, Shizuku, or root.
- **Background screens**: on Android 13+ with Shizuku or root, agents work in apps on their own screen while you keep using the phone.
- **Subagents**: helpers that work in parallel, each with its own context, tools, and screen.
- **Models**: ChatGPT sign-in or API keys for OpenAI, Anthropic, Gemini, and OpenAI-compatible servers.
- **Assistant & voice**: assistant overlay, offline speech recognition, and cloud voice.
- **Agent runtime**: context compaction, tool permissions, lock-screen protection, file diffs with revert, background commands, and retries.
- **Extensions**: MCP servers, Skills, bundled Python, and shell access.

82 built-in tools plus any number of [MCP](https://modelcontextprotocol.io) servers. Each tool is Off, Ask or Auto, globally in Settings and per agent in the agent editor. An Ask tool pauses the reply and shows a card with the arguments: Allow, Deny, or Always allow in this session. A notification asks if the app is in the background.

<details>
<summary>Built-in tools (82)</summary>

| Tool | Description | Default |
|---|---|---|
| `web_search` | Search through DuckDuckGo (default), SearXNG, the Brave API or any JSON search API you describe yourself, with a ready template for Exa | Auto |
| `read_webpage` | Read a page as clean text through Jina Reader (default), directly or a reader of your own | Auto |
| `get_weather` | Current weather and a 1 to 7 day forecast from Open-Meteo | Auto |
| `read_screen` | Text of the app the assistant overlay was opened over | Auto |
| `phone_screen` | The live screen as a numbered list of elements, through the accessibility service | Auto |
| `phone_action` | Tap, type, scroll, swipe, press system keys, open apps | Ask |
| `phone_screenshot` | Capture the screen or a region | Auto |
| `phone_handoff` | Pause phone use for user input | Auto |
| `show_ui` | Quick-reply chips and buttons under an answer | Auto |
| `show_chart` | Line, bar or pie chart drawn in the chat | Auto |
| `show_diagram` | Flow diagram drawn in the chat | Auto |
| `ask_user` | A multiple-choice question that waits for you | Auto |
| `memory_save`, `memory_update`, `memory_delete`, `memory_search` | Manage and search memories | Auto |
| `run_command` | Shell command in the sandbox, Termux, Shizuku or root | Ask |
| `run_python` | Python 3.13 script, standard library only | Ask |
| `list_files`, `read_file` | Browse and read files inside the allowed scope | Auto |
| `write_file` | Write or append text | Ask |
| `send_files` | Show phone files and images in the chat | Auto |
| `set_reminder`, `list_reminders`, `cancel_reminder` | Reminders that notify you and open the chat | Auto |
| `set_alarm`, `set_timer` | Alarm or timer in the system clock app, needs MD3 Agent on screen | Auto |
| `list_chats`, `read_chat`, `search_messages` | Look through your other chats | Auto |
| `export_chat` | Save a chat as a Markdown file | Ask |
| `calculate` | Exact arithmetic: expressions, percents, powers, functions | Auto |
| `convert_units` | Length, mass, temperature, speed, data and more | Auto |
| `convert_currency` | Live exchange rates from open.er-api.com | Auto |
| `translate_text` | Machine translation via MyMemory (text is sent there) | Ask |
| `summarize` | Key sentences from a text or this chat, on the phone | Auto |
| `text_stats` | Words, characters, sentences, reading time | Auto |
| `encode_decode` | Base64, hex, URL, ROT13, Morse | Auto |
| `hash_text` | SHA-256 and other digests | Auto |
| `generate_password` | Strong passwords, PINs, codes, UUIDs | Auto |
| `date_time` | Time zones, date differences, adding durations | Auto |
| `make_qr_code` | QR picture for a link or text (content is sent to the QR service) | Ask |
| `save_note`, `read_notes`, `delete_note` | Notes as Markdown files in the workspace | Ask / Auto / Ask |
| `schedule_task`, `list_scheduled_tasks`, `cancel_scheduled_task` | Scheduled agent tasks | Ask / Auto / Ask |
| `generate_image` | Generate an image with a configured image model | Ask |
| `wikipedia`, `dictionary`, `geocode`, `news_headlines`, `crypto_price`, `public_holidays`, `ip_lookup`, `sunrise_sunset`, `iss_position`, `air_quality`, `book_search`, `package_lookup` | Public-data lookups | Auto |
| `gmail_search`, `gmail_read`, `gmail_send`, `gmail_labels` | Gmail integration | Auto / Auto / Ask / Auto |
| `github_repos`, `github_issues`, `github_create_issue`, `github_pull_requests`, `github_search_code`, `github_notifications` | GitHub integration | Auto / Auto / Ask / Auto / Auto / Auto |
| `telegram_send`, `telegram_updates`, `telegram_bot_info` | Telegram bot integration | Ask / Auto / Auto |
| `use_skill` | Load an installed skill | Auto |
| `todo_write` | Keep a task list for a multi-step job | Auto |
| `run_subagent` | Hand a task to a subagent with its own context, tools and screen | Auto |
| `run_swarm` | Run one task over a list with parallel subagents | Ask |
| `check_subagents`, `stop_subagent` | Check or stop subagents | Auto |
| `stop_command` | Stop a background shell command | Auto |
| `edit_file` | Edit a file in place (with diff and revert) | Ask |

Tools that come from MCP servers always start as Ask.

</details>

## Install

1. Download `md3-agent-<version>.apk` from the [latest release](https://github.com/omEZZka/MD3-Agent/releases/latest). It needs Android 10 or newer on a 64-bit ARM phone (arm64-v8a).
2. Open the file and allow installs from that app when Android asks.
3. In Settings, open Models and add a provider: choose the API format, paste the base URL (it is prefilled for OpenAI, Anthropic and Gemini) and your key. Then pick a model with the button at the top of a new chat.

If Play Protect stops the install, see [Troubleshooting](#troubleshooting).

**Check for updates** in About looks at GitHub Releases; Spark can download and install the update itself (including a root install path where available).

To check that an APK is genuine, run `apksigner verify --print-certs md3-agent-<version>.apk` and compare the SHA-256 digest of the signer certificate with this one:

APK SHA-256:
```
5ab5ff29500681df2bbca4fe055f2495127541e479c8ff73a965a80141e190cd
```

## Troubleshooting

**Play Protect says "App blocked to protect your device"**

Play Protect blocks apps that you download with a browser, a messenger or a file manager when they declare an accessibility service, SMS access or a notification listener, because those permissions are often abused for fraud. The dialog says the app "can request access to sensitive data". MD3 Agent declares an accessibility service for its phone control tools, so it matches the rule.

The service is optional and does nothing until you switch it on in Android's accessibility settings. The block is a blanket rule for those permissions, not a finding about this app. The code is all here, and you can compare the release with the fingerprint above.

To install it anyway, turn off Play Protect's app scanning: open Google Play, tap your profile picture, choose Play Protect, tap the gear and switch off **Scan apps with Play Protect**, then open the APK again. Google recommends keeping Play Protect on, so whether to turn it back on afterwards is your call. If you only pause the scanning instead, Play Protect can scan the app when it resumes and remove it.

**The accessibility switch is greyed out**

Android restricts accessibility for apps that were installed from outside a store. Open App info for MD3 Agent, tap the three dots in the corner, choose **Allow restricted settings**, then switch the service on in Android's accessibility settings.

## Privacy

- No analytics, no crash reporting, no accounts. Chats are stored in a local database on the phone, provider keys and tool settings are encrypted with an Android Keystore key, and cloud backup is switched off.
- Your messages, tool results and attachments go to the provider you configured. Nothing goes to the developer.
- A few tools use public services by default, and each can be changed in Settings: DuckDuckGo for `web_search`, r.jina.ai for `read_webpage`, Open-Meteo for `get_weather`, open.er-api.com for `convert_currency`, MyMemory for `translate_text` and api.qrserver.com for `make_qr_code` (the last two ask first by default, since your text is sent to them). Source pills load each site's favicon straight from that site. The update check talks to `api.github.com` when you tap it.
- Permissions: internet, vibration, microphone (dictation), notifications, exact alarms and boot (reminders) and a foreground service (streaming in the background). Termux commands, All files access and the accessibility service for phone control are optional and stay off until you enable them. The app has no access to location, camera or contacts.

> Details and screenshots: [docs/troubleshooting.md](docs/troubleshooting.md)

## Build

```bash
git clone https://github.com/omEZZka/MD3-Agent.git
cd MD3-Agent
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

Requires JDK 17, Rust (`aarch64-linux-android`), and Android SDK 37. Python 3.13 is optional.

## Credits

Spark is based on [omEZZka/MD3-Agent](https://github.com/omEZZka/MD3-Agent),
a fork of the original [huecoder/MD3 Agent](https://github.com/huecoder/MD3-Agent).

## License

GPL-3.0 — [LICENSE](LICENSE) · [THIRD_PARTY.md](THIRD_PARTY.md)
