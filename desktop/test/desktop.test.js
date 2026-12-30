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
