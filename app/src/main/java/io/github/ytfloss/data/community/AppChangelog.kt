package io.github.ytfloss.data.community

data class ChangelogEntry(
    val version: String,
    val title: String,
    val highlights: List<String>,
)

/**
 * Built-in offline changelog rendered in the Changelog dialog and referenced
 * alongside live GitHub release notes inside the update popup.
 */
object AppChangelog {
    val entries: List<ChangelogEntry> = listOf(
        ChangelogEntry(
            version = "v0.3.31",
            title = "Fluid Motion, Speed Ruler & Recap Card",
            highlights = listOf(
                "Replaced the playback speed dropdown with a ruler-style speed slider sheet (0.5x–2x in 0.05x steps, quick-snap chips, live accent readout, Cancel restores previous speed)",
                "Added spring pop & tilt Like micro-interactions in Video Player and Shorts (reduced-motion safe)",
                "Auto-centering filter/channel chips plus Latest / Popular / Oldest sort pills on channel pages",
                "Smooth ambient mood background crossfade in Music and an animated 3-bar sound-wave indicator on active mini-player playback",
                "Added a Taste Recap spotlight card with gradient border and animated interest strength bars",
            ),
        ),
        ChangelogEntry(
            version = "v0.3.30",
            title = "Player Power Controls, Timestamps & Auto-Chapters",
            highlights = listOf(
                "Clickable timestamps and web links inside video descriptions and comments (skips truncated URLs automatically)",
                "Auto-chapters generated from 3+ timestamp lines in descriptions when official chapters are unavailable",
                "Picture-in-Picture 'Audio' action to switch seamlessly to background audio-only playback without rebuffering",
                "Pinned & creator-hearted badges plus expandable long comments inside the comments sheet",
                "Desktop: hold Space / mouse for 2x speed, Theatre Mode (T), Next video (N), Command Palette (Ctrl+K), Sleep Timer, in-player comments, auto-resume on network drops, and next-video prefetching",
            ),
        ),
        ChangelogEntry(
            version = "v0.3.29",
            title = "Smarter On-Device Recommendations",
            highlights = listOf(
                "Replaced premature tap-time learning with real attention-aware watch ratios measured on switch, finish, or close (quick bounces now register as light skips)",
                "Fixed negative weight decay so skips and 'Not interested' feedback actually suppress unwanted creators and topics across sessions",
                "Added topic co-occurrence tracking so discovery searches only pair genuinely related interests (no more unrelated keyword mashups)",
                "Added upload freshness scoring, expanded clickbait/filler stop words, highest-priority source attribution during deduplication, and subscribed creator rotation",
                "Applied Taste Profile filtering (muted topics/channels & dismissed videos) and soft re-ranking to the 'All' home feed as well as 'For You'",
            ),
        ),
        ChangelogEntry(
            version = "v0.3.28",
            title = "Playback Reliability & Material 3 UI Polish",
            highlights = listOf(
                "Enabled ExoPlayer decoder fallback and smoother video joining so hardware codec hiccups recover gracefully instead of failing",
                "Applied consistent retry policies to progressive muxed streams and added automatic one-shot transient network retry (timeouts, drops, HTTP 5xx)",
                "Synced player playback speed cleanly per video, added crisp formatted speed pills (e.g. 1x, 1.25x, 2x), deeper overlay scrims, and subtle gesture haptics",
                "Upgraded bottom navigation, filter chips, Taste Profile banner, active chapters, and action pills to animated Material 3 primaryContainer roles across all 42 themes",
                "Added smooth animated feed shimmer placeholders, interpolated mini-player progress/buffer bars, LIVE badge dots, and crisp AMOLED-safe thumbnail borders",
            ),
        ),
        ChangelogEntry(
            version = "v0.3.27",
            title = "Stream Playback Hotfix",
            highlights = listOf(
                "Fixed 'Stream error: t31' crash in yt-dlp/NewPipe extraction caused by overly aggressive R8 shrinking rules",
                "Passed account cookies consistently to yt-dlp's fallback stream resolver and surfaced real error causes instead of swallowing them",
                "Added a helpful sign-in tip when YouTube returns LOGIN_REQUIRED / bot verification errors",
            ),
        ),
        ChangelogEntry(
            version = "v0.3.26",
            title = "Android APK Size Optimization",
            highlights = listOf(
                "Enabled DEX compression in APKs (cuts ~5.5 MB download size with zero feature loss)",
                "Tightened R8/ProGuard rules to strip unused non-YouTube extractors, redundant libraries, and unused locales/metadata",
                "Trimmed compile-time static archives, headers, docs, and Python test modules from bundled native ZIPs while keeping every runtime .so intact",
            ),
        ),
        ChangelogEntry(
            version = "v0.3.25",
            title = "Windows Desktop Release",
            highlights = listOf(
                "Launched YT Floss Desktop for Windows (x64) with NSIS installer and portable .exe",
                "Bundled yt-dlp and FFmpeg for out-of-the-box streaming (up to 4K via adaptive mux proxy) and video/audio downloads",
                "Added Flow-inspired desktop UI with mini-player, SponsorBlock auto-skip, Return YouTube Dislike, chapters, playlists, and on-device Taste Profile",
            ),
        ),
        ChangelogEntry(
            version = "v0.3.24",
            title = "Play Protect Compatibility Cleanup",
            highlights = listOf(
                "Removed aggressive R8 homoglyph dictionary obfuscation, class repackaging & source-file stripping that triggered Play Protect false positives",
                "Removed XOR-encoded anti-debug/anti-hook runtime scanner (AppGuard) while keeping transparent SHA-256 certificate verification in SignatureVerifier",
                "Removed aapt2 resource-name collapsing from release builds so APKs stay clean and verifiable",
                "Added mandatory update support: releases marked [MANDATORY] / [REQUIRED] or [MIN_VERSION: vX.Y.Z] show a non-dismissible update dialog (no Skip/Later) and override skipped tags",
            ),
        ),
        ChangelogEntry(
            version = "v0.3.23",
            title = "42 Proper Material 3 Themes (AMOLED, Dark & Light)",
            highlights = listOf(
                "Upgraded every theme to a complete opaque Material 3 palette (proper primaryContainer, secondary, tertiary, errorContainer, inverseSurface & 5 surface tiers — zero default purple leaks or translucent containers)",
                "Expanded from 29 to 42 curated themes: 7 AMOLED, 23 Dark & 12 Light (+YouTube Dark/Light, OLED Emerald/Violet, One Dark, Solarized Dark/Light, Everforest, Kanagawa, Cyberpunk, Espresso, Catppuccin Latte & Matcha)",
                "Added All / AMOLED / Dark / Light category filter chips and multi-swatch mini-card previews in Settings",
            ),
        ),
        ChangelogEntry(
            version = "v0.3.22",
            title = "Bug Fixes",
            highlights = listOf(
                "Fixed low-contrast text on dark backgrounds in the video player (channel name, chapter chips, and comments)",
                "Formatted ISO-8601 upload timestamps into readable dates",
                "Fixed bottom related videos overlapping the Android 3-button navigation bar in portrait player",
            ),
        ),
        ChangelogEntry(
            version = "v0.3.21",
            title = "App Icon Fix",
            highlights = listOf(
                "Fixed adaptive launcher icon reverting to the default Android icon after install",
                "Preserved PNG/XML extensions for launcher, monochrome, and splash drawables",
            ),
        ),
        ChangelogEntry(
            version = "v0.3.20",
            title = "On-Device Taste Profile & Multi-Source Feed",
            highlights = listOf(
                "Upgraded local recommendation engine with attention-aware learning (rewards deep watches, softens accidental skips), recency decay, and rare-word fixation protection",
                "Added weekday/weekend and time-of-day (Morning / Afternoon / Evening / Night) taste pattern buckets",
                "Multi-source \"For You\" feed blending subscribed creators, rotating topic discovery searches, regional trending, and fresh exploration with topic diversity interleaving",
                "New Taste Profile & Sources dashboard (tap Your Taste Profile in Library or Tune on For You) with Pause Learning (Deep Flow), source toggles, diversity slider, mute chips, export/import JSON, and reset",
                "Added \"Why this?\" score breakdown sheet and \"Not interested\" action inside video card menus",
            ),
        ),
        ChangelogEntry(
            version = "v0.3.19",
            title = "Bug Fixes",
            highlights = listOf(
                "Bug fixes",
            ),
        ),
        ChangelogEntry(
            version = "v0.3.18",
            title = "Download Fallback, Long VOD Playback & UI Polish",
            highlights = listOf(
                "Auto-fallback from NewPipe to yt-dlp + FFmpeg when no muxed video/direct audio stream is available (fixes failed HD/VOD downloads)",
                "Improved download progress: indeterminate bar with 'Preparing / fetching stream info…', 'Merging & finalizing…', monotonic progress, and --concurrent-fragments 4",
                "Fixed mini-player overlapping the Android 3-button navigation bar on sub-screens like Downloads",
                "Hardened long VOD playback: MergingMediaSource period/duration clipping, automatic cache-bypass & muxed fallback on runtime errors, and clearer root-cause diagnostics",
                "Fixed player error banner showing 'Try yt-dlp' while already on yt-dlp (now suggests 'Try NewPipe'), hid misleading '(video only)' labels when audio is auto-paired, and formatted YYYYMMDD upload dates",
            ),
        ),
        ChangelogEntry(
            version = "v0.3.17",
            title = "Account Sign-In & Session Expiry Crash Fix",
            highlights = listOf(
                "Fixed crash on account sign-in/sync when YouTube returned a logged-out response (Issue #1: uncaught IllegalStateException in fetchAccountPlaylists & fetchAccountProfile)",
                "Stopped account sync immediately on expired-session errors instead of firing redundant failed requests",
                "Sent multi-scheme SAPISIDHASH, SAPISID1PHASH & SAPISID3PHASH Authorization headers for InnerTube requests",
                "Waited for YouTube-scoped cookies (not accounts.google.com alone) before marking WebView sign-in ready, and exported https://youtube.com cookies too",
            ),
        ),
        ChangelogEntry(
            version = "v0.3.16",
            title = "Android 10 to Android 17 Support (API 29–37)",
            highlights = listOf(
                "Updated SDK range to Android 10 (minSdk 29) through Android 17 (compileSdk 37 / targetSdk 37)",
                "Upgraded build toolchain to AGP 9.1.1, Gradle 9.3.1, Kotlin 2.2.10 (built-in Kotlin), KSP 2.3.6 & Room 2.7.2",
                "Verified full MediaStore, POST_NOTIFICATIONS, READ_MEDIA_AUDIO, edge-to-edge, predictive back & PiP compatibility across API 29–37",
            ),
        ),
        ChangelogEntry(
            version = "v0.3.15",
            title = "Live DVR Backward/Forward & Stream Optimization",
            highlights = listOf(
                "Scrubbable Live DVR timeline with buffered segment track, live edge indicator, and behind-live countdown (e.g. GO LIVE -1:24)",
                "Quick live rewind/forward jump pills (-1m, -10s, +10s, +30s, LIVE) respecting DVR availability and snapping cleanly to the live edge",
                "Smart live-edge protection (disables 2x hold at live edge to prevent stalls; enables 2x catch-up when behind live; shows DVR off when disabled)",
                "Stream optimizations: explicit HTTP/2 multiplexing, faster 12s CDN failover, mixed-MIME/sample-rate ABR switching, and 6-retry HLS/DASH live policies",
            ),
        ),
        ChangelogEntry(
            version = "v0.3.14",
            title = "Automatic Crash Reports & Recovery Dialog",
            highlights = listOf(
                "Optional HTTPS webhook auto-send supporting Discord, Slack, ntfy.sh, or generic JSON collectors with deduplication & next-launch retry",
                "Automatic crash-recovery dialog on next launch with one-tap Send to GitHub, Copy, View All & Dismiss",
                "Automatic secret/cookie/signed-URL redaction before sending any crash report off-device or opening GitHub Issues",
                "Added Save, Test Webhook, Send Pending Now controls and Uploaded badges in Crash Reports",
            ),
        ),
        ChangelogEntry(
            version = "v0.3.13",
            title = "Background Playback, Music Tab & Crash Fix",
            highlights = listOf(
                "Fixed NullPointerException in ConcurrentHashMap when caching missing LRCLIB lyrics or DeArrow overrides",
                "Fixed background playback on Android 15 by registering the MediaSession with a persistent media notification and MediaController binding",
                "Added android:stopWithTask=\"false\" so active background audio keeps playing when swiping the app away",
                "Fixed the Music (and Shorts) tabs failing to load on open by wiring lazy tab loading, adding music_songs → videos search fallback, and adding a Retry empty state",
            ),
        ),
        ChangelogEntry(
            version = "v0.3.12",
            title = "21 Curated Material 3 Themes",
            highlights = listOf(
                "Expanded from 7 to 21 handcrafted themes: 17 dark (including 4 true-black AMOLED options) and 4 light themes",
                "New AMOLED themes: OLED Red, OLED Cyan, and OLED Gold alongside classic OLED Black",
                "New dark palettes: Amethyst, Dracula, Catppuccin Mocha, Nord, Gruvbox, Tokyo Night, Rosé Pine & Graphite",
                "New light palettes: Sepia, Frost Light & Sakura with automatic light/dark status bar icons",
                "Categorized All / Dark / Light theme filter chips with full theme names & descriptions in Settings",
            ),
        ),
        ChangelogEntry(
            version = "v0.3.11",
            title = "Update Popup, Changelog, Permissions & Background Reliability",
            highlights = listOf(
                "Automatic in-app Update Available popup with release notes, SHA-256 progress bar, Later & Skip controls",
                "Built-in Changelog viewer accessible from Settings & About YT Floss",
                "Live Install Unknown Apps permission card with one-tap Android Settings shortcut",
                "Added WAKE_LOCK permission & Battery Optimization shortcut for reliable screen-off background playback",
                "Fixed R8 keep rules and error formatting for the yt-dlp binary updater (no more cryptic t4.e errors)",
            ),
        ),
        ChangelogEntry(
            version = "v0.3.10",
            title = "Full YouTube Account Data Sync",
            highlights = listOf(
                "Syncs account profile name & @handle, Home recommendations (incl. lockupViewModel), and Watch History",
                "Syncs Subscribed Channels (FEchannels) into the Subs avatar bar & Subscriptions feed",
                "Syncs Watch Later, Liked Videos, Liked Music, and up to 20 saved custom playlists with 2-page pagination",
                "Detects expired sessions clearly & adds one-tap Sync YouTube Data Now in Library",
            ),
        ),
        ChangelogEntry(
            version = "v0.3.8",
            title = "Video / Stream Buffer & 256 MB Disk Cache",
            highlights = listOf(
                "4 RAM buffer presets: Data Saver, Balanced, High (2 min), and Max (5 min)",
                "Optional 256 MB LRU disk stream cache with live usage readout & Clear buffer button",
                "Live +XXs buf indicator pill & fixed hidden-controls re-buffering spinner",
            ),
        ),
        ChangelogEntry(
            version = "v0.3.7",
            title = "BloomeeTunes-Inspired Music Upgrade",
            highlights = listOf(
                "Built-in Equalizer & Bass Boost (7 presets + custom per-band tuning)",
                "Crossfade transitions, Local device music scanner, and dynamic album-art gradient UI",
                "Karaoke synced lyrics with manual timing offset, Smart Replace & optional Last.fm scrobbling",
            ),
        ),
        ChangelogEntry(
            version = "v0.3.6",
            title = "Optional Google / YouTube Sign-In & Cookies",
            highlights = listOf(
                "Isolated HTTPS-only Google WebView sign-in and Netscape/JSON/header cookie import",
                "AES-256-GCM Android Keystore encryption inside noBackupFilesDir",
            ),
        ),
        ChangelogEntry(
            version = "v0.3.5",
            title = "Hardening, Crash Reports, About & Strict V1+V2+V3 Signing",
            highlights = listOf(
                "Local-only Crash Reports screen, About YT Floss screen & verified SHA-256 APK updates",
                "Auto-PiP with remote actions, HomeFeedCache, codec/caption preferences & paged search",
                "Strict V1 + V2 + V3 APK Signature Scheme verification on every release",
            ),
        ),
    )

    fun formatMarkdown(entry: ChangelogEntry): String = buildString {
        appendLine("${entry.version} — ${entry.title}")
        entry.highlights.forEach { appendLine("• $it") }
    }.trim()
}
