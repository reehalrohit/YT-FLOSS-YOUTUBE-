'use strict';

const { spawn } = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');
const { getBinPaths } = require('./binManager');
const { formatUploadDate, parseYtDlpProgress, extractVideoId, sanitizeFileName } = require('./formatters');

const FEED_QUERIES = {
  for_you: 'trending videos',
  trending: 'viral trending today',
  music: 'official music video 2026',
  gaming: 'gaming highlights walkthrough',
  tech: 'tech review programming hardware',
  live: 'live stream news music',
  podcasts: 'podcast full episode interview',
};

function runYtDlpJsonLines(args, timeoutMs = 30000) {
  const { ytdlp } = getBinPaths();
  return new Promise((resolve, reject) => {
    const proc = spawn(ytdlp, args, { windowsHide: true });
    let stdout = '';
    let stderr = '';
    const timer = setTimeout(() => {
      try { proc.kill(); } catch {}
      reject(new Error('yt-dlp timed out while fetching videos'));
    }, timeoutMs);

    proc.stdout.on('data', (chunk) => { stdout += chunk.toString('utf8'); });
    proc.stderr.on('data', (chunk) => { stderr += chunk.toString('utf8'); });
    proc.on('error', (err) => {
      clearTimeout(timer);
      reject(new Error(`Could not start yt-dlp (${ytdlp}): ${err.message}`));
    });
    proc.on('close', (code) => {
      clearTimeout(timer);
      const lines = stdout.split(/\r?\n/).filter((l) => l.trim().startsWith('{'));
      if (lines.length === 0 && code !== 0) {
        return reject(new Error(stderr.trim() || `yt-dlp exited with code ${code}`));
      }
      const items = [];
      for (const line of lines) {
        try {
          items.push(JSON.parse(line));
        } catch {
          // ignore partial line
        }
      }
      resolve(items);
    });
  });
}

function normalizeEntry(entry) {
  const id = String(entry.id || extractVideoId(entry.url || entry.webpage_url || ''));
  if (!id || id.length !== 11) return null;
  const thumbs = Array.isArray(entry.thumbnails) ? entry.thumbnails : [];
  const bestThumb = entry.thumbnail
    || (thumbs.length > 0 ? thumbs[thumbs.length - 1].url : '')
    || `https://i.ytimg.com/vi/${id}/hqdefault.jpg`;
  const durationSeconds = Number(entry.duration) || 0;
  const isLive = Boolean(entry.is_live || entry.live_status === 'is_live');
  const isShort = Boolean(
    String(entry.url || '').includes('/shorts/') || (durationSeconds > 0 && durationSeconds <= 61 && !isLive),
  );
  return {
    id,
    url: entry.webpage_url || `https://www.youtube.com/watch?v=${id}`,
    title: String(entry.title || 'Untitled video'),
    channelName: String(entry.channel || entry.uploader || 'YouTube'),
    channelUrl: String(entry.channel_url || entry.uploader_url || ''),
    thumbnailUrl: String(bestThumb),
    durationSeconds,
    viewCount: typeof entry.view_count === 'number' ? entry.view_count : -1,
    uploadDate: formatUploadDate(entry.upload_date || entry.release_date || ''),
    isLive,
    isShort,
  };
}

