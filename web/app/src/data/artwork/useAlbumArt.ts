import { useQuery } from '@tanstack/react-query';
import { artKey, fallbackArt, getCachedAlbumArt, lookupAlbumArt, type AlbumArt, type ArtQuery } from './albumArt';

/**
 * The cover to show for the playing track: synchronously returns the prefetched
 * 3000px–4K master when already cached before opening the song, otherwise falls
 * back to YouTube's `=s0` master while the official lookup completes.
 */
export function useAlbumArt(q: ArtQuery | null): { videoId: string | null; art: AlbumArt | null; fallback: AlbumArt | null; searching: boolean } {
  const cached = q ? getCachedAlbumArt(q) : undefined;
  const query = useQuery({
    queryKey: ['album-art', q ? artKey(q) : ''],
    queryFn: () => lookupAlbumArt(q!),
    initialData: cached ?? undefined,
    enabled: !!q?.title.trim() && !!q?.artist.trim(),
    staleTime: Infinity,
    gcTime: 60 * 60_000,
    retry: 1,
  });
  const fallback = q ? fallbackArt(q) : null;
  return {
    videoId: q?.videoId ?? null,
    art: query.data ?? fallback,
    fallback,
    searching: query.isFetching,
  };
}
