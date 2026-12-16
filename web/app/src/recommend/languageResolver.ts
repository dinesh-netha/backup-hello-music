import { matchesOfficialCandidate } from '@/data/metadata/creditParser';
import { officialSongMetadataService } from '@/data/metadata/officialMetadata';
import type { OfficialSongMetadata, SongMetadataQuery } from '@/data/metadata/types';
import type { Track } from '@/data/music/types';
import { languageFromGenre, languageFromName, isDevotionalGenre } from './classify';
import { EVIDENCE_CONFIDENCE, ITUNES } from './config';
import { profiles, type ProfileStore } from './profileStore';
import type { Evidence, Mood, SongLanguage } from './types';

/**
 * Works out the language of recordings from real catalogue data:
 * 1. the official metadata service's cache, when a real source gave the language;
 * 2. the iTunes catalogue genre of the exact recording, matched on title,
 *    artists, version and duration (one call answers a whole film's songs).
 * Never from a title or a search keyword.
 */

type FetchText = (url: string) => Promise<string | null>;

export interface ResolverDeps {
  store: ProfileStore;
  fetchText: FetchText;
  /** Cached official metadata for a track, or null. */
  peekOfficial: (query: SongMetadataQuery) => OfficialSongMetadata | null;
  now: () => number;
  sleep: (ms: number) => Promise<void>;
  minGapMs: number;
  maxGapMs: number;
}

interface Job {
  key: string;
  term: string;
  tracks: Track[];
  priority: number;
  cancelled: () => boolean;
  done: () => void;
}

const LANGUAGE_NAMES: Record<SongLanguage, string> = {
  telugu: 'Telugu',
  hindi: 'Hindi',
  english: 'English',
  tamil: 'Tamil',
  malayalam: 'Malayalam',
  kannada: 'Kannada',
  punjabi: 'Punjabi',
  bengali: 'Bengali',
};

