'use strict';

const ORIGIN = 'https://www.youtube.com';
const BROWSE_URL = 'https://www.youtube.com/youtubei/v1/browse?prettyPrint=false';
const ACCOUNT_MENU_URL = 'https://www.youtube.com/youtubei/v1/account/account_menu?prettyPrint=false';
const WEB_CLIENT_VERSION = '2.20250301.00.00';
const USER_AGENT = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36';

const VIDEO_RENDERER_KEYS = new Set([
  'videoRenderer',
  'compactVideoRenderer',
  'gridVideoRenderer',
  'playlistVideoRenderer',
  'videoWithContextRenderer',
]);
const CHANNEL_RENDERER_KEYS = new Set(['channelRenderer', 'gridChannelRenderer']);
const PLAYLIST_RENDERER_KEYS = new Set(['playlistRenderer', 'gridPlaylistRenderer']);
const BUILTIN_PLAYLIST_IDS = new Set(['WL', 'LL', 'LM', 'RDMM']);

function extractText(node) {
  if (!node) return '';
  if (typeof node === 'string') return node;
  if (typeof node.simpleText === 'string') return node.simpleText;
  if (typeof node.content === 'string') return node.content;
  if (Array.isArray(node.runs)) {
    return node.runs.map((r) => (r && typeof r.text === 'string' ? r.text : '')).join('');
  }
  return '';
}

function extractLargestThumbnail(node) {
  const thumbs = node?.thumbnails || node?.image?.sources || [];
  if (!Array.isArray(thumbs) || thumbs.length === 0) return '';
  const best = thumbs[thumbs.length - 1];
  const url = String(best?.url || '');
  if (!url) return '';
  return url.startsWith('//') ? `https:${url}` : url;
}

function parseDurationText(raw) {
  const text = String(raw || '').trim();
  if (!text) return 0;
  const parts = text.split(':').map((x) => parseInt(x, 10));
  if (parts.some((n) => !Number.isFinite(n))) return 0;
  return parts.reduce((acc, n) => acc * 60 + n, 0);
}

function parseCompactCount(raw) {
  const text = String(raw || '').replace(/,/g, '').toUpperCase();
  const m = text.match(/(\d+(?:\.\d+)?)\s*([KMB])?/);
  if (!m) return -1;
  const val = parseFloat(m[1]);
  const mult = m[2] === 'B' ? 1e9 : m[2] === 'M' ? 1e6 : m[2] === 'K' ? 1e3 : 1;
  return Math.round(val * mult);
}

function isLoggedOutResponse(root) {
  const ctx = root?.responseContext;
  if (!ctx) return false;
  if (ctx.mainAppWebResponseContext?.loggedOut === true) return true;
  const services = Array.isArray(ctx.serviceTrackingParams) ? ctx.serviceTrackingParams : [];
  return services.some((s) => (
    Array.isArray(s?.params) && s.params.some((p) => p?.key === 'logged_in' && p?.value === '0')
  ));
}

function parseAccountProfile(root) {
  let found = null;
  function walk(node) {
    if (found || !node || typeof node !== 'object') return;
    if (Array.isArray(node)) {
      for (const item of node) walk(item);
      return;
    }
    if (node.activeAccountHeaderRenderer) {
      const h = node.activeAccountHeaderRenderer;
      const name = extractText(h.accountName).trim();
      const handle = extractText(h.channelHandle).trim();
      const avatarUrl = extractLargestThumbnail(h.accountPhoto);
      if (name) {
        found = { name, handle, avatarUrl };
        return;
      }
    }
    for (const val of Object.values(node)) {
      if (found) return;
      walk(val);
    }
  }
  walk(root);
  return found;
}

function parseVideoRenderer(r) {
  const id = String(r?.videoId || '').trim();
  if (!/^[a-zA-Z0-9_-]{11}$/.test(id)) return null;
  const title = extractText(r.title).trim();
  if (!title) return null;
  const channelName = extractText(r.ownerText || r.shortBylineText || r.longBylineText).trim() || 'YouTube';
  const navBrowse = (r.ownerText?.runs?.[0] || r.shortBylineText?.runs?.[0])?.navigationEndpoint?.browseEndpoint;
  const channelUrl = navBrowse?.canonicalBaseUrl
    ? `${ORIGIN}${navBrowse.canonicalBaseUrl}`
    : (navBrowse?.browseId ? `${ORIGIN}/channel/${navBrowse.browseId}` : '');
  const durationText = extractText(r.lengthText);
  const viewsText = extractText(r.viewCountText || r.shortViewCountText);
  const uploadDate = extractText(r.publishedTimeText).trim();
  const isLive = /live/i.test(extractText(r.badges?.[0]?.metadataBadgeRenderer?.label || ''));
  return {
    id,
    url: `${ORIGIN}/watch?v=${id}`,
    title,
    channelName,
    channelUrl,
    thumbnailUrl: extractLargestThumbnail(r.thumbnail) || `https://i.ytimg.com/vi/${id}/hqdefault.jpg`,
    durationSeconds: parseDurationText(durationText),
    viewCount: parseCompactCount(viewsText),
    uploadDate,
    isLive,
    isShort: false,
  };
}

