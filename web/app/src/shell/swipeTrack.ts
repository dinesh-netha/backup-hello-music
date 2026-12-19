import { useCallback, useEffect, useRef, useState } from 'react';
import { usePlayer } from '@/state/player';

export const SWIPE_DISTANCE_THRESHOLD_PX = 56;
export const SWIPE_FLING_MIN_DISTANCE_PX = 24;
export const SWIPE_FLING_VELOCITY_PX_PER_MS = 0.45;
export const SWIPE_SETTLE_MS = 380;

export type SwipeDirection = 'next' | 'previous';

/**
 * Shared single-song transition lock so neither fast flings nor simultaneous
 * pointer + trackpad gestures can ever skip more than one track per swipe.
 */
export class SwipeTrackLock {
  private settledAt = 0;

  isLocked(now: number): boolean {
    return now < this.settledAt;
  }

  tryAcquire(now: number, settleMs = SWIPE_SETTLE_MS): boolean {
    if (this.isLocked(now)) return false;
    this.settledAt = now + settleMs;
    return true;
  }

  reset(): void {
    this.settledAt = 0;
  }
}

export const sharedSwipeTrackLock = new SwipeTrackLock();

export interface SwipeEvaluationInput {
  dx: number;
  dy: number;
  durationMs: number;
}

/**
 * Pure decision for a completed drag/fling:
 * - Returns `'next'` (swipe left) or `'previous'` (swipe right) when the
 *   horizontal distance or fling velocity passes the threshold.
 * - Returns `null` for short/slow drags or predominantly vertical movement,
 *   so the UI snaps back without changing the song.
 */
export function evaluateSwipeDirection({ dx, dy, durationMs }: SwipeEvaluationInput): SwipeDirection | null {
  const absX = Math.abs(dx);
  const absY = Math.abs(dy);
  if (absX <= absY * 1.15) return null;

  const safeMs = Math.max(16, durationMs);
  const velocity = absX / safeMs;
  const passed =
    absX >= SWIPE_DISTANCE_THRESHOLD_PX ||
    (absX >= SWIPE_FLING_MIN_DISTANCE_PX && velocity >= SWIPE_FLING_VELOCITY_PX_PER_MS);
  if (!passed) return null;

  return dx < 0 ? 'next' : 'previous';
}

/**
 * Pure controller for pointer/touch swipe-to-skip on the mini player and
 * full-screen artwork. Guarantees at most one song change per swipe and
 * ignores new swipes while the current track transition is settling.
 */
export class SwipeGestureController {
  private active = false;
  private startX = 0;
  private startY = 0;
  private startAt = 0;
  private lastX = 0;
  private lastY = 0;
  private movedHorizontally = false;

  constructor(private readonly lock: SwipeTrackLock = sharedSwipeTrackLock) {}

  begin(x: number, y: number, now: number): boolean {
    if (this.lock.isLocked(now)) {
      this.active = false;
      return false;
    }
    this.active = true;
    this.startX = x;
    this.startY = y;
    this.lastX = x;
    this.lastY = y;
    this.startAt = now;
    this.movedHorizontally = false;
    return true;
  }

  move(x: number, y: number): { offsetX: number; dragging: boolean } {
    if (!this.active) return { offsetX: 0, dragging: false };
    this.lastX = x;
    this.lastY = y;
    const dx = x - this.startX;
    const dy = y - this.startY;
    if (!this.movedHorizontally) {
      if (Math.abs(dx) < 8 && Math.abs(dy) < 8) return { offsetX: 0, dragging: false };
      if (Math.abs(dy) > Math.abs(dx)) {
        // Vertical gesture — abort horizontal tracking.
        this.active = false;
        return { offsetX: 0, dragging: false };
      }
      this.movedHorizontally = true;
    }
    // Rubber-band resistance so a fast/long fling never looks broken.
    const clamped = Math.sign(dx) * Math.min(96, Math.abs(dx) * 0.65);
    return { offsetX: clamped, dragging: true };
  }

  end(x: number, y: number, now: number): { direction: SwipeDirection | null; wasDrag: boolean } {
    if (!this.active) return { direction: null, wasDrag: false };
    this.active = false;
    const dx = x - this.startX;
    const dy = y - this.startY;
    const wasDrag = this.movedHorizontally || Math.abs(dx) >= 10;
    this.movedHorizontally = false;
    const direction = evaluateSwipeDirection({ dx, dy, durationMs: now - this.startAt });
    if (direction && this.lock.tryAcquire(now)) {
      return { direction, wasDrag: true };
    }
    return { direction: null, wasDrag };
  }

