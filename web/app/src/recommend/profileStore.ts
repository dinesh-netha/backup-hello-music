import type { Track } from '@/data/music/types';
import {
  decideLanguage,
  decideMoods,
  energyFromMoods,
  popularityFromPlays,
  titleMoodEvidence,
  versionKey,
} from './classify';
import { PROFILE_STORE } from './config';
import type { Evidence, Mood, SongLanguage, SongProfile } from './types';

/**
 * The song profile cache: one profile per videoId, built from evidence,
 * persisted so a language or mood is worked out once and reused.
 */

export interface KeyValueStorage {
  getItem(key: string): string | null;
  setItem(key: string, value: string): void;
}

/** A storage that only lives in memory (tests, private windows). */
export function memoryStorage(): KeyValueStorage {
  const data = new Map<string, string>();
  return { getItem: (k) => data.get(k) ?? null, setItem: (k, v) => void data.set(k, v) };
}

function defaultStorage(): KeyValueStorage {
  try {
    if (typeof localStorage !== 'undefined') return localStorage;
  } catch {
    // Storage blocked
  }
  return memoryStorage();
}

/** Bookkeeping about lookups already tried, kept with the profile. */
export interface LookupState {
  /** When iTunes was last asked about this song, and whether it found it. */
  itunesAt?: number;
  itunesFound?: boolean;
  /** When the official metadata cache was last read for it. */
  officialAt?: number;
}

interface Stored {
  profile: SongProfile;
  lookup: LookupState;
}

export interface EvidenceUpdate {
  language?: Evidence<SongLanguage>[];
  mood?: Evidence<Mood>[];
  year?: number | null;
  composers?: string[];
  film?: string | null;
  popularity?: number | null;
}

export interface ProfileStore {
  get(id: string): SongProfile | null;
  lookup(id: string): LookupState;
  setLookup(id: string, patch: LookupState): void;
  /** Makes sure [track] has a profile; returns it. */
  ensure(track: Track): SongProfile;
  /** Adds evidence and facts, and recomputes the decisions. */
  update(track: Track, update: EvidenceUpdate): SongProfile;
  all(): SongProfile[];
  /** Called after every change (debounced persistence, React re-render). */
  subscribe(listener: () => void): () => void;
  /** A number that changes whenever any profile does. */
  version(): number;
  flush(): void;
}

function sameEvidence<T extends string>(a: Evidence<T>, b: Evidence<T>): boolean {
  return a.value === b.value && a.source === b.source && a.ref === b.ref;
}

function mergeEvidence<T extends string>(old: Evidence<T>[], add: Evidence<T>[] | undefined): Evidence<T>[] {
  if (!add?.length) return old;
  const out = [...old];
  for (const e of add) {
    const at = out.findIndex((o) => sameEvidence(o, e));
    if (at >= 0) out[at] = { ...e, confidence: Math.max(out[at]!.confidence, e.confidence) };
    else out.push(e);
  }
  // Keep the newest 24 per kind; old playlist memberships fall away first.
  return out.sort((a, b) => b.at - a.at).slice(0, 24);
}

function decide(profile: SongProfile): SongProfile {
  const lang = decideLanguage(profile.languageEvidence);
  const mood = decideMoods(profile.moodEvidence);
  return {
    ...profile,
    language: lang.language,
    languageConfidence: lang.confidence,
    moods: mood.moods,
    moodConfidence: mood.confidence,
    energy: energyFromMoods(mood.confidence),
  };
}

function baseProfile(track: Track, now: number): SongProfile {
  return decide({
    id: track.videoId,
    title: track.title,
    artists: track.artists.map((a) => a.name).filter(Boolean),
    film: track.album?.name ?? null,
    composers: [],
    year: null,
    language: null,
    languageConfidence: 0,
    moods: [],
    moodConfidence: {},
    energy: null,
    popularity: popularityFromPlays(track.plays) ?? 0.4,
    versionKey: versionKey(track),
    languageEvidence: [],
    moodEvidence: titleMoodEvidence(track.title, now),
    track,
    updatedAt: now,
  });
}

