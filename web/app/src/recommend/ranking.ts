import { UP_NEXT, UP_NEXT_WEIGHTS } from './config';
import type { SongProfile } from './types';

/**
 * Ranking runs only on songs the filter already let through; it orders, it
 * never admits. Diversity rules then pick from the ranked list.
 */

const norm = (s: string) => s.trim().toLowerCase();

function overlap(a: readonly string[], b: readonly string[]): boolean {
  const set = new Set(a.map(norm));
  return b.some((x) => set.has(norm(x)));
}

/** Mood overlap and energy closeness, 0 … 1. */
export function moodEnergySimilarity(seed: SongProfile, c: SongProfile): number {
  const union = new Set([...seed.moods, ...c.moods]);
  const shared = seed.moods.filter((m) => c.moods.includes(m)).length;
  const mood = union.size ? shared / union.size : 0.5;
  const energy = seed.energy != null && c.energy != null ? 1 - Math.abs(seed.energy - c.energy) : 0.5;
  return 0.6 * mood + 0.4 * energy;
}

/** Same composer, film or artist, 0 … 1. */
export function relation(seed: SongProfile, c: SongProfile): number {
  if (seed.composers.length && overlap(seed.composers, c.composers)) return 1;
  if (seed.film && c.film && norm(seed.film) === norm(c.film)) return 1;
  if (overlap(seed.artists, c.artists)) return 0.7;
  return 0;
}

export function eraCloseness(seed: SongProfile, c: SongProfile): number {
  if (seed.year == null || c.year == null) return 0.5;
  return 1 - Math.min(Math.abs(seed.year - c.year), 20) / 20;
}

/** The Up Next score (Step 4A): 40% mood/energy, 25% relation, 20% taste, 10% era, 5% popularity. */
export function upNextScore(seed: SongProfile, c: SongProfile, tasteAffinity: number): number {
  return (
    UP_NEXT_WEIGHTS.moodEnergy * moodEnergySimilarity(seed, c) +
    UP_NEXT_WEIGHTS.relation * relation(seed, c) +
    UP_NEXT_WEIGHTS.taste * tasteAffinity +
    UP_NEXT_WEIGHTS.era * eraCloseness(seed, c) +
    UP_NEXT_WEIGHTS.popularity * c.popularity
  );
}

const filmOf = (p: SongProfile) => (p.film ? norm(p.film) : null);

/** How many songs at the end of [list] share [same] with the candidate. */
function runLength(list: readonly SongProfile[], same: (q: SongProfile) => boolean): number {
  let n = 0;
  for (let i = list.length - 1; i >= 0 && same(list[i]!); i--) n++;
  return n;
}

const artistRun = (tail: readonly SongProfile[], p: SongProfile) =>
  p.artists.length ? runLength(tail, (q) => overlap(q.artists, p.artists)) : 0;
const filmRun = (tail: readonly SongProfile[], p: SongProfile) => {
  const film = filmOf(p);
  return film ? runLength(tail, (q) => filmOf(q) === film) : 0;
};

/**
 * Picks up to [limit] from [ranked] (best first), keeping:
 * - nothing whose id or version is in [blockedIds] / [blockedVersions];
 * - no two versions of one song;
 * - at most UP_NEXT.maxRunPerArtistOrFilm in a row from one artist or one film
 *   (counting on from [before], the songs already queued ahead).
 * A song held back for a run goes in a later slot if it can; it is never
 * replaced by a song that fails the filter.
 */
export function pickDiverse(
  ranked: readonly SongProfile[],
  limit: number,
  {
    before = [],
    blockedIds = new Set<string>(),
    blockedVersions = new Set<string>(),
    maxRun = UP_NEXT.maxRunPerArtistOrFilm,
  }: {
    before?: readonly SongProfile[];
    blockedIds?: ReadonlySet<string>;
    blockedVersions?: ReadonlySet<string>;
    maxRun?: number;
  } = {},
): SongProfile[] {
  const out: SongProfile[] = [];
  const versions = new Set(blockedVersions);
  const pool = ranked.filter((p) => !blockedIds.has(p.id));
  const used = new Set<string>();
  while (out.length < limit) {
    const tail = [...before, ...out];
    const next = pool.find(
      (p) =>
        !used.has(p.id) &&
        !versions.has(p.versionKey) &&
        artistRun(tail, p) < maxRun &&
        filmRun(tail, p) < maxRun,
    );
    if (!next) break;
    used.add(next.id);
    versions.add(next.versionKey);
    out.push(next);
  }
  return out;
}
