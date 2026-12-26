# YT Floss

An open-source, privacy-respecting Android YouTube client inspired by the minimalist AMOLED interface of [Flow-Tube/Flow](https://github.com/Flow-Tube/Flow), powered by a **dual extraction & download engine** combining **NewPipeExtractor** and **yt-dlp (+ FFmpeg)**.

## Highlights

- **Flow-inspired AMOLED UI (Jetpack Compose + Material 3)**
  - Pure OLED Black default theme plus 6 additional palettes (`Dark Slate`, `Ocean Blue`, `Crimson Dark`, `Forest Night`, `Sunset Ember`, `Clean Light`).
  - 5-tab bottom navigation (`Home`, `Shorts`, `Music`, `Subs`, `Library`) with rounded capsule active indicators and a persistent floating mini-player.
  - Full-width rounded video cards, bordered pill filter chips, horizontal **Continue Watching** shelf, quick-access circular subscription avatars, vertical-paging Shorts feed, Music Hub, and Library overview cards.
- **Dual Extraction & Streaming Engine**
  - **Auto mode** (default): resolves fast via **NewPipeExtractor (`v0.26.5`)** and automatically falls back to **yt-dlp (`youtubedl-android 0.18.1`)** if extraction fails.
  - Manual engine switching right from the video player bar or Settings (`Auto`, `NewPipe`, `yt-dlp`).
  - AndroidX **Media3 (ExoPlayer)** playback with quality selection, playback speed (`0.5x–2.0x`), Picture-in-Picture (PiP), background playback service, chapters, and auto-play next.
- **Dual Download Engine**
  - **yt-dlp + FFmpeg**: high-resolution adaptive video merging (up to `2160p`), `M4A`/`MP3 320k` audio extraction, and optional embedded English subtitles.
  - **NewPipe Direct**: lightweight HTTP download for direct muxed/audio streams without spawning Python.
  - Live progress bars, ETA, cancel/remove controls, and in-app **yt-dlp binary updater** in Settings.
- **Local-First Privacy & Community Features**
  - No Google account, no ads, no analytics, no telemetry.
  - **SponsorBlock** auto-skip, **Return YouTube Dislike**, and **DeArrow** titles/thumbnails (each toggleable in Settings).
  - **Custom local playlists** (create, add/remove videos, delete) via Library → Playlists and Player → Save.
  - **NewPipe subscription JSON import & export** (standard backup format).
  - Watch history, resume positions, subscriptions, Watch Later, Liked videos, Liked music, Saved Shorts, and download queue all live locally in **Room**.
  - Paste any `youtube.com`, `youtu.be`, `shorts`, or `music.youtube.com` link into Search or share it directly to **YT Floss** to stream or download.

## Tech Stack

| Layer | Libraries |
| --- | --- |
| UI & Navigation | Kotlin, Jetpack Compose, Material 3, Coil, AndroidX SplashScreen |
| Playback | AndroidX Media3 (ExoPlayer, HLS, DASH, OkHttp DataSource, MediaSessionService) |
| Extraction & Download | [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) `v0.26.5` + [youtubedl-android](https://github.com/yausername/youtubedl-android) `0.18.1` (`library` + `ffmpeg`) |
| Persistence | Room (`2.6.1`) + DataStore Preferences (`1.1.1`) |

## Building Locally

### Prerequisites
- JDK 17+ (JDK 21 supported)
- Android SDK with Platform 35 (`ANDROID_HOME` configured)
- Gradle 8.8+ (or Android Studio Ladybug+)

### Build & Test Commands

```bash
gradle testDebugUnitTest assembleDebug
```

For a signed release build:

```bash
KEYSTORE_PATH=/path/to/yt-floss-release.jks \
KEYSTORE_PASSWORD=... \
KEY_ALIAS=ytfloss \
KEY_PASSWORD=... \
gradle assembleRelease
```

ABI-split APKs (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`, and `universal`) are output to:

```text
app/build/outputs/apk/release/
```

## Releases & Verifying Authenticity

Pushing a version tag (e.g. `git tag v0.1.0 && git push origin v0.1.0`) or running the **Release Signed APKs** workflow manually publishes signed ABI-split and universal APKs along with `checksums.txt`.

**Release Certificate SHA-256 Fingerprint:**
`6E:02:D4:F3:DE:16:7F:64:6F:01:49:83:85:62:EC:83:0B:1B:06:DC:38:5C:38:8F:0A:9E:77:56:BC:22:8E:04`

## Project Structure

```text
app/src/main/java/io/github/ytfloss/
├── MainActivity.kt                  # Edge-to-edge host, PiP, URL intents, app shell
├── YtFlossApplication.kt            # Dependency wiring & notification channels
├── data/
│   ├── db/                          # Room entities, DAOs, AppDatabase
│   ├── extractor/                   # OkHttpNewPipeDownloader, NewPipeEngine, YtDlpEngine, MediaRepository
│   ├── model/                       # Domain models & theme/engine enums
│   ├── playback/                    # Media3 PlaybackService
│   └── preferences/                 # DataStore SettingsRepository
├── ui/
│   ├── components/                  # Flow brand bar, filter chips, video cards, bottom nav, mini-player, DownloadSheet
│   ├── screens/                     # Home, Shorts, Music, Subs, Library, Player, Search, Downloads, Channel, BucketList, Settings
│   ├── theme/                       # 7 Material 3 themes (OLED Black default)
│   └── viewmodel/                   # MainViewModel
└── util/                            # Formatters & YouTube URL parser
```

## Acknowledgments & License

- UI design inspired by [Flow-Tube/Flow](https://github.com/Flow-Tube/Flow).
- Powered by [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor), [yt-dlp](https://github.com/yt-dlp/yt-dlp), [youtubedl-android](https://github.com/yausername/youtubedl-android), FFmpeg, and AndroidX Media3.
- Distributed under the **GNU General Public License v3.0 (GPL-3.0)** — compatible with Flow, NewPipeExtractor, and youtubedl-android.
