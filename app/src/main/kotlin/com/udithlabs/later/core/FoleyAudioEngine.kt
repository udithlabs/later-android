package com.udithlabs.later.core

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure Kotlin real-time PCM physical foley synthesizer using Android AudioTrack.
 * Synthesizes squish, stretch-creak, rubbery boing, splash, switch clicks, fizzle,
 * pop, and nap chimes with zero bundled audio files and zero speech synthesis.
 */
class FoleyAudioEngine(initialEnabled: Boolean = true) {
    @Volatile
    var enabled: Boolean = initialEnabled

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val activeTracks = ConcurrentLinkedQueue<AudioTrack>()
    private val playbackGeneration = AtomicInteger(0)

    fun squish(intensity: Float = 1f) {
        if (!enabled) return
        val gen = playbackGeneration.get()
        scope.launch {
            if (!enabled || playbackGeneration.get() != gen) return@launch
            val out = synthesizeSquishPcm(intensity)
            playPcm(out, 0.24, gen)
        }
    }

    internal fun synthesizeSquishPcm(intensity: Float = 1f): ShortArray {
        val amt = intensity.coerceIn(0.5f, 1.35f)
        val jitter = 0.92 + Random.nextDouble() * 0.16
        val durSec = 0.24
        val n = (SAMPLE_RATE * durSec).toInt()
        val out = ShortArray(n)

        val lpf = BiquadFilter()
        val bpf = BiquadFilter()
        var phase = 0.0

        for (i in 0 until n) {
            val t = i.toDouble() / SAMPLE_RATE

            // Membrane pitch bend: 132Hz -> 248Hz (42ms) -> 76Hz (210ms)
            val freq = if (t < 0.042) {
                expLerp(132.0 * jitter, 248.0 * jitter * amt, t / 0.042)
            } else {
                expLerp(248.0 * jitter * amt, 76.0 * jitter, ((t - 0.042) / 0.168).coerceIn(0.0, 1.0))
            }
            phase += freq / SAMPLE_RATE
            val tri = 4.0 * kotlin.math.abs((phase % 1.0) - 0.5) - 1.0

            val lpfCut = expLerp(980.0 * jitter, 240.0, (t / 0.20).coerceIn(0.0, 1.0))
            if (i % 16 == 0) lpf.setLowPass(lpfCut, 4.2)
            val bodyEnv = envAttackDecay(t, 0.016, 0.22)
            val body = lpf.process(tri) * bodyEnv * 0.42 * amt

            // Juicy wet-air squelch noise puff
            var squelch = 0.0
            if (t < 0.145) {
                val bpfFreq = if (t < 0.065) {
                    expLerp(1450.0 * jitter, 540.0 * jitter, t / 0.065)
                } else {
                    expLerp(540.0 * jitter, 860.0 * jitter, ((t - 0.065) / 0.065).coerceIn(0.0, 1.0))
                }
                if (i % 16 == 0) bpf.setBandPass(bpfFreq, 5.4)
                val white = Random.nextDouble() * 2.0 - 1.0
                val noiseEnv = envAttackDecay(t, 0.018, 0.14)
                squelch = bpf.process(white) * noiseEnv * 0.34 * amt
            }

            out[i] = floatToPcm16(body + squelch)
        }
        return out
    }

