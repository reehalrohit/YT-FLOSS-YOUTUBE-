'use strict';

const { extractVideoId } = require('./formatters');

const USER_AGENT = 'YT-Floss-Desktop/0.3.31 (https://github.com/reehalrohit/YT-FLOSS-YOUTUBE-)';

async function fetchJson(url, timeoutMs = 8000) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    const res = await fetch(url, {
      headers: { 'User-Agent': USER_AGENT, Accept: 'application/json' },
      signal: controller.signal,
    });
    if (!res.ok) return null;
    return await res.json();
  } catch {
    return null;
  } finally {
    clearTimeout(timer);
  }
}

async function fetchSponsorSegments(videoId) {
  const id = extractVideoId(videoId);
  if (!id) return [];
  const categories = JSON.stringify(['sponsor', 'intro', 'outro', 'selfpromo', 'interaction', 'music_offtopic']);
  const url = `https://sponsor.ajay.app/api/skipSegments?videoID=${encodeURIComponent(id)}&categories=${encodeURIComponent(categories)}`;
  const data = await fetchJson(url, 6000);
  if (!Array.isArray(data)) return [];
  return data
    .filter((s) => Array.isArray(s.segment) && s.segment.length === 2)
    .map((s) => ({
      uuid: String(s.UUID || ''),
      category: String(s.category || 'sponsor'),
      start: Number(s.segment[0]) || 0,
      end: Number(s.segment[1]) || 0,
    }))
    .filter((s) => s.end > s.start)
    .sort((a, b) => a.start - b.start);
}

async function fetchRydVotes(videoId) {
  const id = extractVideoId(videoId);
  if (!id) return null;
  const data = await fetchJson(`https://returnyoutubedislikeapi.com/votes?videoId=${encodeURIComponent(id)}`, 6000);
  if (!data || typeof data !== 'object') return null;
  return {
    likes: typeof data.likes === 'number' ? data.likes : -1,
    dislikes: typeof data.dislikes === 'number' ? data.dislikes : -1,
    rating: typeof data.rating === 'number' ? data.rating : null,
  };
}

async function fetchSearchSuggestions(query) {
  const q = String(query || '').trim();
  if (!q) return [];
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 5000);
  try {
    const url = `https://suggestqueries-clients6.youtube.com/complete/search?client=youtube&ds=yt&q=${encodeURIComponent(q)}`;
    const res = await fetch(url, { headers: { 'User-Agent': USER_AGENT }, signal: controller.signal });
    if (!res.ok) return [];
    const text = await res.text();
    const match = text.match(/\[.*\]/s);
    if (!match) return [];
    const parsed = JSON.parse(match[0]);
    if (!Array.isArray(parsed[1])) return [];
    return parsed[1].map((item) => String(item[0] || '')).filter(Boolean).slice(0, 8);
  } catch {
    return [];
  } finally {
    clearTimeout(timer);
  }
}

function compareVersions(a, b) {
  const pa = String(a || '').replace(/^v/i, '').split('.').map((x) => parseInt(x, 10) || 0);
  const pb = String(b || '').replace(/^v/i, '').split('.').map((x) => parseInt(x, 10) || 0);
  for (let i = 0; i < Math.max(pa.length, pb.length); i += 1) {
    const diff = (pa[i] || 0) - (pb[i] || 0);
    if (diff !== 0) return diff > 0 ? 1 : -1;
  }
  return 0;
}

async function checkForUpdates(currentVersion) {
  const data = await fetchJson('https://api.github.com/repos/reehalrohit/YT-FLOSS-YOUTUBE-/releases/latest', 8000);
  if (!data || !data.tag_name) return { ok: false, hasUpdate: false };
  const latestTag = String(data.tag_name);
  const hasUpdate = compareVersions(latestTag, currentVersion) > 0;
  const assets = Array.isArray(data.assets)
    ? data.assets.map((a) => ({ name: a.name, url: a.browser_download_url, size: a.size }))
    : [];
  const windowsSetup = assets.find((a) => /setup.*\.exe$/i.test(a.name));
  return {
    ok: true,
    hasUpdate,
    currentVersion,
    latestTag,
    releaseUrl: data.html_url || 'https://github.com/reehalrohit/YT-FLOSS-YOUTUBE-/releases',
    notes: String(data.body || '').slice(0, 1200),
    windowsSetupUrl: windowsSetup ? windowsSetup.url : null,
  };
}

module.exports = {
  fetchSponsorSegments,
  fetchRydVotes,
  fetchSearchSuggestions,
  compareVersions,
  checkForUpdates,
};