  cancel(): void {
    this.active = false;
    this.movedHorizontally = false;
  }
}

function isInteractiveControl(target: EventTarget | null, stopAt: EventTarget | null): boolean {
  let el = target instanceof Element ? target : null;
  while (el && el !== stopAt) {
    if (el.matches('input, textarea, select, [role="slider"], [data-scrubber], [contenteditable="true"]')) {
      return true;
    }
    el = el.parentElement;
  }
  return false;
}

/**
 * React hook attaching a single-song horizontal swipe gesture to a player
 * surface (mini player pill or full-screen album artwork) while keeping
 * tap-to-open and button clicks intact.
 */
export function useSwipeTrackGesture() {
  const controllerRef = useRef<SwipeGestureController | null>(null);
  if (!controllerRef.current) controllerRef.current = new SwipeGestureController(sharedSwipeTrackLock);

  const pointerIdRef = useRef<number | null>(null);
  const suppressClickUntilRef = useRef(0);
  const [dragState, setDragState] = useState<{ offsetX: number; dragging: boolean }>({
    offsetX: 0,
    dragging: false,
  });

  useEffect(() => () => controllerRef.current?.cancel(), []);

  const onPointerDown = useCallback((e: React.PointerEvent<HTMLElement>) => {
    if (e.button !== 0 && e.pointerType === 'mouse') return;
    if (!usePlayer.getState().nowPlaying) return;
    if (isInteractiveControl(e.target, e.currentTarget)) return;
    if (pointerIdRef.current !== null) return;
    if (!controllerRef.current!.begin(e.clientX, e.clientY, performance.now())) return;
    pointerIdRef.current = e.pointerId;
  }, []);

  const onPointerMove = useCallback((e: React.PointerEvent<HTMLElement>) => {
    if (pointerIdRef.current !== e.pointerId) return;
    const next = controllerRef.current!.move(e.clientX, e.clientY);
    if (next.dragging && !e.currentTarget.hasPointerCapture?.(e.pointerId)) {
      e.currentTarget.setPointerCapture?.(e.pointerId);
    }
    setDragState((prev) =>
      prev.offsetX === next.offsetX && prev.dragging === next.dragging ? prev : next,
    );
  }, []);

  const finish = useCallback((e: React.PointerEvent<HTMLElement>, cancelled: boolean) => {
    if (pointerIdRef.current !== e.pointerId) return;
    pointerIdRef.current = null;
    if (e.currentTarget.hasPointerCapture?.(e.pointerId)) {
      e.currentTarget.releasePointerCapture?.(e.pointerId);
    }
    if (cancelled) {
      controllerRef.current!.cancel();
      setDragState({ offsetX: 0, dragging: false });
      return;
    }
    const { direction, wasDrag } = controllerRef.current!.end(e.clientX, e.clientY, performance.now());
    if (wasDrag) suppressClickUntilRef.current = performance.now() + 260;
    setDragState({ offsetX: 0, dragging: false });
    if (direction === 'next') usePlayer.getState().next();
    else if (direction === 'previous') usePlayer.getState().previous();
  }, []);

  const onPointerUp = useCallback((e: React.PointerEvent<HTMLElement>) => finish(e, false), [finish]);
  const onPointerCancel = useCallback((e: React.PointerEvent<HTMLElement>) => finish(e, true), [finish]);

  const onClickCapture = useCallback((e: React.MouseEvent<HTMLElement>) => {
    if (performance.now() < suppressClickUntilRef.current) {
      e.preventDefault();
      e.stopPropagation();
    }
  }, []);

  const style: React.CSSProperties = {
    transform: dragState.offsetX !== 0 ? `translate3d(${dragState.offsetX}px, 0, 0)` : undefined,
    transition: dragState.dragging ? 'none' : 'transform 220ms cubic-bezier(0.22, 1, 0.36, 1)',
    touchAction: 'pan-y',
  };

  return {
    style,
    handlers: {
      onPointerDown,
      onPointerMove,
      onPointerUp,
      onPointerCancel,
      onClickCapture,
    },
  };
}
