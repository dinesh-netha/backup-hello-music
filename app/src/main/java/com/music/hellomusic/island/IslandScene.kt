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
import com.music.hellomusic.playback.audio.LevelMeter
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * What the island looks like at any instant, and how it moves from one to the next.
 *
 * There is one scene and two windows onto it ([IslandOverlay]): a small one that
 * is there for as long as the music is, and a large one that exists only while
 * the card is open. Both draw from here in screen coordinates, so at the moment
 * one takes over from the other they are showing the same picture.
 *
 * Opening is not a cross-fade between two layouts. The body is one rounded
 * rectangle on two springs, sideways slightly ahead of downwards, and the cover
 * and the waveform are carried from their places in the pill to their places on
 * the card, whose colours then flow with the music ([IslandFlow]).
 * Everything is drawn straight to a hardware canvas, so a frame costs
 * a handful of GPU primitives and allocates nothing.
 */
internal class IslandScene(
    private val density: Float,
    fontScale: Float,
    titleFace: Typeface?,
    bodyFace: Typeface?,
) {
    // ---- what to show ----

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
    var positionMs = 0L
    var durationMs = 0L
    /** Where a finger is holding the progress bar, 0 to 1, or null when none is. */
    var scrub: Float? = null
    /** The glass lens. Off, the same card is drawn with a plain highlight. */
    var glass = true
    var reduceMotion = false

    private var title = ""
    private var artist = ""
    private var titleFitted = ""
    private var artistFitted = ""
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
    private val buttonPress = Array(3) { IslandSpring(stiffness = 800f, dampingRatio = 0.6f) }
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
    val isGone: Boolean get() = appear.settled && appear.value == 0f

    fun setTrack(title: String, artist: String) {
        if (title == this.title && artist == this.artist) return
        this.title = title
        this.artist = artist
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
        // Sideways first, then down: the pill appears to pour out of the lens.
        openX.tune(stiffness = 300f, dampingRatio = 0.74f)
        openY.tune(stiffness = 235f, dampingRatio = 0.72f)
        press.animateTo(0f)
        move(openX, 1f)
        move(openY, 1f)
    }

    fun close() {
        // No bounce on the way in. It ends exactly on the pill, which is waiting
        // underneath in its own window.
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

    fun setButtonPressed(index: Int, down: Boolean) = move(buttonPress[index], if (down) 1f else 0f)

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
        // The card takes on the next song's colours more slowly than its picture,
        // so they wash over it instead of switching.
        if (colourBlend < 1f) {
            colourBlend = min(1f, colourBlend + dt / COLOUR_FADE_SECONDS)
            if (colourBlend == 1f) previousArt = null
            moving = true
        }
        moving = stepBars(dt) or moving
        if (isClosed) flow.rewindIfLong() else if (!reduceMotion) moving = flow.step(dt, sounding, bars[BASS_BAR]) or moving
        return moving
    }

    /**
     * The waveform follows what is being heard ([LevelMeter]) where the app can
     * hear it, and otherwise (Cast, the watch, bit-perfect USB) moves on its own
     * for as long as there is sound. Paused or still loading, it rests as a row
     * of dots. True while the bars are still falling to that.
     */
    private fun stepBars(dt: Float): Boolean {
        val live = sounding && !reduceMotion && LevelMeter.read(heard)
        var falling = false
        for (i in bars.indices) {
            val target = when {
                !sounding -> 0f
                reduceMotion -> STILL_BARS[i]
                live -> heard[BAND_OF_BAR[i]]
                else -> 0.42f + 0.26f * sin(seconds * (4.1f + i * 0.83f) + i * 1.7f) +
                    0.20f * sin(seconds * (7.3f - i * 0.61f) + i * 2.9f)
            }
            // Up fast and down slowly, like a level meter: the eye reads the
            // rise as the beat and would read an equally fast fall as flicker.
            val time = if (target > bars[i]) ATTACK_SECONDS else RELEASE_SECONDS
            bars[i] += (target - bars[i]) * (1f - exp(-dt / time))
            if (!sounding && bars[i] > 0.01f) falling = true
        }
        if (!sounding && !falling) bars.fill(0f)
        return falling
    }

    // ---- drawing ----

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
    private val timePaint = textPaint(12f, bodyFace ?: Typeface.DEFAULT).apply { fontFeatureSettings = "tnum" }
    private val matrix = Matrix()
    private val rect = RectF()
    private val clip = Path()

    // One unit tall, stretched over the body by a matrix, so no gradient is
    // ever rebuilt while the body is changing size.
    private val sheen = LinearGradient(
        0f, 0f, 0f, 1f,
        intArrayOf(0x1FFFFFFF, 0x00FFFFFF, 0x00000000, 0x33000000),
        floatArrayOf(0f, 0.45f, 0.6f, 1f),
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

    /**
     * Draws the island into a window whose top left corner is at
     * ([windowLeft], [windowTop]) on the screen. [pillOnly] is the small
     * window's view: the resting pill, whatever the card above it is doing.
     */
    fun draw(canvas: Canvas, windowLeft: Float, windowTop: Float, pillOnly: Boolean) {
        val layout = layout ?: return
        val a = appear.value
        if (a <= 0.001f) return
        val x = if (pillOnly) 0f else openX.value
        val y = if (pillOnly) 0f else openY.value
        val t = x.coerceIn(0f, 1f)
        val pill = layout.compact
        val card = layout.expanded

        // The pill grows out of a dot the size of the lens.
        val grown = 1f + PRESS_GROWTH * press.value
        val pillWidth = mix(pill.height * SEED, pill.width, a) * grown
        val pillHeight = mix(pill.height * SEED, pill.height, min(a * 1.7f, max(1f, a))) * grown
        val width = max(1f, mix(pillWidth, card.width, x))
        val height = max(1f, mix(pillHeight, card.height, y))
        val centreX = mix(pill.centerX, card.centerX, t)
        val top = mix(pill.centerY - pillHeight / 2f, card.top, y.coerceIn(0f, 1f))
        val left = centreX - width / 2f
        val radius = min(min(width, height) / 2f, mix(pill.height / 2f, layout.expandedRadius, y.coerceIn(0f, 1f)))
        if (!pillOnly) {
            body.set(left, top, left + width, top + height)
            bodyRadius = radius
        }

        canvas.save()
        canvas.translate(-windowLeft, -windowTop)

        // Solid black under everything: at rest the pill has to be one with the
        // camera, and the card must be opaque before its colours arrive.
        rect.set(left, top, left + width, top + height)
        fill.shader = null
        fill.color = Color.BLACK
        fill.alpha = alpha(a * 5f)
        canvas.drawRoundRect(rect, radius, radius, fill)

        val colour = ramp(0.10f, 0.75f, t)
        if (colour > 0f) drawGlass(canvas, left, top, width, height, radius, colour)

        clip.rewind()
        clip.addRoundRect(rect, radius, radius, Path.Direction.CW)
        canvas.clipPath(clip)

        val here = ramp(0.35f, 1f, a)
        // What is on the left rides the body's left edge, what is on the right
        // its right edge, and the buttons its middle, so nothing slides out from
        // under the edge while the body is still catching up.
        val pillRise = (pillHeight - pill.height) / 2f
        drawArt(canvas, layout, left, top, pillRise, x, t, here)
        drawWave(canvas, layout, left + width, top, pillRise, x, t, here)

        val controls = ramp(0.5f, 0.95f, min(t, y.coerceIn(0f, 1f)))
        if (controls > 0f) {
            canvas.translate(left, top + (1f - controls) * CONTENT_RISE_DP * density)
            // Last of all: until the body is nearly full width, a long title
            // would run underneath the waveform.
            drawText(canvas, layout, ramp(0.86f, 1f, t))
            drawProgress(canvas, layout, width - card.width, controls)
            canvas.translate((width - card.width) / 2f, 0f)
            drawButtons(canvas, layout, controls)
        }
        canvas.restore()
    }

    private fun drawGlass(
        canvas: Canvas, left: Float, top: Float, width: Float, height: Float, radius: Float, strength: Float,
    ) {
        val current = art
        val old = previousArt
        if (old != null && colourBlend < 1f) {
            drawBackdrop(canvas, old, left, top, width, height, radius, strength)
        } else if (current == null || colourBlend < 1f) {
            rect.set(left, top, left + width, top + height)
            fill.color = PLAIN_CARD
            fill.alpha = alpha(strength)
            canvas.drawRoundRect(rect, radius, radius, fill)
        }
        if (current != null) drawBackdrop(canvas, current, left, top, width, height, radius, strength * ramp(0f, 1f, colourBlend))
        if (glass && lens != null && current != null) return

        // Where the lens can't run, a highlight along the top and the rim still
        // gives the card a lit edge.
        rect.set(left, top, left + width, top + height)
        matrix.setScale(width, height)
        matrix.postTranslate(left, top)
        sheen.setLocalMatrix(matrix)
        fill.color = Color.BLACK
        fill.shader = sheen
        fill.alpha = alpha(strength)
        canvas.drawRoundRect(rect, radius, radius, fill)
        fill.shader = null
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
        canvas: Canvas, art: IslandArt, left: Float, top: Float, width: Float, height: Float, radius: Float, strength: Float,
    ) {
        val shader = shaders.backdrop(art)
        rect.set(left, top, left + width, top + height)
        if (glass && lens != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            matrix.setScale(width / art.backdrop.width, height / art.backdrop.height)
            matrix.postTranslate(left, top)
            shader.setLocalMatrix(matrix)
            picture.shader = lens.shaderFor(rect, radius, density, flow, shader)
            picture.alpha = alpha(strength)
            canvas.drawRoundRect(rect, radius, radius, picture)
        } else {
            // The same idea without a shader: the picture turning slowly one way,
            // and a fainter copy of it turning the other way on top.
            stir(shader, art.backdrop, turn = flow.phase * 14f, reach = 0.18f, zoom = 1f)
            picture.alpha = alpha(strength)
            picture.shader = shader
            canvas.drawRoundRect(rect, radius, radius, picture)
            stir(shader, art.backdrop, turn = 160f - flow.phase * 19f, reach = -0.22f, zoom = 1.25f)
            picture.alpha = alpha(strength * 0.5f)
            picture.shader = shader
            canvas.drawRoundRect(rect, radius, radius, picture)
        }
        picture.shader = null
    }

    /** Lays [bitmap] over [rect], turned by [turn] degrees and wandering about its middle. */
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
        // A disc in the pill would leave its round end looking hollow; a squarer
        // picture on the card is what a record sleeve is.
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

    /** A quaver on grey, for a track with no cover or one still on its way. */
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
        fill.color = art?.accent ?: IslandColors.NEUTRAL_ACCENT
        fill.alpha = alpha(here)
        for (i in 0 until count) {
            // Never shorter than it is wide: at rest the waveform is a row of dots.
            val tall = max(bar, height * bars[i].coerceIn(0f, 1f))
            val left = centreX - width / 2f + i * bar * (1f + BAR_GAP)
            canvas.drawRoundRect(left, centreY - tall / 2f, left + bar, centreY + tall / 2f, bar / 2f, bar / 2f, fill)
        }
    }

    private fun drawText(canvas: Canvas, layout: IslandLayout, strength: Float) {
        val box = layout.text
        // With no artist the title takes the middle of the row to itself.
        val gap = TEXT_LINE_GAP_DP * density
        val titleHeight = titlePaint.descent() - titlePaint.ascent()
        val artistHeight = if (artistFitted.isEmpty()) 0f else artistPaint.descent() - artistPaint.ascent() + gap
        var y = box.centerY - (titleHeight + artistHeight) / 2f
        titlePaint.alpha = alpha(strength)
        canvas.drawText(titleFitted, box.left, y - titlePaint.ascent(), titlePaint)
        if (artistFitted.isEmpty()) return
        y += titleHeight + gap
        artistPaint.alpha = alpha(0.72f * strength)
        canvas.drawText(artistFitted, box.left, y - artistPaint.ascent(), artistPaint)
    }

    /** The bar's own span on the card, between the two times. The touch target reads it too. */
    fun barSpan(layout: IslandLayout, into: RectF) {
        val box = layout.progress
        val times = timePaint.measureText(if (durationMs >= HOUR_MS) "-0:00:00" else "-00:00") + TIME_GAP_DP * density
        into.set(box.left + times, box.top, box.right - times, box.bottom)
    }

    /** [stretch] is how much wider than the settled card the body is just now. The bar takes it up. */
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
        fill.color = Color.WHITE
        fill.alpha = alpha(0.26f * strength)
        canvas.drawRoundRect(rect.left, top, rect.right, bottom, tall / 2f, tall / 2f, fill)
        if (done > 0f) {
            fill.alpha = alpha(0.95f * strength)
            val end = rect.left + max(tall, rect.width() * done)
            canvas.drawRoundRect(rect.left, top, end, bottom, tall / 2f, tall / 2f, fill)
        }

        refreshTimes(shown, known)
        timePaint.alpha = alpha(mix(0.66f, 1f, held) * strength)
        val baseline = rect.centerY() - (timePaint.ascent() + timePaint.descent()) / 2f
        canvas.drawText(elapsedText, layout.progress.left, baseline, timePaint)
        canvas.drawText(remainingText, layout.progress.right + stretch - remainingWidth, baseline, timePaint)
    }

    // The two labels change once a second and are drawn many times in it.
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
        button(canvas, layout.previous, 0, if (canPrevious) strength else strength * DISABLED) { centreX, centreY, size, s ->
            drawGlyph(canvas, PREVIOUS, centreX, centreY, size, s, 2.4f)
        }
        button(canvas, layout.next, 2, if (canNext) strength else strength * DISABLED) { centreX, centreY, size, s ->
            drawGlyph(canvas, NEXT, centreX, centreY, size, s, 2.4f)
        }
        button(canvas, layout.play, 1, strength) { centreX, centreY, size, s ->
            // Play shrinks into pause and back, rather than one being swapped
            // for the other.
            val pause = glyph.value.coerceIn(0f, 1f)
            if (pause < 1f) drawGlyph(canvas, PLAY, centreX, centreY, size * 1.22f * mix(1f, 0.5f, pause), s * (1f - pause), 2.6f)
            if (pause > 0f) drawGlyph(canvas, PAUSE, centreX, centreY, size * 1.22f * mix(0.5f, 1f, pause), s * pause, 3.6f)
        }
    }

    private inline fun button(
        canvas: Canvas, box: IslandRect, index: Int, strength: Float,
        mark: (centreX: Float, centreY: Float, size: Float, strength: Float) -> Unit,
    ) {
        val down = buttonPress[index].value
        if (down > 0.01f) {
            fill.color = Color.WHITE
            fill.alpha = alpha(0.16f * down * strength)
            canvas.drawCircle(box.centerX, box.centerY, box.width / 2f * mix(0.8f, 1f, down.coerceIn(0f, 1f)), fill)
        }
        mark(box.centerX, box.centerY, GLYPH_DP * density * (1f - 0.12f * down), strength)
    }

    /** Draws one of the 24-unit glyphs below, [size] across. */
    private fun drawGlyph(
        canvas: Canvas, path: Path, centreX: Float, centreY: Float, size: Float, strength: Float, stroke: Float,
    ) {
        canvas.save()
        canvas.translate(centreX, centreY)
        canvas.scale(size / 24f, size / 24f)
        canvas.translate(-12f, -12f)
        glyphPaint.color = Color.WHITE
        glyphPaint.alpha = alpha(strength)
        glyphPaint.strokeWidth = stroke
        glyphPaint.style = Paint.Style.FILL_AND_STROKE
        canvas.drawPath(path, glyphPaint)
        canvas.restore()
    }

    private fun fitText() {
        val width = layout?.text?.width ?: return
        titleFitted = TextUtils.ellipsize(title, titlePaint, width, TextUtils.TruncateAt.END).toString()
        artistFitted = TextUtils.ellipsize(artist, artistPaint, width, TextUtils.TruncateAt.END).toString()
    }

    /** One shader per picture, kept for as long as the picture is on screen. */
    private val shaders = object {
        private var covers = arrayOfNulls<Pair<IslandArt, BitmapShader>>(2)
        private var backdrops = arrayOfNulls<Pair<IslandArt, BitmapShader>>(2)

        fun cover(art: IslandArt) = find(covers, art) { smooth(it.cover, Shader.TileMode.CLAMP) }

        // Mirrored, so colours drifting off one edge come back rather than smear.
        fun backdrop(art: IslandArt) = find(backdrops, art) { smooth(it.backdrop, Shader.TileMode.MIRROR) }

        private fun smooth(bitmap: Bitmap, edge: Shader.TileMode) =
            BitmapShader(bitmap, edge, edge).apply {
                // Inside the lens the paint's own filter flag isn't consulted, and
                // the backdrop's few dozen pixels would be drawn as squares.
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
        const val PLAIN_CARD = 0xFF1C1C1E.toInt()
        const val BLANK_SLEEVE = 0xFF3A3A3C.toInt()
        const val HOUR_MS = 3_600_000L

        /** The dot the pill grows from, against its height: just big enough to hide behind the lens. */
        const val SEED = 0.8f
        const val PRESS_GROWTH = 0.06f
        const val ART_RADIUS_DP = 14f
        const val CONTENT_RISE_DP = 8f
        const val TEXT_LINE_GAP_DP = 1f
        const val TIME_GAP_DP = 8f
        const val BAR_DP = 5f
        const val BAR_HELD_DP = 9f
        const val GLYPH_DP = 30f
        const val BAR_GAP = 0.75f
        const val PILL_WAVE_HEIGHT = 0.78f
        const val DISABLED = 0.35f
        /** The card's rows are fixed, so very large system text stops growing here. */
        const val MAX_FONT_SCALE = 1.15f

        const val ART_FADE_SECONDS = 0.28f
        const val COLOUR_FADE_SECONDS = 0.9f
        const val ATTACK_SECONDS = 0.035f
        const val RELEASE_SECONDS = 0.16f

        /** Bass in the middle, treble at the ends, so the shape swells from its centre. */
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

        private inline fun path(draw: Path.() -> Unit) = Path().apply(draw)

        fun mix(from: Float, to: Float, t: Float) = from + (to - from) * t

        /** 0 below [from], 1 above [to], eased between. */
        fun ramp(from: Float, to: Float, value: Float): Float {
            val t = ((value - from) / (to - from)).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }

        fun alpha(value: Float) = (value.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
    }
}

/** 3:07, or 1:02:09 past the hour. Never negative. */
internal fun formatIslandTime(ms: Long): String {
    val total = ms.coerceAtLeast(0L) / 1000L
    val h = total / 3600
    val m = total / 60 % 60
    val s = total % 60
    fun two(v: Long) = if (v < 10) "0$v" else "$v"
    return if (h > 0) "$h:${two(m)}:${two(s)}" else "$m:${two(s)}"
}
