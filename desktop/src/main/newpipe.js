'use strict';

const { spawn } = require('node:child_process');
const path = require('node:path');
const { getBinPaths } = require('./binManager');

/**
 * Shared dual-engine fallback resolver matching Android MediaRepository.resolveWithFallback.
 * - 'auto': tries NewPipe first, transparently falls back to yt-dlp
 * - 'newpipe': NewPipe only (surfaces real error if it fails)
 * - 'ytdlp': tries yt-dlp first, falls back to NewPipe
 */
async function resolveWithFallback(preferredEngine, fetchNewPipe, fetchYtDlp) {
  const mode = String(preferredEngine || 'auto').toLowerCase();
  const isPlayable = (info) => Boolean(info && (info.directVideoUrl || info.directAudioUrl || (Array.isArray(info.qualities) && info.qualities.length > 0)));

  if (mode === 'newpipe') {
    return await fetchNewPipe();
  }
  if (mode === 'ytdlp') {
    let ytErr = null;
    try {
      const yt = await fetchYtDlp();
      if (isPlayable(yt)) return yt;
    } catch (err) {
      ytErr = err;
    }
    try {
      const np = await fetchNewPipe();
      if (isPlayable(np)) return np;
    } catch {
      // fall through and rethrow original yt-dlp error
    }
    throw ytErr || new Error('yt-dlp returned no playable stream');
  }
  // 'auto' (default): NewPipe -> yt-dlp
  let npErr = null;
  try {
    const np = await fetchNewPipe();
    if (isPlayable(np)) return np;
  } catch (err) {
    npErr = err;
  }
  try {
    const yt = await fetchYtDlp();
    if (isPlayable(yt)) return yt;
  } catch (ytErr) {
    throw ytErr || npErr || new Error('Neither NewPipe nor yt-dlp returned a playable stream');
  }
  throw npErr || new Error('No playable stream found');
}

class NewPipeClient {
  constructor() {
    this.proc = null;
    this.stdoutBuf = '';
    this.pending = new Map();
    this.seq = 0;
    this.closed = false;
  }

  _buildClasspath(jarPath, libDir) {
    const sep = process.platform === 'win32' ? ';' : ':';
    return `${jarPath}${sep}${path.join(libDir, '*')}`;
  }

  _ensureProcess() {
    if (this.closed) throw new Error('NewPipe bridge is shutting down');
    if (this.proc && !this.proc.killed && this.proc.exitCode === null) return this.proc;

    const bins = getBinPaths();
    if (!bins.hasNewPipeBridge || !bins.javaCmd) {
      throw new Error('NewPipeExtractor bridge is not available in this build');
    }

    const cp = this._buildClasspath(bins.newpipeJar, bins.newpipeLibDir);
    const proc = spawn(
      bins.javaCmd,
      ['-Xmx256m', '-Dfile.encoding=UTF-8', '-cp', cp, 'io.github.ytfloss.bridge.NewPipeBridge'],
      { windowsHide: true, stdio: ['pipe', 'pipe', 'pipe'] },
    );

    this.proc = proc;
    this.stdoutBuf = '';

    proc.stdout.on('data', (chunk) => {
      this.stdoutBuf += chunk.toString('utf8');
      const lines = this.stdoutBuf.split(/\r?\n/);
      this.stdoutBuf = lines.pop() || '';
      for (const line of lines) {
        this._handleLine(line);
      }
    });

    // Drain stderr silently so JVM warnings never block the pipe
    proc.stderr.on('data', () => {});

    const failAll = (reason) => {
      if (this.proc === proc) this.proc = null;
      for (const [id, entry] of this.pending.entries()) {
        clearTimeout(entry.timer);
        entry.reject(new Error(reason));
        this.pending.delete(id);
      }
    };

    proc.on('error', (err) => failAll(`NewPipe JVM failed to start: ${err.message}`));
    proc.on('exit', (code) => failAll(`NewPipe JVM exited (code ${code ?? 'unknown'})`));
    return proc;
  }

  _handleLine(raw) {
    const trimmed = String(raw || '').trim();
    if (!trimmed.startsWith('{')) return;
    let msg;
    try {
      msg = JSON.parse(trimmed);
    } catch {
      return;
    }
    const entry = this.pending.get(String(msg.id || ''));
    if (!entry) return;
    clearTimeout(entry.timer);
    this.pending.delete(String(msg.id));
    if (msg.ok) entry.resolve(msg.data);
    else entry.reject(new Error(String(msg.error || 'NewPipe extraction failed')));
  }

  call(cmd, params = {}, timeoutMs = 25000) {
    let proc;
    try {
      proc = this._ensureProcess();
    } catch (err) {
      return Promise.reject(err);
    }
    const id = `np_${++this.seq}`;
    const payload = JSON.stringify({ id, cmd, ...params });
    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => {
        this.pending.delete(id);
        reject(new Error(`NewPipe ${cmd} timed out after ${Math.round(timeoutMs / 1000)}s`));
      }, timeoutMs);
      this.pending.set(id, { resolve, reject, timer });
      try {
        proc.stdin.write(`${payload}\n`, 'utf8');
      } catch (err) {
        clearTimeout(timer);
        this.pending.delete(id);
        reject(err);
      }
    });
  }

  async ping() {
    try {
      return await this.call('ping', {}, 15000);
    } catch {
      return null;
    }
  }

  searchVideos(query, limit = 24, region = 'US', cookieHeader = '') {
    return this.call('search', { query, limit, region, cookieHeader }, 25000);
  }

  getFeed(category = 'for_you', region = 'US', cookieHeader = '') {
    return this.call('feed', { category, region, cookieHeader }, 25000);
  }

  getChannelVideos(channelUrl, limit = 24, region = 'US', cookieHeader = '') {
    return this.call('channel', { channelUrl, limit, region, cookieHeader }, 25000);
  }

  getStreamInfo(url, region = 'US', cookieHeader = '') {
    return this.call('stream', { url, region, cookieHeader }, 35000);
  }

  getSuggestions(query, region = 'US') {
    return this.call('suggest', { query, region }, 10000);
  }

  getComments(url, limit = 30, region = 'US', cookieHeader = '') {
    return this.call('comments', { url, limit, region, cookieHeader }, 20000);
  }

  close() {
    this.closed = true;
    if (this.proc) {
      try { this.proc.stdin.end(); } catch {}
      try { this.proc.kill('SIGTERM'); } catch {}
      this.proc = null;
    }
  }
}

module.exports = { NewPipeClient, resolveWithFallback };
