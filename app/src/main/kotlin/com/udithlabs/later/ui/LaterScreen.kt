package com.udithlabs.later.ui

import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.udithlabs.later.physics.ConfettiPhysicsState
import com.udithlabs.later.physics.OrbPhysicsState
import com.udithlabs.later.ui.components.AchieveButton
import com.udithlabs.later.ui.components.DoSomethingButton
import com.udithlabs.later.ui.components.LaterWordmark
import com.udithlabs.later.ui.components.LazyOdometer
import com.udithlabs.later.ui.components.NapModeButton
import com.udithlabs.later.ui.components.OrbDishStage
import com.udithlabs.later.ui.components.ProductivityGravitySwitch
import com.udithlabs.later.ui.components.SoundPillButton
import com.udithlabs.later.ui.components.UrgencyHydraulicSlider
import com.udithlabs.later.ui.theme.DayLaterPalette
import com.udithlabs.later.ui.theme.LaterTheme
import com.udithlabs.later.ui.theme.LocalLaterPalette
import com.udithlabs.later.ui.theme.NightLaterPalette
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max

private val IrisEase = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

@Composable
fun LaterScreen(
    uiState: LaterUiState,
    orb: OrbPhysicsState,
    confetti: ConfettiPhysicsState,
    isForeground: Boolean,
    isReducedMotion: Boolean,
    onBrandNudge: () -> Unit,
    onToggleSound: () -> Unit,
    onOrbWake: () -> Unit,
    onOrbPoke: (Float, Float) -> Unit,
    onDishSplash: (Float, Float) -> Unit,
    onOrbDragStart: () -> Unit,
    onOrbStretchCreak: (Float) -> Unit,
    onOrbRimBoing: () -> Unit,
    onOrbReleaseAfterDrag: (Float) -> Unit,
    onOrbEnterDeepSleep: () -> Unit,
    onOrbReducedMotionPause: (Long) -> Unit,
    onDoSomething: () -> Unit,
    onToggleProductivity: () -> Unit,
    onUrgencyDragStart: () -> Unit,
    onUrgencyChanged: (Float) -> Unit,
    onUrgencyDragEnd: () -> Unit,
    onToggleNapMode: (Offset) -> Unit,
    onAchieve: (Float, Float, Float, List<Color>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalLaterPalette.current
    val density = LocalDensity.current
    val bgColor by animateColorAsState(
        targetValue = palette.bg,
        animationSpec = tween(durationMillis = if (isReducedMotion) 180 else 520, easing = IrisEase),
        label = "bgColor",
    )
    val chromeAlpha by animateFloatAsState(
        targetValue = if (uiState.isDozing) 0.72f else 1f,
        animationSpec = tween(durationMillis = if (isReducedMotion) 200 else 1500),
        label = "chromeDozeAlpha",
    )

    // Circular iris wave animation overlay when Nap Mode toggles (skip replay on rotation)
    val irisProgress = remember { Animatable(1f) }
    var irisColor by remember { mutableStateOf(Color.Transparent) }
    var irisOrigin by remember { mutableStateOf(Offset.Unspecified) }
    var lastHandledIrisId by remember { mutableLongStateOf(uiState.irisRequest.id) }

    LaunchedEffect(uiState.irisRequest.id) {
        val req = uiState.irisRequest
        if (req.id == lastHandledIrisId) return@LaunchedEffect
        lastHandledIrisId = req.id
        if (req.id == 0L || isReducedMotion) return@LaunchedEffect
        irisOrigin = req.origin
        irisColor = if (req.toNight) NightLaterPalette.bg else DayLaterPalette.bg
        irisProgress.snapTo(0f)
        irisProgress.animateTo(1f, tween(durationMillis = 760, easing = IrisEase))
    }

    var rootWidthPx by remember { mutableFloatStateOf(0f) }
    var rootHeightPx by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { sz ->
                rootWidthPx = sz.width.toFloat()
                rootHeightPx = sz.height.toFloat()
            }
            .background(bgColor),
    ) {
        // 1. Ambient drifting afternoon window blinds / 3 AM ceiling-fan lamp wash
        AmbientRoomLayer(
            isNight = uiState.isNightMode,
            shouldAnimate = !uiState.isNightMode && !uiState.isDozing && !isReducedMotion && isForeground,
            modifier = Modifier.fillMaxSize(),
        )

        // 2. Main edge-to-edge stage
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 18.dp, vertical = 14.dp),
        ) {
            val dockMode = when {
                maxWidth >= 840.dp -> DockLayoutMode.TabletSingleRow
                maxWidth >= 560.dp -> DockLayoutMode.LandscapeTwoRow
                else -> DockLayoutMode.PhonePortrait
            }
            val isCompactWidth = maxWidth < 380.dp

            Column(
                modifier = Modifier
                    .widthIn(max = 960.dp)
                    .fillMaxSize()
                    .align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Top Bar: Wordmark + Sound pill | Rolling Idle Odometer
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(chromeAlpha),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        LaterWordmark(
                            isNudged = uiState.isBrandNudged,
                            isReducedMotion = isReducedMotion,
                            onClick = onBrandNudge,
                        )
                        SoundPillButton(
                            isEnabled = uiState.isSoundEnabled,
                            showLabel = !isCompactWidth,
                            onClick = onToggleSound,
                        )
                    }

                    LazyOdometer(
                        digits = uiState.odometerDigits,
                        doneCount = uiState.doneCount,
                        isDoneTeasing = uiState.isDoneTeasing,
                        isReducedMotion = isReducedMotion,
                    )
                }

                // Centerpiece: Recessed Stone Dish + Viscous Lazy Orb + Deadpan Status
                // Measures actual remaining height + live scaled lineHeight so status never clips
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    val tightHeight = maxHeight < 250.dp
                    val statusGap = if (tightHeight) 8.dp else 16.dp
                    val statusTextHeight = with(density) {
                        (MaterialTheme.typography.titleLarge.lineHeight * 2).toDp()
                    }
                    val reservedStatusHeight = statusGap + statusTextHeight + 8.dp
                    val maxDishCap = if (dockMode == DockLayoutMode.TabletSingleRow) 350.dp else 326.dp
                    val availHeightForDish = (maxHeight - reservedStatusHeight).coerceAtLeast(88.dp)
                    val dishSize = min(min(maxWidth * 0.80f, availHeightForDish), maxDishCap)

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        OrbDishStage(
                            orb = orb,
                            isForeground = isForeground,
                            isReducedMotion = isReducedMotion,
                            onWake = onOrbWake,
                            onPoke = onOrbPoke,
                            onSplash = onDishSplash,
                            onDragStart = onOrbDragStart,
                            onStretchCreak = onOrbStretchCreak,
                            onRimBoing = onOrbRimBoing,
                            onReleaseAfterDrag = onOrbReleaseAfterDrag,
                            onEnterDeepSleep = onOrbEnterDeepSleep,
                            onReducedMotionPause = onOrbReducedMotionPause,
                            modifier = Modifier.size(dishSize),
                        )

                        Spacer(modifier = Modifier.height(statusGap))

                        AnimatedContent(
                            targetState = uiState.statusText,
                            transitionSpec = {
                                fadeIn(tween(if (isReducedMotion) 100 else 280)) togetherWith
                                    fadeOut(tween(if (isReducedMotion) 80 else 160))
                            },
                            label = "statusLine",
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                        ) { text ->
                            Text(
                                text = text,
                                style = MaterialTheme.typography.titleLarge,
                                color = palette.inkMuted,
                                textAlign = TextAlign.Center,
                                minLines = 2,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                // Bottom Tactile Console Dock
                ConsoleDock(
                    uiState = uiState,
                    dockMode = dockMode,
                    isReducedMotion = isReducedMotion,
                    onDoSomething = onDoSomething,
                    onToggleProductivity = onToggleProductivity,
                    onUrgencyDragStart = onUrgencyDragStart,
                    onUrgencyChanged = onUrgencyChanged,
                    onUrgencyDragEnd = onUrgencyDragEnd,
                    onToggleNapMode = onToggleNapMode,
                    onAchieve = { origin ->
                        val safeX = if (origin != Offset.Unspecified && origin.x.isFinite()) {
                            origin.x
                        } else {
                            (rootWidthPx * 0.72f).coerceAtLeast(120f)
                        }
                        val safeY = if (origin != Offset.Unspecified && origin.y.isFinite()) {
                            origin.y
                        } else {
                            (rootHeightPx * 0.84f).coerceAtLeast(240f)
                        }
                        onAchieve(safeX, safeY, density.density, palette.confettiColors)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(chromeAlpha),
                )
            }
        }

        // 3. Full-viewport exhausted anti-confetti floor overlay
        val navBarBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
        ConfettiOverlay(
            confetti = confetti,
            isForeground = isForeground,
            rootHeightPx = rootHeightPx,
            bottomInsetPx = navBarBottomPx,
            modifier = Modifier.fillMaxSize(),
        )

        // 4. Circular iris wash flash overlay (pure compositor draw, non-blocking)
        if (irisProgress.value < 0.995f && irisColor != Color.Transparent) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val origin = if (irisOrigin == Offset.Unspecified) {
                    Offset(size.width * 0.5f, size.height * 0.85f)
                } else {
                    irisOrigin
                }
                val maxR = hypot(
                    max(origin.x, size.width - origin.x),
                    max(origin.y, size.height - origin.y),
                )
                val t = irisProgress.value
                val alpha = if (t < 0.55f) (1f - t * 0.5f) * 0.42f else (1f - t) * 0.65f
                drawCircle(
                    color = irisColor.copy(alpha = alpha.coerceIn(0f, 1f)),
                    radius = maxR * t,
                    center = origin,
                )
            }
        }
    }
}

