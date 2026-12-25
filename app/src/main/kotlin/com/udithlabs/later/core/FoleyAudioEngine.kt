package com.udithlabs.later.core

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure Kotlin real-time PCM physical foley synthesizer using Android AudioTrack.
 * Pre-renders a compact PCM bank (~320 KB) on a background thread and reuses a small
 * LRU pool of MODE_STATIC AudioTracks via reloadStaticData() for instant low-latency foley
 * with zero bundled audio files and zero speech synthesis.
 */
class FoleyAudioEngine(initialEnabled: Boolean = true) {
    @Volatile
    var enabled: Boolean = initialEnabled

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val playbackGeneration = AtomicInteger(0)

    private enum class SoundKey {
        SQUISH_0, SQUISH_1, SQUISH_2,
        CREAK_LOW, CREAK_MID, CREAK_HIGH,
        BOING_0, BOING_1, BOING_2,
        SPLASH, CLICK_ON, CLICK_OFF,
        POP_0, POP_1,
        TOGGLE_CHIME, FIZZLE,
        NAP_NIGHT, NAP_DAY,
    }

    private enum class Wave { SINE, TRIANGLE }

    private val pcmCache = ConcurrentHashMap<SoundKey, ShortArray>()

    // Synchronized LRU pool of at most MAX_POOLED_TRACKS live MODE_STATIC AudioTracks
    private val poolLock = Any()
    private val trackPool = LinkedHashMap<SoundKey, AudioTrack>(MAX_POOLED_TRACKS + 1, 0.75f, true)

    private var squishCursor = 0
    private var boingCursor = 0
    private var popCursor = 0

    init {
        if (initialEnabled) {
            prewarmAsync()
        }
    }

    private fun prewarmAsync() {
        scope.launch {
            for (key in SoundKey.entries) {
                pcmCache.computeIfAbsent(key) { renderKeyPcm(it) }
            }
        }
    }

    fun squish(intensity: Float = 1f) {
        if (!enabled) return
        val key = when (squishCursor++ % 3) {
            0 -> SoundKey.SQUISH_0
            1 -> SoundKey.SQUISH_1
            else -> SoundKey.SQUISH_2
        }
        val gain = intensity.coerceIn(0.65f, 1.15f)
        playCached(key, volume = gain.coerceAtMost(1f))
    }

    fun creak(stretch: Float = 0.5f) {
        if (!enabled) return
        val key = when {
            stretch < 0.36f -> SoundKey.CREAK_LOW
            stretch < 0.72f -> SoundKey.CREAK_MID
            else -> SoundKey.CREAK_HIGH
        }
        playCached(key)
    }

    fun boing(strength: Float = 1f) {
        if (!enabled) return
        val key = when (boingCursor++ % 3) {
            0 -> SoundKey.BOING_0
            1 -> SoundKey.BOING_1
            else -> SoundKey.BOING_2
        }
        playCached(key, volume = strength.coerceIn(0.6f, 1f))
    }

    fun splash() = playCached(SoundKey.SPLASH)

    fun clickOn() = playCached(SoundKey.CLICK_ON)

    fun clickOff() = playCached(SoundKey.CLICK_OFF)

    fun pop() {
        val key = if (popCursor++ % 2 == 0) SoundKey.POP_0 else SoundKey.POP_1
        playCached(key)
    }

    fun toggleOnChime() = playCached(SoundKey.TOGGLE_CHIME)

    fun fizzle() = playCached(SoundKey.FIZZLE)

    fun nap(toNight: Boolean) = playCached(if (toNight) SoundKey.NAP_NIGHT else SoundKey.NAP_DAY)

    fun stopAll() {
        playbackGeneration.incrementAndGet()
        val toRelease: List<AudioTrack>
        synchronized(poolLock) {
            toRelease = trackPool.values.toList()
            trackPool.clear()
        }
        for (track in toRelease) {
            safeRelease(track)
        }
    }

    fun release() {
        scope.cancel()
        stopAll()
        pcmCache.clear()
    }

