<div align="center">
  <img src="assets/logo.png" alt="YT Floss Logo" width="128" height="128">

  <h1>YT Floss</h1>

  <p>
    An open-source, privacy-first YouTube client for Android inspired by the AMOLED interface of <a href="https://github.com/Flow-Tube/Flow"><b>Flow</b></a>.<br>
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
    <img alt="License GPL-3.0" src="https://img.shields.io/badge/License-GPL--3.0-white?style=flat-square&labelColor=111114">
    <img alt="Signed APKs" src="https://img.shields.io/badge/Signed-SHA--256%20Verified-4ADE80?style=flat-square&labelColor=111114">
    <img alt="Dual Engine" src="https://img.shields.io/badge/Engines-NewPipe%20%2B%20yt--dlp-FF9F43?style=flat-square&labelColor=111114">
  </p>

  <p>
    <a href="https://github.com/reehalrohit/YT-FLOSS-YOUTUBE-/releases/latest"><b>Download APK</b></a> ·
    <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/reehalrohit/YT-FLOSS-YOUTUBE-/"><b>Obtainium</b></a> ·
    <a href="#features"><b>Features</b></a> ·
    <a href="#tech-stack"><b>Tech Stack</b></a> ·
    <a href="#building-locally"><b>Build</b></a> ·
    <a href="#verifying-authenticity"><b>Verify Signature</b></a>
  </p>
</div>

---

## Download

