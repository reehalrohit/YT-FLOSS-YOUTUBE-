'use strict';

const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');

const STOP_WORDS = new Set([
  'the', 'and', 'for', 'with', 'that', 'this', 'from', 'your', 'about', 'have', 'will',
  'what', 'when', 'where', 'which', 'how', 'why', 'who', 'into', 'over', 'after', 'before',
  'official', 'video', 'full', 'live', 'new', 'part', 'episode', 'ep', 'ft', 'feat',
  '2024', '2025', '2026', '2027', 'hd', '4k', '1080p', 'shorts', 'short',
]);

const DEFAULT_SETTINGS = {
  themeId: 'oled_black',
  region: 'US',
  defaultQuality: '720',
  autoSkipSponsor: true,
  showRydDislikes: true,
  hideShorts: false,
  pauseLearning: false,
  diversity: 0.35,
  downloadDir: path.join(os.homedir(), 'Downloads', 'YT Floss'),
  audioFormat: 'mp3',
  downloadSubtitles: false,
  sidebarCollapsed: false,
  useAccountCookies: true,
  streamEngine: 'auto',
};

const TOPIC_HALF_LIFE_MS = 21 * 24 * 60 * 60 * 1000;
const SEARCH_HALF_LIFE_MS = 10 * 24 * 60 * 60 * 1000;

function createEmptyState() {
  return {
    version: 1,
    settings: { ...DEFAULT_SETTINGS },
    subscriptions: [], // { channelName, channelUrl, channelAvatarUrl, addedAt }
    watchHistory: [], // { ...video, watchedAt, progressSeconds, durationSeconds }
    watchLater: [], // video[]
    likedVideos: [], // video[]
    playlists: [], // { id, name, videos: [] }
    downloads: [], // { id, title, channelName, filePath, mode, quality, status, sizeText, createdAt }
    hiddenVideos: [], // videoId[]
    mutedChannels: [], // channelName[]
    searchHistory: [], // { query, ts }[]
    tasteProfile: {
      topics: {}, // token -> { score, lastTs }
      channels: {}, // channel -> { score, lastTs }
      timeBuckets: {}, // "weekday_evening" -> { topic -> score }
    },
  };
}

function decayScore(entry, now, halfLifeMs) {
  if (!entry || !entry.score) return 0;
  const age = Math.max(0, now - (entry.lastTs || now));
  return entry.score * Math.pow(0.5, age / halfLifeMs);
}

function tokenize(text) {
  return String(text || '')
    .toLowerCase()
    .replace(/[^a-z0-9\s]/g, ' ')
    .split(/\s+/)
    .filter((w) => w.length >= 3 && !STOP_WORDS.has(w) && !/^\d+$/.test(w))
    .slice(0, 12);
}

function getTimeBucket(ts = Date.now()) {
  const d = new Date(ts);
  const day = d.getDay();
  const kind = day === 0 || day === 6 ? 'weekend' : 'weekday';
  const h = d.getHours();
  let slot = 'night';
  if (h >= 5 && h < 12) slot = 'morning';
  else if (h >= 12 && h < 17) slot = 'afternoon';
  else if (h >= 17 && h < 22) slot = 'evening';
  return `${kind}_${slot}`;
}

class AppStore {
  constructor(filePath) {
    this.filePath = filePath;
    this.state = createEmptyState();
    this.load();
  }

  load() {
    if (!this.filePath) return;
    try {
      if (fs.existsSync(this.filePath)) {
        const parsed = JSON.parse(fs.readFileSync(this.filePath, 'utf8'));
        const empty = createEmptyState();
        this.state = {
          ...empty,
          ...parsed,
          settings: { ...empty.settings, ...(parsed.settings || {}) },
          tasteProfile: {
            ...empty.tasteProfile,
            ...(parsed.tasteProfile || {}),
            topics: (parsed.tasteProfile && parsed.tasteProfile.topics) || {},
            channels: (parsed.tasteProfile && parsed.tasteProfile.channels) || {},
            timeBuckets: (parsed.tasteProfile && parsed.tasteProfile.timeBuckets) || {},
          },
        };
      }
    } catch {
      this.state = createEmptyState();
    }
  }

  save() {
    if (!this.filePath) return;
    try {
      fs.mkdirSync(path.dirname(this.filePath), { recursive: true });
      const tmp = `${this.filePath}.tmp`;
      fs.writeFileSync(tmp, JSON.stringify(this.state, null, 2), 'utf8');
      fs.renameSync(tmp, this.filePath);
    } catch {
      // ignore write errors in restricted environments
    }
  }

  getState() {
    return this.state;
  }

