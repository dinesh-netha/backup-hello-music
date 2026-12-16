import type { Track } from '@/data/music/types';
import { getLanguageOption } from '@/state/language';
import { collectEligible, type ResolveLanguages } from './collect';
import { UP_NEXT } from './config';
import { finalCheck } from './eligibility';
import type { CandidateSource } from './moodCatalog';
import type { ProfileStore } from './profileStore';
import { pickDiverse, upNextScore } from './ranking';
import type { TasteStore } from './taste';
import type { Mood, SongFilter, SongLanguage, SongProfile } from './types';

/**
 * Up Next / AutoPlay (Step 4A): songs in the language and main mood of the
 * station's seed, ranked, with no recent repeats, no second versions and no
 * long runs of one artist or film.
 */

export type UpNextMode =
  /** Language and mood both known: both are hard filters. */
  | 'strict'
  /** The seed's mood couldn't be established: language only (no mood to match, nothing relaxed). */
  | 'language-only'
  /** The seed's language couldn't be established: no filter can be applied. */
  | 'unfiltered';

export interface UpNextDeps {
  store: ProfileStore;
  taste: TasteStore;
  resolve: ResolveLanguages;
  /** Full lookup for the seed (official metadata + iTunes). */
  resolveSeed: (track: Track) => Promise<void>;
  moodSource: (mood: Mood, languages: readonly SongLanguage[]) => CandidateSource;
  searchSource: (queries: readonly string[]) => CandidateSource;
}

export interface UpNextRequest {
  seed: Track;
  /** The filter of the album/list being played, when there is one; it wins over the seed's own. */
  contextFilter: SongFilter | null;
  /** Filter already chosen for this station (kept while AutoPlay carries on). */
  stationFilter: SongFilter | null;
  /** Upcoming tracks already in the queue, in order. */
  queued: readonly Track[];
  /** YouTube's radio for the seed, as extra candidates. */
  radio: readonly Track[];
  limit: number;
  isCurrent?: () => boolean;
}

export interface UpNextResult {
  tracks: Track[];
  filter: SongFilter | null;
  mode: UpNextMode;
}

/** The seed's own filter: its language, and its strongest mood. */
export function seedFilter(p: SongProfile | null): { filter: SongFilter | null; mode: UpNextMode } {
  if (!p?.language) return { filter: null, mode: 'unfiltered' };
  const main = p.moods[0];
  return main
    ? { filter: { languages: [p.language], moods: [main] }, mode: 'strict' }
    : { filter: { languages: [p.language], moods: [] }, mode: 'language-only' };
}

export async function buildUpNext(req: UpNextRequest, deps: UpNextDeps): Promise<UpNextResult | null> {
  const { store, taste } = deps;
  const isCurrent = req.isCurrent ?? (() => true);

  let filter = req.contextFilter ?? req.stationFilter;
  let mode: UpNextMode = filter ? (filter.moods.length ? 'strict' : 'language-only') : 'unfiltered';
  if (!filter) {
    await deps.resolveSeed(req.seed);
    if (!isCurrent()) return null;
    ({ filter, mode } = seedFilter(store.get(req.seed.videoId)));
  }

  const played = taste.recentPlays(UP_NEXT.noRepeatWindow);
  const queuedProfiles = req.queued.map((t) => store.ensure(t));
  const seedProfile = store.ensure(req.seed);
  const blockedIds = new Set([req.seed.videoId, ...played.map((r) => r.id), ...req.queued.map((t) => t.videoId)]);
  const blockedVersions = new Set([seedProfile.versionKey, ...played.map((r) => r.versionKey), ...queuedProfiles.map((p) => p.versionKey)]);
  const hidden = taste.hidden();

  if (!filter) {
    // Nothing known about the seed's language: no filter can be honest, so the
    // radio plays as YouTube orders it, minus repeats and hidden songs.
    const radio = req.radio.map((t) => store.ensure(t)).filter((p) => !hidden.has(p.id));
    const picked = pickDiverse(radio, req.limit, { before: [seedProfile, ...queuedProfiles], blockedIds, blockedVersions });
    return { tracks: picked.map((p) => p.track), filter: null, mode };
  }

  const languages = filter.languages;
  const sources: CandidateSource[] = [];
  for (const mood of filter.moods) sources.push(deps.moodSource(mood, languages));
  if (!filter.moods.length) {
    // Language-only: the language's own search rows are candidates (still verified one by one).
    sources.push(
      deps.searchSource(
        languages.flatMap((l) => {
          const q = getLanguageOption(l).queries;
          return [q.madeForYou, q.popular, q.trending, q.discover];
        }),
      ),
    );
  }

  const eligible = await collectEligible({
    filter: { ...filter, excludeIds: blockedIds },
    sources,
    want: req.limit * 3,
    store,
    resolve: deps.resolve,
    hidden,
    isCurrent,
    priority: 1,
    seedTracks: req.radio,
    maxBatches: 10,
  });
  if (!eligible || !isCurrent()) return null;

  const ranked = [...eligible].sort((a, b) => upNextScore(seedProfile, b, taste.affinity(b)) - upNextScore(seedProfile, a, taste.affinity(a)));
  const picked = pickDiverse(ranked, req.limit, { before: [seedProfile, ...queuedProfiles], blockedIds, blockedVersions });
  // Checked once more right before it is queued.
  const tracks = finalCheck(
    picked.map((p) => p.track),
    filter,
    { store, hidden },
  );
  return { tracks, filter, mode };
}
