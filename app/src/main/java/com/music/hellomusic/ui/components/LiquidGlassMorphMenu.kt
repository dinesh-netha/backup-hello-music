package com.music.hellomusic.ui.components

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.translate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.hellomusic.data.settings.AppSettings
import org.intellij.lang.annotations.Language
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

// =============================================================================
// NAMED CONSTANTS — Liquid Glass Menu Morph ("With Peak" Reference Spec)
// =============================================================================

// Panel geometry
val LIQUID_PREVIEW_PANEL_WIDTH = 216.dp
val LIQUID_ACCOUNT_PANEL_WIDTH = 284.dp
val LIQUID_FINAL_CORNER_RADIUS = 28.dp
const val LIQUID_FINAL_CORNER_RADIUS_DP = 28f
val LIQUID_PANEL_GAP = 7.dp
val LIQUID_BUTTON_DEFAULT_SIZE = 36.dp

// Primary springs [stiffness, damping] (mass = 1)
const val LIQUID_SPRING_MASS = 1f
const val LIQUID_POS_ALONG_STIFFNESS = 730f
const val LIQUID_POS_ALONG_DAMPING = 26f
const val LIQUID_POS_SIDE_STIFFNESS = 440f
const val LIQUID_POS_SIDE_DAMPING = 35f
const val LIQUID_WIDTH_STIFFNESS = 440f
const val LIQUID_WIDTH_DAMPING = 35f
const val LIQUID_HEIGHT_STIFFNESS = 1440f
const val LIQUID_HEIGHT_DAMPING = 89f
const val LIQUID_CORNER_STIFFNESS = 420f
const val LIQUID_CORNER_DAMPING = 38f
const val LIQUID_CORNER_START_WIDTH_FRAC = 0.66f
const val LIQUID_CONTENT_SCALE_STIFFNESS = 300f
const val LIQUID_CONTENT_SCALE_DAMPING = 30f
const val LIQUID_BACK_STIFFNESS = 900f
const val LIQUID_BACK_DAMPING = 58f
const val LIQUID_BACK_CORNER_DAMPING = 60f

// Peak physics (K in reference; water-like wave ripple & jelly belly wobble removed)
const val LIQUID_STRETCH_GAIN = 0.26f           // droplet lengthens with velocity
const val LIQUID_STRETCH_REF_VEL_DP = 1500f
const val LIQUID_PEAK_SWELL = 0.045f            // extra volume at the 140ms peak
const val LIQUID_PRESS_SWELL = 0.12f
const val LIQUID_NECK_FROM_MS = 45f             // liquid metaball neck, then clean snap at 112ms
const val LIQUID_NECK_TO_MS = 112f
const val LIQUID_NECK_RADIUS_DP = 17f
const val LIQUID_NECK_SMOOTH_K_DP = 26f
const val LIQUID_PEAK_AT_MS = 140f              // envelope for light, refraction, RGB dispersion
const val LIQUID_PEAK_IN_MS = 42f
const val LIQUID_PEAK_OUT_MS = 95f

// Content & trigger timeline (ms)
const val LIQUID_PRESS_HOLD_MS = 45L
const val LIQUID_DOTS_FADE_MS = 35f
const val LIQUID_CONTENT_OPACITY_START_MS = 50f
const val LIQUID_CONTENT_OPACITY_RAMP_MS = 70f
const val LIQUID_CONTENT_BLUR_START_MS = 65f
const val LIQUID_CONTENT_BLUR_RAMP_MS = 105f
const val LIQUID_CONTENT_BLUR_MAX_DP = 12f
const val LIQUID_CONTENT_SCALE_START = 1.15f
const val LIQUID_RIM_WIDTH_DP = 24f

// Closing timelines (ms)
const val LIQUID_SELECT_CLOSE_MS = 105f
const val LIQUID_SELECT_LIFT_DP = 15f
const val LIQUID_SELECT_BLUR_DP = 12f
const val LIQUID_REDUCED_MOTION_MS = 150f

// Glass material
val LIQUID_GLASS_DARK_FILL = Color(40, 38, 44, (0.74f * 255).roundToInt())
val LIQUID_GLASS_LIGHT_FILL = Color(255, 251, 249, (0.72f * 255).roundToInt())
val LIQUID_GLASS_BACKDROP_BLUR = 28.dp
val LIQUID_GLASS_RIM_BORDER_DARK = Color.White.copy(alpha = 0.24f)
val LIQUID_GLASS_RIM_BORDER_LIGHT = Color.White.copy(alpha = 0.76f)
val LIQUID_GLASS_PRESS_BRIGHTEN_DARK = Color.White.copy(alpha = 0.10f)
val LIQUID_GLASS_PRESS_BRIGHTEN_LIGHT = Color.White.copy(alpha = 0.16f)

private const val SPRING_MAX_SUBSTEP_S = 0.001f
private const val SPRING_SETTLE_EPSILON = 0.001f
private const val SPRING_VEL_EPSILON = 0.008f

// =============================================================================
// INTERACTION BRIDGE (Press brightening + Selection-lift vs Reverse-morph close)
// =============================================================================

@Stable
internal class IosMenuInteractionHost {
    var pressedCount by mutableIntStateOf(0)
        private set
    val isAnyItemPressed: Boolean get() = pressedCount > 0

    var selectedForClose: Boolean = false
        private set

    fun setItemPressed(pressed: Boolean) {
        pressedCount = (pressedCount + if (pressed) 1 else -1).coerceAtLeast(0)
    }

