import { fetchLibrary } from '@/data/music/api';
import type { MusicItem, Track } from '@/data/music/types';
import { idleServer } from '@/party/listenTogether';
import { usePlayer } from '@/state/player';

export interface BlendTrackSeed {
  videoId: string;
  title: string;
  artist: string;
  artworkUrl: string | null;
  durationSec?: number | null;
}

export interface BlendArtistSeed {
  name: string;
  weight: number;
}

export interface BlendProfile {
  id: string;
  name: string;
  tracks: BlendTrackSeed[];
  artists: BlendArtistSeed[];
  updatedAt: number;
}

export type BlendOwner = 'a' | 'b' | 'both';

export interface BlendedTrack extends BlendTrackSeed {
  owner: BlendOwner;
}

export interface SavedBlend {
  id: string;
  roomCode?: string;
  title: string;
  profileA: BlendProfile;
  profileB: BlendProfile;
  matchPercent: number;
  sharedArtists: string[];
  tracks: BlendedTrack[];
  updatedAt: number;
}

export interface PendingBlend {
  code: string;
  shareUrl: string;
  profileA: BlendProfile;
  createdAt: number;
}

export interface BlendPayloadV1 {
  v: 1;
  kind: 'invite' | 'merged';
  blendId: string;
  a: BlendProfile;
  b?: BlendProfile;
}

export type ParsedBlendInput =
  | { type: 'room'; code: string }
  | { type: 'payload'; payload: BlendPayloadV1 };

interface BlendRoomResponse {
  code: string;
  status: 'waiting' | 'ready';
  profileA: BlendProfile;
  profileB?: BlendProfile;
  createdAt: number;
  updatedAt: number;
}

const DEFAULT_BLEND_SERVER = 'https://zen-listen-together.onrender.com';
const KEY_SAVED = 'zen:blend:saved:v1';
const KEY_PENDING = 'zen:blend:pending:v1';
const KEY_PROFILE = 'zen:blend:profile:v1';
const KEY_PLAYS = 'zen:blend:plays:v1';
const KEY_USER_ID = 'zen:blend:uid:v1';
const KEY_SERVER = 'zen:blend:server:v1';

interface LocalPlayEntry {
  track: BlendTrackSeed;
  count: number;
  lastPlayed: number;
}

export function resolveBlendArtworkUrl(artworkUrl: string | null | undefined, videoId: string): string {
  const clean = artworkUrl?.trim();
  if (clean && clean !== 'null') return clean;
  return `https://i.ytimg.com/vi/${encodeURIComponent(videoId)}/hqdefault.jpg`;
}

export function getBlendServerUrl(): string {
  try {
    const custom = localStorage.getItem(KEY_SERVER)?.trim();
    if (custom) return custom.replace(/\/+$/, '');
  } catch {
    // ignore
  }
  const fallback = idleServer().replace(/\/+$/, '');
  return !fallback || fallback === 'https://party.zen.app' ? DEFAULT_BLEND_SERVER : fallback;
}

export function setBlendServerUrl(url: string): void {
  try {
    const clean = url.trim().replace(/\/+$/, '');
    if (clean) localStorage.setItem(KEY_SERVER, clean);
    else localStorage.removeItem(KEY_SERVER);
  } catch {
    // ignore
  }
}

function serverBaseUrl(): string {
  return getBlendServerUrl();
}

function getOrCreateUserId(): string {
  try {
    const existing = localStorage.getItem(KEY_USER_ID);
    if (existing) return existing;
    const id = 'u_' + Math.random().toString(36).slice(2, 10);
    localStorage.setItem(KEY_USER_ID, id);
    return id;
  } catch {
    return 'u_web';
  }
}

export function getSavedDisplayName(): string {
  try {
    const raw = localStorage.getItem(KEY_PROFILE);
    if (raw) {
      const parsed = JSON.parse(raw) as Partial<BlendProfile>;
      if (parsed.name && parsed.name.trim()) return parsed.name.trim();
    }
  } catch {
    // ignore
  }
  return 'You';
}

