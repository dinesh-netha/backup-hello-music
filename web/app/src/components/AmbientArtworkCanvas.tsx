import { useEffect, useRef } from 'react';
import { artworkAtPixels } from '@/lib/artwork';

export interface AlbumBackgroundOptions {
  speed: number;
  twist: number;
  blur: number;
  saturation: number;
  contrast: number;
  exposure: number;
  balance: boolean;
  black: number;
  white: number;
  fade: number;
  fps: number;
  maxSize: number;
}

export const ALBUM_BACKGROUND_DEFAULTS: AlbumBackgroundOptions = {
  speed: 1,
  twist: 1,
  blur: 1,
  saturation: 2.8,
  contrast: 1.9,
  exposure: 0.9,
  balance: true,
  black: 0.051,
  white: 0.529,
  fade: 1200,
  fps: 30,
  maxSize: 1920,
};

const OVERSCAN = 1.2;
const BUFFER = 384;
const LEVELS = 5;
const TAU = Math.PI * 2;

const VERT = `#version 300 es
out vec2 uv;
void main() {
  vec2 p = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
  uv = p;
  gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);
}`;

const COMPOSE = `#version 300 es
precision highp float;
in vec2 uv; out vec4 color;
uniform sampler2D coverA, coverB;
uniform float fade, aspect, twistAmount, gain;
uniform vec4 layer[4];
uniform vec4 swirl[3];

vec2 twist(vec2 p, vec4 s) {
  vec2 d = p - s.xy;
  float dist = length(d);
  if (dist < s.z) {
    float k = (s.z - dist) / s.z;
    float a = k * k * s.w * twistAmount;
    float sn = sin(a), cs = cos(a);
    d = vec2(d.x * cs - d.y * sn, d.x * sn + d.y * cs);
  }
  return d + s.xy;
}

vec3 cover(vec2 q, vec2 gx, vec2 gy) {
  return mix(textureGrad(coverA, q, gx, gy).rgb,
             textureGrad(coverB, q, gx, gy).rgb, fade);
}

void main() {
  vec2 p = (uv - 0.5) * vec2(min(aspect, 1.0), min(1.0 / aspect, 1.0)) * OVERSCAN;
  for (int i = 0; i < 3; i++) p = twist(p, swirl[i]);
  vec2 px = dFdx(p), py = dFdy(p);

  vec3 c = vec3(0.0);
  for (int i = 0; i < 4; i++) {
    float sn = sin(layer[i].w), cs = cos(layer[i].w);
    mat2 r = mat2(cs, -sn, sn, cs) / layer[i].z;
    vec2 q = r * (p - layer[i].xy);
    vec2 e = smoothstep(0.5, 0.485, abs(q));
    float inside = i == 0 ? 1.0 : e.x * e.y;
    c = mix(c, cover(vec2(q.x + 0.5, 0.5 - q.y), r * px, r * py), inside);
  }
  color = vec4(c * gain, 1.0);
}`;

const DOWN = `#version 300 es
precision highp float;
in vec2 uv; out vec4 color;
uniform sampler2D src; uniform vec2 texel;
void main() {
  vec3 s = texture(src, uv).rgb * 4.0;
  s += texture(src, uv - texel).rgb;
  s += texture(src, uv + texel).rgb;
  s += texture(src, uv + vec2(texel.x, -texel.y)).rgb;
  s += texture(src, uv - vec2(texel.x, -texel.y)).rgb;
  color = vec4(s / 8.0, 1.0);
}`;

const UP = `#version 300 es
precision highp float;
in vec2 uv; out vec4 color;
uniform sampler2D src; uniform vec2 texel;
void main() {
  vec2 t = texel * 0.5;
  vec3 s = texture(src, uv + vec2(-t.x * 2.0, 0.0)).rgb;
  s += texture(src, uv + vec2(-t.x, t.y)).rgb * 2.0;
  s += texture(src, uv + vec2(0.0, t.y * 2.0)).rgb;
  s += texture(src, uv + t).rgb * 2.0;
  s += texture(src, uv + vec2(t.x * 2.0, 0.0)).rgb;
  s += texture(src, uv + vec2(t.x, -t.y)).rgb * 2.0;
  s += texture(src, uv + vec2(0.0, -t.y * 2.0)).rgb;
  s += texture(src, uv - t).rgb * 2.0;
  color = vec4(s / 12.0, 1.0);
}`;

