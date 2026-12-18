#version 300 es
precision highp float;

in vec2 uv;
out vec4 color;

uniform sampler2D image;
uniform float chromaMultiplier;
uniform float brightness;
uniform float contrast;
uniform float lightnessMin;
uniform float lightnessMax;
uniform float monochromeFlag;
uniform float ditherStrength;

vec3 srgbToLinear(vec3 c) {
  return mix(c / 12.92, pow(max((c + 0.055) / 1.055, 0.0), vec3(2.4)), step(0.04045, c));
}

vec3 linearToSrgb(vec3 c) {
  vec3 cl = clamp(c, 0.0, 1.0);
  return mix(cl * 12.92, 1.055 * pow(cl, vec3(1.0 / 2.4)) - 0.055, step(0.0031308, cl));
}

vec3 linearSrgbToOklab(vec3 c) {
  float l = 0.4122214708 * c.r + 0.5363325363 * c.g + 0.0514459929 * c.b;
  float m = 0.2119034982 * c.r + 0.6806995451 * c.g + 0.1073969566 * c.b;
  float s = 0.0883024619 * c.r + 0.2817188376 * c.g + 0.6299787005 * c.b;
  float l_ = pow(max(l, 0.0), 1.0 / 3.0);
  float m_ = pow(max(m, 0.0), 1.0 / 3.0);
  float s_ = pow(max(s, 0.0), 1.0 / 3.0);
  return vec3(
    0.2104542553 * l_ + 0.7936177850 * m_ - 0.0040720468 * s_,
    1.9779984951 * l_ - 2.4285922050 * m_ + 0.4505937099 * s_,
    0.0259040371 * l_ + 0.7827717662 * m_ - 0.8086757660 * s_
  );
}

vec3 oklabToLinearSrgb(vec3 lab) {
  float l_ = lab.x + 0.3963377774 * lab.y + 0.2158037573 * lab.z;
  float m_ = lab.x - 0.1055613458 * lab.y - 0.0638541728 * lab.z;
  float s_ = lab.x - 0.0894841775 * lab.y - 1.2914855480 * lab.z;
  float l = l_ * l_ * l_;
  float m = m_ * m_ * m_;
  float s = s_ * s_ * s_;
  return vec3(
    +4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
    -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
    -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s
  );
}

// Interleaved Gradient Noise for imperceptible de-banding dithering
float ign(vec2 p) {
  return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715))));
}

void main() {
  vec3 raw = texture(image, uv).rgb;
  vec3 lin = srgbToLinear(clamp(raw, 0.0, 1.0));
  vec3 lab = linearSrgbToOklab(lin);

  float C = length(lab.yz);
  float isMono = max(monochromeFlag, 1.0 - smoothstep(0.012, 0.028, C));

  // Adaptive OKLCH chroma boost: lift muted colors more than already-vivid ones, never invent chroma on monochrome
  float satRatio = clamp(C / 0.24, 0.0, 1.0);
  float adaptiveBoost = mix(1.0 + (chromaMultiplier - 1.0) * (1.0 - 0.45 * satRatio), 0.0, isMono);
  vec2 boostedAB = lab.yz * adaptiveBoost;

  // Deepen pale/light tones (L > 0.58) so the background stays richly bright & saturated, never light/washed-out
  float excessLight = max(0.0, lab.x - 0.58);
  float finalL = clamp(lab.x - excessLight * 0.65, 0.0, 0.68);

  // Smooth OKLCH gamut mapping (reduces chroma along constant L/hue instead of hard RGB clipping)
  vec3 gradedLin = oklabToLinearSrgb(vec3(finalL, boostedAB));
  float maxC = max(gradedLin.r, max(gradedLin.g, gradedLin.b));
  float minC = min(gradedLin.r, min(gradedLin.g, gradedLin.b));
  if (maxC > 1.0 || minC < 0.0) {
    float scale = 1.0;
    vec3 neutral = oklabToLinearSrgb(vec3(finalL, 0.0, 0.0));
    if (maxC > 1.0) scale = min(scale, max(0.0, (1.0 - neutral.r) / max(0.0001, maxC - neutral.r)));
    if (minC < 0.0) scale = min(scale, max(0.0, neutral.r / max(0.0001, neutral.r - minC)));
    gradedLin = oklabToLinearSrgb(vec3(finalL, boostedAB * clamp(scale, 0.0, 1.0)));
  }

  vec3 c = linearToSrgb(gradedLin);
  // Apply final tonal contrast and brightness shaping
  c = clamp(((c - 0.5) * contrast + 0.5) * brightness, 0.0, 1.0);
  // Subtle final dithering to eliminate 8-bit gradient banding
  c += ((ign(gl_FragCoord.xy) - 0.5) / 255.0) * ditherStrength;

  color = vec4(clamp(c, 0.0, 1.0), 1.0);
}
