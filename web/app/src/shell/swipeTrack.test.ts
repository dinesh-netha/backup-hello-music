import { describe, expect, it, vi } from 'vitest';

vi.mock('@/state/player', () => ({
  usePlayer: { getState: () => ({ nowPlaying: null, next: vi.fn(), previous: vi.fn() }) },
}));
import {
  evaluateSwipeDirection,
  SWIPE_SETTLE_MS,
  SwipeGestureController,
  SwipeTrackLock,
} from './swipeTrack';

describe('evaluateSwipeDirection', () => {
  it('returns null for slow short drags below threshold', () => {
    expect(evaluateSwipeDirection({ dx: -30, dy: 2, durationMs: 300 })).toBeNull();
    expect(evaluateSwipeDirection({ dx: 20, dy: -4, durationMs: 250 })).toBeNull();
  });

  it('returns null for predominantly vertical drags', () => {
    expect(evaluateSwipeDirection({ dx: -40, dy: 90, durationMs: 120 })).toBeNull();
  });

  it('detects a fast fling left as next and right as previous', () => {
    expect(evaluateSwipeDirection({ dx: -35, dy: 0, durationMs: 50 })).toBe('next');
    expect(evaluateSwipeDirection({ dx: 35, dy: 0, durationMs: 50 })).toBe('previous');
  });
});

describe('SwipeGestureController', () => {
  it('fast long fling changes at most one song', () => {
    const lock = new SwipeTrackLock();
    const ctrl = new SwipeGestureController(lock);

    expect(ctrl.begin(400, 100, 1000)).toBe(true);
    ctrl.move(250, 102);
    ctrl.move(20, 105);
    const first = ctrl.end(-200, 104, 1120);
    expect(first).toEqual({ direction: 'next', wasDrag: true });

    // Any additional swipe/fling before settle is ignored.
    expect(ctrl.begin(400, 100, 1180)).toBe(false);
    expect(ctrl.end(100, 100, 1220)).toEqual({ direction: null, wasDrag: false });
  });

  it('slow short drag snaps back without changing the song', () => {
    const lock = new SwipeTrackLock();
    const ctrl = new SwipeGestureController(lock);

    expect(ctrl.begin(200, 100, 1000)).toBe(true);
    const moved = ctrl.move(172, 101);
    expect(moved.dragging).toBe(true);
    const ended = ctrl.end(172, 101, 1450);
    expect(ended).toEqual({ direction: null, wasDrag: true });
    expect(lock.isLocked(1450)).toBe(false);
  });

  it('quick repeated swipes move one song at a time once settled', () => {
    const lock = new SwipeTrackLock();
    const ctrl = new SwipeGestureController(lock);
    const skips: string[] = [];

    // Swipe 1 (left -> next)
    ctrl.begin(300, 100, 1000);
    ctrl.move(200, 100);
    const r1 = ctrl.end(180, 100, 1100);
    if (r1.direction) skips.push(r1.direction);

    // Swipe 2 too early (still settling) -> ignored
    expect(ctrl.begin(300, 100, 1200)).toBe(false);

    // Swipe 3 after settle -> allowed (right -> previous)
    const t3 = 1100 + SWIPE_SETTLE_MS + 10;
    expect(ctrl.begin(100, 100, t3)).toBe(true);
    ctrl.move(210, 100);
    const r3 = ctrl.end(240, 100, t3 + 120);
    if (r3.direction) skips.push(r3.direction);

    expect(skips).toEqual(['next', 'previous']);
  });
});