  updateSettings(patch) {
    this.state.settings = { ...this.state.settings, ...(patch || {}) };
    this.save();
    return this.state.settings;
  }

  toggleSubscription(channel) {
    const url = String(channel.channelUrl || '').trim();
    const name = String(channel.channelName || '').trim();
    const idx = this.state.subscriptions.findIndex(
      (s) => (url && s.channelUrl === url) || (!url && s.channelName === name),
    );
    let subscribed = false;
    if (idx >= 0) {
      this.state.subscriptions.splice(idx, 1);
    } else if (name || url) {
      this.state.subscriptions.unshift({
        channelName: name || 'Channel',
        channelUrl: url,
        channelAvatarUrl: channel.channelAvatarUrl || '',
        addedAt: Date.now(),
      });
      subscribed = true;
      if (!this.state.settings.pauseLearning && name) {
        this._bumpChannel(name, 3.0);
      }
    }
    this.save();
    return { subscribed, subscriptions: this.state.subscriptions };
  }

  toggleWatchLater(video) {
    const idx = this.state.watchLater.findIndex((v) => v.id === video.id);
    let saved = false;
    if (idx >= 0) {
      this.state.watchLater.splice(idx, 1);
    } else {
      this.state.watchLater.unshift({ ...video, savedAt: Date.now() });
      saved = true;
      this.recordSignal(video, 1.5);
    }
    this.save();
    return { saved, watchLater: this.state.watchLater };
  }

  toggleLike(video) {
    const idx = this.state.likedVideos.findIndex((v) => v.id === video.id);
    let liked = false;
    if (idx >= 0) {
      this.state.likedVideos.splice(idx, 1);
    } else {
      this.state.likedVideos.unshift({ ...video, likedAt: Date.now() });
      liked = true;
      this.recordSignal(video, 2.0);
    }
    this.save();
    return { liked, likedVideos: this.state.likedVideos };
  }

  recordWatch(video, progressSeconds = 0, durationSeconds = 0) {
    if (!video || !video.id) return this.state.watchHistory;
    const now = Date.now();
    this.state.watchHistory = [
      { ...video, watchedAt: now, progressSeconds, durationSeconds },
      ...this.state.watchHistory.filter((v) => v.id !== video.id),
    ].slice(0, 300);

    // Attention-aware signal: reward deep watches, soften accidental skips
    const dur = Number(durationSeconds || video.durationSeconds || 0);
    let weight = 0.8;
    if (dur > 0 && progressSeconds > 0) {
      const ratio = Math.min(1, progressSeconds / dur);
      weight = ratio >= 0.6 ? 2.5 : ratio >= 0.25 ? 1.5 : ratio < 0.05 ? 0.2 : 0.7;
    }
    this.recordSignal(video, weight, now);
    this.save();
    return this.state.watchHistory;
  }

  clearHistory() {
    this.state.watchHistory = [];
    this.save();
    return this.state.watchHistory;
  }

  recordSearch(query) {
    const q = String(query || '').trim();
    if (!q) return this.state.searchHistory;
    const now = Date.now();
    this.state.searchHistory = [
      { query: q, ts: now },
      ...this.state.searchHistory.filter((s) => s.query.toLowerCase() !== q.toLowerCase()),
    ].slice(0, 50);

    if (!this.state.settings.pauseLearning) {
      for (const tok of tokenize(q)) {
        this._bumpTopic(tok, 1.0, now, SEARCH_HALF_LIFE_MS);
      }
    }
    this.save();
    return this.state.searchHistory;
  }

  recordSignal(video, weight = 1.0, now = Date.now()) {
    if (!video || this.state.settings.pauseLearning) return;
    if (video.channelName && !this.state.mutedChannels.includes(video.channelName)) {
      this._bumpChannel(video.channelName, weight, now);
    }
    const bucket = getTimeBucket(now);
    const bMap = (this.state.tasteProfile.timeBuckets[bucket] ||= {});
    for (const tok of tokenize(video.title)) {
      this._bumpTopic(tok, weight, now, TOPIC_HALF_LIFE_MS);
      bMap[tok] = (bMap[tok] || 0) + weight * 0.6;
    }
  }

  _bumpTopic(token, delta, now = Date.now(), halfLife = TOPIC_HALF_LIFE_MS) {
    const prev = this.state.tasteProfile.topics[token];
    const base = decayScore(prev, now, halfLife);
    // Rare-word fixation cap
    this.state.tasteProfile.topics[token] = {
      score: Math.min(25, base + delta),
      lastTs: now,
    };
  }

