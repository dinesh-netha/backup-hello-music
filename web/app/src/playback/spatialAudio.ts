/**
 * Web Audio Spatial Audio engine for Hello Music.
 *
 * Routes a stereo AudioNode (typically the player's master gain) through either:
 *  - Bypass ("off"): untouched stereo output.
 *  - 7.1 Surround ("surround71"): discrete 8-channel upmix (L, R, C, LFE, SL, SR, BL, BR)
 *    when destination.maxChannelCount >= 8.
 *  - Spatial (Headphones) ("headphones"): HRTF binaural virtual speakers + light
 *    ConvolverNode room ambience for stereo / headphone playback.
 *
 * Switching modes crossfades smoothly via GainNodes with zero clicks and no
 * playback interruption.
 */

export type SpatialAudioSetting = 'off' | 'auto' | 'surround71' | 'headphones';
export type ResolvedSpatialMode = 'off' | 'surround71' | 'headphones';

export const SPATIAL_STORAGE_KEY = 'hellomusic.spatialAudio';
const FADE_TC_SEC = 0.015; // ~50ms smooth exponential settle, click-free

export function readStoredSpatialSetting(): SpatialAudioSetting {
  if (typeof localStorage === 'undefined') return 'off';
  const raw = localStorage.getItem(SPATIAL_STORAGE_KEY);
  if (raw === 'auto' || raw === 'surround71' || raw === 'headphones' || raw === 'off') {
    return raw;
  }
  return 'off';
}

export function writeStoredSpatialSetting(setting: SpatialAudioSetting): void {
  if (typeof localStorage === 'undefined') return;
  localStorage.setItem(SPATIAL_STORAGE_KEY, setting);
}

