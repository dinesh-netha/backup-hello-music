// @vitest-environment happy-dom
import { describe, expect, it } from 'vitest';
import type { Track } from '@/data/music/types';
import { decideLanguage } from './classify';
import { collectEligible, createLatest, type ResolveLanguages } from './collect';
import { EVIDENCE_CONFIDENCE, UP_NEXT } from './config';
import { finalCheck, getEligibleSongs, isEligible, toFilter } from './eligibility';
import { composeHome } from './home';
import type { CandidateSource } from './moodCatalog';
import { createProfileStore, memoryStorage, type ProfileStore } from './profileStore';
import { createTasteStore, type TasteStore } from './taste';
import type { Evidence, Mood, SongLanguage, SongProfile } from './types';
import { buildUpNext, type UpNextDeps } from './upNext';
import { moodAlbumFilter } from './useRecommendedLists';

/* ---------- fixtures ---------- */

const NOW = Date.now();

function track(id: string, title: string, artist: string, film: string | null = null): Track {
  return {
    videoId: id,
    title,
    artists: [{ name: artist, id: null }],
    album: film ? { name: film, id: null } : null,
    durationSec: 220,
    explicit: false,
    thumbnail: null,
    index: null,
    plays: null,
  };
}

const lang = (
  value: SongLanguage,
  source: Evidence<SongLanguage>['source'] = 'official-metadata',
  confidence: number = EVIDENCE_CONFIDENCE.officialMetadata,
): Evidence<SongLanguage> => ({
  value,
  confidence,
  source,
  ref: 'fixture',
  at: NOW,
});
const mood = (value: Mood): Evidence<Mood> => ({ value, confidence: EVIDENCE_CONFIDENCE.editorialCategory, source: 'editorial-category', ref: 'fixture', at: NOW });

interface Tag {
  language?: SongLanguage | null;
  moods?: Mood[];
  popularity?: number;
  year?: number;
}

/** Puts a song in the catalogue with what its real metadata says. */
function add(store: ProfileStore, t: Track, tag: Tag): Track {
  store.update(t, {
    language: tag.language ? [lang(tag.language)] : [],
    mood: (tag.moods ?? []).map(mood),
    ...(tag.popularity != null && { popularity: tag.popularity }),
    ...(tag.year != null && { year: tag.year }),
  });
  return t;
}

/** A candidate source that hands out [tracks] [size] at a time. */
function source(tracks: readonly Track[], size = 10): CandidateSource {
  let at = 0;
  return {
    async next() {
      if (at >= tracks.length) return null;
      const batch = tracks.slice(at, at + size);
      at += size;
      return batch;
    },
  };
}

/** The catalogue look-up a test's "iTunes" knows: id → recording language. */
function resolverFrom(store: ProfileStore, known: Record<string, SongLanguage>): ResolveLanguages {
  return async (tracks) => {
    for (const t of tracks) {
      const l = known[t.videoId];
      if (l) store.update(t, { language: [lang(l, 'itunes-genre', EVIDENCE_CONFIDENCE.itunesRegionalGenre)] });
    }
  };
}

function setup() {
  const store = createProfileStore(memoryStorage(), () => NOW);
  const taste = createTasteStore(store, memoryStorage(), () => NOW);
  return { store, taste };
}

function deps(store: ProfileStore, taste: TasteStore, sources: { mood?: Track[]; search?: Track[] }, resolve?: ResolveLanguages): UpNextDeps {
  return {
    store,
    taste,
    resolve: resolve ?? (async () => {}),
    resolveSeed: async () => {},
    moodSource: () => source(sources.mood ?? []),
    searchSource: () => source(sources.search ?? []),
  };
}

const profilesOf = (store: ProfileStore, tracks: readonly Track[]) => tracks.map((t) => store.get(t.videoId)!);