export function setSavedDisplayName(name: string): void {
  const clean = name.trim() || 'You';
  try {
    const raw = localStorage.getItem(KEY_PROFILE);
    const prev = raw ? (JSON.parse(raw) as Partial<BlendProfile>) : {};
    localStorage.setItem(
      KEY_PROFILE,
      JSON.stringify({
        id: prev.id || getOrCreateUserId(),
        name: clean,
        tracks: prev.tracks || [],
        artists: prev.artists || [],
        updatedAt: Date.now(),
      }),
    );
  } catch {
    // ignore
  }
}

export function recordLocalPlay(seed: BlendTrackSeed): void {
  if (!seed.videoId || !seed.title) return;
  try {
    const raw = localStorage.getItem(KEY_PLAYS);
    const map = raw ? (JSON.parse(raw) as Record<string, LocalPlayEntry>) : {};
    const prev = map[seed.videoId];
    map[seed.videoId] = {
      track: {
        videoId: seed.videoId,
        title: seed.title,
        artist: seed.artist || 'Unknown Artist',
        artworkUrl: seed.artworkUrl ?? prev?.track.artworkUrl ?? null,
        durationSec: seed.durationSec ?? prev?.track.durationSec ?? null,
      },
      count: (prev?.count ?? 0) + 1,
      lastPlayed: Date.now(),
    };
    const entries = Object.entries(map)
      .sort((a, b) => b[1].count * 3 + b[1].lastPlayed / 1e11 - (a[1].count * 3 + a[1].lastPlayed / 1e11))
      .slice(0, 80);
    localStorage.setItem(KEY_PLAYS, JSON.stringify(Object.fromEntries(entries)));
  } catch {
    // ignore
  }
}

let lastTrackedVideoId = '';
if (typeof window !== 'undefined') {
  usePlayer.subscribe((state) => {
    const np = state.nowPlaying;
    if (np && np.videoId && np.videoId !== lastTrackedVideoId) {
      lastTrackedVideoId = np.videoId;
      recordLocalPlay({
        videoId: np.videoId,
        title: np.title,
        artist: np.artist,
        artworkUrl: np.artworkUrl,
        durationSec: np.durationSec || null,
      });
    }
  });
}

function trackToSeed(t: Track): BlendTrackSeed | null {
  if (!t.videoId || t.unavailable) return null;
  const artist = t.artists.map((a) => a.name).filter(Boolean).join(', ') || 'Unknown Artist';
  return {
    videoId: t.videoId,
    title: t.title,
    artist,
    artworkUrl: t.thumbnail,
    durationSec: t.durationSec,
  };
}

function itemToSeed(item: MusicItem): BlendTrackSeed | null {
  if ((item.kind !== 'song' && item.kind !== 'video') || !item.id) return null;
  const artist = item.artists.map((a) => a.name).filter(Boolean).join(', ') || item.subtitle || 'Unknown Artist';
  return {
    videoId: item.id,
    title: item.title,
    artist,
    artworkUrl: item.thumbnail,
    durationSec: item.durationSec,
  };
}