const GRADE = `#version 300 es
precision highp float;
in vec2 uv; out vec4 color;
uniform sampler2D src; uniform vec2 size;
uniform float saturation, contrast, exposure, black, white;

vec3 smoothSample(vec2 q) {
  vec2 st = q * size - 0.5, f = fract(st); st -= f;
  vec2 f2 = f * f, f3 = f2 * f;
  vec2 w0 = (1.0 - f) * (1.0 - f) * (1.0 - f) / 6.0;
  vec2 w1 = (4.0 - 6.0 * f2 + 3.0 * f3) / 6.0;
  vec2 w3 = f3 / 6.0, w2 = 1.0 - w0 - w1 - w3;
  vec2 g0 = w0 + w1, g1 = w2 + w3;
  vec2 a = (st - 0.5 + w1 / g0) / size, b = (st + 1.5 + w3 / g1) / size;
  return (texture(src, a).rgb * g0.x + texture(src, vec2(b.x, a.y)).rgb * g1.x) * g0.y
       + (texture(src, vec2(a.x, b.y)).rgb * g0.x + texture(src, b).rgb * g1.x) * g1.y;
}

float noise(vec2 p) { return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715)))); }

void main() {
  vec3 c = smoothSample((uv - 0.5) / OVERSCAN + 0.5);
  float grey = (c.r + c.g + c.b) / 3.0;
  c = mix(vec3(grey), c, saturation);
  c = (c * exposure - 0.5) * contrast + 0.5;
  c = mix(vec3(black), vec3(white), clamp(c, 0.0, 1.0));
  vec3 n = vec3(noise(gl_FragCoord.xy), noise(gl_FragCoord.xy + 47.0), noise(gl_FragCoord.xy + 113.0));
  color = vec4(c + (n - 0.5) * 1.5 / 255.0, 1.0);
}`;

interface ProgramBundle {
  p: WebGLProgram;
  u: Record<string, WebGLUniformLocation | null>;
}

interface Target {
  t: WebGLTexture;
  fb: WebGLFramebuffer;
  w: number;
  h: number;
}

const PROXYABLE_HOST = /(?:^|\.)(?:ytimg\.com|ggpht\.com|googleusercontent\.com)$/i;

function localProxyCandidate(sizedUrl: string): string | null {
  if (typeof window === 'undefined') return null;
  const host = window.location.hostname;
  if (host !== 'localhost' && host !== '127.0.0.1') return null;
  try {
    const parsed = new URL(sizedUrl);
    if (!PROXYABLE_HOST.test(parsed.hostname)) return null;
    return `/__proxy/${encodeURIComponent(sizedUrl)}`;
  } catch {
    return null;
  }
}

function loadImageCors(url: string): Promise<HTMLImageElement> {
  return new Promise((ok, fail) => {
    const img = new Image();
    img.crossOrigin = 'anonymous';
    img.referrerPolicy = 'no-referrer';
    img.onload = () => ok(img);
    img.onerror = () => fail(new Error(`AlbumBackground: could not load ${url}`));
    img.src = url;
  });
}

async function loadArtworkWithFallback(
  artworkUrl: string | null | undefined,
  fallbackArtworkUrl?: string | null,
): Promise<HTMLImageElement | null> {
  const candidates: string[] = [];
  const push = (u: string | null | undefined) => {
    if (!u) return;
    const sized = artworkAtPixels(u, 300);
    if (!candidates.includes(sized)) candidates.push(sized);
    const proxied = localProxyCandidate(sized);
    if (proxied && !candidates.includes(proxied)) candidates.push(proxied);
  };
  push(artworkUrl);
  push(fallbackArtworkUrl);

  for (const candidate of candidates) {
    try {
      return await loadImageCors(candidate);
    } catch {
      // Try next candidate
    }
  }
  return null;
}

