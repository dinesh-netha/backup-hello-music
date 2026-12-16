import { normalisedTitle } from '@/playback/queue/builder';
import type { Track } from '@/data/music/types';
import { CONFIDENCE, EVIDENCE_CONFIDENCE } from './config';
import type { Evidence, EvidenceSource, Mood, SongLanguage } from './types';

/**
 * Pure classification rules: catalogue genres and editorial names to
 * evidence, and evidence to a decision. Nothing here reads the network.
 */

// ---- Language from a catalogue genre (recording-level) ------------------------------

/** Apple's regional Indian genres name the language of the recording. */
const REGIONAL_GENRES: readonly [RegExp, SongLanguage][] = [
  [/\btelugu\b|\btollywood\b/i, 'telugu'],
  [/\btamil\b|\bkollywood\b/i, 'tamil'],
  [/\bmalayalam\b|\bmollywood\b/i, 'malayalam'],
  [/\bkannada\b|\bsandalwood\b/i, 'kannada'],
  [/\bpunjabi\b|\bbhangra\b/i, 'punjabi'],
  [/\bbengali\b|\bbangla\b/i, 'bengali'],
  [/\bbollywood\b|\bhindi\b|\bghazals?\b|\bsufi\b/i, 'hindi'],
];

/** Genres that say "not English" without naming one of our languages. */
const NON_ENGLISH_GENRES =
  /\b(?:indian|devotional|spiritual|world|latin|latino|reggaeton|k-?pop|j-?pop|c-?pop|mandopop|cantopop|anime|arabic|turkish|french pop|german pop|schlager|african|afro|brazilian|mpb|sertanejo|samba|bossa|flamenco|regional mexican|tropical|marathi|gujarati|odia|assamese|bhojpuri|haryanvi|rajasthani)\b/i;

/** Mainstream Western genres: almost always English-language recordings. */
const WESTERN_GENRES =
  /^(?:pop|rock|alternative|hip-?hop\/rap|hip-?hop|rap|r&b\/soul|r&b|soul|dance|electronic|singer\/songwriter|country|indie pop|indie rock|hard rock|metal|punk|folk|blues|jazz|adult alternative|pop\/rock|soft rock|teen pop|contemporary r&b|house|edm)$/i;

export interface GenreLanguage {
  language: SongLanguage;
  confidence: number;
}

/** The language a catalogue genre implies for its recording, or null when it implies none. */
export function languageFromGenre(genre: string | null | undefined): GenreLanguage | null {
  const g = genre?.trim();
  if (!g) return null;
  for (const [rx, language] of REGIONAL_GENRES) {
    if (rx.test(g)) return { language, confidence: EVIDENCE_CONFIDENCE.itunesRegionalGenre };
  }
  if (NON_ENGLISH_GENRES.test(g)) return null;
  if (WESTERN_GENRES.test(g)) return { language: 'english', confidence: EVIDENCE_CONFIDENCE.itunesWesternGenre };
  return null;
}

export function isDevotionalGenre(genre: string | null | undefined): boolean {
  return !!genre && /devotional|spiritual|bhajan|bhakti/i.test(genre);
}

/** The official metadata service's canonical language names ("Telugu") to ours. */
export function languageFromName(name: string | null | undefined): SongLanguage | null {
  const n = name?.trim().toLowerCase();
  if (!n) return null;
  const known: Record<string, SongLanguage> = {
    telugu: 'telugu',
    hindi: 'hindi',
    english: 'english',
    tamil: 'tamil',
    malayalam: 'malayalam',
    kannada: 'kannada',
    punjabi: 'punjabi',
    bengali: 'bengali',
  };
  return known[n] ?? null;
}

// ---- Editorial playlist names -------------------------------------------------------

const LANGUAGE_WORDS: readonly [RegExp, SongLanguage][] = [
  [/\btelugu\b|\btollywood\b/i, 'telugu'],
  [/\btamil\b|\bkollywood\b/i, 'tamil'],
  [/\bmalayalam\b|\bmollywood\b/i, 'malayalam'],
  [/\bkannada\b|\bsandalwood\b/i, 'kannada'],
  [/\bpunjabi\b/i, 'punjabi'],
  [/\bbengali\b|\bbangla\b/i, 'bengali'],
  [/\bhindi\b|\bbollywood\b/i, 'hindi'],
  [/\benglish\b/i, 'english'],
];

