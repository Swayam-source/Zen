import { Check, Clock, Copy, ExternalLink, Play, RefreshCw, Sparkles, Trash2, UserPlus, Users, X } from 'lucide-react';
import { useEffect, useMemo, useState } from 'react';
import { useLocation, useNavigate, useSearchParams } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { playList } from '@/components/music/play';
import { ANDROID_APP_ID } from '@/data/blend/androidAppId';
import {
  buildBlendAppUrl,
  buildBlendRoomUrl,
  buildBlendWebUrl,
  buildMyBlendProfile,
  createBlendRoomOnServer,
  deleteSavedBlend,
  getSavedDisplayName,
  joinBlendRoomOnServer,
  loadPendingBlends,
  loadSavedBlends,
  mixBlendProfiles,
  parseBlendInput,
  pollBlendRoomOnServer,
  refreshBlendRoomOnServer,
  removePendingBlend,
  setSavedDisplayName,
  toZenTrack,
  upsertSavedBlend,
  type ParsedBlendInput,
  type PendingBlend,
  type SavedBlend,
} from '@/data/blend/blendEngine';
import { useSignedIn } from '@/data/music/queries';
import { settingsUi } from './settingsStyles';

const card = 'mx-4 mb-4 rounded-[12px] bg-quinary p-4';
const primaryBtn =
  'inline-flex items-center justify-center gap-2 rounded-pill bg-key-bg px-4 py-2 type-body-emphasized text-white transition active:scale-[0.99] disabled:opacity-45';
const secondaryBtn =
  'inline-flex items-center justify-center gap-2 rounded-pill bg-white/10 px-3.5 py-2 type-callout-emphasized text-primary hover:bg-white/15 transition';
const inputBox =
  'w-full rounded-[10px] bg-black/40 border border-white/10 px-3 py-2 type-body text-primary placeholder:text-secondary focus:outline-none focus:border-white/30';

const isAndroidBrowser = typeof navigator !== 'undefined' && /Android/i.test(navigator.userAgent);