    fun creak(stretch: Float = 0.5f) {
        if (!enabled) return
        val gen = playbackGeneration.get()
        scope.launch {
            if (!enabled || playbackGeneration.get() != gen) return@launch
            val s = stretch.coerceIn(0f, 1f).toDouble()
            val grains = 5 + Random.nextInt(3)
            val offsets = DoubleArray(grains)
            var cursor = 0.0
            for (g in 0 until grains) {
                offsets[g] = cursor
                cursor += 0.017 + Random.nextDouble() * 0.016
            }
            val durSec = cursor + 0.032
            val n = (SAMPLE_RATE * durSec).toInt()
            val mix = DoubleArray(n)

            for (g in 0 until grains) {
                val progress = g.toDouble() / (grains - 1).coerceAtLeast(1)
                val pitch = (210.0 + s * 170.0 + progress * 85.0) * (0.94 + Random.nextDouble() * 0.12)
                val bpf = BiquadFilter().apply { setBandPass(520.0 + s * 360.0 + progress * 140.0, 7.5) }
                val peak = 0.36 * (0.65 + 0.35 * sin(progress * PI))
                val startSample = (offsets[g] * SAMPLE_RATE).toInt()
                val grainLen = (0.022 * SAMPLE_RATE).toInt()
                var phase = 0.0

                for (j in 0 until grainLen) {
                    val idx = startSample + j
                    if (idx >= n) break
                    val t = j.toDouble() / SAMPLE_RATE
                    val f = expLerp(pitch, pitch * 0.84, (t / 0.018).coerceIn(0.0, 1.0))
                    phase += f / SAMPLE_RATE
                    val saw = 2.0 * (phase % 1.0) - 1.0
                    val env = envAttackDecay(t, 0.004, 0.020)
                    mix[idx] += bpf.process(saw) * env * peak
                }
            }

            val out = ShortArray(n) { floatToPcm16(mix[it]) }
            playPcm(out, durSec, gen)
        }
    }

    fun boing(strength: Float = 1f) {
        if (!enabled) return
        val gen = playbackGeneration.get()
        scope.launch {
            if (!enabled || playbackGeneration.get() != gen) return@launch
            val amt = strength.coerceIn(0.55f, 1.4f).toDouble()
            val jitter = 0.94 + Random.nextDouble() * 0.12
            val durSec = 0.46
            val n = (SAMPLE_RATE * durSec).toInt()
            val out = ShortArray(n)
            val lpf = BiquadFilter().apply { setLowPass(820.0, 0.85) }
            var phase = 0.0
            var lfoPhase = 0.0

            for (i in 0 until n) {
                val t = i.toDouble() / SAMPLE_RATE
                val baseFreq = if (t < 0.068) {
                    expLerp(102.0 * jitter, (185.0 + amt * 42.0) * jitter, t / 0.068)
                } else {
                    expLerp((185.0 + amt * 42.0) * jitter, 124.0 * jitter, ((t - 0.068) / 0.372).coerceIn(0.0, 1.0))
                }
                val lfoRate = expLerp(13.5, 7.5, (t / 0.44).coerceIn(0.0, 1.0))
                val lfoDepth = expLerp(34.0 * amt, 0.5, (t / 0.44).coerceIn(0.0, 1.0))
                lfoPhase += lfoRate / SAMPLE_RATE
                val instFreq = (baseFreq + sin(2.0 * PI * lfoPhase) * lfoDepth).coerceAtLeast(40.0)
                phase += instFreq / SAMPLE_RATE
                val sig = sin(2.0 * PI * phase)
                val env = envAttackDecay(t, 0.018, 0.44)
                out[i] = floatToPcm16(lpf.process(sig) * env * 0.46 * amt)
            }
            playPcm(out, durSec, gen)
        }
    }

    fun splash() = playSimpleTone(245.0, 520.0, 0.10, Wave.SINE, 0.28)

    fun clickOn() = playSimpleTone(410.0, 360.0, 0.095, Wave.TRIANGLE, 0.28)

    fun clickOff() = playSimpleTone(240.0, 145.0, 0.165, Wave.TRIANGLE, 0.28)

    fun pop() {
        val j = 0.92 + Random.nextDouble() * 0.16
        playSimpleTone(265.0 * j, 170.0 * j, 0.135, Wave.SINE, 0.28)
    }

    fun toggleOnChime() = playSimpleTone(294.0, 330.0, 0.22, Wave.SINE, 0.26)

