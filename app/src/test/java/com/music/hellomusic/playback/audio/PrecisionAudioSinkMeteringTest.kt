package com.music.hellomusic.playback.audio

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import com.music.hellomusic.playback.EqualizerProcessor
import com.music.hellomusic.playback.SpatialAudioProcessor
import com.music.hellomusic.playback.TransitionFilterProcessor
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

/** [LevelMeter] as [PrecisionAudioSink] feeds it. */
@androidx.annotation.OptIn(UnstableApi::class)
class PrecisionAudioSinkMeteringTest {

    /** Keeps every byte it is given, and plays from wherever it is told to be. */
    private class RecordingSink : ForwardingAudioSink(PrecisionAudioSinkTest.FakeAudioSink()) {
        val bytes = ByteArrayOutputStream()
        var positionUs = 0L

        override fun getCurrentPositionUs(sourceEnded: Boolean): Long = positionUs

        override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
            while (buffer.hasRemaining()) bytes.write(buffer.get().toInt())
            return true
        }
    }

    private var audible = true

    private fun sink(delegate: AudioSink) = PrecisionAudioSink(
        delegate = delegate,
        dspChain = DspChain(SpatialAudioProcessor(), EqualizerProcessor(), TransitionFilterProcessor()),
        enableFloatOutput = false,
        isAudible = { audible },
    ).apply {
        val format = Format.Builder()
            .setSampleMimeType(MimeTypes.AUDIO_RAW)
            .setPcmEncoding(C.ENCODING_PCM_16BIT)
            .setChannelCount(2)
            .setSampleRate(48_000)
            .build()
        configure(AudioSink.AudioSinkConfig.Builder(format).build())
    }

    /** One second of bass, in the sized pieces a decoder would hand over. */
    private fun PrecisionAudioSink.playSecond(startUs: Long) {
        val chunk = 4_800
        for (c in 0 until 10) {
            val buffer = ByteBuffer.allocateDirect(chunk * 4).order(ByteOrder.nativeOrder())
            for (i in 0 until chunk) {
                val v = (sin(2 * PI * 80 * (c * chunk + i) / 48_000) * 20_000).toInt().toShort()
                buffer.putShort(v).putShort(v)
            }
            buffer.flip()
            handleBuffer(buffer, startUs + c * 100_000L, 1)
        }
    }

    private val levels = FloatArray(LevelMeter.BANDS)

    @After
    fun off() {
        LevelMeter.wanted = false
        LevelMeter.flush()
    }

    @Test
    fun watchingTheMusicDoesNotChangeIt() {
        val quiet = RecordingSink().also { sink(it).playSecond(0) }
        LevelMeter.wanted = true
        val watched = RecordingSink().also { sink(it).playSecond(0) }
        assertTrue(watched.bytes.size() == 48_000 * 4)
        assertArrayEquals(quiet.bytes.toByteArray(), watched.bytes.toByteArray())
    }

    @Test
    fun levelsFollowThePositionTheSinkReports() {
        LevelMeter.wanted = true
        val delegate = RecordingSink()
        val sink = sink(delegate)
        sink.playSecond(1_000_000_000_000L)
        delegate.positionUs = 1_000_000_500_000L
        sink.getCurrentPositionUs(false)
        assertTrue(LevelMeter.read(levels))
        assertTrue("bass ${levels[0]}", levels[0] > 0.4f)

        sink.flush()
        sink.getCurrentPositionUs(false)
        assertFalse(LevelMeter.read(levels))
    }

    /** Mid-crossfade both players are writing. Only the one being listened to counts. */
    @Test
    fun theSilentPlayerIsNotMeasured() {
        LevelMeter.wanted = true
        audible = false
        val delegate = RecordingSink()
        val sink = sink(delegate)
        sink.playSecond(0)
        delegate.positionUs = 500_000L
        sink.getCurrentPositionUs(false)
        assertFalse(LevelMeter.read(levels))
    }
}
