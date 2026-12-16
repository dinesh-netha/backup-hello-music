import type { Track } from '@/data/music/types';
import type { MoodId } from '@/data/music/moodDiscovery';
import { profiles, type ProfileStore } from './profileStore';
import { taste } from './taste';
import type { Mood, SongFilter, SongLanguage, SongProfile } from './types';

/**
 * THE filter. Up Next, autoplay, Mood Albums, language rows and Home all ask
 * this one question. Language and mood are hard filters, applied before any
 * ranking, and checked again right before songs are shown or queued.
 * A song whose language or mood is unknown or unsure never passes a filter
 * that asks for one.
 */

export interface EligibilityContext {
  store?: ProfileStore;
  /** Disliked songs: never shown, never queued. */
  hidden?: ReadonlySet<string>;
}

export function isEligible(p: SongProfile | null | undefined, filter: SongFilter, hidden: ReadonlySet<string> = new Set()): p is SongProfile {
  if (!p) return false;
  if (hidden.has(p.id)) return false;
  if (filter.excludeIds?.has(p.id)) return false;
  if (filter.languages.length && (!p.language || !filter.languages.includes(p.language))) return false;
  if (filter.moods.length && !p.moods.some((m) => filter.moods.includes(m))) return false;
  if (filter.maxYear != null && (p.year == null || p.year > filter.maxYear)) return false;
  return true;
}

/**
 * Every known song that passes [filter], from the profile cache. The
 * Step 3 function: getEligibleSongs({ language, mood, excludeIds }).
 */
export function getEligibleSongs(
  {
    language,
    mood,
    excludeIds,
    languages,
    moods,
    maxYear,
  }: {
    language?: SongLanguage | null;
    mood?: Mood | null;
    excludeIds?: ReadonlySet<string>;
    languages?: readonly SongLanguage[];
    moods?: readonly Mood[];
    maxYear?: number | null;
  },
  { store = profiles, hidden = taste.hidden() }: EligibilityContext = {},
): SongProfile[] {
  const filter = toFilter({ language, mood, excludeIds, languages, moods, maxYear });
  return store.all().filter((p) => isEligible(p, filter, hidden));
}

export function toFilter({
  language,
  mood,
  excludeIds,
  languages,
  moods,
  maxYear,
}: {
  language?: SongLanguage | null;
  mood?: Mood | null;
  excludeIds?: ReadonlySet<string>;
  languages?: readonly SongLanguage[];
  moods?: readonly Mood[];
  maxYear?: number | null;
}): SongFilter {
  return {
    languages: [...new Set([...(languages ?? []), ...(language ? [language] : [])])],
    moods: [...new Set([...(moods ?? []), ...(mood ? [mood] : [])])],
    maxYear: maxYear ?? null,
    ...(excludeIds && { excludeIds }),
  };
}

/** The last check before a list reaches the screen or the queue. */
export function finalCheck(tracks: readonly Track[], filter: SongFilter, { store = profiles, hidden = taste.hidden() }: EligibilityContext = {}): Track[] {
  return tracks.filter((t) => isEligible(store.get(t.videoId), filter, hidden));
}

/** What each Mood Album tile asks for. "Party & Mass" takes either, "Chill & Melody" either. */
export const MOOD_ALBUM_FILTERS: Record<MoodId, { moods: Mood[]; maxYear?: number }> = {
  romance: { moods: ['romance'] },
  party: { moods: ['party', 'mass'] },
  chill: { moods: ['chill', 'melody'] },
  sad: { moods: ['sad'] },
  workout: { moods: ['workout'] },
  drive: { moods: ['drive'] },
  focus: { moods: ['focus'] },
  // An era album: any mood, but only songs whose release year is known and old enough.
  retro: { moods: [], maxYear: 2005 },
};

/** True when the two filters are the same question. */
export function sameFilter(a: SongFilter | null, b: SongFilter | null): boolean {
  if (!a || !b) return a === b;
  const k = (f: SongFilter) => `${[...f.languages].sort().join(',')}|${[...f.moods].sort().join(',')}|${f.maxYear ?? ''}`;
  return k(a) === k(b);
}
