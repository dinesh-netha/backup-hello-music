package com.music.hellomusic.island

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * The island's colours, taken from a thumbnail of the cover.
 *
 * Works on a few hundred pixels as plain ints: the card's background is that
 * thumbnail blurred and darkened, so it carries the sleeve's own arrangement of
 * colours rather than one flat average, and stretching it over the card costs
 * the GPU a single texture.
 */
internal object IslandColors {

    /** What the waveform and the progress bar are drawn in when the cover offers nothing better. */
    const val NEUTRAL_ACCENT = 0xFFFFFFFF.toInt()

    /**
     * Blurs [pixels] and brings them down until white text reads on every part.
     * The whole picture is scaled together, so a bright sleeve stays a picture
     * instead of being clipped to a flat grey.
     */
    fun backdrop(pixels: IntArray, width: Int, height: Int): IntArray {
        require(pixels.size == width * height) { "${pixels.size} pixels for $width x $height" }
        val blurred = blur(blur(pixels, width, height), width, height)
        val brightest = blurred.maxOfOrNull(::luminance) ?: 0f
        val scale = if (brightest > MAX_LUMINANCE) {
            // Luminance is linear light and the channels are not.
            (MAX_LUMINANCE / brightest).pow(1 / 2.2f)
        } else {
            1f
        }
        return IntArray(blurred.size) { i ->
            val c = saturate(blurred[i], SATURATION)
            argb(
                (red(c) * scale).toInt(),
                (green(c) * scale).toInt(),
                (blue(c) * scale).toInt(),
            )
        }
    }

    /** The cover's most vivid colour, lifted until it is legible on black. White for a grey sleeve. */
    fun accent(pixels: IntArray): Int {
        var best = 0
        var bestScore = 0f
        for (c in pixels) {
            val hi = max(red(c), max(green(c), blue(c)))
            val lo = min(red(c), min(green(c), blue(c)))
            if (hi == 0) continue
            val saturation = (hi - lo) / hi.toFloat()
            val score = saturation * saturation * (hi / 255f)
            if (score > bestScore) {
                bestScore = score
                best = c
            }
        }
        if (bestScore < MIN_ACCENT_SCORE) return NEUTRAL_ACCENT
        val hi = max(red(best), max(green(best), blue(best))).coerceAtLeast(1)
        var r = red(best) * 255f / hi
        var g = green(best) * 255f / hi
        var b = blue(best) * 255f / hi
        // Pure blue at full value is still dark to the eye: mix towards white
        // until the colour carries on a black pill.
        repeat(MAX_LIFTS) {
            if (luminance(argb(r.toInt(), g.toInt(), b.toInt())) >= MIN_ACCENT_LUMINANCE) return@repeat
            r += (255f - r) * LIFT
            g += (255f - g) * LIFT
            b += (255f - b) * LIFT
        }
        return argb(r.toInt(), g.toInt(), b.toInt())
    }

    fun luminance(c: Int): Float {
        fun linear(v: Int) = (v / 255f).pow(2.2f)
        return 0.2126f * linear(red(c)) + 0.7152f * linear(green(c)) + 0.0722f * linear(blue(c))
    }

    /** A separable box blur, clamped at the edges. */
    private fun blur(source: IntArray, width: Int, height: Int): IntArray {
        val radius = max(1, width / BLUR_DIVISOR)
        val across = pass(source, width, height, radius, horizontal = true)
        return pass(across, width, height, radius, horizontal = false)
    }

    private fun pass(source: IntArray, width: Int, height: Int, radius: Int, horizontal: Boolean): IntArray {
        val out = IntArray(source.size)
        val count = 2 * radius + 1
        for (y in 0 until height) for (x in 0 until width) {
            var r = 0
            var g = 0
            var b = 0
            for (d in -radius..radius) {
                val c = if (horizontal) {
                    source[y * width + (x + d).coerceIn(0, width - 1)]
                } else {
                    source[(y + d).coerceIn(0, height - 1) * width + x]
                }
                r += red(c)
                g += green(c)
                b += blue(c)
            }
            out[y * width + x] = argb(r / count, g / count, b / count)
        }
        return out
    }

    private fun saturate(c: Int, amount: Float): Int {
        val grey = 0.299f * red(c) + 0.587f * green(c) + 0.114f * blue(c)
        fun push(v: Int) = (grey + (v - grey) * amount).toInt()
        return argb(push(red(c)), push(green(c)), push(blue(c)))
    }

    private fun red(c: Int) = (c shr 16) and 0xFF
    private fun green(c: Int) = (c shr 8) and 0xFF
    private fun blue(c: Int) = c and 0xFF
    private fun argb(r: Int, g: Int, b: Int) =
        (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    private const val BLUR_DIVISOR = 8
    private const val SATURATION = 1.35f
    /** White text on this is a contrast ratio of about 7:1. */
    private const val MAX_LUMINANCE = 0.10f
    private const val MIN_ACCENT_SCORE = 0.06f
    private const val MIN_ACCENT_LUMINANCE = 0.28f
    private const val LIFT = 0.12f
    private const val MAX_LIFTS = 12
}
