import { useCallback, useEffect, useMemo, useRef, useState, useSyncExternalStore } from 'react';
import type { Track } from '@/data/music/types';
import { useYouTubeReady } from '@/data/music/queries';
import { getLanguageOption, type LanguageId } from '@/state/language';
import { onSongStarted } from './behaviour';
import { collectEligible, createLatest } from './collect';
import { HOME } from './config';
import { finalCheck } from './eligibility';
import { composeHome, homeLanguages, type HomeRow } from './home';
import { languageResolver } from './languageResolver';
import { moodCatalog } from './moodCatalog';
import { profiles } from './profileStore';
import { taste } from './taste';
import { MOODS, type Mood, type SongFilter, type SongLanguage } from './types';
import { specificLanguages } from './useRecommendedLists';

const SHOWN_KEY = 'hellomusic:home-shown:v1';

function readShown(): Map<string, number> {
  try {
    const raw = JSON.parse(localStorage.getItem(SHOWN_KEY) ?? '{}') as Record<string, number>;
    const cutoff = Date.now() - HOME.avoidShownForMs;
    return new Map(Object.entries(raw).filter(([, at]) => at > cutoff));
  } catch {
    return new Map();
  }
}

function markShown(ids: readonly string[]): void {
  const shown = readShown();
  const now = Date.now();
  for (const id of ids) if (!shown.has(id)) shown.set(id, now);
  try {
    localStorage.setItem(SHOWN_KEY, JSON.stringify(Object.fromEntries(shown)));
  } catch {
    // Home still works; it just can't avoid repeats tomorrow.
  }
}

/** The listener's strongest moods, to harvest songs for. */
function topMoods(limit: number): Mood[] {
  const aff = taste.affinities().mood;
  return MOODS.filter((m) => (aff.get(m) ?? 0) > 0)
    .sort((a, b) => (aff.get(b) ?? 0) - (aff.get(a) ?? 0))
    .slice(0, limit);
}

export interface PersonalHomeRow {
  id: string;
  title: string;
  language: SongLanguage;
  tracks: Track[];
  filter: SongFilter;
}

export interface PersonalHome {
  /** Null: no languages known yet (new listener, All Languages): the caller shows its default Home. */
  rows: PersonalHomeRow[] | null;
  loading: boolean;
  refresh: () => void;
}

/** Whether the listener has scrolled in the last moment; rows don't reshuffle under a moving finger. */
function useScrollIdle(): () => boolean {
  const last = useRef(0);
  useEffect(() => {
    const el = document.getElementById('scrollable-page') ?? window;
    const onScroll = () => {
      last.current = Date.now();
    };
    el.addEventListener('scroll', onScroll, { passive: true });
    return () => el.removeEventListener('scroll', onScroll);
  }, []);
  return useCallback(() => Date.now() - last.current > HOME.scrollIdleMs, []);
}

