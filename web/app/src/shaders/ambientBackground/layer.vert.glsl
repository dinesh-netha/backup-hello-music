#version 300 es
in vec2 pos;
out vec2 uv;

uniform vec2 res;
uniform vec2 center;
uniform float size;
uniform float angle;

void main() {
  uv = pos * 0.5 + 0.5;
  float c = cos(angle);
  float s = sin(angle);
  vec2 px = center + mat2(c, s, -s, c) * (pos * size * 0.5);
  gl_Position = vec4(px / res * 2.0 - 1.0, 0.0, 1.0);
}