  _bumpChannel(name, delta, now = Date.now()) {
    const prev = this.state.tasteProfile.channels[name];
    const base = decayScore(prev, now, TOPIC_HALF_LIFE_MS);
    this.state.tasteProfile.channels[name] = {
      score: Math.min(30, base + delta),
      lastTs: now,
    };
  }

  hideVideo(videoId) {
    if (videoId && !this.state.hiddenVideos.includes(videoId)) {
      this.state.hiddenVideos.push(videoId);
      this.save();
    }
    return this.state.hiddenVideos;
  }

  muteChannel(channelName) {
    const name = String(channelName || '').trim();
    if (!name) return this.state.mutedChannels;
    if (this.state.mutedChannels.includes(name)) {
      this.state.mutedChannels = this.state.mutedChannels.filter((c) => c !== name);
    } else {
      this.state.mutedChannels.push(name);
    }
    this.save();
    return this.state.mutedChannels;
  }

  createPlaylist(name) {
    const clean = String(name || '').trim();
    if (!clean) return this.state.playlists;
    const pl = { id: `pl_${Date.now()}`, name: clean, videos: [], createdAt: Date.now() };
    this.state.playlists.unshift(pl);
    this.save();
    return this.state.playlists;
  }

  deletePlaylist(id) {
    this.state.playlists = this.state.playlists.filter((p) => p.id !== id);
    this.save();
    return this.state.playlists;
  }

  toggleVideoInPlaylist(playlistId, video) {
    const pl = this.state.playlists.find((p) => p.id === playlistId);
    if (!pl || !video || !video.id) return this.state.playlists;
    const idx = pl.videos.findIndex((v) => v.id === video.id);
    if (idx >= 0) pl.videos.splice(idx, 1);
    else pl.videos.unshift({ ...video, addedAt: Date.now() });
    this.save();
    return this.state.playlists;
  }

  upsertDownload(record) {
    const idx = this.state.downloads.findIndex((d) => d.id === record.id);
    if (idx >= 0) this.state.downloads[idx] = { ...this.state.downloads[idx], ...record };
    else this.state.downloads.unshift(record);
    this.state.downloads = this.state.downloads.slice(0, 200);
    this.save();
    return this.state.downloads;
  }

  removeDownload(id) {
    this.state.downloads = this.state.downloads.filter((d) => d.id !== id);
    this.save();
    return this.state.downloads;
  }

  getTopProfileSummary(now = Date.now()) {
    const topics = Object.entries(this.state.tasteProfile.topics)
      .map(([name, entry]) => ({ name, score: Number(decayScore(entry, now, TOPIC_HALF_LIFE_MS).toFixed(2)) }))
      .filter((t) => t.score >= 0.2)
      .sort((a, b) => b.score - a.score)
      .slice(0, 15);
    const channels = Object.entries(this.state.tasteProfile.channels)
      .map(([name, entry]) => ({ name, score: Number(decayScore(entry, now, TOPIC_HALF_LIFE_MS).toFixed(2)) }))
      .filter((c) => c.score >= 0.2)
      .sort((a, b) => b.score - a.score)
      .slice(0, 12);
    return {
      topics,
      channels,
      timeBucket: getTimeBucket(now),
      pauseLearning: Boolean(this.state.settings.pauseLearning),
      diversity: this.state.settings.diversity,
      mutedChannels: this.state.mutedChannels,
      hiddenCount: this.state.hiddenVideos.length,
    };
  }

  rankVideos(videos, now = Date.now()) {
    const hidden = new Set(this.state.hiddenVideos);
    const muted = new Set(this.state.mutedChannels);
    const subscribed = new Set(this.state.subscriptions.map((s) => s.channelName));
    const bucket = this.state.tasteProfile.timeBuckets[getTimeBucket(now)] || {};

    const filtered = (videos || []).filter((v) => v && v.id && !hidden.has(v.id) && !muted.has(v.channelName));
    const scored = filtered.map((v) => {
      let score = 0;
      const reasons = [];
      if (subscribed.has(v.channelName)) {
        score += 4;
        reasons.push('Subscribed');
      }
      const chEntry = this.state.tasteProfile.channels[v.channelName];
      const chScore = decayScore(chEntry, now, TOPIC_HALF_LIFE_MS);
      if (chScore > 0.3) {
        score += Math.min(5, chScore * 0.6);
        reasons.push('Creator affinity');
      }
      let topicSum = 0;
      for (const tok of tokenize(v.title)) {
        topicSum += decayScore(this.state.tasteProfile.topics[tok], now, TOPIC_HALF_LIFE_MS) * 0.35;
        if (bucket[tok]) topicSum += Math.min(1.5, bucket[tok] * 0.2);
      }
      if (topicSum > 0.2) {
        score += Math.min(5, topicSum);
        reasons.push('Matches interests');
      }
      return { video: { ...v, recommendationReason: reasons.join(' • ') || 'Discovery' }, score };
    });

    scored.sort((a, b) => b.score - a.score);
    const diversity = Number(this.state.settings.diversity ?? 0.35);
    if (diversity < 0.25) return scored.map((s) => s.video);

    // Interleave creators to keep feed diverse
    const remaining = [...scored];
    const result = [];
    let lastChannel = '';
    while (remaining.length > 0) {
      let pickIdx = remaining.findIndex((item) => item.video.channelName !== lastChannel);
      if (pickIdx < 0) pickIdx = 0;
      const [picked] = remaining.splice(pickIdx, 1);
      result.push(picked.video);
      lastChannel = picked.video.channelName;
    }
    return result;
  }