export async function buildMyBlendProfile(signedIn: boolean, overrideName?: string): Promise<BlendProfile> {
  const name = (overrideName ?? getSavedDisplayName()).trim() || 'You';
  setSavedDisplayName(name);

  const trackScores = new Map<string, { seed: BlendTrackSeed; weight: number }>();
  const addTrack = (seed: BlendTrackSeed | null, weight: number) => {
    if (!seed || !seed.videoId) return;
    const existing = trackScores.get(seed.videoId);
    if (existing) {
      existing.weight += weight;
      if (!existing.seed.artworkUrl && seed.artworkUrl) existing.seed.artworkUrl = seed.artworkUrl;
    } else {
      trackScores.set(seed.videoId, { seed: { ...seed }, weight });
    }
  };

  try {
    const raw = localStorage.getItem(KEY_PLAYS);
    if (raw) {
      const map = JSON.parse(raw) as Record<string, LocalPlayEntry>;
      for (const entry of Object.values(map)) {
        addTrack(entry.track, Math.min(entry.count * 2, 12));
      }
    }
  } catch {
    // ignore
  }

  const playerState = usePlayer.getState();
  if (playerState.nowPlaying) {
    addTrack(
      {
        videoId: playerState.nowPlaying.videoId,
        title: playerState.nowPlaying.title,
        artist: playerState.nowPlaying.artist,
        artworkUrl: playerState.nowPlaying.artworkUrl,
        durationSec: playerState.nowPlaying.durationSec || null,
      },
      5,
    );
  }
  for (const q of playerState.queue.slice(0, 20)) {
    const t = (q as { track?: Track }).track;
    if (t) addTrack(trackToSeed(t), 2);
  }

  if (signedIn) {
    const [recentRes, songsRes] = await Promise.allSettled([fetchLibrary('recent'), fetchLibrary('songs')]);
    if (recentRes.status === 'fulfilled') {
      recentRes.value.data.tracks.slice(0, 25).forEach((t, i) => addTrack(trackToSeed(t), Math.max(2, 8 - Math.floor(i / 4))));
      recentRes.value.data.grid.slice(0, 25).forEach((m, i) => addTrack(itemToSeed(m), Math.max(2, 8 - Math.floor(i / 4))));
    }
    if (songsRes.status === 'fulfilled') {
      songsRes.value.data.tracks.slice(0, 25).forEach((t, i) => addTrack(trackToSeed(t), Math.max(2, 7 - Math.floor(i / 5))));
      songsRes.value.data.grid.slice(0, 25).forEach((m, i) => addTrack(itemToSeed(m), Math.max(2, 7 - Math.floor(i / 5))));
    }
  }

  const rankedTracks = [...trackScores.values()]
    .sort((a, b) => b.weight - a.weight)
    .slice(0, 24);

  const artistMap = new Map<string, { name: string; weight: number }>();
  for (const { seed, weight } of rankedTracks) {
    const lead = seed.artist.split(/[,&•]/)[0]?.trim() || seed.artist.trim();
    if (!lead || lead.toLowerCase() === 'unknown artist') continue;
    const key = lead.toLowerCase();
    const prev = artistMap.get(key);
    if (prev) prev.weight += weight;
    else artistMap.set(key, { name: lead, weight });
  }

  const topArtists = [...artistMap.values()]
    .sort((a, b) => b.weight - a.weight)
    .slice(0, 12);

  const profile: BlendProfile = {
    id: getOrCreateUserId(),
    name,
    tracks: rankedTracks.map((r) => r.seed),
    artists: topArtists,
    updatedAt: Date.now(),
  };

  try {
    localStorage.setItem(KEY_PROFILE, JSON.stringify(profile));
  } catch {
    // ignore
  }
  return profile;
}

// ---- Backend Room Sync API ---------------------------------------------------

export function buildBlendRoomUrl(code: string): string {
  const origin = typeof window !== 'undefined' ? window.location.origin : 'https://zen-web-umber.vercel.app';
  return `${origin}/blend?code=${encodeURIComponent(code.toUpperCase())}`;
}

export async function createBlendRoomOnServer(profile: BlendProfile): Promise<PendingBlend | null> {
  const base = serverBaseUrl();
  if (!base) return null;
  try {
    const res = await fetch(`${base}/api/blends`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ profile }),
    });
    if (!res.ok) return null;
    const room = (await res.json()) as BlendRoomResponse;
    if (!room.code) return null;
    const pending: PendingBlend = {
      code: room.code,
      shareUrl: buildBlendRoomUrl(room.code),
      profileA: room.profileA ?? profile,
      createdAt: room.createdAt || Date.now(),
    };
    upsertPendingBlend(pending);
    return pending;
  } catch {
    return null;
  }
}

