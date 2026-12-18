import type { Rgb } from './albumPalette';

export interface Oklab {
  L: number;
  a: number;
  b: number;
}

export interface Oklch {
  L: number;
  C: number;
  h: number; // radians
}

export type ArtworkCategory = 'monochrome' | 'bright' | 'dark' | 'pastel' | 'vivid' | 'balanced';

export interface PerceptualArtworkProfile {
  category: ArtworkCategory;
  monochrome: boolean;
  /** Up to 6 perceptually distinct gamut-mapped sRGB colors for mesh/ambient enhancement. */
  colors: Rgb[];
  dominant: Rgb;
  secondary: Rgb;
  complementary: Rgb;
  vibrant: Rgb;
  highlight: Rgb;
  shadow: Rgb;
  /** Adaptive chroma boost factor (higher for muted/pastel, gentle for vivid, 0 for monochrome). */
  recommendedChromaBoost: number;
  /** Adaptive lightness target shift keeping white foreground text >= 4.5:1 contrast. */
  recommendedBrightness: number;
  meanLightness: number;
  meanChroma: number;
}

export function supportsDisplayP3(): boolean {
  if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') return false;
  return window.matchMedia('(color-gamut: p3)').matches;
}

export function srgbChannelToLinear(c: number): number {
  return c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
}

export function linearChannelToSrgb(c: number): number {
  const clamped = Math.max(0, Math.min(1, c));
  return clamped <= 0.0031308 ? 12.92 * clamped : 1.055 * clamped ** (1 / 2.4) - 0.055;
}

/** Convert 0..255 sRGB to Björn Ottosson OKLab. */
export function srgbToOklab([r8, g8, b8]: Rgb): Oklab {
  const r = srgbChannelToLinear(r8 / 255);
  const g = srgbChannelToLinear(g8 / 255);
  const b = srgbChannelToLinear(b8 / 255);

  const l = 0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b;
  const m = 0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b;
  const s = 0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b;

  const l_ = Math.cbrt(Math.max(0, l));
  const m_ = Math.cbrt(Math.max(0, m));
  const s_ = Math.cbrt(Math.max(0, s));

  return {
    L: 0.2104542553 * l_ + 0.793617785 * m_ - 0.0040720468 * s_,
    a: 1.9779984951 * l_ - 2.428592205 * m_ + 0.4505937099 * s_,
    b: 0.0259040371 * l_ + 0.7827717662 * m_ - 0.808675766 * s_,
  };
}

function oklabToLinearRgb({ L, a, b }: Oklab): [number, number, number] {
  const l_ = L + 0.3963377774 * a + 0.2158037573 * b;
  const m_ = L - 0.1055613458 * a - 0.0638541728 * b;
  const s_ = L - 0.0894841775 * a - 1.291485548 * b;

  const l = l_ * l_ * l_;
  const m = m_ * m_ * m_;
  const s = s_ * s_ * s_;

  return [
    +4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
    -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
    -0.0041960863 * l - 0.7034186147 * m + 1.707614701 * s,
  ];
}

function isInLinearSrgbGamut([r, g, b]: [number, number, number]): boolean {
  return r >= -0.0005 && r <= 1.0005 && g >= -0.0005 && g <= 1.0005 && b >= -0.0005 && b <= 1.0005;
}

export function oklabToOklch({ L, a, b }: Oklab): Oklch {
  return { L, C: Math.hypot(a, b), h: Math.atan2(b, a) };
}

export function oklchToOklab({ L, C, h }: Oklch): Oklab {
  return { L, a: C * Math.cos(h), b: C * Math.sin(h) };
}

/**
 * Perceptual gamut mapping from OKLCH into sRGB by binary-searching chroma
 * while preserving lightness L and hue h (prevents ugly RGB channel clipping).
 */
