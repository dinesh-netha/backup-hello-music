#version 300 es
precision highp float;

in vec2 uv;
out vec4 color;

uniform sampler2D oldArt;
uniform sampler2D newArt;
uniform float mixAmount;
uniform float feather;

void main() {
  vec3 prevCol = texture(oldArt, uv).rgb;
  vec3 nextCol = texture(newArt, uv).rgb;
  vec3 mixed = mix(prevCol, nextCol, mixAmount);
  // Soft radial edge feathering on upper layers eliminates any straight/vertical rotating square seams
  float d = length(uv - vec2(0.5));
  float alpha = mix(1.0, smoothstep(0.5, 0.16, d), feather);
  color = vec4(mixed, alpha);
}
