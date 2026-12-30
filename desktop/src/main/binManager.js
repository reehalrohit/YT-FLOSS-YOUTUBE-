'use strict';

const fs = require('node:fs');
const path = require('node:path');
const { execFile } = require('node:child_process');

const IS_WIN = process.platform === 'win32';
const YTDLP_NAME = IS_WIN ? 'yt-dlp.exe' : 'yt-dlp';
const FFMPEG_NAME = IS_WIN ? 'ffmpeg.exe' : 'ffmpeg';
const JAVA_NAME = IS_WIN ? 'java.exe' : 'java';

function candidateBinDirs() {
  const dirs = [];
  if (process.resourcesPath) {
    dirs.push(path.join(process.resourcesPath, 'bin'));
  }
  dirs.push(path.join(__dirname, '..', '..', 'bin'));
  return dirs;
}

function findBinary(name) {
  for (const dir of candidateBinDirs()) {
    const full = path.join(dir, name);
    try {
      if (fs.existsSync(full) && fs.statSync(full).isFile()) {
        return full;
      }
    } catch {
      // continue searching
    }
  }
  return name; // fallback to system PATH
}

function findBundledRelative(relPath) {
  for (const dir of candidateBinDirs()) {
    const full = path.join(dir, relPath);
    try {
      if (fs.existsSync(full)) return full;
    } catch {
      // continue searching
    }
  }
  return null;
}

function getBinPaths() {
  const ytdlp = findBinary(YTDLP_NAME);
  const ffmpeg = findBinary(FFMPEG_NAME);
  const bundledJava = findBundledRelative(path.join('jre', 'bin', JAVA_NAME));
  const javaCmd = bundledJava || JAVA_NAME;
  const newpipeJar = findBundledRelative(path.join('newpipe', 'newpipe-bridge.jar'));
  const newpipeLibDir = findBundledRelative(path.join('newpipe', 'lib'));
  const hasBundledYtDlp = path.isAbsolute(ytdlp);
  const hasBundledFfmpeg = path.isAbsolute(ffmpeg);
  const hasBundledJre = Boolean(bundledJava);
  const hasNewPipeBridge = Boolean(newpipeJar && newpipeLibDir);
  return {
    ytdlp,
    ffmpeg,
    ffmpegDir: hasBundledFfmpeg ? path.dirname(ffmpeg) : null,
    hasBundledYtDlp,
    hasBundledFfmpeg,
    javaCmd,
    hasBundledJre,
    newpipeJar,
    newpipeLibDir,
    hasNewPipeBridge,
  };
}

function getYtDlpVersion() {
  const { ytdlp } = getBinPaths();
  return new Promise((resolve) => {
    execFile(ytdlp, ['--version'], { timeout: 10000, windowsHide: true }, (err, stdout) => {
      if (err) return resolve(null);
      resolve(String(stdout || '').trim() || null);
    });
  });
}

function checkFfmpegAvailable() {
  const { ffmpeg } = getBinPaths();
  return new Promise((resolve) => {
    execFile(ffmpeg, ['-version'], { timeout: 8000, windowsHide: true }, (err, stdout) => {
      if (err) return resolve(null);
      const firstLine = String(stdout || '').split(/\r?\n/)[0] || '';
      resolve(firstLine.trim() || 'available');
    });
  });
}

function checkJavaAvailable() {
  const { javaCmd } = getBinPaths();
  return new Promise((resolve) => {
    execFile(javaCmd, ['-version'], { timeout: 8000, windowsHide: true }, (err, stdout, stderr) => {
      if (err) return resolve(null);
      const firstLine = String(stderr || stdout || '').split(/\r?\n/)[0] || '';
      resolve(firstLine.trim() || 'available');
    });
  });
}

function updateYtDlp() {
  const { ytdlp } = getBinPaths();
  return new Promise((resolve) => {
    execFile(ytdlp, ['-U'], { timeout: 60000, windowsHide: true }, (err, stdout, stderr) => {
      const output = `${stdout || ''}\n${stderr || ''}`.trim();
      if (err) {
        return resolve({ ok: false, message: output || err.message });
      }
      resolve({ ok: true, message: output || 'yt-dlp is up to date.' });
    });
  });
}

module.exports = {
  getBinPaths,
  getYtDlpVersion,
  checkFfmpegAvailable,
  checkJavaAvailable,
  updateYtDlp,
};