export function gamutMapOklchToSrgb(input: Oklch): Rgb {
  const L = Math.max(0, Math.min(1, input.L));
  const C = Math.max(0, input.C);
  const h = input.h;

  const direct = oklabToLinearRgb(oklchToOklab({ L, C, h }));
  if (isInLinearSrgbGamut(direct)) {
    return [
      Math.round(linearChannelToSrgb(direct[0]) * 255),
      Math.round(linearChannelToSrgb(direct[1]) * 255),
      Math.round(linearChannelToSrgb(direct[2]) * 255),
    ];
  }

  let lo = 0;
  let hi = C;
  for (let i = 0; i < 12; i++) {
    const mid = (lo + hi) * 0.5;
    const lin = oklabToLinearRgb(oklchToOklab({ L, C: mid, h }));
    if (isInLinearSrgbGamut(lin)) lo = mid;
    else hi = mid;
  }
  const mapped = oklabToLinearRgb(oklchToOklab({ L, C: lo, h }));
  return [
    Math.round(linearChannelToSrgb(mapped[0]) * 255),
    Math.round(linearChannelToSrgb(mapped[1]) * 255),
    Math.round(linearChannelToSrgb(mapped[2]) * 255),
  ];
}

export function oklabToSrgb(lab: Oklab): Rgb {
  return gamutMapOklchToSrgb(oklabToOklch(lab));
}

/** Perceptually smooth interpolation between two sRGB colors in OKLab space. */
export function interpolateOklabRgb(from: Rgb, to: Rgb, t: number): Rgb {
  const k = Math.max(0, Math.min(1, t));
  const a = srgbToOklab(from);
  const b = srgbToOklab(to);
  return oklabToSrgb({
    L: a.L + (b.L - a.L) * k,
    a: a.a + (b.a - a.a) * k,
    b: a.b + (b.b - a.b) * k,
  });
}

/** WCAG 2.1 relative luminance for contrast verification against white foreground text. */
export function relativeLuminance([r8, g8, b8]: Rgb): number {
  const r = srgbChannelToLinear(r8 / 255);
  const g = srgbChannelToLinear(g8 / 255);
  const b = srgbChannelToLinear(b8 / 255);
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}

export function contrastWithWhite(bg: Rgb): number {
  return 1.05 / (relativeLuminance(bg) + 0.05);
}

/**
 * Adaptive perceptual chroma enhancement:
 * - Monochrome colors remain achromatic (no invented hues).
 * - Muted/pastel colors receive a gentle stronger lift than already-vivid colors.
 * - Softly compresses extreme lightness to preserve highlights & shadows while keeping white text readable.
 */
export function enhanceColorPerceptually(
  color: Rgb,
  options: { monochrome?: boolean; chromaMultiplier?: number; targetMinL?: number; targetMaxL?: number } = {},
): Rgb {
  const { monochrome = false, chromaMultiplier = 1.45, targetMinL = 0.24, targetMaxL = 0.68 } = options;
  const lch = oklabToOklch(srgbToOklab(color));

  if (monochrome || lch.C < 0.015) {
    const L = targetMinL + (targetMaxL - targetMinL) * Math.max(0, Math.min(1, lch.L));
    return gamutMapOklchToSrgb({ L, C: 0, h: 0 });
  }

  // Adaptive boost: muted colors (low C) get fuller boost; vivid colors taper smoothly to avoid neon clipping.
  const saturationRatio = Math.min(1, lch.C / 0.22);
  const adaptiveBoost = 1 + (chromaMultiplier - 1) * (1 - 0.55 * saturationRatio);
  const boostedC = Math.min(0.28, lch.C * adaptiveBoost);

  // Soft lightness compression into target readability range
  const compressedL = targetMinL + (targetMaxL - targetMinL) * (lch.L * 0.85 + 0.08);
  return gamutMapOklchToSrgb({ L: compressedL, C: boostedC, h: lch.h });
}

interface ColorCluster {
  sumL: number;
  sumA: number;
  sumB: number;
  count: number;
  maxC: number;
}

