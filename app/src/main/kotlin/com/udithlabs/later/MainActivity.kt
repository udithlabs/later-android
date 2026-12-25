package com.udithlabs.later

import android.graphics.Color
import android.media.AudioManager
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.udithlabs.later.ui.LaterScreen
import com.udithlabs.later.ui.LaterViewModel
import com.udithlabs.later.ui.theme.DayLaterPalette
import com.udithlabs.later.ui.theme.LaterTheme
import com.udithlabs.later.ui.theme.NightLaterPalette

class MainActivity : ComponentActivity() {
    private val viewModel: LaterViewModel by viewModels()
    private var isForeground by mutableStateOf(true)
    private var reducedMotion by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Route hardware volume keys to Media stream so users adjust foley volume naturally
        volumeControlStream = AudioManager.STREAM_MUSIC

        val initialNight = viewModel.uiState.value.isNightMode
        applyEdgeToEdgeBars(isNight = initialNight)
        window.decorView.setBackgroundColor(
            (if (initialNight) NightLaterPalette.bg else DayLaterPalette.bg).toArgb(),
        )
        reducedMotion = isSystemReducedMotion()
        viewModel.updateReducedMotion(reducedMotion)

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(uiState.isNightMode) {
                applyEdgeToEdgeBars(isNight = uiState.isNightMode)
                window.decorView.setBackgroundColor(
                    (if (uiState.isNightMode) NightLaterPalette.bg else DayLaterPalette.bg).toArgb(),
                )
            }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                LaterTheme(isNight = uiState.isNightMode) {
                    LaterScreen(
                        uiState = uiState,
                        orb = viewModel.orb,
                        confetti = viewModel.confetti,
                        isForeground = isForeground,
                        isReducedMotion = reducedMotion,
                        onBrandNudge = viewModel::onBrandNudge,
                        onToggleSound = viewModel::toggleSound,
                        onOrbWake = viewModel::wakeOrb,
                        onOrbPoke = { x, y -> viewModel.onOrbPoke(localX = x, localY = y) },
                        onDishSplash = viewModel::onDishSplash,
                        onOrbDragStart = viewModel::onOrbDragStarted,
                        onOrbStretchCreak = viewModel::onOrbStretchCreak,
                        onOrbRimBoing = viewModel::onOrbRimBoing,
                        onOrbReleaseAfterDrag = viewModel::onOrbReleasedAfterDrag,
                        onOrbEnterDeepSleep = viewModel::onOrbEnteredDeepSleep,
                        onOrbReducedMotionPause = viewModel::scheduleReducedMotionSleep,
                        onDoSomething = viewModel::onDoSomethingClicked,
                        onToggleProductivity = viewModel::onProductivityToggled,
                        onUrgencyDragStart = viewModel::onUrgencyDragStart,
                        onUrgencyChanged = viewModel::onUrgencyChanged,
                        onUrgencyDragEnd = viewModel::onUrgencyDragEnd,
                        onToggleNapMode = viewModel::toggleNapMode,
                        onAchieve = viewModel::onAchieveClicked,
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        isForeground = true
        reducedMotion = isSystemReducedMotion()
        viewModel.updateReducedMotion(reducedMotion)
        viewModel.onForeground()
    }

    override fun onStop() {
        super.onStop()
        isForeground = false
        // Preserve in-flight tasks, urgency, and audio across screen rotation / folding
        if (!isChangingConfigurations) {
            viewModel.onBackground()
        }
    }

    private fun applyEdgeToEdgeBars(isNight: Boolean) {
        val style = if (isNight) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    private fun isSystemReducedMotion(): Boolean {
        return try {
            val scale = Settings.Global.getFloat(
                contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
            scale == 0f
        } catch (_: Throwable) {
            false
        }
    }
}