    fun markItemSelected() {
        selectedForClose = true
    }

    fun reset() {
        pressedCount = 0
        selectedForClose = false
    }
}

internal val LocalIosMenuInteraction = compositionLocalOf<IosMenuInteractionHost?> { null }

// =============================================================================
// 1-DOF MASS-SPRING INTEGRATOR (Returns instantaneous acceleration)
// =============================================================================

@Stable
internal class ScalarSpring(initial: Float = 0f) {
    var value by mutableFloatStateOf(initial)
    var velocity: Float = 0f
    var lastAcceleration: Float = 0f

    fun snapTo(v: Float) {
        value = v
        velocity = 0f
        lastAcceleration = 0f
    }

    fun step(
        dtSeconds: Float,
        target: Float,
        stiffness: Float,
        damping: Float,
    ): Float {
        var remaining = dtSeconds
        var acc = 0f
        while (remaining > 0f) {
            val h = minOf(remaining, SPRING_MAX_SUBSTEP_S)
            acc = (-stiffness * (value - target) - damping * velocity) / LIQUID_SPRING_MASS
            velocity += acc * h
            value += velocity * h
            remaining -= h
        }
        lastAcceleration = acc
        return acc
    }

    fun isSettledAt(target: Float): Boolean =
        abs(value - target) < SPRING_SETTLE_EPSILON && abs(velocity) < SPRING_VEL_EPSILON
}

// =============================================================================
// LIQUID GLASS PEAK MORPH ENGINE (Matches HTML WebGL2 "With Peak" Reference)
// =============================================================================

internal enum class LiquidMorphPhase {
    IDLE,
    OPENING,
    OPEN,
    CLOSING_DISMISS,
    CLOSING_SELECT,
}

@Stable
internal class LiquidGlassMorphState {
    // Primary normalized springs (0 = button, 1 = final panel)
    val posAlong = ScalarSpring(0f)
    val posSide = ScalarSpring(0f)
    val width = ScalarSpring(0f)
    val height = ScalarSpring(0f)
    val cornerMix = ScalarSpring(0f)   // 0 = ellipse, 1 = 28dp superellipse box
    val contentScaleSpring = ScalarSpring(LIQUID_CONTENT_SCALE_START)

    // Travel geometry in dp (updated by Layout so velocity stretch is exact in dp)
    var travelDxDp: Float = -90f
    var travelDyDp: Float = 135f
    var openDirection: Float = 1f      // +1 = opens downward, -1 = opens upward
    var startWidthFrac: Float = 0.20f

    // Phase & timeline clock (ms)
    var phase by mutableStateOf(LiquidMorphPhase.IDLE)
    var elapsedMs by mutableFloatStateOf(0f)
    var closeElapsedMs by mutableFloatStateOf(0f)

    // Derived per-frame visual properties
    var buttonAlpha by mutableFloatStateOf(1f)
    var contentAlpha by mutableFloatStateOf(0f)
    var contentBlurDp by mutableFloatStateOf(LIQUID_CONTENT_BLUR_MAX_DP)
    var contentScale by mutableFloatStateOf(LIQUID_CONTENT_SCALE_START)
    var contentRefraction by mutableFloatStateOf(0f)
    var contentChromatic by mutableFloatStateOf(0f)
    var swellFactor by mutableFloatStateOf(1f)
    var stretchX by mutableFloatStateOf(0f)
    var stretchY by mutableFloatStateOf(0f)
    var neckFollowFrac by mutableFloatStateOf(0f)
    var neckRadiusDp by mutableFloatStateOf(0f)
    var lightAngleDeg by mutableFloatStateOf(-132f)
    var lightPeakBoost by mutableFloatStateOf(0f)
    var pressGlow by mutableFloatStateOf(0f)
    var selectLiftDp by mutableFloatStateOf(0f)
    var panelAlpha by mutableFloatStateOf(0f)
    var scrimAlpha by mutableFloatStateOf(0f)

    // Layout feedback for backdrop, debug HUD & contour shape
    var currentRadiusPx by mutableFloatStateOf(36f)
    var currentShape: CornerBasedShape = ContinuousCornerShape(
        CornerSize(28.dp),
        CornerSize(28.dp),
        CornerSize(28.dp),
        CornerSize(28.dp),
    )
    var actualWidthFraction by mutableFloatStateOf(0f)
    var actualHeightFraction by mutableFloatStateOf(0f)
    var panelProgress by mutableFloatStateOf(0f)
    var openUpward by mutableStateOf(false)

    fun resetClosed() {
        phase = LiquidMorphPhase.IDLE
        elapsedMs = 0f
        closeElapsedMs = 0f
        posAlong.snapTo(0f)
        posSide.snapTo(0f)
        width.snapTo(0f)
        height.snapTo(0f)
        cornerMix.snapTo(0f)
        contentScaleSpring.snapTo(LIQUID_CONTENT_SCALE_START)
        stretchX = 0f
        stretchY = 0f
        swellFactor = 1f
        neckFollowFrac = 0f
        neckRadiusDp = 0f
        lightAngleDeg = -132f
        lightPeakBoost = 0f
        pressGlow = 0f
        buttonAlpha = 1f
        contentAlpha = 0f
        contentBlurDp = LIQUID_CONTENT_BLUR_MAX_DP
        contentScale = LIQUID_CONTENT_SCALE_START
        contentRefraction = 0f
        contentChromatic = 0f
        selectLiftDp = 0f
        panelAlpha = 0f
        scrimAlpha = 0f
        panelProgress = 0f
    }

