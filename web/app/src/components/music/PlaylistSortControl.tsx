import { ArrowUpDown, Check } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import type { Track } from '@/data/music/types';
import { detailButton } from './DetailHeader';

export type PlaylistSortKey =
  | 'default'
  | 'reversed'
  | 'title-asc'
  | 'title-desc'
  | 'artist-asc'
  | 'artist-desc'
  | 'album-asc'
  | 'album-desc'
  | 'duration-asc'
  | 'duration-desc';

const SORT_OPTIONS: { key: PlaylistSortKey; label: string }[] = [
  { key: 'default', label: 'Date Added (Default)' },
  { key: 'reversed', label: 'Date Added (Reversed)' },
  { key: 'title-asc', label: 'Title (A–Z)' },
  { key: 'title-desc', label: 'Title (Z–A)' },
  { key: 'artist-asc', label: 'Artist (A–Z)' },
  { key: 'artist-desc', label: 'Artist (Z–A)' },
  { key: 'album-asc', label: 'Album (A–Z)' },
  { key: 'album-desc', label: 'Album (Z–A)' },
  { key: 'duration-asc', label: 'Duration (Shortest)' },
  { key: 'duration-desc', label: 'Duration (Longest)' },
];

export function sortPlaylistTracks(tracks: Track[], sortKey: PlaylistSortKey): Track[] {
  if (sortKey === 'default') return tracks;
  if (sortKey === 'reversed') return [...tracks].reverse();
  const copy = [...tracks];
  const cmpStr = (a: string, b: string) => a.localeCompare(b, undefined, { sensitivity: 'base' });
  const leadArtist = (t: Track) => t.artists.map((a) => a.name).join(', ');
  const albumName = (t: Track) => t.album?.name?.trim() ?? '';
  const cmpAlbum = (a: Track, b: Track, desc = false) => {
    const alA = albumName(a);
    const alB = albumName(b);
    if (!alA && !alB) return 0;
    if (!alA) return 1;
    if (!alB) return -1;
    return desc ? cmpStr(alB, alA) : cmpStr(alA, alB);
  };
  const cmpWithinAlbum = (a: Track, b: Track) => {
    if (a.index != null && b.index != null && a.index !== b.index) return a.index - b.index;
    return cmpStr(a.title, b.title);
  };

  switch (sortKey) {
    case 'title-asc':
      return copy.sort((a, b) => cmpStr(a.title, b.title));
    case 'title-desc':
      return copy.sort((a, b) => cmpStr(b.title, a.title));
    case 'artist-asc':
      return copy.sort(
        (a, b) => cmpStr(leadArtist(a), leadArtist(b)) || cmpAlbum(a, b) || cmpWithinAlbum(a, b),
      );
    case 'artist-desc':
      return copy.sort(
        (a, b) => cmpStr(leadArtist(b), leadArtist(a)) || cmpAlbum(a, b) || cmpWithinAlbum(a, b),
      );
    case 'album-asc':
      return copy.sort(
        (a, b) => cmpAlbum(a, b) || cmpStr(leadArtist(a), leadArtist(b)) || cmpWithinAlbum(a, b),
      );
    case 'album-desc':
      return copy.sort(
        (a, b) => cmpAlbum(a, b, true) || cmpStr(leadArtist(a), leadArtist(b)) || cmpWithinAlbum(a, b),
      );
    case 'duration-asc':
      return copy.sort((a, b) => (a.durationSec ?? Number.MAX_SAFE_INTEGER) - (b.durationSec ?? Number.MAX_SAFE_INTEGER));
    case 'duration-desc':
      return copy.sort((a, b) => (b.durationSec ?? -1) - (a.durationSec ?? -1));
    default:
      return tracks;
  }
}

export function PlaylistSortControl({
  value,
  onChange,
}: {
  value: PlaylistSortKey;
  onChange: (next: PlaylistSortKey) => void;
}) {
  const [open, setOpen] = useState(false);
  const rootRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!open) return;
    const onPointerDown = (e: MouseEvent) => {
      if (rootRef.current && !rootRef.current.contains(e.target as Node)) setOpen(false);
    };
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setOpen(false);
    };
    document.addEventListener('mousedown', onPointerDown);
    document.addEventListener('keydown', onKeyDown);
    return () => {
      document.removeEventListener('mousedown', onPointerDown);
      document.removeEventListener('keydown', onKeyDown);
    };
  }, [open]);

  const activeLabel = SORT_OPTIONS.find((o) => o.key === value)?.label ?? 'Sort';

  return (
    <div ref={rootRef} className="relative">
      <button
        type="button"
        onClick={() => setOpen((v) => !v)}
        title={`Sort: ${activeLabel}`}
        className={detailButton.circle}
      >
        <ArrowUpDown className="size-4" />
      </button>

      {open && (
        <div
          role="menu"
          className="absolute right-0 top-11 z-50 w-52 rounded-[12px] border border-white/15 bg-[#181818] p-1.5 shadow-2xl"
        >
          {SORT_OPTIONS.map((opt) => {
            const selected = opt.key === value;
            return (
              <button
                key={opt.key}
                type="button"
                role="menuitemradio"
                aria-checked={selected}
                onClick={() => {
                  onChange(opt.key);
                  setOpen(false);
                }}
                className={`flex w-full items-center justify-between rounded-[8px] px-2.5 py-2 text-left type-callout transition ${
                  selected ? 'bg-white/15 text-primary' : 'text-secondary hover:bg-white/10 hover:text-primary'
                }`}
              >
                <span>{opt.label}</span>
                {selected && <Check className="size-3.5 text-primary" />}
              </button>
            );
          })}
        </div>
      )}
    </div>
  );
}
