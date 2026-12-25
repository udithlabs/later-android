package com.udithlabs.later

import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.udithlabs.later.ui.LaterScreen
import com.udithlabs.later.ui.LaterViewModel
import com.udithlabs.later.ui.theme.LaterTheme

class MainActivity : ComponentActivity() {
    private val viewModel: LaterViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val initialNight = viewModel.uiState.value.isNightMode
        applyEdgeToEdgeBars(isNight = initialNight)
        window.decorView.setBackgroundColor(if (initialNight) 0xFF131822.toInt() else 0xFFE5E9E2.toInt())
        viewModel.updateReducedMotion(isSystemReducedMotion())

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            var isForeground by remember { mutableStateOf(true) }
            var reducedMotion by remember { mutableStateOf(isSystemReducedMotion()) }

            LaunchedEffect(uiState.isNightMode) {
                applyEdgeToEdgeBars(isNight = uiState.isNightMode)
                window.decorView.setBackgroundColor(
                    if (uiState.isNightMode) 0xFF131822.toInt() else 0xFFE5E9E2.toInt(),
                )
            }

            LifecycleEventEffect(Lifecycle.Event.ON_START) {
                isForeground = true
                reducedMotion = isSystemReducedMotion()
                viewModel.updateReducedMotion(reducedMotion)
                viewModel.onForeground()
            }

            LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
                isForeground = false
                viewModel.onBackground()
            }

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