    fun fizzle() {
        if (!enabled) return
        val gen = playbackGeneration.get()
        scope.launch {
            if (!enabled || playbackGeneration.get() != gen) return@launch
            val durSec = 0.44
            val n = (SAMPLE_RATE * durSec).toInt()
            val mix = DoubleArray(n)
            renderToneInto(mix, 0.0, 310.0, 196.0, 0.26, Wave.SINE, 0.24)
            renderToneInto(mix, 0.09, 220.0, 164.0, 0.32, Wave.SINE, 0.21)
            val out = ShortArray(n) { floatToPcm16(mix[it]) }
            playPcm(out, durSec, gen)
        }
    }

    fun nap(toNight: Boolean) {
        if (!enabled) return
        val gen = playbackGeneration.get()
        scope.launch {
            if (!enabled || playbackGeneration.get() != gen) return@launch
            val durSec = 0.70
            val n = (SAMPLE_RATE * durSec).toInt()
            val mix = DoubleArray(n)
            if (toNight) {
                renderToneInto(mix, 0.0, 330.0, 247.0, 0.45, Wave.SINE, 0.24)
                renderToneInto(mix, 0.12, 247.0, 196.0, 0.55, Wave.SINE, 0.19)
            } else {
                renderToneInto(mix, 0.0, 247.0, 330.0, 0.42, Wave.SINE, 0.24)
                renderToneInto(mix, 0.12, 330.0, 392.0, 0.52, Wave.SINE, 0.19)
            }
            val out = ShortArray(n) { floatToPcm16(mix[it]) }
            playPcm(out, durSec, gen)
        }
    }

    fun stopAll() {
        playbackGeneration.incrementAndGet()
        while (true) {
            val track = activeTracks.poll() ?: break
            safeRelease(track)
        }
    }

    fun release() {
        scope.cancel()
        stopAll()
    }

    private enum class Wave { SINE, TRIANGLE }

    private fun playSimpleTone(startHz: Double, endHz: Double, durSec: Double, wave: Wave, gain: Double) {
        if (!enabled) return
        val gen = playbackGeneration.get()
        scope.launch {
            if (!enabled || playbackGeneration.get() != gen) return@launch
            val n = (SAMPLE_RATE * (durSec + 0.02)).toInt()
            val mix = DoubleArray(n)
            renderToneInto(mix, 0.0, startHz, endHz, durSec, wave, gain)
            val out = ShortArray(n) { floatToPcm16(mix[it]) }
            playPcm(out, durSec + 0.02, gen)
        }
    }

    private fun renderToneInto(
        mix: DoubleArray,
        delaySec: Double,
        startHz: Double,
        endHz: Double,
        durSec: Double,
        wave: Wave,
        gain: Double,
    ) {
        val startIdx = (delaySec * SAMPLE_RATE).toInt()
        val len = (durSec * SAMPLE_RATE).toInt()
        val lpf = BiquadFilter().apply { setLowPass(1600.0, 0.707) }
        var phase = 0.0
        for (i in 0 until len) {
            val idx = startIdx + i
            if (idx >= mix.size) break
            val t = i.toDouble() / SAMPLE_RATE
            val f = expLerp(startHz, endHz.coerceAtLeast(40.0), (t / durSec).coerceIn(0.0, 1.0))
            phase += f / SAMPLE_RATE
            val raw = when (wave) {
                Wave.SINE -> sin(2.0 * PI * phase)
                Wave.TRIANGLE -> 4.0 * kotlin.math.abs((phase % 1.0) - 0.5) - 1.0
            }
            val env = envAttackDecay(t, 0.014, durSec)
            mix[idx] += lpf.process(raw) * env * gain
        }
    }

    private suspend fun playPcm(samples: ShortArray, durSec: Double, gen: Int) {
        if (!enabled || playbackGeneration.get() != gen) return
        // Cap concurrent static AudioTracks to avoid exhausting native audio mixer slots
        while (activeTracks.size >= MAX_CONCURRENT_VOICES) {
            val oldest = activeTracks.poll() ?: break
            safeRelease(oldest)
        }

        val minBytes = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(2)
        val paddedSamples = if (samples.size * 2 < minBytes) {
            samples.copyOf((minBytes + 1) / 2)
        } else {
            samples
        }
        val byteLen = paddedSamples.size * 2
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(byteLen)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
        } catch (_: Throwable) {
            return
        }