function selectStreams(formats) {
  const list = Array.isArray(formats) ? formats : [];
  const muxed = list
    .filter((f) => f && f.url && f.vcodec && f.vcodec !== 'none' && f.acodec && f.acodec !== 'none' && (f.protocol === 'https' || f.protocol === 'http'))
    .sort((a, b) => (Number(b.height) || 0) - (Number(a.height) || 0) || (Number(b.tbr) || 0) - (Number(a.tbr) || 0));

  const videoOnly = list
    .filter((f) => f && f.url && f.vcodec && f.vcodec !== 'none' && (!f.acodec || f.acodec === 'none') && (f.protocol === 'https' || f.protocol === 'http'))
    .sort((a, b) => (Number(b.height) || 0) - (Number(a.height) || 0) || (Number(b.tbr) || 0) - (Number(a.tbr) || 0));

  const audioOnly = list
    .filter((f) => f && f.url && f.acodec && f.acodec !== 'none' && (!f.vcodec || f.vcodec === 'none') && (f.protocol === 'https' || f.protocol === 'http'))
    .sort((a, b) => (Number(b.abr) || Number(b.tbr) || 0) - (Number(a.abr) || Number(a.tbr) || 0));

  const hls = list
    .filter((f) => f && f.url && /m3u8/i.test(String(f.protocol || '') + String(f.url || '')))
    .sort((a, b) => (Number(b.height) || 0) - (Number(a.height) || 0));

  const qualitiesMap = new Map();
  for (const f of [...muxed, ...videoOnly]) {
    const h = Number(f.height) || 0;
    if (h < 144) continue;
    const key = `${h}p`;
    const isMuxed = f.acodec && f.acodec !== 'none';
    const existing = qualitiesMap.get(key);
    if (!existing || (isMuxed && !existing.isMuxed)) {
      qualitiesMap.set(key, {
        label: key,
        height: h,
        ext: f.ext || 'mp4',
        url: f.url,
        isMuxed: Boolean(isMuxed),
        formatId: f.format_id || '',
        filesize: Number(f.filesize || f.filesize_approx || 0),
      });
    }
  }

  const qualities = [...qualitiesMap.values()].sort((a, b) => b.height - a.height);
  const preferredMuxed = muxed.find((f) => f.ext === 'mp4') || muxed[0] || null;
  const bestAudio = audioOnly.find((f) => f.ext === 'm4a') || audioOnly[0] || null;

  return {
    directVideoUrl: preferredMuxed ? preferredMuxed.url : (hls[0] ? hls[0].url : null),
    directAudioUrl: bestAudio ? bestAudio.url : null,
    isHlsFallback: !preferredMuxed && hls.length > 0,
    qualities,
    audioStreams: audioOnly.slice(0, 4).map((f) => ({
      formatId: f.format_id || '',
      ext: f.ext || 'm4a',
      abr: Math.round(Number(f.abr || f.tbr || 0)),
      url: f.url,
      filesize: Number(f.filesize || f.filesize_approx || 0),
    })),
  };
}

async function searchVideos(query, limit = 24, cookiesFile = null) {
  const q = String(query || '').trim();
  if (!q) return [];
  const cap = Math.min(40, Math.max(5, Number(limit) || 24));
  const args = [
    '--dump-json',
    '--flat-playlist',
    '--no-warnings',
    '--ignore-errors',
  ];
  if (cookiesFile) args.push('--cookies', cookiesFile);
  args.push(`ytsearch${cap}:${q}`);
  const raw = await runYtDlpJsonLines(args);
  return raw.map(normalizeEntry).filter(Boolean);
}

async function getFeed(category = 'for_you', topTopics = [], cookiesFile = null) {
  const cat = String(category || 'for_you').toLowerCase();
  if (cat === 'for_you' && Array.isArray(topTopics) && topTopics.length > 0) {
    const query = topTopics.slice(0, 2).map((t) => (typeof t === 'string' ? t : t.name)).join(' ');
    if (query) {
      const [personalized, trending] = await Promise.all([
        searchVideos(query, 12, cookiesFile).catch(() => []),
        searchVideos(FEED_QUERIES.trending, 12, cookiesFile).catch(() => []),
      ]);
      const seen = new Set();
      return [...personalized, ...trending].filter((v) => {
        if (seen.has(v.id)) return false;
        seen.add(v.id);
        return true;
      });
    }
  }
  const q = FEED_QUERIES[cat] || FEED_QUERIES.trending;
  return searchVideos(q, 24, cookiesFile);
}

