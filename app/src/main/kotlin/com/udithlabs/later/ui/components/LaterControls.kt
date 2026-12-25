package com.udithlabs.later.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.udithlabs.later.ui.theme.LocalLaterPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val EaseLazy = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val EaseHeavy = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
private val EaseSlump = CubicBezierEasing(0.34f, 0.08f, 0.24f, 1f)
private val EaseGravitySlide = CubicBezierEasing(0.55f, 0.02f, 0.35f, 1.18f)

@Composable
fun LaterWordmark(
    isNudged: Boolean,
    isReducedMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalLaterPalette.current
    val dotOffsetX by animateFloatAsState(
        targetValue = if (isNudged && !isReducedMotion) 10f else 0f,
        animationSpec = tween(durationMillis = 850, easing = EaseLazy),
        label = "brandDotX",
    )
    val dotRot by animateFloatAsState(
        targetValue = if (isNudged && !isReducedMotion) 160f else 0f,
        animationSpec = tween(durationMillis = 850, easing = EaseLazy),
        label = "brandDotRot",
    )
    val density = LocalDensity.current

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = "Nudge the period",
                onClick = onClick,
            )
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            text = "later",
            style = MaterialTheme.typography.displaySmall,
            color = palette.ink,
        )
        Text(
            text = ".",
            style = MaterialTheme.typography.displaySmall,
            color = palette.accent,
            modifier = Modifier.graphicsLayer {
                translationX = dotOffsetX * density.density
                rotationZ = dotRot
                transformOrigin = TransformOrigin(0.5f, 0.85f)
            },
        )
    }
}

@Composable
fun SoundPillButton(
    isEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
) {
    val palette = LocalLaterPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, tween(140), label = "soundScale")

    val bg = if (isEnabled) palette.surfaceRaised else palette.surface
    val borderColor = if (isEnabled) palette.accentSoft else palette.hairline
    val tint = if (isEnabled) palette.accent else palette.inkMuted

    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                contentDescription = if (isEnabled) "Sound on. Tap to mute" else "Sound muted. Tap to enable"
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(RoundedCornerShape(999.dp))
                .background(bg)
                .border(1.dp, borderColor, RoundedCornerShape(999.dp))
                .padding(horizontal = if (showLabel) 12.dp else 9.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SoundIcon(isEnabled = isEnabled, tint = tint, modifier = Modifier.size(16.dp))
            if (showLabel) {
                Text(
                    text = if (isEnabled) "sound" else "muted",
                    style = MaterialTheme.typography.labelMedium,
                    color = tint,
                )
            }
        }
    }
}

@Composable
fun LazyOdometer(
    digits: String,
    doneCount: Int,
    isDoneTeasing: Boolean,
    isReducedMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalLaterPalette.current
    val safeDigits = digits.padStart(6, '0').takeLast(6)
    val doneScale by animateFloatAsState(
        targetValue = if (isDoneTeasing) 1.18f else 1f,
        animationSpec = tween(280, easing = EaseHeavy),
        label = "doneTease",
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier.clearAndSetSemantics {
                contentDescription = "${safeDigits.chunked(2).joinToString(":")} wasted"
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                for (i in 0 until 6) {
                    if (i == 2 || i == 4) {
                        Text(
                            text = ":",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFeatureSettings = "tnum",
                            ),
                            color = palette.ink.copy(alpha = 0.45f),
                            modifier = Modifier.padding(horizontal = 1.dp),
                        )
                    }
                    OdometerDigitSlot(
                        digit = safeDigits[i],
                        color = palette.ink,
                        isReducedMotion = isReducedMotion,
                    )
                }
            }
            Text(
                text = "wasted",
                style = MaterialTheme.typography.labelMedium,
                color = palette.inkMuted,
            )
        }

        Row(
            modifier = Modifier.clearAndSetSemantics {
                contentDescription = "$doneCount things done"
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = doneCount.toString(),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                color = if (isDoneTeasing) palette.accent else palette.ink,
                modifier = Modifier.graphicsLayer {
                    scaleX = doneScale
                    scaleY = doneScale
                    translationY = if (isDoneTeasing) -2.dp.toPx() else 0f
                },
            )
            Text(
                text = "things done",
                style = MaterialTheme.typography.labelMedium,
                color = palette.inkMuted,
            )
        }
    }
}

@Composable
private fun OdometerDigitSlot(
    digit: Char,
    color: Color,
    isReducedMotion: Boolean,
) {
    AnimatedContent(
        targetState = digit,
        transitionSpec = {
            if (isReducedMotion) {
                fadeIn(tween(80)) togetherWith fadeOut(tween(80))
            } else {
                (slideInVertically(tween(300, easing = EaseHeavy)) { -it / 2 } + fadeIn(tween(240))) togetherWith
                    (slideOutVertically(tween(220, easing = EaseHeavy)) { it / 2 } + fadeOut(tween(180)))
            }
        },
        label = "odoDigit",
    ) { ch ->
        Text(
            text = ch.toString(),
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            color = color,
        )
    }
}

