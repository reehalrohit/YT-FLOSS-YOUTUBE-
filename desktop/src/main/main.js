'use strict';

const { app, BrowserWindow, ipcMain, dialog, shell, session } = require('electron');
const path = require('node:path');
const fs = require('node:fs');
const http = require('node:http');
const crypto = require('node:crypto');
const { spawn } = require('node:child_process');

const { THEMES, getThemeById } = require('./themes');
const { AppStore } = require('./store');
const { getBinPaths, getYtDlpVersion, checkFfmpegAvailable, updateYtDlp } = require('./binManager');
const { searchVideos, getFeed, getChannelVideos, getStreamInfo, DownloadManager } = require('./ytdlp');
const { fetchSponsorSegments, fetchRydVotes, fetchSearchSuggestions, checkForUpdates } = require('./communityApis');
const { isSafeHttpUrl } = require('./formatters');

let mainWindow = null;
let store = null;
const downloader = new DownloadManager();

// Loopback-only FFmpeg remux proxy for adaptive 1080p+/4K video+audio playback inside <video>
const muxToken = crypto.randomBytes(18).toString('hex');
const muxEntries = new Map();
let muxServer = null;
let muxPort = 0;

function startMuxProxy() {
  return new Promise((resolve) => {
    const server = http.createServer((req, res) => {
      try {
        const reqUrl = new URL(req.url || '/', 'http://127.0.0.1');
        const expectedPrefix = `/stream/${muxToken}/`;
        if (!reqUrl.pathname.startsWith(expectedPrefix)) {
          res.writeHead(404);
          return res.end('Not found');
        }
        const key = reqUrl.pathname.slice(expectedPrefix.length);
        const entry = muxEntries.get(key);
        if (!entry) {
          res.writeHead(404);
          return res.end('Expired');
        }

        const { ffmpeg } = getBinPaths();
        res.writeHead(200, {
          'Content-Type': 'video/mp4',
          'Cache-Control': 'no-store',
          'X-Content-Type-Options': 'nosniff',
        });

        const args = [
          '-loglevel', 'error',
          '-reconnect', '1',
          '-reconnect_streamed', '1',
          '-reconnect_delay_max', '5',
          '-i', entry.videoUrl,
          '-i', entry.audioUrl,
          '-map', '0:v:0',
          '-map', '1:a:0',
          '-c:v', 'copy',
          '-c:a', 'aac',
          '-b:a', '160k',
          '-movflags', 'frag_keyframe+empty_moov+default_base_moof',
          '-f', 'mp4',
          'pipe:1',
        ];
        const proc = spawn(ffmpeg, args, { windowsHide: true });
        proc.stdout.pipe(res);
        proc.on('error', () => {
          if (!res.headersSent) res.writeHead(500);
          res.end();
        });
        req.on('close', () => {
          try { proc.kill('SIGTERM'); } catch {}
        });
      } catch {
        if (!res.headersSent) res.writeHead(500);
        res.end();
      }
    });

    server.listen(0, '127.0.0.1', () => {
      const addr = server.address();
      muxPort = addr && typeof addr === 'object' ? addr.port : 0;
      muxServer = server;
      resolve(muxPort);
    });
    server.on('error', () => resolve(0));
  });
}

function registerMuxStream(videoUrl, audioUrl) {
  if (!muxPort || !isSafeHttpUrl(videoUrl) || !isSafeHttpUrl(audioUrl)) return null;
  const key = crypto.randomBytes(12).toString('hex');
  muxEntries.set(key, { videoUrl, audioUrl, createdAt: Date.now() });
  // Keep only recent entries
  if (muxEntries.size > 16) {
    const oldest = muxEntries.keys().next().value;
    muxEntries.delete(oldest);
  }
  return `http://127.0.0.1:${muxPort}/stream/${muxToken}/${key}`;
}

function createWindow() {
  const activeTheme = getThemeById(store.getState().settings.themeId);
  const iconPath = path.join(__dirname, '..', '..', 'assets', process.platform === 'win32' ? 'icon.ico' : 'icon.png');

  mainWindow = new BrowserWindow({
    width: 1280,
    height: 820,
    minWidth: 900,
    minHeight: 620,
    backgroundColor: activeTheme.background,
    title: 'YT Floss',
    icon: fs.existsSync(iconPath) ? iconPath : undefined,
    autoHideMenuBar: true,
    show: false,
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
      spellcheck: false,
    },
  });

  mainWindow.once('ready-to-show', () => {
    mainWindow.show();
  });

  mainWindow.webContents.setWindowOpenHandler(({ url }) => {
    if (isSafeHttpUrl(url)) shell.openExternal(url);
    return { action: 'deny' };
  });

  mainWindow.webContents.on('will-navigate', (event, url) => {
    if (!url.startsWith('file://')) {
      event.preventDefault();
      if (isSafeHttpUrl(url)) shell.openExternal(url);
    }
  });

  mainWindow.loadFile(path.join(__dirname, '..', 'renderer', 'index.html'));
  mainWindow.on('closed', () => {
    mainWindow = null;
  });
}

