import { useMemo } from 'react';
import { getMoodAlbum, type MoodId } from '@/data/music/moodDiscovery';
import { getLanguageOption, type LanguageId } from '@/state/language';
import { MOOD_ALBUM_FILTERS, toFilter } from './eligibility';
import { moodCatalog } from './moodCatalog';
import type { SongFilter, SongLanguage } from './types';
import { useFilteredSongs, type FilteredSongs, type FilteredSongsRequest } from './useFilteredSongs';

export const MOOD_ALBUM_SIZE = 15;

export function specificLanguages(selected: readonly LanguageId[]): SongLanguage[] {
  return [...new Set(selected.filter((id): id is SongLanguage => id !== 'all'))].sort();
}

/** The filter a Mood Album plays under: the selected language(s) AND the album's mood(s). */
export function moodAlbumFilter(selected: readonly LanguageId[], moodId: MoodId): SongFilter {
  const spec = MOOD_ALBUM_FILTERS[moodId];
  return toFilter({ languages: specificLanguages(selected), moods: spec.moods, maxYear: spec.maxYear ?? null });
}

/**
 * Songs for a Mood Album: only songs whose language is one of [selected] and
 * whose mood is the album's. Fewer than 15 matching → a shorter album.
 */
export function useMoodAlbumSongs(selected: readonly LanguageId[], moodId: MoodId | null): FilteredSongs & { filter: SongFilter | null } {
  const languages = specificLanguages(selected);
  const key = moodId && languages.length ? `mood:${moodId}:${languages.join(',')}` : null;
  const request = useMemo<FilteredSongsRequest | null>(() => {
    if (!key || !moodId) return null;
    const album = getMoodAlbum(moodId)!;
    const filter = moodAlbumFilter(languages, moodId);
    return {
      key,
      filter,
      want: MOOD_ALBUM_SIZE,
      // Every editorial playlist for the mood, page by page, until the album is full.
      maxBatches: 60,
      sources: () => [
        // Editorial playlists bring the mood; their songs' language is then checked one by one.
        ...filter.moods.map((m) => moodCatalog.moodSource(m, languages)),
        // Search results are candidates only: each must still prove its language and mood.
        moodCatalog.searchSource(languages.map((l) => `${getLanguageOption(l).label} ${album.querySuffix}`)),
      ],
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key]);
  const result = useFilteredSongs(request);
  return { ...result, filter: request?.filter ?? null };
}

/** Songs in one language and nothing else (language rows and their autoplay). */
export function useLanguageSongs(language: SongLanguage | null, want: number): FilteredSongs & { filter: SongFilter | null } {
  const key = language ? `lang:${language}:${want}` : null;
  const request = useMemo<FilteredSongsRequest | null>(() => {
    if (!language) return null;
    const q = getLanguageOption(language).queries;
    return {
      key: key!,
      filter: toFilter({ language }),
      want,
      sources: () => [moodCatalog.searchSource([q.popular, q.trending, q.madeForYou, q.discover])],
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key]);
  const result = useFilteredSongs(request);
  return { ...result, filter: request?.filter ?? null };
}
