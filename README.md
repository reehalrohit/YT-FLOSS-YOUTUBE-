<div align="center">
  <img src="assets/logo.png" alt="YT Floss Logo" width="128" height="128">

  <h1>YT Floss</h1>

  <p>
    An open-source, privacy-first YouTube client for <b>Android</b> and <b>Windows Desktop</b> inspired by the AMOLED interface of <a href="https://github.com/Flow-Tube/Flow"><b>Flow</b></a>.<br>
    Powered by a <b>dual extraction &amp; download engine</b> combining <b>NewPipeExtractor</b> and <b>yt-dlp (+ FFmpeg)</b>.
  </p>

  <p>
    <a href="https://github.com/reehalrohit/YT-FLOSS-YOUTUBE-/releases/latest">
      <img alt="Latest Release" src="https://img.shields.io/github/v/release/reehalrohit/YT-FLOSS-YOUTUBE-?style=for-the-badge&color=FF4154&labelColor=111114">
    </a>
    <a href="https://github.com/reehalrohit/YT-FLOSS-YOUTUBE-/actions/workflows/android.yml">
      <img alt="Android CI" src="https://img.shields.io/github/actions/workflow/status/reehalrohit/YT-FLOSS-YOUTUBE-/android.yml?style=for-the-badge&label=CI&labelColor=111114">
    </a>
    <a href="https://github.com/reehalrohit/YT-FLOSS-YOUTUBE-/releases">
      <img alt="Total Downloads" src="https://img.shields.io/github/downloads/reehalrohit/YT-FLOSS-YOUTUBE-/total?style=for-the-badge&color=4FC3F7&labelColor=111114">
    </a>
  </p>
  <p>
    <img alt="Android 10–17" src="https://img.shields.io/badge/Android-10%E2%80%9317-3DDC84?style=flat-square&logo=android&logoColor=white&labelColor=111114">
    <img alt="Windows x64" src="https://img.shields.io/badge/Windows-x64%20Desktop-0078D6?style=flat-square&logo=windows&logoColor=white&labelColor=111114">
    <img alt="License GPL-3.0" src="https://img.shields.io/badge/License-GPL--3.0-white?style=flat-square&labelColor=111114">
    <img alt="Signed APKs" src="https://img.shields.io/badge/Android-V1%2BV2%2BV3%20Signed-4ADE80?style=flat-square&labelColor=111114">
    <img alt="Dual Engine" src="https://img.shields.io/badge/Engines-NewPipe%20%2B%20yt--dlp-FF9F43?style=flat-square&labelColor=111114">
  </p>

  <p>
    <a href="https://github.com/reehalrohit/YT-FLOSS-YOUTUBE-/releases/latest"><b>Download APK</b></a> ·
    <a href="https://github.com/reehalrohit/YT-FLOSS-YOUTUBE-/releases/tag/desktop-v0.3.28"><b>Windows Desktop</b></a> ·
    <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/reehalrohit/YT-FLOSS-YOUTUBE-/"><b>Obtainium</b></a> ·
    <a href="#features"><b>Features</b></a> ·
    <a href="#desktop-windows-x64"><b>Desktop</b></a> ·
    <a href="#tech-stack"><b>Tech Stack</b></a> ·
    <a href="#building-locally"><b>Build</b></a> ·
    <a href="#verifying-authenticity"><b>Verify Signature</b></a>
  </p>
</div>

---

## Download

### Android (Signed APKs)

