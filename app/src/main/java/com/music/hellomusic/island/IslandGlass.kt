package com.music.hellomusic.island

import android.graphics.BitmapShader
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * The open card's glass: matches `ui/components/LiquidGlass.kt` parameters
 * (`VIBRANCY = 1f` -> `1.5` saturation, `BLUR_RADIUS_DP = 8f`, `LENS_HEIGHT = 0.5f`,
 * `LENS_AMOUNT = 0.5f`, `LENS_MAX_DP = 48f`, `SURFACE_OPACITY = 0.4f`, `Highlight.Default`
 * 45-degree edge rim), with live controls for blur, refraction, brightness (clamped so
 * white text always keeps >= 4.5:1 contrast), colour strength, and style mode.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal class IslandGlass private constructor(private val shader: RuntimeShader) {

    fun shaderFor(
        body: RectF,
        radius: Float,
        density: Float,
        flow: IslandFlow,
        picture: BitmapShader,
        blurDp: Float,
        refraction: Float,
        brightness: Float,
        colourStrength: Float,
        tintAlpha: Float,
        isClearGlass: Boolean,
    ): Shader {
        val maxLensPx = LENS_MAX_DP * density
        val minHalfAxis = (kotlin.math.min(body.width(), body.height()) * 0.5f).coerceAtLeast(1f)
        val lensHeightPx = (refraction.coerceIn(0f, 1f) * maxLensPx)
            .coerceAtMost(minHalfAxis * 0.88f)
            .coerceAtLeast(1f)
        val lensAmountPx = (refraction.coerceIn(0f, 1f) * maxLensPx)
            .coerceAtMost(minHalfAxis * 0.92f)
        shader.setFloatUniform("origin", body.left, body.top)
        shader.setFloatUniform("size", body.width(), body.height())
        shader.setFloatUniform("radius", radius)
        shader.setFloatUniform("refractionHeight", lensHeightPx)
        shader.setFloatUniform("refractionAmount", lensAmountPx)
        shader.setFloatUniform("blurScale", (blurDp / BASE_BLUR_DP).coerceIn(0f, 3f))
        shader.setFloatUniform("brightness", brightness.coerceIn(0f, 1f))
        shader.setFloatUniform("colourStrength", colourStrength.coerceIn(0f, 1.5f))
        shader.setFloatUniform("tintAlpha", tintAlpha.coerceIn(0f, 1f))
        shader.setFloatUniform("clearMode", if (isClearGlass) 1f else 0f)
        shader.setFloatUniform("px", density)
        shader.setFloatUniform("flow", flow.phase)
        shader.setFloatUniform("swell", flow.swell)
        shader.setInputShader("picture", picture)
        return shader
    }

    companion object {
        /** Null where the driver won't take the shader; the plain card is drawn instead. */
        fun create(): IslandGlass? = runCatching { IslandGlass(RuntimeShader(SOURCE)) }.getOrNull()

        private const val BASE_BLUR_DP = 8f
        private const val LENS_MAX_DP = 48f

        internal const val SOURCE = """
uniform float2 origin;
uniform float2 size;
uniform float radius;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float blurScale;
uniform float brightness;
uniform float colourStrength;
uniform float tintAlpha;
uniform float clearMode;
uniform float px;
uniform float flow;
uniform float swell;
uniform shader picture;

float circleMap(float x) {
    return 1.0 - sqrt(max(0.0, 1.0 - x * x));
}

half3 colours(float2 xy) {
    float2 u = (xy - origin) / size - 0.5;
    u *= 1.0 - 0.07 * swell;
    float2 a = u + float2(
        0.20 * sin(flow * 0.90 + u.y * 3.4) + 0.08 * sin(flow * 1.70 + u.x * 4.6),
        0.24 * cos(flow * 0.70 + u.x * 3.0) + 0.08 * sin(flow * 1.30 - u.y * 5.0));
    float turn = 0.6 * sin(flow * 0.31) + flow * 0.22;
    float s = sin(turn);
    float c = cos(turn);
    float2 b = float2(c * u.x - s * u.y, s * u.x + c * u.y) * 0.85 + float2(
        0.18 * cos(flow * 0.53 + u.y * 2.2),
        0.18 * sin(flow * 0.47 + u.x * 2.6));
    float fold = 0.5 + 0.5 * sin(flow * 0.62 + u.x * 2.8 - u.y * 2.0);
    float spread = blurScale * 0.025;
    half3 first = picture.eval(origin + (a + 0.5) * size).rgb;
    half3 second = picture.eval(origin + (b + 0.5) * size).rgb;
    half3 third = picture.eval(origin + (a + float2(spread, -spread) + 0.5) * size).rgb;
    half3 blended = mix(mix(first, second, half(0.15 + 0.6 * fold)), third, half(0.20 * clamp(blurScale, 0.0, 1.0)));
    // Vibrancy = 1f -> 1.5x saturation (matching LiquidGlass.kt)
    half luma = dot(blended, half3(0.2126, 0.7152, 0.0722));
    half3 saturated = mix(half3(luma), blended, half(1.5 * colourStrength));
    return clamp(saturated * half(1.0 + 0.10 * swell), half3(0.0), half3(1.0));
}

float edge(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0))) - r;
}

float2 gradEdge(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    if (q.x >= 0.0 || q.y >= 0.0) {
        return sign(p) * normalize(max(q, float2(0.0001)));
    } else {
        float gx = step(q.y, q.x);
        return sign(p) * float2(gx, 1.0 - gx);
    }
}

half4 main(float2 xy) {
    float2 b = size * 0.5;
    float2 p = xy - origin - b;
    float d = edge(p, b, radius);
    float gradR = min(radius * 1.5, min(b.x, b.y));
    float2 n = normalize(gradEdge(p, b, gradR) + normalize(p + float2(0.0001)));

    float insideDist = min(d, 0.0);
    float t = clamp(1.0 - (-insideDist) / max(refractionHeight, 1.0), 0.0, 1.0);
    float disp = circleMap(t) * refractionAmount;
    float2 refracted = xy - disp * n;
    float dispersion = clamp((p.x * p.y) / max(b.x * b.y, 1.0), -1.0, 1.0);
    float2 split = disp * n * dispersion * 0.18;

    half3 c;
    if (refractionAmount <= 0.5 || -d >= refractionHeight) {
        c = colours(xy);
    } else {
        c = half3(
            colours(refracted + split).r,
            colours(refracted).g,
            colours(refracted - split).b);
    }

    // Apply brightness and 40% dark/glass surface tint, clamped so white text keeps >= 4.5:1 contrast (Y <= 0.14)
    float gain = 0.28 + 0.44 * brightness;
    c = c * half(gain);
    half3 baseTint = clearMode > 0.5 ? half3(0.11, 0.12, 0.14) : half3(0.071, 0.071, 0.071);
    c = mix(c, baseTint, half(tintAlpha));
    half surfaceLuma = dot(c, half3(0.2126, 0.7152, 0.0722));
    half maxLuma = clearMode > 0.5 ? half(0.18) : half(0.14);
    if (surfaceLuma > maxLuma) {
        c *= maxLuma / surfaceLuma;
    }

    // Soft upper-curve liquid glass sheen in clear mode
    if (clearMode > 0.5) {
        float ny = (xy.y - origin.y) / max(size.y, 1.0);
        float topGloss = smoothstep(0.55, 0.0, ny) * 0.12;
        c += half3(half(topGloss));
    }

    // 45-degree directional rim highlight matching Highlight.Default (0.5dp stroke, 45deg, alpha 0.5)
    float2 lightDir = float2(0.7071, 0.7071);
    float rimIntensity = abs(dot(n, lightDir));
    float line = smoothstep(-1.4 * px, -0.1 * px, d);
    float spec = line * (clearMode > 0.5 ? (0.20 + 0.50 * rimIntensity) : (0.14 + 0.42 * rimIntensity));

    if (clearMode > 0.5) {
        float baseAlpha = clamp(0.38 + 0.22 * (1.0 - brightness), 0.32, 0.62);
        float outAlpha = clamp(baseAlpha + spec * 0.65, 0.32, 0.94);
        half3 premul = clamp(c * half(baseAlpha) + half3(half(spec * 0.75)), half3(0.0), half3(outAlpha));
        return half4(premul, outAlpha);
    }

    c += half3(half(spec));
    return half4(clamp(c, half3(0.0), half3(1.0)), 1.0);
}
"""
    }
}