    private fun playCached(key: SoundKey, volume: Float = 1f) {
        if (!enabled) return
        val gen = playbackGeneration.get()
        scope.launch {
            if (!enabled || playbackGeneration.get() != gen) return@launch
            val pcm = pcmCache.computeIfAbsent(key) { renderKeyPcm(it) }
            if (!enabled || playbackGeneration.get() != gen) return@launch
            playFromPool(key, pcm, volume.coerceIn(0.1f, 1f), gen)
        }
    }

    private fun playFromPool(key: SoundKey, samples: ShortArray, volume: Float, gen: Int) {
        var toRelease: AudioTrack? = null
        synchronized(poolLock) {
            if (!enabled || playbackGeneration.get() != gen) return
            val existing = trackPool[key]
            if (existing != null && existing.state == AudioTrack.STATE_INITIALIZED) {
                try {
                    if (existing.playState != AudioTrack.PLAYSTATE_STOPPED) {
                        existing.stop()
                    }
                    existing.reloadStaticData()
                    existing.setVolume(volume)
                    existing.play()
                    return
                } catch (_: Throwable) {
                    trackPool.remove(key)
                    toRelease = existing
                }
            }
        }
        toRelease?.let { safeRelease(it) }

        // Build native AudioTrack outside poolLock so stopAll() on Main thread never blocks
        val created = buildStaticTrack(samples) ?: return
        var evicted: AudioTrack? = null
        var discardCreated = false
        synchronized(poolLock) {
            if (!enabled || playbackGeneration.get() != gen) {
                discardCreated = true
            } else {
                val raced = trackPool.remove(key)
                if (raced != null) {
                    evicted = raced
                } else if (trackPool.size >= MAX_POOLED_TRACKS) {
                    val oldestKey = trackPool.keys.firstOrNull()
                    if (oldestKey != null) {
                        evicted = trackPool.remove(oldestKey)
                    }
                }
                try {
                    created.setVolume(volume)
                    created.play()
                    trackPool[key] = created
                } catch (_: Throwable) {
                    discardCreated = true
                }
            }
        }
        if (discardCreated) safeRelease(created)
        evicted?.let { safeRelease(it) }
    }

    private fun buildStaticTrack(samples: ShortArray): AudioTrack? {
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
                .setBufferSizeInBytes(paddedSamples.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
        } catch (_: Throwable) {
            return null
        }

        // MODE_STATIC starts in STATE_NO_STATIC_DATA until write() populates the buffer;
        // only STATE_UNINITIALIZED indicates native construction failure before write().
        if (track.state == AudioTrack.STATE_UNINITIALIZED) {
            safeRelease(track)
            return null
        }
        val written = try {
            track.write(paddedSamples, 0, paddedSamples.size)
        } catch (_: Throwable) {
            -1
        }
        if (written <= 0 || track.state != AudioTrack.STATE_INITIALIZED) {
            safeRelease(track)
            return null
        }
        return track
    }

    private fun renderKeyPcm(key: SoundKey): ShortArray = when (key) {
        SoundKey.SQUISH_0 -> synthesizeSquishPcm(intensity = 1.0f, jitter = 0.94, seed = 101)
        SoundKey.SQUISH_1 -> synthesizeSquishPcm(intensity = 1.0f, jitter = 1.01, seed = 202)
        SoundKey.SQUISH_2 -> synthesizeSquishPcm(intensity = 1.0f, jitter = 1.07, seed = 303)
        SoundKey.CREAK_LOW -> synthesizeCreakPcm(stretch = 0.25f, seed = 401)
        SoundKey.CREAK_MID -> synthesizeCreakPcm(stretch = 0.55f, seed = 402)
        SoundKey.CREAK_HIGH -> synthesizeCreakPcm(stretch = 0.88f, seed = 403)
        SoundKey.BOING_0 -> synthesizeBoingPcm(strength = 0.92f, jitter = 0.95)
        SoundKey.BOING_1 -> synthesizeBoingPcm(strength = 1.02f, jitter = 1.01)
        SoundKey.BOING_2 -> synthesizeBoingPcm(strength = 1.12f, jitter = 1.06)
        SoundKey.SPLASH -> synthesizeSimpleTonePcm(245.0, 520.0, 0.10, Wave.SINE, 0.28)
        SoundKey.CLICK_ON -> synthesizeSimpleTonePcm(410.0, 360.0, 0.095, Wave.TRIANGLE, 0.28)
        SoundKey.CLICK_OFF -> synthesizeSimpleTonePcm(240.0, 145.0, 0.165, Wave.TRIANGLE, 0.28)
        SoundKey.POP_0 -> synthesizeSimpleTonePcm(252.0, 162.0, 0.135, Wave.SINE, 0.28)
        SoundKey.POP_1 -> synthesizeSimpleTonePcm(282.0, 182.0, 0.135, Wave.SINE, 0.28)
        SoundKey.TOGGLE_CHIME -> synthesizeSimpleTonePcm(294.0, 330.0, 0.22, Wave.SINE, 0.26)
        SoundKey.FIZZLE -> synthesizeFizzlePcm()
        SoundKey.NAP_NIGHT -> synthesizeNapPcm(toNight = true)
        SoundKey.NAP_DAY -> synthesizeNapPcm(toNight = false)
    }

