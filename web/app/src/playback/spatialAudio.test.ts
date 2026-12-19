import { describe, expect, it, vi } from 'vitest';
import {
  readStoredSpatialSetting,
  resolveSpatialMode,
  SPATIAL_STORAGE_KEY,
  spatialModeLabel,
  writeStoredSpatialSetting,
} from './spatialAudio';

describe('spatialAudio', () => {
  it('resolves Off, Auto, 7.1 Surround, and Headphones based on maxChannelCount', () => {
    expect(resolveSpatialMode('off', 2)).toBe('off');
    expect(resolveSpatialMode('off', 8)).toBe('off');

    expect(resolveSpatialMode('auto', 2)).toBe('headphones');
    expect(resolveSpatialMode('auto', 6)).toBe('headphones');
    expect(resolveSpatialMode('auto', 8)).toBe('surround71');

    expect(resolveSpatialMode('surround71', 8)).toBe('surround71');
    expect(resolveSpatialMode('surround71', 2)).toBe('headphones');

    expect(resolveSpatialMode('headphones', 8)).toBe('headphones');
  });

  it('formats labels without Dolby or Atmos', () => {
    for (const mode of ['off', 'surround71', 'headphones'] as const) {
      const label = spatialModeLabel(mode);
      expect(label.toLowerCase()).not.toContain('dolby');
      expect(label.toLowerCase()).not.toContain('atmos');
    }
    expect(spatialModeLabel('surround71')).toBe('7.1 Surround');
    expect(spatialModeLabel('headphones')).toBe('Spatial (Headphones)');
  });

  it('defaults to off and persists selection in localStorage', () => {
    const store = new Map<string, string>();
    vi.stubGlobal('localStorage', {
      getItem: (k: string) => store.get(k) ?? null,
      setItem: (k: string, v: string) => store.set(k, v),
    });

    expect(readStoredSpatialSetting()).toBe('off');
    writeStoredSpatialSetting('auto');
    expect(store.get(SPATIAL_STORAGE_KEY)).toBe('auto');
    expect(readStoredSpatialSetting()).toBe('auto');

    vi.unstubAllGlobals();
  });
});
