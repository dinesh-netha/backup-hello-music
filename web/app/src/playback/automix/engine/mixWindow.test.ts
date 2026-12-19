import { describe, expect, it } from 'vitest';
import {
  computeMixWindow,
  FALLBACK_CROSSFADE_SEC,
  LYRIC_BUFFER_SEC,
  MIN_AUTOMIX_DURATION_SEC,
} from './mixWindow';

describe('computeMixWindow', () => {
  it('returns null when the real playing audio duration is unknown or invalid', () => {
    expect(computeMixWindow({ actualDurationSec: 0, desiredBlendSec: 8 })).toBeNull();
    expect(computeMixWindow({ actualDurationSec: Number.NaN, desiredBlendSec: 8 })).toBeNull();
    expect(computeMixWindow({ actualDurationSec: Number.POSITIVE_INFINITY, desiredBlendSec: 8 })).toBeNull();
  });

  it('rejects automix when analysis/metadata duration mismatches the real playing duration', () => {
    // e.g. metadata said 163s, actual audio stream is 216s (or vice versa)
    const result = computeMixWindow({
      actualDurationSec: 216,
      analysisDurationSec: 150,
      outroStartSec: 140,
      desiredBlendSec: 12,
    });
    expect(result).toBeNull();
  });

  it('never starts mixing before the last synced lyric line + buffer, even if outroStartSec is mid-song', () => {
    // Simulates "Co2" (~163s): quiet acoustic second half caused energy outroStartSec at 90s,
    // while synced lyrics continue until 148s.
    const result = computeMixWindow({
      actualDurationSec: 163,
      analysisDurationSec: 163,
      outroStartSec: 90,
      lastLyricEndSec: 148,
      desiredBlendSec: 16,
    });
    expect(result).not.toBeNull();
    expect(result!.startSec).toBeGreaterThanOrEqual(148 + LYRIC_BUFFER_SEC);
    expect(result!.endSec).toBeLessThanOrEqual(163);
  });

  it('returns null when synced lyrics continue right up to the end of the song', () => {
    const result = computeMixWindow({
      actualDurationSec: 180,
      analysisDurationSec: 180,
      outroStartSec: 170,
      lastLyricEndSec: 177.5,
      desiredBlendSec: 8,
    });
    expect(result).toBeNull();
  });

  it('clamps a song without lyrics to the real outro near the end of the track', () => {
    // Even if energy analysis guessed 105s on a 200s song, mix must stay in the real outro (>= 170s).
    const result = computeMixWindow({
      actualDurationSec: 200,
      analysisDurationSec: 200,
      outroStartSec: 105,
      lastLyricEndSec: null,
      desiredBlendSec: FALLBACK_CROSSFADE_SEC,
    });
    expect(result).not.toBeNull();
    expect(result!.startSec).toBeGreaterThanOrEqual(170);
    expect(result!.durationSec).toBeGreaterThanOrEqual(2);
    expect(result!.endSec).toBeLessThanOrEqual(200);
  });

  it('returns null for short songs so they play to the end normally', () => {
    const result = computeMixWindow({
      actualDurationSec: MIN_AUTOMIX_DURATION_SEC - 5,
      analysisDurationSec: MIN_AUTOMIX_DURATION_SEC - 5,
      outroStartSec: 18,
      desiredBlendSec: 8,
    });
    expect(result).toBeNull();
  });
});
