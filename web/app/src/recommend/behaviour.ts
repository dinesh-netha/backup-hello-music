import type { Track } from '@/data/music/types';
import { getPlayhead, usePlayer } from '@/state/player';
import { COMPLETE_SHARE, SKIP_BEFORE_SEC } from './config';
import { taste } from './taste';

/**
 * Turns playback into taste events: a song played past 80% is a "complete",
 * one left inside 30 seconds a "skip", one played again soon after a "replay".
 */

interface Current {
  entryId: string;
  track: Track;
  tier: string;
  maxSec: number;
  durationSec: number;
  /** Already counted (the page was left after it passed 80%). */
  judged: boolean;
}

const playListeners = new Set<(count: number) => void>();
let plays = 0;

/** Called with the running play count each time a new song starts (Home refreshes every 5). */
export function onSongStarted(listener: (count: number) => void): () => void {
  playListeners.add(listener);
  return () => playListeners.delete(listener);
}

/** The verdict on a song that has just stopped being the current one. */
export function judgePlay(maxSec: number, durationSec: number): 'complete' | 'skip' | null {
  if (durationSec > 0 && maxSec >= durationSec * COMPLETE_SHARE) return 'complete';
  // A song shorter than the skip window can't be told apart from a finished one.
  if (maxSec < SKIP_BEFORE_SEC && (durationSec === 0 || durationSec > SKIP_BEFORE_SEC + 5)) return 'skip';
  return null;
}

let started = false;

export function startBehaviourTracking(): () => void {
  if (started) return () => {};
  started = true;
  let current: Current | null = null;

  const close = () => {
    if (!current) return;
    const verdict = current.judged ? null : judgePlay(current.maxSec, current.durationSec);
    if (verdict) taste.record(verdict, current.track);
    current = null;
  };

  const unsubscribe = usePlayer.subscribe((state) => {
    const entry = state.queue[state.index];
    if (!entry || state.status === 'loading' || state.status === 'error') return;
    if (current?.entryId === entry.entryId) {
      if (state.nowPlaying?.durationSec) current.durationSec = state.nowPlaying.durationSec;
      return;
    }
    close();
    current = {
      entryId: entry.entryId,
      track: entry.track,
      tier: entry.tier,
      maxSec: 0,
      durationSec: state.nowPlaying?.durationSec || entry.track.durationSec || 0,
      judged: false,
    };
    const { replay } = taste.recordPlay(entry.track);
    // A replay is the user choosing the song again, not AutoPlay bringing it round.
    if (replay && entry.tier !== 'autoplay') taste.record('replay', entry.track);
    plays++;
    for (const l of playListeners) l(plays);
  });

  // The furthest point reached in the current song, sampled once a second.
  const timer = setInterval(() => {
    if (!current) return;
    const head = getPlayhead();
    if (head && !head.paused && head.sec > current.maxSec) current.maxSec = head.sec;
  }, 1000);

  const onHide = () => {
    // Leaving the page: a song already past 80% counts now, in case the tab is closed.
    if (document.visibilityState !== 'hidden' || !current || current.judged || !current.durationSec) return;
    if (current.maxSec >= current.durationSec * COMPLETE_SHARE) {
      taste.record('complete', current.track);
      current.judged = true;
    }
  };
  document.addEventListener('visibilitychange', onHide);

  return () => {
    unsubscribe();
    clearInterval(timer);
    document.removeEventListener('visibilitychange', onHide);
    started = false;
  };
}