/** Languages an editorial playlist's name mentions (playlist-level evidence only). */
export function languagesNamedIn(text: string): SongLanguage[] {
  return LANGUAGE_WORDS.filter(([rx]) => rx.test(text)).map(([, lang]) => lang);
}

/** Mood words, for editorial playlist and category names. */
const MOOD_WORDS: readonly [RegExp, Mood][] = [
  [/\bfeel[\s-]?good\b|\bhappy\b|\bcheerful\b|\bupbeat\b|\bgood vibes\b/i, 'feel-good'],
  [/\bromance\b|\bromantic\b|\blove\b|\bpyaar\b|\bishq\b|\bprema\b|\bkadhal\b|\bvalentine/i, 'romance'],
  [/\bsad\b|\bheartbreak|\bbreak[\s-]?up\b|\bemotional\b|\bmelancholy\b|\bsoulful\b/i, 'sad'],
  [/\bparty\b|\bdance\b|\bclub\b/i, 'party'],
  [/\bdevotional\b|\bbhakti\b|\bbhajans?\b|\bspiritual\b|\bdivine\b|\baarti\b/i, 'devotional'],
  [/\bmass\b|\bkuthu\b|\bteenmaar\b|\benergi[sz]e\b|\bpump\b/i, 'mass'],
  [/\bmelod(?:y|ies|ious)\b/i, 'melody'],
  [/\bchill\b|\brelax|\bcalm\b|\bsoothing\b|\blo-?fi\b|\bsleep\b/i, 'chill'],
  [/\bworkout\b|\bgym\b|\bfitness\b|\brunning\b/i, 'workout'],
  [/\bdrive\b|\bdriving\b|\broad\s?trip\b|\bcommute\b|\bnight ride\b/i, 'drive'],
  [/\bfocus\b|\bacoustic\b|\bunplugged\b|\bstudy\b|\bconcentrat/i, 'focus'],
];

export function moodsNamedIn(text: string): Mood[] {
  return MOOD_WORDS.filter(([rx]) => rx.test(text)).map(([, mood]) => mood);
}

/**
 * YouTube Music's Moods & genres tiles and the mood each files under.
 * Matched on the tile's title as YouTube words it.
 */
export const CATEGORY_MOODS: readonly [RegExp, Mood][] = [
  [/^feel\s*good$/i, 'feel-good'],
  [/^romance$/i, 'romance'],
  [/^sad$/i, 'sad'],
  [/^party$/i, 'party'],
  [/^energi[sz]e$/i, 'mass'],
  [/^chill$/i, 'chill'],
  [/^workout$/i, 'workout'],
  [/^commute$/i, 'drive'],
  [/^focus$/i, 'focus'],
  [/^devotional$|^spiritual$/i, 'devotional'],
];

export function moodForCategory(title: string): Mood | null {
  return CATEGORY_MOODS.find(([rx]) => rx.test(title.trim()))?.[1] ?? null;
}

// ---- Decisions ----------------------------------------------------------------------

const RECORDING_LEVEL: ReadonlySet<EvidenceSource> = new Set(['official-metadata', 'itunes-genre']);

/** Noisy-OR: independent pieces of evidence for the same value add up, never past 0.99. */
function combine(confidences: readonly number[]): number {
  const miss = confidences.reduce((acc, c) => acc * (1 - Math.max(0, Math.min(1, c))), 1);
  return Math.min(0.99, 1 - miss);
}

/** Per value, the strongest piece from each source; one source can't stack itself. */
function bestPerSource<T extends string>(evidence: readonly Evidence<T>[]): Map<T, number[]> {
  const best = new Map<string, number>();
  for (const e of evidence) {
    const key = `${e.value}\u0000${e.source}`;
    best.set(key, Math.max(best.get(key) ?? 0, e.confidence));
  }
  const byValue = new Map<T, number[]>();
  for (const [key, conf] of best) {
    const value = key.split('\u0000')[0] as T;
    byValue.set(value, [...(byValue.get(value) ?? []), conf]);
  }
  return byValue;
}

export interface LanguageDecision {
  language: SongLanguage | null;
  confidence: number;
}

/**
 * The language of the recording. Recording-level evidence (the official
 * metadata, the catalogue genre of this exact recording) decides; playlist
 * names can only add weight to what the recording already says. Two
 * recording-level sources that disagree make the language unknown.
 */
