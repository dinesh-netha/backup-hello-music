import { useSyncExternalStore } from 'react';

export type GpuQualityTier = 'low' | 'standard' | 'high';
export type DebugRenderPass = 'final' | 'layers' | 'warp' | 'blur';

export interface ArtworkLayerConfig {
  /** Side length as a fraction of the longer viewport dimension. */
  size: number;
  /** Base horizontal anchor (0..1). */
  x: number;
  /** Base vertical anchor (0..1). */
  y: number;
  /** Full rotation period in seconds (positive = CCW, negative = CW). */
  rotationPeriodSec: number;
  /** Circular orbit radius as a fraction of the longer viewport dimension. */
  orbitRadius: number;
  /** Full orbit period in seconds (0 = stationary center). */
  orbitPeriodSec: number;
  /** Base angular phase offset in radians. */
  phaseOffset: number;
}

export interface VisualEngineConfig {
  /** Global motion speed multiplier (0 freezes motion, 0.8 = smooth cinematic drift). */
  speed: number;
  /** Swirl distortion strength in radians across drifting twist centers. */
  twistStrength: number;
  /** Organic fBM domain-warp amplitude (0..0.4). */
  warpAmplitude: number;
  /** Complementary OKLCH mesh gradient influence (0..0.5, artwork remains primary). */
  meshStrength: number;
  /** Dual Kawase blur radius multiplier. */
  blurRadius: number;
  /** Number of Dual Kawase down/up pyramid levels (3..6). */
  blurLevels: number;
  /** OKLCH perceptual chroma multiplier (1.0..2.0, target 1.2..1.8). */
  chromaMultiplier: number;
  /** Post-blur brightness scaling keeping white lyrics/controls legible. */
  brightness: number;
  /** Post-blur tonal contrast shaping. */
  contrast: number;
  /** Soft OKLCH lightness floor & ceiling for adaptive readability. */
  lightnessMin: number;
  lightnessMax: number;
  /** Final-stage dithering noise strength (0..2, 1 = 1/255 LSB). */
  ditherStrength: number;
  /** Background artwork/palette crossfade duration in milliseconds. */
  backgroundCrossfadeMs: number;
  /** Foreground high-res artwork crossfade duration in milliseconds. */
  artworkCrossfadeMs: number;
  /** Max legitimate source artwork request size for fullscreen (px per side). */
  maxFullscreenArtworkPx: number;
  /** Internal GPU offscreen resolution along the longer viewport edge (256..512px). */
  internalResolutionPx: number;
  /** Target frame rate cap (30 power-save, 60 standard, 90/120 high-refresh). */
  targetFps: number;
  /** Adaptive GPU quality tier. */
  qualityTier: GpuQualityTier;
  /** Subtle audio-energy modulation intensity when real audio metrics exist (0..1). */
  audioReactivity: number;
  /** Whether to respect prefers-reduced-motion automatically. */
  respectReducedMotion: boolean;
  /** Artwork card presentation settings. */
  artworkCard: {
    cornerRadiusPx: number;
    innerHighlightOpacity: number;
    playingScale: number;
    pausedScale: number;
  };
  /** Four independently animated artwork layers with prime periods to prevent loops. */
  layers: readonly ArtworkLayerConfig[];
  /** Dev-only pass inspector (always 'final' in production). */
  debugPass: DebugRenderPass;
}

export interface VisualEngineTelemetry {
  backend: 'webgl2' | 'css-fallback';
  shaderStatus: 'ready' | 'compiling' | 'fallback' | 'error';
  shaderError: string | null;
  fps: number;
  frameTimeMs: number;
  internalWidth: number;
  internalHeight: number;
  estimatedGpuMemoryKb: number;
  requestedArtworkPx: number;
  receivedArtworkWidth: number;
  receivedArtworkHeight: number;
  artworkStatus: 'native' | 'preview' | 'upscaled' | 'idle';
  artworkCategory: string;
  colorSpace: 'display-p3' | 'srgb';
}

export function detectHardwareQualityTier(): GpuQualityTier {
  if (typeof window === 'undefined' || typeof navigator === 'undefined') return 'standard';
  const cores = navigator.hardwareConcurrency || 4;
  const mem = (navigator as Navigator & { deviceMemory?: number }).deviceMemory ?? 4;
  const coarse = typeof window.matchMedia === 'function' && window.matchMedia('(pointer: coarse)').matches;
  const saveData = (navigator as Navigator & { connection?: { saveData?: boolean } }).connection?.saveData === true;
  if (saveData || cores <= 2 || mem <= 2) return 'low';
  if (!coarse && cores >= 8 && mem >= 8) return 'high';
  return 'standard';
}

export function presetForQualityTier(tier: GpuQualityTier): Pick<
  VisualEngineConfig,
  'qualityTier' | 'internalResolutionPx' | 'blurLevels' | 'targetFps'
