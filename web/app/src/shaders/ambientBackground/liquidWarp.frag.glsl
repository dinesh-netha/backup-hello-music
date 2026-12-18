#version 300 es
precision highp float;

in vec2 uv;
out vec4 color;

uniform sampler2D image;
uniform vec2 res;
uniform float time;
uniform float twistStrength;
uniform float warpAmplitude;
uniform float meshStrength;
uniform vec3 meshColor0;
uniform vec3 meshColor1;
uniform vec3 meshColor2;
uniform vec3 meshColor3;

// Smooth 2D value noise + 3-octave fBM for organic liquid domain warping
float hash21(vec2 p) {
  p = fract(p * vec2(123.34, 456.21));
  p += dot(p, p + 45.32);
  return fract(p.x * p.y);
}

float vnoise(vec2 p) {
  vec2 i = floor(p);
  vec2 f = fract(p);
  vec2 u = f * f * (3.0 - 2.0 * f);
  float a = hash21(i);
  float b = hash21(i + vec2(1.0, 0.0));
  float c = hash21(i + vec2(0.0, 1.0));
  float d = hash21(i + vec2(1.0, 1.0));
  return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float fbm(vec2 p) {
  float val = 0.0;
  float amp = 0.5;
  mat2 rot = mat2(0.8, 0.6, -0.6, 0.8);
  for (int i = 0; i < 3; i++) {
    val += amp * vnoise(p);
    p = rot * p * 2.02 + vec2(1.7, 9.2);
    amp *= 0.5;
  }
  return val;
}

vec2 applyTwist(vec2 p, vec2 center, float radius, float angle) {
  vec2 rel = p - center;
  float d = length(rel);
  if (d < radius) {
    float k = (radius - d) / radius;
    float a = k * k * angle;
    float c = cos(a);
    float s = sin(a);
    rel = mat2(c, s, -s, c) * rel;
  }
  return rel + center;
}

void main() {
  float longSide = max(res.x, res.y);
  vec2 p = uv * res;

  // 1. Primary central swirl + two slowly drifting secondary twist centers
  vec2 c0 = res * vec2(0.50 + 0.06 * sin(time * 0.07), 0.50 + 0.06 * cos(time * 0.06));
  vec2 c1 = res * vec2(0.32 + 0.14 * cos(time * 0.053), 0.36 + 0.14 * sin(time * 0.047));
  vec2 c2 = res * vec2(0.68 + 0.14 * sin(time * 0.041), 0.64 + 0.14 * cos(time * 0.059));

  p = applyTwist(p, c0, longSide * 0.62, twistStrength);
  p = applyTwist(p, c1, longSide * 0.44, twistStrength * 0.42);
  p = applyTwist(p, c2, longSide * 0.44, -twistStrength * 0.38);

  // 2. Aspect-corrected fBM organic liquid domain warp
  vec2 aspectUv = (p - 0.5 * res) / longSide;
  vec2 q = vec2(
    fbm(aspectUv * 2.1 + vec2(time * 0.035, -time * 0.028)),
    fbm(aspectUv * 2.1 + vec2(-time * 0.031, time * 0.038) + vec2(5.2, 1.3))
  );
  vec2 warpedUv = p / res + (q - 0.5) * warpAmplitude;
  vec3 artCol = texture(image, warpedUv).rgb;

  // 3. Replace light/pale/washed-out artwork regions with the artwork's extracted bright vivid colors
  vec2 m0 = vec2(0.25 + 0.18 * sin(time * 0.045), 0.28 + 0.16 * cos(time * 0.038));
  vec2 m1 = vec2(0.76 + 0.16 * cos(time * 0.041), 0.30 + 0.18 * sin(time * 0.049));
  vec2 m2 = vec2(0.30 + 0.18 * cos(time * 0.036), 0.74 + 0.16 * sin(time * 0.043));
  vec2 m3 = vec2(0.72 + 0.16 * sin(time * 0.051), 0.72 + 0.18 * cos(time * 0.037));

  vec2 mu = clamp(warpedUv, 0.0, 1.0);
  float w0 = exp(-dot(mu - m0, mu - m0) * 3.4);
  float w1 = exp(-dot(mu - m1, mu - m1) * 3.4);
  float w2 = exp(-dot(mu - m2, mu - m2) * 3.4);
  float w3 = exp(-dot(mu - m3, mu - m3) * 3.4);
  float wSum = max(0.0001, w0 + w1 + w2 + w3);
  vec3 vividMeshCol = (meshColor0 * w0 + meshColor1 * w1 + meshColor2 * w2 + meshColor3 * w3) / wSum;

  // Measure how "light / pale / washed-out" the sampled artwork pixel is
  float artLuma = dot(artCol, vec3(0.2126, 0.7152, 0.0722));
  float artSat = max(artCol.r, max(artCol.g, artCol.b)) - min(artCol.r, min(artCol.g, artCol.b));
  float lightMask = smoothstep(0.56, 0.84, artLuma) * (1.0 - smoothstep(0.18, 0.48, artSat));
  float paleMask = smoothstep(0.45, 0.75, artLuma) * (1.0 - smoothstep(0.06, 0.24, artSat));
  float replaceFactor = clamp(max(max(lightMask, paleMask), meshStrength), 0.0, 0.92);
  artCol = mix(artCol, vividMeshCol, replaceFactor);

  color = vec4(artCol, 1.0);
}
