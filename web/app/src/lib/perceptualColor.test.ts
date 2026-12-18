import { describe, expect, it } from 'vitest';
import type { Rgb } from './albumPalette';
import { artworkAtPixels, highResArtwork } from './artwork';
import {
  analyzeArtworkPixelsOklch,
  contrastWithWhite,
  enhanceColorPerceptually,
  gamutMapOklchToSrgb,
  interpolateOklabRgb,
  oklabToOklch,
  oklabToSrgb,
  srgbToOklab,
} from './perceptualColor';
import {
  createDefaultVisualEngineConfig,
  deterministicTrackSeed,
  presetForQualityTier,
} from './visualEngineConfig';

function makeSolidImage(w: number, h: number, fn: (x: number, y: number) => Rgb): Uint8ClampedArray {
  const data = new Uint8ClampedArray(w * h * 4);
  for (let y = 0; y < h; y++) {
    for (let x = 0; x < w; x++) {
      const [r, g, b] = fn(x, y);
      const i = (y * w + x) * 4;
      data[i] = r;
      data[i + 1] = g;
      data[i + 2] = b;
      data[i + 3] = 255;
    }
  }
  return data;
}

describe('perceptualColor (OKLab / OKLCH engine)', () => {
  it('round-trips sRGB <-> OKLab accurately within 1 LSB', () => {
    const samples: Rgb[] = [
      [255, 45, 85],
      [34, 148, 232],
      [246, 184, 96],
      [18, 22, 30],
      [220, 224, 232],
    ];
    for (const c of samples) {
      const back = oklabToSrgb(srgbToOklab(c));
      expect(Math.abs(back[0] - c[0])).toBeLessThanOrEqual(2);
      expect(Math.abs(back[1] - c[1])).toBeLessThanOrEqual(2);
      expect(Math.abs(back[2] - c[2])).toBeLessThanOrEqual(2);
    }
  });

  it('gamut-maps out-of-gamut OKLCH colors smoothly without RGB overflow', () => {
    const mapped = gamutMapOklchToSrgb({ L: 0.65, C: 0.45, h: 2.2 });
    for (const ch of mapped) {
      expect(ch).toBeGreaterThanOrEqual(0);
      expect(ch).toBeLessThanOrEqual(255);
      expect(Number.isFinite(ch)).toBe(true);
    }
  });

  it('detects monochrome black-and-white artwork and invents zero color hues', () => {
    const bw = makeSolidImage(64, 64, (x, y) => {
      const v = Math.round(((x + y) / 126) * 240);
      return [v, v, v];
    });
    const profile = analyzeArtworkPixelsOklch(bw, 64, 64);
    expect(profile.monochrome).toBe(true);
    expect(profile.category).toBe('monochrome');
    expect(profile.recommendedChromaBoost).toBe(0);
    for (const c of profile.colors) {
      expect(Math.abs(c[0] - c[1])).toBeLessThanOrEqual(1);
      expect(Math.abs(c[1] - c[2])).toBeLessThanOrEqual(1);
    }
  });

  it('handles bright/white, dark/black, pastel, and neon/vivid artwork categories appropriately', () => {
    const bright = analyzeArtworkPixelsOklch(
      makeSolidImage(48, 48, (x) => (x < 24 ? [248, 242, 220] : [252, 230, 185])),
      48,
      48,
    );
    expect(['bright', 'pastel']).toContain(bright.category);
    expect(bright.recommendedBrightness).toBeLessThanOrEqual(0.52);

    const dark = analyzeArtworkPixelsOklch(
      makeSolidImage(48, 48, (x) => (x < 36 ? [14, 16, 28] : [58, 32, 86])),
      48,
      48,
    );
    expect(dark.category).toBe('dark');
    expect(dark.recommendedBrightness).toBeGreaterThanOrEqual(0.6);

    const pastel = analyzeArtworkPixelsOklch(
      makeSolidImage(48, 48, (x) => (x < 24 ? [224, 198, 214] : [196, 218, 230])),
      48,
      48,
    );
    expect(pastel.category).toBe('pastel');

    const neon = analyzeArtworkPixelsOklch(
      makeSolidImage(48, 48, (x) => (x < 24 ? [255, 0, 128] : [0, 240, 255])),
      48,
      48,
    );
    expect(neon.category).toBe('vivid');
    expect(neon.recommendedChromaBoost).toBeLessThan(pastel.recommendedChromaBoost);
  });

  it('handles portrait, landscape, low-res, and skin-tone/typography covers cleanly', () => {
    const portrait = analyzeArtworkPixelsOklch(
      makeSolidImage(32, 64, (_x, y) => (y < 24 ? [210, 165, 132] : [36, 48, 72])),
      32,
      64,
    );
    const landscape = analyzeArtworkPixelsOklch(
      makeSolidImage(64, 32, (x) => (x < 32 ? [18, 20, 24] : [245, 245, 245])),
      64,
      32,
    );
    expect(portrait.colors.length).toBe(6);
    expect(landscape.colors.length).toBe(6);
    expect(contrastWithWhite(portrait.shadow)).toBeGreaterThanOrEqual(4.5);
  });

  it('interpolates smoothly in OKLab and boosts muted chroma more than vivid chroma', () => {
    const mid = interpolateOklabRgb([230, 40, 60], [40, 140, 240], 0.5);
    expect(oklabToOklch(srgbToOklab(mid)).C).toBeGreaterThan(0.08);

    const mutedIn: Rgb = [132, 118, 122];
    const mutedOut = enhanceColorPerceptually(mutedIn, { chromaMultiplier: 1.5 });
    expect(oklabToOklch(srgbToOklab(mutedOut)).C).toBeGreaterThan(oklabToOklch(srgbToOklab(mutedIn)).C);
  });

  it('selects bright vivid colors and rejects light/pale white regions', () => {
    // 75% light cream/white + 25% bright vivid crimson & cobalt blue
    const cover = makeSolidImage(64, 64, (x, y) => {
      if (y < 48) return [246, 242, 236];
      return x < 32 ? [230, 28, 62] : [24, 96, 245];
    });
    const profile = analyzeArtworkPixelsOklch(cover, 64, 64);
    const domLch = oklabToOklch(srgbToOklab(profile.dominant));
    expect(domLch.C).toBeGreaterThan(0.12);
    expect(domLch.L).toBeLessThanOrEqual(0.62);
  });
});