  mergeSyncedData({ subscriptions, watchLater, likedVideos, watchHistory, playlists } = {}) {
    if (Array.isArray(subscriptions) && subscriptions.length > 0) {
      const map = new Map();
      for (const s of [...subscriptions, ...this.state.subscriptions]) {
        const key = s.channelUrl || s.channelName;
        if (key && !map.has(key)) map.set(key, s);
      }
      this.state.subscriptions = [...map.values()];
    }
    if (Array.isArray(watchLater) && watchLater.length > 0) {
      const map = new Map();
      for (const v of [...watchLater, ...this.state.watchLater]) {
        if (v && v.id && !map.has(v.id)) map.set(v.id, v);
      }
      this.state.watchLater = [...map.values()].slice(0, 250);
    }
    if (Array.isArray(likedVideos) && likedVideos.length > 0) {
      const map = new Map();
      for (const v of [...likedVideos, ...this.state.likedVideos]) {
        if (v && v.id && !map.has(v.id)) map.set(v.id, v);
      }
      this.state.likedVideos = [...map.values()].slice(0, 250);
    }
    if (Array.isArray(watchHistory) && watchHistory.length > 0) {
      const map = new Map();
      for (const v of [...watchHistory, ...this.state.watchHistory]) {
        if (v && v.id && !map.has(v.id)) map.set(v.id, v);
      }
      this.state.watchHistory = [...map.values()].slice(0, 300);
    }
    if (Array.isArray(playlists) && playlists.length > 0) {
      const map = new Map();
      for (const p of this.state.playlists) map.set(p.id, p);
      for (const rp of playlists) {
        const id = rp.id || `yt_${rp.playlistId}`;
        if (!map.has(id)) {
          map.set(id, {
            id,
            name: rp.name || rp.title || 'YouTube Playlist',
            videos: Array.isArray(rp.videos) ? rp.videos : [],
            syncedFromYouTube: true,
            createdAt: Date.now(),
          });
        } else if (Array.isArray(rp.videos) && rp.videos.length > 0) {
          const existing = map.get(id);
          const vMap = new Map();
          for (const v of [...rp.videos, ...(existing.videos || [])]) {
            if (v && v.id && !vMap.has(v.id)) vMap.set(v.id, v);
          }
          map.set(id, { ...existing, name: rp.name || existing.name, videos: [...vMap.values()] });
        }
      }
      this.state.playlists = [...map.values()];
    }
    this.save();
    return this.state;
  }

  resetTasteProfile() {
    this.state.tasteProfile = { topics: {}, channels: {}, timeBuckets: {} };
    this.state.hiddenVideos = [];
    this.save();
    return this.getTopProfileSummary();
  }

  exportBackupJson() {
    return JSON.stringify(this.state, null, 2);
  }

  importBackupJson(raw) {
    const parsed = JSON.parse(String(raw || '{}'));
    if (!parsed || typeof parsed !== 'object') throw new Error('Invalid backup JSON');
    const empty = createEmptyState();
    this.state = {
      ...empty,
      ...parsed,
      settings: { ...empty.settings, ...(parsed.settings || {}) },
      tasteProfile: {
        ...empty.tasteProfile,
        ...(parsed.tasteProfile || {}),
        topics: (parsed.tasteProfile && parsed.tasteProfile.topics) || {},
        channels: (parsed.tasteProfile && parsed.tasteProfile.channels) || {},
        timeBuckets: (parsed.tasteProfile && parsed.tasteProfile.timeBuckets) || {},
      },
    };
    this.save();
    return this.state;
  }
}

module.exports = { AppStore, DEFAULT_SETTINGS, tokenize, getTimeBucket, decayScore };