function toCanvas(img: HTMLImageElement, size: number): HTMLCanvasElement {
  const c = document.createElement('canvas');
  c.width = size;
  c.height = size;
  const w = img.naturalWidth || img.width;
  const h = img.naturalHeight || img.height;
  const s = Math.min(w, h);
  const g = c.getContext('2d')!;
  g.imageSmoothingQuality = 'high';
  g.drawImage(img, (w - s) / 2, (h - s) / 2, s, s, 0, 0, size, size);
  return c;
}

function gainFor(canvas: HTMLCanvasElement): number {
  const ctx = canvas.getContext('2d');
  if (!ctx) return 1;
  const d = ctx.getImageData(0, 0, canvas.width, canvas.height).data;
  let sum = 0;
  let n = 0;
  for (let i = 0; i < d.length; i += 52) {
    sum += (d[i] ?? 0) + (d[i + 1] ?? 0) + (d[i + 2] ?? 0);
    n += 765;
  }
  const mean = n > 0 ? sum / n : 0.4;
  if (mean > 0.6) return 0.6 / mean;
  if (mean < 0.22) return Math.min(2.5, 0.22 / Math.max(mean, 0.01));
  return 1;
}

class AlbumBackgroundEngine {
  private canvas: HTMLCanvasElement;
  private options: AlbumBackgroundOptions;
  private gl: WebGL2RenderingContext | null = null;
  private programs: Record<'compose' | 'down' | 'up' | 'grade', ProgramBundle> | null = null;
  private format: [number, number] = [0, 0];
  private tex: [WebGLTexture, WebGLTexture] | null = null;
  private gain: [number, number] = [1, 1];
  private targets: Target[] = [];
  private cover: HTMLCanvasElement | null = null;
  private queue: HTMLCanvasElement | null = null;
  private hasCover = false;
  private aspect = 1;
  private phase = Math.random() * 600;
  private rate = 1;
  private playing = true;
  private visible = true;
  private mix = 1;
  private request = 0;
  private raf = 0;
  private last = 0;
  private dead = false;
  private lost = false;
  private reduced: MediaQueryList;
  private resizer: ResizeObserver | null = null;
  private watcher: IntersectionObserver | null = null;
  private wake: () => void;

  constructor(canvas: HTMLCanvasElement, options: Partial<AlbumBackgroundOptions> = {}) {
    this.canvas = canvas;
    this.options = { ...ALBUM_BACKGROUND_DEFAULTS, ...options };
    this.reduced =
      typeof window !== 'undefined' && typeof window.matchMedia === 'function'
        ? window.matchMedia('(prefers-reduced-motion: reduce)')
        : ({ matches: false, addEventListener: () => undefined, removeEventListener: () => undefined } as unknown as MediaQueryList);

    this.tick = this.tick.bind(this);
    this.wake = () => this.start();

    this.initGL();

    if (typeof ResizeObserver !== 'undefined') {
      this.resizer = new ResizeObserver(() => {
        this.resize();
        this.draw();
      });
      this.resizer.observe(canvas);
    }
    if (typeof IntersectionObserver !== 'undefined') {
      this.watcher = new IntersectionObserver((entries) => {
        this.visible = entries[entries.length - 1]?.isIntersecting ?? true;
        this.start();
      });
      this.watcher.observe(canvas);
    }
    document.addEventListener('visibilitychange', this.wake);
    this.reduced.addEventListener?.('change', this.wake);
  }