async function getChannelVideos(channelUrl, limit = 24, cookiesFile = null) {
  const url = String(channelUrl || '').trim();
  if (!url) return [];
  const target = url.endsWith('/videos') ? url : `${url.replace(/\/+$/, '')}/videos`;
  const args = [
    '--dump-json',
    '--flat-playlist',
    '--playlist-end', String(Math.min(40, limit)),
    '--no-warnings',
    '--ignore-errors',
  ];
  if (cookiesFile) args.push('--cookies', cookiesFile);
  args.push(target);
  const raw = await runYtDlpJsonLines(args);
  return raw.map(normalizeEntry).filter(Boolean);
}

async function getStreamInfo(videoIdOrUrl, cookiesFile = null) {
  const id = extractVideoId(videoIdOrUrl);
  const url = id ? `https://www.youtube.com/watch?v=${id}` : String(videoIdOrUrl || '').trim();
  if (!url) throw new Error('Invalid video URL or ID');
  const args = [
    '-J',
    '--no-playlist',
    '--no-warnings',
  ];
  if (cookiesFile) args.push('--cookies', cookiesFile);
  args.push(url);
  const results = await runYtDlpJsonLines(args, 45000);
  const info = results[0];
  if (!info) throw new Error('No video metadata returned by yt-dlp');

  const streams = selectStreams(info.formats);
  const chapters = Array.isArray(info.chapters)
    ? info.chapters.map((c) => ({
      title: String(c.title || 'Chapter'),
      start: Number(c.start_time) || 0,
      end: Number(c.end_time) || 0,
    }))
    : [];

  return {
    id: String(info.id || id),
    url: info.webpage_url || url,
    title: String(info.title || 'Untitled'),
    description: String(info.description || ''),
    channelName: String(info.channel || info.uploader || 'YouTube'),
    channelUrl: String(info.channel_url || info.uploader_url || ''),
    subscriberCount: typeof info.channel_follower_count === 'number' ? info.channel_follower_count : -1,
    thumbnailUrl: String(info.thumbnail || `https://i.ytimg.com/vi/${id}/hqdefault.jpg`),
    durationSeconds: Number(info.duration) || 0,
    viewCount: typeof info.view_count === 'number' ? info.view_count : -1,
    likeCount: typeof info.like_count === 'number' ? info.like_count : -1,
    uploadDate: formatUploadDate(info.upload_date || info.release_date || ''),
    isLive: Boolean(info.is_live),
    chapters,
    ...streams,
    resolvedBy: 'ytdlp',
  };
}

class DownloadManager {
  constructor() {
    this.active = new Map();
  }

