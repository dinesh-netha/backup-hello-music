import { useEffect } from 'react';
import { usePlayer } from '@/state/player';
import { sharedSwipeTrackLock, SWIPE_SETTLE_MS } from './swipeTrack';

const WHEEL_THRESHOLD_PX = 55;
const TOUCH_THRESHOLD_PX = 45;
const MIN_COOLDOWN_MS = 650;
const GESTURE_GAP_MS = 320;

function shouldIgnoreTarget(target: EventTarget | null): boolean {
  let el = target instanceof Element ? target : null;
  while (el) {
    if (el.matches('input, textarea, select, [role="slider"], [contenteditable="true"]')) {
      return true;
    }
    if (el.id === 'scrollable-page' || el.hasAttribute('data-full-screen')) {
      return false;
    }
    if (el.scrollWidth > el.clientWidth + 4) {
      const overflowX = getComputedStyle(el).overflowX;
      if (overflowX === 'auto' || overflowX === 'scroll') {
        return true;
      }
    }
    el = el.parentElement;
  }
  return false;
}

/**
 * Two-finger horizontal swipe anywhere in the web/desktop player:
 * - Swipe left -> next song
 * - Swipe right -> previous song
 *
 * Strictly one song per swipe: once a swipe triggers, all remaining events
 * from that swipe (including trackpad momentum/inertia) are ignored until the
 * gesture completely stops (gap >= 320ms) and the cooldown has elapsed.
 */
export function useTwoFingerSwipe() {
  useEffect(() => {
    let accX = 0;
    let lastWheelAt = 0;
    let lastTriggerAt = 0;
    let wheelLocked = false;

    let touchTracking = false;
    let touchTriggered = false;
    let touchStartX = 0;
    let touchStartY = 0;

    const trigger = (direction: 'next' | 'previous', now: number) => {
      const player = usePlayer.getState();
      if (!player.nowPlaying) return;
      if (!sharedSwipeTrackLock.tryAcquire(now, Math.max(MIN_COOLDOWN_MS, SWIPE_SETTLE_MS))) return;
      lastTriggerAt = now;
      accX = 0;
      if (direction === 'next') player.next();
      else player.previous();
    };

    const onWheel = (event: WheelEvent) => {
      if (event.defaultPrevented || event.ctrlKey || event.metaKey || event.altKey || event.shiftKey) return;
      if (!usePlayer.getState().nowPlaying) return;

      const now = performance.now();
      const gap = now - lastWheelAt;
      lastWheelAt = now;

      if (wheelLocked) {
        accX = 0;
        if (gap >= GESTURE_GAP_MS && now - lastTriggerAt >= MIN_COOLDOWN_MS) {
          wheelLocked = false;
        } else {
          return;
        }
      }

      const absX = Math.abs(event.deltaX);
      const absY = Math.abs(event.deltaY);
      if (absX < 2 || absX <= absY * 1.15) return;
      if (shouldIgnoreTarget(event.target)) return;

      if (gap > GESTURE_GAP_MS || (accX !== 0 && Math.sign(accX) !== Math.sign(event.deltaX))) {
        accX = 0;
      }
      accX += event.deltaX;

      if (Math.abs(accX) >= WHEEL_THRESHOLD_PX) {
        wheelLocked = true;
        // Trackpad: two-finger swipe left scrolls right (deltaX > 0); swipe right scrolls left (deltaX < 0).
        trigger(accX > 0 ? 'next' : 'previous', now);
      }
    };

    const onTouchStart = (event: TouchEvent) => {
      if (touchTriggered || event.touches.length !== 2 || !usePlayer.getState().nowPlaying) {
        touchTracking = false;
        return;
      }
      if (shouldIgnoreTarget(event.target)) {
        touchTracking = false;
        return;
      }
      const t0 = event.touches[0]!;
      const t1 = event.touches[1]!;
      touchStartX = (t0.clientX + t1.clientX) * 0.5;
      touchStartY = (t0.clientY + t1.clientY) * 0.5;
      touchTracking = true;
    };

    const onTouchMove = (event: TouchEvent) => {
      if (!touchTracking || touchTriggered || event.touches.length !== 2) return;
      const now = performance.now();
      if (now - lastTriggerAt < MIN_COOLDOWN_MS) return;

      const t0 = event.touches[0]!;
      const t1 = event.touches[1]!;
      const dx = (t0.clientX + t1.clientX) * 0.5 - touchStartX;
      const dy = (t0.clientY + t1.clientY) * 0.5 - touchStartY;

      if (Math.abs(dx) >= TOUCH_THRESHOLD_PX && Math.abs(dx) > Math.abs(dy) * 1.25) {
        touchTriggered = true;
        touchTracking = false;
        // Touch: swipe left (dx < 0) -> next song; swipe right (dx > 0) -> previous song.
        trigger(dx < 0 ? 'next' : 'previous', now);
      }
    };

    const onTouchEnd = (event: TouchEvent) => {
      touchTracking = false;
      if (event.touches.length === 0) {
        touchTriggered = false;
      }
    };

    window.addEventListener('wheel', onWheel, { passive: true });
    window.addEventListener('touchstart', onTouchStart, { passive: true });
    window.addEventListener('touchmove', onTouchMove, { passive: true });
    window.addEventListener('touchend', onTouchEnd, { passive: true });
    window.addEventListener('touchcancel', onTouchEnd, { passive: true });

    return () => {
      window.removeEventListener('wheel', onWheel);
      window.removeEventListener('touchstart', onTouchStart);
      window.removeEventListener('touchmove', onTouchMove);
      window.removeEventListener('touchend', onTouchEnd);
      window.removeEventListener('touchcancel', onTouchEnd);
    };
  }, []);
}