  async setArtwork(artworkUrl: string | null | undefined, fallbackArtworkUrl?: string | null): Promise<boolean> {
    const id = ++this.request;
    const img = await loadArtworkWithFallback(artworkUrl, fallbackArtworkUrl);
    if (id !== this.request || !img || !this.gl || this.dead) return false;

    try {
      const small = toCanvas(img, 256);
      small.getContext('2d')?.getImageData(0, 0, 1, 1);
      this.cover = small;
      if (this.mix < 1) this.queue = small;
      else this.fadeTo(small);
      this.start();
      return true;
    } catch {
      return false;
    }
  }

  setPaused(paused: boolean): void {
    this.playing = !paused;
    this.start();
  }

  destroy(): void {
    this.request++;
    cancelAnimationFrame(this.raf);
    this.raf = 0;
    this.dead = true;
    this.resizer?.disconnect();
    this.watcher?.disconnect();
    document.removeEventListener('visibilitychange', this.wake);
    this.reduced.removeEventListener?.('change', this.wake);
    const gl = this.gl;
    if (gl && !gl.isContextLost()) {
      for (const t of this.targets) {
        gl.deleteFramebuffer(t.fb);
        gl.deleteTexture(t.t);
      }
      if (this.tex) {
        gl.deleteTexture(this.tex[0]);
        gl.deleteTexture(this.tex[1]);
      }
      if (this.programs) {
        for (const prog of Object.values(this.programs)) gl.deleteProgram(prog.p);
      }
    }
    this.gl = null;
    this.canvas.remove();
  }

  private initGL(): void {
    const gl = this.canvas.getContext('webgl2', {
      alpha: false,
      antialias: false,
      depth: false,
      stencil: false,
      powerPreference: 'low-power',
    });
    if (!gl) throw new Error('WebGL2 is not available');
    this.gl = gl;

    this.canvas.addEventListener('webglcontextlost', (e) => {
      e.preventDefault();
      cancelAnimationFrame(this.raf);
      this.raf = 0;
      this.lost = true;
    });
    this.canvas.addEventListener('webglcontextrestored', () => {
      if (this.dead) return;
      this.lost = false;
      this.build();
      if (this.cover) {
        this.hasCover = false;
        this.fadeTo(this.cover);
      }
      this.start();
    });

    this.build();
  }

  private build(): void {
    const gl = this.gl!;
    const compile = (type: number, src: string) => {
      const s = gl.createShader(type)!;
      gl.shaderSource(s, src.replace(/OVERSCAN/g, OVERSCAN.toFixed(3)));
      gl.compileShader(s);
      if (!gl.getShaderParameter(s, gl.COMPILE_STATUS) && !gl.isContextLost()) {
        throw new Error(gl.getShaderInfoLog(s) || 'Shader compile error');
      }
      return s;
    };
    const program = (frag: string): ProgramBundle => {
      const p = gl.createProgram()!;
      gl.attachShader(p, compile(gl.VERTEX_SHADER, VERT));
      gl.attachShader(p, compile(gl.FRAGMENT_SHADER, frag));
      gl.linkProgram(p);
      const u: Record<string, WebGLUniformLocation | null> = {};
      const n = (gl.getProgramParameter(p, gl.ACTIVE_UNIFORMS) as number) || 0;
      for (let i = 0; i < n; i++) {
        const info = gl.getActiveUniform(p, i);
        if (info) u[info.name.replace('[0]', '')] = gl.getUniformLocation(p, info.name);
      }
      return { p, u };
    };

    this.programs = {
      compose: program(COMPOSE),
      down: program(DOWN),
      up: program(UP),
      grade: program(GRADE),
    };
    gl.bindVertexArray(gl.createVertexArray());

    const half = gl.getExtension('EXT_color_buffer_float') || gl.getExtension('EXT_color_buffer_half_float');
    this.format = half ? [gl.RGBA16F, gl.HALF_FLOAT] : [gl.RGBA8, gl.UNSIGNED_BYTE];
    this.tex = [this.texture(true), this.texture(true)];
    this.gain = [1, 1];
    this.targets = [];
    this.hasCover = false;
    this.resize();
  }