export async function joinBlendRoomOnServer(code: string, profile: BlendProfile): Promise<SavedBlend> {
  const base = serverBaseUrl();
  if (!base) throw new Error('Blend sync server is not configured.');
  const clean = code.trim().toUpperCase();
  const res = await fetch(`${base}/api/blends/${encodeURIComponent(clean)}/join`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ profile }),
  });
  if (!res.ok) {
    const err = (await res.json().catch(() => ({}))) as { message?: string };
    throw new Error(err.message || 'Blend room not found or expired.');
  }
  const room = (await res.json()) as BlendRoomResponse;
  if (!room.profileB) {
    throw new Error('Could not merge Blend room yet.');
  }
  const mixed = mixBlendProfiles(room.profileA, room.profileB, `room_${room.code}`, room.code);
  upsertSavedBlend(mixed);
  removePendingBlend(room.code);
  return mixed;
}

export async function pollBlendRoomOnServer(code: string): Promise<SavedBlend | null> {
  const base = serverBaseUrl();
  if (!base) return null;
  const clean = code.trim().toUpperCase();
  try {
    const res = await fetch(`${base}/api/blends/${encodeURIComponent(clean)}`);
    if (!res.ok) return null;
    const room = (await res.json()) as BlendRoomResponse;
    if (room.status === 'ready' && room.profileB) {
      const mixed = mixBlendProfiles(room.profileA, room.profileB, `room_${room.code}`, room.code);
      upsertSavedBlend(mixed);
      removePendingBlend(room.code);
      return mixed;
    }
    return null;
  } catch {
    return null;
  }
}

export async function refreshBlendRoomOnServer(code: string, profile: BlendProfile): Promise<SavedBlend | null> {
  const base = serverBaseUrl();
  if (!base) return null;
  const clean = code.trim().toUpperCase();
  try {
    const res = await fetch(`${base}/api/blends/${encodeURIComponent(clean)}/refresh`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ profile }),
    });
    if (!res.ok) return null;
    const room = (await res.json()) as BlendRoomResponse;
    if (room.status === 'ready' && room.profileB) {
      const mixed = mixBlendProfiles(room.profileA, room.profileB, `room_${room.code}`, room.code);
      upsertSavedBlend(mixed);
      return mixed;
    }
    return null;
  } catch {
    return null;
  }
}

// ---- Stateless Payload Helpers (Offline Fallback) ----------------------------

