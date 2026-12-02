import {
  ArrowLeft,
  Check,
  ChevronRight,
  Clock,
  Copy,
  ExternalLink,
  Plus,
  RefreshCw,
  Settings,
  Share2,
  Sparkles,
  Trash2,
  UserPlus,
  Users,
  X,
} from 'lucide-react';
import { useEffect, useMemo, useState } from 'react';
import { useLocation, useNavigate, useSearchParams } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { DetailHeader, detailButton } from '@/components/music/DetailHeader';
import { PlaylistSortControl, sortPlaylistTracks, type PlaylistSortKey } from '@/components/music/PlaylistSortControl';
import { playList, shuffleList } from '@/components/music/play';
import { TrackList } from '@/components/music/TrackList';
import { ANDROID_APP_ID } from '@/data/blend/androidAppId';
import {
  buildBlendAppUrl,
  buildBlendRoomUrl,
  buildBlendWebUrl,
  buildMyBlendProfile,
  createBlendRoomOnServer,
  deleteSavedBlend,
  getBlendServerUrl,
  getSavedDisplayName,
  joinBlendRoomOnServer,
  loadPendingBlends,
  loadSavedBlends,
  mixBlendProfiles,
  parseBlendInput,
  pollBlendRoomOnServer,
  refreshBlendRoomOnServer,
  removePendingBlend,
  resolveBlendArtworkUrl,
  setBlendServerUrl,
  setSavedDisplayName,
  toZenTrack,
  upsertSavedBlend,
  type ParsedBlendInput,
  type PendingBlend,
  type SavedBlend,
} from '@/data/blend/blendEngine';
import { useSignedIn } from '@/data/music/queries';
import type { HeaderInfo } from '@/data/music/types';
import { detailFooter } from './pageStyles';

const panelCard = 'mx-(--body-gutter) mb-4 rounded-[14px] bg-quinary p-4 border border-white/10';
const primaryBtn =
  'inline-flex items-center justify-center gap-2 rounded-pill bg-key-bg px-4 py-2 type-body-emphasized text-white transition active:scale-[0.99] disabled:opacity-45';
const secondaryBtn =
  'inline-flex items-center justify-center gap-2 rounded-pill bg-white/10 px-3.5 py-2 type-callout-emphasized text-primary hover:bg-white/15 transition';
const inputBox =
  'w-full rounded-[10px] bg-black/40 border border-white/10 px-3 py-2 type-body text-primary placeholder:text-secondary focus:outline-none focus:border-white/30';

const isAndroidBrowser = typeof navigator !== 'undefined' && /Android/i.test(navigator.userAgent);

type TrackFilter = 'all' | 'both' | 'a' | 'b';

function formatPlaylistDuration(tracks: SavedBlend['tracks']): string | null {
  const totalSec = tracks.reduce((sum, t) => sum + (t.durationSec ?? 0), 0);
  if (totalSec <= 0) return null;
  const totalMin = Math.round(totalSec / 60);
  const hrs = Math.floor(totalMin / 60);
  const mins = totalMin % 60;
  if (hrs > 0) return `${hrs} hr ${mins} min`;
  return `${Math.max(1, mins)} min`;
}

function BlendThumbCollage({ tracks }: { tracks: SavedBlend['tracks'] }) {
  const covers = Array.from(new Set(tracks.map((t) => resolveBlendArtworkUrl(t.artworkUrl, t.videoId)))).slice(0, 4);
  if (covers.length >= 4) {
    return (
      <div className="size-16 rounded-[10px] overflow-hidden grid grid-cols-2 grid-rows-2 flex-none bg-white/10">
        {covers.map((src, i) => (
          <img key={i} src={src} alt="" className="size-full object-cover" loading="lazy" />
        ))}
      </div>
    );
  }
  if (covers[0]) {
    return <img src={covers[0]} alt="" className="size-16 rounded-[10px] object-cover flex-none bg-white/10" loading="lazy" />;
  }
  return (
    <div className="size-16 rounded-[10px] bg-white/10 grid place-items-center flex-none text-secondary">
      <Users className="size-6" />
    </div>
  );
}

