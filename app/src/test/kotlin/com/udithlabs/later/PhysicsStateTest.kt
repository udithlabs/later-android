package com.udithlabs.later

import androidx.compose.ui.graphics.Color
import com.udithlabs.later.core.FoleyAudioEngine
import com.udithlabs.later.physics.ConfettiPhysicsState
import com.udithlabs.later.physics.OrbPhysicsState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class PhysicsStateTest {

    @Test
    fun orbEntersZeroFpsDeepSleepWhenIdle() {
        val orb = OrbPhysicsState()
        orb.updateSize(900f)
        orb.wake(0L)

        var slept = false
        var now = 0L
        while (now <= 16_000L && orb.isRunning) {
            now += 16L
            orb.step(
                nowMs = now,
                isReducedMotion = false,
                onCreak = {},
                onRimBoing = {},
                onEnterDeepSleep = { slept = true },
                onReducedMotionPause = {},
            )
        }

        assertTrue("Orb should enter deep sleep around 12.5-15s of idle", slept)
        assertTrue("isAsleep should be true", orb.isAsleep)
        assertFalse("isRunning should drop to false (0 FPS)", orb.isRunning)
        assertTrue("Sleep should not happen before 12.5s", now > 12_500L)
    }

    @Test
    fun reducedMotionPausesEarlyAndSchedulesSleep() {
        val orb = OrbPhysicsState()
        orb.updateSize(720f)
        orb.wake(0L)

        var scheduledDelay: Long? = null
        var now = 0L
        while (now <= 4_000L && orb.isRunning) {
            now += 16L
            orb.step(
                nowMs = now,
                isReducedMotion = true,
                onCreak = {},
                onRimBoing = {},
                onEnterDeepSleep = {},
                onReducedMotionPause = { delay -> scheduledDelay = delay },
            )
        }

        assertFalse("Reduced-motion loop should pause early", orb.isRunning)
        assertTrue("Pause should happen around 2.2s", now in 2_200L..3_200L)
        assertTrue("Sleep timer should be scheduled for remaining ~10s", (scheduledDelay ?: 0L) > 8_000L)
    }

    @Test
    fun highFrequencyPointerGazeDoesNotFreezeEyes() {
        val orb = OrbPhysicsState()
        orb.updateSize(720f)
        orb.wake(0L)

        // Simulate 240Hz pointer input (every 4ms) for 400ms
        for (t in 0L..400L step 4L) {
            orb.recordGaze(0.8f, -0.4f, t)
        }
        // Step past the 240ms lazy gaze lag
        orb.step(
            nowMs = 420L,
            isReducedMotion = false,
            onCreak = {},
            onRimBoing = {},
            onEnterDeepSleep = {},
            onReducedMotionPause = {},
        )

        assertTrue("Lazy eyes should follow high-Hz touch events", orb.lazyLookX > 0.7f)
        assertTrue("Lazy eyes Y should follow high-Hz touch events", orb.lazyLookY < -0.3f)
    }

    @Test
    fun pokeVelocityScalesProportionallyAcrossScreenDensities() {
        val smallOrb = OrbPhysicsState().apply { updateSize(360f) }
        val bigOrb = OrbPhysicsState().apply { updateSize(1080f) }

        smallOrb.applyPoke(smallOrb.cx + 40f, smallOrb.cy, 100L)
        bigOrb.applyPoke(bigOrb.cx + 120f, bigOrb.cy, 100L)

        val smallNorm = hypot(smallOrb.vx, smallOrb.vy) / smallOrb.sizePx
        val bigNorm = hypot(bigOrb.vx, bigOrb.vy) / bigOrb.sizePx
        assertEquals(smallNorm, bigNorm, 0.0005f)
    }

    @Test
    fun confettiRejectsNanOriginPinsToFloorAndHaltsAtZeroFps() {
        val confetti = ConfettiPhysicsState()
        val palette = listOf(Color.Blue, Color.Yellow)

        confetti.spawn(Float.NaN, Float.NaN, 3f, palette, isReducedMotion = false)
        assertTrue("NaN origin must be ignored", confetti.pieces.isEmpty())
        assertFalse("NaN origin must not start frame loop", confetti.isRunning)

        confetti.spawn(300f, 500f, 2f, palette, isReducedMotion = false)
        assertTrue(confetti.isRunning)

        var now = 0L
        var landedObserved = false
        while (now < 20_000L && confetti.isRunning) {
            now += 16L
            // Simulate window growing taller after landing
            val floorY = if (landedObserved) 1400f else 900f
            confetti.step(now, floorY = floorY, density = 2f)
            if (!landedObserved && confetti.pieces.any { it.landed }) {
                landedObserved = true
                // Step once more with the taller floor and verify landed tiles pin to new floorY
                now += 16L
                confetti.step(now, floorY = 1400f, density = 2f)
                assertTrue(
                    "Landed confetti must re-pin to new floorY on resize",
                    confetti.pieces.filter { it.landed }.all { it.y == 1400f },
                )
            }
        }

        assertTrue("Confetti should land before fading", landedObserved)
        assertTrue("All confetti should fade and clear", confetti.pieces.isEmpty())
        assertFalse("Confetti loop must halt at 0 FPS once cleared", confetti.isRunning)
    }

    @Test
    fun dragVelocityMatchesAcross60HzAnd120HzDisplays() {
        val orb60 = OrbPhysicsState().apply {
            updateSize(720f)
            wake(0L)
            dragging = true
            dragTX = 120f
            dragTY = 0f
        }
        val orb120 = OrbPhysicsState().apply {
            updateSize(720f)
            wake(0L)
            dragging = true
            dragTX = 120f
            dragTY = 0f
        }

        // Advance both orbs by ~100ms (6 frames at 60Hz vs 12 frames at 120Hz)
        for (step in 1..6) {
            orb60.step(step * 16L, false, {}, {}, {}, {})
        }
        for (step in 1..12) {
            orb120.step(step * 8L, false, {}, {}, {}, {})
        }

        assertEquals("Drag position should match at 60Hz vs 120Hz", orb60.x, orb120.x, 3.0f)
        assertEquals("Normalized drag velocity should match at 60Hz vs 120Hz", orb60.vx, orb120.vx, 2.5f)
    }

    @Test
    fun urgencyTremorRemainsSmoothAtHighUptime() {
        val orb = OrbPhysicsState().apply {
            updateSize(720f)
            wake(0L)
            urgency = 100f
        }
        // Simulate 10 days of device uptime (~864,000,000 ms) where 32-bit Float would quantize ms
        val tenDaysMs = 10L * 24L * 3600L * 1000L
        orb.wake(tenDaysMs)
        orb.step(tenDaysMs + 16L, false, {}, {}, {}, {})
        val r1 = orb.radii.copyOf()
        orb.step(tenDaysMs + 32L, false, {}, {}, {}, {})
        val changed = (0 until OrbPhysicsState.POINTS).any { abs(orb.radii[it] - r1[it]) > 0.0005f }
        assertTrue("Urgency tremor should still evolve smoothly after 10 days of uptime", changed)
    }

    @Test
    fun foleySynthProducesBoundedNonSilentPcmSamples() {
        val engine = FoleyAudioEngine(initialEnabled = false)
        try {
            val pcm = engine.synthesizeSquishPcm(intensity = 1.0f)
            assertTrue("Squish PCM should have ~0.24s of 44.1kHz samples", pcm.size in 10_000..11_000)
            var peak = 0
            for (s in pcm) {
                val a = abs(s.toInt())
                if (a > peak) peak = a
            }
            assertTrue("Squish PCM should not be silent (peak=$peak)", peak > 1_500)
            assertTrue(
                "Squish PCM should stay below the 0.98 limiter ceiling (peak=$peak)",
                peak < (0.98 * Short.MAX_VALUE).toInt(),
            )
        } finally {
            engine.release()
        }
    }
}