    fun startOpening(reduceMotion: Boolean) {
        val wasMidClose = phase == LiquidMorphPhase.CLOSING_DISMISS
        phase = LiquidMorphPhase.OPENING
        selectLiftDp = 0f
        panelAlpha = 1f
        if (reduceMotion) {
            posAlong.snapTo(1f)
            posSide.snapTo(1f)
            width.snapTo(1f)
            height.snapTo(1f)
            cornerMix.snapTo(1f)
            contentScaleSpring.snapTo(1f)
            contentBlurDp = 0f
            contentScale = 1f
            contentRefraction = 0f
            contentChromatic = 0f
            swellFactor = 1f
            stretchX = 0f
            stretchY = 0f
            neckRadiusDp = 0f
            buttonAlpha = 0f
            elapsedMs = 0f
            return
        }
        if (!wasMidClose) {
            elapsedMs = 0f
            posAlong.snapTo(0f)
            posSide.snapTo(0f)
            width.snapTo(0f)
            height.snapTo(0f)
            cornerMix.snapTo(0f)
            contentScaleSpring.snapTo(LIQUID_CONTENT_SCALE_START)
            stretchX = 0f
            stretchY = 0f
            pressGlow = 0.85f
            buttonAlpha = 1f
            contentAlpha = 0f
            contentBlurDp = LIQUID_CONTENT_BLUR_MAX_DP
            contentScale = LIQUID_CONTENT_SCALE_START
        } else {
            // Interruptible reopen from current position & velocity
            elapsedMs = (posAlong.value.coerceIn(0f, 1f) * 90f)
        }
    }

    fun startClosing(bySelection: Boolean, reduceMotion: Boolean) {
        closeElapsedMs = 0f
        neckRadiusDp = 0f
        stretchX = 0f
        stretchY = 0f
        if (bySelection && !reduceMotion) {
            phase = LiquidMorphPhase.CLOSING_SELECT
            contentRefraction = 0f
            contentChromatic = 0f
            buttonAlpha = 0f
        } else {
            phase = LiquidMorphPhase.CLOSING_DISMISS
        }
    }

    /**
     * Advances the simulation by [rawDtSeconds] scaled by [speed] (`0.1x–2.0x`),
     * with [peakStrength] (`0.0` = Plain, `1.0` = 100% With Peak, up to `2.0`).
     */
    fun stepFrame(
        rawDtSeconds: Float,
        speed: Float,
        peakStrength: Float,
        reduceMotion: Boolean,
    ): Boolean {
        val clampedRawDt = rawDtSeconds.coerceIn(0f, 0.05f)
        val dt = clampedRawDt * speed.coerceIn(0.1f, 2f)
        val dtMs = dt * 1000f

        if (reduceMotion) {
            return stepReducedMotion(dtMs)
        }

        return when (phase) {
            LiquidMorphPhase.IDLE, LiquidMorphPhase.OPEN -> false
            LiquidMorphPhase.OPENING -> stepOpening(dt, dtMs, peakStrength.coerceIn(0f, 2f))
            LiquidMorphPhase.CLOSING_DISMISS -> stepClosingDismiss(dt, dtMs)
            LiquidMorphPhase.CLOSING_SELECT -> stepClosingSelect(dtMs)
        }
    }

    private fun stepReducedMotion(dtMs: Float): Boolean {
        return when (phase) {
            LiquidMorphPhase.OPENING -> {
                elapsedMs += dtMs
                val t = (elapsedMs / LIQUID_REDUCED_MOTION_MS).coerceIn(0f, 1f)
                panelAlpha = t
                contentAlpha = t
                scrimAlpha = t
                panelProgress = t
                if (t >= 1f) {
                    phase = LiquidMorphPhase.OPEN
                    false
                } else true
            }
            LiquidMorphPhase.CLOSING_DISMISS, LiquidMorphPhase.CLOSING_SELECT -> {
                closeElapsedMs += dtMs
                val t = (1f - closeElapsedMs / LIQUID_REDUCED_MOTION_MS).coerceIn(0f, 1f)
                panelAlpha = t
                contentAlpha = t
                scrimAlpha = t
                panelProgress = t
                if (t <= 0f) {
                    resetClosed()
                    false
                } else true
            }
            else -> false
        }
    }