export function encodeBlendPayload(payload: BlendPayloadV1): string {
  const compact: BlendPayloadV1 = {
    ...payload,
    a: {
      ...payload.a,
      tracks: payload.a.tracks.slice(0, 20),
      artists: payload.a.artists.slice(0, 10),
    },
    ...(payload.b
      ? {
          b: {
            ...payload.b,
            tracks: payload.b.tracks.slice(0, 20),
            artists: payload.b.artists.slice(0, 10),
          },
        }
      : {}),
  };
  const bytes = new TextEncoder().encode(JSON.stringify(compact));
  let bin = '';
  for (let i = 0; i < bytes.length; i++) {
    bin += String.fromCharCode(bytes[i]!);
  }
  return btoa(bin).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

export function decodeBlendPayload(raw: string): BlendPayloadV1 | null {
  try {
    const token = raw.trim().replace(/^#/, '');
    if (!token) return null;
    const b64 = token.replace(/-/g, '+').replace(/_/g, '/');
    const padLen = (4 - (b64.length % 4)) % 4;
    const padded = b64 + '='.repeat(padLen);
    const bin = atob(padded);
    const bytes = new Uint8Array(bin.length);
    for (let i = 0; i < bin.length; i++) {
      bytes[i] = bin.charCodeAt(i);
    }
    const parsed = JSON.parse(new TextDecoder().decode(bytes)) as Partial<BlendPayloadV1>;
    if (parsed.v !== 1 || !parsed.a || !Array.isArray(parsed.a.tracks)) return null;
    if (parsed.kind !== 'invite' && parsed.kind !== 'merged') return null;
    return parsed as BlendPayloadV1;
  } catch {
    return null;
  }
}

export function buildBlendWebUrl(payload: BlendPayloadV1): string {
  const origin = typeof window !== 'undefined' ? window.location.origin : 'https://zen-web-umber.vercel.app';
  return `${origin}/blend#${encodeBlendPayload(payload)}`;
}

export function buildBlendAppUrl(payload: BlendPayloadV1): string {
  return `zen://blend#${encodeBlendPayload(payload)}`;
}

export function parseBlendInput(input: string): ParsedBlendInput | null {
  const trimmed = input.trim();
  if (!trimmed) return null;

  if (/^[A-Za-z0-9]{6}$/.test(trimmed)) {
    return { type: 'room', code: trimmed.toUpperCase() };
  }

  const hashIdx = trimmed.indexOf('#');
  if (hashIdx !== -1) {
    const fromHash = decodeBlendPayload(trimmed.slice(hashIdx + 1));
    if (fromHash) return { type: 'payload', payload: fromHash };
  }

  try {
    const u = new URL(trimmed);
    const codeParam = u.searchParams.get('code');
    if (codeParam && /^[A-Za-z0-9]{6}$/.test(codeParam.trim())) {
      return { type: 'room', code: codeParam.trim().toUpperCase() };
    }
    const pathMatch = u.pathname.match(/\/blend\/([A-Za-z0-9]{6})$/);
    if (pathMatch?.[1]) {
      return { type: 'room', code: pathMatch[1].toUpperCase() };
    }
    const q = u.searchParams.get('data') || u.searchParams.get('b');
    if (q) {
      const fromQuery = decodeBlendPayload(q);
      if (fromQuery) return { type: 'payload', payload: fromQuery };
    }
  } catch {
    // not a full URL
  }

  const rawPayload = decodeBlendPayload(trimmed);
  if (rawPayload) return { type: 'payload', payload: rawPayload };
  return null;
}

// ---- Deterministic Taste Matcher & Mixer -------------------------------------

function normArtist(name: string): string {
  return (name.split(/[,&•]/)[0] || name).trim().toLowerCase();
}

export function mixBlendProfiles(a: BlendProfile, b: BlendProfile, blendId?: string, roomCode?: string): SavedBlend {
  const bTrackIds = new Set(b.tracks.map((t) => t.videoId));
  const aTrackIds = new Set(a.tracks.map((t) => t.videoId));

  const sharedTracks: BlendedTrack[] = [];
  const seen = new Set<string>();

  for (const t of a.tracks) {
    if (bTrackIds.has(t.videoId) && !seen.has(t.videoId)) {
      seen.add(t.videoId);
      sharedTracks.push({ ...t, owner: 'both' });
    }
  }

  const aArtistMap = new Map<string, string>();
  for (const ar of a.artists) aArtistMap.set(normArtist(ar.name), ar.name);
  for (const t of a.tracks) {
    const k = normArtist(t.artist);
    if (k && !aArtistMap.has(k)) {
      aArtistMap.set(k, t.artist.split(/[,&•]/)[0]?.trim() || t.artist);
    }
  }

  const bArtistKeys = new Set<string>();
  for (const ar of b.artists) bArtistKeys.add(normArtist(ar.name));
  for (const t of b.tracks) bArtistKeys.add(normArtist(t.artist));

  const sharedArtists: string[] = [];
  for (const [k, display] of aArtistMap.entries()) {
    if (bArtistKeys.has(k) && display.toLowerCase() !== 'unknown artist') {
      sharedArtists.push(display);
    }
  }

  const uniqueA: BlendedTrack[] = a.tracks
    .filter((t) => !bTrackIds.has(t.videoId))
    .map((t) => ({ ...t, owner: 'a' as const }));
  const uniqueB: BlendedTrack[] = b.tracks
    .filter((t) => !aTrackIds.has(t.videoId))
    .map((t) => ({ ...t, owner: 'b' as const }));

  const mixed: BlendedTrack[] = [];
  const pushUnique = (item: BlendedTrack | undefined) => {
    if (!item || (seen.has(item.videoId) && item.owner !== 'both')) return;
    if (mixed.some((m) => m.videoId === item.videoId)) return;
    mixed.push(item);
  };

  let ia = 0;
  let ib = 0;
  let is = 0;
  while (mixed.length < 40 && (ia < uniqueA.length || ib < uniqueB.length || is < sharedTracks.length)) {
    if (ia < uniqueA.length) pushUnique(uniqueA[ia++]);
    if (ib < uniqueB.length) pushUnique(uniqueB[ib++]);
    if (is < sharedTracks.length) pushUnique(sharedTracks[is++]);
    if (ia < uniqueA.length) pushUnique(uniqueA[ia++]);
    if (ib < uniqueB.length) pushUnique(uniqueB[ib++]);
  }

  const minTracks = Math.max(1, Math.min(a.tracks.length, b.tracks.length));
  const minArtists = Math.max(1, Math.min(aArtistMap.size, bArtistKeys.size));
  const trackRatio = Math.min(1, sharedTracks.length / minTracks);
  const artistRatio = Math.min(1, sharedArtists.length / minArtists);
  const rawScore = 42 + Math.round(trackRatio * 34 + artistRatio * 23);
  const matchPercent = Math.max(38, Math.min(99, rawScore));

  return {
    id: blendId || (roomCode ? `room_${roomCode}` : `blend_${[a.id, b.id].sort().join('_')}`),
    ...(roomCode ? { roomCode } : {}),
    title: `${a.name} + ${b.name}`,
    profileA: a,
    profileB: b,
    matchPercent,
    sharedArtists: sharedArtists.slice(0, 6),
    tracks: mixed,
    updatedAt: Date.now(),
  };
}

// ---- Local Persistence -------------------------------------------------------

export function loadSavedBlends(): SavedBlend[] {
  try {
    const raw = localStorage.getItem(KEY_SAVED);
    if (!raw) return [];
    const parsed = JSON.parse(raw) as SavedBlend[];
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

export function upsertSavedBlend(blend: SavedBlend): SavedBlend[] {
  const existing = loadSavedBlends().filter((b) => b.id !== blend.id);
  const next = [blend, ...existing];
  try {
    localStorage.setItem(KEY_SAVED, JSON.stringify(next));
  } catch {
    // ignore
  }
  return next;
}

export function deleteSavedBlend(id: string): SavedBlend[] {
  const next = loadSavedBlends().filter((b) => b.id !== id);
  try {
    localStorage.setItem(KEY_SAVED, JSON.stringify(next));
  } catch {
    // ignore
  }
  return next;
}

export function loadPendingBlends(): PendingBlend[] {
  try {
    const raw = localStorage.getItem(KEY_PENDING);
    if (!raw) return [];
    const parsed = JSON.parse(raw) as PendingBlend[];
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

export function upsertPendingBlend(pending: PendingBlend): PendingBlend[] {
  const existing = loadPendingBlends().filter((p) => p.code !== pending.code);
  const next = [pending, ...existing].slice(0, 10);
  try {
    localStorage.setItem(KEY_PENDING, JSON.stringify(next));
  } catch {
    // ignore
  }
  return next;
}

export function removePendingBlend(code: string): PendingBlend[] {
  const clean = code.trim().toUpperCase();
  const next = loadPendingBlends().filter((p) => p.code !== clean);
  try {
    localStorage.setItem(KEY_PENDING, JSON.stringify(next));
  } catch {
    // ignore
  }
  return next;
}

export function toZenTrack(t: BlendedTrack): Track {
  return {
    videoId: t.videoId,
    title: t.title,
    artists: [{ name: t.artist, id: null }],
    album: null,
    durationSec: t.durationSec ?? null,
    explicit: false,
    thumbnail: resolveBlendArtworkUrl(t.artworkUrl, t.videoId),
    index: null,
    plays: null,
  };
}
