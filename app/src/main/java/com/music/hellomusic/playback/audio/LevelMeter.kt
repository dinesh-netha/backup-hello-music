package com.music.hellomusic.playback.audio

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * How loud the music is right now, in [BANDS] bands from bass to treble, for
 * anything that wants to move with it. Today that is the Dynamic Island.
 *
 * Read off the samples this app is already processing in [PrecisionAudioSink],
 * so it needs neither the microphone permission nor a system `Visualizer`.
 *
 * ## In time with the speaker
 *
 * The sink works well ahead of what is heard: half a second on a phone speaker,
 * more on Bluetooth. A level is therefore filed under the moment its audio will
 * be *played*, and [read] looks up the one for now. The sink supplies the other
 * half through [clock]: the playback position it reports to Media3, which
 * already allows for the output's own delay.
 *
 * ## Cost
 *
 * Nothing while [wanted] is false, beyond reading it. On, it is four one-pole
 * filters over a mono downmix, with no allocation on the audio thread.
 *
 * Written by the audible player's playback thread and read by the main thread
 * without a lock. A torn read can only misplace one bar for one frame, which is
 * not worth making the audio thread wait for.
 */
object LevelMeter {

    const val BANDS = 5

    /** Set by whoever is drawing. Off, the audio thread skips the work altogether. */
    @Volatile
    var wanted = false

    private val times = LongArray(SIZE)
    private val levels = FloatArray(SIZE * BANDS)

    /** Entries ever written; the next one goes at this index, wrapped. */
    @Volatile
    private var written = 0

    /** Entries before this belong to audio that was thrown away by a seek. */
    @Volatile
    private var floor = 0

    /** Playback position minus the system clock, µs: constant for as long as playback runs at 1×. */
    @Volatile
    private var clockOffsetUs = 0L

    @Volatile
    private var clockAtNanos = 0L

    // ---- audio thread only ----
    private var rate = 0
    private var stride = 1
    private val coefficients = FloatArray(BANDS - 1)
    private val filters = FloatArray(BANDS - 1)
    private val energy = FloatArray(BANDS)
    private val peaks = FloatArray(BANDS) { FLOOR }
    private var hopLength = 0
    private var hopFilled = 0
    private var hopStartUs = 0L

    /** Measures one block of interleaved samples that will be heard from [startUs]. */
    fun measure(samples: FloatArray, frames: Int, channels: Int, sampleRate: Int, startUs: Long) {
        if (frames <= 0 || channels <= 0 || sampleRate <= 0) return
        if (sampleRate != rate) configure(sampleRate)
        var frame = 0
        while (frame < frames) {
            if (hopFilled == 0) hopStartUs = startUs + frame * 1_000_000L / sampleRate
            val base = frame * channels
            val x = if (channels == 1) samples[base] else (samples[base] + samples[base + 1]) * 0.5f
            var below = 0f
            for (band in 0 until BANDS - 1) {
                filters[band] += coefficients[band] * (x - filters[band])
                val part = filters[band] - below
                energy[band] += part * part
                below = filters[band]
            }
            val top = x - below
            energy[BANDS - 1] += top * top
            if (++hopFilled >= hopLength) fileHop()
            frame += stride
        }
    }

    private fun fileHop() {
        val index = written
        val at = (index and MASK) * BANDS
        for (band in 0 until BANDS) {
            val rms = sqrt(energy[band] / hopFilled)
            // Against the band's own recent best rather than full scale: treble
            // carries a fraction of the energy bass does, and a quiet track
            // should still dance.
            peaks[band] = max(max(rms, peaks[band] * PEAK_DECAY), FLOOR)
            levels[at + band] = (rms / peaks[band]).pow(CONTRAST)
            energy[band] = 0f
        }
        times[index and MASK] = hopStartUs
        hopFilled = 0
        written = index + 1
    }

    private fun configure(sampleRate: Int) {
        rate = sampleRate
        // Hi-res audio is thinned to about 48 kHz first; nobody can see the aliasing.
        stride = (sampleRate / 48_000).coerceAtLeast(1)
        val effective = sampleRate.toFloat() / stride
        for (i in coefficients.indices) {
            coefficients[i] = (1.0 - exp(-2.0 * PI * EDGES_HZ[i] / effective)).toFloat()
        }
        hopLength = (effective / HOPS_PER_SECOND).toInt().coerceAtLeast(1)
        restart()
    }

    /** The peaks are kept: they are how loud this music runs, which a seek doesn't change. */
    private fun restart() {
        filters.fill(0f)
        energy.fill(0f)
        hopFilled = 0
    }

    /** The sink dropped what it had queued: a seek, a skip, or the other player taking over. */
    fun flush() {
        floor = written
        restart()
    }

    /** The position being heard at [nanos], on the same clock [measure] is given. */
    fun clock(positionUs: Long, nanos: Long = System.nanoTime()) {
        clockOffsetUs = positionUs - nanos / 1000L
        clockAtNanos = nanos
    }

    /**
     * Copies the levels being heard at [nanos] into [into], each 0 to 1.
     *
     * False when there are none to give: nothing is playing through this phone
     * (Cast, the watch), or the audio is going out bit-perfect and skips the
     * stage this listens at.
     */
    fun read(into: FloatArray, nanos: Long = System.nanoTime()): Boolean {
        val stamped = clockAtNanos
        if (stamped == 0L || nanos - stamped > STALE_NANOS) return false
        val now = clockOffsetUs + nanos / 1000L
        val newest = written - 1
        val oldest = max(floor, written - SIZE + WRITE_MARGIN)
        var index = newest
        while (index >= oldest) {
            val age = now - times[index and MASK]
            if (age >= 0) {
                if (age > MAX_AGE_US) return false
                val at = (index and MASK) * BANDS
                for (band in 0 until BANDS) into[band] = levels[at + band].coerceIn(0f, 1f)
                return true
            }
            index--
        }
        return false
    }

    /** About eight seconds at [HOPS_PER_SECOND]: further ahead than any output buffers. */
    private const val SIZE = 512
    private const val MASK = SIZE - 1
    /** The oldest entries are about to be overwritten, so they are never read. */
    private const val WRITE_MARGIN = 8
    private const val HOPS_PER_SECOND = 60f
    private val EDGES_HZ = floatArrayOf(140f, 480f, 1_600f, 5_000f)
    /** Per hop: a loud passage stops holding the bars down after a few seconds. */
    private const val PEAK_DECAY = 0.9975f
    /** About -46 dBFS. Below it a band is silence, not a quiet peak. */
    private const val FLOOR = 0.005f
    private const val CONTRAST = 1.15f
    private const val MAX_AGE_US = 150_000L
    private const val STALE_NANOS = 1_000_000_000L
}
