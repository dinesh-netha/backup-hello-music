import { useEffect, useMemo, useRef, useState, useSyncExternalStore } from 'react';
import type { Track } from '@/data/music/types';
import { useYouTubeReady } from '@/data/music/queries';
import { collectEligible, createLatest } from './collect';
import { finalCheck } from './eligibility';
import { languageResolver } from './languageResolver';
import type { CandidateSource } from './moodCatalog';
import { profiles } from './profileStore';
import { taste } from './taste';
import type { SongFilter, SongProfile } from './types';

export interface FilteredSongsRequest {
  /** Changes whenever the question changes (language, mood). */
  key: string;
  filter: SongFilter;
  sources: () => CandidateSource[];
  want: number;
  /** How many source pages it may read before settling for a shorter list. */
  maxBatches?: number;
}

export interface FilteredSongs {
  tracks: Track[];
  /** Still looking (the list may grow). */
  loading: boolean;
}

/** Popular songs the listener is likely to enjoy first. */
export function rankForList(songs: readonly SongProfile[]): SongProfile[] {
  return [...songs].sort((a, b) => 0.6 * b.popularity + 0.4 * taste.affinity(b) - (0.6 * a.popularity + 0.4 * taste.affinity(a)));
}

/** Re-renders when profiles or taste change. */
function useRecommendVersion(): string {
  const p = useSyncExternalStore(profiles.subscribe, profiles.version);
  const t = useSyncExternalStore(taste.subscribe, taste.version);
  return `${p}:${t}`;
}

/**
 * A list of songs that pass [filter], filled in as songs are confirmed.
 * Switching the question drops every answer for the old one: songs for the
 * previous language can never land in the new list.
 */
export function useFilteredSongs(request: FilteredSongsRequest | null): FilteredSongs {
  const { ready } = useYouTubeReady();
  const latest = useRef(createLatest()).current;
  const [state, setState] = useState<{ key: string | null; songs: SongProfile[]; loading: boolean }>({ key: null, songs: [], loading: false });
  const version = useRecommendVersion();
  const requestRef = useRef(request);
  requestRef.current = request;

  useEffect(() => {
    const req = requestRef.current;
    if (!req || !ready) return;
    const isCurrent = latest.begin();
    setState({ key: req.key, songs: [], loading: true });
    void collectEligible({
      filter: req.filter,
      sources: req.sources(),
      want: req.want,
      store: profiles,
      resolve: (tracks, opts) => languageResolver.resolve(tracks, opts),
      hidden: taste.hidden(),
      isCurrent,
      priority: 2,
      ...(req.maxBatches != null && { maxBatches: req.maxBatches }),
      onProgress: (songs) => {
        if (isCurrent()) setState({ key: req.key, songs, loading: true });
      },
    }).then((songs) => {
      if (isCurrent() && songs) setState({ key: req.key, songs, loading: false });
    });
    // A newer question makes this one stale.
    return () => void latest.begin();
  }, [request?.key, ready, latest]);

  const tracks = useMemo(() => {
    if (!request || state.key !== request.key) return [];
    const ranked = rankForList(state.songs).slice(0, request.want);
    // Checked again right before it is shown, against the current question.
    return finalCheck(
      ranked.map((p) => p.track),
      request.filter,
    );
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [request?.key, state, version]);

  return { tracks, loading: !!request && (state.key !== request.key || state.loading) };
}