@Composable
private fun AmbientRoomLayer(
    isNight: Boolean,
    shouldAnimate: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalLaterPalette.current
    // Keep as State<Float> and read strictly inside graphicsLayer so RenderThread translates
    // the static sunbeam texture on the GPU compositor with zero per-frame Canvas redraws.
    val driftState: State<Float>? = if (shouldAnimate) {
        val infinite = rememberInfiniteTransition(label = "sunbeamDrift")
        infinite.animateFloat(
            initialValue = -22f,
            targetValue = 28f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 36_000),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "sunbeamOffset",
        )
    } else {
        null
    }

    Box(modifier = modifier.clipToBounds()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (!isNight) {
                        val driftDp = driftState?.value ?: 0f
                        translationX = driftDp.dp.toPx()
                        translationY = (driftDp * 0.6f).dp.toPx()
                    }
                },
        ) {
            if (!isNight) {
                val stripePeriod = 210.dp.toPx()
                val stripeWidth = 58.dp.toPx()
                val diag = hypot(size.width, size.height)
                withTransform({
                    rotate(degrees = -28f, pivot = Offset(size.width * 0.5f, size.height * 0.5f))
                }) {
                    var x = -diag
                    while (x < diag * 2f) {
                        drawRect(
                            color = palette.sunbeamTint,
                            topLeft = Offset(x, -diag),
                            size = Size(stripeWidth, diag * 3f),
                        )
                        x += stripePeriod
                    }
                }
            } else {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x14F0C667), Color.Transparent),
                        center = Offset(size.width * 0.22f, size.height * 0.28f),
                        radius = size.maxDimension * 0.45f,
                    ),
                    radius = size.maxDimension * 0.45f,
                    center = Offset(size.width * 0.22f, size.height * 0.28f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x1A7A98FF), Color.Transparent),
                        center = Offset(size.width * 0.78f, size.height * 0.72f),
                        radius = size.maxDimension * 0.48f,
                    ),
                    radius = size.maxDimension * 0.48f,
                    center = Offset(size.width * 0.78f, size.height * 0.72f),
                )
            }
        }
    }
}