Grab the latest signed APK from [**GitHub Releases**](https://github.com/reehalrohit/YT-FLOSS-YOUTUBE-/releases/latest).

| Device | APK | Recommended |
| :--- | :--- | :--- |
| Most Android phones & tablets (64-bit, `arm64-v8a`) | `yt-floss-v*-arm64-v8a.apk` | **Yes** *(~54 MB)* |
| Older 32-bit Android phones (`armeabi-v7a`) | `yt-floss-v*-armeabi-v7a.apk` | Older devices |
| Emulators / x86_64 tablets (`x86_64`) | `yt-floss-v*-x86_64.apk` | Emulators |
| 32-bit x86 emulators (`x86`) | `yt-floss-v*-x86.apk` | Legacy emulators |
| Any device (universal, larger file) | `yt-floss-v*.apk` | If unsure |

- **Supported Android versions:** Android 10 (API 29) through Android 17 (API 37).
- **Size-optimized APKs:** compressed DEX packaging, unused locale/metadata stripping, and build-time trimming of non-runtime compile artifacts (`.a`, headers, Python tests) inside native archives while keeping all runtime `.so` libraries intact.
- Every release includes `checksums.txt` with SHA-256 hashes for all APKs.
- Official releases are automatically signed with **V1 + V2 + V3 APK Signature Schemes** and strictly verified in CI (`apksigner` + `zipalign` + `unzip -tq` + certificate SHA-256 check) for seamless in-place updates.

### Windows Desktop (x64)

Download the latest Windows build from [**`desktop-v0.3.28`**](https://github.com/reehalrohit/YT-FLOSS-YOUTUBE-/releases/tag/desktop-v0.3.28) (includes `YT-Floss-Setup-v*-x64.exe`, `YT-Floss-Portable-v*-x64.exe`, and `windows-checksums.txt`).

- Ships self-contained with **NewPipeExtractor `v0.26.5`** + a minimal bundled headless **`jlink` JRE** (no system Java required), **`yt-dlp.exe`**, and **`ffmpeg.exe`**.
- Windows executables are **unsigned**; verify integrity against `windows-checksums.txt` (SHA-256).

---

## Features

### Interface & Themes (Android)
- Minimalist **AMOLED-first UI** built with Jetpack Compose and Material 3 (`primaryContainer` roles, animated feed shimmer placeholders, LIVE badge dots, interpolated mini-player progress/buffer bars, and crisp AMOLED-safe borders), inspired by [Flow-Tube/Flow](https://github.com/Flow-Tube/Flow).
- **42 selectable themes** with `All / Dark / Light` filter chips: **7 AMOLED** (`OLED Black` *(default)*, `OLED Red`, `OLED Cyan`, `OLED Gold`, `OLED Emerald`, `OLED Violet`, `OLED Rose`), **23 Dark** (`YouTube Dark`, `Dark Slate`, `Ocean Blue`, `Crimson`, `Forest`, `Sunset`, `Amethyst`, `Velvet Plum`, `Berry Noir`, `Mauve Dusk`, `Dracula`, `Catppuccin`, `Nord`, `Gruvbox`, `Tokyo Night`, `Rosé Pine`, `One Dark`, `Solarized Dark`, `Everforest`, `Kanagawa`, `Cyberpunk`, `Espresso`, `Graphite`), and **12 Light** (`Clean Light`, `YouTube Light`, `Sepia`, `Frost Light`, `Sakura`, `Lavender`, `Peach Cream`, `Rose Gold`, `Mint Sage`, `Latte`, `Solarized Light`, `Matcha`).
- **5-tab navigation** (`Home`, `Shorts`, `Music`, `Subs`, `Library`) with rounded capsule active indicators, **stale-while-revalidate Home cache** for instant cold starts, and a **persistent floating mini-player**.
- Full-width rounded video cards, bordered pill filter chips (including **Live**), horizontal **Continue Watching** shelf, quick-access circular subscription avatars, channel tabs (`Videos`, `Shorts`, `Live`, `Playlists`), paged search with Load More, vertical-paging Shorts feed with next-Short prefetch, Music Hub, and Library overview.
- Adaptive launcher icon with **Android 13+ monochrome themed icon** support.

### Dual Streaming Engine (NewPipe + yt-dlp)
- **Auto mode *(default)*:** resolves streams fast with **NewPipeExtractor (`v0.26.5`)** and automatically falls back to **yt-dlp (`youtubedl-android 0.18.1`)** if extraction fails (with account cookie forwarding and real error cause reporting).
- **Live streaming (HLS & DASH) & DVR seeking:** scrubbable live DVR timeline with behind-live readout (`GO LIVE -1:24`), quick backward/forward jump pills, live buffer badge, HTTP/2 multiplexing with 12s CDN failover, mixed-MIME/sample-rate ABR switching, 6-retry HLS/DASH live policies, and automatic `403`/`410` stream link refresh without losing playback position.
- **Resilient playback & buffers:** ExoPlayer decoder fallback, automatic one-shot transient network retry (timeouts, drops, HTTP 5xx), 4 RAM buffer presets (`Data Saver`, `Balanced`, `High` up to 2 min, `Max` up to 5 min), optional **256 MB LRU disk stream cache** (auto-bypassed for live & local playback), live `+XXs buf` indicator pill, and re-buffering spinner.
- **Player power controls:** resolution selector, **preferred codec** (`Auto` / `H.264` / `VP9` / `AV1`), **remembered captions language**, playback speed (`0.5x–2.0x`) synced per video, hold-to-2x speed boost, cumulative double-tap seek, gesture haptics, fullscreen notch/cutout padding, **seamless Video → Audio handoff**, **sleep timer**, **Auto-PiP with Audio-only (headphones), Play/Pause, and +10s remote actions**, background audio (`MediaSessionService`), and auto-play next.
- **Clickable timestamps, links & auto-chapters:** tappable timestamps (`MM:SS` / `H:MM:SS`) and non-truncated `https?://` links inside descriptions and comments; **3+ timestamp lines in a description automatically become chapters** when YouTube does not provide official chapter metadata.
- **Rich Comments sheet:** displays `Pinned` and creator-hearted badges, like counts, expandable long comments (`Read more` / `Show less`), and one-tap timestamp seeking.

### On-Device Taste Profile & Recommendations
- Learns locally from **real attention-aware watch ratios** measured on switch, finish, or close (quick bounces register as light skips).
- Proper **negative weight decay** so skips and `"Not interested"` feedback suppress unwanted creators and topics across sessions.
- **Topic co-occurrence tracking** so discovery queries only pair genuinely related interests.
- Upload **freshness scoring**, expanded clickbait/filler stop-word filtering, subscribed creator rotation, creator diversity interleaving, Deep Flow (pause learning) mode, and muted-topic / hidden-channel filtering across both `All` and `For You` feeds.

### Dual Download Engine (yt-dlp + FFmpeg / NewPipe Direct)
- **yt-dlp + FFmpeg:** adaptive high-resolution video merging (up to `2160p`), `M4A` / `MP3 320k` audio extraction, and optional embedded English subtitles & thumbnails.
- **NewPipe Direct:** lightweight HTTP download for direct muxed/audio streams without spawning Python.
- Dedicated **Downloads** queue with live progress bars, ETA, engine badge pills, notification **Cancel** action, **Retry**, **in-app offline playback**, MediaScanner indexing, and an in-app **yt-dlp binary updater**.
- Dangerous custom `yt-dlp` CLI flags (such as `--exec`, `--config-location`, `--cookies`, `--output`) are automatically stripped with a warning.

### Music Player & Audio
- **Dynamic album-art gradient** background adapting smoothly to each track's artwork palette.
- **Built-in Equalizer & Bass Boost** attached to Media3's audio session with presets (`Flat`, `Bass Boost`, `Vocal`, `Rock`, `Pop`, `Jazz`, `Electronic`) and custom per-band tuning.
- **Crossfade transitions** (`Off`, `2s`–`10s`) between queued Music tracks.
- **Local device music scanner** (`Music → Local`) to browse and play offline audio files via `MediaStore`.
- **Karaoke synced lyrics** (LRCLIB) with animated active-line scaling and manual **timing offset** (`-2s`, `-0.5s`, reset, `+0.5s`, `+2s`).
- **Smart Replace** automatically searches for an alternate version if a queued Music track fails or is unavailable.
- **Optional Last.fm scrobbling** *(off by default)* over HTTPS with offline retry queue and local `noBackupFilesDir` credential storage.

### Community Enhancements
- **SponsorBlock:** automatically skips or prompts on sponsors, self-promos, intros, outros, interaction reminders, previews, and non-music sections with a toast alert and active segment pill.
- **Return YouTube Dislike (RYD):** displays community dislike counts inside the split `Like | Dislike` pill.
- **DeArrow:** optional non-clickbait titles and thumbnail frame replacements *(off by default; toggle in Settings)*.

### Security, Privacy & Diagnostics
- **No Google account required, no ads, no analytics, no telemetry.**
- **Optional YouTube / Google Account sign-in & sync:** isolated HTTPS-only in-app WebView or import/paste `cookies.txt` (Netscape), JSON (Cookie-Editor), or raw `Cookie:` header. Syncs your profile, personalized Home feed, Watch History, Subscriptions, Watch Later, Liked Videos, Liked Music, and Playlists via YouTube's HTTPS InnerTube API with `SAPISIDHASH` auth (non-destructive merge, respects Incognito). Cookies are encrypted locally with **Android Keystore (AES-256-GCM)** inside `noBackupFilesDir` and excluded from backups and crash logs.
- **HTTPS enforced** globally via `network_security_config.xml` (loopback `localhost` preserved for local SponsorBlock).
- **Release APK signing verification** hard-blocks tampered or re-signed unofficial APKs.
- **Optional `FLAG_SECURE` toggle** in Settings to block screenshots and hide the app preview in Recents.
- **Verified in-app updates:** downloads the matching ABI APK from GitHub Releases and verifies its SHA-256 hash against `checksums.txt` before launching the installer.
- **Crash Reports & Automatic Recovery:** stores uncaught exceptions locally (latest 15 logs), shows a next-launch recovery dialog with one-tap **Send to GitHub**, and supports **optional HTTPS webhook auto-send** (`Discord`, `Slack`, `ntfy.sh`, or generic JSON) with redaction of cookies, tokens, and signed stream URLs.
- All user data is stored locally in **Room (`2.7.2`)** with non-destructive migrations, plus JSON backup/restore and deep-link URL sharing.

---

## Desktop (Windows x64)

The `desktop/` app brings YT Floss to Windows with Electron, strict CSP (zero `innerHTML` sinks), and **29 curated themes** (21 dark, 8 light):

- **Dual streaming engines:** **NewPipeExtractor `v0.26.5`** (persistent headless NDJSON JVM bridge + bundled minimal `jlink` JRE) alongside **`yt-dlp.exe`** and **`ffmpeg.exe`**, with **`Auto (NewPipe → yt-dlp)`**, `NewPipe Extractor`, and `yt-dlp Engine` selection in Settings plus a one-click player toggle (`Use yt-dlp` / `Use NewPipe`).
- **Loopback adaptive mux proxy:** local `127.0.0.1` FFmpeg remux proxy for smooth 1080p / 1440p / 4K playback.
- **Account Sign-In & Sync:** built-in sign-in window or paste Netscape/JSON/`Cookie:` cookies stored locally with Windows **DPAPI** (`safeStorage`), synced Subscriptions, Watch Later, Liked Videos, Watch History, Playlists, and cookie forwarding to both NewPipe and `yt-dlp`.
- **Player & UX:** mini-player, **Theatre Mode**, **Sleep Timer**, **in-player Comments** (with pinned/hearted badges and clickable timestamps/URLs), **auto-chapters** from descriptions, **80% next-video prefetching** + auto-play next, transient **stream error auto-resume**, SponsorBlock auto-skip, Return YouTube Dislike, Downloads Manager, and on-device Taste Profile.
- **Command Palette (`Ctrl+K`):** instant fuzzy search across navigation views, playback actions, streaming engines, and themes.

### Desktop Keyboard Shortcuts

| Key | Action |
| :--- | :--- |
| `Ctrl+K` / `Cmd+K` | Open Command Palette |
| `/` | Focus Search |
| `Space` / `K` | Play / pause *(hold `Space` or mouse button on video for **2x speed**)* |
| `J` / `L` | Seek back / forward 10 seconds |
| `←` / `→` | Seek back / forward 5 seconds |
| `↑` / `↓` | Volume ±5% |
| `0`–`9`, `Home` / `End` | Jump to 0%–90%, start, or end |
| `Shift+>` / `Shift+<` (`.` / `,`) | Increase / decrease playback speed |
| `M` | Mute / unmute |
| `T` | Toggle Theatre Mode |
| `N` | Play next video (Up Next) |
| `I` | Toggle Picture-in-Picture |
| `F` | Toggle fullscreen |

---

## Tech Stack

| Layer | Libraries |
| :--- | :--- |
| **Android UI & Navigation** | Kotlin `2.2.10`, Jetpack Compose (BOM `2024.12.01`), Material 3, Coil `2.7.0`, AndroidX SplashScreen |
| **Android Media Playback** | AndroidX Media3 `1.5.1` (ExoPlayer, HLS, DASH, OkHttp DataSource, MediaSessionService) |
| **Extraction & Downloads** | [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) `v0.26.5` · [youtubedl-android](https://github.com/yausername/youtubedl-android) `0.18.1` (`library` + `ffmpeg`) · [yt-dlp](https://github.com/yt-dlp/yt-dlp) + FFmpeg |
| **Desktop (`desktop/`)** | Electron `45.8.3`, `electron-builder` `26.18.0`, Node.js 22, standalone `NewPipeExtractor v0.26.5` Java bridge + `jlink` JRE |
| **Community APIs** | [SponsorBlock](https://sponsor.ajay.app/) · [Return YouTube Dislike](https://returnyoutubedislike.com/) · [DeArrow](https://dearrow.ajay.app/) · [LRCLIB](https://lrclib.net/) · Last.fm |
| **Persistence** | Room `2.7.2` · DataStore Preferences `1.1.1` · `kotlinx.serialization` `1.7.3` |
| **CI/CD** | GitHub Actions (`android.yml`, `release.yml`, `windows-release.yml`, `auto-update-sources.yml`) |

---

## Building Locally

### Android

**Prerequisites:** JDK 17+ (JDK 21 supported), Android SDK Platform `37.0` (`ANDROID_HOME`), Gradle `9.3.1+` (AGP `9.1.1`).

```bash
# Unit tests & debug APKs
gradle testDebugUnitTest assembleDebug

# Signed release APKs
KEYSTORE_PATH=/path/to/yt-floss-release.jks \
KEYSTORE_PASSWORD=... \
KEY_ALIAS=ytfloss \
KEY_PASSWORD=... \
gradle assembleRelease
```

Signed ABI-split and universal APKs are generated under `app/build/outputs/apk/release/`.

### Desktop (Windows x64)

**Prerequisites:** Node.js 22+, JDK 21, Gradle `9.3.1+` (to build the optional bundled `newpipe-bridge` JARs and minimal `jlink` JRE).

```bash
cd desktop
npm install
npm test
npm start          # Run locally in Electron
npm run dist:win   # Build NSIS Setup + Portable EXEs under desktop/dist/
```

---

## Verifying Authenticity

Every official Android release published by [**Release Signed APKs**](https://github.com/reehalrohit/YT-FLOSS-YOUTUBE-/actions/workflows/release.yml) is signed with the same release certificate and ships with `checksums.txt`.

**Release Certificate SHA-256 Fingerprint:**
```text
6E:02:D4:F3:DE:16:7F:64:6F:01:49:83:85:62:EC:83:0B:1B:06:DC:38:5C:38:8F:0A:9E:77:56:BC:22:8E:04
```

Verify downloads locally:

```bash
# Android APK
apksigner verify --print-certs yt-floss-v*-arm64-v8a.apk
sha256sum -c checksums.txt --ignore-missing

# Windows Desktop
sha256sum -c windows-checksums.txt --ignore-missing
```

### Publishing Releases

```bash
# Android release (pushing v* triggers Release Signed APKs; and Release Windows Desktop when enabled)
git tag -a v0.3.30 -m "YT Floss v0.3.30"
git push origin v0.3.30

# Desktop-only Windows release
git tag -a desktop-v0.3.28 -m "YT Floss Desktop v0.3.28"
git push origin desktop-v0.3.28
```

`auto-update-sources.yml` also runs weekly to check upstream extraction source updates automatically.

---

## Project Structure

```text
.github/workflows/
├── android.yml                      # Unit tests, debug APK builds & signature/ZIP verification
├── release.yml                      # Size optimization, zipalign, V1+V2+V3 signing & APK release
├── windows-release.yml              # Gradle NewPipe bridge + jlink JRE + Electron Windows EXEs
└── auto-update-sources.yml          # Weekly upstream extraction source update checks
assets/
└── logo.png                         # App logo & README banner
scripts/
└── trim_apk_archives.py             # Strips non-runtime compile artifacts from native ZIPs
app/src/main/java/io/github/ytfloss/
├── MainActivity.kt                  # Edge-to-edge host, Auto-PiP + Audio-only action, intents, APK install
├── YtFlossApplication.kt            # Dependency wiring, CrashReporter, Coil ImageLoader
├── security/                        # SignatureVerifier, CrashReporter, YouTubeCookieStore
├── data/
│   ├── community/                   # SponsorBlock, RYD, DeArrow, LRCLIB, Last.fm, InnerTube, TasteProfile, UpdateChecker
│   ├── db/                          # Room entities, DAOs, AppDatabase
│   ├── download/                    # DownloadWorker & DownloadCancelReceiver
│   ├── extractor/                   # OkHttpNewPipeDownloader, NewPipeEngine, YtDlpEngine, MediaRepository
│   ├── model/                       # Domain models, ThemeOption (42 themes), UserControlHelpers
│   ├── playback/                    # Media3 PlaybackService, AudioEffectsManager, SharedPlayerHolder
│   └── preferences/                 # DataStore SettingsRepository
├── ui/
│   ├── components/                  # Brand bar, filter chips, video cards, bottom nav, mini-player, dialogs
│   ├── screens/                     # Home, Shorts, Music, Subs, Library, Playlists, Player, Search, Downloads, Channel, Account, Settings, CrashReports, About
│   ├── theme/                       # 42 Material 3 themes (7 AMOLED, 23 Dark, 12 Light)
│   └── viewmodel/                   # MainViewModel
└── util/                            # Formatters, MIME detection & YouTube URL parsers
desktop/
├── newpipe-bridge/                  # Standalone Gradle NewPipeExtractor v0.26.5 NDJSON JVM bridge
├── src/main/                        # Electron main, preload, NewPipeClient, yt-dlp, cookieStore, innerTube, store, themes (29)
├── src/renderer/                    # CSP-safe DOM UI (index.html, styles.css, app.js)
└── test/                            # Node unit tests (14/14 passing)
```

---

## Acknowledgments & License

- UI design inspired by [Flow-Tube/Flow](https://github.com/Flow-Tube/Flow).
- Player UX and playback ergonomics inspired by [harshabuddala/bloodytube](https://github.com/harshabuddala/bloodytube) and BloomeeTunes.
- Built on [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor), [yt-dlp](https://github.com/yt-dlp/yt-dlp), [youtubedl-android](https://github.com/yausername/youtubedl-android), FFmpeg, AndroidX Media3, Electron, SponsorBlock, Return YouTube Dislike, DeArrow, and LRCLIB.
- Licensed under the [**GNU General Public License v3.0 (GPL-3.0)**](LICENSE).
