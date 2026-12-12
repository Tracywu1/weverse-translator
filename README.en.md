<div align="center">

# Weverse DM Translator

**Real-time Korean → Simplified Chinese translator for Weverse DM on Android**

Accessibility Text Extraction · Cross-Bubble Context · Inline Bubble Overlay

[![Release](https://img.shields.io/github/v/release/Tracywu1/weverse-translator?style=flat-square&label=version)](https://github.com/Tracywu1/weverse-translator/releases/latest)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](#quick-start)
[![Kotlin](https://img.shields.io/badge/Kotlin-Zero%20Deps-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](#more-details)
[![License](https://img.shields.io/github/license/Tracywu1/weverse-translator?style=flat-square)](LICENSE)

[简体中文](README.md) · **English**

</div>

> **Disclaimer**: Unofficial personal utility. Not affiliated with, endorsed by, or sponsored by Weverse, HYBE, or OpenAI.

---

## Quick Start

### ⬇ Download

- **Latest APK**: [**WeverseTranslator v0.5.6 APK**](https://github.com/Tracywu1/weverse-translator/releases/download/v0.5.6/WeverseTranslator-v0.5.6.apk)
- **All Releases**: [GitHub Releases](https://github.com/Tracywu1/weverse-translator/releases)

### Setup

1. **Install & Choose Engine**: Open the app and set up either provider:
   - **ChatGPT Plan**: Tap **Continue with ChatGPT** to authorize an eligible Plus / Pro account (no API key required).
   - **Gemini API**: Switch the engine to **Gemini API**, copy an API key from [Google AI Studio](https://aistudio.google.com/apikey), and tap **一键粘贴并保存** (one-tap paste & save).
2. **Enable Accessibility**: Tap **Open Accessibility settings** and turn on **Weverse DM 翻译**.
3. **Start Translating**: Return to the app to verify all checks show `✓`, then open a Weverse DM chat.
4. **Pause Anytime**: Toggle live translation from the home screen, or add the **Weverse 翻译** Quick Settings tile from Android's notification shade.

> **Upgrade note**: Uninstalling an Android app clears its accessibility permission and local login data. If a debug-signed upgrade requires uninstalling first, sign in and re-enable accessibility after reinstalling.

---

## Key Features

### 1. Context-Aware Idol DM Translation
- **Cross-bubble semantic stitching**: Idols often split one sentence across 2–3 short bubbles. Adjacent bubbles are interpreted together before being mapped back to the original bubble count, and recent short bubbles are retranslated when a follow-up completes the thought.
- **Wordplay & slang reconstruction**: Uses the current artist name (Korean or English/alphanumeric) and nearby keywords to catch puns, visual substitutions, blends, and role-play jokes—recreating them in Chinese when possible or adding a brief gloss when needed.
- **Artist-only context & conservative names**: Excludes user replies from context and avoids turning ordinary Korean words into invented person names without clear evidence.
- **Dual-engine support & error backoff**: Switch seamlessly between **ChatGPT Plus / Pro** (preferring Sol models) and **Google Gemini API Key** (automatically selecting the best available Flash model), with automatic backoff on rate-limit, auth, or network errors.

### 2. Native-Feeling Inline Overlay
- **Direct bubble alignment**: Renders translations inside a single transparent overlay container aligned to each artist bubble—smooth while scrolling, with no bottom subtitle bar.
- **Dark mode aware**: Automatically adapts bubble colors to system light and dark themes.
- **Noise filtering**: Automatically skips headers, sender names, right-aligned user bubbles, Korean timestamps/date dividers, and editable input fields.

### 3. Lightweight & Privacy-Conscious
- **No screenshots, no OCR**: Reads visible text nodes exclusively via Android `AccessibilityService`, restricted to `co.benx.weverse`.
- **On-demand polling & scoped cache**: Stops background polling when leaving Weverse; persists longer translations asynchronously per artist while keeping short fragments session-only.
- **Zero third-party dependencies**: Built purely with Kotlin and Android platform APIs, with no custom backend or relay server.

---

## Translation Examples

| Case | Source Pattern | Behavior |
| :--- | :--- | :--- |
| **Split sentence** | `근데 내여자야` + `졸릴때 잠깨는법 좀` | Interpreted together, then split cleanly: `但是，我的女孩呀，` / `困的时候有没有什么醒困的方法？` |
| **Wordplay / blend** | Artist name has `명` + nearby `코알라` → `띵알라` | Preserves the pun relationship (e.g. `明考拉`) instead of literal transliteration |
| **Ambiguous name** | Words like `수정` (name or ordinary noun) | Resolved by syntax and topic first rather than guessing a person's name |
| **Tone & persona** | `ㅋㅋ`, `ㅎㅎ`, `ㅠㅠ`, cat/dog jokes, pet names | Preserves original tone and intimacy without exaggerating facts or romance |

---

## How It Works & Privacy

```text
Visible Weverse DM nodes (co.benx.weverse)
  └─▶ Filter UI / sender names / timestamps / user replies / input box
        └─▶ Extract artist name + stitch latest 2–3 bubbles + artist-only context
              └─▶ ChatGPT OAuth (PKCE) or Gemini API (AI Studio Key)
                    └─▶ Artist-scoped local cache ──▶ Single-container inline overlay
```

| Data | Handling |
| :--- | :--- |
| **Sent to AI provider** | Only selected artist-side Korean messages, current artist name, and recent artist-side Korean context, sent solely to your active provider (OpenAI `store: false` or Google Gemini) |
| **Never captured / sent** | No screenshots, no OCR, no other apps, and no right-side user replies |
| **Stored locally only** | ChatGPT OAuth credentials / Gemini API Key (app-private storage, `allowBackup="false"`) and cached longer translations |
| **Custom servers** | None — all requests go directly from device to OpenAI or Google |

> Android accessibility permission is powerful. Review the source code and release provenance before installing third-party APKs.

---

## More Details

<details>
<summary><b>Project Structure</b></summary>

```text
.
├── app/src/main/
│   ├── java/com/cc/weversetranslator/
│   │   ├── AppPrefs.kt                    # Local settings and credential storage
│   │   ├── MainActivity.kt                # Login flow, status dashboard, test translation
│   │   ├── OpenAiAuth.kt                  # ChatGPT OAuth2 PKCE + JWKS verification & refresh
│   │   ├── OverlayController.kt           # Single-container inline overlay with dark mode
│   │   ├── TranslationCache.kt            # Artist-scoped async batched local cache
│   │   ├── TranslationClient.kt           # Streaming Responses API client & prompt rules
│   │   ├── TranslationTileService.kt      # Android Quick Settings tile
│   │   └── WeverseAccessibilityService.kt # Node extraction, filtering, stitching & scheduling
│   ├── res/
│   └── AndroidManifest.xml
├── .github/workflows/                     # CI APK builds and automated releases
├── LICENSE
└── README*.md
```

</details>

<details>
<summary><b>Current Limitations & Roadmap</b></summary>

**Limitations**
- Relies on accessibility text nodes exposed by Weverse; messages without accessible text are skipped.
- Very long Chinese translations shrink font size automatically to fit the source bubble.
- Extremely short lines or brand-new fandom slang can still be ambiguous without missing dialogue.
- Currently tuned for Korean → Simplified Chinese; development builds use debug signing.

**Roadmap**
- Release signing key for seamless in-place upgrades.
- Additional target languages.

</details>

<details>
<summary><b>Changelog (v0.4.0 – v0.5.6)</b></summary>

- **v0.5.6**: Added Google Gemini API Key translation engine with one-tap clipboard paste, automatic Flash model selection, and instant switching between ChatGPT and Gemini on the home screen.
- **v0.5.5**: Fixed artist-switch request race, non-Hangul artist name extraction, right-aligned user bubble filtering, and OAuth refresh locking; added error backoff, single-container dark-mode overlay, async batched cache writes, on-demand watchdog, Quick Settings tile, and MIT license.
- **v0.5.4**: Added cross-bubble semantic stitching, recent-bubble retranslation, artist-name-assisted wordplay handling, and artist-scoped cache.
- **v0.5.3**: Restricted context to artist-side Korean, made proper-name handling conservative, and invalidated stale cache entries.
- **v0.5.2**: Removed in-Weverse toggle buttons for simpler UX.
- **v0.5.1**: Removed OCR and screenshot fallback paths.
- **v0.5.0**: Added context-aware translation and persistent local cache.
- **v0.4.0**: Replaced bottom panel / standalone cards with inline bubble overlays.

</details>

---

## License & Disclaimer

- Released under the [MIT License](LICENSE).
- Weverse DM content may be subject to Weverse's terms of service. Users are responsible for how they access, process, store, or share DM content.
