'use strict';

const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('ytfloss', {
  getBootstrap: () => ipcRenderer.invoke('app:bootstrap'),
  updateSettings: (patch) => ipcRenderer.invoke('settings:update', patch),
  chooseDownloadDir: () => ipcRenderer.invoke('settings:choose-download-dir'),
  exportBackup: () => ipcRenderer.invoke('backup:export'),
  importBackup: () => ipcRenderer.invoke('backup:import'),

  getFeed: (category) => ipcRenderer.invoke('media:feed', category),
  search: (query, limit) => ipcRenderer.invoke('media:search', query, limit),
  suggest: (query) => ipcRenderer.invoke('media:suggest', query),
  getChannelVideos: (channelUrl) => ipcRenderer.invoke('media:channel', channelUrl),
  getStreamInfo: (videoIdOrUrl, overrideEngine) => ipcRenderer.invoke('media:stream', videoIdOrUrl, overrideEngine),
  getComments: (videoIdOrUrl) => ipcRenderer.invoke('media:comments', videoIdOrUrl),
  getMuxUrl: (videoUrl, audioUrl) => ipcRenderer.invoke('media:mux-url', videoUrl, audioUrl),
  getSponsorSegments: (videoId) => ipcRenderer.invoke('media:sponsor', videoId),
  getRydVotes: (videoId) => ipcRenderer.invoke('media:ryd', videoId),

  toggleSubscription: (channel) => ipcRenderer.invoke('state:toggle-sub', channel),
  toggleWatchLater: (video) => ipcRenderer.invoke('state:toggle-watch-later', video),
  toggleLike: (video) => ipcRenderer.invoke('state:toggle-like', video),
  recordWatch: (video, progress, duration) => ipcRenderer.invoke('state:record-watch', video, progress, duration),
  clearHistory: () => ipcRenderer.invoke('state:clear-history'),
  hideVideo: (videoId) => ipcRenderer.invoke('state:hide-video', videoId),
  muteChannel: (channelName) => ipcRenderer.invoke('state:mute-channel', channelName),
  createPlaylist: (name) => ipcRenderer.invoke('state:create-playlist', name),
  deletePlaylist: (id) => ipcRenderer.invoke('state:delete-playlist', id),
  toggleVideoInPlaylist: (playlistId, video) => ipcRenderer.invoke('state:toggle-playlist-video', playlistId, video),
  getProfileSummary: () => ipcRenderer.invoke('state:profile-summary'),
  resetTasteProfile: () => ipcRenderer.invoke('state:reset-profile'),

  startDownload: (opts) => ipcRenderer.invoke('dl:start', opts),
  cancelDownload: (id) => ipcRenderer.invoke('dl:cancel', id),
  removeDownload: (id) => ipcRenderer.invoke('dl:remove', id),
  openPath: (filePath) => ipcRenderer.invoke('shell:open-path', filePath),
  showInFolder: (filePath) => ipcRenderer.invoke('shell:show-in-folder', filePath),
  openExternal: (url) => ipcRenderer.invoke('shell:open-external', url),

  checkBinaries: () => ipcRenderer.invoke('bin:status'),
  updateYtDlp: () => ipcRenderer.invoke('bin:update-ytdlp'),
  checkForUpdates: () => ipcRenderer.invoke('app:check-updates'),
  getAppVersion: () => ipcRenderer.invoke('app:version'),

  openAccountSignIn: () => ipcRenderer.invoke('account:signin-window'),
  importCookiesText: (raw) => ipcRenderer.invoke('account:import-cookies-text', raw),
  importCookiesFile: () => ipcRenderer.invoke('account:import-cookies-file'),
  signOutAccount: () => ipcRenderer.invoke('account:signout'),
  refreshAccountProfile: () => ipcRenderer.invoke('account:refresh-profile'),
  syncAccount: () => ipcRenderer.invoke('account:sync'),
  getAccountHomeFeed: () => ipcRenderer.invoke('account:home-feed'),
  getAccountSubscriptionsFeed: () => ipcRenderer.invoke('account:subscriptions-feed'),

  onDownloadProgress: (callback) => {
    const handler = (_event, record) => callback(record);
    ipcRenderer.on('dl:progress', handler);
    return () => ipcRenderer.removeListener('dl:progress', handler);
  },
  onAccountChanged: (callback) => {
    const handler = (_event, account) => callback(account);
    ipcRenderer.on('account:changed', handler);
    return () => ipcRenderer.removeListener('account:changed', handler);
  },
});
