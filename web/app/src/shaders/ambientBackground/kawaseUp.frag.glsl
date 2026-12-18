#version 300 es
precision highp float;

in vec2 uv;
out vec4 color;

uniform sampler2D image;
uniform vec2 halfPixel;
uniform float offset;

// Dual Kawase upsample (8-tap tent kernel)
void main() {
  vec2 o = halfPixel * offset;
  vec4 sum = texture(image, uv + vec2(-o.x * 2.0, 0.0));
  sum += texture(image, uv + vec2(-o.x, o.y)) * 2.0;
  sum += texture(image, uv + vec2(0.0, o.y * 2.0));
  sum += texture(image, uv + vec2(o.x, o.y)) * 2.0;
  sum += texture(image, uv + vec2(o.x * 2.0, 0.0));
  sum += texture(image, uv + vec2(o.x, -o.y)) * 2.0;
  sum += texture(image, uv + vec2(0.0, -o.y * 2.0));
  sum += texture(image, uv + vec2(-o.x, -o.y)) * 2.0;
  color = sum / 12.0;
}