@Composable
fun DoSomethingButton(
    label: String,
    percentText: String,
    progress: Float,
    progressVisible: Boolean,
    progressDurationMs: Int,
    mistPulseId: Int,
    isReducedMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalLaterPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.975f else 1f, tween(130), label = "doScale")

    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(
            durationMillis = if (progressDurationMs <= 0) 1 else progressDurationMs,
            easing = EaseLazy,
        ),
        label = "doProgress",
    )
    val fillAlpha by animateFloatAsState(
        targetValue = if (progressVisible) 1f else 0f,
        animationSpec = tween(durationMillis = if (progressVisible) 120 else 480),
        label = "doFillAlpha",
    )

    val mistAlpha = remember { Animatable(0f) }
    val mistScale = remember { Animatable(0.85f) }
    var lastHandledMistId by remember { mutableIntStateOf(mistPulseId) }
    LaunchedEffect(mistPulseId) {
        if (mistPulseId == lastHandledMistId) return@LaunchedEffect
        lastHandledMistId = mistPulseId
        if (mistPulseId == 0 || isReducedMotion) return@LaunchedEffect
        mistAlpha.snapTo(0.85f)
        mistScale.snapTo(0.85f)
        coroutineScope {
            launch { mistScale.animateTo(1.35f, tween(580, easing = EaseHeavy)) }
            launch { mistAlpha.animateTo(0f, tween(600, easing = EaseHeavy)) }
        }
    }

    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .height(50.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (pressed) 1.dp else 4.dp,
                shape = shape,
                ambientColor = palette.orbShadow,
                spotColor = palette.orbShadow,
            )
            .clip(shape)
            .background(if (pressed) palette.accentDeep else palette.accent)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        // GPU-composited scaleX progress bar
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = fillAlpha
                    scaleX = animatedProgress
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.18f),
                            palette.warm.copy(alpha = 0.48f),
                        ),
                    ),
                ),
        )

        // Mist evaporation burst on 99% fizzle
        if (mistAlpha.value > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = mistAlpha.value
                        scaleX = mistScale.value
                        scaleY = mistScale.value
                    }
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.55f), Color.Transparent),
                        ),
                    ),
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 12.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = palette.accentInk,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (percentText.isNotEmpty()) {
                Text(
                    text = percentText,
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = palette.accentInk.copy(alpha = 0.86f),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
fun ProductivityGravitySwitch(
    isOn: Boolean,
    isTilting: Boolean,
    isSlidingBack: Boolean,
    isReducedMotion: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    spreadLayout: Boolean = false,
) {
    val palette = LocalLaterPalette.current
    val tiltDeg by animateFloatAsState(
        targetValue = if (isTilting && !isReducedMotion) -12f else 0f,
        animationSpec = tween(durationMillis = 560, easing = EaseSlump),
        label = "prodTilt",
    )
    val thumbOffsetX by animateDpAsState(
        targetValue = if (isOn) 32.dp else 0.dp,
        animationSpec = tween(
            durationMillis = if (isSlidingBack && !isReducedMotion) 700 else 220,
            easing = if (isSlidingBack) EaseGravitySlide else EaseHeavy,
        ),
        label = "prodThumb",
    )
    val ledColor = if (isOn) palette.warm else palette.recessInner

    Row(
        modifier = modifier
            .height(48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
                onClick = onToggle,
            )
            .semantics {
                stateDescription = if (isOn) "On" else "Off"
                contentDescription = "Productivity switch"
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (spreadLayout) Arrangement.SpaceBetween else Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "Productivity",
                style = MaterialTheme.typography.labelMedium,
                color = palette.inkMuted,
                maxLines = 1,
            )
            Canvas(modifier = Modifier.size(10.dp)) {
                if (isOn) {
                    drawCircle(color = palette.warmGlow, radius = size.minDimension * 0.72f)
                }
                drawCircle(color = ledColor, radius = 3.5.dp.toPx())
            }
        }

        // Physical recessed pill track — tilts cleanly on its own pivot without clipping neighbors
        Box(
            modifier = Modifier
                .graphicsLayer {
                    rotationZ = tiltDeg
                    translationY = if (isTilting && !isReducedMotion) 2.dp.toPx() else 0f
                }
                .width(66.dp)
                .height(34.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.recess)
                .border(1.dp, palette.hairline, RoundedCornerShape(999.dp))
                .padding(4.dp),
        ) {
            // Labels placed on opposite sides so the open track displays the current state
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .align(Alignment.CenterStart)
                    .padding(start = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "on",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.ink,
                    modifier = Modifier.alpha(if (isOn) 1f else 0f),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .align(Alignment.CenterEnd)
                    .padding(end = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "off",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.inkSoft,
                    modifier = Modifier.alpha(if (isOn) 0f else 1f),
                )
            }

            // Weighted sliding thumb (lambda offset defers state reads to layout phase)
            Box(
                modifier = Modifier
                    .offset { IntOffset(thumbOffsetX.roundToPx(), 0) }
                    .size(26.dp)
                    .shadow(3.dp, CircleShape)
                    .clip(CircleShape)
                    .background(if (isOn) palette.warm else palette.knobSurface)
                    .border(
                        width = 1.dp,
                        color = if (isOn) Color.White.copy(alpha = 0.35f) else palette.knobBorder,
                        shape = CircleShape,
                    ),
            )
        }
    }
}

@Composable
fun UrgencyHydraulicSlider(
    value: Float,
    onDragStart: () -> Unit,
    onValueChange: (Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalLaterPalette.current
    var trackWidthPx by remember { mutableFloatStateOf(1f) }
    val density = LocalDensity.current
    val knobSizePx = with(density) { 22.dp.toPx() }
    val pct = value.coerceIn(0f, 100f)

    val latestDragStart by rememberUpdatedState(onDragStart)
    val latestValueChange by rememberUpdatedState(onValueChange)
    val latestDragEnd by rememberUpdatedState(onDragEnd)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Urgency",
                style = MaterialTheme.typography.labelMedium,
                color = palette.inkMuted,
            )
            Text(
                text = "${pct.roundToInt()}%",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                color = palette.ink,
            )
        }

        // Full 48dp touch height for ergonomic thumb dragging (Material 3 minimum)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .onSizeChanged { sz -> trackWidthPx = sz.width.coerceAtLeast(1).toFloat() }
                .semantics {
                    contentDescription = "Urgency slider, ${pct.roundToInt()} percent"
                    progressBarRangeInfo = ProgressBarRangeInfo(pct, 0f..100f)
                    setProgress { target ->
                        latestDragStart()
                        latestValueChange(target.coerceIn(0f, 100f))
                        latestDragEnd()
                        true
                    }
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        latestDragStart()

                        fun posToPct(xPx: Float): Float {
                            val usable = (trackWidthPx - knobSizePx).coerceAtLeast(1f)
                            val clamped = (xPx - knobSizePx * 0.5f).coerceIn(0f, usable)
                            return (clamped / usable) * 100f
                        }

                        latestValueChange(posToPct(down.position.x))
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                                latestValueChange(posToPct(change.position.x))
                                change.consume()
                            }
                        } finally {
                            latestDragEnd()
                        }
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            // Sunken track
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.recess),
            ) {
                // 5 subtle recessed tick dots
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(5) {
                        Box(
                            modifier = Modifier
                                .size(2.5.dp)
                                .clip(CircleShape)
                                .background(palette.inkSoft.copy(alpha = 0.45f)),
                        )
                    }
                }

                // Gradient fill scaled via GPU transform
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = pct / 100f
                            transformOrigin = TransformOrigin(0f, 0.5f)
                        }
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(palette.accent, palette.warm),
                            ),
                        ),
                )
            }

            // Tactile ceramic knob
            val travelPx = (trackWidthPx - knobSizePx).coerceAtLeast(0f)
            val knobX = ((pct / 100f) * travelPx).roundToInt()
            Box(
                modifier = Modifier
                    .offset { IntOffset(knobX, 0) }
                    .size(22.dp)
                    .shadow(3.dp, CircleShape)
                    .clip(CircleShape)
                    .background(palette.knobSurface)
                    .border(1.5.dp, palette.knobBorder, CircleShape),
            )
        }
    }
}