    private fun stepOpening(dt: Float, dtMs: Float, peak: Float): Boolean {
        var remainingMs = dtMs
        while (remainingMs > 0f) {
            val stepMs = minOf(remainingMs, 1f)
            val stepS = stepMs / 1000f
            elapsedMs += stepMs

            posAlong.step(stepS, 1f, LIQUID_POS_ALONG_STIFFNESS, LIQUID_POS_ALONG_DAMPING)
            posSide.step(stepS, 1f, LIQUID_POS_SIDE_STIFFNESS, LIQUID_POS_SIDE_DAMPING)
            width.step(stepS, 1f, LIQUID_WIDTH_STIFFNESS, LIQUID_WIDTH_DAMPING)
            height.step(stepS, 1f, LIQUID_HEIGHT_STIFFNESS, LIQUID_HEIGHT_DAMPING)

            val f = lerp(startWidthFrac, 1f, width.value).coerceIn(0f, 1.2f)

            // Ellipse -> 28dp superellipse corner spring engages once f > 0.66
            if (f > LIQUID_CORNER_START_WIDTH_FRAC) {
                cornerMix.step(stepS, 1f, LIQUID_CORNER_STIFFNESS, LIQUID_CORNER_DAMPING)
            }

            // Content scale spring (1.15 -> 1.0), opacity (50..120ms), blur (65..170ms)
            contentScaleSpring.step(stepS, 1f, LIQUID_CONTENT_SCALE_STIFFNESS, LIQUID_CONTENT_SCALE_DAMPING)
            if (elapsedMs > LIQUID_CONTENT_OPACITY_START_MS || f > 0.50f) {
                contentAlpha = approach(contentAlpha, 1f, stepMs / LIQUID_CONTENT_OPACITY_RAMP_MS)
            }
            if (elapsedMs > LIQUID_CONTENT_BLUR_START_MS || f > 0.60f) {
                contentBlurDp = approach(
                    contentBlurDp,
                    0f,
                    stepMs * LIQUID_CONTENT_BLUR_MAX_DP / LIQUID_CONTENT_BLUR_RAMP_MS,
                )
            }
            buttonAlpha = approach(buttonAlpha, 0f, stepMs / LIQUID_DOTS_FADE_MS)
            pressGlow = approach(pressGlow, 0f, stepMs / 160f)
            scrimAlpha = approach(scrimAlpha, 1f, stepMs / 180f)
            remainingMs -= stepMs
        }

        contentScale = contentScaleSpring.value
        updatePeakEnvelope(peak = peak, opening = true)

        val settled =
            elapsedMs >= 420f &&
                posAlong.isSettledAt(1f) &&
                posSide.isSettledAt(1f) &&
                width.isSettledAt(1f) &&
                height.isSettledAt(1f) &&
                cornerMix.isSettledAt(1f)
        if (settled) {
            posAlong.snapTo(1f)
            posSide.snapTo(1f)
            width.snapTo(1f)
            height.snapTo(1f)
            cornerMix.snapTo(1f)
            contentScaleSpring.snapTo(1f)
            stretchX = 0f
            stretchY = 0f
            swellFactor = 1f
            neckRadiusDp = 0f
            lightPeakBoost = 0f
            buttonAlpha = 0f
            contentAlpha = 1f
            contentBlurDp = 0f
            contentScale = 1f
            contentRefraction = 0f
            contentChromatic = 0f
            scrimAlpha = 1f
            panelProgress = 1f
            phase = LiquidMorphPhase.OPEN
            return false
        }
        return true
    }

    private fun stepClosingDismiss(dt: Float, dtMs: Float): Boolean {
        var remainingMs = dtMs
        while (remainingMs > 0f) {
            val stepMs = minOf(remainingMs, 1f)
            val stepS = stepMs / 1000f
            closeElapsedMs += stepMs

            posAlong.step(stepS, 0f, LIQUID_BACK_STIFFNESS, LIQUID_BACK_DAMPING)
            posSide.step(stepS, 0f, LIQUID_BACK_STIFFNESS, LIQUID_BACK_DAMPING)
            width.step(stepS, 0f, LIQUID_BACK_STIFFNESS, LIQUID_BACK_DAMPING)
            height.step(stepS, 0f, LIQUID_BACK_STIFFNESS, LIQUID_BACK_DAMPING)
            cornerMix.step(stepS, 0f, LIQUID_BACK_STIFFNESS, LIQUID_BACK_CORNER_DAMPING)

            contentAlpha = approach(contentAlpha, 0f, stepMs / 80f)
            contentBlurDp = approach(contentBlurDp, LIQUID_CONTENT_BLUR_MAX_DP, stepMs * 12f / 90f)
            scrimAlpha = approach(scrimAlpha, 0f, stepMs / 160f)
            contentScale = approach(contentScale, 1.08f, stepMs / 900f)

            val curWidthFrac = lerp(startWidthFrac, 1f, width.value)
            if (curWidthFrac < 0.37f) {
                buttonAlpha = approach(buttonAlpha, 1f, stepMs / 90f)
            }
            remainingMs -= stepMs
        }

        stretchX = 0f
        stretchY = 0f
        swellFactor = 1f
        neckRadiusDp = 0f
        contentRefraction = 0.55f * contentAlpha
        contentChromatic = 0f
        panelAlpha = 1f
        panelProgress = maxOf(width.value, height.value, posAlong.value).coerceIn(0f, 1f)

        val vyDp = abs(travelDyDp * posAlong.velocity)
        val done = width.value < 0.015f &&
            height.value < 0.015f &&
            abs(posAlong.value) < 0.02f &&
            vyDp < 6f &&
            buttonAlpha >= 0.98f
        if (done || closeElapsedMs >= 320f) {
            resetClosed()
            return false
        }
        return true
    }

    private fun stepClosingSelect(dtMs: Float): Boolean {
        closeElapsedMs += dtMs
        val t = (closeElapsedMs / LIQUID_SELECT_CLOSE_MS).coerceIn(0f, 1f)
        val eased = 1f - (1f - t) * (1f - t)
        // Lifts 15dp away from opening direction, softens/blurs to 12dp, and fades in ~105ms
        selectLiftDp = LIQUID_SELECT_LIFT_DP * eased * openDirection
        contentBlurDp = LIQUID_SELECT_BLUR_DP * eased
        panelAlpha = (1f - eased).coerceIn(0f, 1f)
        contentAlpha = (1f - (closeElapsedMs / 95f).coerceIn(0f, 1f)).coerceIn(0f, 1f)
        scrimAlpha = (1f - (closeElapsedMs / 120f).coerceIn(0f, 1f)).coerceIn(0f, 1f)
        contentRefraction = 0f
        contentChromatic = 0f
        if (t >= 1f) {
            resetClosed()
            return false
        }
        return true
    }

