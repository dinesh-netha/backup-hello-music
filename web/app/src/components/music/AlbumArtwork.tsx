import { useEffect, useRef, useState } from 'react';
import { artworkCandidates, previewArtwork } from '@/lib/artwork';
import { decodeArtworkCandidate, decodeBestArtwork, getDecodedArtwork } from '@/lib/artworkCache';
import { cachedLetterboxCrop, cropTransformStyle, measureLetterboxCrop, type LetterboxCrop } from '@/lib/artworkCrop';
import { getVisualEngineConfig, reportVisualEngineTelemetry } from '@/lib/visualEngineConfig';

interface Layer {
  id: number;
  videoId: string;
  url: string;
  size: number;
  isPreview: boolean;
  crop: LetterboxCrop | null;
  shown: boolean;
}

const FADE_MS = 250;

function computeEffectiveAspect(image: { naturalWidth: number; naturalHeight: number }, crop: LetterboxCrop | null): number {
  if (crop) return crop.contentAspect;
  if (image.naturalWidth > 0 && image.naturalHeight > 0) {
    return image.naturalWidth / image.naturalHeight;
  }
  return 1;
}

/**
 * Full-resolution cover synchronized strictly to the playing track's canonical
 * `artworkUrl`:
 * - Immediately paints a fast preview (or cached decoded master) so there are no blank waits.
 * - Upgrades smoothly to the genuine 4K/master original without flashing or restarting motion.
 * - Strips baked-in black letterbox bars from YouTube/Google thumbnails while preserving
 *   full-bleed edge-to-edge display and natural aspect ratio for non-square posters.
 */
