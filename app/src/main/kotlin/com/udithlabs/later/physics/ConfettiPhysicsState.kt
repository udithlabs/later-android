package com.udithlabs.later.physics

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.random.Random

class ConfettiPiece(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val w: Float,
    val h: Float,
    var rotDeg: Float,
    val vrotDeg: Float,
    var flip: Float,
    val vflip: Float,
    val color: Color,
    var landed: Boolean = false,
    var life: Float = 1f,
    var restTimer: Float = 0f,
)

/**
 * Exhausted anti-confetti simulation.
 * Spawns weak, heavy tiles that tumble slowly, plop flat onto the bottom floor,
 * stay pinned to floorY on resize/rotation, and automatically halt the loop once faded.
 */
class ConfettiPhysicsState {
    val pieces = mutableListOf<ConfettiPiece>()

    var isRunning by mutableStateOf(false)
        private set

    var frameTick by mutableIntStateOf(0)
        private set

    private var lastFrameMs: Long = 0L

    fun spawn(
        originX: Float,
        originY: Float,
        density: Float,
        palette: List<Color>,
        isReducedMotion: Boolean,
    ) {
        if (!originX.isFinite() || !originY.isFinite() || !density.isFinite() || palette.isEmpty()) return
        val count = if (isReducedMotion) 2 else 4
        for (i in 0 until count) {
            pieces.add(
                ConfettiPiece(
                    x = originX + (Random.nextFloat() - 0.5f) * 28f * density,
                    y = originY,
                    vx = (Random.nextFloat() - 0.5f) * 2.2f * density,
                    vy = -(2.4f + Random.nextFloat() * 2.0f) * density,
                    w = (11f + Random.nextFloat() * 6f) * density,
                    h = (6f + Random.nextFloat() * 4f) * density,
                    rotDeg = Random.nextFloat() * 180f,
                    vrotDeg = (Random.nextFloat() - 0.5f) * 4.5f,
                    flip = Random.nextFloat() * PI.toFloat(),
                    vflip = 0.04f + Random.nextFloat() * 0.04f,
                    color = palette[Random.nextInt(palette.size)],
                ),
            )
        }
        if (pieces.size > 36) {
            pieces.subList(0, pieces.size - 36).clear()
        }
        if (!isRunning) {
            lastFrameMs = 0L
            isRunning = true
        }
        frameTick++
    }

    fun pauseForBackground() {
        isRunning = false
        lastFrameMs = 0L
    }

    fun resumeIfNeeded() {
        if (pieces.isNotEmpty() && !isRunning) {
            lastFrameMs = 0L
            isRunning = true
        }
    }

    fun step(nowMs: Long, floorY: Float, density: Float): Boolean {
        if (!isRunning) return false
        val rawDelta = if (lastFrameMs > 0L) (nowMs - lastFrameMs).toFloat() else 16.667f
        val dt = rawDelta.coerceIn(0.25f, 34f) / 16.667f
        lastFrameMs = nowMs

        val vxDamp = 0.975f.pow(dt)
        val vyDamp = 0.985f.pow(dt)

        for (i in pieces.lastIndex downTo 0) {
            val p = pieces[i]
            if (!p.landed) {
                p.vy += 0.095f * density * dt
                p.vx *= vxDamp
                p.vy *= vyDamp
                p.x += p.vx * dt
                p.y += p.vy * dt
                p.rotDeg += p.vrotDeg * dt
                p.flip += p.vflip * dt

                if (p.y >= floorY) {
                    p.y = floorY
                    if (abs(p.vy) > 0.7f * density) {
                        p.vy *= -0.18f
                        p.vx *= 0.45f
                    } else {
                        p.vy = 0f
                        p.vx = 0f
                        p.landed = true
                    }
                }
            } else {
                p.y = floorY
                p.restTimer += dt
                if (p.restTimer > 380f) {
                    p.life -= 0.012f * dt
                }
            }

            if (p.life <= 0f) {
                pieces.removeAt(i)
            }
        }

        frameTick++
        if (pieces.isEmpty()) {
            isRunning = false
            return false
        }
        return true
    }
}
