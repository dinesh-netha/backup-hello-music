import { useState, useSyncExternalStore } from 'react';
import { HOME } from '@/recommend/config';
import { taste } from '@/recommend/taste';
import { SONG_LANGUAGES, type Mood, type SongLanguage } from '@/recommend/types';
import { getLanguageOption } from '@/state/language';

const MOOD_CHOICES: { id: Mood; label: string }[] = [
  { id: 'feel-good', label: 'Feel Good' },
  { id: 'romance', label: 'Romance' },
  { id: 'melody', label: 'Melody' },
  { id: 'sad', label: 'Sad' },
  { id: 'party', label: 'Party' },
  { id: 'mass', label: 'Mass' },
  { id: 'chill', label: 'Chill' },
  { id: 'devotional', label: 'Devotional' },
];

const SKIPPED_KEY = 'hellomusic:taste-onboarding-skipped';

function Chip({ on, label, onClick }: { on: boolean; label: string; onClick: () => void }) {
  return (
    <button
      type="button"
      aria-pressed={on}
      onClick={onClick}
      className={`rounded-full px-3.5 py-1.5 type-[600_13px/18px] transition-colors ${
        on ? 'bg-key text-white' : 'bg-quinary text-primary hover:bg-quaternary'
      }`}
    >
      {label}
    </button>
  );
}

/**
 * Asked once, of a listener with no history: favourite languages and moods.
 * Their answers seed Home until real listening takes over.
 */
export function TasteOnboarding() {
  useSyncExternalStore(taste.subscribe, taste.version);
  const [skipped, setSkipped] = useState(() => {
    try {
      return localStorage.getItem(SKIPPED_KEY) === '1';
    } catch {
      return false;
    }
  });
  const [languages, setLanguages] = useState<SongLanguage[]>([]);
  const [moods, setMoods] = useState<Mood[]>([]);

  if (skipped || taste.onboarding() || taste.historyWeight() >= HOME.coldStartEvents) return null;

  const toggle = <T,>(list: T[], value: T) => (list.includes(value) ? list.filter((v) => v !== value) : [...list, value]);

  return (
    <section
      className="mx-(--body-gutter) my-6 flex flex-col gap-4 rounded-[16px] border border-divider bg-shelf p-5 max-sm:mx-4"
      data-taste-onboarding
    >
      <div>
        <h2 className="type-title-3-emphasized text-primary">What do you like to listen to?</h2>
        <p className="type-callout text-secondary">Pick your languages and moods. Home learns the rest as you listen.</p>
      </div>
      <div className="flex flex-wrap gap-2" aria-label="Languages">
        {SONG_LANGUAGES.map((l) => (
          <Chip key={l} on={languages.includes(l)} label={getLanguageOption(l).label} onClick={() => setLanguages((s) => toggle(s, l))} />
        ))}
      </div>
      <div className="flex flex-wrap gap-2" aria-label="Moods">
        {MOOD_CHOICES.map((m) => (
          <Chip key={m.id} on={moods.includes(m.id)} label={m.label} onClick={() => setMoods((s) => toggle(s, m.id))} />
        ))}
      </div>
      <div className="flex gap-2">
        <button
          type="button"
          disabled={!languages.length}
          onClick={() => taste.setOnboarding({ languages, moods })}
          className="rounded-full bg-key px-4 py-1.5 type-[600_13px/18px] text-white transition-opacity hover:opacity-90 disabled:opacity-40"
        >
          Done
        </button>
        <button
          type="button"
          onClick={() => {
            try {
              localStorage.setItem(SKIPPED_KEY, '1');
            } catch {
              // Asked again next time.
            }
            setSkipped(true);
          }}
          className="rounded-full bg-quinary px-4 py-1.5 type-[600_13px/18px] text-primary transition-colors hover:bg-quaternary"
        >
          Not now
        </button>
      </div>
    </section>
  );
}