Grab the latest signed APK from [**GitHub Releases**](https://github.com/reehalrohit/YT-FLOSS-YOUTUBE-/releases/latest).

| Device | APK | Recommended |
| :--- | :--- | :--- |
| Most Android phones & tablets (64-bit, `arm64-v8a`) | `yt-floss-v*-arm64-v8a.apk` | **Yes** |
| Older 32-bit Android phones (`armeabi-v7a`) | `yt-floss-v*-armeabi-v7a.apk` | Older devices |
| Emulators / x86_64 tablets (`x86_64`) | `yt-floss-v*-x86_64.apk` | Emulators |
| Any device (universal, larger file) | `yt-floss-v*.apk` | If unsure |

- **Supported Android versions:** Android 10 (API 29) through Android 17 (API 37).
- Every release includes `checksums.txt` with SHA-256 hashes for all APKs.
- Releases are automatically signed with **V1 + V2 + V3 APK Signature Schemes** and strictly verified in CI (`apksigner` + `unzip -tq` + certificate SHA-256 check) for seamless in-place updates and broad tool compatibility.

---

## Features

### Interface & Themes
- Minimalist **AMOLED-first UI** built with Jetpack Compose and Material 3, inspired by [Flow-Tube/Flow](https://github.com/Flow-Tube/Flow).
- **21 selectable themes** with `All / Dark / Light` filter chips: **4 AMOLED** (`OLED Black` *(default)*, `OLED Red`, `OLED Cyan`, `OLED Gold`), **13 Dark** (`Dark Slate`, `Ocean Blue`, `Crimson`, `Forest`, `Sunset`, `Amethyst`, `Dracula`, `Catppuccin`, `Nord`, `Gruvbox`, `Tokyo Night`, `Rosé Pine`, `Graphite`), and **4 Light** (`Clean Light`, `Sepia`, `Frost Light`, `Sakura`).
- **5-tab navigation** (`Home`, `Shorts`, `Music`, `Subs`, `Library`) with rounded capsule active indicators, **stale-while-revalidate Home cache** for instant cold starts, and a **persistent floating mini-player**.
- Full-width rounded video cards, bordered pill filter chips (including **Live**), horizontal **Continue Watching** shelf, quick-access circular subscription avatars, channel tabs (`Videos`, `Shorts`, `Live`, `Playlists`), paged search with Load More, vertical-paging Shorts feed with next-Short prefetch, Music Hub, and Library overview.
- Adaptive launcher icon with **Android 13+ monochrome themed icon** support.

### Dual Streaming Engine (NewPipe + yt-dlp)
- **Auto mode *(default)*:** resolves streams fast with **NewPipeExtractor (`v0.26.5`)** and automatically falls back to **yt-dlp (`youtubedl-android 0.18.1`)** if extraction fails.
- **Live streaming (HLS & DASH) & DVR seeking:** scrubbable live DVR timeline with behind-live readout (`GO LIVE -1:24`), quick backward/forward jump pills (`-1m`, `-${seekStep}s`, `+${seekStep}s`, `+30s`, `LIVE`), live buffer badge, HTTP/2 multiplexing with 12s CDN failover, mixed-MIME/sample-rate ABR switching, 6-retry HLS/DASH live policies, and automatic `403`/`410` stream link refresh without losing playback position.
- **Video / stream buffer & disk cache:** 4 RAM buffer presets (`Data Saver`, `Balanced`, `High` up to 2 min, `Max` up to 5 min), optional **256 MB LRU disk stream cache** (auto-bypassed for live & local playback, with cache-size display & clear button), live `+XXs buf` indicator pill, and re-buffering spinner even when controls are hidden.
- **AndroidX Media3 (ExoPlayer)** playback with resolution selector, **preferred codec** (`Auto` / `H.264` / `VP9` / `AV1`), **remembered captions language**, playback speed (`0.5x–2.0x`), cumulative double-tap seek, fullscreen notch/cutout padding, **seamless Video → Audio handoff**, **Auto-PiP with Play/Pause/+10s remote actions**, background audio playback (`MediaSessionService`), video chapters, comments modal sheet, and auto-play next.

### Dual Download Engine (yt-dlp + FFmpeg / NewPipe Direct)
- **yt-dlp + FFmpeg:** adaptive high-resolution video merging (up to `2160p`), `M4A` / `MP3 320k` audio extraction, and optional embedded English subtitles & thumbnails.
- **NewPipe Direct:** lightweight HTTP download for direct muxed/audio streams without spawning Python.
- Dedicated **Downloads** queue with live progress bars, ETA, engine badge pills, notification **Cancel** action, **Retry**, **in-app offline playback**, MediaScanner indexing, and an in-app **yt-dlp binary updater**.
- Dangerous custom `yt-dlp` CLI flags (like `--exec`, `--config-location`, `--cookies`, `--output`) are automatically stripped with a warning.

### Music Player & Audio *(inspired by BloomeeTunes)*
- **Dynamic album-art gradient** background that smoothly transitions to each track's artwork palette.
- **Built-in Equalizer & Bass Boost** attached to Media3's audio session with presets (`Flat`, `Bass Boost`, `Vocal`, `Rock`, `Pop`, `Jazz`, `Electronic`) and custom per-band tuning.
- **Crossfade transitions** (`Off`, `2s`–`10s`) between queued Music tracks.
- **Local device music scanner** (`Music → Local`) to browse and play offline audio files via `MediaStore` alongside YouTube tracks.
- **Karaoke synced lyrics** (LRCLIB) with animated active-line scaling and manual **timing offset** (`-2s`, `-0.5s`, reset, `+0.5s`, `+2s`).
- **Smart Replace** automatically searches for an alternate version if a queued Music track fails or is unavailable.
- **Optional Last.fm scrobbling** *(off by default)* over HTTPS with offline retry queue and local `noBackupFilesDir` credential storage.

### Community Enhancements
- **SponsorBlock:** automatically skips or prompts on sponsors, self-promos, intros, outros, interaction reminders, previews, and non-music sections with a toast alert and active segment pill.
- **Return YouTube Dislike (RYD):** displays community dislike counts inside the split `Like | Dislike` pill.
- **DeArrow:** optional non-clickbait titles and thumbnail frame replacements *(off by default; toggle in Settings)*.

### Security, Privacy & Diagnostics
- **No Google account required, no ads, no analytics, no telemetry.**
- **Optional YouTube / Google Account sign-in & sync:** sign in via an isolated HTTPS-only in-app WebView or import/paste `cookies.txt` (Netscape), JSON (Cookie-Editor), or raw `Cookie:` header. When signed in, YT Floss automatically syncs your **account profile name**, **personalized Home recommendations**, **Watch History**, **Subscribed Channels & feed**, **Watch Later**, **Liked Videos**, **Liked Music**, and **saved Playlists** (with continuation pagination & expired-session detection) via YouTube's HTTPS InnerTube API with `SAPISIDHASH` auth (non-destructive merge, respects Incognito, toggleable + manual **Sync Now** in Account, Library & Settings). Cookies are encrypted on-device with **Android Keystore (AES-256-GCM)** inside `noBackupFilesDir`, excluded from backups & crash logs, and never logged.
- **HTTPS enforced** globally via `network_security_config.xml` and URL sanitization (loopback `localhost` preserved for local SponsorBlock).
- **Release APK signing verification** hard-blocks tampered or re-signed unofficial APKs.
- **Optional `FLAG_SECURE` toggle** in Settings to block screenshots and hide the app preview in Recents.
- **Verified in-app updates:** downloads the matching ABI APK from GitHub Releases and verifies its SHA-256 hash against `checksums.txt` before opening the installer.
- **Crash Reports & Automatic Recovery:** records uncaught exceptions locally (latest 15 logs), shows a **next-launch recovery dialog** with one-tap **Send to GitHub**, and supports **optional HTTPS webhook auto-send** (`Discord`, `Slack`, `ntfy.sh`, or generic JSON POST) with deduplication, next-launch retry, and automatic redaction of cookies, tokens, and signed stream URLs.
- **About YT Floss screen:** displays version info, GPLv3 license, signing certificate SHA-256 fingerprint, quick links, privacy pledge, and open-source credits.
- All user data is stored locally in **Room** (with explicit non-destructive migrations): watch history, resume positions, subscriptions, **custom playlists**, Watch Later, Liked videos, Liked music, Saved Shorts, search history, and download queue.
- **Deep-link support:** paste or share any YouTube video, playlist, or channel URL straight to **YT Floss**.

---

## Tech Stack

| Layer | Libraries |
| :--- | :--- |
| **UI & Navigation** | Kotlin, Jetpack Compose, Material 3, Coil, AndroidX SplashScreen |
| **Media Playback** | AndroidX Media3 (ExoPlayer, HLS, DASH, OkHttp DataSource, MediaSessionService) |
| **Extraction & Downloads** | [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) `v0.26.5` · [youtubedl-android](https://github.com/yausername/youtubedl-android) `0.18.1` (`library` + `ffmpeg`) |
| **Community APIs** | [SponsorBlock](https://sponsor.ajay.app/) · [Return YouTube Dislike](https://returnyoutubedislike.com/) · [DeArrow](https://dearrow.ajay.app/) · [LRCLIB](https://lrclib.net/) |
| **Persistence** | Room (`2.6.1`) · DataStore Preferences (`1.1.1`) · `kotlinx.serialization` |
| **CI/CD** | GitHub Actions (`android.yml` CI + `release.yml` signed tag releases) |

---

## Building Locally

### Prerequisites
- JDK 17+ (JDK 21 supported)
- Android SDK with Platform 37.0 (`ANDROID_HOME` configured)
- Gradle 9.3.1+ (with Android SDK Platform `37.0` / AGP `9.1.1`)

### Run Tests & Debug Build

```bash
gradle testDebugUnitTest assembleDebug
```

### Signed Release Build

```bash
KEYSTORE_PATH=/path/to/yt-floss-release.jks \
KEYSTORE_PASSWORD=... \
KEY_ALIAS=ytfloss \
KEY_PASSWORD=... \
gradle assembleRelease
```

Signed ABI-split and universal APKs are generated under `app/build/outputs/apk/release/`.

---

## Verifying Authenticity

Every official release published by [**Release Signed APKs**](https://github.com/reehalrohit/YT-FLOSS-YOUTUBE-/actions/workflows/release.yml) is signed with the same release certificate and ships with `checksums.txt`.

**Release Certificate SHA-256 Fingerprint:**
```text
6E:02:D4:F3:DE:16:7F:64:6F:01:49:83:85:62:EC:83:0B:1B:06:DC:38:5C:38:8F:0A:9E:77:56:BC:22:8E:04
```

Verify an APK locally:

```bash
apksigner verify --print-certs yt-floss-v*-arm64-v8a.apk
sha256sum -c checksums.txt --ignore-missing
```

### Publishing a New Release

Push a `v*` tag (or trigger the **Release Signed APKs** workflow manually via `workflow_dispatch`):

```bash
git tag -a v0.3.5 -m "YT Floss v0.3.5"
git push origin v0.3.5
```

GitHub Actions automatically runs unit tests, builds minified signed ABI-split + universal APKs, generates `checksums.txt`, and publishes the release.

---

## Project Structure

```text
assets/
└── logo.png                         # App logo & README banner
app/src/main/java/io/github/ytfloss/
├── MainActivity.kt                  # Edge-to-edge host, Auto-PiP + RemoteActions, URL intents, SAF backup, verified APK install
├── YtFlossApplication.kt            # Dependency wiring, CrashReporter, Coil ImageLoader, saved region init
├── security/                        # SignatureVerifier (hard-block cert check) & CrashReporter (local-only logs)
├── data/
│   ├── community/                   # SponsorBlock, RYD, DeArrow, LRCLIB, HomeFeedCache, UpdateChecker, Backup codecs
│   ├── db/                          # Room entities, DAOs, AppDatabase (MIGRATION_1_2)
│   ├── download/                    # DownloadWorker (notification cancel + MediaScanner) & DownloadCancelReceiver
│   ├── extractor/                   # OkHttpNewPipeDownloader, NewPipeEngine, YtDlpEngine, MediaRepository
│   ├── model/                       # Domain models, codec/theme/engine enums, UserControlHelpers
│   ├── playback/                    # Media3 PlaybackService & SharedPlayerHolder
│   └── preferences/                 # DataStore SettingsRepository
├── ui/
│   ├── components/                  # Brand bar, filter chips, video cards, bottom nav, mini-player, DownloadSheet
│   ├── screens/                     # Home, Shorts, Music, Subs, Library, Playlists, Player, Search, Downloads, Channel, BucketList, Settings, CrashReports, About
│   ├── theme/                       # 7 Material 3 themes (OLED Black default)
│   └── viewmodel/                   # MainViewModel
└── util/                            # Formatters, MIME detection & YouTube URL parsers
```

---

## Acknowledgments & License

- UI design inspired by [Flow-Tube/Flow](https://github.com/Flow-Tube/Flow).
- Built on [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor), [yt-dlp](https://github.com/yt-dlp/yt-dlp), [youtubedl-android](https://github.com/yausername/youtubedl-android), FFmpeg, AndroidX Media3, SponsorBlock, Return YouTube Dislike, DeArrow, and LRCLIB.
- Licensed under the [**GNU General Public License v3.0 (GPL-3.0)**](LICENSE).
