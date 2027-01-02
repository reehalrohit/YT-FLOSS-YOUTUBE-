'use strict';

const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

function formatDuration(totalSeconds) {
  const secs = Math.max(0, Math.floor(Number(totalSeconds) || 0));
  if (!secs) return '';
  const h = Math.floor(secs / 3600);
  const m = Math.floor((secs % 3600) / 60);
  const s = secs % 60;
  if (h > 0) return `${h}:${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`;
  return `${m}:${String(s).padStart(2, '0')}`;
}

function formatTimeCode(totalSeconds) {
  const secs = Math.max(0, Math.floor(Number(totalSeconds) || 0));
  const h = Math.floor(secs / 3600);
  const m = Math.floor((secs % 3600) / 60);
  const s = secs % 60;
  if (h > 0) return `${h}:${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`;
  return `${m}:${String(s).padStart(2, '0')}`;
}

function formatCount(value) {
  const n = Number(value);
  if (!Number.isFinite(n) || n < 0) return '';
  if (n >= 1_000_000_000) return `${(n / 1_000_000_000).toFixed(1).replace(/\.0$/, '')}B`;
  if (n >= 1_000_000) return `${(n / 1_000_000).toFixed(1).replace(/\.0$/, '')}M`;
  if (n >= 1_000) return `${(n / 1_000).toFixed(1).replace(/\.0$/, '')}K`;
  return String(Math.floor(n));
}

function formatViews(value) {
  const formatted = formatCount(value);
  return formatted ? `${formatted} views` : '';
}

function formatUploadDate(raw) {
  const trimmed = String(raw || '').trim();
  if (!trimmed) return '';
  if (/^\d{8}$/.test(trimmed)) {
    const year = Number(trimmed.slice(0, 4));
    const month = Number(trimmed.slice(4, 6));
    const day = Number(trimmed.slice(6, 8));
    if (year >= 1990 && year <= 2100 && month >= 1 && month <= 12 && day >= 1 && day <= 31) {
      return `${MONTHS[month - 1]} ${day}, ${year}`;
    }
  }
  const iso = trimmed.match(/^(\d{4})-(\d{2})-(\d{2})(?:[T\s].*)?$/);
  if (iso) {
    const year = Number(iso[1]);
    const month = Number(iso[2]);
    const day = Number(iso[3]);
    if (year >= 1990 && year <= 2100 && month >= 1 && month <= 12 && day >= 1 && day <= 31) {
      return `${MONTHS[month - 1]} ${day}, ${year}`;
    }
  }
  return trimmed;
}

function extractVideoId(input) {
  const raw = String(input || '').trim();
  if (!raw) return '';
  if (/^[a-zA-Z0-9_-]{11}$/.test(raw)) return raw;
  try {
    const u = new URL(raw.startsWith('http') ? raw : `https://${raw}`);
    if (u.hostname.includes('youtu.be')) {
      const seg = u.pathname.replace(/^\/+/, '').split('/')[0];
      return /^[a-zA-Z0-9_-]{11}$/.test(seg) ? seg : '';
    }
    const v = u.searchParams.get('v');
    if (v && /^[a-zA-Z0-9_-]{11}$/.test(v)) return v;
    const match = u.pathname.match(/^\/(?:shorts|embed|live|v)\/([a-zA-Z0-9_-]{11})/);
    if (match) return match[1];
  } catch {
    // Fallback regex for partial URLs
    const m = raw.match(/(?:v=|youtu\.be\/|shorts\/|embed\/|live\/)([a-zA-Z0-9_-]{11})/);
    if (m) return m[1];
  }
  return '';
}

function isSafeHttpUrl(url) {
  try {
    const u = new URL(String(url || ''));
    return u.protocol === 'https:' || u.protocol === 'http:';
  } catch {
    return false;
  }
}