export function usePersonalHome(selected: readonly LanguageId[]): PersonalHome {
  const { ready } = useYouTubeReady();
  const picked = specificLanguages(selected);
  const tasteVersion = useSyncExternalStore(taste.subscribe, taste.version);
  const storeVersion = useSyncExternalStore(profiles.subscribe, profiles.version);
  const scrollIdle = useScrollIdle();
  const latest = useRef(createLatest()).current;

  /** Bumped on app open (mount), every 5 songs, and on a manual refresh. */
  const [generation, setGeneration] = useState(0);
  const [harvesting, setHarvesting] = useState(false);
  const shownAt = useRef(readShown());
  const [rows, setRows] = useState<HomeRow[] | null>(null);
  const pending = useRef<HomeRow[] | null>(null);

  const languages = useMemo(
    () => homeLanguages(taste, picked),
    // Languages are decided at each refresh, not on every play.
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [picked.join(','), generation],
  );
  const languageKey = [...languages.keys()].join(',');

  const refresh = useCallback(() => {
    shownAt.current = readShown();
    setGeneration((g) => g + 1);
  }, []);

  // Every 5 songs played, Home is rebuilt (shown at the next scroll pause).
  useEffect(
    () =>
      onSongStarted((count) => {
        if (count % HOME.refreshEveryPlays === 0) refresh();
      }),
    [refresh],
  );

  // Harvest: confirm enough songs in each Home language (and the listener's moods).
  useEffect(() => {
    if (!ready || !languages.size) return;
    const isCurrent = latest.begin();
    setHarvesting(true);
    const moods = topMoods(2);
    void (async () => {
      for (const [language, share] of languages) {
        const q = getLanguageOption(language).queries;
        await collectEligible({
          filter: { languages: [language], moods: [] },
          sources: [
            ...moods.map((m) => moodCatalog.moodSource(m, [language])),
            moodCatalog.searchSource([q.madeForYou, q.popular, q.trending, q.discover]),
          ],
          want: Math.ceil(HOME.totalSongs * share * 1.6),
          store: profiles,
          resolve: (tracks, opts) => languageResolver.resolve(tracks, opts),
          hidden: taste.hidden(),
          isCurrent,
          priority: 4,
          maxBatches: 8,
        });
        if (!isCurrent()) return;
      }
    })().finally(() => {
      if (isCurrent()) setHarvesting(false);
    });
    return () => void latest.begin();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [ready, languageKey, generation]);

  // Compose. A new generation replaces Home when scrolling stops; between
  // generations, rows only fill in while Home is still short of songs.
  const composed = useMemo(() => {
    if (!languages.size) return null;
    return composeHome({ pool: profiles.all(), taste, selected: [...languages.keys()], shownAt: shownAt.current, now: Date.now() });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [languageKey, generation, storeVersion, harvesting]);

  const committedKey = useRef<string | null>(null);
  useEffect(() => {
    if (!composed) {
      setRows(null);
      return;
    }
    const key = `${languageKey}|${generation}`;
    const count = (r: HomeRow[] | null) => r?.reduce((n, row) => n + row.songs.length, 0) ?? 0;
    // Other languages: the old rows go at once, whatever the scroll position.
    if (committedKey.current?.split('|')[0] !== languageKey) {
      committedKey.current = key;
      pending.current = null;
      setRows(composed);
      markShown(composed.flatMap((r) => r.songs.map((s) => s.id)));
      return;
    }
    const newGeneration = committedKey.current !== key;
    const stillFilling = count(rows) < HOME.totalSongs * 0.8 && count(composed) > count(rows);
    if (!newGeneration && !stillFilling) return;
    const commit = () => {
      committedKey.current = key;
      setRows(composed);
      markShown(composed.flatMap((r) => r.songs.map((s) => s.id)));
      pending.current = null;
    };
    if (scrollIdle()) commit();
    else {
      pending.current = composed;
      const timer = setInterval(() => {
        if (scrollIdle() && pending.current === composed) {
          clearInterval(timer);
          commit();
        }
      }, 300);
      return () => clearInterval(timer);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [composed]);

  const out = useMemo<PersonalHomeRow[] | null>(() => {
    if (!rows) return null;
    const hidden = taste.hidden();
    return rows
      // Never a row for a language that isn't Home's now.
      .filter((row) => languages.has(row.language))
      .map((row) => {
        const filter: SongFilter = { languages: [row.language], moods: [] };
        const label = getLanguageOption(row.language).label;
        return {
          id: row.id,
          title: row.kind === 'for-you' ? `Made for You · ${label}` : `Discover · ${label}`,
          language: row.language,
          filter,
          // The last check before showing: a song disliked since still disappears at once.
          tracks: finalCheck(
            row.songs.map((s) => s.track),
            filter,
            { hidden },
          ),
        };
      })
      .filter((row) => row.tracks.length > 0);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [rows, tasteVersion, languageKey]);

  return { rows: languages.size ? out ?? [] : null, loading: harvesting && !(out?.length ?? 0), refresh };
}