    private fun updatePeakEnvelope(peak: Float, opening: Boolean) {
        val t = elapsedMs
        val sigma = if (t < LIQUID_PEAK_AT_MS) LIQUID_PEAK_IN_MS else LIQUID_PEAK_OUT_MS
        val z = (t - LIQUID_PEAK_AT_MS) / sigma
        val env = if (opening) exp(-(z * z)) else 0f

        val f = lerp(startWidthFrac, 1f, width.value).coerceIn(0f, 1.2f)
        val vxDp = travelDxDp * posSide.velocity
        val vyDp = travelDyDp * posAlong.velocity
        val spDp = hypot(vxDp, vyDp)
        val s = peak * LIQUID_STRETCH_GAIN * tanh(spDp / LIQUID_STRETCH_REF_VEL_DP) *
            (1f - 0.45f * smoothstep(0.5f, 1f, f))
        if (spDp > 1f && s > 0.0005f) {
            stretchX = (vxDp / spDp) * s
            stretchY = (vyDp / spDp) * s
        } else {
            stretchX = 0f
            stretchY = 0f
        }

        swellFactor = 1f + peak * LIQUID_PEAK_SWELL * env + pressGlow * 0.04f

        // Liquid metaball neck from 0..112ms, snapping cleanly at 112ms
        val neckStrength = if (opening && peak > 0.01f) {
            (1f - smoothstep(LIQUID_NECK_FROM_MS, LIQUID_NECK_TO_MS, t)) * min(1f, peak)
        } else {
            0f
        }
        neckFollowFrac = smoothstep(30f, LIQUID_NECK_TO_MS, t) * 0.75f
        neckRadiusDp = if (neckStrength > 0.02f) neckStrength * LIQUID_NECK_RADIUS_DP else 0f

        // Rotating specular rim light angle & peak flare boost
        val laRad = -2.3f + openDirection * 4.0f * smoothstep(50f, 420f, t) * min(1f, peak)
        lightAngleDeg = laRad * (180f / PI.toFloat())
        lightPeakBoost = peak * env * 1.05f

        // Content lens refraction & chromatic RGB dispersion peak at 140ms, clear by 260ms
        val late = 1f - smoothstep(150f, 260f, t)
        contentRefraction = if (opening) late * (1f + 0.55f * peak * env) else 0f
        contentChromatic = if (opening) peak * env * late else 0f

        panelAlpha = 1f
        panelProgress = maxOf(width.value, height.value, posAlong.value.coerceIn(0f, 1f)).coerceIn(0f, 1f)
    }
}

private fun approach(current: Float, target: Float, maxDelta: Float): Float {
    val diff = target - current
    return current + diff.coerceIn(-maxDelta, maxDelta)
}

internal fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

// =============================================================================
// UNIFIED PEAK SDF CONTOUR SHAPE (Subclasses CornerBasedShape for Backdrop Lens)
// Traces exact zero-level-set of ellipse/superellipse + velocity stretch +
// leading-edge jelly belly + smooth-min (smin) liquid metaball neck!
// =============================================================================