        var addedToActive = false
        try {
            // MODE_STATIC starts in STATE_NO_STATIC_DATA until write() populates the buffer;
            // only STATE_UNINITIALIZED indicates native construction failure before write().
            if (track.state == AudioTrack.STATE_UNINITIALIZED) {
                return
            }
            val written = track.write(paddedSamples, 0, paddedSamples.size)
            if (written <= 0 || track.state != AudioTrack.STATE_INITIALIZED ||
                !enabled || playbackGeneration.get() != gen
            ) {
                return
            }
            activeTracks.add(track)
            addedToActive = true
            if (!enabled || playbackGeneration.get() != gen) {
                return
            }
            track.play()
            delay((durSec * 1000).toLong() + 45L)
        } catch (_: Throwable) {
            // Audio output unavailable or scope cancelled
        } finally {
            // Single-owner release: release if never queued, or if we win removal from activeTracks
            if (!addedToActive || activeTracks.remove(track)) {
                safeRelease(track)
            }
        }
    }

    private fun safeRelease(track: AudioTrack) {
        try {
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                track.stop()
            }
        } catch (_: Throwable) {
        }
        try {
            track.release()
        } catch (_: Throwable) {
        }
    }

    private fun expLerp(a: Double, b: Double, t: Double): Double {
        if (a <= 0.0 || b <= 0.0) return a + (b - a) * t
        return a * (b / a).pow(t.coerceIn(0.0, 1.0))
    }

    private fun envAttackDecay(t: Double, attack: Double, total: Double): Double {
        if (t < 0.0 || t >= total) return 0.0
        if (t < attack) return (t / attack).coerceIn(0.0, 1.0)
        val u = ((t - attack) / (total - attack).coerceAtLeast(0.001)).coerceIn(0.0, 1.0)
        return exp(-6.2 * u) * (1.0 - u)
    }

    private fun floatToPcm16(sample: Double): Short {
        val clamped = sample.coerceIn(-0.98, 0.98)
        return (clamped * Short.MAX_VALUE).toInt().toShort()
    }

    private class BiquadFilter {
        private var b0 = 1.0
        private var b1 = 0.0
        private var b2 = 0.0
        private var a1 = 0.0
        private var a2 = 0.0
        private var x1 = 0.0
        private var x2 = 0.0
        private var y1 = 0.0
        private var y2 = 0.0

        fun setLowPass(cutoffHz: Double, q: Double) {
            val w0 = 2.0 * PI * cutoffHz.coerceIn(40.0, SAMPLE_RATE * 0.45) / SAMPLE_RATE
            val c = cos(w0)
            val alpha = sin(w0) / (2.0 * q.coerceAtLeast(0.2))
            val a0 = 1.0 + alpha
            b0 = ((1.0 - c) * 0.5) / a0
            b1 = (1.0 - c) / a0
            b2 = ((1.0 - c) * 0.5) / a0
            a1 = (-2.0 * c) / a0
            a2 = (1.0 - alpha) / a0
        }

        fun setBandPass(centerHz: Double, q: Double) {
            val w0 = 2.0 * PI * centerHz.coerceIn(60.0, SAMPLE_RATE * 0.45) / SAMPLE_RATE
            val c = cos(w0)
            val alpha = sin(w0) / (2.0 * q.coerceAtLeast(0.3))
            val a0 = 1.0 + alpha
            b0 = alpha / a0
            b1 = 0.0
            b2 = -alpha / a0
            a1 = (-2.0 * c) / a0
            a2 = (1.0 - alpha) / a0
        }

        fun process(x: Double): Double {
            val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1
            x1 = x
            y2 = y1
            y1 = y
            return y
        }
    }

    private companion object {
        const val SAMPLE_RATE = 44100
        const val MAX_CONCURRENT_VOICES = 4
    }
}