export function createCrossBrowserAudioContext(): AudioContext {
  const Ctor =
    window.AudioContext ||
    (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
  if (!Ctor) {
    throw new Error('Web Audio API is not supported in this browser.');
  }
  return new Ctor({ latencyHint: 'playback' });
}

/** Probes hardware maxChannelCount safely without touching player audio elements. */
export function probeMaxChannelCount(): number {
  if (typeof window === 'undefined') return 2;
  try {
    const tmp = createCrossBrowserAudioContext();
    const max = tmp.destination.maxChannelCount || 2;
    void tmp.close().catch(() => {});
    return max;
  } catch {
    return 2;
  }
}

export function resolveSpatialMode(
  setting: SpatialAudioSetting,
  maxChannelCount: number,
): ResolvedSpatialMode {
  if (setting === 'off') return 'off';
  if (setting === 'auto') {
    return maxChannelCount >= 8 ? 'surround71' : 'headphones';
  }
  if (setting === 'surround71') {
    return maxChannelCount >= 8 ? 'surround71' : 'headphones';
  }
  return 'headphones';
}

export function spatialModeLabel(mode: ResolvedSpatialMode): string {
  switch (mode) {
    case 'surround71':
      return '7.1 Surround';
    case 'headphones':
      return 'Spatial (Headphones)';
    default:
      return 'Off';
  }
}

/**
 * Generates a short, smooth stereo room impulse response for light headphone
 * ambience without heavy convolution CPU cost.
 */
function createLightRoomImpulse(ctx: AudioContext, durationSec = 0.42, decay = 3.6): AudioBuffer {
  const rate = ctx.sampleRate;
  const length = Math.max(1, Math.floor(rate * durationSec));
  const buffer = ctx.createBuffer(2, length, rate);
  let lpL = 0;
  let lpR = 0;
  const alpha = 0.28; // gentle high-frequency damping
  for (let ch = 0; ch < 2; ch++) {
    const data = buffer.getChannelData(ch);
    let seed = ch === 0 ? 0x13579bdf : 0x2468ace1;
    for (let i = 0; i < length; i++) {
      // Deterministic LCG noise so IR is consistent and fast to generate
      seed = (seed * 1664525 + 1013904223) >>> 0;
      const white = (seed / 0xffffffff) * 2 - 1;
      const env = Math.pow(1 - i / length, decay);
      // Pre-delay first 8ms to keep direct sound crisp
      if (i < rate * 0.008) {
        data[i] = 0;
      } else if (ch === 0) {
        lpL += alpha * (white - lpL);
        data[i] = lpL * env * 0.35;
      } else {
        lpR += alpha * (white - lpR);
        data[i] = lpR * env * 0.35;
      }
    }
  }
  return buffer;
}

export class SpatialAudioEngine {
  readonly input: GainNode;

  private readonly bypassGain: GainNode;
  private readonly surroundGain: GainNode;
  private readonly headphonesGain: GainNode;

  private surroundBuilt = false;
  private headphonesBuilt = false;
  private currentMode: ResolvedSpatialMode = 'off';

  constructor(private readonly ctx: AudioContext) {
    this.input = new GainNode(ctx, { gain: 1 });
    this.bypassGain = new GainNode(ctx, { gain: 1 });
    this.surroundGain = new GainNode(ctx, { gain: 0 });
    this.headphonesGain = new GainNode(ctx, { gain: 0 });

    this.input.connect(this.bypassGain).connect(ctx.destination);
  }

  get maxChannelCount(): number {
    return this.ctx.destination.maxChannelCount || 2;
  }

  get mode(): ResolvedSpatialMode {
    return this.currentMode;
  }

  setMode(mode: ResolvedSpatialMode): void {
    const resolved: ResolvedSpatialMode =
      mode === 'surround71' && this.maxChannelCount < 8 ? 'headphones' : mode;

    if (resolved === 'surround71') {
      this.ensureSurround71();
      this.configureDestination(8);
    } else {
      if (resolved === 'headphones') this.ensureHeadphones();
      this.configureDestination(2);
    }

    const now = this.ctx.currentTime;
    this.bypassGain.gain.setTargetAtTime(resolved === 'off' ? 1 : 0, now, FADE_TC_SEC);
    this.surroundGain.gain.setTargetAtTime(resolved === 'surround71' ? 1 : 0, now, FADE_TC_SEC);
    this.headphonesGain.gain.setTargetAtTime(resolved === 'headphones' ? 1 : 0, now, FADE_TC_SEC);
    this.currentMode = resolved;
  }

  private configureDestination(channels: 2 | 8): void {
    const dest = this.ctx.destination;
    if (channels === 8 && dest.maxChannelCount >= 8) {
      dest.channelCount = 8;
      dest.channelCountMode = 'explicit';
      dest.channelInterpretation = 'discrete';
    } else {
      dest.channelCount = Math.min(2, dest.maxChannelCount || 2);
      dest.channelCountMode = 'max';
      dest.channelInterpretation = 'speakers';
    }
  }

  /**
   * Standard 7.1 channel order:
   * 0: L, 1: R, 2: C, 3: LFE, 4: SL, 5: SR, 6: BL, 7: BR
   */
  private ensureSurround71(): void {
    if (this.surroundBuilt) return;
    this.surroundBuilt = true;

    const ctx = this.ctx;
    const splitter = ctx.createChannelSplitter(2);
    const merger = ctx.createChannelMerger(8);
    this.input.connect(splitter);

    // Ch 0 (Front L) & Ch 1 (Front R): original stereo
    const frontL = new GainNode(ctx, { gain: 0.92 });
    const frontR = new GainNode(ctx, { gain: 0.92 });
    splitter.connect(frontL, 0);
    splitter.connect(frontR, 1);
    frontL.connect(merger, 0, 0);
    frontR.connect(merger, 0, 1);

    // Mid sum (L + R) * 0.5
    const midSum = new GainNode(ctx, { gain: 0.5 });
    splitter.connect(midSum, 0);
    splitter.connect(midSum, 1);

    // Ch 2 (Center): vocal-focused mid channel
    const centerHp = new BiquadFilterNode(ctx, { type: 'highpass', frequency: 180, Q: 0.7 });
    const centerLp = new BiquadFilterNode(ctx, { type: 'lowpass', frequency: 6500, Q: 0.7 });
    const centerGain = new GainNode(ctx, { gain: 0.78 });
    midSum.connect(centerHp).connect(centerLp).connect(centerGain).connect(merger, 0, 2);

    // Ch 3 (LFE): low-pass (~120 Hz) of mono sum
    const lfeLp = new BiquadFilterNode(ctx, { type: 'lowpass', frequency: 120, Q: 0.707 });
    const lfeGain = new GainNode(ctx, { gain: 0.85 });
    midSum.connect(lfeLp).connect(lfeGain).connect(merger, 0, 3);

    // Side ambience: (L - R) and (R - L)
    const invertL = new GainNode(ctx, { gain: -1 });
    const invertR = new GainNode(ctx, { gain: -1 });
    splitter.connect(invertL, 0);
    splitter.connect(invertR, 1);

    const sideL = new GainNode(ctx, { gain: 0.7 });
    splitter.connect(sideL, 0);
    invertR.connect(sideL);

    const sideR = new GainNode(ctx, { gain: 0.7 });
    splitter.connect(sideR, 1);
    invertL.connect(sideR);

    // Decorrelated short delays (10–25 ms) + gentle HF roll-off for spaciousness, not echo
    const wireSurround = (
      src: AudioNode,
      delayMs: number,
      rolloffHz: number,
      gainLevel: number,
      destChannel: number,
    ) => {
      const delay = new DelayNode(ctx, { delayTime: delayMs / 1000, maxDelayTime: 0.05 });
      const lp = new BiquadFilterNode(ctx, { type: 'lowpass', frequency: rolloffHz, Q: 0.65 });
      const gain = new GainNode(ctx, { gain: gainLevel });
      src.connect(delay).connect(lp).connect(gain).connect(merger, 0, destChannel);
    };

    wireSurround(sideL, 12, 4600, 0.62, 4); // SL
    wireSurround(sideR, 15, 4600, 0.62, 5); // SR
    wireSurround(sideL, 19, 3200, 0.52, 6); // BL
    wireSurround(sideR, 23, 3200, 0.52, 7); // BR

    merger.connect(this.surroundGain).connect(ctx.destination);
  }

  /**
   * Spatial (Headphones): HRTF virtual speaker placement around the listener
   * plus a light ConvolverNode room reverb.
   */
  private ensureHeadphones(): void {
    if (this.headphonesBuilt) return;
    this.headphonesBuilt = true;

    const ctx = this.ctx;
    const splitter = ctx.createChannelSplitter(2);
    this.input.connect(splitter);

    const createVirtualSpeaker = (x: number, y: number, z: number): PannerNode =>
      new PannerNode(ctx, {
        panningModel: 'HRTF',
        distanceModel: 'inverse',
        refDistance: 1,
        maxDistance: 10,
        rolloffFactor: 1,
        positionX: x,
        positionY: y,
        positionZ: z,
      });

    // Front virtual speakers (±35° in front)
    const frontLeftPanner = createVirtualSpeaker(-1.1, 0, -1.4);
    const frontRightPanner = createVirtualSpeaker(1.1, 0, -1.4);
    const frontLGain = new GainNode(ctx, { gain: 0.85 });
    const frontRGain = new GainNode(ctx, { gain: 0.85 });
    splitter.connect(frontLGain).connect(frontLeftPanner).connect(this.headphonesGain);
    splitter.connect(frontRGain).connect(frontRightPanner).connect(this.headphonesGain);

    // Side/surround ambience virtual speakers from (L - R) / (R - L)
    const invL = new GainNode(ctx, { gain: -1 });
    const invR = new GainNode(ctx, { gain: -1 });
    splitter.connect(invL, 0);
    splitter.connect(invR, 1);

    const sideL = new GainNode(ctx, { gain: 0.42 });
    splitter.connect(sideL, 0);
    invR.connect(sideL);

    const sideR = new GainNode(ctx, { gain: 0.42 });
    splitter.connect(sideR, 1);
    invL.connect(sideR);

    const delaySL = new DelayNode(ctx, { delayTime: 0.014, maxDelayTime: 0.05 });
    const lpSL = new BiquadFilterNode(ctx, { type: 'lowpass', frequency: 5200, Q: 0.7 });
    const surrLeftPanner = createVirtualSpeaker(-1.6, 0.15, 0.65);
    sideL.connect(delaySL).connect(lpSL).connect(surrLeftPanner).connect(this.headphonesGain);

    const delaySR = new DelayNode(ctx, { delayTime: 0.017, maxDelayTime: 0.05 });
    const lpSR = new BiquadFilterNode(ctx, { type: 'lowpass', frequency: 5200, Q: 0.7 });
    const surrRightPanner = createVirtualSpeaker(1.6, 0.15, 0.65);
    sideR.connect(delaySR).connect(lpSR).connect(surrRightPanner).connect(this.headphonesGain);

    // Light ConvolverNode room reverb
    const convolver = ctx.createConvolver();
    convolver.buffer = createLightRoomImpulse(ctx);
    const wetGain = new GainNode(ctx, { gain: 0.16 });
    this.input.connect(convolver).connect(wetGain).connect(this.headphonesGain);

    this.headphonesGain.connect(ctx.destination);
  }
}

export interface SharedAudioHub {
  ctx: AudioContext;
  master: GainNode;
  spatial: SpatialAudioEngine;
  sources: MediaElementAudioSourceNode[];
  /** Default direct-to-master faders used when AutoMix is not attached yet. */
  directFaders: GainNode[];
  automixAttached: boolean;
}

/**
 * Creates a single shared AudioContext + MediaElementAudioSourceNodes for the
 * player's <audio> elements. Never calls createMediaElementSource twice on the
 * same element.
 */
export function createSharedAudioHub(audios: HTMLAudioElement[]): SharedAudioHub {
  const ctx = createCrossBrowserAudioContext();
  const master = new GainNode(ctx, { gain: 1 });
  const spatial = new SpatialAudioEngine(ctx);
  master.connect(spatial.input);

  const sources = audios.map((audio) => ctx.createMediaElementSource(audio));
  const directFaders = sources.map((src) => {
    const fader = new GainNode(ctx, { gain: 1 });
    src.connect(fader).connect(master);
    return fader;
  });

  return { ctx, master, spatial, sources, directFaders, automixAttached: false };
}