internal class LiquidPeakMorphShape(
    val bodyCenterX: Float,
    val bodyCenterY: Float,
    val halfW: Float,
    val halfH: Float,
    val cornerMix: Float,
    val targetCornerPx: Float,
    val stretchX: Float,
    val stretchY: Float,
    val bellyPx: Float,
    val openDir: Float,
    val neckCenterX: Float,
    val neckCenterY: Float,
    val neckRadiusPx: Float,
    val neckSmoothKPx: Float,
    cornerSize: CornerSize = CornerSize(
        lerp(min(halfW, halfH), min(targetCornerPx, min(halfW, halfH)), cornerMix.coerceIn(0f, 1f)),
    ),
) : CornerBasedShape(cornerSize, cornerSize, cornerSize, cornerSize) {

    val isPureSettledBox: Boolean
        get() = neckRadiusPx <= 0.4f &&
            abs(bellyPx) < 0.25f &&
            hypot(stretchX, stretchY) < 0.004f &&
            cornerMix >= 0.992f

    override fun copy(
        topStart: CornerSize,
        topEnd: CornerSize,
        bottomEnd: CornerSize,
        bottomStart: CornerSize,
    ): CornerBasedShape = LiquidPeakMorphShape(
        bodyCenterX = bodyCenterX,
        bodyCenterY = bodyCenterY,
        halfW = halfW,
        halfH = halfH,
        cornerMix = cornerMix,
        targetCornerPx = targetCornerPx,
        stretchX = stretchX,
        stretchY = stretchY,
        bellyPx = bellyPx,
        openDir = openDir,
        neckCenterX = neckCenterX,
        neckCenterY = neckCenterY,
        neckRadiusPx = neckRadiusPx,
        neckSmoothKPx = neckSmoothKPx,
        cornerSize = topStart,
    )

    override fun createOutline(
        size: Size,
        topStart: Float,
        topEnd: Float,
        bottomEnd: Float,
        bottomStart: Float,
        layoutDirection: LayoutDirection,
    ): Outline {
        if (isPureSettledBox) {
            val r = CornerSize(min(targetCornerPx, min(halfW, halfH)))
            val rectLeft = bodyCenterX - halfW
            val rectTop = bodyCenterY - halfH
            val base = ContinuousCornerShape(r, r, r, r).createOutline(
                size = Size(halfW * 2f, halfH * 2f),
                topStart = r.toPx(Size(halfW * 2f, halfH * 2f), PlainDensity),
                topEnd = r.toPx(Size(halfW * 2f, halfH * 2f), PlainDensity),
                bottomEnd = r.toPx(Size(halfW * 2f, halfH * 2f), PlainDensity),
                bottomStart = r.toPx(Size(halfW * 2f, halfH * 2f), PlainDensity),
                layoutDirection = layoutDirection,
            )
            return when (base) {
                is Outline.Generic -> Outline.Generic(Path().apply { addPath(base.path, Offset(rectLeft, rectTop)) })
                is Outline.Rounded -> Outline.Rounded(base.roundRect.translate(Offset(rectLeft, rectTop)))
                is Outline.Rectangle -> Outline.Rectangle(base.rect.translate(Offset(rectLeft, rectTop)))
            }
        }
        return Outline.Generic(traceSdfContourPath())
    }

    private fun evalSd(px: Float, py: Float): Float {
        var qx = px - bodyCenterX
        var qy = py - bodyCenterY
        val s = hypot(stretchX, stretchY)
        if (s > 0.001f) {
            val dx = stretchX / s
            val dy = stretchY / s
            val al = qx * dx + qy * dy
            val pex = qx - dx * al
            val pey = qy - dy * al
            val invAlong = 1f / (1f + s)
            val perpScale = 1f + s * 0.55f
            qx = dx * (al * invAlong) + pex * perpScale
            qy = dy * (al * invAlong) + pey * perpScale
        }
        val hx = max(halfW, 1f)
        val hy = max(halfH, 1f)
        val u = (qx / hx).coerceIn(-1f, 1f)
        var pr = 1f - u * u
        pr *= pr
        val side = smoothstep(-0.3f, 1f, openDir * qy / hy)
        qy -= openDir * bellyPx * pr * side
        qx *= 1f + 0.35f * bellyPx / hx * side

        val ax = qx / hx
        val ay = qy / hy
        val a = hypot(ax, ay)
        val bx = qx / (hx * hx)
        val by = qy / (hy * hy)
        val b = hypot(bx, by)
        val m = min(hx, hy)
        val ell = if (a < 1e-3f) -m else a * (a - 1f) / max(b, 1e-5f)

        val mx = cornerMix.coerceIn(0f, 1f)
        val rad = lerp(m, min(targetCornerPx, m), mx)
        val qx2 = abs(qx) - hx + rad
        val qy2 = abs(qy) - hy + rad
        val mx2 = max(qx2, 0f)
        val my2 = max(qy2, 0f)
        val cornerLen = if (mx2 == 0f && my2 == 0f) {
            0f
        } else {
            (mx2.pow(2.4f) + my2.pow(2.4f)).pow(1f / 2.4f)
        }
        val box = cornerLen + min(max(qx2, qy2), 0f) - rad
        var d = lerp(ell, box, mx)

        if (neckRadiusPx > 0.4f && neckSmoothKPx > 0.5f) {
            val dn = hypot(px - neckCenterX, py - neckCenterY) - neckRadiusPx
            val h = max(neckSmoothKPx - abs(d - dn), 0f) / neckSmoothKPx
            d = min(d, dn) - h * h * neckSmoothKPx * 0.25f
        }
        return d
    }

    private fun traceSdfContourPath(): Path {
        val n = 84
        val wNeck = if (neckRadiusPx > 0.4f) 0.20f else 0f
        val rcx = lerp(bodyCenterX, neckCenterX, wNeck)
        val rcy = lerp(bodyCenterY, neckCenterY, wNeck)
        val rInit = max(halfW, halfH) + abs(bellyPx) + neckRadiusPx + 24f

        val xs = FloatArray(n)
        val ys = FloatArray(n)
        val stepAngle = (2.0 * PI / n).toFloat()
        for (i in 0 until n) {
            val ang = i * stepAngle
            val ux = cos(ang)
            val uy = sin(ang)
            var r = rInit
            for (iter in 0 until 8) {
                val d = evalSd(rcx + ux * r, rcy + uy * r)
                if (abs(d) < 0.08f) break
                val eps = 0.6f
                val d2 = evalSd(rcx + ux * (r + eps), rcy + uy * (r + eps))
                val slope = max(0.22f, (d2 - d) / eps)
                r = max(1.5f, r - d / slope)
            }
            xs[i] = rcx + ux * r
            ys[i] = rcy + uy * r
        }

        // Smooth closed Catmull-Rom spline converted to cubic Beziers
        val path = Path()
        path.moveTo(xs[0], ys[0])
        for (i in 0 until n) {
            val p0x = xs[(i - 1 + n) % n]
            val p0y = ys[(i - 1 + n) % n]
            val p1x = xs[i]
            val p1y = ys[i]
            val p2x = xs[(i + 1) % n]
            val p2y = ys[(i + 1) % n]
            val p3x = xs[(i + 2) % n]
            val p3y = ys[(i + 2) % n]

            val c1x = p1x + (p2x - p0x) / 6f
            val c1y = p1y + (p2y - p0y) / 6f
            val c2x = p2x - (p3x - p1x) / 6f
            val c2y = p2y - (p3y - p1y) / 6f
            path.cubicTo(c1x, c1y, c2x, c2y, p2x, p2y)
        }
        path.close()
        return path
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is LiquidPeakMorphShape) return false
        return bodyCenterX == other.bodyCenterX &&
            bodyCenterY == other.bodyCenterY &&
            halfW == other.halfW &&
            halfH == other.halfH &&
            cornerMix == other.cornerMix &&
            targetCornerPx == other.targetCornerPx &&
            stretchX == other.stretchX &&
            stretchY == other.stretchY &&
            bellyPx == other.bellyPx &&
            openDir == other.openDir &&
            neckCenterX == other.neckCenterX &&
            neckCenterY == other.neckCenterY &&
            neckRadiusPx == other.neckRadiusPx
    }

    override fun hashCode(): Int {
        var res = bodyCenterX.hashCode()
        res = 31 * res + bodyCenterY.hashCode()
        res = 31 * res + halfW.hashCode()
        res = 31 * res + halfH.hashCode()
        res = 31 * res + cornerMix.hashCode()
        res = 31 * res + stretchX.hashCode()
        res = 31 * res + stretchY.hashCode()
        res = 31 * res + bellyPx.hashCode()
        res = 31 * res + neckCenterX.hashCode()
        res = 31 * res + neckCenterY.hashCode()
        res = 31 * res + neckRadiusPx.hashCode()
        return res
    }
}

