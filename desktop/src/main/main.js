'use strict';

const { app, BrowserWindow, ipcMain, dialog, shell, session, safeStorage } = require('electron');
const path = require('node:path');
const fs = require('node:fs');
const http = require('node:http');
const crypto = require('node:crypto');
const { spawn } = require('node:child_process');

const { THEMES, getThemeById } = require('./themes');
const { AppStore } = require('./store');
const { CookieStore, hasAuthCookieSet } = require('./cookieStore');
const { InnerTubeClient } = require('./innerTube');
const { getBinPaths, getYtDlpVersion, checkFfmpegAvailable, checkJavaAvailable, updateYtDlp } = require('./binManager');
const { NewPipeClient, resolveWithFallback } = require('./newpipe');
const { searchVideos, getFeed, getChannelVideos, getStreamInfo, DownloadManager } = require('./ytdlp');
const { fetchSponsorSegments, fetchRydVotes, fetchSearchSuggestions, checkForUpdates } = require('./communityApis');
const { isSafeHttpUrl } = require('./formatters');

const AUTH_PARTITION = 'persist:youtube-auth';
const CHROME_UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36';

let mainWindow = null;
let authWindow = null;
let store = null;
let cookieStore = null;
let innerTube = null;
const newPipeClient = new NewPipeClient();
const downloader = new DownloadManager();

function activeCookiesFile() {
  if (!cookieStore || !store?.getState().settings.useAccountCookies) return null;
  return cookieStore.getRuntimeCookiesFile();
}

function activeCookieHeader(url = 'https://www.youtube.com/') {
  if (!cookieStore || !store?.getState().settings.useAccountCookies) return '';
  return cookieStore.getCookieHeader(url) || '';
}

function notifyAccountChanged() {
  if (mainWindow && !mainWindow.isDestroyed() && cookieStore) {
    mainWindow.webContents.send('account:changed', cookieStore.getAccountState());
  }
}

function isAllowedAuthNav(urlStr) {
  try {
    const u = new URL(urlStr);
    if (u.protocol !== 'https:') return false;
    const h = u.hostname.toLowerCase();
    return h === 'youtube.com' || h.endsWith('.youtube.com')
      || h === 'google.com' || h.endsWith('.google.com')
      || h.endsWith('.googleapis.com') || h.endsWith('.gstatic.com')
      || h === 'accounts.youtube.com';
  } catch {
    return false;
  }
}

function mapElectronCookies(cookies) {
  return (cookies || []).map((c) => ({
    domain: String(c.domain || '.youtube.com'),
    includeSubdomains: Boolean(String(c.domain || '').startsWith('.')),
    path: String(c.path || '/'),
    secure: c.secure !== false,
    expires: Math.max(0, Math.floor(Number(c.expirationDate) || 0)),
    name: String(c.name || ''),
    value: String(c.value || ''),
  }));
}

