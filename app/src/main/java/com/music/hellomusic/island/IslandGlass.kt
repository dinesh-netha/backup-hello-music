package com.music.hellomusic.island

import android.graphics.BitmapShader
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * The open card's glass: the blurred cover seen through a thick, rounded slab.
 *
 * One pass on the GPU. Near the edge the picture is bent inwards the way a
 * lens's rim bends it, with the colours splitting very slightly, and the rim
 * itself catches a light from the upper left. Further in it is the picture
 * as it is, so the text has an even surface to sit on.
 *
 * It refracts the cover, not the app underneath: Android does not let one app's
 * window read another's pixels.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal class IslandGlass private constructor(private val shader: RuntimeShader) {

    fun shaderFor(body: RectF, radius: Float, density: Float, picture: BitmapShader): Shader {
        shader.setFloatUniform("origin", body.left, body.top)
        shader.setFloatUniform("size", body.width(), body.height())
        shader.setFloatUniform("radius", radius)
        shader.setFloatUniform("rim", RIM_DP * density)
        shader.setFloatUniform("px", density)
        shader.setInputShader("picture", picture)
        return shader
    }

    companion object {
        /** Null where the driver won't take the shader; the plain card is drawn instead. */
        fun create(): IslandGlass? = runCatching { IslandGlass(RuntimeShader(SOURCE)) }.getOrNull()

        private const val RIM_DP = 22f

        internal const val SOURCE = """
uniform float2 origin;
uniform float2 size;
uniform float radius;
uniform float rim;
uniform float px;
uniform shader picture;

float edge(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0))) - r;
}

half4 main(float2 xy) {
    float2 b = size * 0.5;
    float2 p = xy - origin - b;
    float d = edge(p, b, radius);
    float2 g = float2(
        edge(p + float2(1.0, 0.0), b, radius) - edge(p - float2(1.0, 0.0), b, radius),
        edge(p + float2(0.0, 1.0), b, radius) - edge(p - float2(0.0, 1.0), b, radius));
    float2 n = g / max(length(g), 0.0001);
    float t = clamp(1.0 + d / rim, 0.0, 1.0);
    float bend = t * t * t;
    float2 push = n * bend * rim * 2.4;
    float2 split = n * bend * px * 3.0;
    half3 c = half3(
        picture.eval(xy - push - split).r,
        picture.eval(xy - push).g,
        picture.eval(xy - push + split).b);
    float light = dot(n, float2(-0.55, -0.835));
    float line = smoothstep(-1.5 * px, -0.2 * px, d);
    float glow = bend * 0.10 * max(light, 0.0);
    float spec = line * (0.10 + 0.46 * pow(max(light, 0.0), 1.5) + 0.22 * pow(max(-light, 0.0), 2.0));
    float sheen = 0.05 * (1.0 - smoothstep(0.0, 0.55, (p.y + b.y) / size.y));
    c += half3(half(spec + glow + sheen));
    return half4(clamp(c, half3(0.0), half3(1.0)), 1.0);
}
"""
    }
}