export default function BlendPage() {
  const signedIn = useSignedIn();
  const location = useLocation();
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();

  const [displayName, setDisplayName] = useState(() => getSavedDisplayName());
  const [blends, setBlends] = useState<SavedBlend[]>(() => loadSavedBlends());
  const [pendingBlends, setPendingBlends] = useState<PendingBlend[]>(() => loadPendingBlends());
  const [activeId, setActiveId] = useState<string | null>(() => loadSavedBlends()[0]?.id ?? null);
  const [inviteLink, setInviteLink] = useState<string | null>(null);
  const [incomingAppUri, setIncomingAppUri] = useState<string | null>(null);
  const [joinInput, setJoinInput] = useState('');
  const [statusMsg, setStatusMsg] = useState<string | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [copiedKey, setCopiedKey] = useState<string | null>(null);

  const activeBlend = useMemo(
    () => blends.find((b) => b.id === activeId) ?? blends[0] ?? null,
    [blends, activeId],
  );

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
        setActiveId(joined.id);
        setStatusMsg(`Blended with ${joined.profileA.name} (${joined.matchPercent}% Taste Match)! Synced automatically to both devices.`);
        return;
      }

      const payload = parsed.payload;
      if (payload.kind === 'merged' && payload.b) {
        const merged = mixBlendProfiles(payload.a, payload.b, payload.blendId);
        const updated = upsertSavedBlend(merged);
        setBlends(updated);
        setActiveId(merged.id);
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
      setActiveId(mixed.id);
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

  // Handle incoming ?code=XXXXXX or #payload links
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

  // Poll pending rooms automatically so creator gets the Blend as soon as someone joins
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
          setActiveId(resolved.id);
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

  // Also check if active room-backed Blend was refreshed by the other user
  useEffect(() => {
    const code = activeBlend?.roomCode;
    if (!code) return;
    let cancelled = false;
    void pollBlendRoomOnServer(code).then((latest) => {
      if (latest && !cancelled && latest.tracks.length !== activeBlend.tracks.length) {
        setBlends(loadSavedBlends());
      }
    });
    return () => {
      cancelled = true;
    };
  }, [activeBlend?.id, activeBlend?.roomCode, activeBlend?.tracks.length]);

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

      // Offline fallback if server is unreachable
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

  const handlePlayBlend = (blend: SavedBlend, startIndex = 0) => {
    if (!blend.tracks.length) return;
    const tracks = blend.tracks.map(toZenTrack);
    playList(tracks, startIndex, { source: { title: `Blend • ${blend.title}`, type: 'other' } });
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
    setStatusMsg('Copied Blend link — opens in the Zen app on Android or in browser on PC.');
  };

  const handleDeleteBlend = (id: string) => {
    const next = deleteSavedBlend(id);
    setBlends(next);
    if (activeId === id) setActiveId(next[0]?.id ?? null);
  };

  const handleCancelPending = (code: string) => {
    setPendingBlends(removePendingBlend(code));
  };

  return (
    <div className={settingsUi.centered}>
      <PageHeader title="Blend" />
      <p className="mx-4 mb-4 type-body-tall text-secondary">
        Combine your music taste with a friend across Web and Android into a shared playlist that syncs automatically.
      </p>

      {isAndroidBrowser && incomingAppUri && (
        <div className={`${card} flex items-center justify-between gap-3 border border-white/15`}>
          <p className="type-callout text-primary">Have the Zen Android app installed?</p>
          <a href={incomingAppUri} className={primaryBtn}>
            <ExternalLink className="size-4" />
            <span>Open in App</span>
          </a>
        </div>
      )}

      <div className={card}>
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
        </div>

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

        {statusMsg && <p className="mt-2.5 type-callout text-primary">{statusMsg}</p>}
        {errorMsg && <p className="mt-2.5 type-callout text-red">{errorMsg}</p>}
      </div>

      {/* Pending Invites Waiting for a Friend */}
      {pendingBlends.map((p) => (
        <div key={p.code} className={`${card} flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between border border-white/10`}>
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
                Share the link — your Blend will appear here automatically when they open it.
              </p>
            </div>
          </div>
          <div className="flex items-center gap-2 flex-none">
            <button type="button" onClick={() => void copyText(p.shareUrl, `pending_${p.code}`)} className={secondaryBtn}>
              {copiedKey === `pending_${p.code}` ? <Check className="size-3.5 text-key" /> : <Copy className="size-3.5" />}
              <span>{copiedKey === `pending_${p.code}` ? 'Copied' : 'Copy Link'}</span>
            </button>
            <button
              type="button"
              onClick={() => handleCancelPending(p.code)}
              title="Dismiss"
              className={secondaryBtn}
            >
              <X className="size-4" />
            </button>
          </div>
        </div>
      ))}

      {blends.length > 1 && (
        <div className="mx-4 mb-4 flex flex-wrap gap-2">
          {blends.map((b) => {
            const selected = b.id === activeBlend?.id;
            return (
              <button
                key={b.id}
                type="button"
                onClick={() => setActiveId(b.id)}
                className={`rounded-pill px-3.5 py-1.5 type-callout-emphasized transition ${
                  selected ? 'bg-white text-black' : 'bg-quinary text-secondary hover:text-primary'
                }`}
              >
                {b.title} · {b.matchPercent}%
              </button>
            );
          })}
        </div>
      )}

      {activeBlend ? (
        <div className={card}>
          <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between pb-4 border-b border-white/10">
            <div className="flex items-center gap-3.5">
              <div className="flex -space-x-3 flex-none">
                <div className="size-12 rounded-full bg-white/15 border-2 border-black grid place-items-center type-title-3 text-primary uppercase">
                  {activeBlend.profileA.name.slice(0, 1)}
                </div>
                <div className="size-12 rounded-full bg-white/25 border-2 border-black grid place-items-center type-title-3 text-primary uppercase">
                  {activeBlend.profileB.name.slice(0, 1)}
                </div>
              </div>
              <div className="min-w-0">
                <div className="flex flex-wrap items-center gap-2">
                  <h2 className="type-title-3 text-primary truncate">{activeBlend.title}</h2>
                  <span className="inline-flex items-center gap-1 rounded-pill bg-white/15 px-2.5 py-0.5 type-caption-emphasized text-primary">
                    <Sparkles className="size-3" />
                    {activeBlend.matchPercent}% Taste Match
                  </span>
                </div>
                <p className="mt-1 type-callout text-secondary">
                  {activeBlend.sharedArtists.length > 0
                    ? `You both listen to ${activeBlend.sharedArtists.slice(0, 3).join(', ')}`
                    : `${activeBlend.tracks.length} blended tracks`}
                </p>
              </div>
            </div>

            <div className="flex flex-wrap items-center gap-2">
              <button type="button" onClick={() => handlePlayBlend(activeBlend, 0)} className={primaryBtn}>
                <Play className="size-4 fill-current" />
                <span>Play</span>
              </button>
              <button type="button" onClick={() => void handleCopyShareLink(activeBlend)} className={secondaryBtn}>
                {copiedKey === 'merged' ? <Check className="size-4 text-key" /> : <Copy className="size-4" />}
                <span>{copiedKey === 'merged' ? 'Copied' : 'Share Link'}</span>
              </button>
              <button
                type="button"
                onClick={() => void handleRefreshBlend(activeBlend)}
                disabled={busy}
                title="Sync & refresh with your latest plays"
                className={secondaryBtn}
              >
                <RefreshCw className={`size-4 ${busy ? 'animate-spin' : ''}`} />
              </button>
              <button
                type="button"
                onClick={() => handleDeleteBlend(activeBlend.id)}
                title="Delete Blend"
                className={secondaryBtn}
              >
                <Trash2 className="size-4" />
              </button>
            </div>
          </div>

          <ul className="mt-2 divide-y divide-white/5">
            {activeBlend.tracks.map((track, idx) => {
              const badge =
                track.owner === 'both'
                  ? `${activeBlend.profileA.name} & ${activeBlend.profileB.name}`
                  : track.owner === 'a'
                    ? activeBlend.profileA.name
                    : activeBlend.profileB.name;
              return (
                <li key={`${track.videoId}_${idx}`}>
                  <button
                    type="button"
                    onClick={() => handlePlayBlend(activeBlend, idx)}
                    className="w-full flex items-center gap-3 py-2.5 px-2 rounded-[8px] text-left hover:bg-white/5 transition"
                  >
                    <span className="w-5 text-right type-caption text-secondary tabular-nums">{idx + 1}</span>
                    {track.artworkUrl ? (
                      <img
                        src={track.artworkUrl}
                        alt=""
                        className="size-10 rounded-[6px] object-cover bg-white/10 flex-none"
                        loading="lazy"
                      />
                    ) : (
                      <div className="size-10 rounded-[6px] bg-white/10 flex-none grid place-items-center type-caption text-secondary">
                        ♪
                      </div>
                    )}
                    <div className="min-w-0 flex-1">
                      <p className="truncate type-body text-primary">{track.title}</p>
                      <p className="truncate type-callout text-secondary">{track.artist}</p>
                    </div>
                    <span
                      className={`flex-none rounded-pill px-2.5 py-0.5 type-caption ${
                        track.owner === 'both' ? 'bg-white/20 text-primary font-medium' : 'bg-white/10 text-secondary'
                      }`}
                    >
                      {badge}
                    </span>
                  </button>
                </li>
              );
            })}
          </ul>
        </div>
      ) : (
        pendingBlends.length === 0 && (
          <div className={`${card} text-center py-8`}>
            <Users className="size-8 mx-auto mb-2 text-secondary" />
            <p className="type-body-emphasized text-primary">No Blends yet</p>
            <p className="mt-1 type-callout text-secondary">
              Create an invite link above and send it to a friend on Web or Android — your shared playlist will appear here automatically once they join.
            </p>
          </div>
        )
      )}
    </div>
  );
}
