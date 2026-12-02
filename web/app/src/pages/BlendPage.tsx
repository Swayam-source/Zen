import { Check, Copy, ExternalLink, Play, RefreshCw, Sparkles, Trash2, UserPlus, Users } from 'lucide-react';
import { useEffect, useMemo, useState } from 'react';
import { useLocation, useNavigate } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { playList } from '@/components/music/play';
import { ANDROID_APP_ID } from '@/data/blend/androidAppId';
import {
  buildBlendAppUrl,
  buildBlendWebUrl,
  buildMyBlendProfile,
  deleteSavedBlend,
  getSavedDisplayName,
  loadSavedBlends,
  mixBlendProfiles,
  parseBlendInput,
  setSavedDisplayName,
  toZenTrack,
  upsertSavedBlend,
  type BlendPayloadV1,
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
  const navigate = useNavigate();

  const [displayName, setDisplayName] = useState(() => getSavedDisplayName());
  const [blends, setBlends] = useState<SavedBlend[]>(() => loadSavedBlends());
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

  const applyPayload = async (payload: BlendPayloadV1) => {
    setBusy(true);
    setErrorMsg(null);
    try {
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
      setStatusMsg(
        `Blended with ${payload.a.name} (${mixed.matchPercent}% Taste Match)! Send the sync-back link below so they get this exact mix too.`,
      );
    } finally {
      setBusy(false);
    }
  };

  useEffect(() => {
    if (!location.hash || location.hash.length < 10) return;
    const rawToken = location.hash.slice(1);
    const payload = parseBlendInput(rawToken);
    if (!payload) return;

    const appUri = buildBlendAppUrl(payload);
    setIncomingAppUri(appUri);

    void applyPayload(payload).finally(() => {
      navigate('/blend', { replace: true });

      // On Android browsers, hand off to the native Zen app if installed (with safe fallback to /blend)
      if (isAndroidBrowser) {
        const guardKey = `zen:blend:handoff:${rawToken.slice(0, 24)}`;
        try {
          if (!sessionStorage.getItem(guardKey)) {
            sessionStorage.setItem(guardKey, '1');
            const fallback = encodeURIComponent(`${window.location.origin}/blend`);
            window.location.href = `intent://blend#${rawToken}#Intent;scheme=zen;package=${ANDROID_APP_ID};S.browser_fallback_url=${fallback};end`;
          }
        } catch {
          // ignore
        }
      }
    });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [location.hash]);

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
      const payload: BlendPayloadV1 = {
        v: 1,
        kind: 'invite',
        blendId: `blend_${Date.now().toString(36)}`,
        a: me,
      };
      const webUrl = buildBlendWebUrl(payload);
      setInviteLink(webUrl);
      await copyText(webUrl, 'invite');
      setStatusMsg(`Invite link created using ${me.tracks.length} of your top tracks and copied to clipboard.`);
    } finally {
      setBusy(false);
    }
  };

  const handleJoinSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg(null);
    const parsed = parseBlendInput(joinInput);
    if (!parsed) {
      setErrorMsg('Invalid Blend invite link. Paste a Zen Blend link from Web or Android.');
      return;
    }
    setJoinInput('');
    await applyPayload(parsed);
  };

  const handleRefreshBlend = async (blend: SavedBlend) => {
    setBusy(true);
    setErrorMsg(null);
    try {
      const me = await buildMyBlendProfile(signedIn, displayName);
      if (me.tracks.length === 0) return;
      const isA = blend.profileA.id === me.id;
      const nextA = isA ? me : blend.profileA;
      const nextB = isA ? blend.profileB : me;
      const refreshed = mixBlendProfiles(nextA, nextB, blend.id);
      const updated = upsertSavedBlend(refreshed);
      setBlends(updated);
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

  const handleCopyMergedLink = async (blend: SavedBlend) => {
    const url = buildBlendWebUrl({
      v: 1,
      kind: 'merged',
      blendId: blend.id,
      a: blend.profileA,
      b: blend.profileB,
    });
    await copyText(url, 'merged');
    setStatusMsg('Copied synced Blend link — opens in the Zen app on Android or in browser on PC.');
  };

  const handleDeleteBlend = (id: string) => {
    const next = deleteSavedBlend(id);
    setBlends(next);
    if (activeId === id) setActiveId(next[0]?.id ?? null);
  };

  return (
    <div className={settingsUi.centered}>
      <PageHeader title="Blend" />
      <p className="mx-4 mb-4 type-body-tall text-secondary">
        Combine your music taste with a friend across Web and Android into a shared playlist updated from your top tracks and artists.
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
            <span>{busy ? 'Building…' : 'Create Invite Link'}</span>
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
            placeholder="Paste a Blend invite or sync link from a friend…"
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
              <button type="button" onClick={() => void handleCopyMergedLink(activeBlend)} className={secondaryBtn}>
                {copiedKey === 'merged' ? <Check className="size-4 text-key" /> : <Copy className="size-4" />}
                <span>{copiedKey === 'merged' ? 'Copied' : 'Sync Link'}</span>
              </button>
              <button
                type="button"
                onClick={() => void handleRefreshBlend(activeBlend)}
                disabled={busy}
                title="Refresh with your latest plays"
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
        <div className={`${card} text-center py-8`}>
          <Users className="size-8 mx-auto mb-2 text-secondary" />
          <p className="type-body-emphasized text-primary">No Blends yet</p>
          <p className="mt-1 type-callout text-secondary">
            Create an invite link above and send it to a friend on Web or Android, or paste their link to generate your shared mix.
          </p>
        </div>
      )}
    </div>
  );
}