async function openSignInWindow() {
  if (authWindow && !authWindow.isDestroyed()) {
    authWindow.focus();
    return { ok: false, message: 'Sign-in window is already open.' };
  }

  return new Promise((resolve) => {
    let settled = false;
    const authSession = session.fromPartition(AUTH_PARTITION);
    const finish = async (fromAuto) => {
      if (settled) return;
      settled = true;
      try {
        const ytCookies = await authSession.cookies.get({ domain: 'youtube.com' });
        const gCookies = await authSession.cookies.get({ domain: 'google.com' });
        const mapped = mapElectronCookies([...ytCookies, ...gCookies]);
        if (mapped.length > 0 && hasAuthCookieSet(mapped)) {
          cookieStore.saveCookies(mapped, 'Built-in Sign-In');
          const profile = await innerTube.fetchAccountProfile(store.getState().settings.region).catch(() => null);
          if (profile) cookieStore.setProfile(profile);
          notifyAccountChanged();
          if (authWindow && !authWindow.isDestroyed()) authWindow.close();
          return resolve({ ok: true, account: cookieStore.getAccountState() });
        }
        if (fromAuto) {
          settled = false;
          return;
        }
        resolve({ ok: false, message: 'Sign-in cancelled before YouTube session cookies were set.' });
      } catch (err) {
        if (fromAuto) {
          settled = false;
          return;
        }
        resolve({ ok: false, message: err.message });
      }
    };

    authWindow = new BrowserWindow({
      width: 540,
      height: 700,
      parent: mainWindow || undefined,
      modal: false,
      title: 'Sign in to YouTube — YT Floss',
      autoHideMenuBar: true,
      webPreferences: {
        partition: AUTH_PARTITION,
        contextIsolation: true,
        nodeIntegration: false,
        sandbox: true,
      },
    });
    authWindow.webContents.setUserAgent(CHROME_UA);

    authWindow.webContents.setWindowOpenHandler(({ url }) => {
      if (isAllowedAuthNav(url)) {
        authWindow.loadURL(url);
      } else if (isSafeHttpUrl(url)) {
        shell.openExternal(url);
      }
      return { action: 'deny' };
    });

    authWindow.webContents.on('will-navigate', (event, url) => {
      if (!isAllowedAuthNav(url)) {
        event.preventDefault();
      }
    });

    const maybeAutoCapture = async (url) => {
      try {
        const u = new URL(url);
        if (u.hostname.endsWith('youtube.com') && !u.pathname.startsWith('/signin')) {
          const ytCookies = await authSession.cookies.get({ domain: 'youtube.com' });
          if (ytCookies.some((c) => c.name === 'SAPISID' || c.name === '__Secure-3PAPISID')) {
            setTimeout(() => finish(true), 800);
          }
        }
      } catch {
        // ignore
      }
    };

    authWindow.webContents.on('did-navigate', (_e, url) => maybeAutoCapture(url));
    authWindow.webContents.on('did-navigate-in-page', (_e, url) => maybeAutoCapture(url));
    authWindow.on('closed', () => {
      authWindow = null;
      if (!settled) finish(false);
    });

    authWindow.loadURL('https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fwww.youtube.com%2F');
  });
}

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
    const [ytdlpVersion, ffmpegInfo, javaInfo, npPing] = await Promise.all([
      getYtDlpVersion(),
      checkFfmpegAvailable(),
      checkJavaAvailable(),
      newPipeClient.ping(),
    ]);
    return {
      version: app.getVersion(),
      themes: THEMES,
      state,
      account: cookieStore.getAccountState(),
      profile: store.getTopProfileSummary(),
      binaries: {
        ...getBinPaths(),
        ytdlpVersion,
        ffmpegInfo,
        javaInfo,
        newpipeVersion: npPing?.version || null,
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
    const settings = store.getState().settings;
    const region = settings.region || 'US';
    const engine = settings.streamEngine || 'auto';
    const topTopics = store.getTopProfileSummary().topics;
    let raw;
    if (engine === 'newpipe' || engine === 'auto') {
      raw = await newPipeClient.getFeed(category, region, activeCookieHeader()).catch(async (err) => {
        if (engine === 'newpipe') throw err;
        return getFeed(category, topTopics, activeCookiesFile());
      });
    } else {
      raw = await getFeed(category, topTopics, activeCookiesFile());
    }
    const hideShorts = Boolean(settings.hideShorts);
    const filtered = hideShorts ? raw.filter((v) => !v.isShort) : raw;
    return category === 'for_you' ? store.rankVideos(filtered) : filtered;
  });

  ipcMain.handle('media:search', async (_e, query, limit) => {
    store.recordSearch(query);
    const settings = store.getState().settings;
    const region = settings.region || 'US';
    const engine = settings.streamEngine || 'auto';
    let raw;
    if (engine === 'newpipe' || engine === 'auto') {
      raw = await newPipeClient.searchVideos(query, limit || 24, region, activeCookieHeader()).catch(async (err) => {
        if (engine === 'newpipe') throw err;
        return searchVideos(query, limit, activeCookiesFile());
      });
    } else {
      raw = await searchVideos(query, limit, activeCookiesFile());
    }
    const hideShorts = Boolean(settings.hideShorts);
    return hideShorts ? raw.filter((v) => !v.isShort) : raw;
  });

  ipcMain.handle('media:suggest', async (_e, query) => {
    const region = store.getState().settings.region || 'US';
    return newPipeClient.getSuggestions(query, region).catch(() => fetchSearchSuggestions(query));
  });

  ipcMain.handle('media:channel', async (_e, channelUrl) => {
    const settings = store.getState().settings;
    const region = settings.region || 'US';
    const engine = settings.streamEngine || 'auto';
    if (engine === 'newpipe' || engine === 'auto') {
      return newPipeClient.getChannelVideos(channelUrl, 24, region, activeCookieHeader()).catch(async (err) => {
        if (engine === 'newpipe') throw err;
        return getChannelVideos(channelUrl, 24, activeCookiesFile());
      });
    }
    return getChannelVideos(channelUrl, 24, activeCookiesFile());
  });

  ipcMain.handle('media:stream', async (_e, videoIdOrUrl, overrideEngine) => {
    const settings = store.getState().settings;
    const region = settings.region || 'US';
    const engine = overrideEngine || settings.streamEngine || 'auto';
    const url = /^[a-zA-Z0-9_-]{11}$/.test(String(videoIdOrUrl || '').trim())
      ? `https://www.youtube.com/watch?v=${String(videoIdOrUrl).trim()}`
      : String(videoIdOrUrl || '').trim();
    return resolveWithFallback(
      engine,
      () => newPipeClient.getStreamInfo(url, region, activeCookieHeader(url)),
      () => getStreamInfo(url, activeCookiesFile()),
    );
  });

  ipcMain.handle('media:comments', (_e, videoIdOrUrl) => {
    const region = store.getState().settings.region || 'US';
    const url = /^[a-zA-Z0-9_-]{11}$/.test(String(videoIdOrUrl || '').trim())
      ? `https://www.youtube.com/watch?v=${String(videoIdOrUrl).trim()}`
      : String(videoIdOrUrl || '').trim();
    return newPipeClient.getComments(url, 30, region, activeCookieHeader(url));
  });

  ipcMain.handle('media:mux-url', (_e, videoUrl, audioUrl) => registerMuxStream(videoUrl, audioUrl));
  ipcMain.handle('media:sponsor', (_e, videoId) => fetchSponsorSegments(videoId));
  ipcMain.handle('media:ryd', (_e, videoId) => fetchRydVotes(videoId));

  // YouTube Account Sign-In & Sync
  ipcMain.handle('account:signin-window', () => openSignInWindow());

  ipcMain.handle('account:import-cookies-text', async (_e, raw) => {
    try {
      cookieStore.saveFromRawInput(raw, 'Imported Cookies');
      const profile = await innerTube.fetchAccountProfile(store.getState().settings.region).catch(() => null);
      if (profile) cookieStore.setProfile(profile);
      notifyAccountChanged();
      return { ok: true, account: cookieStore.getAccountState() };
    } catch (err) {
      return { ok: false, message: err.message };
    }
  });

  ipcMain.handle('account:import-cookies-file', async () => {
    const result = await dialog.showOpenDialog(mainWindow, {
      title: 'Import YouTube cookies.txt or JSON',
      properties: ['openFile'],
      filters: [
        { name: 'Cookie files', extensions: ['txt', 'json'] },
        { name: 'All files', extensions: ['*'] },
      ],
    });
    if (result.canceled || !result.filePaths[0]) return { ok: false, cancelled: true };
    try {
      const raw = fs.readFileSync(result.filePaths[0], 'utf8');
      cookieStore.saveFromRawInput(raw, 'Imported File');
      const profile = await innerTube.fetchAccountProfile(store.getState().settings.region).catch(() => null);
      if (profile) cookieStore.setProfile(profile);
      notifyAccountChanged();
      return { ok: true, account: cookieStore.getAccountState() };
    } catch (err) {
      return { ok: false, message: err.message };
    }
  });

  ipcMain.handle('account:signout', async () => {
    if (authWindow && !authWindow.isDestroyed()) authWindow.close();
    const authSession = session.fromPartition(AUTH_PARTITION);
    await authSession.clearStorageData().catch(() => {});
    const account = cookieStore.clear();
    notifyAccountChanged();
    return { ok: true, account };
  });

  ipcMain.handle('account:refresh-profile', async () => {
    if (!cookieStore.getAccountState().isSignedIn) return { ok: false, message: 'Not signed in.' };
    try {
      const profile = await innerTube.fetchAccountProfile(store.getState().settings.region);
      if (profile) cookieStore.setProfile(profile);
      notifyAccountChanged();
      return { ok: true, account: cookieStore.getAccountState() };
    } catch (err) {
      return { ok: false, message: err.message };
    }
  });

  ipcMain.handle('account:sync', async () => {
    if (!cookieStore.getAccountState().isSignedIn) {
      return { ok: false, message: 'Sign in first to sync your YouTube account.' };
    }
    const region = store.getState().settings.region || 'US';
    try {
      const [profile, subscriptions, watchLater, likedVideos, watchHistory, remotePlaylists] = await Promise.all([
        innerTube.fetchAccountProfile(region).catch(() => null),
        innerTube.fetchSubscribedChannels(region).catch(() => []),
        innerTube.fetchPlaylistVideos('WL', region).catch(() => []),
        innerTube.fetchPlaylistVideos('LL', region).catch(() => []),
        innerTube.fetchWatchHistory(region).catch(() => []),
        innerTube.fetchAccountPlaylists(region).catch(() => []),
      ]);
      if (profile) cookieStore.setProfile(profile);

      // Fetch first few custom playlists' videos
      const hydratedPlaylists = [];
      for (const pl of (remotePlaylists || []).slice(0, 8)) {
        const vids = await innerTube.fetchPlaylistVideos(pl.playlistId, region).catch(() => []);
        hydratedPlaylists.push({ playlistId: pl.playlistId, title: pl.title, videos: vids });
      }

      const nextState = store.mergeSyncedData({
        subscriptions,
        watchLater,
        likedVideos,
        watchHistory,
        playlists: hydratedPlaylists,
      });
      notifyAccountChanged();
      return {
        ok: true,
        account: cookieStore.getAccountState(),
        state: nextState,
        counts: {
          subscriptions: subscriptions.length,
          watchLater: watchLater.length,
          likedVideos: likedVideos.length,
          watchHistory: watchHistory.length,
          playlists: hydratedPlaylists.length,
        },
      };
    } catch (err) {
      return { ok: false, message: err.message };
    }
  });

  ipcMain.handle('account:home-feed', async () => {
    if (!cookieStore.getAccountState().isSignedIn) {
      throw new Error('Sign in to load your YouTube Home feed.');
    }
    const raw = await innerTube.fetchHomeRecommendations(store.getState().settings.region || 'US');
    const hideShorts = Boolean(store.getState().settings.hideShorts);
    return hideShorts ? raw.filter((v) => !v.isShort) : raw;
  });

  ipcMain.handle('account:subscriptions-feed', async () => {
    if (!cookieStore.getAccountState().isSignedIn) {
      throw new Error('Sign in to load your Subscriptions feed.');
    }
    const raw = await innerTube.fetchSubscriptionsFeed(store.getState().settings.region || 'US');
    const hideShorts = Boolean(store.getState().settings.hideShorts);
    return hideShorts ? raw.filter((v) => !v.isShort) : raw;
  });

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
        cookiesFile: activeCookiesFile(),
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
    const [ytdlpVersion, ffmpegInfo, javaInfo, npPing] = await Promise.all([
      getYtDlpVersion(),
      checkFfmpegAvailable(),
      checkJavaAvailable(),
      newPipeClient.ping(),
    ]);
    return {
      ...getBinPaths(),
      ytdlpVersion,
      ffmpegInfo,
      javaInfo,
      newpipeVersion: npPing?.version || null,
    };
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
    const dataDir = app.getPath('userData');
    store = new AppStore(path.join(dataDir, 'yt-floss-data.json'));
    cookieStore = new CookieStore(dataDir, safeStorage);
    innerTube = new InnerTubeClient(cookieStore);
    wireHeaderRules();
    await startMuxProxy();
    wireIpc();
    createWindow();
  });

  app.on('before-quit', () => {
    newPipeClient.close();
    downloader.cancelAll();
    if (muxServer) {
      try { muxServer.close(); } catch {}
    }
  });

  app.on('window-all-closed', () => {
    if (process.platform !== 'darwin') app.quit();
  });
}