export function AlbumArtwork({
  videoId,
  artworkUrl,
  fallbackArtworkUrl = null,
  containerAspect = 1,
  onAspectChange,
  className = '',
}: {
  videoId: string;
  artworkUrl: string | null;
  fallbackArtworkUrl?: string | null;
  containerAspect?: number;
  onAspectChange?: (aspect: number) => void;
  className?: string;
}) {
  const [layers, setLayers] = useState<Layer[]>([]);
  const [retry, setRetry] = useState(0);
  const next = useRef(0);
  const current = useRef({ videoId, artworkUrl });
  current.current = { videoId, artworkUrl };
  const shownRef = useRef(layers);
  shownRef.current = layers;
  const aspectCb = useRef(onAspectChange);
  aspectCb.current = onAspectChange;

  // Immediately clear any previous song's layers on track change so stale artwork never lingers.
  useEffect(() => {
    setLayers((all) => all.filter((l) => l.videoId === videoId));
    setRetry(0);
  }, [videoId]);

  useEffect(() => {
    const primary = artworkCandidates(artworkUrl);
    const fallback = artworkCandidates(fallbackArtworkUrl);
    const candidates = [...primary, ...fallback.filter((u) => !primary.includes(u))];
    if (!candidates.length) {
      setLayers((all) => all.map((l) => ({ ...l, shown: false })));
      aspectCb.current?.(1);
      return;
    }

    let cancelled = false;
    const isCurrent = () => !cancelled && current.current.videoId === videoId && current.current.artworkUrl === artworkUrl;

    const pushLayer = async (url: string, image: HTMLImageElement, isPreview: boolean) => {
      if (!isCurrent()) return;
      const crop = await measureLetterboxCrop(url, image).catch(() => null);
      if (!isCurrent()) return;
      if (shownRef.current.some((l) => l.shown && l.url === url && l.videoId === videoId)) return;

      const id = ++next.current;
      const effectiveAspect = computeEffectiveAspect(image, crop);
      aspectCb.current?.(effectiveAspect);
      reportVisualEngineTelemetry({
        requestedArtworkPx: getVisualEngineConfig().maxFullscreenArtworkPx,
        receivedArtworkWidth: image.naturalWidth,
        receivedArtworkHeight: image.naturalHeight,
        artworkStatus: isPreview ? 'preview' : 'native',
      });

      setLayers((all) => [
        ...all,
        { id, videoId, url, size: image.naturalWidth, isPreview, crop, shown: true },
      ]);

      // Remove older layers only after the new layer finishes crossfading in, preventing flashes.
      setTimeout(() => {
        setLayers((all) => all.filter((l) => l.id >= id || l.videoId !== videoId));
      }, FADE_MS + 60);
    };

    // Fast path: if the highest-res candidate is already decoded in memory, paint it at once.
    const cachedFull = candidates.map((c) => ({ url: c, img: getDecodedArtwork(c) })).find((x) => x.img !== null);
    if (cachedFull?.img) {
      void pushLayer(cachedFull.url, cachedFull.img, false);
      return () => {
        cancelled = true;
      };
    }

    // Only show a low-res preview if the 4K/master image hasn't finished decoding within 120ms,
    // preventing blurry flashes when the full-resolution master is already cached or loads fast.
    let previewTimer: ReturnType<typeof setTimeout> | null = null;
    const preview = previewArtwork(artworkUrl ?? fallbackArtworkUrl);
    if (preview && !candidates.includes(preview)) {
      previewTimer = setTimeout(() => {
        if (!isCurrent()) return;
        if (shownRef.current.some((l) => l.shown && l.videoId === videoId && !l.isPreview)) return;
        void decodeArtworkCandidate(preview)
          .then((img) => {
            if (!isCurrent()) return;
            if (shownRef.current.some((l) => l.shown && l.videoId === videoId && !l.isPreview)) return;
            return pushLayer(preview, img, true);
          })
          .catch(() => undefined);
      }, 120);
    }

    let retryTimer: ReturnType<typeof setTimeout> | null = null;
    void decodeBestArtwork(candidates).then((result) => {
      if (previewTimer) clearTimeout(previewTimer);
      if (!isCurrent()) return;
      if (result) return pushLayer(result.url, result.image, false);
      // Retry loading the exact same artwork once on transient network errors; never substitute another cover.
      if (retry === 0) {
        retryTimer = setTimeout(() => {
          if (isCurrent()) setRetry(1);
        }, 1500);
      }
    });

    return () => {
      cancelled = true;
      if (previewTimer) clearTimeout(previewTimer);
      if (retryTimer) clearTimeout(retryTimer);
    };
  }, [videoId, artworkUrl, fallbackArtworkUrl, retry]);

  // Remove faded-out previous track layers after transition finishes.
  useEffect(() => {
    if (!layers.some((l) => !l.shown)) return;
    const timer = setTimeout(() => setLayers((all) => all.filter((l) => l.shown)), FADE_MS + 60);
    return () => clearTimeout(timer);
  }, [layers]);

  const top = [...layers].reverse().find((l) => l.shown && l.videoId === videoId);
  return (
    <div
      className={`overflow-hidden ${top ? '' : 'bg-quinary/30 '}${/\b(absolute|fixed|sticky)\b/.test(className) ? '' : 'relative '}${className}`}
      data-art-url={top?.url ?? artworkUrl ?? undefined}
      data-art-size={top?.size}
      aria-busy={!top || undefined}
    >
      {layers.map((layer) => {
        const crop = layer.crop ?? cachedLetterboxCrop(layer.url);
        return (
          <img
            key={layer.id}
            src={layer.url}
            alt=""
            draggable={false}
            referrerPolicy="no-referrer"
            decoding="async"
            className="absolute inset-0 size-full object-cover opacity-0 transition-opacity ease-out [backface-visibility:hidden] [image-rendering:auto] data-shown:opacity-100"
            style={{
              transitionDuration: `${FADE_MS}ms`,
              ...cropTransformStyle(crop, containerAspect),
            }}
            data-shown={(layer.shown && layer.videoId === videoId) || undefined}
          />
        );
      })}
    </div>
  );
}