  private texture(mips: boolean): WebGLTexture {
    const gl = this.gl!;
    const t = gl.createTexture()!;
    gl.bindTexture(gl.TEXTURE_2D, t);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, mips ? gl.LINEAR_MIPMAP_LINEAR : gl.LINEAR);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, mips ? gl.MIRRORED_REPEAT : gl.CLAMP_TO_EDGE);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, mips ? gl.MIRRORED_REPEAT : gl.CLAMP_TO_EDGE);
    return t;
  }

  private resize(): void {
    const gl = this.gl;
    if (!gl || this.lost) return;
    const w = this.canvas.clientWidth || 1;
    const h = this.canvas.clientHeight || 1;
    const fit = Math.min(1, this.options.maxSize / Math.max(w, h));
    const cw = Math.max(1, Math.round(w * fit));
    const ch = Math.max(1, Math.round(h * fit));
    if (this.targets.length && cw === this.canvas.width && ch === this.canvas.height) return;
    this.canvas.width = cw;
    this.canvas.height = ch;
    this.aspect = cw / ch;

    for (const t of this.targets) {
      gl.deleteFramebuffer(t.fb);
      gl.deleteTexture(t.t);
    }
    this.targets = [];
    const s = BUFFER / Math.max(cw, ch);
    const buildTargets = (internalFmt: number, type: number) => {
      const list: Target[] = [];
      for (let i = 0; i <= LEVELS; i++) {
        const tw = Math.max(2, Math.round((cw * s) / 2 ** i));
        const th = Math.max(2, Math.round((ch * s) / 2 ** i));
        const t = this.texture(false);
        const fb = gl.createFramebuffer()!;
        gl.texImage2D(gl.TEXTURE_2D, 0, internalFmt, tw, th, 0, gl.RGBA, type, null);
        gl.bindFramebuffer(gl.FRAMEBUFFER, fb);
        gl.framebufferTexture2D(gl.FRAMEBUFFER, gl.COLOR_ATTACHMENT0, gl.TEXTURE_2D, t, 0);
        if (gl.checkFramebufferStatus(gl.FRAMEBUFFER) !== gl.FRAMEBUFFER_COMPLETE) {
          for (const prev of list) {
            gl.deleteFramebuffer(prev.fb);
            gl.deleteTexture(prev.t);
          }
          gl.deleteFramebuffer(fb);
          gl.deleteTexture(t);
          return null;
        }
        list.push({ t, fb, w: tw, h: th });
      }
      return list;
    };

    let built = buildTargets(this.format[0], this.format[1]);
    if (!built && this.format[0] !== gl.RGBA8) {
      this.format = [gl.RGBA8, gl.UNSIGNED_BYTE];
      built = buildTargets(gl.RGBA8, gl.UNSIGNED_BYTE);
    }
    this.targets = built ?? [];
    gl.bindFramebuffer(gl.FRAMEBUFFER, null);
  }

  private fadeTo(cover: HTMLCanvasElement): void {
    const gl = this.gl!;
    if (!this.tex) return;
    const isFirst = !this.hasCover;
    const nextGain = gainFor(cover);
    this.tex = [this.tex[1], this.tex[0]];
    this.gain = isFirst ? [nextGain, nextGain] : [this.gain[1], nextGain];
    gl.bindTexture(gl.TEXTURE_2D, this.tex[1]);
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, cover);
    gl.generateMipmap(gl.TEXTURE_2D);
    if (isFirst) {
      // Seed coverA as well so the first frame never samples an uninitialized 0x0 texture
      gl.bindTexture(gl.TEXTURE_2D, this.tex[0]);
      gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, cover);
      gl.generateMipmap(gl.TEXTURE_2D);
    }
    this.mix = this.hasCover && !this.reduced.matches ? 0 : 1;
    this.hasCover = true;
    this.draw();
    this.canvas.style.opacity = '1';
  }

  private scene(t: number) {
    const a = this.aspect;
    const long = Math.max(a, 1 / a);
    const turn = (seconds: number, offset: number) => TAU * (t / seconds + offset);
    const cover = Math.max(1.25, 1.06 * OVERSCAN * Math.hypot(1, 1 / long));
    const k = cover / 1.25;
    const o2 = turn(83, 0.1);
    const o3 = turn(-61, 0.6);
    const wide = a >= 1 ? 1 : 0.6;
    const tall = a >= 1 ? 0.6 : 1;
    return {
      layer: [
        0, 0, 1.25 * k, turn(97, 0),
        0.08, -0.06, 0.8 * k, turn(-71, 0.35),
        Math.cos(o2) * 0.27 * wide, Math.sin(o2) * 0.27 * tall, 0.5 * k, turn(53, 0.7),
        Math.cos(o3) * 0.36 * wide, Math.sin(o3) * 0.36 * tall, 0.25 * k, turn(-41, 0.15),
      ],
      swirl: [
        -0.28 * wide + 0.08 * Math.cos(turn(67, 0)), 0.18 * tall + 0.06 * Math.sin(turn(59, 0)), 0.5, -3.2,
        0.3 * wide + 0.07 * Math.cos(turn(79, 0.4)), -0.16 * tall + 0.07 * Math.sin(turn(73, 0.2)), 0.46, 2.8,
        0.1 * Math.sin(turn(89, 0)), 0.12 * Math.cos(turn(101, 0)), 0.36, -2.2,
      ],
    };
  }

  private draw(): void {
    const gl = this.gl;
    const T = this.targets;
    const o = this.options;
    if (!gl || this.lost || this.dead || !this.hasCover || !this.programs || !this.tex || T.length <= LEVELS) return;

    const use = ({ p, u }: ProgramBundle) => {
      gl.useProgram(p);
      return u;
    };
    const bind = (unit: number, t: WebGLTexture) => {
      gl.activeTexture(gl.TEXTURE0 + unit);
      gl.bindTexture(gl.TEXTURE_2D, t);
    };
    const into = (t: Target | null) => {
      gl.bindFramebuffer(gl.FRAMEBUFFER, t ? t.fb : null);
      gl.viewport(0, 0, t ? t.w : this.canvas.width, t ? t.h : this.canvas.height);
    };
    const tri = () => gl.drawArrays(gl.TRIANGLES, 0, 3);

    const sc = this.scene(this.phase);
    const m = this.mix;
    const f = m * m * (3 - 2 * m);

    let u = use(this.programs.compose);
    bind(0, this.tex[0]);
    bind(1, this.tex[1]);
    gl.uniform1i(u.coverA ?? null, 0);
    gl.uniform1i(u.coverB ?? null, 1);
    gl.uniform1f(u.fade ?? null, f);
    gl.uniform1f(u.gain ?? null, o.balance ? this.gain[0] + (this.gain[1] - this.gain[0]) * f : 1);
    gl.uniform1f(u.aspect ?? null, this.aspect);
    gl.uniform1f(u.twistAmount ?? null, o.twist);
    gl.uniform4fv(u.layer ?? null, sc.layer);
    gl.uniform4fv(u.swirl ?? null, sc.swirl);
    into(T[0]!);
    tri();

    const spread = Math.max(0, o.blur) * 0.7;
    u = use(this.programs.down);
    gl.uniform1i(u.src ?? null, 0);
    for (let i = 0; i < LEVELS; i++) {
      bind(0, T[i]!.t);
      gl.uniform2f(u.texel ?? null, spread / T[i]!.w, spread / T[i]!.h);
      into(T[i + 1]!);
      tri();
    }
    u = use(this.programs.up);
    gl.uniform1i(u.src ?? null, 0);
    for (let i = LEVELS; i > 0; i--) {
      bind(0, T[i]!.t);
      gl.uniform2f(u.texel ?? null, spread / T[i]!.w, spread / T[i]!.h);
      into(T[i - 1]!);
      tri();
    }

    u = use(this.programs.grade);
    bind(0, T[0]!.t);
    gl.uniform1i(u.src ?? null, 0);
    gl.uniform2f(u.size ?? null, T[0]!.w, T[0]!.h);
    gl.uniform1f(u.saturation ?? null, o.saturation);
    gl.uniform1f(u.contrast ?? null, o.contrast);
    gl.uniform1f(u.exposure ?? null, o.exposure);
    gl.uniform1f(u.black ?? null, o.black);
    gl.uniform1f(u.white ?? null, o.white);
    into(null);
    tri();
  }

  private start(): void {
    if (this.raf || this.dead || this.lost || !this.gl || !this.hasCover) return;
    if (document.hidden || !this.visible) return;
    this.last = performance.now();
    this.raf = requestAnimationFrame(this.tick);
  }

  private tick(now: number): void {
    this.raf = 0;
    if (this.dead || this.lost || document.hidden || !this.visible) return;
    const dt = now - this.last;
    if (dt < 1000 / this.options.fps - 4) {
      this.raf = requestAnimationFrame(this.tick);
      return;
    }
    this.last = now;

    const goal = this.playing && !this.reduced.matches ? 1 : 0;
    this.rate += (goal - this.rate) * Math.min(1, dt / 500);
    if (Math.abs(goal - this.rate) < 0.002) this.rate = goal;
    this.phase += (Math.min(dt, 100) / 1000) * this.options.speed * this.rate;

    if (this.mix < 1) {
      this.mix = Math.min(1, this.mix + dt / Math.max(1, this.options.fade));
      if (this.mix === 1 && this.queue) {
        const next = this.queue;
        this.queue = null;
        this.fadeTo(next);
      }
    }
    this.draw();
    if (this.rate > 0 || this.mix < 1) {
      this.raf = requestAnimationFrame(this.tick);
    }
  }
}

