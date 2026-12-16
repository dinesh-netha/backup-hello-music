import type { Track } from '@/data/music/types';
import type { LanguageId } from '@/state/language';

/** A real language a song can be in ('all' is a UI choice, never a song's language). */
export type SongLanguage = Exclude<LanguageId, 'all'>;

export const SONG_LANGUAGES: readonly SongLanguage[] = [
  'telugu',
  'hindi',
  'english',
  'tamil',
  'malayalam',
  'kannada',
  'punjabi',
  'bengali',
];

/** The shared mood vocabulary (Step 2), plus the three the Mood Albums shelf already offers. */
export type Mood =
  | 'feel-good'
  | 'romance'
  | 'sad'
  | 'party'
  | 'devotional'
  | 'mass'
  | 'melody'
  | 'chill'
  | 'workout'
  | 'drive'
  | 'focus';

export const MOODS: readonly Mood[] = [
  'feel-good',
  'romance',
  'sad',
  'party',
  'devotional',
  'mass',
  'melody',
  'chill',
  'workout',
  'drive',
  'focus',
];

export type EvidenceSource =
  | 'official-metadata'
  | 'itunes-genre'
  | 'editorial-category'
  | 'editorial-playlist'
  | 'title-lexicon';

/**
 * One piece of evidence for a song's language or mood: what it says, how sure
 * it is, where it came from. Evidence is stored; the decision is recomputed
 * from it, so new evidence can confirm or overturn an old guess.
 */
export interface Evidence<T extends string> {
  value: T;
  confidence: number;
  source: EvidenceSource;
  /** Which playlist, catalogue entry or service it came from, for debugging. */
  ref: string;
  at: number;
}

/** The one shared song profile (Step 2). */
export interface SongProfile {
  id: string;
  title: string;
  artists: string[];
  /** Film or album. */
  film: string | null;
  composers: string[];
  year: number | null;
  /** Decided language, or null when unknown, low confidence or contradicted. */
  language: SongLanguage | null;
  languageConfidence: number;
  /** Moods at or above the mood threshold, strongest first. */
  moods: Mood[];
  /** Confidence per mood, including the ones below the threshold. */
  moodConfidence: Partial<Record<Mood, number>>;
  /** 0 calm … 1 high energy; null when no mood is known. */
  energy: number | null;
  /** 0 … 1. */
  popularity: number;
  /** Same song, other cut or remix: one key. */
  versionKey: string;
  languageEvidence: Evidence<SongLanguage>[];
  moodEvidence: Evidence<Mood>[];
  /** The track as it plays, so a profile can be queued without another fetch. */
  track: Track;
  updatedAt: number;
}

/** What a filtered list asks for. */
export interface SongFilter {
  /** Hard filter: only songs in one of these languages. Empty = no language filter. */
  languages: readonly SongLanguage[];
  /** Hard filter: only songs with at least one of these moods. Empty = any mood. */
  moods: readonly Mood[];
  /** Optional era filter (the Evergreen Retro album): only songs released in or before this year. */
  maxYear?: number | null;
  excludeIds?: ReadonlySet<string>;
}