/**
 * Extract 6–8 perceptually distinct colors directly from RGBA pixel data in OKLab/OKLCH,
 * classify artwork mood, and compute adaptive enhancement parameters.
 */
export function analyzeArtworkPixelsOklch(pixels: Uint8ClampedArray, width: number, height: number): PerceptualArtworkProfile {
  const buckets = new Map<string, ColorCluster>();
  let totalPixels = 0;
  let sumL = 0;
  let sumC = 0;
  let chromaticPixels = 0;

  const step = Math.max(1, Math.floor((width * height) / 2048));
  for (let i = 0; i < pixels.length; i += 4 * step) {
    const alpha = pixels[i + 3] ?? 255;
    if (alpha < 128) continue;
    const lab = srgbToOklab([pixels[i] ?? 0, pixels[i + 1] ?? 0, pixels[i + 2] ?? 0]);
    const C = Math.hypot(lab.a, lab.b);
    totalPixels++;
    sumL += lab.L;
    sumC += C;
    if (C > 0.032) chromaticPixels++;

    // Quantize in OKLab space for fast perceptual clustering
    const qL = Math.round(lab.L * 6);
    const qA = Math.round((lab.a + 0.4) * 14);
    const qB = Math.round((lab.b + 0.4) * 14);
    const key = `${qL}:${qA}:${qB}`;
    const existing = buckets.get(key);
    if (existing) {
      existing.sumL += lab.L;
      existing.sumA += lab.a;
      existing.sumB += lab.b;
      existing.count++;
      if (C > existing.maxC) existing.maxC = C;
    } else {
      buckets.set(key, { sumL: lab.L, sumA: lab.a, sumB: lab.b, count: 1, maxC: C });
    }
  }

  if (totalPixels === 0) {
    const fallback: Rgb = [32, 34, 44];
    return {
      category: 'monochrome',
      monochrome: true,
      colors: [fallback, [48, 50, 62], [20, 22, 28], [68, 70, 84], [88, 90, 102], [14, 15, 20]],
      dominant: fallback,
      secondary: [48, 50, 62],
      complementary: [68, 70, 84],
      vibrant: [88, 90, 102],
      highlight: [110, 112, 124],
      shadow: [14, 15, 20],
      recommendedChromaBoost: 0,
      recommendedBrightness: 0.56,
      meanLightness: 0.2,
      meanChroma: 0,
    };
  }

  const meanLightness = sumL / totalPixels;
  const meanChroma = sumC / totalPixels;
  const chromaticRatio = chromaticPixels / totalPixels;
  const monochrome = chromaticRatio < 0.06 || meanChroma < 0.018;

  let category: ArtworkCategory = 'balanced';
  if (monochrome) category = 'monochrome';
  else if (meanChroma > 0.13) category = 'vivid';
  else if (meanLightness > 0.72 && meanChroma < 0.09) category = 'pastel';
  else if (meanLightness > 0.72) category = 'bright';
  else if (meanLightness < 0.28) category = 'dark';

  const centroids = [...buckets.values()]
    .map((c) => {
      const lab: Oklab = { L: c.sumL / c.count, a: c.sumA / c.count, b: c.sumB / c.count };
      const lch = oklabToOklch(lab);
      // Reject/strongly penalize light, pale, washed-out, or near-white clusters; prioritize vivid bright chroma
      const isPaleLight = lch.L > 0.72 && lch.C < 0.14;
      const lightPenalty = lch.L > 0.68 ? Math.max(0.05, 1 - (lch.L - 0.68) * 3.2) : 1;
      const darkPenalty = lch.L < 0.16 ? 0.35 : 1;
      const chromaPriority = monochrome ? 1 : (0.15 + Math.pow(lch.C * 6.5, 2.2));
      const weight = c.count * chromaPriority * (isPaleLight ? 0.04 : lightPenalty) * darkPenalty;
      return { lab, lch, count: c.count, weight };
    })
    .sort((a, b) => b.weight - a.weight);

  // Filter out pale/light clusters when vivid chromatic clusters exist
  const vividCandidates = monochrome
    ? centroids.filter((c) => c.lab.L <= 0.62)
    : centroids.filter((c) => c.lch.C >= 0.055 && c.lab.L <= 0.74);
  const pool = vividCandidates.length >= 2 ? vividCandidates : centroids;

  // Select up to 6 perceptually distinct bright/vivid colors (minimum OKLab distance >= 0.08)
  const selected: typeof centroids = [];
  for (const c of pool) {
    if (selected.length >= 6) break;
    const distinct = selected.every(
      (s) => Math.hypot(s.lab.L - c.lab.L, s.lab.a - c.lab.a, s.lab.b - c.lab.b) >= 0.08,
    );
    if (distinct) selected.push(c);
  }
  while (selected.length < 6 && pool.length > 0) {
    selected.push(pool[selected.length % pool.length]!);
  }

  const chromaMult =
    category === 'monochrome'
      ? 0
      : category === 'vivid'
        ? 1.25
        : category === 'pastel'
          ? 1.65
          : category === 'dark'
            ? 1.55
            : 1.5;

  const recommendedBrightness =
    category === 'bright' ? 0.46 : category === 'pastel' ? 0.48 : category === 'dark' ? 0.60 : 0.56;

  // Keep extracted colors bright & richly saturated (L in 0.28..0.58), never light/pale/washed-out
  const rawColors = selected.map((s) =>
    enhanceColorPerceptually(oklabToSrgb(s.lab), {
      monochrome,
      chromaMultiplier: chromaMult,
      targetMinL: 0.28,
      targetMaxL: 0.58,
    }),
  );

  const dominant = rawColors[0]!;
  const secondary = rawColors[1] ?? dominant;
  const domLch = oklabToOklch(srgbToOklab(dominant));
  const complementary = monochrome
    ? gamutMapOklchToSrgb({ L: Math.min(0.62, domLch.L + 0.16), C: 0, h: 0 })
    : gamutMapOklchToSrgb({ L: Math.max(0.32, Math.min(0.62, domLch.L)), C: Math.min(0.18, domLch.C * 0.9), h: domLch.h + Math.PI });

  const sortedByChroma = [...selected].sort((a, b) => b.lch.C - a.lch.C);
  const vibrant = enhanceColorPerceptually(oklabToSrgb(sortedByChroma[0]!.lab), {
    monochrome,
    chromaMultiplier: Math.max(1.2, chromaMult),
    targetMinL: 0.34,
    targetMaxL: 0.7,
  });

  const sortedByL = [...selected].sort((a, b) => b.lab.L - a.lab.L);
  const highlight = enhanceColorPerceptually(oklabToSrgb(sortedByL[0]!.lab), {
    monochrome,
    chromaMultiplier: chromaMult * 0.9,
    targetMinL: 0.45,
    targetMaxL: 0.72,
  });
  const shadow = enhanceColorPerceptually(oklabToSrgb(sortedByL[sortedByL.length - 1]!.lab), {
    monochrome,
    chromaMultiplier: chromaMult * 0.85,
    targetMinL: 0.14,
    targetMaxL: 0.3,
  });

  return {
    category,
    monochrome,
    colors: rawColors,
    dominant,
    secondary,
    complementary,
    vibrant,
    highlight,
    shadow,
    recommendedChromaBoost: chromaMult,
    recommendedBrightness,
    meanLightness,
    meanChroma,
  };
}

export function interpolatePerceptualColors(from: readonly Rgb[], to: readonly Rgb[], t: number): Rgb[] {
  const len = Math.max(from.length, to.length);
  const out: Rgb[] = [];
  for (let i = 0; i < len; i++) {
    const a = from[i] ?? from[0] ?? [24, 26, 36];
    const b = to[i] ?? to[0] ?? [24, 26, 36];
    out.push(interpolateOklabRgb(a, b, t));
  }
  return out;
}