> {
  switch (tier) {
    case 'low':
      return { qualityTier: 'low', internalResolutionPx: 256, blurLevels: 3, targetFps: 30 };
    case 'high':
      return { qualityTier: 'high', internalResolutionPx: 448, blurLevels: 5, targetFps: 60 };
    case 'standard':
    default:
      return { qualityTier: 'standard', internalResolutionPx: 320, blurLevels: 5, targetFps: 60 };
  }
}

export function createDefaultVisualEngineConfig(tier: GpuQualityTier = detectHardwareQualityTier()): VisualEngineConfig {
  const preset = presetForQualityTier(tier);
  return {
    speed: 0.9,
    twistStrength: 8,
    warpAmplitude: 0.05,
    meshStrength: 0.26,
    blurRadius: 1.6,
    chromaMultiplier: 5,
    brightness: 0.84,
    contrast: 1.8,
    lightnessMin: 0.25,
    lightnessMax: 0.7,
    ditherStrength: 1.0,
    backgroundCrossfadeMs: 1200,
    artworkCrossfadeMs: 250,
    maxFullscreenArtworkPx: 4000,
    audioReactivity: 0.25,
    respectReducedMotion: true,
    artworkCard: {
      cornerRadiusPx: 14,
      innerHighlightOpacity: 0.08,
      playingScale: 1.0,
      pausedScale: 1.0,
    },
    layers: [
      { size: 1.25, x: 0.5, y: 0.5, rotationPeriodSec: 97, orbitRadius: 0, orbitPeriodSec: 0, phaseOffset: 0.0 },
      { size: 0.8, x: 0.3, y: 0.36, rotationPeriodSec: -71, orbitRadius: 0, orbitPeriodSec: 0, phaseOffset: 2.1 },
      { size: 0.5, x: 0.6, y: 0.58, rotationPeriodSec: 53, orbitRadius: 0.22, orbitPeriodSec: 83, phaseOffset: 4.0 },
      { size: 0.25, x: 0.52, y: 0.46, rotationPeriodSec: -41, orbitRadius: 0.3, orbitPeriodSec: -61, phaseOffset: 1.2 },
    ],
    debugPass: 'final',
    ...preset,
  };
}

let currentConfig: VisualEngineConfig = createDefaultVisualEngineConfig();
const configListeners = new Set<() => void>();

export function getVisualEngineConfig(): VisualEngineConfig {
  return currentConfig;
}

export function updateVisualEngineConfig(patch: Partial<VisualEngineConfig>): void {
  const next = patch.qualityTier && patch.qualityTier !== currentConfig.qualityTier
    ? { ...currentConfig, ...presetForQualityTier(patch.qualityTier), ...patch }
    : { ...currentConfig, ...patch };
  currentConfig = next;
  configListeners.forEach((fn) => fn());
}

export function resetVisualEngineConfig(): void {
  currentConfig = createDefaultVisualEngineConfig();
  configListeners.forEach((fn) => fn());
}

export function subscribeVisualEngineConfig(listener: () => void): () => void {
  configListeners.add(listener);
  return () => {
    configListeners.delete(listener);
  };
}

export function useVisualEngineConfig(): VisualEngineConfig {
  return useSyncExternalStore(subscribeVisualEngineConfig, getVisualEngineConfig, getVisualEngineConfig);
}

let currentTelemetry: VisualEngineTelemetry = {
  backend: 'css-fallback',
  shaderStatus: 'compiling',
  shaderError: null,
  fps: 0,
  frameTimeMs: 0,
  internalWidth: 0,
  internalHeight: 0,
  estimatedGpuMemoryKb: 0,
  requestedArtworkPx: 0,
  receivedArtworkWidth: 0,
  receivedArtworkHeight: 0,
  artworkStatus: 'idle',
  artworkCategory: 'balanced',
  colorSpace: 'srgb',
};

const telemetryListeners = new Set<() => void>();

export function getVisualEngineTelemetry(): VisualEngineTelemetry {
  return currentTelemetry;
}

export function reportVisualEngineTelemetry(patch: Partial<VisualEngineTelemetry>): void {
  currentTelemetry = { ...currentTelemetry, ...patch };
  telemetryListeners.forEach((fn) => fn());
}

export function subscribeVisualEngineTelemetry(listener: () => void): () => void {
  telemetryListeners.add(listener);
  return () => {
    telemetryListeners.delete(listener);
  };
}

export function useVisualEngineTelemetry(): VisualEngineTelemetry {
  return useSyncExternalStore(subscribeVisualEngineTelemetry, getVisualEngineTelemetry, getVisualEngineTelemetry);
}

/** Deterministic 0..2π phase seed derived from a track or artwork URL so every song starts uniquely. */
export function deterministicTrackSeed(key: string | null | undefined): number {
  if (!key) return 0;
  let hash = 2166136261;
  for (let i = 0; i < key.length; i++) {
    hash ^= key.charCodeAt(i);
    hash = Math.imul(hash, 16777619);
  }
  return ((hash >>> 0) / 4294967295) * Math.PI * 2;
}