export default function BlendPage() {
  const signedIn = useSignedIn();
  const location = useLocation();
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();

  const [displayName, setDisplayName] = useState(() => getSavedDisplayName());
  const [serverUrl, setServerUrl] = useState(() => getBlendServerUrl());
  const [showServerField, setShowServerField] = useState(false);
  const [blends, setBlends] = useState<SavedBlend[]>(() => loadSavedBlends());
  const [pendingBlends, setPendingBlends] = useState<PendingBlend[]>(() => loadPendingBlends());
  const [openedId, setOpenedId] = useState<string | null>(null);
  const [showCreatePanel, setShowCreatePanel] = useState(() => loadSavedBlends().length === 0);
  const [filter, setFilter] = useState<TrackFilter>('all');
  const [inviteLink, setInviteLink] = useState<string | null>(null);
  const [incomingAppUri, setIncomingAppUri] = useState<string | null>(null);
  const [joinInput, setJoinInput] = useState('');
  const [statusMsg, setStatusMsg] = useState<string | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [copiedKey, setCopiedKey] = useState<string | null>(null);

  const openedBlend = useMemo(
    () => (openedId ? blends.find((b) => b.id === openedId) ?? null : null),
    [blends, openedId],
  );

  const heroThumbnail = useMemo(() => {
    const first = openedBlend?.tracks[0];
    if (!first) return null;
    return resolveBlendArtworkUrl(first.artworkUrl, first.videoId);
  }, [openedBlend]);
  const [sortKey, setSortKey] = useState<PlaylistSortKey>('default');

  useEffect(() => {
    setFilter('all');
  }, [openedBlend?.id]);

  const filteredBlendedTracks = useMemo(() => {
    if (!openedBlend) return [];
    if (filter === 'all') return openedBlend.tracks;
    return openedBlend.tracks.filter((t) => t.owner === filter);
  }, [openedBlend, filter]);

  const zenTracks = useMemo(() => sortPlaylistTracks(filteredBlendedTracks.map(toZenTrack), sortKey), [filteredBlendedTracks, sortKey]);
  const allZenTracks = useMemo(() => (openedBlend ? openedBlend.tracks.map(toZenTrack) : []), [openedBlend]);

  const copyText = async (text: string, key: string) => {
    try {
      await navigator.clipboard.writeText(text);
      setCopiedKey(key);
      setTimeout(() => setCopiedKey((prev) => (prev === key ? null : prev)), 2000);
    } catch {
      setErrorMsg('Could not copy automatically — select and copy the link manually.');
    }
  };

  const applyParsedInput = async (parsed: ParsedBlendInput) => {
    setBusy(true);
    setErrorMsg(null);
    try {
      if (parsed.type === 'room') {
        const me = await buildMyBlendProfile(signedIn, displayName);
        if (me.tracks.length === 0) {
          setErrorMsg('Play a few songs in Zen or sign in to YouTube Music first so we have tracks to blend.');
          return;
        }
        const joined = await joinBlendRoomOnServer(parsed.code, me);
        setBlends(loadSavedBlends());
        setPendingBlends(loadPendingBlends());
        setOpenedId(joined.id);
        setShowCreatePanel(false);
        setStatusMsg(`Blended with ${joined.profileA.name} (${joined.matchPercent}% Taste Match)! Synced automatically.`);
        return;
      }

      const payload = parsed.payload;
      if (payload.kind === 'merged' && payload.b) {
        const merged = mixBlendProfiles(payload.a, payload.b, payload.blendId);
        const updated = upsertSavedBlend(merged);
        setBlends(updated);
        setOpenedId(merged.id);
        setShowCreatePanel(false);
        setStatusMsg(`Synced Blend with ${merged.title} (${merged.matchPercent}% match).`);
        return;
      }

      const me = await buildMyBlendProfile(signedIn, displayName);
      if (me.tracks.length === 0) {
        setErrorMsg('Play a few songs in Zen or sign in to YouTube Music first so we have tracks to blend.');
        return;
      }
      const mixed = mixBlendProfiles(payload.a, me, payload.blendId);
      const updated = upsertSavedBlend(mixed);
      setBlends(updated);
      setOpenedId(mixed.id);
      setShowCreatePanel(false);
      const syncBackUrl = buildBlendWebUrl({
        v: 1,
        kind: 'merged',
        blendId: mixed.id,
        a: payload.a,
        b: me,
      });
      setInviteLink(syncBackUrl);
      setStatusMsg(`Blended with ${payload.a.name} (${mixed.matchPercent}% Taste Match)!`);
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Failed to join Blend.');
    } finally {
      setBusy(false);
    }
  };

  useEffect(() => {
    const queryCode = searchParams.get('code');
    if (queryCode && /^[A-Za-z0-9]{6}$/.test(queryCode.trim())) {
      const code = queryCode.trim().toUpperCase();
      setIncomingAppUri(`zen://blend?code=${code}`);
      void applyParsedInput({ type: 'room', code }).finally(() => {
        navigate('/blend', { replace: true });
        if (isAndroidBrowser) {
          const guardKey = `zen:blend:handoff:${code}`;
          try {
            if (!sessionStorage.getItem(guardKey)) {
              sessionStorage.setItem(guardKey, '1');
              const fallback = encodeURIComponent(`${window.location.origin}/blend`);
              window.location.href = `intent://blend?code=${code}#Intent;scheme=zen;package=${ANDROID_APP_ID};S.browser_fallback_url=${fallback};end`;
            }
          } catch {
            // ignore
          }
        }
      });
      return;
    }

    if (!location.hash || location.hash.length < 10) return;
    const rawToken = location.hash.slice(1);
    const parsed = parseBlendInput(rawToken);
    if (!parsed) return;

    if (parsed.type === 'payload') {
      setIncomingAppUri(buildBlendAppUrl(parsed.payload));
    }
    void applyParsedInput(parsed).finally(() => {
      navigate('/blend', { replace: true });
    });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [searchParams, location.hash]);

  useEffect(() => {
    if (pendingBlends.length === 0) return;
    let cancelled = false;

    const checkRooms = async () => {
      for (const p of pendingBlends) {
        if (cancelled) return;
        const resolved = await pollBlendRoomOnServer(p.code);
        if (resolved && !cancelled) {
          setBlends(loadSavedBlends());
          setPendingBlends(loadPendingBlends());
          setOpenedId(resolved.id);
          setShowCreatePanel(false);
          setStatusMsg(`${resolved.profileB.name} joined your Blend (${resolved.matchPercent}% Taste Match)!`);
        }
      }
    };

    void checkRooms();
    const id = window.setInterval(() => void checkRooms(), 3500);
    return () => {
      cancelled = true;
      window.clearInterval(id);
    };
  }, [pendingBlends]);

  useEffect(() => {
    const code = openedBlend?.roomCode;
    if (!code) return;
    let cancelled = false;
    void pollBlendRoomOnServer(code).then((latest) => {
      if (latest && !cancelled && latest.tracks.length !== openedBlend.tracks.length) {
        setBlends(loadSavedBlends());
      }
    });
    return () => {
      cancelled = true;
    };
  }, [openedBlend?.id, openedBlend?.roomCode, openedBlend?.tracks.length]);

  const handleCreateInvite = async () => {
    setBusy(true);
    setErrorMsg(null);
    setStatusMsg(null);
    try {
      const me = await buildMyBlendProfile(signedIn, displayName);
      if (me.tracks.length === 0) {
        setErrorMsg('Play a few tracks in Zen or sign in to YouTube Music first to build your taste snapshot.');
        return;
      }

      const pending = await createBlendRoomOnServer(me);
      if (pending) {
        setPendingBlends(loadPendingBlends());
        setInviteLink(pending.shareUrl);
        await copyText(pending.shareUrl, 'invite');
        setStatusMsg(`Blend room ${pending.code} created and link copied! Your playlist will appear here automatically once they join.`);
        return;
      }

      const webUrl = buildBlendWebUrl({
        v: 1,
        kind: 'invite',
        blendId: `blend_${Date.now().toString(36)}`,
        a: me,
      });
      setInviteLink(webUrl);
      await copyText(webUrl, 'invite');
      setStatusMsg('Offline Blend link created and copied to clipboard.');
    } finally {
      setBusy(false);
    }
  };

  const handleJoinSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg(null);
    const parsed = parseBlendInput(joinInput);
    if (!parsed) {
      setErrorMsg('Invalid Blend code or link. Enter a 6-character code or paste a Zen Blend URL.');
      return;
    }
    setJoinInput('');
    await applyParsedInput(parsed);
  };

  const handleRefreshBlend = async (blend: SavedBlend) => {
    setBusy(true);
    setErrorMsg(null);
    try {
      const me = await buildMyBlendProfile(signedIn, displayName);
      if (me.tracks.length === 0) return;

      if (blend.roomCode) {
        const synced = await refreshBlendRoomOnServer(blend.roomCode, me);
        if (synced) {
          setBlends(loadSavedBlends());
          setStatusMsg(`Synced & refreshed ${synced.title} (${synced.matchPercent}% Taste Match).`);
          return;
        }
      }

      const isA = blend.profileA.id === me.id;
      const refreshed = mixBlendProfiles(
        isA ? me : blend.profileA,
        isA ? blend.profileB : me,
        blend.id,
        blend.roomCode,
      );
      setBlends(upsertSavedBlend(refreshed));
      setStatusMsg(`Refreshed ${refreshed.title} (${refreshed.matchPercent}% Taste Match).`);
    } finally {
      setBusy(false);
    }
  };

  const handleCopyShareLink = async (blend: SavedBlend) => {
    const url = blend.roomCode
      ? buildBlendRoomUrl(blend.roomCode)
      : buildBlendWebUrl({
          v: 1,
          kind: 'merged',
          blendId: blend.id,
          a: blend.profileA,
          b: blend.profileB,
        });
    await copyText(url, 'merged');
    setStatusMsg('Copied Blend playlist link.');
  };

  const handleDeleteBlend = (id: string) => {
    const next = deleteSavedBlend(id);
    setBlends(next);
    if (openedId === id) setOpenedId(null);
    if (next.length === 0) setShowCreatePanel(true);
  };

  const handleCancelPending = (code: string) => {
    setPendingBlends(removePendingBlend(code));
  };

  const playlistContext = openedBlend
    ? { source: { title: openedBlend.title, type: 'playlist' as const, id: openedBlend.id } }
    : null;

  const headerInfo: HeaderInfo | null = useMemo(() => {
    if (!openedBlend) return null;
    const dur = formatPlaylistDuration(openedBlend.tracks);
    const songCount = `${openedBlend.tracks.length} ${openedBlend.tracks.length === 1 ? 'song' : 'songs'}`;
    const meta = [songCount, dur, `${openedBlend.matchPercent}% Taste Match`].filter(Boolean).join(' • ');
    const description =
      openedBlend.sharedArtists.length > 0
        ? `Shared playlist for ${openedBlend.profileA.name} and ${openedBlend.profileB.name}. You both listen to ${openedBlend.sharedArtists.slice(0, 4).join(', ')}.`
        : `Shared Blend playlist combining ${openedBlend.profileA.name} and ${openedBlend.profileB.name}'s top tracks.`;
    return {
      title: openedBlend.title,
      subtitle: 'Zen Blend Playlist',
      meta,
      description,
      thumbnail: heroThumbnail,
      artists: [
        { name: openedBlend.profileA.name, id: null },
        { name: openedBlend.profileB.name, id: null },
      ],
      explicit: false,
      library: null,
    };
  }, [openedBlend, heroThumbnail]);

  const sharedCount = useMemo(
    () => (openedBlend ? openedBlend.tracks.filter((t) => t.owner === 'both').length : 0),
    [openedBlend],
  );
  const aCount = useMemo(
    () => (openedBlend ? openedBlend.tracks.filter((t) => t.owner === 'a').length : 0),
    [openedBlend],
  );
  const bCount = useMemo(
    () => (openedBlend ? openedBlend.tracks.filter((t) => t.owner === 'b').length : 0),
    [openedBlend],
  );

  // ── Opened Blend Playlist Detail View ─────────────────────────────────────
  if (openedBlend && headerInfo && playlistContext) {
    return (
      <div className="pb-10">
        <div className="mx-(--body-gutter) mt-4 flex items-center justify-between gap-2">
          <button type="button" onClick={() => setOpenedId(null)} className={secondaryBtn}>
            <ArrowLeft className="size-4" />
            <span>All Blends</span>
          </button>
        </div>

        {statusMsg && (
          <div className="mx-(--body-gutter) mt-3 rounded-[10px] bg-white/10 px-3.5 py-2 flex items-center justify-between gap-3">
            <p className="type-callout text-primary">{statusMsg}</p>
            <button type="button" onClick={() => setStatusMsg(null)} className="text-secondary hover:text-primary">
              <X className="size-4" />
            </button>
          </div>
        )}
        {errorMsg && (
          <div className="mx-(--body-gutter) mt-3 rounded-[10px] bg-red/15 px-3.5 py-2 flex items-center justify-between gap-3">
            <p className="type-callout text-red">{errorMsg}</p>
            <button type="button" onClick={() => setErrorMsg(null)} className="text-red/80 hover:text-red">
              <X className="size-4" />
            </button>
          </div>
        )}

        <DetailHeader
          info={headerInfo}
          canPlay={allZenTracks.length > 0}
          onPlay={() => playList(zenTracks.length > 0 ? zenTracks : allZenTracks, 0, playlistContext)}
          onShuffle={() => shuffleList(zenTracks.length > 0 ? zenTracks : allZenTracks, playlistContext)}
          extra={
            <>
              <PlaylistSortControl value={sortKey} onChange={setSortKey} />
              <button
                type="button"
                onClick={() => void handleCopyShareLink(openedBlend)}
                title="Copy Blend Playlist Link"
                className={detailButton.circle}
              >
                {copiedKey === 'merged' ? <Check className="size-4 text-key" /> : <Share2 className="size-4" />}
              </button>
              <button
                type="button"
                onClick={() => void handleRefreshBlend(openedBlend)}
                disabled={busy}
                title="Sync & refresh with latest plays"
                className={detailButton.circle}
              >
                <RefreshCw className={`size-4 ${busy ? 'animate-spin' : ''}`} />
              </button>
              <button
                type="button"
                onClick={() => handleDeleteBlend(openedBlend.id)}
                title="Delete Blend"
                className={detailButton.circle}
              >
                <Trash2 className="size-4" />
              </button>
            </>
          }
        />

        <div className="mx-(--body-gutter) mb-3 flex flex-wrap items-center gap-2">
          {(
            [
              ['all', `All (${openedBlend.tracks.length})`],
              ...(sharedCount > 0 ? ([['both', `Shared (${sharedCount})`]] as [TrackFilter, string][]) : []),
              ['a', `${openedBlend.profileA.name} (${aCount})`],
              ['b', `${openedBlend.profileB.name} (${bCount})`],
            ] as [TrackFilter, string][]
          ).map(([key, label]) => (
            <button
              key={key}
              type="button"
              onClick={() => setFilter(key)}
              className={`rounded-pill px-3 py-1 type-caption-emphasized transition ${
                filter === key ? 'bg-white text-black' : 'bg-quinary text-secondary hover:text-primary'
              }`}
            >
              {label}
            </button>
          ))}
        </div>

        <TrackList tracks={zenTracks} variant="playlist" source={playlistContext.source} />

        <footer className={detailFooter}>
          <p>
            {openedBlend.title} · {openedBlend.matchPercent}% Taste Match
            {openedBlend.roomCode ? ` · Room ${openedBlend.roomCode}` : ''}
          </p>
        </footer>
      </div>
    );
  }

  // ── Vertical "Down to Down" Blend Playlists List ──────────────────────────
  return (
    <div className="pb-10">
      <div className="flex items-center justify-between pr-(--body-gutter)">
        <PageHeader title="Blend" />
        <button type="button" onClick={() => setShowCreatePanel((v) => !v)} className={secondaryBtn}>
          {showCreatePanel ? <X className="size-4" /> : <Plus className="size-4" />}
          <span>{showCreatePanel ? 'Close' : 'New / Join Blend'}</span>
        </button>
      </div>

      {isAndroidBrowser && incomingAppUri && (
        <div className={`${panelCard} flex items-center justify-between gap-3`}>
          <p className="type-callout text-primary">Have the Zen Android app installed?</p>
          <a href={incomingAppUri} className={primaryBtn}>
            <ExternalLink className="size-4" />
            <span>Open in App</span>
          </a>
        </div>
      )}

      {statusMsg && (
        <div className="mx-(--body-gutter) mb-3 rounded-[10px] bg-white/10 px-3.5 py-2 flex items-center justify-between gap-3">
          <p className="type-callout text-primary">{statusMsg}</p>
          <button type="button" onClick={() => setStatusMsg(null)} className="text-secondary hover:text-primary">
            <X className="size-4" />
          </button>
        </div>
      )}
      {errorMsg && (
        <div className="mx-(--body-gutter) mb-3 rounded-[10px] bg-red/15 px-3.5 py-2 flex items-center justify-between gap-3">
          <p className="type-callout text-red">{errorMsg}</p>
          <button type="button" onClick={() => setErrorMsg(null)} className="text-red/80 hover:text-red">
            <X className="size-4" />
          </button>
        </div>
      )}

      {pendingBlends.map((p) => (
        <div key={p.code} className={`${panelCard} flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between`}>
          <div className="flex items-center gap-3 min-w-0">
            <div className="size-10 rounded-full bg-white/10 grid place-items-center flex-none">
              <Clock className="size-4 text-primary animate-pulse" />
            </div>
            <div className="min-w-0">
              <div className="flex items-center gap-2">
                <p className="type-body-emphasized text-primary">Waiting for friend to join…</p>
                <span className="rounded-pill bg-white/15 px-2.5 py-0.5 type-caption-emphasized font-mono text-primary">
                  {p.code}
                </span>
              </div>
              <p className="truncate type-caption text-secondary">
                Share the link — your Blend playlist will appear here automatically once they open it.
              </p>
            </div>
          </div>
          <div className="flex items-center gap-2 flex-none">
            <button type="button" onClick={() => void copyText(p.shareUrl, `pending_${p.code}`)} className={secondaryBtn}>
              {copiedKey === `pending_${p.code}` ? <Check className="size-3.5 text-key" /> : <Copy className="size-3.5" />}
              <span>{copiedKey === `pending_${p.code}` ? 'Copied' : 'Copy Link'}</span>
            </button>
            <button type="button" onClick={() => handleCancelPending(p.code)} title="Dismiss" className={secondaryBtn}>
              <X className="size-4" />
            </button>
          </div>
        </div>
      ))}

      {showCreatePanel && (
        <div className={panelCard}>
          <div className="flex flex-col gap-3 sm:flex-row sm:items-end">
            <div className="flex-1">
              <label className="mb-1 block type-callout-emphasized text-secondary">Your Display Name</label>
              <input
                type="text"
                value={displayName}
                onChange={(e) => {
                  setDisplayName(e.target.value);
                  setSavedDisplayName(e.target.value);
                }}
                placeholder="Your name"
                className={inputBox}
              />
            </div>
            <button type="button" onClick={() => void handleCreateInvite()} disabled={busy} className={primaryBtn}>
              <UserPlus className="size-4" />
              <span>{busy ? 'Creating…' : 'Create Invite Link'}</span>
            </button>
            <button
              type="button"
              onClick={() => setShowServerField((v) => !v)}
              title="Sync Server Settings"
              className={secondaryBtn}
            >
              <Settings className="size-4" />
            </button>
          </div>

          {showServerField && (
            <div className="mt-3">
              <label className="mb-1 block type-caption-emphasized text-secondary">Sync Server URL</label>
              <input
                type="url"
                value={serverUrl}
                onChange={(e) => {
                  setServerUrl(e.target.value);
                  setBlendServerUrl(e.target.value);
                }}
                placeholder="https://zen-listen-together.onrender.com"
                className={inputBox}
              />
            </div>
          )}

          {inviteLink && (
            <div className="mt-3 rounded-[10px] bg-black/35 p-3 border border-white/10 space-y-1.5">
              <div className="flex items-center justify-between gap-2">
                <span className="type-callout-emphasized text-primary">Shareable Blend Link</span>
                <button type="button" onClick={() => void copyText(inviteLink, 'invite')} className={secondaryBtn}>
                  {copiedKey === 'invite' ? <Check className="size-3.5 text-key" /> : <Copy className="size-3.5" />}
                  <span>{copiedKey === 'invite' ? 'Copied' : 'Copy Link'}</span>
                </button>
              </div>
              <p className="truncate type-caption text-secondary font-mono">{inviteLink}</p>
            </div>
          )}

          <form onSubmit={(e) => void handleJoinSubmit(e)} className="mt-3 pt-3 border-t border-white/10 flex flex-col gap-2 sm:flex-row">
            <input
              type="text"
              value={joinInput}
              onChange={(e) => setJoinInput(e.target.value)}
              placeholder="Enter 6-letter Blend code or paste invite link…"
              className={inputBox}
            />
            <button type="submit" disabled={busy || !joinInput.trim()} className={secondaryBtn}>
              <Users className="size-4" />
              <span>Join Blend</span>
            </button>
          </form>
        </div>
      )}

      {blends.length > 0 ? (
        <div className="mx-(--body-gutter)">
          <h2 className="mb-2 type-title-3-emphasized text-primary">Your Blends</h2>
          <ul className="divide-y divide-white/10 rounded-[14px] bg-quinary/60 border border-white/10 overflow-hidden">
            {blends.map((blend) => {
              const dur = formatPlaylistDuration(blend.tracks);
              const meta = [
                `${blend.matchPercent}% Taste Match`,
                `${blend.tracks.length} ${blend.tracks.length === 1 ? 'track' : 'tracks'}`,
                dur,
              ]
                .filter(Boolean)
                .join(' · ');
              return (
                <li key={blend.id}>
                  <button
                    type="button"
                    onClick={() => setOpenedId(blend.id)}
                    className="w-full flex items-center gap-4 px-4 py-3 text-left hover:bg-white/5 transition"
                  >
                    <BlendThumbCollage tracks={blend.tracks} />
                    <div className="min-w-0 flex-1">
                      <p className="truncate type-title-3-emphasized text-primary">{blend.title}</p>
                      <p className="mt-0.5 flex items-center gap-1.5 truncate type-callout text-secondary">
                        <Sparkles className="size-3.5 flex-none" />
                        <span className="truncate">{meta}</span>
                      </p>
                      {blend.sharedArtists.length > 0 && (
                        <p className="mt-0.5 truncate type-caption text-secondary">
                          Both listen to {blend.sharedArtists.slice(0, 3).join(', ')}
                        </p>
                      )}
                    </div>
                    <ChevronRight className="size-5 flex-none text-secondary" />
                  </button>
                </li>
              );
            })}
          </ul>
        </div>
      ) : (
        pendingBlends.length === 0 && (
          <div className={`${panelCard} text-center py-10`}>
            <Users className="size-8 mx-auto mb-2 text-secondary" />
            <p className="type-body-emphasized text-primary">No Blend playlists yet</p>
            <p className="mt-1 type-callout text-secondary">
              Create an invite link above and send it to a friend on Web or Android — your shared playlist will appear here automatically once they join.
            </p>
          </div>
        )
      )}
    </div>
  );
}