private object PlainDensity : Density {
    override val density: Float = 1f
    override val fontScale: Float = 1f
}

// =============================================================================
// AGSL RUNTIME SHADER — Curved Lens Rim Refraction + Peak Chromatic Dispersion
// Matches HTML shader: k = lens * rim * rf * 1.9; q = chr * lens * 9.0
// =============================================================================

@Language("AGSL")
private const val CONTENT_RIM_REFRACTION_AGSL = """
uniform shader content;
uniform float2 panelCenter;
uniform float2 halfSize;
uniform float cornerRadius;
uniform float rimWidth;
uniform float refractionFactor;
uniform float chromaticPx;

float sdRoundedRect(float2 p, float2 b, float r) {
    float2 q = abs(p) - (b - float2(r));
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

float2 gradSdRoundedRect(float2 p, float2 b, float r) {
    float2 q = abs(p) - (b - float2(r));
    float2 s = float2(p.x >= 0.0 ? 1.0 : -1.0, p.y >= 0.0 ? 1.0 : -1.0);
    if (q.x > 0.0 || q.y > 0.0) {
        float2 m = max(q, 0.0);
        float len = max(length(m), 0.0001);
        return s * (m / len);
    }
    return (q.x > q.y) ? float2(s.x, 0.0) : float2(0.0, s.y);
}

half4 main(float2 coord) {
    if (refractionFactor <= 0.001 || rimWidth <= 0.5) {
        return content.eval(coord);
    }
    float2 p = coord - panelCenter;
    float maxR = max(1.0, min(halfSize.x, halfSize.y));
    float r = clamp(cornerRadius, 1.0, maxR);
    float sd = sdRoundedRect(p, halfSize, r);
    if (-sd >= rimWidth) {
        return content.eval(coord);
    }
    float t = clamp(1.0 + min(sd, 0.0) / rimWidth, 0.0, 1.0);
    float lens = 1.0 - sqrt(max(1.0 - t * t, 0.0));
    float2 n = gradSdRoundedRect(p, halfSize, min(r * 1.15, maxR));

    float k = lens * rimWidth * refractionFactor * 0.92;
    float q = chromaticPx * lens;

    half4 g = content.eval(coord - n * k);
    if (q > 0.25) {
        half4 rc = content.eval(coord - n * (k + q));
        half4 bc = content.eval(coord - n * (k - q));
        half alpha = max(g.a, max(rc.a, bc.a));
        return half4(rc.r, g.g, bc.b, alpha);
    }
    return g;
}
"""

internal fun buildLiquidContentRenderEffect(
    blurPx: Float,
    refractionFactor: Float,
    chromaticPx: Float,
    panelCenterX: Float,
    panelCenterY: Float,
    halfWidthPx: Float,
    halfHeightPx: Float,
    cornerRadiusPx: Float,
    rimWidthPx: Float,
    allowRimShader: Boolean,
    shaderCache: () -> Any?,
): androidx.compose.ui.graphics.RenderEffect? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null

    val hasBlur = blurPx > 0.35f
    val blurEffect = if (hasBlur) {
        RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
    } else {
        null
    }

    val hasRim = allowRimShader &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        refractionFactor > 0.005f &&
        halfWidthPx > 2f &&
        halfHeightPx > 2f

    if (!hasRim) {
        return blurEffect?.asComposeRenderEffect()
    }

    val shader = (shaderCache() as? RuntimeShader) ?: return blurEffect?.asComposeRenderEffect()
    val safeRimW = min(rimWidthPx, min(halfWidthPx, halfHeightPx) * 0.62f).coerceAtLeast(1f)
    shader.setFloatUniform("panelCenter", panelCenterX, panelCenterY)
    shader.setFloatUniform("halfSize", halfWidthPx, halfHeightPx)
    shader.setFloatUniform("cornerRadius", cornerRadiusPx)
    shader.setFloatUniform("rimWidth", safeRimW)
    shader.setFloatUniform("refractionFactor", refractionFactor)
    shader.setFloatUniform("chromaticPx", chromaticPx)

    val rimEffect = RenderEffect.createRuntimeShaderEffect(shader, "content")
    val combined = if (blurEffect != null) {
        // Blur content first, then refract & disperse through the curved glass rim
        RenderEffect.createChainEffect(rimEffect, blurEffect)
    } else {
        rimEffect
    }
    return combined.asComposeRenderEffect()
}

