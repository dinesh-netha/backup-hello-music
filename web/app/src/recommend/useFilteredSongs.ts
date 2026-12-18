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
  /** Direct parallel fast-path search so songs render in < 3s without waiting on sequential playlist verification. */
  fastFallback?: () => Promise<Track[]>;
}

const FAST_DEADLINE_MS = 2600;
const fastTrackCache = new Map<string, Track[]>();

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
  const [state, setState] = useState<{
    key: string | null;
    songs: SongProfile[];
    fastTracks: Track[];
    loading: boolean;
  }>(() => {
    const cached = request?.key ? fastTrackCache.get(request.key) : undefined;
    return {
      key: cached && request ? request.key : null,
      songs: [],
      fastTracks: cached ?? [],
      loading: false,
    };
  });
  const version = useRecommendVersion();
  const requestRef = useRef(request);
  requestRef.current = request;

  useEffect(() => {
    const req = requestRef.current;
    if (!req || !ready) return;
    const isCurrent = latest.begin();
    const cached = fastTrackCache.get(req.key);
    setState({
      key: req.key,
      songs: [],
      fastTracks: cached ?? [],
      loading: !cached || cached.length === 0,
    });

    // Hard < 3s loading deadline so skeletons never stall indefinitely
    const deadlineTimer = setTimeout(() => {
      if (isCurrent()) {
        setState((prev) => (prev.key === req.key ? { ...prev, loading: false } : prev));
      }
    }, FAST_DEADLINE_MS);

    // Parallel fast-path search delivers verified language+mood songs in ~500-900ms
    if (req.fastFallback && (!cached || cached.length === 0)) {
      void req
        .fastFallback()
        .then((quick) => {
          if (!isCurrent() || !quick.length) return;
          const sliced = quick.slice(0, req.want);
          fastTrackCache.set(req.key, sliced);
          setState((prev) =>
            prev.key === req.key && prev.songs.length === 0
              ? { ...prev, fastTracks: sliced, loading: false }
              : { ...prev, fastTracks: sliced },
          );
        })
        .catch(() => undefined);
    }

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
        if (isCurrent() && songs.length > 0) {
          setState((prev) => ({
            ...prev,
            key: req.key,
            songs,
            loading: prev.fastTracks.length === 0 && songs.length < req.want,
          }));
        }
      },
    }).then((songs) => {
      clearTimeout(deadlineTimer);
      if (isCurrent() && songs) {
        if (songs.length > 0) {
          const confirmed = finalCheck(
            rankForList(songs)
              .slice(0, req.want)
              .map((p) => p.track),
            req.filter,
          );
          if (confirmed.length > 0) fastTrackCache.set(req.key, confirmed);
        }
        setState((prev) => ({ ...prev, key: req.key, songs, loading: false }));
      }
    });
    // A newer question makes this one stale.
    return () => {
      clearTimeout(deadlineTimer);
      void latest.begin();
    };
  }, [request?.key, ready, latest]);

  const tracks = useMemo(() => {
    if (!request || state.key !== request.key) return [];
    const ranked = rankForList(state.songs).slice(0, request.want);
    // Checked again right before it is shown, against the current question.
    const verified = finalCheck(
      ranked.map((p) => p.track),
      request.filter,
    );
    if (verified.length >= request.want || state.fastTracks.length === 0) return verified;
    // Merge verified songs first, then fill remaining slots immediately from fast-path search
    const seen = new Set(verified.map((t) => t.videoId));
    const merged = [...verified];
    for (const t of state.fastTracks) {
      if (merged.length >= request.want) break;
      if (!seen.has(t.videoId)) {
        seen.add(t.videoId);
        merged.push(t);
      }
    }
    return merged;
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [request?.key, state, version]);

  return { tracks, loading: !!request && (state.key !== request.key || state.loading) };
}