function parseLockupVideo(lv) {
  const id = String(lv?.contentId || '').trim();
  if (!/^[a-zA-Z0-9_-]{11}$/.test(id)) return null;
  const title = extractText(lv?.metadata?.lockupMetadataViewModel?.title).trim();
  if (!title) return null;
  const rows = lv?.metadata?.lockupMetadataViewModel?.metadata?.contentMetadataViewModel?.metadataRows || [];
  const channelName = extractText(rows[0]?.metadataParts?.[0]?.text).trim() || 'YouTube';
  const secondParts = rows[1]?.metadataParts || [];
  const viewsText = extractText(secondParts[0]?.text);
  const uploadDate = extractText(secondParts[1]?.text).trim();
  return {
    id,
    url: `${ORIGIN}/watch?v=${id}`,
    title,
    channelName,
    channelUrl: '',
    thumbnailUrl: extractLargestThumbnail(lv?.contentImage?.thumbnailViewModel?.image) || `https://i.ytimg.com/vi/${id}/hqdefault.jpg`,
    durationSeconds: 0,
    viewCount: parseCompactCount(viewsText),
    uploadDate,
    isLive: false,
    isShort: false,
  };
}

function parseVideos(root, maxItems = 80) {
  const map = new Map();
  function walk(node) {
    if (map.size >= maxItems || !node || typeof node !== 'object') return;
    if (Array.isArray(node)) {
      for (const item of node) walk(item);
      return;
    }
    for (const [k, v] of Object.entries(node)) {
      if (map.size >= maxItems) return;
      if (VIDEO_RENDERER_KEYS.has(k) && v && typeof v === 'object') {
        const parsed = parseVideoRenderer(v);
        if (parsed && !map.has(parsed.id)) map.set(parsed.id, parsed);
      } else if (k === 'lockupViewModel' && v && typeof v === 'object') {
        const parsed = parseLockupVideo(v);
        if (parsed && !map.has(parsed.id)) map.set(parsed.id, parsed);
      } else {
        walk(v);
      }
    }
  }
  walk(root);
  return [...map.values()];
}

function parseChannels(root, maxItems = 200) {
  const map = new Map();
  function walk(node) {
    if (map.size >= maxItems || !node || typeof node !== 'object') return;
    if (Array.isArray(node)) {
      for (const item of node) walk(item);
      return;
    }
    for (const [k, v] of Object.entries(node)) {
      if (map.size >= maxItems) return;
      if (CHANNEL_RENDERER_KEYS.has(k) && v && typeof v === 'object') {
        const channelName = extractText(v.title).trim();
        const browse = v.navigationEndpoint?.browseEndpoint;
        const channelUrl = browse?.canonicalBaseUrl
          ? `${ORIGIN}${browse.canonicalBaseUrl}`
          : (v.channelId ? `${ORIGIN}/channel/${v.channelId}` : '');
        if (channelName && channelUrl && !map.has(channelUrl)) {
          map.set(channelUrl, {
            channelName,
            channelUrl,
            channelAvatarUrl: extractLargestThumbnail(v.thumbnail),
            addedAt: Date.now(),
          });
        }
      } else {
        walk(v);
      }
    }
  }
  walk(root);
  return [...map.values()];
}

function parsePlaylists(root, maxItems = 30) {
  const map = new Map();
  function walk(node) {
    if (map.size >= maxItems || !node || typeof node !== 'object') return;
    if (Array.isArray(node)) {
      for (const item of node) walk(item);
      return;
    }
    for (const [k, v] of Object.entries(node)) {
      if (map.size >= maxItems) return;
      if (PLAYLIST_RENDERER_KEYS.has(k) && v && typeof v === 'object') {
        const id = String(v.playlistId || '').trim();
        const title = extractText(v.title).trim();
        if (id && title && !BUILTIN_PLAYLIST_IDS.has(id) && !map.has(id)) {
          map.set(id, { playlistId: id, title, itemCountHint: parseInt(v.videoCount, 10) || 0 });
        }
      } else if (k === 'lockupViewModel' && v && typeof v === 'object') {
        const id = String(v.contentId || '').trim();
        const title = extractText(v?.metadata?.lockupMetadataViewModel?.title).trim();
        if (v.contentType === 'LOCKUP_CONTENT_TYPE_PLAYLIST' && id && title && !BUILTIN_PLAYLIST_IDS.has(id) && !map.has(id)) {
          map.set(id, { playlistId: id, title, itemCountHint: 0 });
        }
      } else {
        walk(v);
      }
    }
  }
  walk(root);
  return [...map.values()];
}

function extractContinuationToken(root) {
  let found = null;
  function walk(node) {
    if (found || !node || typeof node !== 'object') return;
    if (Array.isArray(node)) {
      for (const item of node) walk(item);
      return;
    }
    const token = node?.continuationItemRenderer?.continuationEndpoint?.continuationCommand?.token;
    if (typeof token === 'string' && token.trim()) {
      found = token.trim();
      return;
    }
    for (const v of Object.values(node)) {
      if (found) return;
      walk(v);
    }
  }
  walk(root);
  return found;
}