internal fun createContentRimShader(): Any? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        runCatching { RuntimeShader(CONTENT_RIM_REFRACTION_AGSL) }.getOrNull()
    } else {
        null
    }

// =============================================================================
// INTERACTIVE DEMO PREVIEW CARD (Settings -> Appearance)
// Matches HTML "Liquid menu morph": With peak / Plain + 1x / 0.25x / 0.1x
// =============================================================================

@Composable
fun LiquidGlassMenuPreviewCard(
    onOpenPreviewMenu: (anchor: Rect, onChoice: (String) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val speed by AppSettings.liquidMenuSpeed.collectAsStateWithLifecycle()
    val peak by AppSettings.liquidMenuSmoothness.collectAsStateWithLifecycle()
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    var lastAction by remember { mutableStateOf("Tap ⋮ to test Peak morph") }
    var triggerBounds by remember { mutableStateOf<Rect?>(null) }

    val cardFill = if (dark) Color(0xFF1E1D22) else Color(0xFFF2F2F6)
    val cardBorder = if (dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)
    val titleColor = if (dark) Color.White else Color(0xFF141416)
    val subColor = if (dark) Color.White.copy(alpha = 0.60f) else Color(0xFF141416).copy(alpha = 0.56f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(cardFill)
                .border(0.5.dp, cardBorder, RoundedCornerShape(18.dp))
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFFFF5F2E), Color(0xFFFF8A5C), Color(0xFF1F6F78)),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Liquid menu morph",
                    color = titleColor,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = lastAction,
                    color = subColor,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .onPlaced { triggerBounds = it.boundsInWindow() }
                    .menuAnchor(vertical = true)
                    .clip(CircleShape)
                    .background(if (dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f))
                    .clickable(
                        role = Role.Button,
                        onClick = {
                            val bounds = MenuAnchor.consume() ?: triggerBounds
                            if (bounds != null) {
                                onOpenPreviewMenu(bounds) { picked ->
                                    lastAction = when (picked) {
                                        "Edit" -> "Editing"
                                        "Share" -> "Link copied"
                                        "Duplicate" -> "Copy made"
                                        "Delete" -> "Moved to trash"
                                        else -> "Selected: $picked"
                                    }
                                }
                            }
                        },
                    )
                    .semantics { contentDescription = "Open Liquid Glass preview menu" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = null,
                    tint = titleColor,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        // Version toggle: With peak vs Plain
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PreviewSpeedChip(
                label = "With peak",
                selected = peak >= 0.5f,
                dark = dark,
                onClick = { AppSettings.setLiquidMenuSmoothness(1.0f) },
                modifier = Modifier.weight(1f),
            )
            PreviewSpeedChip(
                label = "Plain",
                selected = peak < 0.05f,
                dark = dark,
                onClick = { AppSettings.setLiquidMenuSmoothness(0.0f) },
                modifier = Modifier.weight(1f),
            )
        }

        // Speed presets: 1x / 0.25x / 0.1x
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PreviewSpeedChip(
                label = "1×",
                selected = abs(speed - 1f) < 0.06f,
                dark = dark,
                onClick = { AppSettings.setLiquidMenuSpeed(1.0f) },
                modifier = Modifier.weight(1f),
            )
            PreviewSpeedChip(
                label = "0.25×",
                selected = abs(speed - 0.25f) < 0.06f,
                dark = dark,
                onClick = { AppSettings.setLiquidMenuSpeed(0.25f) },
                modifier = Modifier.weight(1f),
            )
            PreviewSpeedChip(
                label = "0.1×",
                selected = speed <= 0.15f,
                dark = dark,
                onClick = { AppSettings.setLiquidMenuSpeed(0.1f) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PreviewSpeedChip(
    label: String,
    selected: Boolean,
    dark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = when {
        selected -> MaterialTheme.colorScheme.primary.copy(alpha = if (dark) 0.28f else 0.16f)
        dark -> Color.White.copy(alpha = 0.06f)
        else -> Color.Black.copy(alpha = 0.05f)
    }
    val fg = when {
        selected -> MaterialTheme.colorScheme.primary
        dark -> Color.White.copy(alpha = 0.78f)
        else -> Color(0xFF222226)
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun LiquidGlassPreviewMenuItems(
    onSelect: (String) -> Unit,
) {
    val destructiveRed = Color(0xFFFF453A)
    IosMenuRow(label = "Edit", icon = Icons.Rounded.Edit, onClick = { onSelect("Edit") })
    IosMenuRow(label = "Share", icon = Icons.Rounded.Share, onClick = { onSelect("Share") })
    IosMenuRow(label = "Duplicate", icon = Icons.Rounded.ContentCopy, onClick = { onSelect("Duplicate") })
    IosMenuSeparator()
    IosMenuRow(
        label = "Delete",
        icon = Icons.Rounded.DeleteOutline,
        iconTint = destructiveRed,
        labelColor = destructiveRed,
        onClick = { onSelect("Delete") },
    )
}