    internal fun synthesizeSquishPcm(
        intensity: Float = 1f,
        jitter: Double = 1.0,
        seed: Int = 101,
    ): ShortArray {
        val rng = Random(seed)
        val amt = intensity.coerceIn(0.5f, 1.35f)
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
            val tri = 4.0 * abs((phase % 1.0) - 0.5) - 1.0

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
                val white = rng.nextDouble() * 2.0 - 1.0
                val noiseEnv = envAttackDecay(t, 0.018, 0.14)
                squelch = bpf.process(white) * noiseEnv * 0.34 * amt
            }

            out[i] = floatToPcm16(body + squelch)
        }
        return out
    }

    private fun synthesizeCreakPcm(stretch: Float, seed: Int): ShortArray {
        val rng = Random(seed)
        val s = stretch.coerceIn(0f, 1f).toDouble()
        val grains = 6
        val offsets = DoubleArray(grains)
        var cursor = 0.0
        for (g in 0 until grains) {
            offsets[g] = cursor
            cursor += 0.017 + rng.nextDouble() * 0.016
        }
        val durSec = cursor + 0.032
        val n = (SAMPLE_RATE * durSec).toInt()
        val mix = DoubleArray(n)

        for (g in 0 until grains) {
            val progress = g.toDouble() / (grains - 1).coerceAtLeast(1)
            val pitch = (210.0 + s * 170.0 + progress * 85.0) * (0.94 + rng.nextDouble() * 0.12)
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
        return ShortArray(n) { floatToPcm16(mix[it]) }
    }

    private fun synthesizeBoingPcm(strength: Float, jitter: Double): ShortArray {
        val amt = strength.coerceIn(0.55f, 1.4f).toDouble()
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
        return out
    }

    private fun synthesizeSimpleTonePcm(
        startHz: Double,
        endHz: Double,
        durSec: Double,
        wave: Wave,
        gain: Double,
    ): ShortArray {
        val n = (SAMPLE_RATE * (durSec + 0.02)).toInt()
        val mix = DoubleArray(n)
        renderToneInto(mix, 0.0, startHz, endHz, durSec, wave, gain)
        return ShortArray(n) { floatToPcm16(mix[it]) }
    }

    private fun synthesizeFizzlePcm(): ShortArray {
        val durSec = 0.44
        val n = (SAMPLE_RATE * durSec).toInt()
        val mix = DoubleArray(n)
        renderToneInto(mix, 0.0, 310.0, 196.0, 0.26, Wave.SINE, 0.24)
        renderToneInto(mix, 0.09, 220.0, 164.0, 0.32, Wave.SINE, 0.21)
        return ShortArray(n) { floatToPcm16(mix[it]) }
    }

    private fun synthesizeNapPcm(toNight: Boolean): ShortArray {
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
        return ShortArray(n) { floatToPcm16(mix[it]) }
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
                Wave.TRIANGLE -> 4.0 * abs((phase % 1.0) - 0.5) - 1.0
            }
            val env = envAttackDecay(t, 0.014, durSec)
            mix[idx] += lpf.process(raw) * env * gain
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
        const val MAX_POOLED_TRACKS = 4
    }
}