function wireHeaderRules() {
  session.defaultSession.webRequest.onBeforeSendHeaders(
    { urls: ['*://*.googlevideo.com/*', '*://*.ytimg.com/*'] },
    (details, callback) => {
      const headers = { ...details.requestHeaders };
      headers.Referer = 'https://www.youtube.com/';
      headers.Origin = 'https://www.youtube.com';
      callback({ requestHeaders: headers });
    },
  );
}

function wireIpc() {
  ipcMain.handle('app:bootstrap', async () => {
    const state = store.getState();
    const [ytdlpVersion, ffmpegInfo] = await Promise.all([getYtDlpVersion(), checkFfmpegAvailable()]);
    return {
      version: app.getVersion(),
      themes: THEMES,
      state,
      profile: store.getTopProfileSummary(),
      binaries: {
        ...getBinPaths(),
        ytdlpVersion,
        ffmpegInfo,
      },
    };
  });

  ipcMain.handle('app:version', () => app.getVersion());
  ipcMain.handle('app:check-updates', () => checkForUpdates(app.getVersion()));

  ipcMain.handle('settings:update', (_e, patch) => {
    const next = store.updateSettings(patch);
    if (mainWindow && patch && patch.themeId) {
      mainWindow.setBackgroundColor(getThemeById(next.themeId).background);
    }
    return next;
  });

  ipcMain.handle('settings:choose-download-dir', async () => {
    const result = await dialog.showOpenDialog(mainWindow, {
      title: 'Choose download folder',
      properties: ['openDirectory', 'createDirectory'],
      defaultPath: store.getState().settings.downloadDir,
    });
    if (result.canceled || !result.filePaths[0]) return null;
    const dir = result.filePaths[0];
    store.updateSettings({ downloadDir: dir });
    return dir;
  });

  ipcMain.handle('backup:export', async () => {
    const result = await dialog.showSaveDialog(mainWindow, {
      title: 'Export YT Floss Backup',
      defaultPath: `yt-floss-backup-${new Date().toISOString().slice(0, 10)}.json`,
      filters: [{ name: 'JSON Backup', extensions: ['json'] }],
    });
    if (result.canceled || !result.filePath) return { ok: false };
    fs.writeFileSync(result.filePath, store.exportBackupJson(), 'utf8');
    return { ok: true, filePath: result.filePath };
  });

  ipcMain.handle('backup:import', async () => {
    const result = await dialog.showOpenDialog(mainWindow, {
      title: 'Import YT Floss Backup',
      properties: ['openFile'],
      filters: [{ name: 'JSON Backup', extensions: ['json'] }],
    });
    if (result.canceled || !result.filePaths[0]) return { ok: false };
    const raw = fs.readFileSync(result.filePaths[0], 'utf8');
    const state = store.importBackupJson(raw);
    return { ok: true, state, profile: store.getTopProfileSummary() };
  });

  ipcMain.handle('media:feed', async (_e, category) => {
    const topTopics = store.getTopProfileSummary().topics;
    const raw = await getFeed(category, topTopics);
    const hideShorts = Boolean(store.getState().settings.hideShorts);
    const filtered = hideShorts ? raw.filter((v) => !v.isShort) : raw;
    return category === 'for_you' ? store.rankVideos(filtered) : filtered;
  });

  ipcMain.handle('media:search', async (_e, query, limit) => {
    store.recordSearch(query);
    const raw = await searchVideos(query, limit);
    const hideShorts = Boolean(store.getState().settings.hideShorts);
    return hideShorts ? raw.filter((v) => !v.isShort) : raw;
  });

  ipcMain.handle('media:suggest', (_e, query) => fetchSearchSuggestions(query));
  ipcMain.handle('media:channel', (_e, channelUrl) => getChannelVideos(channelUrl));
  ipcMain.handle('media:stream', (_e, videoIdOrUrl) => getStreamInfo(videoIdOrUrl));
  ipcMain.handle('media:mux-url', (_e, videoUrl, audioUrl) => registerMuxStream(videoUrl, audioUrl));
  ipcMain.handle('media:sponsor', (_e, videoId) => fetchSponsorSegments(videoId));
  ipcMain.handle('media:ryd', (_e, videoId) => fetchRydVotes(videoId));

  ipcMain.handle('state:toggle-sub', (_e, channel) => store.toggleSubscription(channel));
  ipcMain.handle('state:toggle-watch-later', (_e, video) => store.toggleWatchLater(video));
  ipcMain.handle('state:toggle-like', (_e, video) => store.toggleLike(video));
  ipcMain.handle('state:record-watch', (_e, video, progress, duration) => {
    const history = store.recordWatch(video, progress, duration);
    return { history, profile: store.getTopProfileSummary() };
  });
  ipcMain.handle('state:clear-history', () => store.clearHistory());
  ipcMain.handle('state:hide-video', (_e, videoId) => store.hideVideo(videoId));
  ipcMain.handle('state:mute-channel', (_e, name) => store.muteChannel(name));
  ipcMain.handle('state:create-playlist', (_e, name) => store.createPlaylist(name));
  ipcMain.handle('state:delete-playlist', (_e, id) => store.deletePlaylist(id));
  ipcMain.handle('state:toggle-playlist-video', (_e, playlistId, video) => store.toggleVideoInPlaylist(playlistId, video));
  ipcMain.handle('state:profile-summary', () => store.getTopProfileSummary());
  ipcMain.handle('state:reset-profile', () => store.resetTasteProfile());

  ipcMain.handle('dl:start', (_e, opts) => {
    const settings = store.getState().settings;
    const downloadDir = opts.downloadDir || settings.downloadDir;
    return downloader.start(
      {
        ...opts,
        downloadDir,
        audioFormat: opts.audioFormat || settings.audioFormat,
        subtitles: Boolean(opts.subtitles ?? settings.downloadSubtitles),
      },
      (record) => {
        store.upsertDownload(record);
        if (mainWindow && !mainWindow.isDestroyed()) {
          mainWindow.webContents.send('dl:progress', record);
        }
      },
    );
  });

  ipcMain.handle('dl:cancel', (_e, id) => {
    const ok = downloader.cancel(id);
    if (ok) {
      store.upsertDownload({ id, status: 'cancelled', speedText: '', etaText: '' });
      if (mainWindow && !mainWindow.isDestroyed()) {
        mainWindow.webContents.send('dl:progress', { id, status: 'cancelled', speedText: '', etaText: '' });
      }
    }
    return ok;
  });

  ipcMain.handle('dl:remove', (_e, id) => store.removeDownload(id));

  ipcMain.handle('shell:open-path', async (_e, filePath) => {
    if (!filePath || !fs.existsSync(filePath)) return 'File not found';
    return shell.openPath(filePath);
  });

  ipcMain.handle('shell:show-in-folder', (_e, filePath) => {
    if (filePath && fs.existsSync(filePath)) {
      shell.showItemInFolder(filePath);
      return true;
    }
    const dir = store.getState().settings.downloadDir;
    if (dir && fs.existsSync(dir)) {
      shell.openPath(dir);
      return true;
    }
    return false;
  });

  ipcMain.handle('shell:open-external', (_e, url) => {
    if (!isSafeHttpUrl(url)) return false;
    shell.openExternal(url);
    return true;
  });

  ipcMain.handle('bin:status', async () => {
    const [ytdlpVersion, ffmpegInfo] = await Promise.all([getYtDlpVersion(), checkFfmpegAvailable()]);
    return { ...getBinPaths(), ytdlpVersion, ffmpegInfo };
  });

  ipcMain.handle('bin:update-ytdlp', () => updateYtDlp());
}

const gotLock = app.requestSingleInstanceLock();
if (!gotLock) {
  app.quit();
} else {
  app.on('second-instance', () => {
    if (mainWindow) {
      if (mainWindow.isMinimized()) mainWindow.restore();
      mainWindow.focus();
    }
  });

  app.whenReady().then(async () => {
    store = new AppStore(path.join(app.getPath('userData'), 'yt-floss-data.json'));
    wireHeaderRules();
    await startMuxProxy();
    wireIpc();
    createWindow();
  });

  app.on('before-quit', () => {
    downloader.cancelAll();
    if (muxServer) {
      try { muxServer.close(); } catch {}
    }
  });

  app.on('window-all-closed', () => {
    if (process.platform !== 'darwin') app.quit();
  });
}
