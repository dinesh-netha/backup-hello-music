#version 300 es
precision highp float;

in vec2 uv;
out vec4 color;

uniform sampler2D image;
uniform vec2 halfPixel;
uniform float offset;

// Dual Kawase downsample (5-tap energy-preserving kernel)
void main() {
  vec2 o = halfPixel * offset;
  vec4 sum = texture(image, uv) * 4.0;
  sum += texture(image, uv - o);
  sum += texture(image, uv + o);
  sum += texture(image, uv + vec2(o.x, -o.y));
  sum += texture(image, uv - vec2(o.x, -o.y));
  color = sum * 0.125;
}
