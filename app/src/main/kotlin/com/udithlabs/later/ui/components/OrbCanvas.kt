package com.udithlabs.later.ui.components

import android.os.SystemClock
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.udithlabs.later.physics.OrbPhysicsState
import com.udithlabs.later.ui.theme.LocalLaterPalette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

@Composable
fun OrbDishStage(
    orb: OrbPhysicsState,
    isForeground: Boolean,
    isReducedMotion: Boolean,
    onWake: () -> Unit,
    onPoke: (Float, Float) -> Unit,
    onSplash: (Float, Float) -> Unit,
    onDragStart: () -> Unit,
    onStretchCreak: (Float) -> Unit,
    onRimBoing: () -> Unit,
    onReleaseAfterDrag: (Float) -> Unit,
    onEnterDeepSleep: () -> Unit,
    onReducedMotionPause: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalLaterPalette.current
    val orbPath = remember { Path() }
    val pointXs = remember { FloatArray(OrbPhysicsState.POINTS) }
    val pointYs = remember { FloatArray(OrbPhysicsState.POINTS) }
    val orbColorStops = remember(palette) {
        arrayOf(0f to palette.orbTop, 0.55f to palette.orbMid, 1f to palette.orbDeep)
    }
    val shadowColorStops = remember(palette) {
        arrayOf(
            0f to palette.orbShadow,
            0.55f to palette.orbShadow.copy(alpha = palette.orbShadow.alpha * 0.45f),
            1f to Color.Transparent,
        )
    }
    val specColors = remember(palette) { listOf(palette.orbSpec, Color.Transparent) }

    val latestOnWake by rememberUpdatedState(onWake)
    val latestOnPoke by rememberUpdatedState(onPoke)
    val latestOnSplash by rememberUpdatedState(onSplash)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnStretchCreak by rememberUpdatedState(onStretchCreak)
    val latestOnRimBoing by rememberUpdatedState(onRimBoing)
    val latestOnReleaseAfterDrag by rememberUpdatedState(onReleaseAfterDrag)
    val latestOnEnterDeepSleep by rememberUpdatedState(onEnterDeepSleep)
    val latestOnReducedMotionPause by rememberUpdatedState(onReducedMotionPause)

    // Dedicated Compose frame loop — halts completely (0 FPS) when orb sleeps or app backgrounds
    LaunchedEffect(orb.isRunning, isForeground, isReducedMotion) {
        if (!orb.isRunning || !isForeground) return@LaunchedEffect
        while (orb.isRunning && isForeground) {
            withFrameNanos {
                val nowMs = SystemClock.uptimeMillis()
                orb.step(
                    nowMs = nowMs,
                    isReducedMotion = isReducedMotion,
                    onCreak = latestOnStretchCreak,
                    onRimBoing = latestOnRimBoing,
                    onEnterDeepSleep = latestOnEnterDeepSleep,
                    onReducedMotionPause = latestOnReducedMotionPause,
                )
            }
        }
    }

    Box(
        modifier = modifier.aspectRatio(1f),
        contentAlignment = Alignment.Center,
    ) {
        // Outer subtle hairline rim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(1.dp, palette.hairline, CircleShape)
                .padding(10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .onSizeChanged { size ->
                        val minDim = min(size.width, size.height).toFloat()
                        if (minDim > 0f) orb.updateSize(minDim)
                    }
                    .semantics {
                        role = Role.Button
                        contentDescription = "Lazy orb. Tap to poke or drag it around its dish."
                        onClick {
                            latestOnPoke(orb.cx + orb.x, orb.cy + orb.y)
                            true
                        }
                    }
                    .pointerInput(orb) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val downPos = down.position
                            val now = SystemClock.uptimeMillis()
                            latestOnWake()
                            orb.recordGaze(
                                (downPos.x / size.width.coerceAtLeast(1) * 2f) - 1f,
                                (downPos.y / size.height.coerceAtLeast(1) * 2f) - 1f,
                                now,
                            )

                            val distToOrb = hypot(
                                downPos.x - (orb.cx + orb.x),
                                downPos.y - (orb.cy + orb.y),
                            )
                            if (distToOrb > orb.baseRadius * 1.18f) {
                                latestOnSplash(downPos.x, downPos.y)
                                return@awaitEachGesture
                            }

                            down.consume()
                            orb.dragging = true
                            orb.dragMoved = false
                            orb.lastCreakDist = hypot(orb.x, orb.y)
                            orb.dragOffsetX = downPos.x - (orb.cx + orb.x)
                            orb.dragOffsetY = downPos.y - (orb.cy + orb.y)
                            orb.dragTX = orb.x
                            orb.dragTY = orb.y

                            val touchSlopPx = viewConfiguration.touchSlop.coerceAtLeast(12f)
                            var releasedNormally = false
                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                        ?: break
                                    if (!change.pressed) {
                                        releasedNormally = true
                                        change.consume()
                                        break
                                    }
                                    val pos = change.position
                                    val tNow = SystemClock.uptimeMillis()
                                    latestOnWake()
                                    orb.recordGaze(
                                        (pos.x / size.width.coerceAtLeast(1) * 2f) - 1f,
                                        (pos.y / size.height.coerceAtLeast(1) * 2f) - 1f,
                                        tNow,
                                    )
                                    if (!orb.dragMoved && hypot(pos.x - downPos.x, pos.y - downPos.y) > touchSlopPx) {
                                        orb.dragMoved = true
                                        latestOnDragStart()
                                    }
                                    orb.dragTX = pos.x - orb.cx - orb.dragOffsetX
                                    orb.dragTY = pos.y - orb.cy - orb.dragOffsetY
                                    change.consume()
                                }
                            } finally {
                                val wasMoved = orb.dragMoved
                                orb.dragging = false
                                if (wasMoved) {
                                    val stretchDist = hypot(orb.x, orb.y)
                                    val maxTravel = (orb.sizePx * 0.2f).coerceAtLeast(40f)
                                    val stretchRatio = min(1.2f, 0.65f + (stretchDist / maxTravel) * 0.65f)
                                    latestOnReleaseAfterDrag(stretchRatio)
                                } else if (releasedNormally) {
                                    latestOnPoke(downPos.x, downPos.y)
                                }
                            }
                        }
                    }
                    .drawWithCache {
                        val side = min(size.width, size.height)
                        val center = Offset(size.width * 0.5f, size.height * 0.5f)
                        val dishRadius = side * 0.5f
                        val dishBrush = if (side > 0f) {
                            Brush.radialGradient(
                                colorStops = arrayOf(
                                    0f to palette.surface,
                                    0.84f to palette.recess,
                                    1f to palette.recessInner,
                                ),
                                center = Offset(size.width * 0.34f, size.height * 0.28f),
                                radius = side * 0.92f,
                            )
                        } else {
                            null
                        }
                        val rimBrush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = if (palette.isNight) 0.34f else 0.08f),
                                Color.Transparent,
                                Color.White.copy(alpha = if (palette.isNight) 0.05f else 0.42f),
                            ),
                        )
                        val rimStroke = Stroke(width = side * 0.045f)
                        val rippleStroke = Stroke(width = 1.6.dp.toPx())
                        val orbRimStroke = Stroke(width = 1.5.dp.toPx())
                        val browStrokeWidth = 2.2.dp.toPx()
                        val shadowShiftPx = 4.dp.toPx()
                        val sheenAmpPx = 4.dp.toPx()
                        val eyeOffsetPx = 2.dp.toPx()
                        val minEyeHeightPx = 2.8.dp.toPx()
                        val arcStroke = Stroke(
                            width = max(2.6.dp.toPx(), side * 0.275f * 0.036f),
                            cap = StrokeCap.Round,
                        )

                        onDrawBehind {
                            // Observe frameTick so ONLY this draw layer redraws on physics updates
                            @Suppress("UNUSED_VARIABLE")
                            val tick = orb.frameTick
                            if (side <= 0f || dishBrush == null) return@onDrawBehind

                            // 0. Cached sculpted recessed stone dish background + inner rim depth
                            drawCircle(
                                brush = dishBrush,
                                radius = dishRadius,
                                center = center,
                            )
                            drawCircle(
                                brush = rimBrush,
                                radius = dishRadius,
                                center = center,
                                style = rimStroke,
                            )

                            // 1. Concentric ripples on the stone dish
                            for (i in 0 until orb.ripples.size) {
                                val rp = orb.ripples[i]
                                drawCircle(
                                    color = palette.orbRipple.copy(alpha = rp.alpha.coerceIn(0f, 1f)),
                                    radius = rp.radius,
                                    center = Offset(rp.x, rp.y),
                                    style = rippleStroke,
                                )
                            }

                            val ox = orb.cx + orb.x
                            val oy = orb.cy + orb.y
                            val baseR = orb.baseRadius

                            // 2. Soft offset contact shadow (pure radial gradient, zero blur overhead)
                            val shRx = baseR * (0.98f + orb.sleepiness * 0.1f)
                            val shRy = baseR * 0.34f
                            val shadowOffsetX = ox + shadowShiftPx
                            val shadowOffsetY = oy + baseR * 0.88f
                            withTransform({
                                translate(left = shadowOffsetX, top = shadowOffsetY)
                                scale(scaleX = 1f, scaleY = shRy / shRx, pivot = Offset.Zero)
                            }) {
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colorStops = shadowColorStops,
                                        center = Offset.Zero,
                                        radius = shRx,
                                    ),
                                    radius = shRx,
                                    center = Offset.Zero,
                                )
                            }

                            // 3. Smooth closed quadratic spline around the 32 soft-body vertices
                            val count = OrbPhysicsState.POINTS
                            val twoPi = 2f * PI.toFloat()
                            for (i in 0 until count) {
                                val a = (i.toFloat() / count) * twoPi
                                val r = baseR * orb.radii[i]
                                pointXs[i] = ox + cos(a) * r
                                pointYs[i] = oy + sin(a) * r
                            }

                            orbPath.reset()
                            val startMidX = (pointXs[count - 1] + pointXs[0]) * 0.5f
                            val startMidY = (pointYs[count - 1] + pointYs[0]) * 0.5f
                            orbPath.moveTo(startMidX, startMidY)
                            for (i in 0 until count) {
                                val next = (i + 1) % count
                                val midX = (pointXs[i] + pointXs[next]) * 0.5f
                                val midY = (pointYs[i] + pointYs[next]) * 0.5f
                                orbPath.quadraticTo(pointXs[i], pointYs[i], midX, midY)
                            }
                            orbPath.close()

                            // Rich tactile wax/ceramic gradient fill
                            drawPath(
                                path = orbPath,
                                brush = Brush.radialGradient(
                                    colorStops = orbColorStops,
                                    center = Offset(ox - baseR * 0.34f, oy - baseR * 0.36f),
                                    radius = baseR * 1.38f,
                                ),
                            )

                            // Rim highlight stroke
                            drawPath(
                                path = orbPath,
                                color = palette.orbRim,
                                style = orbRimStroke,
                            )

                            // Clipped soft caustic sheen crescent (dt-normalized via orb.phase)
                            clipPath(orbPath) {
                                val sheenDrift = sin((orb.phase * 0.65f).toDouble()).toFloat() * sheenAmpPx
                                val sheenCenter = Offset(ox - baseR * 0.32f + sheenDrift, oy - baseR * 0.38f)
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = specColors,
                                        center = sheenCenter,
                                        radius = baseR * 0.64f,
                                    ),
                                    radius = baseR * 0.64f,
                                    center = sheenCenter,
                                )
                            }

                            // 4. Minimalist half-lidded sleepy eyes / closed sleeping arcs / annoyed brows
                            val lookX = orb.lazyLookX * (baseR * 0.11f) * (1f - orb.sleepiness)
                            val lookY = orb.lazyLookY * (baseR * 0.08f) * (1f - orb.sleepiness) +
                                orb.sleepiness * (baseR * 0.04f)
                            val eyeSpread = baseR * 0.28f
                            val eyeCenterY = oy - baseR * 0.04f + lookY
                            val blinkFactor = if (orb.blinking) 1f - abs(1f - orb.blinkProgress) else 0f
                            val lidClosed = min(1f, max(blinkFactor, orb.sleepiness * 0.98f))
                            val annoyed = if (orb.urgency > 35f) (orb.urgency - 35f) / 65f else 0f

                            var sideIdx = 0
                            while (sideIdx < 2) {
                                val sideSign = if (sideIdx == 0) -1 else 1
                                val ex = ox + sideSign * eyeSpread + lookX
                                val ey = eyeCenterY

                                if (lidClosed > 0.72f) {
                                    val arcR = baseR * 0.095f
                                    drawArc(
                                        color = palette.orbEye,
                                        startAngle = 36f,
                                        sweepAngle = 108f,
                                        useCenter = false,
                                        topLeft = Offset(ex - arcR, ey - eyeOffsetPx - arcR),
                                        size = Size(arcR * 2f, arcR * 2f),
                                        style = arcStroke,
                                    )
                                } else {
                                    val eyeW = baseR * 0.14f
                                    val openH = max(
                                        minEyeHeightPx,
                                        baseR * (0.045f + orb.wideEyes * 0.075f) *
                                            (1f - lidClosed * 0.85f) *
                                            (1f - annoyed * 0.45f),
                                    )
                                    drawRoundRect(
                                        color = palette.orbEye,
                                        topLeft = Offset(ex - eyeW * 0.5f, ey - openH * 0.5f),
                                        size = Size(eyeW, openH),
                                        cornerRadius = CornerRadius(openH * 0.5f, openH * 0.5f),
                                    )

                                    if (annoyed > 0.15f) {
                                        val browY = ey - baseR * 0.11f
                                        val tilt = sideSign * annoyed * baseR * 0.042f
                                        drawLine(
                                            color = palette.orbEye,
                                            start = Offset(ex - eyeW * 0.65f, browY - tilt),
                                            end = Offset(ex + eyeW * 0.65f, browY + tilt),
                                            strokeWidth = browStrokeWidth,
                                            cap = StrokeCap.Round,
                                        )
                                    }
                                }
                                sideIdx++
                            }
                        }
                    },
            )
        }
    }
}
