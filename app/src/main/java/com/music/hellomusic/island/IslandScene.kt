package com.music.hellomusic.island

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils
import androidx.media3.common.Player
import com.music.hellomusic.data.settings.IslandCardStyle
import com.music.hellomusic.data.settings.IslandOpeningStyle
import com.music.hellomusic.data.settings.IslandWaveColor
import com.music.hellomusic.data.settings.IslandWaveStyle
import com.music.hellomusic.playback.audio.LevelMeter
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * What the island looks like at any instant, and how it moves from one to the next.
 * Everything is drawn straight to a hardware canvas with zero per-frame allocations.
 */
internal class IslandScene(
    private val density: Float,
    fontScale: Float,
    titleFace: Typeface?,
    bodyFace: Typeface?,
) {
    // ---- what to show ----

    var config: IslandConfig = IslandConfig()
        set(value) {
            if (field == value) return
            val textChanged = field.marqueeTitle != value.marqueeTitle || field.showLyrics != value.showLyrics
            field = value
            if (textChanged) fitText()
        }

    var layout: IslandLayout? = null
        set(value) {
            field = value
            fitText()
        }

    var playing = false
        set(value) {
            if (field == value) return
            field = value
            glyph.animateTo(if (value) 1f else 0f)
        }

    /** Sound is actually coming out, as opposed to a track still loading. */
    var sounding = false
    var canPrevious = true
    var canNext = true
    var liked = false
    var canLike = false
    var shuffled = false
    var repeatMode = Player.REPEAT_MODE_OFF
    var positionMs = 0L
    var durationMs = 0L
    /** Where a finger is holding the progress bar, 0 to 1, or null when none is. */
    var scrub: Float? = null
    /** The glass lens. Off, the same card is drawn with a plain highlight. */
    var glass = true
    var reduceMotion = false
    /** True when Clear glass + Android 12+ cross-window blur is active on a fully open card. */
    var clearBlurActive = false
    /** True when the open card window is sized tightly to [IslandLayout.expandedTight] (no outer blur margin). */
    var inTightCardWindow = false

    private var title = ""
    private var artist = ""
    private var lyric = ""
    private var titleFitted = ""
    private var artistFitted = ""
    private var lyricFitted = ""
    private var titleWidth = 0f
    private var art: IslandArt? = null
    private var previousArt: IslandArt? = null
    private var artBlend = 1f
    private var colourBlend = 1f

    // ---- how it is moving ----

    private val openX = IslandSpring()
    private val openY = IslandSpring()
    private val appear = IslandSpring(stiffness = 260f, dampingRatio = 0.72f)
    private val press = IslandSpring(stiffness = 700f, dampingRatio = 0.55f)
    private val glyph = IslandSpring(stiffness = 600f, dampingRatio = 0.8f)
    private val scrubbing = IslandSpring(stiffness = 500f, dampingRatio = 0.9f)
    private val buttonPress = Array(6) { IslandSpring(stiffness = 800f, dampingRatio = 0.6f) }
    private val bars = FloatArray(LevelMeter.BANDS)
    private val heard = FloatArray(LevelMeter.BANDS)
    private val flow = IslandFlow()
    private var seconds = 0f

    /** The body of the open or opening card, in screen pixels. Valid after [draw]. */
    val body = RectF()
    var bodyRadius = 0f
        private set

    /** 0 closed, 1 open; what the window's shadow follows. */
    val openness: Float get() = openX.value.coerceIn(0f, 1f)
    val isClosed: Boolean get() = openX.settled && openY.settled && openX.value == 0f && openY.value == 0f
    val isSettledOpen: Boolean
        get() = openX.settled && openY.settled && abs(openX.value - 1f) < 0.01f && abs(openY.value - 1f) < 0.01f
    val isGone: Boolean get() = appear.settled && appear.value == 0f

    fun setTrack(title: String, artist: String) {
        if (title == this.title && artist == this.artist) return
        this.title = title
        this.artist = artist
        fitText()
    }

    fun setLyric(line: String) {
        if (line == this.lyric) return
        this.lyric = line
        fitText()
    }

    fun setArt(next: IslandArt?) {
        if (next === art) return
        previousArt = art
        art = next
        artBlend = if (reduceMotion || appear.value == 0f) 1f else 0f
        colourBlend = artBlend
    }

    fun show() = move(appear, 1f)

    fun hide() {
        close()
        press.animateTo(0f)
        move(appear, 0f)
    }

    fun open() {
        if (config.openingStyle == IslandOpeningStyle.SMOOTH) {
            openX.tune(stiffness = 340f, dampingRatio = 1f)
            openY.tune(stiffness = 340f, dampingRatio = 1f)
        } else {
            openX.tune(stiffness = 300f, dampingRatio = 0.74f)
            openY.tune(stiffness = 235f, dampingRatio = 0.72f)
        }
        press.animateTo(0f)
        move(openX, 1f)
        move(openY, 1f)
    }

    fun close() {
        openX.tune(stiffness = 300f, dampingRatio = 1f)
        openY.tune(stiffness = 380f, dampingRatio = 1f)
        move(openX, 0f)
        move(openY, 0f)
    }

    fun closeNow() {
        openX.snapTo(0f)
        openY.snapTo(0f)
    }

    fun setPressed(down: Boolean) = move(press, if (down) 1f else 0f)

    fun setButtonPressed(index: Int, down: Boolean) {
        if (index in buttonPress.indices) move(buttonPress[index], if (down) 1f else 0f)
    }

    private fun move(spring: IslandSpring, target: Float) {
        if (reduceMotion) spring.snapTo(target) else spring.animateTo(target)
    }

    /** Moves everything on by [dt] seconds. True while something other than the waveform is moving. */
    fun step(dt: Float): Boolean {
        seconds += dt
        var moving = openX.step(dt)
        moving = openY.step(dt) or moving
        moving = appear.step(dt) or moving
        moving = press.step(dt) or moving
        moving = glyph.step(dt) or moving
        scrubbing.animateTo(if (scrub != null) 1f else 0f)
        moving = scrubbing.step(dt) or moving
        for (spring in buttonPress) moving = spring.step(dt) or moving
        if (artBlend < 1f) {
            artBlend = min(1f, artBlend + dt / ART_FADE_SECONDS)
            moving = true
        }
        if (colourBlend < 1f) {
            colourBlend = min(1f, colourBlend + dt / COLOUR_FADE_SECONDS)
            if (colourBlend == 1f) previousArt = null
            moving = true
        }
        moving = stepBars(dt) or moving
        if (isClosed && config.cardStyle != IslandCardStyle.CLEAR_GLASS) {
            flow.rewindIfLong()
        } else if (!reduceMotion) {
            val flowTick = flow.step(
                dt = dt,
                sounding = sounding,
                bass = bars[BASS_BAR],
                enabled = config.bgAnimation,
                speed = config.bgSpeed,
                bassReact = config.bassReact,
            )
            if (!isClosed) moving = flowTick or moving
        }
        if (!isClosed && config.marqueeTitle && titleWidth > (layout?.text?.width ?: Float.MAX_VALUE) && !reduceMotion) {
            moving = true
        }
        return moving
    }

    private fun stepBars(dt: Float): Boolean {
        val live = sounding && !reduceMotion && LevelMeter.read(heard)
        var falling = false
        for (i in bars.indices) {
            val target = when {
                !sounding -> 0f
                config.waveStyle == IslandWaveStyle.DOTS -> STILL_BARS[i] * 0.45f
                reduceMotion -> STILL_BARS[i]
                live -> heard[BAND_OF_BAR[i]]
                else -> 0.42f + 0.26f * sin(seconds * (4.1f + i * 0.83f) + i * 1.7f) +
                    0.20f * sin(seconds * (7.3f - i * 0.61f) + i * 2.9f)
            }
            val time = if (target > bars[i]) ATTACK_SECONDS else RELEASE_SECONDS
            bars[i] += (target - bars[i]) * (1f - exp(-dt / time))
            if (!sounding && bars[i] > 0.01f) falling = true
        }
        if (!sounding && !falling) bars.fill(0f)
        return falling
    }

    // ---- drawing (zero allocations) ----

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val picture = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val textScale = density * fontScale.coerceIn(0.85f, MAX_FONT_SCALE)
    private val titlePaint = textPaint(16f, titleFace ?: Typeface.DEFAULT_BOLD)
    private val artistPaint = textPaint(14f, bodyFace ?: Typeface.DEFAULT)
    private val lyricPaint = textPaint(12.5f, bodyFace ?: Typeface.DEFAULT)
    private val timePaint = textPaint(12f, bodyFace ?: Typeface.DEFAULT).apply { fontFeatureSettings = "tnum" }
    private val matrix = Matrix()
    private val rect = RectF()
    private val textClip = RectF()
    private val clip = Path()

    private val sheen = LinearGradient(
        0f, 0f, 0f, 1f,
        intArrayOf(0x1FFFFFFF, 0x00FFFFFF, 0x00000000, 0x33000000),
        floatArrayOf(0f, 0.45f, 0.6f, 1f),
        Shader.TileMode.CLAMP,
    )
    private val clearSheen = LinearGradient(
        0f, 0f, 0f, 1f,
        intArrayOf(0x42FFFFFF, 0x10FFFFFF, 0x05FFFFFF, 0x1E000000),
        floatArrayOf(0f, 0.42f, 0.65f, 1f),
        Shader.TileMode.CLAMP,
    )
    private val rim = LinearGradient(
        0f, 0f, 1f, 1f,
        intArrayOf(0x73FFFFFF, 0x14FFFFFF, 0x33FFFFFF),
        floatArrayOf(0f, 0.5f, 1f),
        Shader.TileMode.CLAMP,
    )
    private val lens: IslandGlass? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) IslandGlass.create() else null

    private fun textPaint(sp: Float, face: Typeface) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp * textScale
        typeface = face
        color = Color.WHITE
    }

    fun draw(canvas: Canvas, windowLeft: Float, windowTop: Float, pillOnly: Boolean) {
        val layout = layout ?: return
        val a = appear.value
        if (a <= 0.001f) return
        val x = if (pillOnly) 0f else openX.value
        val y = if (pillOnly) 0f else openY.value
        val t = x.coerceIn(0f, 1f)
        val pill = layout.compact
        val card = layout.expanded

        val grown = 1f + PRESS_GROWTH * press.value
        val pillWidth = mix(pill.height * SEED, pill.width, a) * grown
        val pillHeight = mix(pill.height * SEED, pill.height, min(a * 1.7f, max(1f, a))) * grown
        val tightCard = !pillOnly && inTightCardWindow
        val rawWidth = max(1f, mix(pillWidth, card.width, x))
        val rawHeight = max(1f, mix(pillHeight, card.height, y))
        val width = if (tightCard) min(rawWidth, card.width) else rawWidth
        val height = if (tightCard) min(rawHeight, card.height) else rawHeight
        val centreX = mix(pill.centerX, card.centerX, t)
        val startTop = if (tightCard) card.top else (pill.centerY - pillHeight / 2f)
        val rawTop = mix(startTop, card.top, y.coerceIn(0f, 1f))
        val top = if (tightCard) max(card.top, rawTop) else rawTop
        val left = centreX - width / 2f
        val radius = min(min(width, height) / 2f, mix(pill.height / 2f, layout.expandedRadius, y.coerceIn(0f, 1f)))
        if (!pillOnly) {
            body.set(left, top, left + width, top + height)
            bodyRadius = radius
        }

        canvas.save()
        canvas.translate(-windowLeft, -windowTop)

        val isClearStyle = config.cardStyle == IslandCardStyle.CLEAR_GLASS
        val colour = if (isClearStyle) a.coerceIn(0f, 1f) else ramp(0.10f, 0.75f, t)
        rect.set(left, top, left + width, top + height)
        if (!isClearStyle) {
            fill.shader = null
            fill.color = Color.BLACK
            fill.alpha = alpha(a * 5f)
            canvas.drawRoundRect(rect, radius, radius, fill)
        }

        if (colour > 0f) drawGlass(canvas, left, top, width, height, radius, colour, isClearStyle)

        clip.rewind()
        clip.addRoundRect(rect, radius, radius, Path.Direction.CW)
        canvas.clipPath(clip)

        val here = ramp(0.35f, 1f, a)
        val pillRise = (pillHeight - pill.height) / 2f
        drawArt(canvas, layout, left, top, pillRise, x, t, here)
        drawWave(canvas, layout, left + width, top, pillRise, x, t, here)

        val controls = ramp(0.5f, 0.95f, min(t, y.coerceIn(0f, 1f)))
        if (controls > 0f) {
            canvas.translate(left, top + (1f - controls) * CONTENT_RISE_DP * density)
            drawText(canvas, layout, ramp(0.86f, 1f, t))
            drawLyric(canvas, layout, controls)
            drawProgress(canvas, layout, width - card.width, controls)
            canvas.translate((width - card.width) / 2f, 0f)
            drawButtons(canvas, layout, controls)
        }
        canvas.restore()
    }

    private fun drawGlass(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        radius: Float,
        strength: Float,
        isClearGlass: Boolean,
    ) {
        val style = config.cardStyle
        if (style == IslandCardStyle.SOLID_BLACK) {
            rect.set(left, top, left + width, top + height)
            fill.shader = null
            fill.color = Color.BLACK
            fill.alpha = alpha(strength)
            canvas.drawRoundRect(rect, radius, radius, fill)
            drawEdgeRim(canvas, left, top, width, height, radius, strength * 0.25f)
            return
        }

        val current = art
        val old = previousArt
        val useAlbum = style == IslandCardStyle.ALBUM_COLOURS
        val colourStrength = when {
            useAlbum -> config.colourStrength
            isClearGlass -> (0.28f * config.colourStrength).coerceIn(0.08f, 0.45f)
            else -> 0.18f
        }
        val tintAlpha = when {
            useAlbum -> 0.40f
            isClearGlass -> 0.44f
            else -> 0.52f
        }

        if (!isClearGlass) {
            if (old != null && colourBlend < 1f && useAlbum) {
                drawBackdrop(canvas, old, left, top, width, height, radius, strength, colourStrength, tintAlpha, false)
            } else if (current == null || colourBlend < 1f || !useAlbum) {
                rect.set(left, top, left + width, top + height)
                fill.shader = null
                fill.color = DARK_GLASS_CARD
                fill.alpha = alpha(strength)
                canvas.drawRoundRect(rect, radius, radius, fill)
            }
        }

        if (current != null && (useAlbum || style == IslandCardStyle.DARK_GLASS || isClearGlass)) {
            val blend = if (useAlbum) ramp(0f, 1f, colourBlend) else 1f
            drawBackdrop(
                canvas, current, left, top, width, height, radius,
                strength * blend, colourStrength, tintAlpha, isClearGlass,
            )
        }

        val usedRuntimeShader = glass && lens != null && current != null &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        if (isClearGlass) {
            if (!usedRuntimeShader) {
                rect.set(left, top, left + width, top + height)
                fill.shader = null
                fill.color = CLEAR_GLASS_CARD
                fill.alpha = alpha(strength * (0.42f + 0.18f * (1f - config.brightness)))
                canvas.drawRoundRect(rect, radius, radius, fill)

                matrix.setScale(width, height)
                matrix.postTranslate(left, top)
                clearSheen.setLocalMatrix(matrix)
                fill.color = Color.WHITE
                fill.shader = clearSheen
                fill.alpha = alpha(strength)
                canvas.drawRoundRect(rect, radius, radius, fill)
                fill.shader = null
            }
            // Subtle outer contour + directional glass rim so clear glass reads cleanly on light & dark screens
            rect.set(left, top, left + width, top + height)
            line.shader = null
            line.color = Color.BLACK
            line.alpha = alpha(strength * 0.18f)
            line.strokeWidth = 0.75f * density
            val halfStroke = line.strokeWidth / 2f
            rect.inset(halfStroke, halfStroke)
            canvas.drawRoundRect(rect, max(0f, radius - halfStroke), max(0f, radius - halfStroke), line)
            drawEdgeRim(canvas, left, top, width, height, radius, strength * 0.65f)
            return
        }

        if (usedRuntimeShader) return

        // Non-RuntimeShader fallback (API < 33 or glassPerformance)
        rect.set(left, top, left + width, top + height)
        matrix.setScale(width, height)
        matrix.postTranslate(left, top)
        sheen.setLocalMatrix(matrix)
        fill.color = Color.BLACK
        fill.shader = sheen
        fill.alpha = alpha(strength * (0.65f + 0.35f * (1f - config.brightness)))
        canvas.drawRoundRect(rect, radius, radius, fill)
        fill.shader = null
        drawEdgeRim(canvas, left, top, width, height, radius, strength)
    }

    private fun drawEdgeRim(
        canvas: Canvas, left: Float, top: Float, width: Float, height: Float, radius: Float, strength: Float,
    ) {
        rect.set(left, top, left + width, top + height)
        matrix.setScale(width, height)
        matrix.postTranslate(left, top)
        rim.setLocalMatrix(matrix)
        line.shader = rim
        line.alpha = alpha(strength)
        line.strokeWidth = density
        rect.inset(density / 2f, density / 2f)
        canvas.drawRoundRect(rect, radius - density / 2f, radius - density / 2f, line)
        line.shader = null
        rect.set(left, top, left + width, top + height)
    }

    private fun drawBackdrop(
        canvas: Canvas,
        art: IslandArt,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        radius: Float,
        strength: Float,
        colourStrength: Float,
        tintAlpha: Float,
        isClearGlass: Boolean,
    ) {
        val shader = shaders.backdrop(art)
        rect.set(left, top, left + width, top + height)
        if (glass && lens != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            matrix.setScale(width / art.backdrop.width, height / art.backdrop.height)
            matrix.postTranslate(left, top)
            shader.setLocalMatrix(matrix)
            picture.shader = lens.shaderFor(
                body = rect,
                radius = radius,
                density = density,
                flow = flow,
                picture = shader,
                blurDp = config.glassBlurDp,
                refraction = config.refraction,
                brightness = config.brightness,
                colourStrength = colourStrength,
                tintAlpha = tintAlpha,
                isClearGlass = isClearGlass,
            )
            picture.alpha = alpha(strength)
            canvas.drawRoundRect(rect, radius, radius, picture)
        } else {
            stir(shader, art.backdrop, turn = flow.phase * 14f, reach = 0.18f, zoom = 1f)
            picture.alpha = alpha(strength * (0.28f + 0.34f * config.brightness) * colourStrength.coerceAtMost(1f))
            picture.shader = shader
            canvas.drawRoundRect(rect, radius, radius, picture)
            stir(shader, art.backdrop, turn = 160f - flow.phase * 19f, reach = -0.22f, zoom = 1.25f)
            picture.alpha = alpha(strength * 0.25f * colourStrength.coerceAtMost(1f))
            picture.shader = shader
            canvas.drawRoundRect(rect, radius, radius, picture)
            // Contrast floor so white text stays >= 4.5:1 even at max brightness.
            fill.shader = null
            fill.color = DARK_GLASS_CARD
            fill.alpha = alpha(strength * 0.56f)
            canvas.drawRoundRect(rect, radius, radius, fill)
        }
        picture.shader = null
    }

    private fun stir(shader: BitmapShader, bitmap: Bitmap, turn: Float, reach: Float, zoom: Float) {
        val zoomed = zoom * (1f + 0.05f * flow.swell)
        matrix.setTranslate(-bitmap.width / 2f, -bitmap.height / 2f)
        matrix.postScale(zoomed * rect.width() / bitmap.width, zoomed * rect.width() / bitmap.height)
        matrix.postRotate(turn)
        matrix.postTranslate(
            rect.centerX() + rect.width() * reach * sin(flow.phase * 0.8f),
            rect.centerY() + rect.height() * reach * 1.6f * sin(flow.phase * 0.6f + 1.2f),
        )
        shader.setLocalMatrix(matrix)
    }

    private fun drawArt(
        canvas: Canvas, layout: IslandLayout, bodyLeft: Float, bodyTop: Float, pillRise: Float,
        x: Float, t: Float, here: Float,
    ) {
        val from = layout.compactArt
        val to = layout.art
        val size = mix(from.width, to.width, x)
        val left = bodyLeft + mix(from.left, to.left, t)
        val top = bodyTop + mix(pillRise + from.top, to.top, t)
        val radius = mix(from.width * 0.34f, ART_RADIUS_DP * density, t)
        rect.set(left, top, left + size, top + size)
        val current = art
        val old = previousArt
        if (current == null || (old == null && artBlend < 1f)) drawBlankSleeve(canvas, radius, here)
        if (old != null && artBlend < 1f) drawCover(canvas, old, radius, here)
        if (current != null) drawCover(canvas, current, radius, here * artBlend)
    }

    private fun drawCover(canvas: Canvas, art: IslandArt, radius: Float, strength: Float) {
        val shader = shaders.cover(art)
        matrix.setScale(rect.width() / art.cover.width, rect.height() / art.cover.height)
        matrix.postTranslate(rect.left, rect.top)
        shader.setLocalMatrix(matrix)
        picture.shader = shader
        picture.alpha = alpha(strength)
        canvas.drawRoundRect(rect, radius, radius, picture)
        picture.shader = null
    }

    private fun drawBlankSleeve(canvas: Canvas, radius: Float, strength: Float) {
        fill.color = BLANK_SLEEVE
        fill.alpha = alpha(strength)
        canvas.drawRoundRect(rect, radius, radius, fill)
        drawGlyph(canvas, NOTE, rect.centerX(), rect.centerY(), rect.width() * 0.62f, 0.85f * strength, 1.6f)
    }

    private fun drawWave(
        canvas: Canvas, layout: IslandLayout, bodyRight: Float, bodyTop: Float, pillRise: Float,
        x: Float, t: Float, here: Float,
    ) {
        val from = layout.compactWave
        val to = layout.wave
        val width = mix(from.width, to.width, x)
        val height = mix(from.height * PILL_WAVE_HEIGHT, to.height, x)
        val centreX = bodyRight - mix(layout.compact.width - from.centerX, layout.expanded.width - to.centerX, t)
        val centreY = bodyTop + mix(pillRise + from.centerY, to.centerY, t)
        val count = bars.size
        val bar = width / (count + (count - 1) * BAR_GAP)
        fill.shader = null
        fill.color = if (config.waveColor == IslandWaveColor.WHITE) Color.WHITE else (art?.accent ?: IslandColors.NEUTRAL_ACCENT)
        fill.alpha = alpha(here)
        for (i in 0 until count) {
            val tall = if (config.waveStyle == IslandWaveStyle.DOTS) {
                bar * (1f + 0.55f * bars[i].coerceIn(0f, 1f))
            } else {
                max(bar, height * bars[i].coerceIn(0f, 1f))
            }
            val left = centreX - width / 2f + i * bar * (1f + BAR_GAP)
            canvas.drawRoundRect(left, centreY - tall / 2f, left + bar, centreY + tall / 2f, bar / 2f, bar / 2f, fill)
        }
    }

    private fun drawText(canvas: Canvas, layout: IslandLayout, strength: Float) {
        val box = layout.text
        val gap = TEXT_LINE_GAP_DP * density
        val titleHeight = titlePaint.descent() - titlePaint.ascent()
        val artistHeight = if (artistFitted.isEmpty()) 0f else artistPaint.descent() - artistPaint.ascent() + gap
        var y = box.centerY - (titleHeight + artistHeight) / 2f
        titlePaint.alpha = alpha(strength)

        if (config.marqueeTitle && titleWidth > box.width && !reduceMotion) {
            val marqueeGap = MARQUEE_GAP_DP * density
            val span = titleWidth + marqueeGap
            val cycleSec = span / (MARQUEE_SPEED_DP * density) + MARQUEE_PAUSE_SEC
            val mod = seconds % cycleSec
            val offset = if (mod > MARQUEE_PAUSE_SEC) (mod - MARQUEE_PAUSE_SEC) * MARQUEE_SPEED_DP * density else 0f
            textClip.set(box.left, box.top, box.right, box.bottom)
            canvas.save()
            canvas.clipRect(textClip)
            canvas.drawText(title, box.left - offset, y - titlePaint.ascent(), titlePaint)
            canvas.drawText(title, box.left - offset + span, y - titlePaint.ascent(), titlePaint)
            canvas.restore()
        } else {
            canvas.drawText(titleFitted, box.left, y - titlePaint.ascent(), titlePaint)
        }

        if (artistFitted.isEmpty()) return
        y += titleHeight + gap
        artistPaint.alpha = alpha(0.78f * strength)
        canvas.drawText(artistFitted, box.left, y - artistPaint.ascent(), artistPaint)
    }

    private fun drawLyric(canvas: Canvas, layout: IslandLayout, strength: Float) {
        val box = layout.lyric ?: return
        if (lyricFitted.isEmpty()) return
        lyricPaint.alpha = alpha(0.85f * strength)
        val baseline = box.centerY - (lyricPaint.ascent() + lyricPaint.descent()) / 2f
        canvas.drawText(lyricFitted, box.left, baseline, lyricPaint)
    }

    fun barSpan(layout: IslandLayout, into: RectF) {
        val box = layout.progress
        val times = timePaint.measureText(if (durationMs >= HOUR_MS) "-0:00:00" else "-00:00") + TIME_GAP_DP * density
        into.set(box.left + times, box.top, box.right - times, box.bottom)
    }

    private fun drawProgress(canvas: Canvas, layout: IslandLayout, stretch: Float, strength: Float) {
        barSpan(layout, rect)
        rect.right = max(rect.left, rect.right + stretch)
        val known = durationMs > 0L
        val done = if (!known) 0f else scrub ?: (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
        val shown = scrub?.let { (it * durationMs).toLong() } ?: positionMs
        val held = scrubbing.value.coerceIn(0f, 1f)
        val tall = mix(BAR_DP, BAR_HELD_DP, held) * density
        val top = rect.centerY() - tall / 2f
        val bottom = top + tall
        fill.shader = null
        fill.color = Color.WHITE
        fill.alpha = alpha(0.26f * strength)
        canvas.drawRoundRect(rect.left, top, rect.right, bottom, tall / 2f, tall / 2f, fill)
        if (done > 0f) {
            fill.alpha = alpha(0.95f * strength)
            val end = rect.left + max(tall, rect.width() * done)
            canvas.drawRoundRect(rect.left, top, end, bottom, tall / 2f, tall / 2f, fill)
        }

        refreshTimes(shown, known)
        timePaint.alpha = alpha(mix(0.72f, 1f, held) * strength)
        val baseline = rect.centerY() - (timePaint.ascent() + timePaint.descent()) / 2f
        canvas.drawText(elapsedText, layout.progress.left, baseline, timePaint)
        canvas.drawText(remainingText, layout.progress.right + stretch - remainingWidth, baseline, timePaint)
    }

    private var timesFor = -1L
    private var timesDuration = -1L
    private var elapsedText = ""
    private var remainingText = ""
    private var remainingWidth = 0f

    private fun refreshTimes(shownMs: Long, known: Boolean) {
        val second = shownMs / 1000L
        if (second == timesFor && durationMs == timesDuration) return
        timesFor = second
        timesDuration = durationMs
        elapsedText = formatIslandTime(shownMs)
        remainingText = if (known) "-" + formatIslandTime(durationMs / 1000L * 1000L - second * 1000L) else "--:--"
        remainingWidth = timePaint.measureText(remainingText)
    }

    private fun drawButtons(canvas: Canvas, layout: IslandLayout, strength: Float) {
        button(canvas, layout.previous, 0, if (canPrevious) strength else strength * DISABLED) { cx, cy, size, s ->
            drawGlyph(canvas, PREVIOUS, cx, cy, size, s, 2.4f)
        }
        button(canvas, layout.next, 2, if (canNext) strength else strength * DISABLED) { cx, cy, size, s ->
            drawGlyph(canvas, NEXT, cx, cy, size, s, 2.4f)
        }
        button(canvas, layout.play, 1, strength) { cx, cy, size, s ->
            val pause = glyph.value.coerceIn(0f, 1f)
            if (pause < 1f) drawGlyph(canvas, PLAY, cx, cy, size * 1.22f * mix(1f, 0.5f, pause), s * (1f - pause), 2.6f)
            if (pause > 0f) drawGlyph(canvas, PAUSE, cx, cy, size * 1.22f * mix(0.5f, 1f, pause), s * pause, 3.6f)
        }
        layout.like?.let { box ->
            val activeAlpha = if (!canLike) strength * DISABLED else if (liked) strength else strength * 0.68f
            val color = if (liked) LIKE_COLOR else Color.WHITE
            button(canvas, box, 3, activeAlpha) { cx, cy, _, s ->
                drawGlyph(canvas, HEART, cx, cy, SECONDARY_GLYPH_DP * density, s, 1.8f, color)
            }
        }
        layout.shuffle?.let { box ->
            val activeAlpha = if (shuffled) strength else strength * 0.55f
            val color = if (shuffled) (art?.accent ?: Color.WHITE) else Color.WHITE
            button(canvas, box, 4, activeAlpha) { cx, cy, _, s ->
                drawGlyph(canvas, SHUFFLE, cx, cy, SECONDARY_GLYPH_DP * density, s, 2.0f, color, fillOnly = false)
            }
        }
        layout.repeat?.let { box ->
            val active = repeatMode != Player.REPEAT_MODE_OFF
            val activeAlpha = if (active) strength else strength * 0.55f
            val color = if (active) (art?.accent ?: Color.WHITE) else Color.WHITE
            button(canvas, box, 5, activeAlpha) { cx, cy, _, s ->
                drawGlyph(canvas, REPEAT, cx, cy, SECONDARY_GLYPH_DP * density, s, 2.0f, color, fillOnly = false)
                if (repeatMode == Player.REPEAT_MODE_ONE) {
                    fill.shader = null
                    fill.color = color
                    fill.alpha = alpha(s)
                    canvas.drawCircle(cx, cy + 5.5f * density, 1.8f * density, fill)
                }
            }
        }
    }

    private inline fun button(
        canvas: Canvas, box: IslandRect, index: Int, strength: Float,
        mark: (centreX: Float, centreY: Float, size: Float, strength: Float) -> Unit,
    ) {
        val down = buttonPress[index].value
        if (down > 0.01f) {
            fill.shader = null
            fill.color = Color.WHITE
            fill.alpha = alpha(0.16f * down * strength)
            canvas.drawCircle(box.centerX, box.centerY, box.width / 2f * mix(0.8f, 1f, down.coerceIn(0f, 1f)), fill)
        }
        mark(box.centerX, box.centerY, GLYPH_DP * density * (1f - 0.12f * down), strength)
    }

    private fun drawGlyph(
        canvas: Canvas,
        path: Path,
        centreX: Float,
        centreY: Float,
        size: Float,
        strength: Float,
        stroke: Float,
        color: Int = Color.WHITE,
        fillOnly: Boolean = true,
    ) {
        canvas.save()
        canvas.translate(centreX, centreY)
        canvas.scale(size / 24f, size / 24f)
        canvas.translate(-12f, -12f)
        glyphPaint.color = color
        glyphPaint.alpha = alpha(strength)
        glyphPaint.strokeWidth = stroke
        glyphPaint.style = if (fillOnly) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
        canvas.drawPath(path, glyphPaint)
        canvas.restore()
    }

    private fun fitText() {
        val l = layout ?: return
        val width = l.text.width
        titleWidth = titlePaint.measureText(title)
        titleFitted = TextUtils.ellipsize(title, titlePaint, width, TextUtils.TruncateAt.END).toString()
        artistFitted = TextUtils.ellipsize(artist, artistPaint, width, TextUtils.TruncateAt.END).toString()
        lyricFitted = l.lyric?.let {
            TextUtils.ellipsize(lyric, lyricPaint, it.width, TextUtils.TruncateAt.END).toString()
        }.orEmpty()
    }

    private val shaders = object {
        private var covers = arrayOfNulls<Pair<IslandArt, BitmapShader>>(2)
        private var backdrops = arrayOfNulls<Pair<IslandArt, BitmapShader>>(2)

        fun cover(art: IslandArt) = find(covers, art) { smooth(it.cover, Shader.TileMode.CLAMP) }
        fun backdrop(art: IslandArt) = find(backdrops, art) { smooth(it.backdrop, Shader.TileMode.MIRROR) }

        private fun smooth(bitmap: Bitmap, edge: Shader.TileMode) =
            BitmapShader(bitmap, edge, edge).apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    filterMode = BitmapShader.FILTER_MODE_LINEAR
                }
            }

        private inline fun find(
            held: Array<Pair<IslandArt, BitmapShader>?>, art: IslandArt, make: (IslandArt) -> BitmapShader,
        ): BitmapShader {
            held.firstOrNull { it?.first === art }?.let { return it.second }
            val made = make(art)
            held[1] = held[0]
            held[0] = art to made
            return made
        }
    }

    private companion object {
        const val DARK_GLASS_CARD = 0xFF121212.toInt()
        const val CLEAR_GLASS_CARD = 0xFF1E222B.toInt()
        const val BLANK_SLEEVE = 0xFF3A3A3C.toInt()
        const val LIKE_COLOR = 0xFFFF375F.toInt()
        const val HOUR_MS = 3_600_000L

        const val SEED = 0.8f
        const val PRESS_GROWTH = 0.06f
        const val ART_RADIUS_DP = 14f
        const val CONTENT_RISE_DP = 8f
        const val TEXT_LINE_GAP_DP = 1f
        const val TIME_GAP_DP = 8f
        const val BAR_DP = 5f
        const val BAR_HELD_DP = 9f
        const val GLYPH_DP = 30f
        const val SECONDARY_GLYPH_DP = 20f
        const val BAR_GAP = 0.75f
        const val PILL_WAVE_HEIGHT = 0.78f
        const val DISABLED = 0.35f
        const val MAX_FONT_SCALE = 1.15f

        const val MARQUEE_GAP_DP = 36f
        const val MARQUEE_SPEED_DP = 28f
        const val MARQUEE_PAUSE_SEC = 1.4f

        const val ART_FADE_SECONDS = 0.28f
        const val COLOUR_FADE_SECONDS = 0.9f
        const val ATTACK_SECONDS = 0.035f
        const val RELEASE_SECONDS = 0.16f

        val BAND_OF_BAR = intArrayOf(3, 1, 0, 2, 4)
        const val BASS_BAR = 2
        val STILL_BARS = floatArrayOf(0.35f, 0.65f, 0.9f, 0.55f, 0.3f)

        val PLAY = path { moveTo(8.4f, 6.4f); lineTo(8.4f, 17.6f); lineTo(17.6f, 12f); close() }
        val PAUSE = path { moveTo(8.2f, 6.8f); lineTo(8.2f, 17.2f); moveTo(15.8f, 6.8f); lineTo(15.8f, 17.2f) }
        val NEXT = path {
            moveTo(3.2f, 7.8f); lineTo(3.2f, 16.2f); lineTo(9.9f, 12f); close()
            moveTo(12.9f, 7.8f); lineTo(12.9f, 16.2f); lineTo(19.6f, 12f); close()
        }
        val PREVIOUS = path {
            moveTo(20.8f, 7.8f); lineTo(20.8f, 16.2f); lineTo(14.1f, 12f); close()
            moveTo(11.1f, 7.8f); lineTo(11.1f, 16.2f); lineTo(4.4f, 12f); close()
        }
        val NOTE = path {
            addCircle(9f, 16.6f, 2.2f, Path.Direction.CW)
            moveTo(11.4f, 16.4f); lineTo(11.4f, 5.8f); lineTo(16.2f, 7.6f); lineTo(16.2f, 10f)
            lineTo(11.4f, 8.2f); close()
        }
        val HEART = path {
            moveTo(12f, 20.3f)
            cubicTo(12f, 20.3f, 4f, 15.1f, 4f, 9.2f)
            cubicTo(4f, 6.4f, 6.2f, 4.4f, 8.7f, 4.4f)
            cubicTo(10.3f, 4.4f, 11.4f, 5.2f, 12f, 6.4f)
            cubicTo(12.6f, 5.2f, 13.7f, 4.4f, 15.3f, 4.4f)
            cubicTo(17.8f, 4.4f, 20f, 6.4f, 20f, 9.2f)
            cubicTo(20f, 15.1f, 12f, 20.3f, 12f, 20.3f)
            close()
        }
        val SHUFFLE = path {
            moveTo(3f, 7f); lineTo(8f, 7f); lineTo(15f, 17f); lineTo(20.5f, 17f)
            moveTo(18f, 14.5f); lineTo(21f, 17f); lineTo(18f, 19.5f)
            moveTo(3f, 17f); lineTo(8f, 17f); lineTo(15f, 7f); lineTo(20.5f, 7f)
            moveTo(18f, 4.5f); lineTo(21f, 7f); lineTo(18f, 9.5f)
        }
        val REPEAT = path {
            moveTo(17f, 4f); lineTo(20f, 7f); lineTo(17f, 10f)
            moveTo(4f, 11f); lineTo(4f, 8.5f); quadTo(4f, 7f, 5.5f, 7f); lineTo(19.5f, 7f)
            moveTo(7f, 20f); lineTo(4f, 17f); lineTo(7f, 14f)
            moveTo(20f, 13f); lineTo(20f, 15.5f); quadTo(20f, 17f, 18.5f, 17f); lineTo(4.5f, 17f)
        }

        private inline fun path(draw: Path.() -> Unit) = Path().apply(draw)
        fun mix(from: Float, to: Float, t: Float) = from + (to - from) * t
        fun ramp(from: Float, to: Float, value: Float): Float {
            val t = ((value - from) / (to - from)).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }
        fun alpha(value: Float) = (value.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
    }
}

internal fun formatIslandTime(ms: Long): String {
    val total = ms.coerceAtLeast(0L) / 1000L
    val h = total / 3600
    val m = total / 60 % 60
    val s = total % 60
    fun two(v: Long) = if (v < 10) "0$v" else "$v"
    return if (h > 0) "$h:${two(m)}:${two(s)}" else "$m:${two(s)}"
}