export interface AmbientArtworkCanvasProps {
  artworkUrl: string | null | undefined;
  fallbackArtworkUrl?: string | null;
  paused?: boolean;
  options?: Partial<AlbumBackgroundOptions>;
  onActiveChange?: (active: boolean) => void;
}

export function AmbientArtworkCanvas({
  artworkUrl,
  fallbackArtworkUrl = null,
  paused = false,
  options,
  onActiveChange,
}: AmbientArtworkCanvasProps) {
  const hostRef = useRef<HTMLDivElement>(null);
  const engineRef = useRef<AlbumBackgroundEngine | null>(null);
  const onActiveChangeRef = useRef(onActiveChange);
  onActiveChangeRef.current = onActiveChange;

  useEffect(() => {
    const host = hostRef.current;
    if (!host) return;
    const canvas = document.createElement('canvas');
    canvas.className = 'dab-canvas pointer-events-none absolute inset-0 size-full opacity-0 transition-opacity duration-700 ease-out';
    canvas.setAttribute('aria-hidden', 'true');
    host.appendChild(canvas);
    try {
      const engine = new AlbumBackgroundEngine(canvas, options);
      engineRef.current = engine;
      return () => {
        engine.destroy();
        engineRef.current = null;
        onActiveChangeRef.current?.(false);
      };
    } catch {
      canvas.remove();
      onActiveChangeRef.current?.(false);
      return undefined;
    }
  }, [options]);

  useEffect(() => {
    engineRef.current?.setPaused(paused);
  }, [paused]);

  useEffect(() => {
    const engine = engineRef.current;
    if (!engine || (!artworkUrl && !fallbackArtworkUrl)) return;
    let cancelled = false;
    void engine.setArtwork(artworkUrl, fallbackArtworkUrl).then((ok) => {
      if (!cancelled) onActiveChangeRef.current?.(ok);
    });
    return () => {
      cancelled = true;
    };
  }, [artworkUrl, fallbackArtworkUrl]);

  return <div ref={hostRef} className="pointer-events-none absolute inset-0 size-full" aria-hidden="true" />;
}