export function decideLanguage(evidence: readonly Evidence<SongLanguage>[]): LanguageDecision {
  const recording = evidence.filter((e) => RECORDING_LEVEL.has(e.source));
  const pool = recording.length ? recording : evidence;
  const contenders = [...bestPerSource(pool)].map(([value, confs]) => ({ value, conf: combine(confs) }));
  if (!contenders.length) return { language: null, confidence: 0 };
  contenders.sort((a, b) => b.conf - a.conf);
  const top = contenders[0]!;
  // A real disagreement between recording-level sources: don't guess.
  if (recording.length && contenders.some((c) => c.value !== top.value && c.conf >= 0.6)) {
    return { language: null, confidence: 0 };
  }
  const supporting = evidence.filter((e) => e.value === top.value);
  const confidence = recording.length ? combine([...bestPerSource(supporting)].flatMap(([, c]) => c)) : top.conf;
  return confidence >= CONFIDENCE.language ? { language: top.value, confidence } : { language: null, confidence };
}

export interface MoodDecision {
  moods: Mood[];
  confidence: Partial<Record<Mood, number>>;
}

export function decideMoods(evidence: readonly Evidence<Mood>[]): MoodDecision {
  const confidence: Partial<Record<Mood, number>> = {};
  for (const [mood, confs] of bestPerSource(evidence)) confidence[mood] = combine(confs);
  const moods = (Object.entries(confidence) as [Mood, number][])
    .filter(([, c]) => c >= CONFIDENCE.mood)
    .sort((a, b) => b[1] - a[1])
    .map(([m]) => m);
  return { moods, confidence };
}

const MOOD_ENERGY: Record<Mood, number> = {
  mass: 0.95,
  party: 0.9,
  workout: 0.9,
  'feel-good': 0.7,
  drive: 0.6,
  romance: 0.45,
  melody: 0.4,
  devotional: 0.35,
  chill: 0.3,
  focus: 0.3,
  sad: 0.25,
};

/** Energy from the known moods, weighted by how sure each is. */
export function energyFromMoods(confidence: Partial<Record<Mood, number>>): number | null {
  let weight = 0;
  let total = 0;
  for (const [mood, conf] of Object.entries(confidence) as [Mood, number][]) {
    if (conf < CONFIDENCE.mood) continue;
    weight += conf;
    total += conf * MOOD_ENERGY[mood];
  }
  return weight ? total / weight : null;
}

// ---- Identity and popularity --------------------------------------------------------

const VERSION_WORDS =
  /\b(?:lo-?fi|slowed|reverb|sped up|nightcore|8d|remix|reprise|unplugged|acoustic|female version|male version|sad version|duet version|version|cover|karaoke|instrumental|bgm|ringtone|extended|edit)\b/giu;

/** "Song (Lofi)", "Song - Female Version" and "Song" from one film: one key. */
export function versionKey(track: Pick<Track, 'title' | 'album'>): string {
  const title = normalisedTitle(track.title).replace(VERSION_WORDS, ' ').replace(/\s+/g, ' ').trim();
  const film = track.album?.name ? normalisedTitle(track.album.name).replace(VERSION_WORDS, ' ').replace(/\s+/g, ' ').trim() : '';
  return `${title}|${film}`;
}

/** "19M plays" → 0 … 1 on a log scale (1B plays ≈ 1). */
export function popularityFromPlays(plays: string | null | undefined): number | null {
  const m = plays?.match(/([\d.]+)\s*([KMB])?/i);
  if (!m) return null;
  const n = Number(m[1]) * ({ K: 1e3, M: 1e6, B: 1e9 }[(m[2] ?? '').toUpperCase() as 'K' | 'M' | 'B'] ?? 1);
  if (!Number.isFinite(n) || n <= 0) return null;
  return Math.max(0, Math.min(1, Math.log10(n) / 9));
}

/** A position in an editorial list → 0.5 … 1 (the top of a curated list is popular). */
export function popularityFromRank(index: number, length: number): number {
  if (length <= 1) return 0.75;
  return 1 - (index / (length - 1)) * 0.5;
}

/** Mood words in a song's own title: weak evidence, never enough alone. */
export function titleMoodEvidence(title: string, at: number): Evidence<Mood>[] {
  return moodsNamedIn(title).map((value) => ({
    value,
    confidence: EVIDENCE_CONFIDENCE.titleLexicon,
    source: 'title-lexicon' as const,
    ref: 'title',
    at,
  }));
}