private enum class DockLayoutMode {
    PhonePortrait,
    LandscapeTwoRow,
    TabletSingleRow,
}

@Composable
private fun ConsoleDock(
    uiState: LaterUiState,
    dockMode: DockLayoutMode,
    isReducedMotion: Boolean,
    onDoSomething: () -> Unit,
    onToggleProductivity: () -> Unit,
    onUrgencyDragStart: () -> Unit,
    onUrgencyChanged: (Float) -> Unit,
    onUrgencyDragEnd: () -> Unit,
    onToggleNapMode: (Offset) -> Unit,
    onAchieve: (Offset) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalLaterPalette.current
    val dockShape = RoundedCornerShape(24.dp)

    Box(
        modifier = modifier
            .shadow(
                elevation = if (palette.isNight) 14.dp else 8.dp,
                shape = dockShape,
                ambientColor = palette.orbShadow,
                spotColor = palette.orbShadow,
            )
            .clip(dockShape)
            .background(palette.surface)
            .border(1.dp, palette.hairline, dockShape)
            .padding(
                horizontal = 14.dp,
                vertical = if (dockMode == DockLayoutMode.LandscapeTwoRow) 10.dp else 14.dp,
            ),
    ) {
        when (dockMode) {
            DockLayoutMode.TabletSingleRow -> {
                // Single Dieter-Rams horizontal instrument bar on expanded tablets (>= 840dp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    DoSomethingButton(
                        label = uiState.taskLabel,
                        percentText = uiState.taskPercentText,
                        progress = uiState.taskProgress,
                        progressVisible = uiState.taskProgressVisible,
                        progressDurationMs = uiState.taskDurationMs,
                        mistPulseId = uiState.taskMistPulseId,
                        isReducedMotion = isReducedMotion,
                        onClick = onDoSomething,
                        modifier = Modifier.weight(1.45f),
                    )

                    DockVerticalDivider()

                    ProductivityGravitySwitch(
                        isOn = uiState.prodOn,
                        isTilting = uiState.prodTilting,
                        isSlidingBack = uiState.prodSlidingBack,
                        isReducedMotion = isReducedMotion,
                        onToggle = onToggleProductivity,
                    )

                    DockVerticalDivider()

                    UrgencyHydraulicSlider(
                        value = uiState.urgencyValue,
                        onDragStart = onUrgencyDragStart,
                        onValueChange = onUrgencyChanged,
                        onDragEnd = onUrgencyDragEnd,
                        modifier = Modifier.weight(1.0f),
                    )

                    DockVerticalDivider()

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NapModeButton(isNight = uiState.isNightMode, onToggle = onToggleNapMode)
                        AchieveButton(onAchieve = onAchieve)
                    }
                }
            }

            DockLayoutMode.LandscapeTwoRow -> {
                // Compact 2-row landscape dock (560-839dp) so "Second thoughts 58%" never clips
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        DoSomethingButton(
                            label = uiState.taskLabel,
                            percentText = uiState.taskPercentText,
                            progress = uiState.taskProgress,
                            progressVisible = uiState.taskProgressVisible,
                            progressDurationMs = uiState.taskDurationMs,
                            mistPulseId = uiState.taskMistPulseId,
                            isReducedMotion = isReducedMotion,
                            onClick = onDoSomething,
                            modifier = Modifier.weight(1.15f),
                        )

                        DockVerticalDivider()

                        UrgencyHydraulicSlider(
                            value = uiState.urgencyValue,
                            onDragStart = onUrgencyDragStart,
                            onValueChange = onUrgencyChanged,
                            onDragEnd = onUrgencyDragEnd,
                            modifier = Modifier.weight(1.0f),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ProductivityGravitySwitch(
                            isOn = uiState.prodOn,
                            isTilting = uiState.prodTilting,
                            isSlidingBack = uiState.prodSlidingBack,
                            isReducedMotion = isReducedMotion,
                            onToggle = onToggleProductivity,
                            spreadLayout = true,
                            modifier = Modifier.weight(1.1f),
                        )

                        NapModeButton(
                            isNight = uiState.isNightMode,
                            onToggle = onToggleNapMode,
                            modifier = Modifier.weight(0.95f),
                        )

                        AchieveButton(
                            onAchieve = onAchieve,
                            modifier = Modifier.weight(0.95f),
                        )
                    }
                }
            }

            DockLayoutMode.PhonePortrait -> {
                // Ergonomic portrait phone dock with generous 48dp+ touch targets
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    DoSomethingButton(
                        label = uiState.taskLabel,
                        percentText = uiState.taskPercentText,
                        progress = uiState.taskProgress,
                        progressVisible = uiState.taskProgressVisible,
                        progressDurationMs = uiState.taskDurationMs,
                        mistPulseId = uiState.taskMistPulseId,
                        isReducedMotion = isReducedMotion,
                        onClick = onDoSomething,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    ProductivityGravitySwitch(
                        isOn = uiState.prodOn,
                        isTilting = uiState.prodTilting,
                        isSlidingBack = uiState.prodSlidingBack,
                        isReducedMotion = isReducedMotion,
                        onToggle = onToggleProductivity,
                        spreadLayout = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    UrgencyHydraulicSlider(
                        value = uiState.urgencyValue,
                        onDragStart = onUrgencyDragStart,
                        onValueChange = onUrgencyChanged,
                        onDragEnd = onUrgencyDragEnd,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        NapModeButton(
                            isNight = uiState.isNightMode,
                            onToggle = onToggleNapMode,
                            modifier = Modifier.weight(1f),
                        )
                        AchieveButton(
                            onAchieve = onAchieve,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DockVerticalDivider() {
    val palette = LocalLaterPalette.current
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(36.dp)
            .background(palette.hairline),
    )
}

@Composable
private fun ConfettiOverlay(
    confetti: ConfettiPhysicsState,
    isForeground: Boolean,
    rootHeightPx: Float,
    bottomInsetPx: Float,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current.density

    LaunchedEffect(confetti.isRunning, isForeground, rootHeightPx) {
        if (!confetti.isRunning || !isForeground || rootHeightPx <= 0f) return@LaunchedEffect
        while (confetti.isRunning && isForeground) {
            withFrameNanos {
                val floorY = (rootHeightPx - bottomInsetPx - 8f * density).coerceAtLeast(40f)
                confetti.step(SystemClock.uptimeMillis(), floorY, density)
            }
        }
    }

    if (confetti.pieces.isEmpty()) return

    Canvas(modifier = modifier) {
        // Observe frameTick to redraw only while pieces exist
        @Suppress("UNUSED_VARIABLE")
        val tick = confetti.frameTick
        val corner = CornerRadius(2.dp.toPx(), 2.dp.toPx())

        for (i in 0 until confetti.pieces.size) {
            val p = confetti.pieces[i]
            val scaleY = if (p.landed) 0.55f else max(0.22f, abs(cos(p.flip)))
            withTransform({
                translate(left = p.x, top = p.y)
                rotate(degrees = if (p.landed) 0f else p.rotDeg, pivot = Offset.Zero)
                scale(scaleX = 1f, scaleY = scaleY, pivot = Offset.Zero)
            }) {
                drawRoundRect(
                    color = p.color.copy(alpha = p.life.coerceIn(0f, 1f)),
                    topLeft = Offset(-p.w * 0.5f, -p.h * 0.5f),
                    size = Size(p.w, p.h),
                    cornerRadius = corner,
                )
            }
        }
    }
}

// ------------------------------------------------------------------------
// Compose Previews (Daylight Phone, Nap Mode Phone, Tablet)
// ------------------------------------------------------------------------

@Preview(name = "Daylight Phone", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun LaterDaylightPhonePreview() {
    LaterTheme(isNight = false) {
        LaterScreen(
            uiState = LaterUiState(
                isNightMode = false,
                odometerDigits = "000142",
                statusText = "settled in. moving feels optional.",
            ),
            orb = remember { OrbPhysicsState() },
            confetti = remember { ConfettiPhysicsState() },
            isForeground = false,
            isReducedMotion = true,
            onBrandNudge = {},
            onToggleSound = {},
            onOrbWake = {},
            onOrbPoke = { _, _ -> },
            onDishSplash = { _, _ -> },
            onOrbDragStart = {},
            onOrbStretchCreak = {},
            onOrbRimBoing = {},
            onOrbReleaseAfterDrag = {},
            onOrbEnterDeepSleep = {},
            onOrbReducedMotionPause = {},
            onDoSomething = {},
            onToggleProductivity = {},
            onUrgencyDragStart = {},
            onUrgencyChanged = {},
            onUrgencyDragEnd = {},
            onToggleNapMode = {},
            onAchieve = { _, _, _, _ -> },
        )
    }
}

@Preview(name = "Nap Mode Phone", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun LaterNapModePhonePreview() {
    LaterTheme(isNight = true) {
        LaterScreen(
            uiState = LaterUiState(
                isNightMode = true,
                odometerDigits = "001209",
                statusText = "lights dimmed. 3 am ceiling-fan mode.",
            ),
            orb = remember { OrbPhysicsState() },
            confetti = remember { ConfettiPhysicsState() },
            isForeground = false,
            isReducedMotion = true,
            onBrandNudge = {},
            onToggleSound = {},
            onOrbWake = {},
            onOrbPoke = { _, _ -> },
            onDishSplash = { _, _ -> },
            onOrbDragStart = {},
            onOrbStretchCreak = {},
            onOrbRimBoing = {},
            onOrbReleaseAfterDrag = {},
            onOrbEnterDeepSleep = {},
            onOrbReducedMotionPause = {},
            onDoSomething = {},
            onToggleProductivity = {},
            onUrgencyDragStart = {},
            onUrgencyChanged = {},
            onUrgencyDragEnd = {},
            onToggleNapMode = {},
            onAchieve = { _, _, _, _ -> },
        )
    }
}

@Preview(name = "Daylight Tablet", showBackground = true, widthDp = 960, heightDp = 640)
@Composable
private fun LaterTabletPreview() {
    LaterTheme(isNight = false) {
        LaterScreen(
            uiState = LaterUiState(
                isNightMode = false,
                odometerDigits = "000024",
                statusText = "merry christmas. my gift to you is zero output.",
            ),
            orb = remember { OrbPhysicsState() },
            confetti = remember { ConfettiPhysicsState() },
            isForeground = false,
            isReducedMotion = true,
            onBrandNudge = {},
            onToggleSound = {},
            onOrbWake = {},
            onOrbPoke = { _, _ -> },
            onDishSplash = { _, _ -> },
            onOrbDragStart = {},
            onOrbStretchCreak = {},
            onOrbRimBoing = {},
            onOrbReleaseAfterDrag = {},
            onOrbEnterDeepSleep = {},
            onOrbReducedMotionPause = {},
            onDoSomething = {},
            onToggleProductivity = {},
            onUrgencyDragStart = {},
            onUrgencyChanged = {},
            onUrgencyDragEnd = {},
            onToggleNapMode = {},
            onAchieve = { _, _, _, _ -> },
        )
    }
}