@Composable
fun NapModeButton(
    isNight: Boolean,
    onToggle: (Offset) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalLaterPalette.current
    var centerInRoot by remember { mutableStateOf(Offset.Unspecified) }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, tween(130), label = "napScale")

    val shape = RoundedCornerShape(16.dp)
    val bg = if (isNight) palette.accentSoft else palette.recess
    val borderColor = if (isNight) palette.accent else palette.hairline

    Row(
        modifier = modifier
            .height(48.dp)
            .onGloballyPositioned { coords ->
                centerInRoot = coords.boundsInRoot().center
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(bg)
            .border(1.dp, borderColor, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = { onToggle(centerInRoot) },
            )
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
    ) {
        if (isNight) {
            SunIcon(tint = palette.ink, modifier = Modifier.size(17.dp))
        } else {
            MoonIcon(tint = palette.ink, modifier = Modifier.size(17.dp))
        }
        Text(
            text = if (isNight) "Daylight" else "Nap mode",
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
            ),
            color = palette.ink,
            maxLines = 1,
        )
    }
}

@Composable
fun AchieveButton(
    onAchieve: (Offset) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalLaterPalette.current
    var topCenterInRoot by remember { mutableStateOf(Offset.Unspecified) }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, tween(130), label = "achieveScale")

    val shape = RoundedCornerShape(16.dp)

    Row(
        modifier = modifier
            .height(48.dp)
            .onGloballyPositioned { coords ->
                val bounds = coords.boundsInRoot()
                topCenterInRoot = Offset(bounds.center.x, bounds.top)
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(palette.recess)
            .border(1.dp, palette.hairline, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = { onAchieve(topCenterInRoot) },
            )
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
    ) {
        SparkleIcon(tint = palette.ink, modifier = Modifier.size(17.dp))
        Text(
            text = "Achieve",
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
            ),
            color = palette.ink,
            maxLines = 1,
        )
    }
}