/** Longest run of consecutive songs sharing an artist or a film. */
function longestRun(list: readonly SongProfile[]): number {
  let best = 0;
  for (const key of [(p: SongProfile) => p.artists[0] ?? '', (p: SongProfile) => p.film ?? '']) {
    let run = 0;
    let prev: string | null = null;
    for (const p of list) {
      const k = key(p);
      run = k && k === prev ? run + 1 : 1;
      prev = k;
      best = Math.max(best, run);
    }
  }
  return best;
}

/** A catalogue: [n] songs in one language/mood, spread over artists and films. */
function catalogue(store: ProfileStore, prefix: string, n: number, tag: Tag, artists = 8, films = 11): Track[] {
  return Array.from({ length: n }, (_, i) =>
    add(store, track(`${prefix}-${i}`, `${prefix} song ${i}`, `${prefix} artist ${i % artists}`, `${prefix} film ${i % films}`), tag),
  );
}

/* ---------- the nine acceptance tests ---------- */

describe('recommendations', () => {
  it('1. one Telugu feel-good song → the next 20 are all Telugu feel-good', async () => {
    const { store, taste } = setup();
    const seed = add(store, track('seed', 'Seed Song', 'Seed Artist', 'Seed Film'), { language: 'telugu', moods: ['feel-good'] });
    const lofi = add(store, track('seed-lofi', 'Seed Song (Lofi Version)', 'Someone Else', 'Seed Film'), { language: 'telugu', moods: ['feel-good'] });
    const teluguFeelGood = catalogue(store, 'te-fg', 40, { language: 'telugu', moods: ['feel-good'] });
    const hindiFeelGood = catalogue(store, 'hi-fg', 10, { language: 'hindi', moods: ['feel-good'] });
    const tamilFeelGood = catalogue(store, 'ta-fg', 5, { language: 'tamil', moods: ['feel-good'] });
    const unknownFeelGood = catalogue(store, 'xx-fg', 5, { language: null, moods: ['feel-good'] });
    const teluguSad = catalogue(store, 'te-sad', 8, { language: 'telugu', moods: ['sad'] });
    // Songs heard recently never come back.
    for (const t of teluguFeelGood.slice(0, 3)) taste.recordPlay(t);

    const result = await buildUpNext(
      {
        seed,
        contextFilter: null,
        stationFilter: null,
        queued: [],
        // YouTube's radio is mixed: it is only a candidate pool.
        radio: [lofi, ...hindiFeelGood, ...teluguSad, ...tamilFeelGood],
        limit: 20,
      },
      deps(store, taste, { mood: [...unknownFeelGood, ...hindiFeelGood, ...teluguFeelGood] }),
    );

    expect(result!.mode).toBe('strict');
    expect(result!.tracks).toHaveLength(20);
    const picked = profilesOf(store, result!.tracks);
    for (const p of picked) {
      expect(p.language).toBe('telugu');
      expect(p.moods).toContain('feel-good');
    }
    const ids = new Set(result!.tracks.map((t) => t.videoId));
    expect(ids.size).toBe(20);
    expect(ids.has('seed-lofi')).toBe(false); // another version of the seed
    for (const t of teluguFeelGood.slice(0, 3)) expect(ids.has(t.videoId)).toBe(false);
    expect(longestRun([store.get('seed')!, ...picked])).toBeLessThanOrEqual(UP_NEXT.maxRunPerArtistOrFilm);
  });

  it('2. a Telugu + Romance Mood Album is 100% Telugu romance', async () => {
    const { store, taste } = setup();
    const teluguRomance = catalogue(store, 'te-ro', 20, { language: 'telugu', moods: ['romance'] });
    const hindiRomance = catalogue(store, 'hi-ro', 10, { language: 'hindi', moods: ['romance'] });
    const teluguParty = catalogue(store, 'te-pa', 10, { language: 'telugu', moods: ['party'] });
    // A search result whose title says "love" but whose mood nobody has confirmed.
    const titleOnly = add(store, track('te-title', 'Love Love Love', 'X', 'Y'), { language: 'telugu' });
    const filter = moodAlbumFilter(['telugu'], 'romance');

    const songs = await collectEligible({
      filter,
      sources: [source([...hindiRomance, ...teluguRomance]), source([...teluguParty, titleOnly])],
      want: 15,
      store,
      resolve: async () => {},
      hidden: taste.hidden(),
    });
    const shown = finalCheck(songs!.map((p) => p.track), filter, { store, hidden: taste.hidden() });

    expect(shown.length).toBeGreaterThanOrEqual(15);
    for (const p of profilesOf(store, shown)) {
      expect(p.language).toBe('telugu');
      expect(p.moods).toContain('romance');
    }
    expect(shown.some((t) => t.videoId === 'te-title')).toBe(false);
  });

  it('3. a Telugu album has zero songs in other languages, shuffled or playing on', async () => {
    const { store, taste } = setup();
    const telugu = catalogue(store, 'te', 12, { language: 'telugu' });
    const others = [...catalogue(store, 'hi', 6, { language: 'hindi' }), ...catalogue(store, 'ta', 6, { language: 'tamil' }), ...catalogue(store, 'xx', 6, { language: null })];
    const filter = toFilter({ language: 'telugu' });

    const list = await collectEligible({ filter, sources: [source([...others, ...telugu], 5)], want: 30, store, resolve: async () => {} });
    expect(list!.length).toBe(12);
    expect(list!.every((p) => p.language === 'telugu')).toBe(true);

    // Shuffle only reorders the same list.
    const shuffled = [...list!].sort(() => Math.random() - 0.5);
    expect(shuffled.every((p) => p.language === 'telugu')).toBe(true);

    // AutoPlay after the album keeps the album's filter.
    const more = catalogue(store, 'te-more', 15, { language: 'telugu' });
    const autoplay = await buildUpNext(
      { seed: telugu[11]!, contextFilter: filter, stationFilter: null, queued: [], radio: others, limit: 10 },
      deps(store, taste, { search: [...others, ...more] }),
    );
    expect(autoplay!.tracks.length).toBeGreaterThan(0);
    expect(profilesOf(store, autoplay!.tracks).every((p) => p.language === 'telugu')).toBe(true);
  });

  it('4. a Tamil or Hindi version of a Telugu film song never appears in Telugu lists', async () => {
    const { store, taste } = setup();
    const original = add(store, track('srivalli-te', 'Srivalli', 'Sid Sriram', 'Pushpa'), { language: 'telugu', moods: ['romance'] });
    // The Hindi dub: same film, same title; the recording itself is Hindi. It sits in a
    // "Telugu hits" playlist, which says Telugu at playlist level only.
    const hindiDub = track('srivalli-hi', 'Srivalli', 'Javed Ali', 'Pushpa');
    store.update(hindiDub, {
      language: [lang('hindi'), lang('telugu', 'editorial-playlist', EVIDENCE_CONFIDENCE.editorialPlaylistLanguage)],
      mood: [mood('romance')],
    });
    const tamilDub = track('srivalli-ta', 'Srivalli', 'Sid Sriram', 'Pushpa (Tamil)');
    store.update(tamilDub, { language: [lang('tamil', 'itunes-genre', 0.92)], mood: [mood('romance')] });

    expect(store.get('srivalli-hi')!.language).toBe('hindi');
    expect(store.get('srivalli-ta')!.language).toBe('tamil');
    // Recording-level evidence decides; playlist names can't overturn it.
    expect(decideLanguage([lang('hindi'), lang('telugu', 'editorial-playlist', 0.6)]).language).not.toBe('telugu');

    const teluguIds = getEligibleSongs({ language: 'telugu' }, { store, hidden: taste.hidden() }).map((p) => p.id);
    expect(teluguIds).toEqual(['srivalli-te']);
    const teluguRomance = getEligibleSongs({ language: 'telugu', mood: 'romance' }, { store, hidden: taste.hidden() }).map((p) => p.id);
    expect(teluguRomance).toEqual(['srivalli-te']);

    const seed = add(store, track('seed', 'Another Telugu Song', 'A', 'B'), { language: 'telugu', moods: ['romance'] });
    const upNext = await buildUpNext(
      { seed, contextFilter: null, stationFilter: null, queued: [], radio: [hindiDub, tamilDub, original], limit: 10 },
      deps(store, taste, { mood: [hindiDub, tamilDub] }),
    );
    expect(upNext!.tracks.map((t) => t.videoId)).toEqual(['srivalli-te']);
  });

  it('5. a song whose language is unknown never appears in a filtered list', async () => {
    const { store, taste } = setup();
    // Only a playlist name and the title hint at Telugu: not enough.
    const weak = track('weak', 'Telugu Love Song', 'Unknown Singer', 'Unknown Album');
    store.update(weak, { language: [lang('telugu', 'editorial-playlist', 0.6)], mood: [mood('romance')] });
    const none = add(store, track('none', 'No Data', 'Nobody'), { moods: ['romance'] });
    add(store, track('known', 'Known', 'Somebody'), { language: 'telugu', moods: ['romance'] });

    expect(store.get('weak')!.language).toBeNull();
    expect(isEligible(store.get('weak'), toFilter({ language: 'telugu' }))).toBe(false);
    expect(isEligible(store.get('none'), toFilter({ language: 'telugu' }))).toBe(false);
    expect(getEligibleSongs({ language: 'telugu', mood: 'romance' }, { store, hidden: taste.hidden() }).map((p) => p.id)).toEqual(['known']);

    const list = await collectEligible({ filter: toFilter({ language: 'telugu' }), sources: [source([weak, none])], want: 10, store, resolve: async () => {} });
    expect(list!.map((p) => p.id)).toEqual(['known']);
  });

  it('6. switching Hindi → Telugu quickly never shows Hindi', async () => {
    const { store } = setup();
    const hindi = Array.from({ length: 6 }, (_, i) => track(`hi-${i}`, `Hindi ${i}`, `H${i}`));
    const telugu = Array.from({ length: 6 }, (_, i) => track(`te-${i}`, `Telugu ${i}`, `T${i}`));
    const known = Object.fromEntries([...hindi.map((t) => [t.videoId, 'hindi']), ...telugu.map((t) => [t.videoId, 'telugu'])]) as Record<string, SongLanguage>;
    const resolve = resolverFrom(store, known);

    // What the screen shows, as the list hook applies it.
    const latest = createLatest();
    let shown: { filter: string; ids: string[] } = { filter: '', ids: [] };
    const show = (filter: ReturnType<typeof toFilter>, isCurrent: () => boolean) => (songs: SongProfile[]) => {
      if (!isCurrent()) return;
      shown = { filter: filter.languages.join(), ids: finalCheck(songs.map((s) => s.track), filter, { store }).map((t) => t.videoId) };
    };

    // Hindi's network answer is slow.
    let releaseHindi!: () => void;
    const gate = new Promise<void>((r) => (releaseHindi = r));
    const slowHindi: CandidateSource = {
      done: false,
      async next() {
        if (this.done) return null;
        await gate;
        this.done = true;
        return hindi;
      },
    } as CandidateSource & { done: boolean };

    const hindiFilter = toFilter({ language: 'hindi' });
    const isHindi = latest.begin();
    const hindiRun = collectEligible({ filter: hindiFilter, sources: [slowHindi], want: 6, store, resolve, isCurrent: isHindi, onProgress: show(hindiFilter, isHindi) });

    // The user switches to Telugu before Hindi answers.
    const teluguFilter = toFilter({ language: 'telugu' });
    const isTelugu = latest.begin();
    const teluguRun = collectEligible({ filter: teluguFilter, sources: [source(telugu)], want: 6, store, resolve, isCurrent: isTelugu, onProgress: show(teluguFilter, isTelugu) });
    const teluguResult = await teluguRun;
    releaseHindi();
    const hindiResult = await hindiRun;

    expect(hindiResult).toBeNull(); // the late answer is dropped
    expect(teluguResult!.every((p) => p.language === 'telugu')).toBe(true);
    expect(shown.filter).toBe('telugu');
    expect(shown.ids.length).toBe(6);
    expect(shown.ids.every((id) => id.startsWith('te-'))).toBe(true);
  });

  it('7. when only 6 songs match, the list has 6', async () => {
    const { store, taste } = setup();
    const six = catalogue(store, 'te-ro', 6, { language: 'telugu', moods: ['romance'] });
    const noise = [
      ...catalogue(store, 'te-sad', 20, { language: 'telugu', moods: ['sad'] }),
      ...catalogue(store, 'hi-ro', 20, { language: 'hindi', moods: ['romance'] }),
    ];
    const filter = moodAlbumFilter(['telugu'], 'romance');
    const list = await collectEligible({ filter, sources: [source([...noise, ...six]), source(noise)], want: 15, store, resolve: async () => {}, hidden: taste.hidden() });
    expect(list!.map((p) => p.id).sort()).toEqual(six.map((t) => t.videoId).sort());

    const seed = six[0]!;
    const upNext = await buildUpNext(
      { seed, contextFilter: null, stationFilter: null, queued: [], radio: noise, limit: 12 },
      deps(store, taste, { mood: noise }),
    );
    // Five others match; nothing is padded in from another language or mood.
    expect(upNext!.tracks).toHaveLength(5);
  });

  it('8. after 10 Telugu romance plays, Home shows more Telugu romance', () => {
    const { store, taste } = setup();
    const romance = catalogue(store, 'te-ro', 14, { language: 'telugu', moods: ['romance'] }, 14, 14);
    catalogue(store, 'te-pa', 14, { language: 'telugu', moods: ['party'], popularity: 0.95 }, 14, 14);
    catalogue(store, 'hi-ro', 14, { language: 'hindi', moods: ['romance'], popularity: 0.95 }, 14, 14);
    const romanceShare = (rows: ReturnType<typeof composeHome>) => {
      const forYou = rows.find((r) => r.kind === 'for-you')!.songs;
      return forYou.filter((p) => p.moods.includes('romance')).length / forYou.length;
    };
    const home = (selected: SongLanguage[]) =>
      composeHome({ pool: store.all(), taste, selected, shownAt: new Map(), now: NOW, totalSongs: 12 });

    const before = romanceShare(home(['telugu']));
    for (const t of romance.slice(0, 10)) {
      taste.recordPlay(t);
      taste.record('complete', t);
    }
    // Nothing picked: Home goes by listening, which is all Telugu now.
    const rows = home([]);
    expect(rows.every((r) => r.language === 'telugu')).toBe(true);
    expect(rows.flatMap((r) => r.songs).every((p) => p.language === 'telugu')).toBe(true);
    expect(romanceShare(rows)).toBeGreaterThan(before);
    expect(romanceShare(rows)).toBeGreaterThanOrEqual(0.75);
  });

  it('9. after 3 early skips of an artist, that artist appears less on Home', () => {
    const { store, taste } = setup();
    const skipped = Array.from({ length: 6 }, (_, i) =>
      add(store, track(`a-${i}`, `A song ${i}`, 'Artist A', `A film ${i}`), { language: 'telugu', moods: ['melody'], popularity: 0.6 }),
    );
    catalogue(store, 'te-other', 20, { language: 'telugu', moods: ['melody'] }, 20, 20);
    const countA = () =>
      composeHome({ pool: store.all(), taste, selected: ['telugu'], shownAt: new Map(), now: NOW, totalSongs: 12 })
        .flatMap((r) => r.songs)
        .filter((p) => p.artists.includes('Artist A')).length;

    const before = countA();
    for (const t of skipped.slice(0, 3)) {
      taste.recordPlay(t);
      taste.record('skip', t);
    }
    const after = countA();
    expect(before).toBeGreaterThan(0);
    expect(after).toBeLessThan(before);
  });

  /* ---------- supporting rules ---------- */

  it('a Mood Album fills in as songs are confirmed, likeliest first, and stops looking once full', async () => {
    const { store } = setup();
    // One big editorial playlist page: 60 party songs. 20 sit in a "Punjabi Party" playlist,
    // 20 in a "Hindi Party" one, 20 in neither; the catalogue knows them all.
    const mk = (prefix: string, l: SongLanguage, named: SongLanguage | null) =>
      Array.from({ length: 20 }, (_, i) => {
        const t = track(`${prefix}-${i}`, `${prefix} ${i}`, `${prefix} artist ${i % 7}`, `${prefix} film ${i % 9}`);
        store.update(t, {
          mood: [mood('party')],
          language: named ? [lang(named, 'editorial-playlist', EVIDENCE_CONFIDENCE.editorialPlaylistLanguage)] : [],
        });
        return [t, l] as const;
      });
    const all = [...mk('pa', 'punjabi', 'punjabi'), ...mk('plain', 'hindi', null), ...mk('hi', 'hindi', 'hindi')];
    const known = Object.fromEntries(all.map(([t, l]) => [t.videoId, l])) as Record<string, SongLanguage>;
    const looked: string[] = [];
    const real = resolverFrom(store, known);
    const resolve: ResolveLanguages = async (tracks, opts) => {
      looked.push(...tracks.map((t) => t.videoId));
      await real(tracks, opts);
    };
    const progress: number[] = [];

    const songs = await collectEligible({
      filter: moodAlbumFilter(['hindi'], 'party'),
      sources: [source(all.map(([t]) => t), 60)],
      want: 15,
      store,
      resolve,
      onProgress: (s) => progress.push(s.length),
    });

    // At least a full album (the last batch of look-ups may confirm one or two extra).
    expect(songs!.length).toBeGreaterThanOrEqual(15);
    expect(songs!.every((p) => p.language === 'hindi' && p.moods.includes('party'))).toBe(true);
    // Grew in steps, not all at the end.
    expect(progress.filter((n) => n > 0 && n < 15).length).toBeGreaterThan(1);
    // The songs a "Hindi" playlist pointed at were checked first; the Punjabi ones never needed checking.
    expect(looked.slice(0, 15).every((id) => id.startsWith('hi-'))).toBe(true);
    expect(looked.some((id) => id.startsWith('pa-'))).toBe(false);
    expect(looked.length).toBeLessThan(20);
  });

  it('a disliked song is hidden everywhere', () => {
    const { store, taste } = setup();
    const t = add(store, track('te-1', 'One', 'A'), { language: 'telugu', moods: ['romance'] });
    add(store, track('te-2', 'Two', 'B'), { language: 'telugu', moods: ['romance'] });
    taste.record('dislike', t);
    expect(getEligibleSongs({ language: 'telugu' }, { store, hidden: taste.hidden() }).map((p) => p.id)).toEqual(['te-2']);
    expect(finalCheck([t], toFilter({ language: 'telugu' }), { store, hidden: taste.hidden() })).toEqual([]);
  });

  it('a seed with no known mood still keeps to its language; one with no known language falls back to the radio', async () => {
    const { store, taste } = setup();
    const seedNoMood = add(store, track('s1', 'Seed', 'S'), { language: 'telugu' });
    const telugu = catalogue(store, 'te', 8, { language: 'telugu' });
    const hindi = catalogue(store, 'hi', 8, { language: 'hindi' });
    const r1 = await buildUpNext(
      { seed: seedNoMood, contextFilter: null, stationFilter: null, queued: [], radio: [...hindi, ...telugu], limit: 6 },
      deps(store, taste, {}),
    );
    expect(r1!.mode).toBe('language-only');
    expect(profilesOf(store, r1!.tracks).every((p) => p.language === 'telugu')).toBe(true);

    const seedUnknown = add(store, track('s2', 'Mystery', 'M'), {});
    const r2 = await buildUpNext(
      { seed: seedUnknown, contextFilter: null, stationFilter: null, queued: [], radio: [...hindi, ...telugu], limit: 6 },
      deps(store, taste, {}),
    );
    expect(r2!.mode).toBe('unfiltered');
    expect(r2!.filter).toBeNull();
  });
});
