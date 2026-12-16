import type { Track } from '@/data/music/types';
import { AFFINITY_WEIGHTS, TASTE_EVENT_WEIGHTS, TASTE_HALF_LIFE_DAYS, UP_NEXT, type TasteEventKind } from './config';
import { memoryStorage, profiles, type KeyValueStorage, type ProfileStore } from './profileStore';
import type { Mood, SongLanguage, SongProfile } from './types';

/**
 * What the listener does, and the taste it adds up to. Events decay: one
 * from 14 days ago counts half, 28 days a quarter.
 */

export interface TasteEvent {
  id: string;
  kind: TasteEventKind;
  at: number;
  artists: string[];
  film: string | null;
}

export interface PlayRecord {
  id: string;
  versionKey: string;
  at: number;
}

interface Persisted {
  events: TasteEvent[];
  plays: PlayRecord[];
  hidden: string[];
  onboarding: { languages: SongLanguage[]; moods: Mood[] } | null;
}

export type Affinities = Record<'language' | 'mood' | 'artist' | 'composer' | 'era', Map<string, number>>;

const KEY = 'hellomusic:taste:v1';
const MAX_EVENTS = 3000;
const MAX_PLAYS = 400;
const DAY_MS = 86_400_000;

const norm = (s: string) => s.trim().toLowerCase();
const decade = (year: number | null) => (year ? `${Math.floor(year / 10) * 10}s` : null);

export function decayFactor(ageMs: number): number {
  return Math.pow(0.5, Math.max(0, ageMs) / (TASTE_HALF_LIFE_DAYS * DAY_MS));
}