// ------------------------------------------------------------------------
// Custom Unified 1.6dp Stroke Icons (Zero Emoji / Zero External Icon Packs)
// ------------------------------------------------------------------------

@Composable
private fun SoundIcon(isEnabled: Boolean, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val sw = 1.6.dp.toPx()
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val w = size.width
        val h = size.height

        val speaker = Path().apply {
            moveTo(w * 0.48f, h * 0.25f)
            lineTo(w * 0.29f, h * 0.40f)
            lineTo(w * 0.16f, h * 0.40f)
            lineTo(w * 0.16f, h * 0.60f)
            lineTo(w * 0.29f, h * 0.60f)
            lineTo(w * 0.48f, h * 0.75f)
            close()
        }
        drawPath(speaker, color = tint, style = stroke)

        if (isEnabled) {
            drawArc(
                color = tint,
                startAngle = -42f,
                sweepAngle = 84f,
                useCenter = false,
                topLeft = Offset(w * 0.50f, h * 0.34f),
                size = androidx.compose.ui.geometry.Size(w * 0.24f, h * 0.32f),
                style = stroke,
            )
            drawArc(
                color = tint,
                startAngle = -46f,
                sweepAngle = 92f,
                useCenter = false,
                topLeft = Offset(w * 0.54f, h * 0.22f),
                size = androidx.compose.ui.geometry.Size(w * 0.36f, h * 0.56f),
                style = stroke,
            )
        } else {
            drawLine(tint, Offset(w * 0.67f, h * 0.40f), Offset(w * 0.86f, h * 0.60f), sw, StrokeCap.Round)
            drawLine(tint, Offset(w * 0.86f, h * 0.40f), Offset(w * 0.67f, h * 0.60f), sw, StrokeCap.Round)
        }
    }
}

@Composable
private fun MoonIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val sw = 1.6.dp.toPx()
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.80f, h * 0.60f)
            cubicTo(w * 0.62f, h * 0.66f, w * 0.38f, h * 0.48f, w * 0.42f, h * 0.20f)
            cubicTo(w * 0.20f, h * 0.26f, w * 0.14f, h * 0.56f, w * 0.28f, h * 0.74f)
            cubicTo(w * 0.44f, h * 0.90f, w * 0.72f, h * 0.84f, w * 0.80f, h * 0.60f)
            close()
        }
        drawPath(path, color = tint, style = stroke)
    }
}

@Composable
private fun SunIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val sw = 1.6.dp.toPx()
        val c = Offset(size.width * 0.5f, size.height * 0.5f)
        val r = size.minDimension * 0.18f
        drawCircle(tint, radius = r, center = c, style = Stroke(width = sw))
        for (i in 0 until 8) {
            val a = (i * PI / 4.0)
            val inner = size.minDimension * 0.31f
            val outer = size.minDimension * 0.42f
            drawLine(
                color = tint,
                start = Offset(c.x + (cos(a) * inner).toFloat(), c.y + (sin(a) * inner).toFloat()),
                end = Offset(c.x + (cos(a) * outer).toFloat(), c.y + (sin(a) * outer).toFloat()),
                strokeWidth = sw,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun SparkleIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val sw = 1.6.dp.toPx()
        val c = Offset(size.width * 0.5f, size.height * 0.5f)
        for (i in 0 until 8) {
            val a = (i * PI / 4.0)
            val inner = size.minDimension * 0.22f
            val outer = size.minDimension * 0.39f
            drawLine(
                color = tint,
                start = Offset(c.x + (cos(a) * inner).toFloat(), c.y + (sin(a) * inner).toFloat()),
                end = Offset(c.x + (cos(a) * outer).toFloat(), c.y + (sin(a) * outer).toFloat()),
                strokeWidth = sw,
                cap = StrokeCap.Round,
            )
        }
    }
}