/** "Julai (Original Motion Picture Soundtrack)" → "Julai". */
export function cleanAlbumName(name: string): string {
  return name
    .replace(/\((?:original )?(?:motion picture )?(?:soundtrack|ost)[^)]*\)/gi, ' ')
    .replace(/\b(?:original motion picture soundtrack|original soundtrack|ost)\b/gi, ' ')
    .replace(/[-–—:]\s*$/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

const queryOf = (t: Track): SongMetadataQuery => ({
  trackId: t.videoId,
  title: t.title,
  artist: t.artists.map((a) => a.name).join(', '),
  album: t.album?.name ?? null,
  durationSec: t.durationSec,
});

function str(v: unknown): string {
  return typeof v === 'string' ? v : '';
}

export function createLanguageResolver(deps: ResolverDeps) {
  const { store } = deps;
  const queue: Job[] = [];
  let running = false;
  let gap = deps.minGapMs;

  /** Facts the official metadata service already verified, read from its cache. */
  function fromOfficial(track: Track): void {
    const meta = deps.peekOfficial(queryOf(track));
    store.setLookup(track.videoId, { officialAt: deps.now() });
    if (!meta) return;
    // Only a language a real source supplied; never the service's title-based fallback.
    const sourced = meta.sources.some((s) => s.fields.includes('language'));
    const lang = sourced ? languageFromName(meta.language) : null;
    const at = deps.now();
    const language: Evidence<SongLanguage>[] = lang
      ? [{ value: lang, confidence: EVIDENCE_CONFIDENCE.officialMetadata, source: 'official-metadata', ref: meta.sources.map((s) => s.kind).join('+'), at }]
      : [];
    const mood: Evidence<Mood>[] = isDevotionalGenre(meta.genre)
      ? [{ value: 'devotional', confidence: EVIDENCE_CONFIDENCE.itunesDevotionalGenre, source: 'official-metadata', ref: meta.genre ?? '', at }]
      : [];
    store.update(track, {
      language,
      mood,
      year: meta.releaseYear,
      composers: [...new Set([...meta.composers, ...meta.musicDirectors])],
      film: meta.albumOrMovie,
    });
  }

  /** Applies one iTunes answer to the tracks the call was for. */
  function apply(job: Job, items: Record<string, unknown>[]): void {
    const at = deps.now();
    for (const track of job.tracks) {
      let best: { item: Record<string, unknown>; score: number } | null = null;
      for (const item of items) {
        const genre = str(item.primaryGenreName);
        const glang = languageFromGenre(genre);
        const check = matchesOfficialCandidate(queryOf(track), {
          title: str(item.trackName),
          artists: [str(item.artistName)],
          album: str(item.collectionName) || null,
          language: glang ? LANGUAGE_NAMES[glang.language] : null,
          durationSec: typeof item.trackTimeMillis === 'number' ? Math.round(item.trackTimeMillis / 1000) : null,
          isCompilation: /\b(?:hits|best of|collection|jukebox|top \d+|vol\.?\s*\d)\b/i.test(str(item.collectionName)),
        });
        if (check.matched && (!best || check.score > best.score)) best = { item, score: check.score };
      }
      store.setLookup(track.videoId, { itunesAt: at, itunesFound: !!best });
      if (!best) continue;
      const genre = str(best.item.primaryGenreName);
      const glang = languageFromGenre(genre);
      const ref = `itunes:${String(best.item.trackId ?? '')}:${genre}`;
      const year = Number(str(best.item.releaseDate).slice(0, 4)) || null;
      store.update(track, {
        language: glang ? [{ value: glang.language, confidence: glang.confidence, source: 'itunes-genre', ref, at }] : [],
        mood: isDevotionalGenre(genre)
          ? [{ value: 'devotional', confidence: EVIDENCE_CONFIDENCE.itunesDevotionalGenre, source: 'itunes-genre', ref, at }]
          : [],
        year,
        film: track.album?.name ?? (str(best.item.collectionName) || null),
      });
    }
  }

  async function runJob(job: Job): Promise<void> {
    for (const country of ['in', 'us']) {
      const url = `https://itunes.apple.com/search?${new URLSearchParams({
        term: job.term,
        entity: 'song',
        media: 'music',
        limit: '50',
        country,
      })}`;
      const body = await deps.fetchText(url);
      if (body === null) {
        // Throttled or offline: back off, and leave these songs unresolved for now.
        gap = Math.min(deps.maxGapMs, gap * 2);
        return;
      }
      gap = Math.max(deps.minGapMs, gap * 0.8);
      let items: Record<string, unknown>[] = [];
      try {
        items = ((JSON.parse(body) as { results?: unknown[] }).results ?? []).filter(
          (r): r is Record<string, unknown> => !!r && typeof r === 'object',
        );
      } catch {
        items = [];
      }
      apply(job, items);
      // The Indian storefront carries Western releases too: the US one is only
      // worth a second call (3 s at this rate) when India knew nothing at all.
      if (items.length || job.tracks.every((t) => store.lookup(t.videoId).itunesFound)) return;
      await deps.sleep(gap);
    }
  }

  async function pump(): Promise<void> {
    if (running) return;
    running = true;
    try {
      while (queue.length) {
        queue.sort((a, b) => a.priority - b.priority);
        const job = queue.shift()!;
        if (!job.cancelled()) {
          try {
            await runJob(job);
          } catch {
            // One bad answer never stops the queue.
          }
          await deps.sleep(gap);
        }
        job.done();
      }
    } finally {
      running = false;
    }
  }

  function needsItunes(track: Track): boolean {
    const p = store.get(track.videoId);
    if (p?.language) return false;
    const l = store.lookup(track.videoId);
    return !l.itunesAt || deps.now() - l.itunesAt > ITUNES.retryUnresolvedMs;
  }

  return {
    /**
     * Makes sure each track's language has been looked for. Resolves when
     * every lookup it queued has run (or was cancelled). Lower [priority] runs first.
     */
    resolve(tracks: readonly Track[], { priority = 5, cancelled = () => false }: { priority?: number; cancelled?: () => boolean } = {}): Promise<void> {
      const groups = new Map<string, Track[]>();
      for (const track of tracks) {
        if (!track.videoId || !track.title) continue;
        store.ensure(track);
        if (!store.lookup(track.videoId).officialAt) fromOfficial(track);
        if (!needsItunes(track)) continue;
        const album = track.album?.name ? cleanAlbumName(track.album.name) : '';
        const primary = track.artists[0]?.name ?? '';
        const term = album ? album : `${track.title.replace(/\(.*?\)|\[.*?\]/g, ' ')} ${primary}`.replace(/\s+/g, ' ').trim();
        const key = album ? `album:${album.toLowerCase()}` : `song:${term.toLowerCase()}`;
        groups.set(key, [...(groups.get(key) ?? []), track]);
      }
      const waits: Promise<void>[] = [];
      for (const [key, group] of groups) {
        const queued = queue.find((j) => j.key === key);
        if (queued) {
          // Already waiting: add these songs and keep the more urgent priority.
          for (const t of group) if (!queued.tracks.some((q) => q.videoId === t.videoId)) queued.tracks.push(t);
          queued.priority = Math.min(queued.priority, priority);
          const previous = queued.done;
          waits.push(new Promise((r) => (queued.done = () => (previous(), r()))));
          continue;
        }
        waits.push(
          new Promise<void>((done) => {
            queue.push({ key, term: key.startsWith('album:') ? cleanAlbumName(group[0]!.album!.name) : key.slice(5), tracks: group, priority, cancelled, done });
          }),
        );
      }
      void pump();
      return Promise.all(waits).then(() => undefined);
    },
    /** How many lookups are waiting (for diagnostics). */
    pending: () => queue.length,
  };
}

export const languageResolver = createLanguageResolver({
  store: profiles,
  fetchText: async (url) => {
    const { lyricsGet } = await import('@/lyrics/http');
    return lyricsGet(url, { route: 'direct' });
  },
  peekOfficial: (q) => officialSongMetadataService.peek(q),
  now: Date.now,
  sleep: (ms) => new Promise((r) => setTimeout(r, ms)),
  minGapMs: ITUNES.minGapMs,
  maxGapMs: ITUNES.maxGapMs,
});

/**
 * The playing song deserves the full official lookup (DDEX credits, Apple,
 * MusicBrainz); the service caches it for the song info panel too.
 */
export async function resolvePlayingSong(track: Track, store: ProfileStore = profiles): Promise<void> {
  try {
    await Promise.race([
      officialSongMetadataService.resolve(queryOf(track)),
      new Promise((r) => setTimeout(r, 8000)),
    ]);
  } catch {
    // Falls through to iTunes.
  }
  store.setLookup(track.videoId, { officialAt: 0 });
  await languageResolver.resolve([track], { priority: 0 });
}