export function createTasteStore(store: ProfileStore = profiles, storage?: KeyValueStorage, now: () => number = Date.now) {
  const storageImpl: KeyValueStorage =
    storage ??
    (() => {
      try {
        if (typeof localStorage !== 'undefined') return localStorage;
      } catch {
        // blocked
      }
      return memoryStorage();
    })();

  let state: Persisted = { events: [], plays: [], hidden: [], onboarding: null };
  try {
    const raw = JSON.parse(storageImpl.getItem(KEY) ?? 'null') as Partial<Persisted> | null;
    if (raw) {
      state = {
        events: Array.isArray(raw.events) ? raw.events : [],
        plays: Array.isArray(raw.plays) ? raw.plays : [],
        hidden: Array.isArray(raw.hidden) ? raw.hidden : [],
        onboarding: raw.onboarding ?? null,
      };
    }
  } catch {
    // Start fresh.
  }

  const listeners = new Set<() => void>();
  let ver = 0;
  let cache: { ver: number; storeVer: number; at: number; aff: Affinities } | null = null;

  const save = () => {
    try {
      storageImpl.setItem(KEY, JSON.stringify(state));
    } catch {
      // Memory still works.
    }
  };
  const changed = () => {
    ver++;
    save();
    for (const l of listeners) l();
  };

  function affinities(): Affinities {
    const t = now();
    // Recomputed at most once a minute unless something changed.
    if (cache && cache.ver === ver && cache.storeVer === store.version() && t - cache.at < 60_000) return cache.aff;
    const aff: Affinities = {
      language: new Map(),
      mood: new Map(),
      artist: new Map(),
      composer: new Map(),
      era: new Map(),
    };
    const add = (m: Map<string, number>, k: string | null, w: number) => {
      if (k) m.set(k, (m.get(k) ?? 0) + w);
    };
    for (const e of state.events) {
      const w = TASTE_EVENT_WEIGHTS[e.kind] * decayFactor(t - e.at);
      const p = store.get(e.id);
      for (const a of p?.artists ?? e.artists) add(aff.artist, norm(a), w);
      if (!p) continue;
      add(aff.language, p.language, w);
      for (const m of p.moods) add(aff.mood, m, w / Math.max(1, p.moods.length));
      for (const c of p.composers) add(aff.composer, norm(c), w);
      add(aff.era, decade(p.year), w * 0.5);
    }
    // Onboarding answers count like a few likes; real history soon outweighs them.
    if (state.onboarding) {
      for (const l of state.onboarding.languages) add(aff.language, l, 6);
      for (const m of state.onboarding.moods) add(aff.mood, m, 4);
    }
    cache = { ver, storeVer: store.version(), at: t, aff };
    return aff;
  }

  const taste = {
    record(kind: TasteEventKind, track: Track): void {
      if (!track.videoId) return;
      // A bare id (nothing else known) still counts; it just has no profile to describe yet.
      if (track.title) store.ensure(track);
      state.events = [
        { id: track.videoId, kind, at: now(), artists: track.artists.map((a) => a.name), film: track.album?.name ?? null },
        ...state.events,
      ].slice(0, MAX_EVENTS);
      if (kind === 'dislike' && !state.hidden.includes(track.videoId)) state.hidden.push(track.videoId);
      if (kind === 'like') state.hidden = state.hidden.filter((id) => id !== track.videoId);
      changed();
    },
    /** A song started playing (for the no-repeat window and language share). */
    recordPlay(track: Track): { replay: boolean } {
      const p = store.ensure(track);
      const replay = state.plays.slice(0, UP_NEXT.noRepeatWindow).some((r) => r.id === track.videoId);
      state.plays = [{ id: track.videoId, versionKey: p.versionKey, at: now() }, ...state.plays].slice(0, MAX_PLAYS);
      changed();
      return { replay };
    },
    recentPlays(limit: number = UP_NEXT.noRepeatWindow): PlayRecord[] {
      return state.plays.slice(0, limit);
    },
    hidden(): ReadonlySet<string> {
      return new Set(state.hidden);
    },
    liked(): ReadonlySet<string> {
      const net = new Map<string, number>();
      for (const e of state.events) if (e.kind === 'like' || e.kind === 'dislike') net.set(e.id, (net.get(e.id) ?? 0) + (e.kind === 'like' ? 1 : -1));
      return new Set([...net].filter(([, n]) => n > 0).map(([id]) => id));
    },
    affinities,
    /**
     * 0 … 1; 0.5 is "no opinion". Each part saturates on its own, so a
     * language heard all day can't drown out which moods and artists the
     * listener actually likes within it.
     */
    affinity(p: SongProfile): number {
      const aff = affinities();
      const part = (raw: number) => Math.tanh(raw / 8);
      const avg = (values: number[]) => (values.length ? values.reduce((a, b) => a + b, 0) / values.length : 0);
      const era = decade(p.year);
      const score =
        AFFINITY_WEIGHTS.mood * part(avg(p.moods.map((m) => aff.mood.get(m) ?? 0))) +
        AFFINITY_WEIGHTS.artist * part(avg(p.artists.map((a) => aff.artist.get(norm(a)) ?? 0))) +
        AFFINITY_WEIGHTS.composer * part(avg(p.composers.map((c) => aff.composer.get(norm(c)) ?? 0))) +
        AFFINITY_WEIGHTS.language * part(p.language ? aff.language.get(p.language) ?? 0 : 0) +
        AFFINITY_WEIGHTS.era * part(era ? aff.era.get(era) ?? 0 : 0);
      return 0.5 + 0.5 * score;
    },
    /** Share of decayed listening per language, from plays whose language is known. */
    languageShare(): Map<SongLanguage, number> {
      const t = now();
      const totals = new Map<SongLanguage, number>();
      let sum = 0;
      for (const r of state.plays) {
        const lang = store.get(r.id)?.language;
        if (!lang) continue;
        const w = decayFactor(t - r.at);
        totals.set(lang, (totals.get(lang) ?? 0) + w);
        sum += w;
      }
      const share = new Map<SongLanguage, number>();
      for (const [l, w] of totals) share.set(l, sum ? w / sum : 0);
      return share;
    },
    /** How much positive history there is (cold start below a threshold). */
    historyWeight(): number {
      return state.events.filter((e) => TASTE_EVENT_WEIGHTS[e.kind] > 0).length + state.plays.length / 3;
    },
    onboarding() {
      return state.onboarding;
    },
    setOnboarding(answers: { languages: SongLanguage[]; moods: Mood[] }) {
      state.onboarding = answers;
      changed();
    },
    events(): readonly TasteEvent[] {
      return state.events;
    },
    subscribe(listener: () => void) {
      listeners.add(listener);
      return () => listeners.delete(listener);
    },
    version: () => ver,
  };
  return taste;
}

export type TasteStore = ReturnType<typeof createTasteStore>;

export const taste: TasteStore = createTasteStore();
