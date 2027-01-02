'use strict';

(function () {
  const api = window.ytfloss;

  const CATEGORIES = [
    { id: 'for_you', label: 'For You' },
    { id: 'trending', label: 'Trending' },
    { id: 'music', label: 'Music' },
    { id: 'gaming', label: 'Gaming' },
    { id: 'tech', label: 'Tech' },
    { id: 'live', label: 'Live' },
    { id: 'podcasts', label: 'Podcasts' },
  ];

  const SB_COLORS = {
    sponsor: '#00d400',
    intro: '#00ffff',
    outro: '#0202ed',
    selfpromo: '#ffff00',
    interaction: '#cc00ff',
    music_offtopic: '#ff9900',
  };

  const state = {
    version: '0.3.31',
    themes: [],
    data: null,
    account: null,
    profile: null,
    binaries: null,
    currentView: 'home',
    activeCategory: 'for_you',
    feedVideos: [],
    upNextList: [],
    currentVideo: null,
    currentStream: null,
    sponsorSegments: [],
    skippedUuids: new Set(),
    lastSkipFrom: null,
    rydVotes: null,
    audioOnly: false,
    theaterMode: false,
    commentsLoadedFor: null,
    prefetchedId: null,
    prefetchedStream: null,
    prefetchStartedFor: null,
    streamRetriedFor: null,
    speedBoostActive: false,
    speedBeforeBoost: 1,
    holdSpaceTimer: null,
    holdMouseTimer: null,
    ignoreNextVideoClick: false,
    sleepEndMs: 0,
    sleepEndOfVideo: false,
    sleepInterval: null,
    controlsTimer: null,
    suggestTimer: null,
    dlTargetVideo: null,
    dlMode: 'video',
    lastProgressSaveTs: 0,
    toastTimer: null,
    sbToastTimer: null,
  };

  // Safe DOM element builder (avoids innerHTML with untrusted data)
  function el(tag, attrs, ...children) {
    const node = document.createElement(tag);
    if (attrs) {
      for (const [k, v] of Object.entries(attrs)) {
        if (v == null || v === false) continue;
        if (k === 'class') node.className = v;
        else if (k === 'text') node.textContent = String(v);
        else if (k === 'style' && typeof v === 'object') Object.assign(node.style, v);
        else if (k.startsWith('on') && typeof v === 'function') node.addEventListener(k.slice(2).toLowerCase(), v);
        else node.setAttribute(k, v === true ? '' : String(v));
      }
    }
    for (const child of children.flat()) {
      if (child == null || child === false) continue;
      node.appendChild(typeof child === 'string' || typeof child === 'number' ? document.createTextNode(String(child)) : child);
    }
    return node;
  }

  function clear(node) {
    node.textContent = '';
  }

  function qs(id) {
    return document.getElementById(id);
  }

  function fmtDuration(sec) {
    const s = Math.max(0, Math.floor(Number(sec) || 0));
    if (!s) return '0:00';
    const h = Math.floor(s / 3600);
    const m = Math.floor((s % 3600) / 60);
    const r = s % 60;
    return h > 0 ? `${h}:${String(m).padStart(2, '0')}:${String(r).padStart(2, '0')}` : `${m}:${String(r).padStart(2, '0')}`;
  }

  function fmtCount(n) {
    const v = Number(n);
    if (!Number.isFinite(v) || v < 0) return '';
    if (v >= 1e9) return `${(v / 1e9).toFixed(1).replace(/\.0$/, '')}B`;
    if (v >= 1e6) return `${(v / 1e6).toFixed(1).replace(/\.0$/, '')}M`;
    if (v >= 1e3) return `${(v / 1e3).toFixed(1).replace(/\.0$/, '')}K`;
    return String(Math.floor(v));
  }

  function extractVideoId(input) {
    const raw = String(input || '').trim();
    if (/^[a-zA-Z0-9_-]{11}$/.test(raw)) return raw;
    const m = raw.match(/(?:v=|youtu\.be\/|shorts\/|embed\/|live\/)([a-zA-Z0-9_-]{11})/);
    return m ? m[1] : '';
  }

  const URL_RE = /https?:\/\/\S+/g;
  const TIMESTAMP_RE = /(?<![\d:.])(?:\d{1,2}:)?\d{1,2}:\d{2}(?![\d:])/g;

  function parseTimestampSeconds(token) {
    const parts = String(token || '').trim().split(':');
    if (parts.length < 2 || parts.length > 3) return null;
    if (!parts.every((p) => /^\d+$/.test(p))) return null;
    const nums = parts.map(Number);
    const sec = nums[nums.length - 1];
    const min = nums[nums.length - 2];
    if (sec < 0 || sec > 59) return null;
    if (parts.length === 3 && (min < 0 || min > 59)) return null;
    return nums.reduce((acc, n) => acc * 60 + n, 0);
  }

  function parseLinkSegments(text, maxDurationSeconds = 0) {
    const raw = String(text || '');
    if (!raw) return [];
    const hits = [];
    const urlRanges = [];
    for (const m of raw.matchAll(URL_RE)) {
      const start = m.index;
      const end = start + m[0].length;
      urlRanges.push([start, end]);
      if (m[0].endsWith('...') || m[0].endsWith('…')) continue;
      const clean = m[0].replace(/[.,)\];:!?"']+$/, '');
      if (clean.length <= 8 || !/^https?:\/\//i.test(clean)) continue;
      hits.push({ start, end: start + clean.length, type: 'url', value: clean });
    }
    for (const m of raw.matchAll(TIMESTAMP_RE)) {
      const start = m.index;
      if (urlRanges.some(([s, e]) => start >= s && start < e)) continue;
      const sec = parseTimestampSeconds(m[0]);
      if (sec === null) continue;
      if (maxDurationSeconds > 0 && sec > maxDurationSeconds) continue;
      hits.push({ start, end: start + m[0].length, type: 'time', value: m[0], seconds: sec });
    }
    hits.sort((a, b) => a.start - b.start);
    const out = [];
    let cursor = 0;
    for (const h of hits) {
      if (h.start < cursor) continue;
      if (h.start > cursor) out.push({ type: 'text', value: raw.slice(cursor, h.start) });
      out.push(h.type === 'time' ? { type: 'time', value: h.value, seconds: h.seconds } : { type: 'url', value: h.value });
      cursor = h.end;
    }
    if (cursor < raw.length) out.push({ type: 'text', value: raw.slice(cursor) });
    return out;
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
      const title = (after && before.length <= 3 ? after : before && !after ? before : after || before || `Chapter ${map.size + 1}`).slice(0, 80);
      map.set(sec, { title, start: sec, end: 0 });
    }
    return map.size >= 3 ? Array.from(map.values()).sort((a, b) => a.start - b.start) : [];
  }

  function appendRichText(container, text, maxDurationSeconds, onTimestampClick) {
    clear(container);
    const segments = parseLinkSegments(text, maxDurationSeconds);
    for (const seg of segments) {
      if (seg.type === 'text') {
        container.appendChild(document.createTextNode(seg.value));
      } else if (seg.type === 'time') {
        container.appendChild(el('button', {
          type: 'button',
          class: 'rich-ts',
          text: seg.value,
          onClick: () => onTimestampClick(seg.seconds),
        }));
      } else if (seg.type === 'url') {
        container.appendChild(el('a', {
          href: seg.value,
          class: 'rich-link',
          text: seg.value,
          onClick: (e) => {
            e.preventDefault();
            api.openExternal(seg.value);
          },
        }));
      }
    }
  }

  function formatSleepCountdown(remainingMs) {
    const ms = Number(remainingMs) || 0;
    if (ms <= 0) return '';
    const total = Math.floor(ms / 1000);
    return `${Math.floor(total / 60)}:${String(total % 60).padStart(2, '0')}`;
  }

  function filterPaletteCommands(commands, query) {
    const q = String(query || '').trim().toLowerCase();
    if (!q) return commands;
    return commands.filter((c) => {
      const hay = `${c.label || ''} ${c.group || ''} ${c.keywords || ''}`.toLowerCase();
      return q.split(/\s+/).every((part) => hay.includes(part));
    });
  }

  function showToast(msg) {
    const node = qs('toast');
    node.textContent = msg;
    node.classList.remove('hidden');
    clearTimeout(state.toastTimer);
    state.toastTimer = setTimeout(() => node.classList.add('hidden'), 2600);
  }

  function applyTheme(themeId) {
    const theme = state.themes.find((t) => t.id === themeId) || state.themes[0];
    if (!theme) return;
    const root = document.documentElement;
    root.style.colorScheme = theme.isLight ? 'light' : 'dark';
    root.style.setProperty('--bg', theme.background);
    root.style.setProperty('--surface', theme.surface);
    root.style.setProperty('--surface-variant', theme.surfaceVariant);
    root.style.setProperty('--surface-high', theme.surfaceHigh);
    root.style.setProperty('--primary', theme.primary);
    root.style.setProperty('--on-primary', theme.onPrimary);
    root.style.setProperty('--outline', theme.outline);
    root.style.setProperty('--on-bg', theme.onBackground);
    root.style.setProperty('--on-muted', theme.onSurfaceVariant);
    root.style.setProperty('--scrollbar-thumb', theme.isLight ? '#b0b0b0' : '#404040');
    qs('themeSwatchDot').style.background = theme.primary;
  }

  function updateDlBadge() {
    const activeCount = (state.data?.downloads || []).filter((d) => d.status === 'running' || d.status === 'merging').length;
    const badge = qs('dlBadge');
    badge.textContent = String(activeCount);
    badge.classList.toggle('hidden', activeCount === 0);
  }

  function setActiveNav(view) {
    document.querySelectorAll('.nav-item').forEach((btn) => {
      btn.classList.toggle('active', btn.dataset.view === view);
    });
  }

  function showSection(which) {
    qs('feedView').classList.toggle('hidden', which !== 'feed');
    qs('playerView').classList.toggle('hidden', which !== 'player');
    qs('panelView').classList.toggle('hidden', which !== 'panel');
  }

  function syncMiniPlayerVisibility() {
    const videoEl = qs('videoEl');
    const mini = qs('miniPlayer');
    const hasVideo = Boolean(state.currentVideo && videoEl.src);
    const showMini = hasVideo && state.currentView !== 'player';
    mini.classList.toggle('hidden', !showMini);

    const targetSlot = showMini ? qs('miniVideoSlot') : qs('videoSlot');
    if (videoEl.parentElement !== targetSlot) {
      targetSlot.appendChild(videoEl);
    }
    if (hasVideo) {
      qs('miniTitle').textContent = state.currentVideo.title || '';
      qs('miniChannel').textContent = state.currentVideo.channelName || '';
      qs('miniPlayPause').textContent = videoEl.paused ? '▶' : '⏸';
    }
  }

  function navigate(view) {
    state.currentView = view;
    setActiveNav(view);
    if (view === 'home') {
      showSection('feed');
      qs('categoryBar').classList.remove('hidden');
      qs('sectionHeader').classList.add('hidden');
      loadFeed(state.activeCategory);
    } else if (view === 'search') {
      showSection('feed');
      qs('categoryBar').classList.add('hidden');
      qs('sectionHeader').classList.remove('hidden');
      renderSectionHeader('Search Results');
      qs('searchInput').focus();
    } else if (view === 'player') {
      showSection('player');
    } else if (view === 'subscriptions') {
      showSection('panel');
      renderSubscriptionsPanel();
    } else if (view === 'playlists') {
      showSection('panel');
      renderPlaylistsPanel();
    } else if (view === 'watch_later') {
      showSection('feed');
      qs('categoryBar').classList.add('hidden');
      qs('sectionHeader').classList.remove('hidden');
      renderSectionHeader('Watch Later');
      renderVideoGrid(state.data.watchLater || [], 'No videos saved to Watch Later yet.');
    } else if (view === 'liked') {
      showSection('feed');
      qs('categoryBar').classList.add('hidden');
      qs('sectionHeader').classList.remove('hidden');
      renderSectionHeader('Liked Videos');
      renderVideoGrid(state.data.likedVideos || [], 'No liked videos yet. Like a video or sync your YouTube account.');
    } else if (view === 'history') {
      showSection('feed');
      qs('categoryBar').classList.add('hidden');
      qs('sectionHeader').classList.remove('hidden');
      renderSectionHeader('Watch History', el('button', {
        class: 'pill-btn subtle',
        type: 'button',
        text: 'Clear History',
        onClick: async () => {
          state.data.watchHistory = await api.clearHistory();
          renderVideoGrid([], 'Watch history cleared.');
          showToast('Watch history cleared');
        },
      }));
      renderVideoGrid(state.data.watchHistory || [], 'No watched videos yet.');
    } else if (view === 'downloads') {
      showSection('panel');
      renderDownloadsPanel();
    } else if (view === 'account') {
      showSection('panel');
      renderAccountPanel();
    } else if (view === 'profile') {
      showSection('panel');
      renderProfilePanel();
    } else if (view === 'settings') {
      showSection('panel');
      renderSettingsPanel();
    }
    syncMiniPlayerVisibility();
    qs('contentArea').scrollTop = 0;
  }

  function updateAccountTopBar() {
    const acc = state.account;
    const avatarWrap = qs('accountTopAvatar');
    const label = qs('accountTopLabel');
    if (!avatarWrap || !label) return;
    clear(avatarWrap);
    if (acc && acc.isSignedIn) {
      const name = acc.profile?.name || 'YouTube';
      label.textContent = name.split(' ')[0].slice(0, 14);
      if (acc.profile?.avatarUrl) {
        avatarWrap.appendChild(el('img', {
          src: acc.profile.avatarUrl,
          alt: name,
          class: 'account-top-avatar',
        }));
      } else {
        avatarWrap.textContent = name.slice(0, 1).toUpperCase();
      }
    } else {
      avatarWrap.textContent = '?';
      label.textContent = 'Sign in';
    }
  }

  function renderAccountPanel() {
    const panel = qs('panelView');
    clear(panel);
    const acc = state.account || { isSignedIn: false };

    if (!acc.isSignedIn) {
      panel.appendChild(el('div', { class: 'panel-card' },
        el('h2', { text: 'YouTube Account Sign-In' }),
        el('div', { class: 'muted-small', style: { marginBottom: '14px' }, text: 'Optionally sign in to sync your personalized Home feed, Subscriptions, Watch Later, Liked Videos, Watch History, and Playlists, and pass cookies to yt-dlp for age-restricted videos. Credentials are stored locally encrypted with Windows DPAPI and never sent to third-party servers.' }),
        el('div', { class: 'account-actions-row' },
          el('button', {
            type: 'button',
            class: 'pill-btn primary',
            text: 'Sign in with YouTube',
            onClick: async () => {
              showToast('Opening YouTube sign-in window...');
              const res = await api.openAccountSignIn();
              if (res && res.ok) {
                state.account = res.account;
                updateAccountTopBar();
                renderCategories();
                renderAccountPanel();
                showToast('Signed in to YouTube!');
              } else if (res && res.message) {
                showToast(res.message);
              }
            },
          }),
          el('button', {
            type: 'button',
            class: 'pill-btn',
            text: 'Import cookies.txt / JSON',
            onClick: async () => {
              const res = await api.importCookiesFile();
              if (res && res.ok) {
                state.account = res.account;
                updateAccountTopBar();
                renderCategories();
                renderAccountPanel();
                showToast('Cookies imported & signed in!');
              } else if (res && !res.cancelled && res.message) {
                showToast(res.message);
              }
            },
          }),
          el('button', {
            type: 'button',
            class: 'pill-btn subtle',
            text: 'Paste Cookies',
            onClick: () => {
              qs('cookiePasteInput').value = '';
              qs('cookieDialog').showModal();
            },
          }),
        ),
      ));
      return;
    }

    const name = acc.profile?.name || 'Signed-In Account';
    const handle = acc.profile?.handle || '';
    const lastSync = acc.lastSyncMs ? new Date(acc.lastSyncMs).toLocaleString() : 'Not synced yet';
    const avatarNode = acc.profile?.avatarUrl
      ? el('img', { src: acc.profile.avatarUrl, alt: name, class: 'account-hero-avatar' })
      : el('div', { class: 'account-hero-avatar', text: name.slice(0, 1).toUpperCase() });

    const cookiesCheck = el('input', { type: 'checkbox', checked: Boolean(state.data.settings.useAccountCookies) });
    cookiesCheck.addEventListener('change', async () => {
      state.data.settings = await api.updateSettings({ useAccountCookies: cookiesCheck.checked });
      showToast(cookiesCheck.checked ? 'yt-dlp will use account cookies' : 'yt-dlp will run signed out');
    });

    panel.appendChild(el('div', { class: 'panel-card' },
      el('div', { class: 'account-hero' },
        avatarNode,
        el('div', {},
          el('h2', { style: { margin: '0 0 2px' }, text: name }),
          handle ? el('div', { class: 'muted-small', text: handle }) : null,
          el('div', { class: 'muted-small', text: `${acc.methodLabel || 'Signed in'} • ${acc.cookieCount} cookies • Last sync: ${lastSync}` }),
        ),
      ),
      el('label', { class: 'check-row' }, cookiesCheck, el('span', { text: 'Use account cookies with yt-dlp (age-restricted / Watch Later / private streams)' })),
      el('div', { class: 'account-actions-row' },
        el('button', {
          type: 'button',
          class: 'pill-btn primary',
          text: 'Sync Account Now',
          onClick: async () => {
            showToast('Syncing YouTube account...');
            const res = await api.syncAccount();
            if (res && res.ok) {
              state.account = res.account;
              state.data = res.state;
              updateAccountTopBar();
              renderAccountPanel();
              const c = res.counts;
              showToast(`Synced ${c.subscriptions} subs, ${c.watchLater} WL, ${c.likedVideos} liked, ${c.playlists} playlists`);
            } else {
              showToast(res?.message || 'Account sync failed');
            }
          },
        }),
        el('button', {
          type: 'button',
          class: 'pill-btn primary-soft',
          text: 'Open YouTube Home Feed',
          onClick: () => {
            state.activeCategory = 'yt_home';
            renderCategories();
            navigate('home');
          },
        }),
        el('button', {
          type: 'button',
          class: 'pill-btn',
          text: 'Subscriptions Feed',
          onClick: () => {
            state.activeCategory = 'yt_subs';
            renderCategories();
            navigate('home');
          },
        }),
        el('button', {
          type: 'button',
          class: 'pill-btn',
          text: 'Refresh Profile',
          onClick: async () => {
            const res = await api.refreshAccountProfile();
            if (res && res.ok) {
              state.account = res.account;
              updateAccountTopBar();
              renderAccountPanel();
              showToast('Profile refreshed');
            } else {
              showToast(res?.message || 'Could not refresh profile');
            }
          },
        }),
        el('button', {
          type: 'button',
          class: 'pill-btn danger',
          text: 'Sign Out',
          onClick: async () => {
            const res = await api.signOutAccount();
            state.account = res.account;
            if (state.activeCategory === 'yt_home' || state.activeCategory === 'yt_subs') {
              state.activeCategory = 'for_you';
            }
            updateAccountTopBar();
            renderCategories();
            renderAccountPanel();
            showToast('Signed out of YouTube');
          },
        }),
      ),
    ));
  }

  function renderSectionHeader(title, rightEl) {
    const hdr = qs('sectionHeader');
    clear(hdr);
    hdr.appendChild(el('h1', { text: title }));
    if (rightEl) hdr.appendChild(rightEl);
  }

  const MOOD_TINTS = {
    for_you: 'rgba(255, 65, 84, 0.14)',
    trending: 'rgba(255, 145, 0, 0.14)',
    music: 'rgba(79, 70, 229, 0.20)',
    gaming: 'rgba(16, 185, 129, 0.16)',
    tech: 'rgba(6, 182, 212, 0.16)',
    live: 'rgba(229, 57, 53, 0.18)',
    podcasts: 'rgba(147, 51, 234, 0.18)',
    yt_home: 'rgba(255, 65, 84, 0.14)',
    yt_subs: 'rgba(59, 130, 246, 0.16)',
  };

  function renderCategories() {
    const bar = qs('categoryBar');
    clear(bar);
    const cats = state.account?.isSignedIn
      ? [{ id: 'yt_home', label: 'YouTube Home' }, { id: 'yt_subs', label: 'Sub Feed' }, ...CATEGORIES]
      : CATEGORIES;
    const feedView = qs('feedView');
    if (feedView) {
      feedView.style.setProperty('--ambient-tint', MOOD_TINTS[state.activeCategory] || 'transparent');
    }
    let activeBtn = null;
    for (const cat of cats) {
      const isAct = state.activeCategory === cat.id;
      const btn = el('button', {
        type: 'button',
        class: `chip${isAct ? ' active' : ''}`,
        text: cat.label,
        onClick: () => {
          state.activeCategory = cat.id;
          renderCategories();
          loadFeed(cat.id);
        },
      });
      if (isAct) activeBtn = btn;
      bar.appendChild(btn);
    }
    if (activeBtn && typeof activeBtn.scrollIntoView === 'function') {
      activeBtn.scrollIntoView({ behavior: 'smooth', inline: 'center', block: 'nearest' });
    }
  }

  function setFeedStatus(text, isError = false) {
    const node = qs('feedStatus');
    if (!text) {
      node.classList.add('hidden');
      return;
    }
    node.textContent = text;
    node.classList.toggle('error', isError);
    node.classList.remove('hidden');
  }

  async function loadFeed(category) {
    setFeedStatus(category.startsWith('yt_') ? 'Loading signed-in YouTube feed...' : 'Loading videos...');
    clear(qs('videoGrid'));
    try {
      let list = [];
      if (category === 'yt_home') list = await api.getAccountHomeFeed();
      else if (category === 'yt_subs') list = await api.getAccountSubscriptionsFeed();
      else list = await api.getFeed(category);
      state.feedVideos = list || [];
      setFeedStatus('');
      renderVideoGrid(state.feedVideos, 'No videos returned. Try searching above.');
    } catch (err) {
      setFeedStatus(`Could not load feed: ${err.message}`, true);
    }
  }

  async function performSearch(query) {
    const q = String(query || '').trim();
    if (!q) return;
    qs('suggestDropdown').classList.add('hidden');
    const directId = extractVideoId(q);
    if (directId && (q.includes('youtube.com') || q.includes('youtu.be'))) {
      openPlayer({ id: directId, url: q, title: 'Loading video...', channelName: '' });
      return;
    }
    state.currentView = 'search';
    setActiveNav('search');
    showSection('feed');
    qs('categoryBar').classList.add('hidden');
    qs('sectionHeader').classList.remove('hidden');
    renderSectionHeader(`Search: "${q}"`);
    setFeedStatus('Searching YouTube...');
    clear(qs('videoGrid'));
    try {
      const results = await api.search(q, 24);
      state.feedVideos = results || [];
      setFeedStatus('');
      renderVideoGrid(state.feedVideos, `No results found for "${q}".`);
    } catch (err) {
      setFeedStatus(`Search failed: ${err.message}`, true);
    }
    syncMiniPlayerVisibility();
  }

  function makeVideoCard(video) {
    const metaParts = [video.channelName || 'YouTube'];
    const views = fmtCount(video.viewCount);
    if (views) metaParts.push(`${views} views`);
    if (video.uploadDate) metaParts.push(video.uploadDate);

    const card = el('article', {
      class: 'video-card',
      onClick: () => openPlayer(video),
    },
      el('div', { class: 'thumb-wrap' },
        el('img', {
          src: video.thumbnailUrl || `https://i.ytimg.com/vi/${video.id}/hqdefault.jpg`,
          alt: video.title,
          loading: 'lazy',
        }),
        video.isLive
          ? el('span', { class: 'duration-badge live', text: 'LIVE' })
          : (video.durationSeconds > 0 ? el('span', { class: 'duration-badge', text: fmtDuration(video.durationSeconds) }) : null),
        video.recommendationReason && video.recommendationReason !== 'Discovery'
          ? el('span', { class: 'reason-badge', text: video.recommendationReason })
          : null,
      ),
      el('div', { class: 'card-meta-row' },
        el('div', { class: 'avatar-circle', text: (video.channelName || 'Y').slice(0, 1).toUpperCase() }),
        el('div', { class: 'card-text' },
          el('h3', { class: 'card-title', text: video.title }),
          el('div', { class: 'card-sub', text: metaParts.join(' • ') }),
        ),
        el('button', {
          type: 'button',
          class: 'card-menu-btn',
          title: 'Download',
          text: '↓',
          onClick: (e) => {
            e.stopPropagation();
            openDownloadDialog(video);
          },
        }),
      ),
    );
    return card;
  }

  function renderVideoGrid(videos, emptyText) {
    const grid = qs('videoGrid');
    clear(grid);
    if (!videos || videos.length === 0) {
      grid.appendChild(el('div', { class: 'status-banner', text: emptyText || 'Nothing here yet.' }));
      return;
    }
    const frag = document.createDocumentFragment();
    for (const v of videos) {
      frag.appendChild(makeVideoCard(v));
    }
    grid.appendChild(frag);
  }

  function renderRelatedList(currentId) {
    const list = qs('relatedList');
    clear(list);
    const candidates = (state.feedVideos || []).filter((v) => v.id !== currentId).slice(0, 14);
    state.upNextList = candidates;
    for (const v of candidates) {
      list.appendChild(el('div', {
        class: 'related-card',
        onClick: () => openPlayer(v),
      },
        el('img', {
          class: 'related-thumb',
          src: v.thumbnailUrl || `https://i.ytimg.com/vi/${v.id}/mqdefault.jpg`,
          alt: v.title,
          loading: 'lazy',
        }),
        el('div', { class: 'related-info' },
          el('div', { class: 'related-title', text: v.title }),
          el('div', { class: 'muted-small', text: v.channelName || '' }),
          v.durationSeconds > 0 ? el('div', { class: 'muted-small', text: fmtDuration(v.durationSeconds) }) : null,
        ),
      ));
    }
  }

  async function openPlayer(video, overrideEngine = null) {
    state.currentVideo = { ...video };
    state.currentStream = null;
    state.sponsorSegments = [];
    state.skippedUuids = new Set();
    state.rydVotes = null;
    state.audioOnly = false;
    state.commentsLoadedFor = null;
    state.prefetchStartedFor = null;
    state.streamRetriedFor = null;
    state.lastProgressSaveTs = 0;

    state.currentView = 'player';
    setActiveNav('');
    showSection('player');
    syncMiniPlayerVisibility();

    const enginePref = overrideEngine || state.data?.settings?.streamEngine || 'auto';
    const engineHint = enginePref === 'newpipe' ? 'NewPipe' : enginePref === 'ytdlp' ? 'yt-dlp' : 'Auto (NewPipe → yt-dlp)';

    qs('audioPoster').classList.add('hidden');
    qs('playerLoading').classList.remove('hidden');
    qs('playerLoadingText').textContent = `Resolving stream via ${engineHint}...`;
    qs('playerTitle').textContent = video.title || 'Loading...';
    qs('playerStats').textContent = '';
    qs('playerChannelBtn').textContent = video.channelName || '';
    qs('playerAvatar').textContent = (video.channelName || 'Y').slice(0, 1).toUpperCase();
    qs('playerSubs').textContent = '';
    qs('chapterStrip').classList.add('hidden');
    qs('descriptionCard').classList.add('hidden');
    qs('commentsCard').classList.add('hidden');
    qs('commentsList').classList.add('hidden');
    clear(qs('commentsList'));
    qs('commentsTitle').textContent = 'Comments';
    qs('btnLoadComments').textContent = 'Load comments';
    qs('dislikePill').classList.add('hidden');
    clear(qs('sponsorMarkers'));
    clear(qs('qualitySelect'));
    renderRelatedList(video.id);
    updatePlayerActionStates();

    const videoEl = qs('videoEl');
    videoEl.pause();
    videoEl.removeAttribute('src');
    videoEl.load();

    try {
      const usePrefetched = !overrideEngine && state.prefetchedId === video.id && state.prefetchedStream;
      const streamPromise = usePrefetched
        ? Promise.resolve(state.prefetchedStream)
        : api.getStreamInfo(video.url || video.id, overrideEngine);
      if (usePrefetched) {
        state.prefetchedId = null;
        state.prefetchedStream = null;
      }

      const [info, sponsor, ryd] = await Promise.all([
        streamPromise,
        api.getSponsorSegments(video.id).catch(() => []),
        state.data.settings.showRydDislikes ? api.getRydVotes(video.id).catch(() => null) : Promise.resolve(null),
      ]);

      // Ignore if user already clicked another video
      if (!state.currentVideo || state.currentVideo.id !== video.id) return;

      state.currentStream = info;
      state.currentVideo = { ...video, ...info };
      state.sponsorSegments = sponsor || [];
      state.rydVotes = ryd;

      if (Array.isArray(info.relatedVideos) && info.relatedVideos.length > 0) {
        const prevFeed = state.feedVideos;
        state.feedVideos = info.relatedVideos;
        renderRelatedList(info.id);
        state.feedVideos = prevFeed;
      }

      qs('playerTitle').textContent = info.title;
      qs('playerChannelBtn').textContent = info.channelName;
      qs('playerAvatar').textContent = (info.channelName || 'Y').slice(0, 1).toUpperCase();
      qs('playerSubs').textContent = info.subscriberCount > 0 ? `${fmtCount(info.subscriberCount)} subscribers` : '';
      const stats = [];
      if (info.viewCount >= 0) stats.push(`${fmtCount(info.viewCount)} views`);
      if (info.uploadDate) stats.push(info.uploadDate);
      stats.push(info.resolvedBy === 'newpipe' ? 'NewPipe' : 'yt-dlp');
      qs('playerStats').textContent = stats.join(' • ');
      const switchBtn = qs('btnSwitchEngine');
      if (switchBtn) {
        switchBtn.textContent = info.resolvedBy === 'newpipe' ? 'Use yt-dlp' : 'Use NewPipe';
      }
      qs('likeLabel').textContent = info.likeCount > 0 ? fmtCount(info.likeCount) : 'Like';
      if (ryd && ryd.dislikes >= 0) {
        qs('dislikeLabel').textContent = fmtCount(ryd.dislikes);
        qs('dislikePill').classList.remove('hidden');
      }

      if (info.description) {
        appendRichText(qs('descriptionText'), info.description, info.durationSeconds || 0, (sec) => {
          videoEl.currentTime = sec;
          videoEl.play().catch(() => {});
        });
        qs('descriptionCard').classList.remove('hidden', 'expanded');
        qs('descToggleBtn').textContent = 'Show more';
      }
      qs('commentsCard').classList.remove('hidden');

      const effectiveChapters = (info.chapters && info.chapters.length > 0)
        ? info.chapters
        : parseDescriptionChapters(info.description || '', info.durationSeconds || 0);
      if (effectiveChapters.length > 0) {
        const chBar = qs('chapterStrip');
        clear(chBar);
        for (const ch of effectiveChapters) {
          chBar.appendChild(el('button', {
            type: 'button',
            class: 'chip',
            text: `${fmtDuration(ch.start)} ${ch.title}`,
            onClick: () => {
              videoEl.currentTime = ch.start;
            },
          }));
        }
        chBar.classList.remove('hidden');
      }

      populateQualitySelect(info);
      const preferredH = parseInt(state.data.settings.defaultQuality, 10) || 720;
      const playUrl = await resolvePlayableUrl(info, preferredH, false);
      if (!playUrl) throw new Error('No playable stream format found for this video.');
      videoEl.src = playUrl;
      videoEl.playbackRate = Number(qs('speedSelect').value) || 1;
      await videoEl.play().catch(() => {});
      qs('playerLoading').classList.add('hidden');
      updatePlayerActionStates();
      renderSponsorMarkers();

      api.recordWatch(state.currentVideo, 0, info.durationSeconds).then((res) => {
        if (res) {
          state.data.watchHistory = res.history;
          state.profile = res.profile;
        }
      });
    } catch (err) {
      qs('playerLoadingText').textContent = `Playback error: ${err.message}`;
      showToast(`Failed to play video: ${err.message}`);
    }
  }

  function populateQualitySelect(info) {
    const sel = qs('qualitySelect');
    clear(sel);
    sel.appendChild(el('option', { value: 'auto', text: 'Auto' }));
    for (const q of info.qualities || []) {
      const label = q.isMuxed ? `${q.label}` : `${q.label} (HD)`;
      sel.appendChild(el('option', { value: q.label, text: label }));
    }
  }

  async function resolvePlayableUrl(info, targetHeightOrLabel, audioOnly) {
    if (audioOnly && info.directAudioUrl) return info.directAudioUrl;
    if (!targetHeightOrLabel || targetHeightOrLabel === 'auto') {
      if (info.directVideoUrl) return info.directVideoUrl;
    }
    const targetH = typeof targetHeightOrLabel === 'number'
      ? targetHeightOrLabel
      : (parseInt(String(targetHeightOrLabel), 10) || 720);
    const exact = (info.qualities || []).find((q) => q.height === targetH);
    const candidate = exact || (info.qualities || []).find((q) => q.isMuxed && q.height <= targetH);
    if (candidate) {
      if (candidate.isMuxed) return candidate.url;
      if (info.directAudioUrl) {
        const muxUrl = await api.getMuxUrl(candidate.url, info.directAudioUrl);
        if (muxUrl) return muxUrl;
      }
    }
    return info.directVideoUrl || info.directAudioUrl || null;
  }

  function updatePlayerActionStates() {
    const v = state.currentVideo;
    if (!v) return;
    const isSub = (state.data.subscriptions || []).some((s) => (v.channelUrl && s.channelUrl === v.channelUrl) || s.channelName === v.channelName);
    qs('btnSubscribe').textContent = isSub ? 'Subscribed' : 'Subscribe';
    qs('btnSubscribe').classList.toggle('primary', !isSub);
    const isLiked = (state.data.likedVideos || []).some((x) => x.id === v.id);
    qs('btnLike').classList.toggle('primary-soft', isLiked);
    const isSaved = (state.data.watchLater || []).some((x) => x.id === v.id);
    qs('btnWatchLater').textContent = isSaved ? 'Saved' : 'Save';
    qs('btnWatchLater').classList.toggle('primary-soft', isSaved);
    qs('btnLoop').classList.toggle('primary-soft', qs('videoEl').loop);
  }

  function renderSponsorMarkers() {
    const wrap = qs('sponsorMarkers');
    clear(wrap);
    const dur = qs('videoEl').duration || state.currentStream?.durationSeconds || 0;
    if (!dur || !state.sponsorSegments.length) return;
    for (const seg of state.sponsorSegments) {
      const left = Math.max(0, Math.min(100, (seg.start / dur) * 100));
      const width = Math.max(0.5, Math.min(100 - left, ((seg.end - seg.start) / dur) * 100));
      wrap.appendChild(el('div', {
        class: 'sb-seg',
        style: {
          left: `${left}%`,
          width: `${width}%`,
          background: SB_COLORS[seg.category] || '#00d400',
        },
        title: seg.category,
      }));
    }
  }

  function renderSubscriptionsPanel() {
    const panel = qs('panelView');
    clear(panel);
    const card = el('div', { class: 'panel-card' }, el('h2', { text: `Subscriptions (${(state.data.subscriptions || []).length})` }));
    const subs = state.data.subscriptions || [];
    if (subs.length === 0) {
      card.appendChild(el('div', { class: 'muted-small', text: 'Subscribe to channels from the video player to see them here.' }));
    } else {
      for (const s of subs) {
        card.appendChild(el('div', { class: 'list-row' },
          el('div', { style: { display: 'flex', alignItems: 'center', gap: '12px' } },
            el('div', { class: 'avatar-circle', text: (s.channelName || 'C').slice(0, 1).toUpperCase() }),
            el('div', {},
              el('div', { style: { fontWeight: '600' }, text: s.channelName }),
              el('div', { class: 'muted-small', text: s.channelUrl || '' }),
            ),
          ),
          el('div', { style: { display: 'flex', gap: '8px' } },
            el('button', {
              type: 'button',
              class: 'pill-btn',
              text: 'View Videos',
              onClick: () => openChannelVideos(s.channelName, s.channelUrl),
            }),
            el('button', {
              type: 'button',
              class: 'pill-btn danger',
              text: 'Unsubscribe',
              onClick: async () => {
                const res = await api.toggleSubscription(s);
                state.data.subscriptions = res.subscriptions;
                renderSubscriptionsPanel();
              },
            }),
          ),
        ));
      }
    }
    panel.appendChild(card);
  }

  function sortChannelList(videos, order) {
    const list = Array.isArray(videos) ? [...videos] : [];
    if (order === 'popular') return list.sort((a, b) => (Number(b.viewCount) || -1) - (Number(a.viewCount) || -1));
    if (order === 'oldest') return list.reverse();
    return list;
  }

  async function openChannelVideos(name, url) {
    if (!url) {
      performSearch(name);
      return;
    }
    state.currentView = 'search';
    showSection('feed');
    const bar = qs('categoryBar');
    bar.classList.add('hidden');
    clear(bar);
    qs('sectionHeader').classList.remove('hidden');
    renderSectionHeader(name);
    setFeedStatus(`Loading uploads from ${name}...`);
    clear(qs('videoGrid'));
    try {
      const vids = await api.getChannelVideos(url);
      state.feedVideos = vids || [];
      setFeedStatus('');
      let activeSort = 'latest';
      const drawSortBar = () => {
        clear(bar);
        if (state.feedVideos.length > 1) {
          bar.classList.remove('hidden');
          for (const opt of [{ id: 'latest', label: 'Latest' }, { id: 'popular', label: 'Popular' }, { id: 'oldest', label: 'Oldest' }]) {
            bar.appendChild(el('button', {
              type: 'button',
              class: `chip${activeSort === opt.id ? ' active' : ''}`,
              text: opt.label,
              onClick: () => {
                activeSort = opt.id;
                drawSortBar();
                renderVideoGrid(sortChannelList(state.feedVideos, activeSort), 'No videos found on this channel.');
              },
            }));
          }
        }
      };
      drawSortBar();
      renderVideoGrid(sortChannelList(state.feedVideos, activeSort), 'No videos found on this channel.');
    } catch (err) {
      setFeedStatus(`Could not load channel: ${err.message}`, true);
    }
  }

  function renderPlaylistsPanel() {
    const panel = qs('panelView');
    clear(panel);
    const input = el('input', { type: 'text', class: 'input-text', placeholder: 'New playlist name...' });
    const createCard = el('div', { class: 'panel-card' },
      el('h2', { text: 'Create Playlist' }),
      el('form', {
        class: 'pl-create-row',
        onSubmit: async (e) => {
          e.preventDefault();
          const name = input.value.trim();
          if (!name) return;
          state.data.playlists = await api.createPlaylist(name);
          renderPlaylistsPanel();
        },
      }, input, el('button', { type: 'submit', class: 'pill-btn primary', text: 'Create' })),
    );
    panel.appendChild(createCard);

    const listCard = el('div', { class: 'panel-card' }, el('h2', { text: 'Your Playlists' }));
    const pls = state.data.playlists || [];
    if (pls.length === 0) {
      listCard.appendChild(el('div', { class: 'muted-small', text: 'No playlists yet.' }));
    } else {
      for (const pl of pls) {
        listCard.appendChild(el('div', { class: 'list-row' },
          el('div', {},
            el('div', { style: { fontWeight: '600' }, text: pl.name }),
            el('div', { class: 'muted-small', text: `${(pl.videos || []).length} videos` }),
          ),
          el('div', { style: { display: 'flex', gap: '8px' } },
            el('button', {
              type: 'button',
              class: 'pill-btn',
              text: 'Open',
              onClick: () => {
                state.currentView = 'search';
                showSection('feed');
                qs('categoryBar').classList.add('hidden');
                qs('sectionHeader').classList.remove('hidden');
                renderSectionHeader(pl.name);
                renderVideoGrid(pl.videos || [], 'This playlist is empty.');
              },
            }),
            el('button', {
              type: 'button',
              class: 'pill-btn danger',
              text: 'Delete',
              onClick: async () => {
                state.data.playlists = await api.deletePlaylist(pl.id);
                renderPlaylistsPanel();
              },
            }),
          ),
        ));
      }
    }
    panel.appendChild(listCard);
  }

  function renderDownloadsPanel() {
    const panel = qs('panelView');
    clear(panel);
    const headerCard = el('div', { class: 'panel-card' },
      el('div', { style: { display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '12px' } },
        el('div', {},
          el('h2', { text: 'Downloads' }),
          el('div', { class: 'muted-small', text: `Folder: ${state.data.settings.downloadDir}` }),
        ),
        el('button', {
          type: 'button',
          class: 'pill-btn',
          text: 'Open Folder',
          onClick: () => api.showInFolder(state.data.settings.downloadDir),
        }),
      ),
    );
    panel.appendChild(headerCard);

    const listCard = el('div', { class: 'panel-card' });
    const dls = state.data.downloads || [];
    if (dls.length === 0) {
      listCard.appendChild(el('div', { class: 'muted-small', text: 'No downloads yet. Click ↓ on any video card or Download inside the player.' }));
    } else {
      for (const d of dls) {
        const statusParts = [d.quality || '', d.status.toUpperCase()];
        if (d.sizeText) statusParts.push(d.sizeText);
        if (d.speedText) statusParts.push(d.speedText);
        if (d.etaText) statusParts.push(`ETA ${d.etaText}`);
        const isActive = d.status === 'running' || d.status === 'merging';

        listCard.appendChild(el('div', { class: 'list-row' },
          el('div', { style: { flex: '1', minWidth: '0' } },
            el('div', { style: { fontWeight: '600' }, text: d.title }),
            el('div', { class: 'muted-small', text: statusParts.filter(Boolean).join(' • ') }),
            d.error ? el('div', { class: 'muted-small', style: { color: 'var(--danger)' }, text: d.error }) : null,
            isActive ? el('div', { class: 'dl-progress-track' }, el('div', { class: 'dl-progress-fill', style: { width: `${Math.round(d.percent || 0)}%` } })) : null,
          ),
          el('div', { style: { display: 'flex', gap: '8px' } },
            isActive
              ? el('button', { type: 'button', class: 'pill-btn danger', text: 'Cancel', onClick: () => api.cancelDownload(d.id) })
              : null,
            d.status === 'completed' && d.filePath
              ? el('button', { type: 'button', class: 'pill-btn primary-soft', text: 'Play', onClick: () => api.openPath(d.filePath) })
              : null,
            d.status === 'completed' && d.filePath
              ? el('button', { type: 'button', class: 'pill-btn', text: 'Folder', onClick: () => api.showInFolder(d.filePath) })
              : null,
            !isActive
              ? el('button', {
                type: 'button',
                class: 'pill-btn subtle',
                text: 'Remove',
                onClick: async () => {
                  state.data.downloads = await api.removeDownload(d.id);
                  renderDownloadsPanel();
                },
              })
              : null,
          ),
        ));
      }
    }
    panel.appendChild(listCard);
  }

  async function renderProfilePanel() {
    state.profile = await api.getProfileSummary();
    const p = state.profile;
    const panel = qs('panelView');
    clear(panel);

    const pauseCheck = el('input', { type: 'checkbox', checked: p.pauseLearning });
    pauseCheck.addEventListener('change', async () => {
      state.data.settings = await api.updateSettings({ pauseLearning: pauseCheck.checked });
      showToast(pauseCheck.checked ? 'Taste learning paused (Deep Flow)' : 'Taste learning resumed');
    });

    const divSlider = el('input', { type: 'range', min: '0', max: '1', step: '0.05', value: String(p.diversity) });
    divSlider.addEventListener('change', async () => {
      state.data.settings = await api.updateSettings({ diversity: Number(divSlider.value) });
      showToast('Feed diversity updated');
    });

    panel.appendChild(el('div', { class: 'panel-card' },
      el('h2', { text: 'On-Device Taste Profile' }),
      el('div', { class: 'muted-small', style: { marginBottom: '12px' }, text: `Active time bucket: ${p.timeBucket.replace('_', ' ')} • Hidden videos: ${p.hiddenCount}` }),
      el('label', { class: 'check-row' }, pauseCheck, el('span', { text: 'Pause learning (Deep Flow mode)' })),
      el('div', { class: 'dialog-field' },
        el('label', { class: 'field-label', text: 'Creator Diversity (interleaving)' }),
        divSlider,
      ),
      el('div', { style: { display: 'flex', gap: '8px', flexWrap: 'wrap' } },
        el('button', { type: 'button', class: 'pill-btn', text: 'Export JSON Backup', onClick: async () => { const r = await api.exportBackup(); if (r.ok) showToast('Backup exported'); } }),
        el('button', { type: 'button', class: 'pill-btn', text: 'Import JSON Backup', onClick: async () => { const r = await api.importBackup(); if (r.ok) { state.data = r.state; state.profile = r.profile; applyTheme(state.data.settings.themeId); renderProfilePanel(); showToast('Backup imported'); } } }),
        el('button', { type: 'button', class: 'pill-btn danger', text: 'Reset Taste Profile', onClick: async () => { state.profile = await api.resetTasteProfile(); renderProfilePanel(); showToast('Taste profile reset'); } }),
      ),
    ));

    if ((p.topics && p.topics.length) || (p.channels && p.channels.length)) {
      const recapTopics = (p.topics || []).slice(0, 4);
      const maxScore = Math.max(0.1, ...recapTopics.map((t) => Number(t.score) || 0));
      const topCreator = p.channels?.[0]?.name || '';
      const recapCard = el('div', { class: 'panel-card recap-card' },
        el('h2', { text: 'Your Taste Recap' }),
        el('div', { class: 'muted-small', style: { marginBottom: '10px' }, text: topCreator ? `Top creator: ${topCreator}` : 'Shaped locally by your recent watches' }),
      );
      for (const t of recapTopics) {
        const pct = Math.max(8, Math.min(100, Math.round(((Number(t.score) || 0) / maxScore) * 100)));
        const fill = el('div', { class: 'recap-bar-fill', style: { width: '0%' } });
        requestAnimationFrame(() => { fill.style.width = `${pct}%`; });
        recapCard.appendChild(el('div', { style: { marginBottom: '8px' } },
          el('div', { style: { display: 'flex', justifyContent: 'space-between', fontSize: '12.5px' } },
            el('span', { text: t.name }),
            el('span', { style: { color: 'var(--primary)', fontWeight: '600' }, text: `${pct}%` }),
          ),
          el('div', { class: 'recap-bar-track' }, fill),
        ));
      }
      panel.appendChild(recapCard);
    }

    panel.appendChild(el('div', { class: 'panel-card' },
      el('h2', { text: 'Top Learned Topics' }),
      p.topics.length
        ? el('div', { class: 'tag-cloud' }, p.topics.map((t) => el('span', { class: 'stat-tag', text: `${t.name} (${t.score})` })))
        : el('div', { class: 'muted-small', text: 'Watch or search a few videos to train your local profile.' }),
    ));

    panel.appendChild(el('div', { class: 'panel-card' },
      el('h2', { text: 'Top Creators' }),
      p.channels.length
        ? el('div', { class: 'tag-cloud' }, p.channels.map((c) => el('span', { class: 'stat-tag', text: `${c.name} (${c.score})` })))
        : el('div', { class: 'muted-small', text: 'No creator affinity recorded yet.' }),
    ));
  }

  function renderSettingsPanel() {
    const s = state.data.settings;
    const panel = qs('panelView');
    clear(panel);

    // Themes card
    const darkThemes = state.themes.filter((t) => !t.isLight);
    const lightThemes = state.themes.filter((t) => t.isLight);
    const makeThemeCard = (t) => el('button', {
      type: 'button',
      class: `theme-card${s.themeId === t.id ? ' active' : ''}`,
      style: { background: t.surface, color: t.onBackground, borderColor: s.themeId === t.id ? t.primary : t.outline },
      onClick: async () => {
        state.data.settings = await api.updateSettings({ themeId: t.id });
        applyTheme(t.id);
        renderSettingsPanel();
      },
    },
      el('span', { class: 'theme-swatch', style: { background: t.primary } }),
      el('div', { style: { minWidth: '0' } },
        el('div', { style: { fontWeight: '600', fontSize: '13px' }, text: t.label }),
        el('div', { style: { fontSize: '11px', opacity: '0.72' }, text: t.isLight ? 'Light' : 'Dark' }),
      ),
    );

    panel.appendChild(el('div', { class: 'panel-card' },
      el('h2', { text: `Themes (${state.themes.length} curated — ${darkThemes.length} dark, ${lightThemes.length} light)` }),
      el('div', { class: 'theme-grid' }, [...darkThemes, ...lightThemes].map(makeThemeCard)),
    ));

    // Playback & Download Settings
    const sbCheck = el('input', { type: 'checkbox', checked: s.autoSkipSponsor });
    sbCheck.addEventListener('change', async () => { state.data.settings = await api.updateSettings({ autoSkipSponsor: sbCheck.checked }); });

    const rydCheck = el('input', { type: 'checkbox', checked: s.showRydDislikes });
    rydCheck.addEventListener('change', async () => { state.data.settings = await api.updateSettings({ showRydDislikes: rydCheck.checked }); });

    const shortsCheck = el('input', { type: 'checkbox', checked: s.hideShorts });
    shortsCheck.addEventListener('change', async () => { state.data.settings = await api.updateSettings({ hideShorts: shortsCheck.checked }); });

    const qSelect = el('select', { class: 'input-select', style: { maxWidth: '200px' } },
      ['360', '480', '720', '1080', '1440', '2160'].map((q) => el('option', { value: q, selected: String(s.defaultQuality) === q, text: `${q}p` })),
    );
    qSelect.addEventListener('change', async () => { state.data.settings = await api.updateSettings({ defaultQuality: qSelect.value }); });

    const engineSelect = el('select', { class: 'input-select', style: { maxWidth: '260px' } }, [
      el('option', { value: 'auto', selected: (s.streamEngine || 'auto') === 'auto', text: 'Auto (NewPipe → yt-dlp)' }),
      el('option', { value: 'newpipe', selected: s.streamEngine === 'newpipe', text: 'NewPipe Extractor' }),
      el('option', { value: 'ytdlp', selected: s.streamEngine === 'ytdlp', text: 'yt-dlp Engine' }),
    ]);
    engineSelect.addEventListener('change', async () => {
      state.data.settings = await api.updateSettings({ streamEngine: engineSelect.value });
      showToast(`Streaming source: ${engineSelect.options[engineSelect.selectedIndex].text}`);
    });

    panel.appendChild(el('div', { class: 'panel-card' },
      el('h2', { text: 'Playback & Downloads' }),
      el('div', { class: 'dialog-field' }, el('label', { class: 'field-label', text: 'Streaming Source' }), engineSelect),
      el('label', { class: 'check-row' }, sbCheck, el('span', { text: 'Auto-skip SponsorBlock segments' })),
      el('label', { class: 'check-row' }, rydCheck, el('span', { text: 'Show Return YouTube Dislike counts' })),
      el('label', { class: 'check-row' }, shortsCheck, el('span', { text: 'Hide YouTube Shorts from feeds & search' })),
      el('div', { class: 'dialog-field' }, el('label', { class: 'field-label', text: 'Default Playback Quality' }), qSelect),
      el('div', { class: 'list-row' },
        el('div', {},
          el('div', { style: { fontWeight: '600' }, text: 'Download folder' }),
          el('div', { class: 'muted-small', text: s.downloadDir }),
        ),
        el('button', {
          type: 'button',
          class: 'pill-btn',
          text: 'Change Folder',
          onClick: async () => {
            const dir = await api.chooseDownloadDir();
            if (dir) {
              state.data.settings.downloadDir = dir;
              renderSettingsPanel();
            }
          },
        }),
      ),
    ));

    // Engine & Updates
    const b = state.binaries || {};
    const npStatus = b.newpipeVersion
      ? `${b.newpipeVersion} (${b.hasBundledJre ? 'bundled JRE' : 'system Java'})`
      : (b.hasNewPipeBridge ? 'JVM unavailable' : 'not bundled');
    panel.appendChild(el('div', { class: 'panel-card' },
      el('h2', { text: `YT Floss Desktop v${state.version}` }),
      el('div', { class: 'muted-small', style: { marginBottom: '10px' }, text: `NewPipe: ${npStatus} • yt-dlp: ${b.ytdlpVersion || 'not found'} (${b.hasBundledYtDlp ? 'bundled' : 'PATH'}) • FFmpeg: ${b.ffmpegInfo ? 'ready' : 'not found'} (${b.hasBundledFfmpeg ? 'bundled' : 'PATH'})` }),
      el('div', { style: { display: 'flex', gap: '8px', flexWrap: 'wrap' } },
        el('button', {
          type: 'button',
          class: 'pill-btn',
          text: 'Update yt-dlp',
          onClick: async () => {
            showToast('Checking yt-dlp update...');
            const res = await api.updateYtDlp();
            state.binaries = await api.checkBinaries();
            showToast(res.ok ? 'yt-dlp updated' : res.message.slice(0, 80));
            renderSettingsPanel();
          },
        }),
        el('button', {
          type: 'button',
          class: 'pill-btn primary-soft',
          text: 'Check App Updates',
          onClick: async () => {
            const upd = await api.checkForUpdates();
            if (!upd.ok) showToast('Could not reach GitHub');
            else if (upd.hasUpdate) {
              showToast(`Update available: ${upd.latestTag}`);
              api.openExternal(upd.releaseUrl);
            } else {
              showToast(`You are on the latest version (${upd.latestTag})`);
            }
          },
        }),
        el('button', {
          type: 'button',
          class: 'pill-btn subtle',
          text: 'GitHub Repository',
          onClick: () => api.openExternal('https://github.com/reehalrohit/YT-FLOSS-YOUTUBE-'),
        }),
      ),
    ));
  }

  function openDownloadDialog(video) {
    state.dlTargetVideo = video;
    state.dlMode = 'video';
    qs('dlDialogVideoName').textContent = video.title || '';
    document.querySelectorAll('[data-dl-mode]').forEach((b) => b.classList.toggle('active', b.dataset.dlMode === 'video'));
    qs('dlVideoQualityWrap').classList.remove('hidden');
    qs('dlAudioFormatWrap').classList.add('hidden');
    qs('dlQualitySelect').value = String(state.data.settings.defaultQuality || '720');
    qs('dlAudioSelect').value = state.data.settings.audioFormat || 'mp3';
    qs('dlSubsCheck').checked = Boolean(state.data.settings.downloadSubtitles);
    qs('downloadDialog').showModal();
  }

  function openPlaylistDialog() {
    if (!state.currentVideo) return;
    const list = qs('plDialogList');
    clear(list);
    const pls = state.data.playlists || [];
    if (pls.length === 0) {
      list.appendChild(el('div', { class: 'muted-small', text: 'Create your first playlist below.' }));
    } else {
      for (const pl of pls) {
        const has = (pl.videos || []).some((v) => v.id === state.currentVideo.id);
        const cb = el('input', { type: 'checkbox', checked: has });
        cb.addEventListener('change', async () => {
          state.data.playlists = await api.toggleVideoInPlaylist(pl.id, state.currentVideo);
        });
        list.appendChild(el('label', { class: 'check-row' }, cb, el('span', { text: `${pl.name} (${(pl.videos || []).length})` })));
      }
    }
    qs('playlistDialog').showModal();
  }

  function wireDialogLightDismissFallback() {
    if ('closedBy' in HTMLDialogElement.prototype) return;
    const outside = (e, dlg) => {
      const r = dlg.getBoundingClientRect();
      return e.clientX < r.left || e.clientX > r.right || e.clientY < r.top || e.clientY > r.bottom;
    };
    document.querySelectorAll('dialog[closedby="any"]').forEach((dlg) => {
      let pressedOutside = false;
      dlg.addEventListener('pointerdown', (e) => { pressedOutside = outside(e, dlg); });
      dlg.addEventListener('pointerup', (e) => { if (pressedOutside && outside(e, dlg)) dlg.close(); });
    });
  }

  function wireEvents() {
    wireDialogLightDismissFallback();

    // Sidebar navigation
    qs('toggleSidebarBtn').addEventListener('click', () => {
      qs('sidebar').classList.toggle('collapsed');
      api.updateSettings({ sidebarCollapsed: qs('sidebar').classList.contains('collapsed') });
    });
    document.querySelectorAll('.nav-item').forEach((btn) => {
      btn.addEventListener('click', () => navigate(btn.dataset.view));
    });
    qs('accountTopBtn').addEventListener('click', () => navigate('account'));
    qs('openDownloadsTopBtn').addEventListener('click', () => navigate('downloads'));
    qs('openThemeQuickBtn').addEventListener('click', () => navigate('settings'));

    // Search + live autocomplete
    const searchInput = qs('searchInput');
    const suggestBox = qs('suggestDropdown');
    qs('searchForm').addEventListener('submit', (e) => {
      e.preventDefault();
      performSearch(searchInput.value);
    });
    searchInput.addEventListener('input', () => {
      clearTimeout(state.suggestTimer);
      const q = searchInput.value.trim();
      if (q.length < 2) {
        suggestBox.classList.add('hidden');
        return;
      }
      state.suggestTimer = setTimeout(async () => {
        const items = await api.suggest(q);
        if (!items || items.length === 0) {
          suggestBox.classList.add('hidden');
          return;
        }
        clear(suggestBox);
        for (const text of items) {
          suggestBox.appendChild(el('button', {
            type: 'button',
            class: 'suggest-item',
            text,
            onClick: () => {
              searchInput.value = text;
              performSearch(text);
            },
          }));
        }
        suggestBox.classList.remove('hidden');
      }, 220);
    });
    document.addEventListener('click', (e) => {
      if (!e.target.closest('#searchForm')) suggestBox.classList.add('hidden');
    });

    // Video Player Controls
    const videoEl = qs('videoEl');
    const stage = qs('playerStage');
    const pokeControls = () => {
      stage.classList.remove('controls-hidden');
      clearTimeout(state.controlsTimer);
      if (!videoEl.paused) {
        state.controlsTimer = setTimeout(() => stage.classList.add('controls-hidden'), 2600);
      }
    };
    stage.addEventListener('mousemove', pokeControls);
    stage.addEventListener('mouseleave', () => {
      if (!videoEl.paused) stage.classList.add('controls-hidden');
    });

    const togglePlay = () => {
      if (!videoEl.src) return;
      if (videoEl.paused) videoEl.play().catch(() => {});
      else videoEl.pause();
    };
    const startSpeedBoost = () => {
      if (!videoEl.src || videoEl.paused || state.speedBoostActive) return;
      state.speedBoostActive = true;
      state.speedBeforeBoost = videoEl.playbackRate || 1;
      videoEl.playbackRate = 2;
      qs('speedBoostPill').classList.remove('hidden');
    };
    const stopSpeedBoost = () => {
      clearTimeout(state.holdSpaceTimer);
      state.holdSpaceTimer = null;
      clearTimeout(state.holdMouseTimer);
      state.holdMouseTimer = null;
      if (!state.speedBoostActive) return;
      state.speedBoostActive = false;
      videoEl.playbackRate = state.speedBeforeBoost || Number(qs('speedSelect').value) || 1;
      qs('speedBoostPill').classList.add('hidden');
    };

    const playNextVideo = () => {
      const next = (state.upNextList || [])[0];
      if (!next) {
        showToast('No Up Next video available');
        return;
      }
      openPlayer(next);
    };

    const toggleTheaterMode = () => {
      state.theaterMode = !state.theaterMode;
      const layout = document.querySelector('.player-layout');
      if (layout) layout.classList.toggle('theater', state.theaterMode);
      showToast(state.theaterMode ? 'Theatre mode on' : 'Theatre mode off');
    };

    const updateSleepButton = () => {
      const btn = qs('btnSleepTimer');
      if (!btn) return;
      if (state.sleepEndOfVideo) {
        btn.textContent = 'Sleep: End';
        btn.classList.add('active');
      } else if (state.sleepEndMs > 0) {
        const label = formatSleepCountdown(state.sleepEndMs - Date.now());
        btn.textContent = label ? `Sleep ${label}` : 'Sleep';
        btn.classList.toggle('active', Boolean(label));
      } else {
        btn.textContent = 'Sleep';
        btn.classList.remove('active');
      }
    };

    const setSleepTimer = (mode) => {
      clearInterval(state.sleepInterval);
      state.sleepInterval = null;
      state.sleepEndMs = 0;
      state.sleepEndOfVideo = false;
      if (mode === 'end') {
        state.sleepEndOfVideo = true;
        showToast('Sleep timer: pause at end of video');
      } else {
        const mins = Number(mode) || 0;
        if (mins > 0) {
          state.sleepEndMs = Date.now() + mins * 60 * 1000;
          state.sleepInterval = setInterval(() => {
            if (state.sleepEndMs <= Date.now()) {
              videoEl.pause();
              setSleepTimer(0);
              showToast('Sleep timer ended — playback paused');
            } else {
              updateSleepButton();
            }
          }, 1000);
          showToast(`Sleep timer set for ${mins} min`);
        } else {
          showToast('Sleep timer off');
        }
      }
      updateSleepButton();
    };

    const loadCommentsForCurrentVideo = async () => {
      if (!state.currentVideo) return;
      const targetId = state.currentVideo.id;
      const listEl = qs('commentsList');
      qs('btnLoadComments').textContent = 'Loading...';
      listEl.classList.remove('hidden');
      clear(listEl);
      try {
        const comments = await api.getComments(state.currentVideo.url || targetId);
        if (!state.currentVideo || state.currentVideo.id !== targetId) return;
        state.commentsLoadedFor = targetId;
        qs('commentsTitle').textContent = comments && comments.length ? `Comments (${comments.length})` : 'Comments';
        qs('btnLoadComments').textContent = 'Refresh';
        if (!comments || comments.length === 0) {
          listEl.appendChild(el('div', { class: 'muted-small', text: 'No comments found or comments are disabled.' }));
          return;
        }
        for (const c of comments) {
          const textNode = el('p', { class: 'comment-text' });
          appendRichText(textNode, c.text || '', state.currentStream?.durationSeconds || 0, (sec) => {
            videoEl.currentTime = sec;
            videoEl.play().catch(() => {});
            stage.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
          });
          listEl.appendChild(el('div', { class: 'comment-row' },
            el('div', { class: 'avatar-circle', text: (c.author || 'U').replace(/^@/, '').slice(0, 1).toUpperCase() }),
            el('div', { class: 'comment-body' },
              el('div', { class: 'comment-meta' },
                c.isPinned ? el('span', { class: 'comment-badge', text: 'Pinned' }) : null,
                el('strong', { text: c.author || 'Viewer' }),
                c.publishedText ? el('span', { text: c.publishedText }) : null,
                c.likeCount > 0 ? el('span', { text: `👍 ${fmtCount(c.likeCount)}` }) : null,
                c.isHearted ? el('span', { class: 'comment-badge heart', text: '♥ Creator' }) : null,
              ),
              textNode,
            ),
          ));
        }
      } catch (err) {
        qs('btnLoadComments').textContent = 'Retry';
        listEl.appendChild(el('div', { class: 'muted-small', text: `Could not load comments: ${err.message}` }));
      }
    };

    const getPaletteCommands = () => {
      const cmds = [
        { label: 'Go to Home', group: 'Navigate', keywords: 'feed videos', run: () => navigate('home') },
        { label: 'Go to Subscriptions', group: 'Navigate', keywords: 'channels', run: () => navigate('subscriptions') },
        { label: 'Go to Playlists', group: 'Navigate', keywords: 'library', run: () => navigate('playlists') },
        { label: 'Go to Watch Later', group: 'Navigate', keywords: 'saved queue', run: () => navigate('watch_later') },
        { label: 'Go to History', group: 'Navigate', keywords: 'watched', run: () => navigate('history') },
        { label: 'Go to Downloads', group: 'Navigate', keywords: 'offline mp4 mp3', run: () => navigate('downloads') },
        { label: 'Go to Taste Profile', group: 'Navigate', keywords: 'recommendations', run: () => navigate('profile') },
        { label: 'Go to Account', group: 'Navigate', keywords: 'sign in login sync', run: () => navigate('account') },
        { label: 'Go to Settings', group: 'Navigate', keywords: 'themes preferences', run: () => navigate('settings') },
        { label: 'Engine: Auto (NewPipe → yt-dlp)', group: 'Streaming', keywords: 'source fallback', run: async () => { state.data.settings = await api.updateSettings({ streamEngine: 'auto' }); showToast('Streaming source: Auto'); } },
        { label: 'Engine: NewPipe Extractor', group: 'Streaming', keywords: 'source java', run: async () => { state.data.settings = await api.updateSettings({ streamEngine: 'newpipe' }); showToast('Streaming source: NewPipe'); } },
        { label: 'Engine: yt-dlp Engine', group: 'Streaming', keywords: 'source python', run: async () => { state.data.settings = await api.updateSettings({ streamEngine: 'ytdlp' }); showToast('Streaming source: yt-dlp'); } },
      ];
      if (videoEl.src) {
        cmds.push(
          { label: videoEl.paused ? 'Play Video' : 'Pause Video', group: 'Player', keywords: 'space', run: togglePlay },
          { label: 'Toggle Theatre Mode', group: 'Player', keywords: 'wide T', run: toggleTheaterMode },
          { label: 'Next Video (Up Next)', group: 'Player', keywords: 'skip N', run: playNextVideo },
          { label: 'Toggle Audio-Only Mode', group: 'Player', keywords: 'music sound', run: () => qs('btnAudioMode').click() },
          { label: 'Toggle Loop', group: 'Player', keywords: 'repeat', run: () => qs('btnLoop').click() },
          { label: 'Open Sleep Timer', group: 'Player', keywords: 'bedtime pause', run: () => qs('sleepDialog').showModal() },
          { label: 'Download Current Video', group: 'Player', keywords: 'save offline', run: () => qs('btnDownload').click() },
        );
      }
      for (const t of (state.themes || [])) {
        cmds.push({
          label: `Theme: ${t.label}`,
          group: 'Theme',
          keywords: t.isLight ? 'light' : 'dark',
          run: async () => {
            state.data.settings = await api.updateSettings({ themeId: t.id });
            applyTheme(t.id);
            showToast(`Theme: ${t.label}`);
          },
        });
      }
      return cmds;
    };

    const renderPalette = (query) => {
      const box = qs('paletteResults');
      clear(box);
      const matches = filterPaletteCommands(getPaletteCommands(), query).slice(0, 24);
      if (!matches.length) {
        box.appendChild(el('div', { class: 'muted-small', style: { padding: '14px' }, text: 'No matching commands.' }));
        return;
      }
      matches.forEach((cmd, idx) => {
        box.appendChild(el('button', {
          type: 'button',
          class: `palette-item${idx === 0 ? ' active' : ''}`,
          onClick: () => {
            qs('commandPaletteDialog').close();
            cmd.run();
          },
        }, el('span', { text: cmd.label }), el('span', { class: 'palette-group', text: cmd.group })));
      });
    };

    qs('btnPlayPause').addEventListener('click', togglePlay);
    qs('miniPlayPause').addEventListener('click', togglePlay);
    videoEl.addEventListener('mousedown', (e) => {
      if (e.button !== 0 || !videoEl.src) return;
      state.ignoreNextVideoClick = false;
      clearTimeout(state.holdMouseTimer);
      state.holdMouseTimer = setTimeout(() => {
        state.ignoreNextVideoClick = true;
        startSpeedBoost();
      }, 320);
    });
    window.addEventListener('mouseup', stopSpeedBoost);
    videoEl.addEventListener('mouseleave', stopSpeedBoost);
    videoEl.addEventListener('click', () => {
      if (state.ignoreNextVideoClick) {
        state.ignoreNextVideoClick = false;
        return;
      }
      togglePlay();
    });
    videoEl.addEventListener('play', () => {
      qs('btnPlayPause').textContent = '⏸';
      qs('miniPlayPause').textContent = '⏸';
      qs('miniWave')?.classList.add('playing');
      pokeControls();
    });
    videoEl.addEventListener('pause', () => {
      stopSpeedBoost();
      qs('btnPlayPause').textContent = '▶';
      qs('miniPlayPause').textContent = '▶';
      qs('miniWave')?.classList.remove('playing');
      stage.classList.remove('controls-hidden');
    });
    videoEl.addEventListener('ended', () => {
      if (state.sleepEndOfVideo) {
        setSleepTimer(0);
        showToast('Sleep timer ended at end of video');
        return;
      }
      if (!videoEl.loop && qs('autoPlayNextCheck')?.checked && state.upNextList.length > 0) {
        playNextVideo();
      }
    });
    videoEl.addEventListener('error', () => {
      // Transient stream recovery: resume once from the exact timestamp
      if (!state.currentVideo || !videoEl.src || state.streamRetriedFor === state.currentVideo.id) return;
      state.streamRetriedFor = state.currentVideo.id;
      const resumeAt = videoEl.currentTime || 0;
      const savedSrc = videoEl.src;
      showToast('Stream interrupted — resuming...');
      setTimeout(() => {
        if (!state.currentVideo || videoEl.src !== savedSrc) return;
        videoEl.load();
        if (resumeAt > 1) videoEl.currentTime = resumeAt;
        videoEl.play().catch(() => {});
      }, 900);
    });
    videoEl.addEventListener('loadedmetadata', renderSponsorMarkers);
    videoEl.addEventListener('timeupdate', () => {
      const cur = videoEl.currentTime || 0;
      const dur = videoEl.duration || state.currentStream?.durationSeconds || 0;
      const pct = dur > 0 ? Math.min(100, (cur / dur) * 100) : 0;
      qs('scrubPlayed').style.width = `${pct}%`;
      qs('scrubThumb').style.left = `${pct}%`;
      qs('miniProgress').style.width = `${pct}%`;
      qs('timeDisplay').textContent = `${fmtDuration(cur)} / ${fmtDuration(dur)}`;
      qs('miniTime').textContent = fmtDuration(cur);

      if (videoEl.buffered && videoEl.buffered.length > 0 && dur > 0) {
        const bufEnd = videoEl.buffered.end(videoEl.buffered.length - 1);
        qs('scrubBuffered').style.width = `${Math.min(100, (bufEnd / dur) * 100)}%`;
      }

      // Prefetch top Up Next stream at 80% progress for instant transitions
      if (dur > 30 && pct >= 80 && state.currentVideo && state.prefetchStartedFor !== state.currentVideo.id && state.upNextList.length > 0) {
        state.prefetchStartedFor = state.currentVideo.id;
        const nextVid = state.upNextList[0];
        if (nextVid && nextVid.id && nextVid.id !== state.prefetchedId) {
          api.getStreamInfo(nextVid.url || nextVid.id, null).then((stream) => {
            if (stream) {
              state.prefetchedId = nextVid.id;
              state.prefetchedStream = stream;
            }
          }).catch(() => {});
        }
      }

      // SponsorBlock auto-skip
      if (state.data.settings.autoSkipSponsor && state.sponsorSegments.length > 0) {
        for (const seg of state.sponsorSegments) {
          if (cur >= seg.start && cur < seg.end - 0.5 && !state.skippedUuids.has(seg.uuid)) {
            state.skippedUuids.add(seg.uuid);
            state.lastSkipFrom = cur;
            videoEl.currentTime = seg.end;
            qs('sponsorToastText').textContent = `Skipped ${seg.category.replace('_', ' ')}`;
            qs('sponsorToast').classList.remove('hidden');
            clearTimeout(state.sbToastTimer);
            state.sbToastTimer = setTimeout(() => qs('sponsorToast').classList.add('hidden'), 4200);
            break;
          }
        }
      }

      // Throttled progress learning update
      const now = Date.now();
      if (state.currentVideo && now - state.lastProgressSaveTs > 15000 && cur > 5) {
        state.lastProgressSaveTs = now;
        api.recordWatch(state.currentVideo, Math.floor(cur), Math.floor(dur)).then((res) => {
          if (res) {
            state.data.watchHistory = res.history;
            state.profile = res.profile;
          }
        });
      }
    });

    qs('sponsorUndoBtn').addEventListener('click', () => {
      if (state.lastSkipFrom != null) {
        videoEl.currentTime = state.lastSkipFrom;
        qs('sponsorToast').classList.add('hidden');
      }
    });

    qs('scrubContainer').addEventListener('click', (e) => {
      const rect = qs('scrubTrack').getBoundingClientRect();
      const frac = Math.max(0, Math.min(1, (e.clientX - rect.left) / rect.width));
      const dur = videoEl.duration || state.currentStream?.durationSeconds || 0;
      if (dur > 0) videoEl.currentTime = frac * dur;
    });

    qs('btnBack10').addEventListener('click', () => { videoEl.currentTime = Math.max(0, videoEl.currentTime - 10); });
    qs('btnFwd10').addEventListener('click', () => { videoEl.currentTime = Math.min(videoEl.duration || 99999, videoEl.currentTime + 10); });
    qs('btnNextVideo').addEventListener('click', playNextVideo);
    qs('btnMute').addEventListener('click', () => {
      videoEl.muted = !videoEl.muted;
      qs('btnMute').textContent = videoEl.muted ? '🔇' : '🔊';
    });
    qs('volumeSlider').addEventListener('input', (e) => {
      videoEl.volume = Number(e.target.value);
      videoEl.muted = videoEl.volume === 0;
      qs('btnMute').textContent = videoEl.muted ? '🔇' : '🔊';
    });
    const formatSpeedLabel = (v) => `${Number(v.toFixed(2))}x`;
    const applySpeedValue = (raw) => {
      const snapped = Math.min(2, Math.max(0.5, Math.round(Number(raw || 1) * 20) / 20));
      state.speedBeforeBoost = snapped;
      videoEl.playbackRate = snapped;
      if (qs('btnSpeedRuler')) qs('btnSpeedRuler').textContent = formatSpeedLabel(snapped);
      const sel = qs('speedSelect');
      if (sel && Array.from(sel.options).some((o) => Number(o.value) === snapped)) {
        sel.value = String(snapped);
      }
      return snapped;
    };
    qs('speedSelect').addEventListener('change', (e) => {
      applySpeedValue(e.target.value);
    });
    let speedStartSnapshot = 1;
    const syncSpeedDialog = (val) => {
      const snapped = Math.min(2, Math.max(0.5, Math.round(Number(val || 1) * 20) / 20));
      const readout = qs('speedReadout');
      qs('speedRulerInput').value = String(snapped);
      readout.textContent = formatSpeedLabel(snapped);
      readout.classList.toggle('modified', Math.abs(snapped - 1) >= 0.01);
      videoEl.playbackRate = snapped;
      return snapped;
    };
    qs('btnSpeedRuler')?.addEventListener('click', () => {
      speedStartSnapshot = videoEl.playbackRate || 1;
      syncSpeedDialog(speedStartSnapshot);
      qs('speedDialog').showModal();
    });
    qs('speedRulerInput')?.addEventListener('input', (e) => syncSpeedDialog(e.target.value));
    document.querySelectorAll('[data-speed-snap]').forEach((btn) => {
      btn.addEventListener('click', () => syncSpeedDialog(btn.dataset.speedSnap));
    });
    qs('speedCancelBtn')?.addEventListener('click', () => {
      applySpeedValue(speedStartSnapshot);
      qs('speedDialog').close();
    });
    qs('speedApplyBtn')?.addEventListener('click', () => {
      applySpeedValue(qs('speedRulerInput').value);
      qs('speedDialog').close();
      showToast(`Speed ${formatSpeedLabel(videoEl.playbackRate)}`);
    });
    qs('qualitySelect').addEventListener('change', async (e) => {
      if (!state.currentStream) return;
      const cur = videoEl.currentTime || 0;
      const wasPlaying = !videoEl.paused;
      qs('playerLoading').classList.remove('hidden');
      qs('playerLoadingText').textContent = `Switching to ${e.target.value}...`;
      const url = await resolvePlayableUrl(state.currentStream, e.target.value, state.audioOnly);
      if (url) {
        videoEl.src = url;
        videoEl.currentTime = cur;
        videoEl.playbackRate = Number(qs('speedSelect').value) || 1;
        if (wasPlaying) videoEl.play().catch(() => {});
      }
      qs('playerLoading').classList.add('hidden');
    });
    qs('btnAudioMode').addEventListener('click', async () => {
      if (!state.currentStream) return;
      state.audioOnly = !state.audioOnly;
      const cur = videoEl.currentTime || 0;
      const url = await resolvePlayableUrl(state.currentStream, qs('qualitySelect').value, state.audioOnly);
      if (url) {
        videoEl.src = url;
        videoEl.currentTime = cur;
        videoEl.play().catch(() => {});
      }
      qs('audioPosterImg').src = state.currentStream.thumbnailUrl || '';
      qs('audioPoster').classList.toggle('hidden', !state.audioOnly);
      showToast(state.audioOnly ? 'Audio-only mode enabled' : 'Video mode enabled');
    });
    qs('btnPip').addEventListener('click', async () => {
      try {
        if (document.pictureInPictureElement) await document.exitPictureInPicture();
        else await videoEl.requestPictureInPicture();
      } catch {
        showToast('Picture-in-Picture unavailable');
      }
    });
    qs('btnTheater').addEventListener('click', toggleTheaterMode);
    qs('btnFullscreen').addEventListener('click', () => {
      if (document.fullscreenElement) document.exitFullscreen();
      else stage.requestFullscreen().catch(() => {});
    });
    qs('btnMinimize').addEventListener('click', () => navigate('home'));
    qs('miniExpand').addEventListener('click', () => navigate('player'));
    qs('miniClose').addEventListener('click', () => {
      videoEl.pause();
      videoEl.removeAttribute('src');
      videoEl.load();
      state.currentVideo = null;
      syncMiniPlayerVisibility();
    });

    // Player Action Pills
    qs('playerChannelBtn').addEventListener('click', () => {
      if (state.currentVideo) openChannelVideos(state.currentVideo.channelName, state.currentVideo.channelUrl);
    });
    qs('btnSubscribe').addEventListener('click', async () => {
      if (!state.currentVideo) return;
      const res = await api.toggleSubscription(state.currentVideo);
      state.data.subscriptions = res.subscriptions;
      updatePlayerActionStates();
      showToast(res.subscribed ? 'Subscribed' : 'Unsubscribed');
    });
    qs('btnLike').addEventListener('click', async () => {
      if (!state.currentVideo) return;
      const res = await api.toggleLike(state.currentVideo);
      state.data.likedVideos = res.likedVideos;
      updatePlayerActionStates();
      const likedNow = (res.likedVideos || []).some((v) => v.id === state.currentVideo.id);
      const btn = qs('btnLike');
      btn.classList.remove('like-pop');
      if (likedNow) {
        void btn.offsetWidth; // restart animation cleanly
        btn.classList.add('like-pop');
      }
    });
    qs('btnWatchLater').addEventListener('click', async () => {
      if (!state.currentVideo) return;
      const res = await api.toggleWatchLater(state.currentVideo);
      state.data.watchLater = res.watchLater;
      updatePlayerActionStates();
      showToast(res.saved ? 'Saved to Watch Later' : 'Removed from Watch Later');
    });
    qs('btnPlaylist').addEventListener('click', openPlaylistDialog);
    qs('btnLoop').addEventListener('click', () => {
      videoEl.loop = !videoEl.loop;
      updatePlayerActionStates();
    });
    qs('btnSleepTimer').addEventListener('click', () => qs('sleepDialog').showModal());
    qs('btnDownload').addEventListener('click', () => {
      if (state.currentVideo) openDownloadDialog(state.currentVideo);
    });
    qs('btnSwitchEngine').addEventListener('click', () => {
      if (!state.currentVideo) return;
      const nextEngine = state.currentStream?.resolvedBy === 'newpipe' ? 'ytdlp' : 'newpipe';
      openPlayer(state.currentVideo, nextEngine);
    });
    qs('btnOpenBrowser').addEventListener('click', () => {
      if (state.currentVideo?.url) api.openExternal(state.currentVideo.url);
    });
    qs('btnCopyUrl').addEventListener('click', async () => {
      if (state.currentVideo?.url) {
        await navigator.clipboard.writeText(state.currentVideo.url).catch(() => {});
        showToast('Video URL copied');
      }
    });
    qs('descToggleBtn').addEventListener('click', () => {
      const card = qs('descriptionCard');
      card.classList.toggle('expanded');
      qs('descToggleBtn').textContent = card.classList.contains('expanded') ? 'Show less' : 'Show more';
    });
    qs('btnLoadComments').addEventListener('click', loadCommentsForCurrentVideo);

    // Sleep Timer Dialog
    document.querySelectorAll('[data-sleep-mins]').forEach((btn) => {
      btn.addEventListener('click', () => {
        setSleepTimer(btn.dataset.sleepMins);
        qs('sleepDialog').close();
      });
    });
    qs('sleepCloseBtn').addEventListener('click', () => qs('sleepDialog').close());

    // Command Palette Dialog
    qs('paletteInput').addEventListener('input', (e) => renderPalette(e.target.value));
    qs('paletteInput').addEventListener('keydown', (e) => {
      if (e.key === 'Enter') {
        const first = qs('paletteResults').querySelector('.palette-item');
        if (first) first.click();
      }
    });

    // Download Dialog
    document.querySelectorAll('[data-dl-mode]').forEach((btn) => {
      btn.addEventListener('click', () => {
        state.dlMode = btn.dataset.dlMode;
        document.querySelectorAll('[data-dl-mode]').forEach((b) => b.classList.toggle('active', b === btn));
        qs('dlVideoQualityWrap').classList.toggle('hidden', state.dlMode !== 'video');
        qs('dlAudioFormatWrap').classList.toggle('hidden', state.dlMode !== 'audio');
      });
    });
    qs('dlCancelBtn').addEventListener('click', () => qs('downloadDialog').close());
    qs('dlConfirmBtn').addEventListener('click', async () => {
      const v = state.dlTargetVideo;
      if (!v) return;
      qs('downloadDialog').close();
      await api.startDownload({
        videoId: v.id,
        url: v.url || `https://www.youtube.com/watch?v=${v.id}`,
        title: v.title,
        channelName: v.channelName,
        thumbnailUrl: v.thumbnailUrl,
        mode: state.dlMode,
        quality: qs('dlQualitySelect').value,
        audioFormat: qs('dlAudioSelect').value,
        subtitles: qs('dlSubsCheck').checked,
      });
      showToast(`Download started: ${v.title}`);
    });

    // Playlist Dialog
    qs('plCloseBtn').addEventListener('click', () => qs('playlistDialog').close());
    qs('plQuickCreateForm').addEventListener('submit', async (e) => {
      e.preventDefault();
      const name = qs('plNewNameInput').value.trim();
      if (!name) return;
      state.data.playlists = await api.createPlaylist(name);
      qs('plNewNameInput').value = '';
      openPlaylistDialog();
    });

    // Cookie Import Dialog
    qs('cookieCancelBtn').addEventListener('click', () => qs('cookieDialog').close());
    qs('cookieSaveBtn').addEventListener('click', async () => {
      const raw = qs('cookiePasteInput').value.trim();
      if (!raw) {
        showToast('Paste cookies first');
        return;
      }
      const res = await api.importCookiesText(raw);
      if (res && res.ok) {
        qs('cookieDialog').close();
        qs('cookiePasteInput').value = '';
        state.account = res.account;
        updateAccountTopBar();
        renderCategories();
        if (state.currentView === 'account') renderAccountPanel();
        showToast('Signed in with imported cookies!');
      } else {
        showToast(res?.message || 'Could not parse cookies');
      }
    });

    // Live download & account events from main process
    api.onDownloadProgress((record) => {
      const list = state.data.downloads || [];
      const idx = list.findIndex((d) => d.id === record.id);
      if (idx >= 0) list[idx] = { ...list[idx], ...record };
      else list.unshift(record);
      state.data.downloads = list;
      updateDlBadge();
      if (state.currentView === 'downloads') renderDownloadsPanel();
    });
    api.onAccountChanged((account) => {
      state.account = account;
      updateAccountTopBar();
      renderCategories();
      if (state.currentView === 'account') renderAccountPanel();
    });

    // Global & player keyboard shortcuts (inspired by BloodyTube)
    document.addEventListener('keydown', (e) => {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        const dlg = qs('commandPaletteDialog');
        if (dlg.open) {
          dlg.close();
        } else {
          qs('paletteInput').value = '';
          renderPalette('');
          dlg.showModal();
          qs('paletteInput').focus();
        }
        return;
      }

      if (['INPUT', 'TEXTAREA', 'SELECT'].includes(document.activeElement?.tagName)) return;

      if (e.key === '/') {
        e.preventDefault();
        qs('searchInput').focus();
        qs('searchInput').select();
        return;
      }

      if (!videoEl.src) return;

      if (e.code === 'Space') {
        if (['BUTTON', 'A'].includes(document.activeElement?.tagName)) return;
        e.preventDefault();
        if (e.repeat) return;
        clearTimeout(state.holdSpaceTimer);
        state.holdSpaceTimer = setTimeout(startSpeedBoost, 320);
      } else if (e.key === 'k' || e.key === 'K') {
        e.preventDefault();
        togglePlay();
      } else if (e.key === 'j' || e.key === 'J') {
        videoEl.currentTime = Math.max(0, videoEl.currentTime - 10);
      } else if (e.key === 'l' || e.key === 'L') {
        videoEl.currentTime = Math.min(videoEl.duration || 99999, videoEl.currentTime + 10);
      } else if (e.key === 'ArrowLeft') {
        videoEl.currentTime = Math.max(0, videoEl.currentTime - 5);
      } else if (e.key === 'ArrowRight') {
        videoEl.currentTime = Math.min(videoEl.duration || 99999, videoEl.currentTime + 5);
      } else if (e.key === 'ArrowUp') {
        e.preventDefault();
        videoEl.volume = Math.min(1, Number((videoEl.volume + 0.05).toFixed(2)));
        videoEl.muted = false;
        qs('volumeSlider').value = String(videoEl.volume);
        qs('btnMute').textContent = '🔊';
        showToast(`Volume ${Math.round(videoEl.volume * 100)}%`);
      } else if (e.key === 'ArrowDown') {
        e.preventDefault();
        videoEl.volume = Math.max(0, Number((videoEl.volume - 0.05).toFixed(2)));
        videoEl.muted = videoEl.volume === 0;
        qs('volumeSlider').value = String(videoEl.volume);
        qs('btnMute').textContent = videoEl.muted ? '🔇' : '🔊';
        showToast(`Volume ${Math.round(videoEl.volume * 100)}%`);
      } else if (e.key === 'Home') {
        e.preventDefault();
        videoEl.currentTime = 0;
      } else if (e.key === 'End' && Number.isFinite(videoEl.duration)) {
        e.preventDefault();
        videoEl.currentTime = Math.max(0, videoEl.duration - 1);
      } else if (/^[0-9]$/.test(e.key) && Number.isFinite(videoEl.duration) && videoEl.duration > 0) {
        videoEl.currentTime = (Number(e.key) / 10) * videoEl.duration;
      } else if (e.key === '>' || e.key === '.') {
        const nextSpeed = Math.min(2, Number((videoEl.playbackRate + 0.25).toFixed(2)));
        videoEl.playbackRate = nextSpeed;
        state.speedBeforeBoost = nextSpeed;
        qs('speedSelect').value = String(nextSpeed);
        showToast(`Speed ${nextSpeed}x`);
      } else if (e.key === '<' || e.key === ',') {
        const prevSpeed = Math.max(0.5, Number((videoEl.playbackRate - 0.25).toFixed(2)));
        videoEl.playbackRate = prevSpeed;
        state.speedBeforeBoost = prevSpeed;
        qs('speedSelect').value = String(prevSpeed);
        showToast(`Speed ${prevSpeed}x`);
      } else if (e.key === 'm' || e.key === 'M') {
        videoEl.muted = !videoEl.muted;
        qs('btnMute').textContent = videoEl.muted ? '🔇' : '🔊';
      } else if (e.key === 't' || e.key === 'T') {
        toggleTheaterMode();
      } else if (e.key === 'n' || e.key === 'N') {
        playNextVideo();
      } else if (e.key === 'i' || e.key === 'I') {
        qs('btnPip').click();
      } else if (e.key === 'f' || e.key === 'F') {
        if (document.fullscreenElement) document.exitFullscreen();
        else stage.requestFullscreen().catch(() => {});
      }
    });

    document.addEventListener('keyup', (e) => {
      if (e.code === 'Space' && !['INPUT', 'TEXTAREA', 'SELECT', 'BUTTON', 'A'].includes(document.activeElement?.tagName)) {
        const wasBoosting = state.speedBoostActive;
        stopSpeedBoost();
        if (!wasBoosting && videoEl.src) {
          togglePlay();
        }
      }
    });
  }

  async function init() {
    const boot = await api.getBootstrap();
    state.version = boot.version;
    state.themes = boot.themes || [];
    state.data = boot.state;
    state.account = boot.account || { isSignedIn: false };
    state.profile = boot.profile;
    state.binaries = boot.binaries;

    if (state.data.settings.sidebarCollapsed) {
      qs('sidebar').classList.add('collapsed');
    }
    applyTheme(state.data.settings.themeId);
    updateDlBadge();
    updateAccountTopBar();
    renderCategories();
    wireEvents();
    loadFeed(state.activeCategory);
  }

  init();
})();