class InnerTubeClient {
  constructor(cookieStore) {
    this.cookieStore = cookieStore;
  }

  async post(url, { browseId, continuation, region = 'IN' } = {}) {
    const cookieHeader = this.cookieStore.getCookieHeader(url);
    if (!cookieHeader) {
      throw new Error('Sign in to sync YouTube account data.');
    }
    const headers = {
      'Content-Type': 'application/json; charset=utf-8',
      Accept: 'application/json',
      'User-Agent': USER_AGENT,
      Origin: ORIGIN,
      'X-Origin': ORIGIN,
      'X-Youtube-Client-Name': '1',
      'X-Youtube-Client-Version': WEB_CLIENT_VERSION,
      'X-Goog-AuthUser': '0',
      Cookie: cookieHeader,
    };
    const auth = this.cookieStore.getAuthorizationHeader(ORIGIN);
    if (auth) headers.Authorization = auth;

    const body = {
      context: {
        client: {
          clientName: 'WEB',
          clientVersion: WEB_CLIENT_VERSION,
          hl: 'en',
          gl: String(region || 'IN').toUpperCase(),
        },
      },
    };
    if (browseId) body.browseId = browseId;
    if (continuation) body.continuation = continuation;

    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 15000);
    try {
      const res = await fetch(url, { method: 'POST', headers, body: JSON.stringify(body), signal: controller.signal });
      if (res.status === 401 || res.status === 403) {
        throw new Error(`YouTube session expired (HTTP ${res.status}) — please sign in again.`);
      }
      if (!res.ok) {
        throw new Error(`YouTube sync failed (HTTP ${res.status})`);
      }
      const json = await res.json();
      if (isLoggedOutResponse(json)) {
        throw new Error('YouTube session expired — please sign in again.');
      }
      return json;
    } finally {
      clearTimeout(timer);
    }
  }

  async fetchAccountProfile(region = 'IN') {
    const json = await this.post(ACCOUNT_MENU_URL, { region });
    return parseAccountProfile(json);
  }

  async browseVideos(browseId, region = 'IN', maxItems = 80, followPages = 1) {
    const map = new Map();
    let current = await this.post(BROWSE_URL, { browseId, region });
    for (const v of parseVideos(current, maxItems)) {
      if (!map.has(v.id)) map.set(v.id, v);
    }
    let page = 1;
    while (page < followPages && map.size < maxItems) {
      const token = extractContinuationToken(current);
      if (!token) break;
      current = await this.post(BROWSE_URL, { continuation: token, region });
      const before = map.size;
      for (const v of parseVideos(current, maxItems - before)) {
        if (!map.has(v.id)) map.set(v.id, v);
      }
      if (map.size === before) break;
      page += 1;
    }
    return [...map.values()];
  }

  fetchHomeRecommendations(region = 'IN') {
    return this.browseVideos('FEwhat_to_watch', region, 60, 1);
  }

  fetchSubscriptionsFeed(region = 'IN') {
    return this.browseVideos('FEsubscriptions', region, 60, 1);
  }

  fetchWatchHistory(region = 'IN') {
    return this.browseVideos('FEhistory', region, 120, 2);
  }

  fetchPlaylistVideos(playlistId, region = 'IN') {
    const clean = String(playlistId || '').trim().replace(/^VL/, '');
    if (!clean) return Promise.resolve([]);
    return this.browseVideos(`VL${clean}`, region, 120, 2);
  }

  async fetchSubscribedChannels(region = 'IN') {
    const map = new Map();
    const first = await this.post(BROWSE_URL, { browseId: 'FEchannels', region });
    for (const ch of parseChannels(first, 200)) {
      if (!map.has(ch.channelUrl)) map.set(ch.channelUrl, ch);
    }
    const token = extractContinuationToken(first);
    if (token && map.size < 200) {
      const page2 = await this.post(BROWSE_URL, { continuation: token, region }).catch(() => null);
      if (page2) {
        for (const ch of parseChannels(page2, 200)) {
          if (!map.has(ch.channelUrl)) map.set(ch.channelUrl, ch);
        }
      }
    }
    return [...map.values()];
  }

  async fetchAccountPlaylists(region = 'IN') {
    const first = await this.post(BROWSE_URL, { browseId: 'FEplaylist_aggregation', region }).catch((err) => {
      if (/session expired/i.test(err.message)) throw err;
      return null;
    });
    if (first) {
      const list = parsePlaylists(first);
      if (list.length > 0) return list;
    }
    const fallback = await this.post(BROWSE_URL, { browseId: 'FElibrary', region });
    return parsePlaylists(fallback);
  }
}

module.exports = {
  InnerTubeClient,
  isLoggedOutResponse,
  parseAccountProfile,
  parseVideos,
  parseChannels,
  parsePlaylists,
  extractContinuationToken,
};
