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
    <img alt="Android 7.0+" src="https://img.shields.io/badge/Android-7.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white&labelColor=111114">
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

- **Minimum requirement:** Android 7.0 (API 24) or higher.
- Every release includes `checksums.txt` with SHA-256 hashes for all APKs.
- Releases are signed with V1, V2, and V3 APK Signature Schemes for seamless in-place updates.

---

## Features

### Interface & Themes
- Minimalist **AMOLED-first UI** built with Jetpack Compose and Material 3, inspired by [Flow-Tube/Flow](https://github.com/Flow-Tube/Flow).
- **7 selectable themes:** OLED Black *(default)*, Dark Slate, Ocean Blue, Crimson Dark, Forest Night, Sunset Ember, and Clean Light.
- **5-tab navigation** (`Home`, `Shorts`, `Music`, `Subs`, `Library`) with rounded capsule active indicators and a **persistent floating mini-player**.
- Full-width rounded video cards, bordered pill filter chips, horizontal **Continue Watching** shelf, quick-access circular subscription avatars, vertical-paging Shorts feed, Music Hub, and Library overview.
- Adaptive launcher icon with **Android 13+ monochrome themed icon** support.

### Dual Streaming Engine (NewPipe + yt-dlp)
- **Auto mode *(default)*:** resolves streams fast with **NewPipeExtractor (`v0.26.5`)** and automatically falls back to **yt-dlp (`youtubedl-android 0.18.1`)** if extraction fails.
- Switch engines manually (`Auto`, `NewPipe`, `yt-dlp`) anytime in **Settings** or directly inside the video player bar.
- **AndroidX Media3 (ExoPlayer)** playback with resolution selector, playback speed (`0.5x–2.0x`), **Picture-in-Picture (PiP)**, background audio playback (`MediaSessionService`), video chapters, comments modal sheet, and auto-play next.

### Dual Download Engine (yt-dlp + FFmpeg / NewPipe Direct)
- **yt-dlp + FFmpeg:** adaptive high-resolution video merging (up to `2160p`), `M4A` / `MP3 320k` audio extraction, and optional embedded English subtitles.
- **NewPipe Direct:** lightweight HTTP download for direct muxed/audio streams without spawning Python.
- Dedicated **Downloads** queue with live progress bars, ETA, engine badge pills, cancel/remove controls, and an in-app **yt-dlp binary updater**.

### Community Enhancements
- **SponsorBlock:** automatically skips sponsors, self-promos, intros, outros, interaction reminders, previews, and non-music sections with a toast alert and active segment pill.
- **Return YouTube Dislike (RYD):** displays community dislike counts inside the split `Like | Dislike` pill.
- **DeArrow:** optional non-clickbait titles and thumbnail frame replacements *(off by default; toggle in Settings)*.

### Privacy & Local Library
- **No Google account, no ads, no analytics, no telemetry.**
- All user data is stored locally in **Room**: watch history, resume positions, subscriptions, **custom playlists** (create, add/remove videos, delete), Watch Later, Liked videos, Liked music, Saved Shorts, and download queue.
- **NewPipe subscription backups:** import and export standard NewPipe JSON subscription files directly from **Settings**.
- Paste any `youtube.com`, `youtu.be`, `shorts`, or `music.youtube.com` link into Search—or share it straight to **YT Floss**—to stream or download immediately.

---

## Tech Stack

| Layer | Libraries |
| :--- | :--- |
| **UI & Navigation** | Kotlin, Jetpack Compose, Material 3, Coil, AndroidX SplashScreen |
| **Media Playback** | AndroidX Media3 (ExoPlayer, HLS, DASH, OkHttp DataSource, MediaSessionService) |
| **Extraction & Downloads** | [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) `v0.26.5` · [youtubedl-android](https://github.com/yausername/youtubedl-android) `0.18.1` (`library` + `ffmpeg`) |
| **Community APIs** | [SponsorBlock](https://sponsor.ajay.app/) · [Return YouTube Dislike](https://returnyoutubedislike.com/) · [DeArrow](https://dearrow.ajay.app/) |
| **Persistence** | Room (`2.6.1`) · DataStore Preferences (`1.1.1`) · `kotlinx.serialization` |
| **CI/CD** | GitHub Actions (`android.yml` CI + `release.yml` signed tag releases) |

---

## Building Locally

### Prerequisites
- JDK 17+ (JDK 21 supported)
- Android SDK with Platform 35 (`ANDROID_HOME` configured)
- Gradle 8.8+ (or Android Studio Ladybug+)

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
git tag -a v0.2.0 -m "YT Floss v0.2.0"
git push origin v0.2.0
```

GitHub Actions automatically runs unit tests, builds minified signed ABI-split + universal APKs, generates `checksums.txt`, and publishes the release.

---

## Project Structure

```text
assets/
└── logo.png                         # App logo & README banner
app/src/main/java/io/github/ytfloss/
├── MainActivity.kt                  # Edge-to-edge host, PiP, URL intents, SAF import/export, app shell
├── YtFlossApplication.kt            # Dependency wiring & notification channels
├── data/
│   ├── community/                   # SponsorBlock, RYD, DeArrow APIs & NewPipe JSON codec
│   ├── db/                          # Room entities, DAOs, AppDatabase
│   ├── extractor/                   # OkHttpNewPipeDownloader, NewPipeEngine, YtDlpEngine, MediaRepository
│   ├── model/                       # Domain models & theme/engine enums
│   ├── playback/                    # Media3 PlaybackService
│   └── preferences/                 # DataStore SettingsRepository
├── ui/
│   ├── components/                  # Brand bar, filter chips, video cards, bottom nav, mini-player, DownloadSheet
│   ├── screens/                     # Home, Shorts, Music, Subs, Library, Playlists, Player, Search, Downloads, Channel, BucketList, Settings
│   ├── theme/                       # 7 Material 3 themes (OLED Black default)
│   └── viewmodel/                   # MainViewModel
└── util/                            # Formatters & YouTube URL parser
```

---

## Acknowledgments & License

- UI design inspired by [Flow-Tube/Flow](https://github.com/Flow-Tube/Flow).
- Built on [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor), [yt-dlp](https://github.com/yt-dlp/yt-dlp), [youtubedl-android](https://github.com/yausername/youtubedl-android), FFmpeg, AndroidX Media3, SponsorBlock, Return YouTube Dislike, and DeArrow.
- Licensed under the **GNU General Public License v3.0 (GPL-3.0)**.