export function createProfileStore(storage: KeyValueStorage = defaultStorage(), now: () => number = Date.now): ProfileStore {
  const map = new Map<string, Stored>();
  const listeners = new Set<() => void>();
  let ver = 0;
  let saveTimer: ReturnType<typeof setTimeout> | null = null;

  try {
    const raw = JSON.parse(storage.getItem(PROFILE_STORE.key) ?? '[]') as unknown;
    if (Array.isArray(raw)) {
      for (const s of raw as Stored[]) {
        if (s?.profile?.id && s.profile.track?.videoId) map.set(s.profile.id, { profile: decide(s.profile), lookup: s.lookup ?? {} });
      }
    }
  } catch {
    // A broken cache is rebuilt from scratch.
  }

  const persist = () => {
    saveTimer = null;
    const rows = [...map.values()].sort((a, b) => b.profile.updatedAt - a.profile.updatedAt).slice(0, PROFILE_STORE.limit);
    try {
      storage.setItem(PROFILE_STORE.key, JSON.stringify(rows));
    } catch {
      // Over quota: keep the newest half and try once more.
      try {
        storage.setItem(PROFILE_STORE.key, JSON.stringify(rows.slice(0, Math.floor(rows.length / 2))));
      } catch {
        // Memory still works.
      }
    }
  };

  const changed = () => {
    ver++;
    if (!saveTimer) saveTimer = setTimeout(persist, 400);
    for (const l of listeners) l();
  };

  const store: ProfileStore = {
    get: (id) => map.get(id)?.profile ?? null,
    lookup: (id) => map.get(id)?.lookup ?? {},
    setLookup(id, patch) {
      const s = map.get(id);
      if (!s) return;
      s.lookup = { ...s.lookup, ...patch };
      changed();
    },
    ensure(track) {
      const existing = map.get(track.videoId);
      if (existing) {
        // A richer copy of the track (an album name, a play count) improves the profile.
        const p = existing.profile;
        if ((!p.film && track.album?.name) || (!p.track.plays && track.plays)) {
          return store.update(track, {
            film: p.film ?? track.album?.name ?? null,
            popularity: Math.max(p.popularity, popularityFromPlays(track.plays) ?? 0),
          });
        }
        return p;
      }
      const profile = baseProfile(track, now());
      map.set(track.videoId, { profile, lookup: {} });
      changed();
      return profile;
    },
    update(track, update) {
      const t = now();
      const existing = map.get(track.videoId) ?? { profile: baseProfile(track, t), lookup: {} };
      const p = existing.profile;
      const next = decide({
        ...p,
        track: track.album || !p.track.album ? { ...p.track, ...track } : p.track,
        film: update.film ?? p.film ?? track.album?.name ?? null,
        year: update.year ?? p.year,
        composers: update.composers?.length ? update.composers : p.composers,
        popularity: update.popularity != null ? Math.max(p.popularity, update.popularity) : p.popularity,
        versionKey: versionKey({ title: p.title, album: p.film ? { name: p.film, id: null } : (track.album ?? null) }),
        languageEvidence: mergeEvidence(p.languageEvidence, update.language),
        moodEvidence: mergeEvidence(p.moodEvidence, update.mood),
        updatedAt: t,
      });
      map.set(track.videoId, { profile: next, lookup: existing.lookup });
      changed();
      return next;
    },
    all: () => [...map.values()].map((s) => s.profile),
    subscribe(listener) {
      listeners.add(listener);
      return () => listeners.delete(listener);
    },
    version: () => ver,
    flush() {
      if (saveTimer) clearTimeout(saveTimer);
      persist();
    },
  };
  return store;
}

/** The app's one profile store. */
export const profiles: ProfileStore = createProfileStore();
