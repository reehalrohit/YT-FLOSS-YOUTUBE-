'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');

const { THEMES, getThemeById } = require('../src/main/themes');
const {
  formatDuration,
  formatCount,
  formatViews,
  formatUploadDate,
  extractVideoId,
  isSafeHttpUrl,
  parseYtDlpProgress,
  sanitizeFileName,
} = require('../src/main/formatters');
const { AppStore } = require('../src/main/store');
const { selectStreams, normalizeEntry } = require('../src/main/ytdlp');
const { compareVersions } = require('../src/main/communityApis');

test('themes match 29 curated palettes (21 dark, 8 light) with unique ids and labels', () => {
  assert.equal(THEMES.length, 29);
  assert.equal(THEMES.filter((t) => !t.isLight).length, 21);
  assert.equal(THEMES.filter((t) => t.isLight).length, 8);
  assert.equal(new Set(THEMES.map((t) => t.id)).size, 29);
  assert.equal(new Set(THEMES.map((t) => t.label)).size, 29);
  for (const t of THEMES) {
    assert.match(t.background, /^#[0-9A-Fa-f]{6}$/);
    assert.match(t.primary, /^#[0-9A-Fa-f]{6}$/);
    assert.notEqual(t.background, t.onBackground);
  }
  assert.equal(getThemeById('oled_rose').label, 'OLED Rose');
  assert.equal(getThemeById('nonexistent').id, 'oled_black');
});

test('formatters handle durations, counts, YYYYMMDD, and ISO-8601 timestamps', () => {
  assert.equal(formatDuration(95), '1:35');
  assert.equal(formatDuration(3661), '1:01:01');
  assert.equal(formatCount(1500), '1.5K');
  assert.equal(formatViews(2400000), '2.4M views');
  assert.equal(formatUploadDate('20261126'), 'Nov 26, 2026');
  assert.equal(formatUploadDate('2026-11-26T06:00:07-08:00'), 'Nov 26, 2026');
  assert.equal(formatUploadDate('2026-11-26'), 'Nov 26, 2026');
  assert.equal(formatUploadDate('2 days ago'), '2 days ago');
  assert.equal(sanitizeFileName('Hello: World? /Test*'), 'Hello_ World_ _Test_');
});

test('extractVideoId and isSafeHttpUrl validate URLs safely', () => {
  assert.equal(extractVideoId('dQw4w9WgXcQ'), 'dQw4w9WgXcQ');
  assert.equal(extractVideoId('https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=12s'), 'dQw4w9WgXcQ');
  assert.equal(extractVideoId('https://youtu.be/dQw4w9WgXcQ'), 'dQw4w9WgXcQ');
  assert.equal(extractVideoId('https://www.youtube.com/shorts/dQw4w9WgXcQ'), 'dQw4w9WgXcQ');
  assert.equal(isSafeHttpUrl('https://github.com/reehalrohit/YT-FLOSS-YOUTUBE-'), true);
  assert.equal(isSafeHttpUrl('javascript:alert(1)'), false);
  assert.equal(isSafeHttpUrl('file:///etc/passwd'), false);
});

test('parseYtDlpProgress extracts download percentage, speed, ETA, merge, and destination', () => {
  const dl = parseYtDlpProgress('[download]  42.5% of ~ 58.10MiB at 4.12MiB/s ETA 00:08');
  assert.equal(dl.phase, 'downloading');
  assert.equal(dl.percent, 42.5);
  assert.equal(dl.speedText, '4.12MiB/s');
  assert.equal(dl.etaText, '00:08');

  const merge = parseYtDlpProgress('[Merger] Merging formats into "C:\\Downloads\\video.mp4"');
  assert.equal(merge.phase, 'merging');
  assert.equal(merge.percent, 99);

  const dest = parseYtDlpProgress('[download] Destination: C:\\Downloads\\video.mp4');
  assert.equal(dest.phase, 'destination');
  assert.equal(dest.path, 'C:\\Downloads\\video.mp4');
});

test('selectStreams prefers muxed mp4 and separates adaptive HD video + audio', () => {
  const streams = selectStreams([
    { format_id: '18', ext: 'mp4', height: 360, vcodec: 'avc1', acodec: 'mp4a', protocol: 'https', url: 'https://cdn/360.mp4' },
    { format_id: '22', ext: 'mp4', height: 720, vcodec: 'avc1', acodec: 'mp4a', protocol: 'https', url: 'https://cdn/720.mp4' },
    { format_id: '137', ext: 'mp4', height: 1080, vcodec: 'avc1', acodec: 'none', protocol: 'https', url: 'https://cdn/1080v.mp4' },
    { format_id: '140', ext: 'm4a', abr: 128, vcodec: 'none', acodec: 'mp4a', protocol: 'https', url: 'https://cdn/audio.m4a' },
  ]);
  assert.equal(streams.directVideoUrl, 'https://cdn/720.mp4');
  assert.equal(streams.directAudioUrl, 'https://cdn/audio.m4a');
  assert.equal(streams.qualities[0].label, '1080p');
  assert.equal(streams.qualities[0].isMuxed, false);
  assert.equal(streams.qualities[1].label, '720p');
  assert.equal(streams.qualities[1].isMuxed, true);

  const norm = normalizeEntry({ id: 'dQw4w9WgXcQ', title: 'Demo', uploader: 'Chan', upload_date: '20261201', duration: 180 });
  assert.equal(norm.uploadDate, 'Dec 1, 2026');
  assert.equal(norm.isShort, false);
});

test('AppStore persists taste profile, enforces diversity interleaving, and supports backup/reset', () => {
  const tmpFile = path.join(os.tmpdir(), `yt-floss-test-${Date.now()}.json`);
  try {
    const store = new AppStore(tmpFile);
    store.recordWatch({ id: 'aaaaaaaaaaa', title: 'Rust Systems Programming Tutorial', channelName: 'CreatorA' }, 90, 100);
    store.recordWatch({ id: 'bbbbbbbbbbb', title: 'Rust Async Deep Dive', channelName: 'CreatorA' }, 90, 100);
    store.recordWatch({ id: 'ccccccccccc', title: 'Kotlin Compose Tips', channelName: 'CreatorB' }, 90, 100);

    const summary = store.getTopProfileSummary();
    assert.ok(summary.topics.some((t) => t.name === 'rust'));
    assert.ok(summary.channels.some((c) => c.name === 'CreatorA'));

    const ranked = store.rankVideos([
      { id: '11111111111', title: 'Rust One', channelName: 'CreatorA' },
      { id: '22222222222', title: 'Rust Two', channelName: 'CreatorA' },
      { id: '33333333333', title: 'Kotlin Three', channelName: 'CreatorB' },
    ]);
    assert.notEqual(ranked[0].channelName, ranked[1].channelName);

    const backup = store.exportBackupJson();
    store.resetTasteProfile();
    assert.equal(store.getTopProfileSummary().topics.length, 0);
    store.importBackupJson(backup);
    assert.ok(store.getTopProfileSummary().topics.some((t) => t.name === 'rust'));
  } finally {
    fs.rmSync(tmpFile, { force: true });
  }
});

test('compareVersions compares semver release tags accurately', () => {
  assert.equal(compareVersions('v0.3.24', '0.3.23'), 1);
  assert.equal(compareVersions('v0.3.23', '0.3.23'), 0);
  assert.equal(compareVersions('v0.3.22', '0.3.23'), -1);
});

test('CookieStore parses Netscape, JSON, and Cookie header inputs and enforces domain allowlist', () => {
  const {
    CookieStore,
    parseAnyCookieInput,
    isAllowedCookieDomain,
    buildAuthorizationHeader,
    toNetscapeFormat,
  } = require('../src/main/cookieStore');

  const netscape = [
    '# Netscape HTTP Cookie File',
    '.youtube.com\tTRUE\t/\tTRUE\t1893456000\tSAPISID\tabc123',
    '.evil.example\tTRUE\t/\tTRUE\t1893456000\tSESSION\tstealme',
    '#HttpOnly_.google.com\tTRUE\t/\tTRUE\t1893456000\tSID\tsidval',
  ].join('\n');
  assert.equal(parseAnyCookieInput(netscape).length, 3);
  assert.equal(isAllowedCookieDomain('.youtube.com'), true);
  assert.equal(isAllowedCookieDomain('.evil.example'), false);

  const jsonRaw = JSON.stringify([
    { domain: '.youtube.com', path: '/', name: '__Secure-3PAPISID', value: 'secval', secure: true, expirationDate: 1893456000 },
  ]);
  assert.equal(parseAnyCookieInput(jsonRaw).length, 1);
  assert.equal(parseAnyCookieInput('Cookie: SAPISID=xyz; LOGIN_INFO=ok').length, 2);

  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'yt-floss-cookie-'));
  try {
    const cs = new CookieStore(tmpDir, null);
    const st = cs.saveFromRawInput(netscape, 'Test Import');
    assert.equal(st.isSignedIn, true);
    assert.equal(st.cookieCount, 2);
    assert.doesNotMatch(cs.toString(), /abc123|sidval/);

    const auth = buildAuthorizationHeader(cs.cookies, 'https://www.youtube.com', 1700000000);
    assert.match(auth, /^SAPISIDHASH 1700000000_[0-9a-f]{40}$/);
    assert.match(toNetscapeFormat(cs.cookies), /SAPISID\tabc123/);
    assert.ok(fs.existsSync(cs.getRuntimeCookiesFile()));

    cs.setProfile({ name: 'Rohit', handle: '@rohit', avatarUrl: 'https://yt3.ggpht.com/a.jpg' });
    const reloaded = new CookieStore(tmpDir, null);
    assert.equal(reloaded.getAccountState().isSignedIn, true);
    assert.equal(reloaded.getAccountState().profile.name, 'Rohit');

    reloaded.clear();
    assert.equal(reloaded.getAccountState().isSignedIn, false);
    assert.equal(reloaded.getRuntimeCookiesFile(), null);
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('InnerTube parsers extract profile, videos, channels, playlists, and loggedOut state', () => {
  const {
    isLoggedOutResponse,
    parseAccountProfile,
    parseVideos,
    parseChannels,
    parsePlaylists,
    extractContinuationToken,
  } = require('../src/main/innerTube');

  assert.equal(isLoggedOutResponse({ responseContext: { mainAppWebResponseContext: { loggedOut: true } } }), true);
  assert.equal(isLoggedOutResponse({ responseContext: { serviceTrackingParams: [{ params: [{ key: 'logged_in', value: '0' }] }] } }), true);
  assert.equal(isLoggedOutResponse({ responseContext: { mainAppWebResponseContext: { loggedOut: false } } }), false);

  const profile = parseAccountProfile({
    activeAccountHeaderRenderer: {
      accountName: { simpleText: 'Alex' },
      channelHandle: { simpleText: '@alex' },
      accountPhoto: { thumbnails: [{ url: '//yt3.ggpht.com/small.jpg' }, { url: '//yt3.ggpht.com/big.jpg' }] },
    },
  });
  assert.equal(profile.name, 'Alex');
  assert.equal(profile.handle, '@alex');
  assert.equal(profile.avatarUrl, 'https://yt3.ggpht.com/big.jpg');

  const vids = parseVideos({
    videoRenderer: {
      videoId: 'dQw4w9WgXcQ',
      title: { runs: [{ text: 'Demo Video' }] },
      ownerText: { runs: [{ text: 'Demo Channel', navigationEndpoint: { browseEndpoint: { canonicalBaseUrl: '/@demo' } } }] },
      lengthText: { simpleText: '3:33' },
      viewCountText: { simpleText: '1.2M views' },
      publishedTimeText: { simpleText: '2 days ago' },
    },
  });
  assert.equal(vids.length, 1);
  assert.equal(vids[0].durationSeconds, 213);
  assert.equal(vids[0].channelUrl, 'https://www.youtube.com/@demo');

  const channels = parseChannels({
    channelRenderer: {
      channelId: 'UC123',
      title: { simpleText: 'Creator One' },
      navigationEndpoint: { browseEndpoint: { canonicalBaseUrl: '/@creator1' } },
    },
  });
  assert.equal(channels.length, 1);
  assert.equal(channels[0].channelName, 'Creator One');

  const pls = parsePlaylists({
    playlistRenderer: { playlistId: 'PL_CUSTOM_1', title: { simpleText: 'Coding' }, videoCount: '12' },
    gridPlaylistRenderer: { playlistId: 'WL', title: { simpleText: 'Watch Later' } },
  });
  assert.equal(pls.length, 1);
  assert.equal(pls[0].playlistId, 'PL_CUSTOM_1');

  assert.equal(
    extractContinuationToken({ continuationItemRenderer: { continuationEndpoint: { continuationCommand: { token: 'TOK_1' } } } }),
    'TOK_1',
  );
});

test('AppStore mergeSyncedData keeps local items and merges synced YouTube data', () => {
  const tmpFile = path.join(os.tmpdir(), `yt-floss-sync-${Date.now()}.json`);
  try {
    const store = new AppStore(tmpFile);
    store.toggleWatchLater({ id: 'local111111', title: 'Local Video', channelName: 'LocalCh' });
    store.mergeSyncedData({
      subscriptions: [{ channelName: 'SyncedCh', channelUrl: 'https://www.youtube.com/@synced' }],
      watchLater: [{ id: 'remote22222', title: 'Remote WL', channelName: 'SyncedCh' }],
      likedVideos: [{ id: 'liked333333', title: 'Liked One', channelName: 'SyncedCh' }],
      playlists: [{ playlistId: 'PL123', title: 'Favs', videos: [{ id: 'plvid444444', title: 'Fav Vid', channelName: 'SyncedCh' }] }],
    });
    assert.equal(store.getState().subscriptions.length, 1);
    assert.equal(store.getState().watchLater.length, 2);
    assert.equal(store.getState().likedVideos.length, 1);
    assert.equal(store.getState().playlists[0].videos.length, 1);
  } finally {
    fs.rmSync(tmpFile, { force: true });
  }
});

test('renderer adheres to CSP and avoids innerHTML sinks', () => {
  const html = fs.readFileSync(path.join(__dirname, '..', 'src', 'renderer', 'index.html'), 'utf8');
  const js = fs.readFileSync(path.join(__dirname, '..', 'src', 'renderer', 'app.js'), 'utf8');
  assert.match(html, /Content-Security-Policy/);
  assert.match(html, /name="color-scheme" content="light dark"/);
  assert.doesNotMatch(js, /\.innerHTML\s*=/);
  assert.doesNotMatch(js, /\.outerHTML\s*=/);
  assert.doesNotMatch(js, /document\.write\s*\(/);
  assert.ok(fs.existsSync(path.join(__dirname, '..', 'assets', 'icon.ico')));
  assert.ok(fs.existsSync(path.join(__dirname, '..', 'assets', 'icon.png')));
});

test('resolveWithFallback honors auto, newpipe, and ytdlp engine modes', async () => {
  const { resolveWithFallback } = require('../src/main/newpipe');
  const npOk = { directVideoUrl: 'https://cdn/np.mp4', resolvedBy: 'newpipe' };
  const ytOk = { directVideoUrl: 'https://cdn/yt.mp4', resolvedBy: 'ytdlp' };

  // auto prefers NewPipe when playable
  const autoNp = await resolveWithFallback('auto', async () => npOk, async () => { throw new Error('should not call'); });
  assert.equal(autoNp.resolvedBy, 'newpipe');

  // auto falls back to yt-dlp when NewPipe throws
  const autoFb = await resolveWithFallback('auto', async () => { throw new Error('np down'); }, async () => ytOk);
  assert.equal(autoFb.resolvedBy, 'ytdlp');

  // auto falls back to yt-dlp when NewPipe returns non-playable info
  const autoEmpty = await resolveWithFallback('auto', async () => ({ qualities: [] }), async () => ytOk);
  assert.equal(autoEmpty.resolvedBy, 'ytdlp');

  // newpipe mode surfaces real error without calling yt-dlp
  let ytCalled = false;
  await assert.rejects(
    () => resolveWithFallback('newpipe', async () => { throw new Error('np boom'); }, async () => { ytCalled = true; return ytOk; }),
    /np boom/,
  );
  assert.equal(ytCalled, false);

  // ytdlp mode prefers yt-dlp and falls back to NewPipe if yt-dlp fails
  const ytFirst = await resolveWithFallback('ytdlp', async () => { throw new Error('should not call'); }, async () => ytOk);
  assert.equal(ytFirst.resolvedBy, 'ytdlp');
  const ytFb = await resolveWithFallback('ytdlp', async () => npOk, async () => { throw new Error('yt fail'); });
  assert.equal(ytFb.resolvedBy, 'newpipe');
});

test('NewPipeClient handles NDJSON responses and defaults streamEngine to auto', async () => {
  const { NewPipeClient } = require('../src/main/newpipe');
  const client = new NewPipeClient();

  const resolved = await new Promise((resolve, reject) => {
    const timer = setTimeout(() => reject(new Error('timeout')), 1000);
    client.pending.set('np_1', { resolve, reject, timer });
    client._handleLine('not json debug line');
    client._handleLine(JSON.stringify({ id: 'np_1', ok: true, data: { version: 'v0.26.5' } }));
  });
  assert.equal(resolved.version, 'v0.26.5');
  assert.equal(client.pending.size, 0);

  await assert.rejects(
    () => new Promise((resolve, reject) => {
      const timer = setTimeout(() => reject(new Error('timeout')), 1000);
      client.pending.set('np_2', { resolve, reject, timer });
      client._handleLine(JSON.stringify({ id: 'np_2', ok: false, error: 'rate limited' }));
    }),
    /rate limited/,
  );

  const tmpFile = path.join(os.tmpdir(), `yt-floss-engine-${Date.now()}.json`);
  try {
    const store = new AppStore(tmpFile);
    assert.equal(store.getState().settings.streamEngine, 'auto');
    store.updateSettings({ streamEngine: 'newpipe' });
    assert.equal(store.getState().settings.streamEngine, 'newpipe');
  } finally {
    fs.rmSync(tmpFile, { force: true });
  }

  assert.ok(fs.existsSync(path.join(__dirname, '..', 'newpipe-bridge', 'settings.gradle.kts')));
  assert.ok(fs.existsSync(path.join(__dirname, '..', 'newpipe-bridge', 'build.gradle.kts')));
  assert.ok(fs.existsSync(path.join(__dirname, '..', 'newpipe-bridge', 'src', 'main', 'java', 'io', 'github', 'ytfloss', 'bridge', 'NewPipeBridge.java')));
});

test('rich text links, timestamps, auto-chapters, sleep countdown, and command palette helpers work safely', () => {
  const {
    parseTimestampSeconds,
    parseLinkSegments,
    parseDescriptionChapters,
    formatSleepCountdown,
    filterPaletteCommands,
  } = require('../src/main/formatters');

  assert.equal(parseTimestampSeconds('0:00'), 0);
  assert.equal(parseTimestampSeconds('1:35'), 95);
  assert.equal(parseTimestampSeconds('1:02:05'), 3725);
  assert.equal(parseTimestampSeconds('1:65'), null);
  assert.equal(parseTimestampSeconds('abc'), null);

  const segs = parseLinkSegments('See https://example.com/a, skip https://example.com/cut... jump 1:20 or 99:00.', 600);
  const urlSegs = segs.filter((s) => s.type === 'url');
  const timeSegs = segs.filter((s) => s.type === 'time');
  assert.equal(urlSegs.length, 1);
  assert.equal(urlSegs[0].value, 'https://example.com/a');
  assert.equal(timeSegs.length, 1);
  assert.equal(timeSegs[0].seconds, 80);

  const chapters = parseDescriptionChapters('0:00 Intro\n1:45 - Setup\nDemo 4:10\n99:00 Out of range', 600);
  assert.equal(chapters.length, 3);
  assert.deepEqual(chapters.map((c) => c.start), [0, 105, 250]);
  assert.equal(chapters[0].title, 'Intro');
  assert.equal(chapters[1].title, 'Setup');
  assert.equal(chapters[2].title, 'Demo');
  assert.equal(parseDescriptionChapters('0:00 One\n1:00 Two').length, 0);

  assert.equal(formatSleepCountdown(125000), '2:05');
  assert.equal(formatSleepCountdown(0), '');

  const cmds = [
    { label: 'Toggle Theatre Mode', group: 'Player', keywords: 'wide T' },
    { label: 'Engine: NewPipe Extractor', group: 'Streaming', keywords: 'java' },
  ];
  assert.equal(filterPaletteCommands(cmds, 'theatre wide').length, 1);
  assert.equal(filterPaletteCommands(cmds, 'newpipe').length, 1);
  assert.equal(filterPaletteCommands(cmds, 'nonexistent').length, 0);
});

test('open-ui channel sort, speed ruler snap, and reduced-motion UI hooks work cleanly', () => {
  const { sortChannelVideos, snapSpeed } = require('../src/main/formatters');
  const vids = [
    { id: '1', viewCount: 100 },
    { id: '2', viewCount: 5000 },
    { id: '3', viewCount: 400 },
  ];
  assert.deepEqual(sortChannelVideos(vids, 'latest').map((v) => v.id), ['1', '2', '3']);
  assert.deepEqual(sortChannelVideos(vids, 'popular').map((v) => v.id), ['2', '3', '1']);
  assert.deepEqual(sortChannelVideos(vids, 'oldest').map((v) => v.id), ['3', '2', '1']);

  assert.equal(snapSpeed(0.1), 0.5);
  assert.equal(snapSpeed(3.5), 2.0);
  assert.equal(snapSpeed(1.23), 1.25);
  assert.equal(snapSpeed(1.0), 1.0);

  const html = fs.readFileSync(path.join(__dirname, '..', 'src', 'renderer', 'index.html'), 'utf8');
  const css = fs.readFileSync(path.join(__dirname, '..', 'src', 'renderer', 'styles.css'), 'utf8');
  assert.match(html, /id="speedDialog"/);
  assert.match(html, /id="miniWave"/);
  assert.match(css, /prefers-reduced-motion:\s*reduce/);
  assert.match(css, /\.like-pop/);
  assert.match(css, /\.recap-card/);
});