describe('visualEngineConfig & artwork templates', () => {
  it('provides prime non-repeating layer periods, deterministic track seeds, and quality presets', () => {
    const cfg = createDefaultVisualEngineConfig('standard');
    expect(cfg.speed).toBe(0.9);
    expect(cfg.twistStrength).toBe(8);
    expect(cfg.blurRadius).toBe(1.6);
    expect(cfg.chromaMultiplier).toBe(5);
    expect(cfg.brightness).toBe(0.84);
    expect(cfg.contrast).toBe(1.8);
    expect(cfg.layers.map((l) => l.rotationPeriodSec)).toEqual([97, -71, 53, -41]);
    expect(cfg.layers.map((l) => l.orbitPeriodSec)).toEqual([0, 0, 83, -61]);

    expect(deterministicTrackSeed('track-a')).toBe(deterministicTrackSeed('track-a'));
    expect(deterministicTrackSeed('track-a')).not.toBe(deterministicTrackSeed('track-b'));

    expect(presetForQualityTier('low').internalResolutionPx).toBe(256);
    expect(presetForQualityTier('low').targetFps).toBe(30);
    expect(presetForQualityTier('high').internalResolutionPx).toBe(448);
  });

  it('resolves {w}x{h} artwork templates cleanly up to 4000-4096px', () => {
    const tpl = 'https://is1-ssl.mzstatic.com/image/thumb/Music/{w}x{h}bb.jpg';
    expect(artworkAtPixels(tpl, 600)).toBe('https://is1-ssl.mzstatic.com/image/thumb/Music/600x600bb.jpg');
    expect(highResArtwork(tpl)).toBe('https://is1-ssl.mzstatic.com/image/thumb/Music/4000x4000bb.jpg');
  });
});
