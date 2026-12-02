import type { Track } from '@/data/music/types';
import { usePlayer } from '@/state/player';

function formatClock(sec: number): string {
  const safe = Math.max(0, Math.floor(sec));
  const m = Math.floor(safe / 60);
  const s = safe % 60;
  return `${m}:${String(s).padStart(2, '0')}`;
}

function readActiveMediaElement(): { currentTime: number; duration: number } | null {
  const nodes = Array.from(document.querySelectorAll<HTMLMediaElement>('audio, video'));
  const playing = nodes.find((el) => !el.paused && Number.isFinite(el.currentTime) && el.currentTime > 0);
  const target = playing ?? nodes.find((el) => Number.isFinite(el.duration) && el.duration > 0);
  if (!target) return null;
  return {
    currentTime: Number.isFinite(target.currentTime) ? target.currentTime : 0,
    duration: Number.isFinite(target.duration) ? target.duration : 0,
  };
}

function initWebScrobblerBridge(): void {
  if (typeof window === 'undefined' || typeof document === 'undefined') return;
  if (document.getElementById('zen-web-scrobbler-bridge')) return;

  const root = document.createElement('div');
  root.id = 'zen-web-scrobbler-bridge';
  root.className = 'music-player-panel';
  root.setAttribute('aria-hidden', 'true');
  Object.assign(root.style, {
    position: 'fixed',
    left: '-9999px',
    top: '-9999px',
    width: '1px',
    height: '1px',
    overflow: 'hidden',
    opacity: '0',
    pointerEvents: 'none',
  });

  const titleEl = document.createElement('span');
  titleEl.className = 'songTitle';

  const artistEl = document.createElement('span');
  artistEl.className = 'songArtist';

  const albumEl = document.createElement('span');
  albumEl.className = 'songAlbum';

  const currentEl = document.createElement('span');
  currentEl.className = 'current-time';

  const durationEl = document.createElement('span');
  durationEl.className = 'duration';

  const stateEl = document.createElement('span');
  stateEl.className = 'img-rotate-pause';

  const artEl = document.createElement('img');
  artEl.className = 'img-content';
  artEl.alt = '';

  root.append(titleEl, artistEl, albumEl, currentEl, durationEl, stateEl, artEl);

  const mount = () => {
    if (!root.isConnected && document.body) document.body.appendChild(root);
  };
  if (document.body) mount();
  else window.addEventListener('DOMContentLoaded', mount, { once: true });

  let trackedVideoId = '';
  let fallbackElapsedSec = 0;
  let lastTickMs = Date.now();

  const sync = () => {
    mount();
    const state = usePlayer.getState();
    const np = state.nowPlaying;
    const playing = state.status === 'playing' && Boolean(np);
    const now = Date.now();

    if (!np) {
      trackedVideoId = '';
      fallbackElapsedSec = 0;
      titleEl.textContent = '';
      artistEl.textContent = '';
      albumEl.textContent = '';
      currentEl.textContent = '0:00';
      durationEl.textContent = '0:00';
      stateEl.className = 'img-rotate-pause';
      artEl.removeAttribute('src');
      lastTickMs = now;
      return;
    }

    if (np.videoId !== trackedVideoId) {
      trackedVideoId = np.videoId;
      fallbackElapsedSec = 0;
    } else if (playing) {
      fallbackElapsedSec += (now - lastTickMs) / 1000;
    }
    lastTickMs = now;

    const entry = state.index >= 0 ? (state.queue[state.index] as { track?: Track } | undefined) : undefined;
    const albumName = entry?.track?.album?.name?.trim() ?? '';

    const media = readActiveMediaElement();
    const durationSec = np.durationSec > 0 ? np.durationSec : (media?.duration ?? 0);
    const currentSec = media && media.currentTime > 0 ? media.currentTime : fallbackElapsedSec;
    const clampedCurrent = durationSec > 0 ? Math.min(currentSec, durationSec) : currentSec;

    if (titleEl.textContent !== np.title) titleEl.textContent = np.title;
    if (artistEl.textContent !== np.artist) artistEl.textContent = np.artist;
    if (albumEl.textContent !== albumName) albumEl.textContent = albumName;

    const nextCur = formatClock(clampedCurrent);
    const nextDur = durationSec > 0 ? formatClock(durationSec) : '0:00';
    if (currentEl.textContent !== nextCur) currentEl.textContent = nextCur;
    if (durationEl.textContent !== nextDur) durationEl.textContent = nextDur;

    // Web Scrobbler's navidrome connector considers the player active when `.img-rotate-pause` is absent.
    const nextStateClass = playing ? 'img-rotate-play' : 'img-rotate-pause';
    if (stateEl.className !== nextStateClass) stateEl.className = nextStateClass;

    const artUrl = np.artworkUrl?.trim() ?? '';
    if (artUrl) {
      if (artEl.getAttribute('src') !== artUrl) artEl.setAttribute('src', artUrl);
    } else if (artEl.hasAttribute('src')) {
      artEl.removeAttribute('src');
    }
  };

  usePlayer.subscribe(sync);
  window.setInterval(sync, 1000);
  sync();
}

initWebScrobblerBridge();
