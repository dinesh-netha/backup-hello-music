import type { Track } from '@/data/music/types';
import { usePlayer } from '@/state/player';
import type { TasteEventKind } from './config';
import { profiles } from './profileStore';
import { taste } from './taste';

/** The fullest copy of a track we hold: the queue's, then the profile cache's. */
function findTrack(videoId: string): Track {
  const inQueue = usePlayer.getState().queue.find((e) => e.track.videoId === videoId)?.track;
  return (
    inQueue ??
    profiles.get(videoId)?.track ?? {
      videoId,
      title: '',
      artists: [],
      album: null,
      durationSec: null,
      explicit: false,
      thumbnail: null,
      index: null,
      plays: null,
    }
  );
}

/** Records a like, a playlist add, a search play or a dislike, from wherever the UI has it. */
export function recordSignal(kind: TasteEventKind, track: Track | string): void {
  taste.record(kind, typeof track === 'string' ? findTrack(track) : track);
}

/**
 * "Not interested": the song is hidden everywhere, taken out of what's to
 * come, and its artist, mood and language count against future picks.
 */
export function dislikeTrack(track: Track): void {
  recordSignal('dislike', track);
  const { queue, index } = usePlayer.getState();
  const next = queue.filter((e, i) => i <= index || e.track.videoId !== track.videoId);
  if (next.length !== queue.length) usePlayer.setState({ queue: next });
}