function parseYtDlpProgress(line) {
  const text = String(line || '').trim();
  if (!text) return null;

  const dlMatch = text.match(/\[download\]\s+(\d+(?:\.\d+)?)%\s+of\s+~?\s*([^\s]+)(?:\s+at\s+([^\s]+))?(?:\s+ETA\s+([^\s]+))?/i);
  if (dlMatch) {
    return {
      phase: 'downloading',
      percent: Math.min(100, Math.max(0, Number(dlMatch[1]) || 0)),
      sizeText: dlMatch[2] || '',
      speedText: dlMatch[3] && dlMatch[3] !== 'Unknown' ? dlMatch[3] : '',
      etaText: dlMatch[4] && dlMatch[4] !== 'Unknown' ? dlMatch[4] : '',
    };
  }
  if (/\[Merger\]|\[ExtractAudio\]|\[VideoConvertor\]|\[EmbedThumbnail\]/i.test(text)) {
    return { phase: 'merging', percent: 99, sizeText: '', speedText: '', etaText: '' };
  }
  const destMatch = text.match(/\[(?:download|Merger|ExtractAudio)\]\s+(?:Destination:\s+|Merging formats into\s+"?)(.+?)"?$/i);
  if (destMatch) {
    return { phase: 'destination', path: destMatch[1].trim() };
  }
  return null;
}

function sanitizeFileName(name) {
  return String(name || 'video')
    .replace(/[<>:"/\\|?*\x00-\x1F]/g, '_')
    .replace(/\s+/g, ' ')
    .trim()
    .slice(0, 120) || 'video';
}

function formatBytes(bytes) {
  const b = Number(bytes);
  if (!Number.isFinite(b) || b <= 0) return '';
  const units = ['B', 'KB', 'MB', 'GB'];
  let idx = 0;
  let val = b;
  while (val >= 1024 && idx < units.length - 1) {
    val /= 1024;
    idx += 1;
  }
  return `${val.toFixed(idx === 0 ? 0 : 1)} ${units[idx]}`;
}

const URL_RE = /https?:\/\/\S+/g;
const TIMESTAMP_RE = /(?<![\d:.])(?:\d{1,2}:)?\d{1,2}:\d{2}(?![\d:])/g;

function parseTimestampSeconds(token) {
  const parts = String(token || '').trim().split(':');
  if (parts.length < 2 || parts.length > 3) return null;
  if (!parts.every((p) => /^\d+$/.test(p))) return null;
  const nums = parts.map(Number);
  const seconds = nums[nums.length - 1];
  const minutes = nums[nums.length - 2];
  if (seconds < 0 || seconds > 59) return null;
  if (parts.length === 3 && (minutes < 0 || minutes > 59)) return null;
  return nums.reduce((acc, n) => acc * 60 + n, 0);
}

function parseLinkSegments(text, maxDurationSeconds = 0) {
  const raw = String(text || '');
  if (!raw) return [];
  const matches = [];
  const urlRanges = [];

  for (const m of raw.matchAll(URL_RE)) {
    const start = m.index;
    const end = start + m[0].length;
    urlRanges.push([start, end]);
    if (m[0].endsWith('...') || m[0].endsWith('…')) continue;
    const clean = m[0].replace(/[.,)\];:!?"']+$/, '');
    if (clean.length <= 8 || !isSafeHttpUrl(clean)) continue;
    matches.push({ start, end: start + clean.length, type: 'url', value: clean });
  }

  for (const m of raw.matchAll(TIMESTAMP_RE)) {
    const start = m.index;
    if (urlRanges.some(([s, e]) => start >= s && start < e)) continue;
    const sec = parseTimestampSeconds(m[0]);
    if (sec === null) continue;
    if (maxDurationSeconds > 0 && sec > maxDurationSeconds) continue;
    matches.push({ start, end: start + m[0].length, type: 'time', value: m[0], seconds: sec });
  }

  matches.sort((a, b) => a.start - b.start);
  const segments = [];
  let cursor = 0;
  for (const hit of matches) {
    if (hit.start < cursor) continue;
    if (hit.start > cursor) segments.push({ type: 'text', value: raw.slice(cursor, hit.start) });
    segments.push(hit.type === 'time'
      ? { type: 'time', value: hit.value, seconds: hit.seconds }
      : { type: 'url', value: hit.value });
    cursor = hit.end;
  }
  if (cursor < raw.length) segments.push({ type: 'text', value: raw.slice(cursor) });
  return segments;
}

function parseDescriptionChapters(description, durationSeconds = 0) {
  const text = String(description || '');
  if (!text.trim()) return [];
  const map = new Map();
  for (const rawLine of text.split(/\r?\n/)) {
    const line = rawLine.trim();
    if (!line) continue;
    const m = line.match(/(?<![\d:.])(?:\d{1,2}:)?\d{1,2}:\d{2}(?![\d:])/);
    if (!m) continue;
    const sec = parseTimestampSeconds(m[0]);
    if (sec === null || map.has(sec)) continue;
    if (durationSeconds > 0 && sec > durationSeconds) continue;
    const before = line.slice(0, m.index).replace(/^[\s\-–—|•:(\[]+|[\s\-–—|•:(\[]+$/g, '');
    const after = line.slice(m.index + m[0].length).replace(/^[\s\-–—|•:)\]]+|[\s\-–—|•:)\]]+$/g, '');
    const title = (
      after && before.length <= 3 ? after
        : before && !after ? before
          : after || before || `Chapter ${map.size + 1}`
    ).slice(0, 80);
    map.set(sec, { title, start: sec, end: 0 });
  }
  if (map.size < 3) return [];
  return Array.from(map.values()).sort((a, b) => a.start - b.start);
}

function formatSleepCountdown(remainingMs) {
  const ms = Number(remainingMs) || 0;
  if (ms <= 0) return '';
  const totalSec = Math.floor(ms / 1000);
  const m = Math.floor(totalSec / 60);
  const s = totalSec % 60;
  return `${m}:${String(s).padStart(2, '0')}`;
}

function filterPaletteCommands(commands, query) {
  const q = String(query || '').trim().toLowerCase();
  if (!q) return commands;
  return commands.filter((cmd) => {
    const hay = `${cmd.label || ''} ${cmd.group || ''} ${cmd.keywords || ''}`.toLowerCase();
    return q.split(/\s+/).every((part) => hay.includes(part));
  });
}

function sortChannelVideos(videos, order = 'latest') {
  const list = Array.isArray(videos) ? [...videos] : [];
  if (order === 'popular') return list.sort((a, b) => (Number(b.viewCount) || -1) - (Number(a.viewCount) || -1));
  if (order === 'oldest') return list.reverse();
  return list;
}

function snapSpeed(raw) {
  const n = Number(raw);
  const clamped = Number.isFinite(n) ? Math.min(2.0, Math.max(0.5, n)) : 1.0;
  return Math.min(2.0, Math.max(0.5, Math.round(clamped * 20) / 20));
}

module.exports = {
  formatDuration,
  formatTimeCode,
  formatCount,
  formatViews,
  formatUploadDate,
  extractVideoId,
  isSafeHttpUrl,
  parseYtDlpProgress,
  sanitizeFileName,
  formatBytes,
  parseTimestampSeconds,
  parseLinkSegments,
  parseDescriptionChapters,
  formatSleepCountdown,
  filterPaletteCommands,
  sortChannelVideos,
  snapSpeed,
};

