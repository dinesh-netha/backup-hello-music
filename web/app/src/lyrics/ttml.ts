import { isGap, type LyricLine, type LyricWord } from './model';

/**
 * Writes lyric lines as the TTML am-lyrics reads (prompt §10.2: every result
 * reaches it through its `ttml` property, so it makes no requests of its own).
 * Apple-sourced documents are passed through untouched instead; this is for
 * everything else: LRC, karaoke, JSON and plain text.
 *
 * - Word-timed lines: one `<span>` per syllable, adjacent within a word and
 *   separated by a space between words, which is how am-lyrics (like Apple)
 *   tells a syllable from a word.
 * - The answering vocal: a `ttm:role="x-bg"` span holding its own spans.
 * - Line-timed lines: a bare `<p begin end>`; am-lyrics sweeps them whole.
 * - Untimed lyrics: paragraphs with no times, which am-lyrics shows unsynced.
 * - Duets: two voices, `v1` (a person) and `v2` (typed "other", so a song that
 *   opens on the answering side starts on the right), which am-lyrics lays
 *   out with the same alternation rule as LyricAlignments.kt.
 */

const escape = (text: string) =>
  text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');

const clock = (ms: number) => (Math.max(0, ms) / 1000).toFixed(3);

function spansOf(words: LyricWord[]): string {
  return words
    .map((word) => {
      if (!word.syllables.length) {
        return `<span begin="${clock(word.startMs)}" end="${clock(word.endMs)}">${escape(word.text)}</span>`;
      }
      return word.syllables
        .map(
          (s) =>
            `<span begin="${clock(s.startMs)}" end="${clock(s.endMs)}">${escape(word.text.slice(s.startChar, s.endChar))}</span>`,
        )
        .join('');
    })
    .join(' ');
}

function synthesizeWordSpans(text: string, startMs: number, endMs: number): string {
  const words = text.trim().split(/\s+/).filter(Boolean);
  if (!words.length) return escape(text);
  const rawSpan = Math.max(400, endMs - startMs);
  // Cap active singing sweep so long instrumental gaps don't stretch the final words unnaturally
  const charTotal = words.reduce((sum, w) => sum + w.length, 0);
  const singDuration = Math.min(rawSpan, Math.max(1600, charTotal * 95 + words.length * 140));
  const weights = words.map((w) => Math.max(1.5, w.length + 1.2));
  const totalWeight = weights.reduce((a, b) => a + b, 0);

  let cursor = startMs;
  return words
    .map((word, idx) => {
      const dur = (singDuration * weights[idx]!) / totalWeight;
      const wStart = cursor;
      const wEnd = idx === words.length - 1 ? Math.max(wStart + 80, startMs + singDuration) : wStart + dur;
      cursor = wEnd;
      return `<span begin="${clock(wStart)}" end="${clock(wEnd)}">${escape(word)}</span>`;
    })
    .join(' ');
}

export function writeTtml(lines: LyricLine[], language = 'en'): string {
  const sung = lines.filter((l) => !isGap(l));
  const timed = sung.some((l) => l.timeMs > 0 || l.words.length);
  const duet = sung.some((l) => l.alignment === 'end');

  const paragraphs = sung.map((l, index) => {
    const agent = duet ? ` ttm:agent="${l.alignment === 'end' ? 'v2' : 'v1'}"` : '';
    if (!timed) return `<p${agent}>${escape(l.text)}</p>`;
    const next = sung[index + 1]?.timeMs;
    if (l.words.length) {
      const lastEnd = Math.max(l.words.at(-1)!.endMs, l.background?.words.at(-1)?.endMs ?? 0);
      const background = l.background?.words.length
        ? ` <span ttm:role="x-bg">${spansOf(l.background.words)}</span>`
        : '';
      return `<p begin="${clock(l.timeMs)}" end="${clock(lastEnd)}"${agent}>${spansOf(l.words)}${background}</p>`;
    }
    // Upgrade line-timed lyrics (LRCLIB, KuGou, YouTube Music/Captions) with proportional
    // word spans so every timed song renders in am-lyrics' word-by-word sweep style.
    const text = l.background ? `${l.text} ${l.background.text}` : l.text;
    const end = Math.max(l.sungUntilMs ?? next ?? l.timeMs + 4200, l.timeMs + 400);
    return `<p begin="${clock(l.timeMs)}" end="${clock(end)}"${agent}>${synthesizeWordSpans(text, l.timeMs, end)}</p>`;
  });

  const agents = duet ? '<ttm:agent type="person" xml:id="v1"/><ttm:agent type="other" xml:id="v2"/>' : '';
  return (
    `<tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata" ` +
    `xmlns:itunes="http://music.apple.com/lyric-ttml-internal" xml:lang="${escape(language)}" ` +
    `itunes:timing="${timed ? 'Word' : 'None'}">` +
    `<head><metadata>${agents}</metadata></head><body><div>${paragraphs.join('')}</div></body></tt>`
  );
}