  start(opts, onEvent) {
    const id = opts.id || `dl_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`;
    const { ytdlp, ffmpegDir } = getBinPaths();
    const downloadDir = opts.downloadDir;
    fs.mkdirSync(downloadDir, { recursive: true });

    const safeTitle = sanitizeFileName(opts.title || opts.videoId || 'video');
    const outTemplate = path.join(downloadDir, `${safeTitle} [%(id)s].%(ext)s`);

    const args = [
      '--newline',
      '--no-playlist',
      '--no-warnings',
      '--concurrent-fragments', '4',
      '-o', outTemplate,
    ];
    if (opts.cookiesFile) {
      args.push('--cookies', opts.cookiesFile);
    }
    if (ffmpegDir) {
      args.push('--ffmpeg-location', ffmpegDir);
    }

    if (opts.mode === 'audio') {
      const fmt = ['mp3', 'm4a', 'opus'].includes(opts.audioFormat) ? opts.audioFormat : 'mp3';
      args.push('-f', 'bestaudio/best', '-x', '--audio-format', fmt, '--embed-metadata');
      if (ffmpegDir) args.push('--embed-thumbnail');
    } else {
      const q = String(opts.quality || '720');
      const formatSpec = q === 'best'
        ? 'bestvideo[ext=mp4]+bestaudio[ext=m4a]/bestvideo+bestaudio/best'
        : `bestvideo[height<=${parseInt(q, 10) || 720}][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=${parseInt(q, 10) || 720}]+bestaudio/best[height<=${parseInt(q, 10) || 720}]/best`;
      args.push('-f', formatSpec, '--merge-output-format', 'mp4');
    }

    if (opts.subtitles) {
      args.push('--write-auto-subs', '--sub-lang', 'en', '--convert-subs', 'srt');
    }
    args.push(opts.url);

    const record = {
      id,
      videoId: opts.videoId || extractVideoId(opts.url),
      title: opts.title || 'Download',
      channelName: opts.channelName || '',
      thumbnailUrl: opts.thumbnailUrl || '',
      mode: opts.mode || 'video',
      quality: opts.mode === 'audio' ? (opts.audioFormat || 'mp3').toUpperCase() : `${opts.quality || '720'}p`,
      status: 'running',
      percent: 0,
      sizeText: '',
      speedText: '',
      etaText: '',
      filePath: '',
      error: '',
      createdAt: Date.now(),
    };
    onEvent({ ...record });

    const proc = spawn(ytdlp, args, { windowsHide: true });
    this.active.set(id, proc);

    let lastOutput = '';
    const handleLine = (line) => {
      const clean = line.trim();
      if (!clean) return;
      lastOutput = clean;
      const prog = parseYtDlpProgress(clean);
      if (!prog) return;
      if (prog.phase === 'downloading') {
        record.percent = Math.max(record.percent, prog.percent);
        record.sizeText = prog.sizeText || record.sizeText;
        record.speedText = prog.speedText;
        record.etaText = prog.etaText;
        record.status = 'running';
        onEvent({ ...record });
      } else if (prog.phase === 'merging') {
        record.percent = 99;
        record.speedText = '';
        record.etaText = '';
        record.status = 'merging';
        onEvent({ ...record });
      } else if (prog.phase === 'destination' && prog.path) {
        record.filePath = prog.path;
        onEvent({ ...record });
      }
    };

    let stdoutBuf = '';
    proc.stdout.on('data', (chunk) => {
      stdoutBuf += chunk.toString('utf8');
      const lines = stdoutBuf.split(/\r?\n/);
      stdoutBuf = lines.pop() || '';
      lines.forEach(handleLine);
    });

    let stderrBuf = '';
    proc.stderr.on('data', (chunk) => {
      stderrBuf += chunk.toString('utf8');
      const lines = stderrBuf.split(/\r?\n/);
      stderrBuf = lines.pop() || '';
      lines.forEach(handleLine);
    });

    proc.on('error', (err) => {
      this.active.delete(id);
      record.status = 'failed';
      record.error = `Could not start yt-dlp: ${err.message}`;
      onEvent({ ...record });
    });

    proc.on('close', (code) => {
      if (stdoutBuf.trim()) handleLine(stdoutBuf);
      if (stderrBuf.trim()) handleLine(stderrBuf);
      const wasCancelled = !this.active.has(id);
      this.active.delete(id);
      if (wasCancelled) return;
      if (code === 0) {
        record.status = 'completed';
        record.percent = 100;
        record.speedText = '';
        record.etaText = '';
      } else {
        record.status = 'failed';
        record.error = lastOutput || `yt-dlp exited with code ${code}`;
      }
      onEvent({ ...record });
    });

    return record;
  }

  cancel(id) {
    const proc = this.active.get(id);
    if (!proc) return false;
    this.active.delete(id);
    try {
      if (process.platform === 'win32' && proc.pid) {
        spawn('taskkill', ['/pid', String(proc.pid), '/f', '/t'], { windowsHide: true });
      } else {
        proc.kill('SIGTERM');
      }
    } catch {
      // ignore
    }
    return true;
  }

  cancelAll() {
    for (const id of [...this.active.keys()]) {
      this.cancel(id);
    }
  }
}

module.exports = {
  searchVideos,
  getFeed,
  getChannelVideos,
  getStreamInfo,
  selectStreams,
  normalizeEntry,
  DownloadManager,
};
