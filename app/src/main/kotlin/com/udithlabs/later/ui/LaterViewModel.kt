package com.udithlabs.later.ui

import android.app.Application
import android.os.SystemClock
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.udithlabs.later.core.FoleyAudioEngine
import com.udithlabs.later.core.HapticsEngine
import com.udithlabs.later.core.PrefsStore
import com.udithlabs.later.core.SeasonalCalendar
import com.udithlabs.later.physics.ConfettiPhysicsState
import com.udithlabs.later.physics.OrbPhysicsState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

@Immutable
data class IrisTransitionRequest(
    val id: Long = 0L,
    val origin: Offset = Offset.Unspecified,
    val toNight: Boolean = false,
)

@Immutable
data class LaterUiState(
    val isNightMode: Boolean = false,
    val isSoundEnabled: Boolean = true,
    val isDozing: Boolean = false,
    val isBrandNudged: Boolean = false,
    val statusText: String = "settled in. moving feels optional.",
    val odometerDigits: String = "000000",
    val doneCount: Int = 0,
    val isDoneTeasing: Boolean = false,
    // Control 1: Do something
    val taskLabel: String = "Do something",
    val taskPercentText: String = "",
    val taskProgress: Float = 0f,
    val taskProgressVisible: Boolean = false,
    val taskDurationMs: Int = 420,
    val taskMistPulseId: Int = 0,
    // Control 2: Productivity gravity switch
    val prodOn: Boolean = false,
    val prodTilting: Boolean = false,
    val prodSlidingBack: Boolean = false,
    // Control 3: Urgency hydraulic slider
    val urgencyValue: Float = 0f,
    // Control 4: Nap mode iris wave
    val irisRequest: IrisTransitionRequest = IrisTransitionRequest(),
)

class LaterViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = PrefsStore(application)
    val audio = FoleyAudioEngine(initialEnabled = prefs.isSoundEnabled)
    val haptics = HapticsEngine(application)
    val orb = OrbPhysicsState()
    val confetti = ConfettiPhysicsState()

    @Volatile
    var isReducedMotion: Boolean = false
        private set

    @Volatile
    private var isForeground: Boolean = true

    private var foregroundStartMs = SystemClock.elapsedRealtime()
    private var accumulatedForegroundMs = 0L
    private val _uiState = MutableStateFlow(
        LaterUiState(
            isNightMode = prefs.isNightMode,
            isSoundEnabled = prefs.isSoundEnabled,
            statusText = SeasonalCalendar.getActive()?.greeting ?: "settled in. moving feels optional.",
        ),
    )
    val uiState: StateFlow<LaterUiState> = _uiState.asStateFlow()

    // Background jobs
    private var clockJob: Job? = null
    private var statusJob: Job? = null
    private var brandNudgeJob: Job? = null
    private var reducedSleepJob: Job? = null
    private var doneTeaseJob: Job? = null

    // Do something state
    private var taskRunning = false
    private var impatientClicks = 0
    private var currentTaskPct = 0
    private var pendingStageIdx = 0
    private var taskStageDeadlineMs = 0L
    private var taskStageJob: Job? = null
    private var taskResetJob: Job? = null
    private var taskStages: List<TaskStage> = emptyList()

    // Productivity state
    private var prodCount = 0
    private var prodBusy = false
    private var prodJob: Job? = null

    // Urgency state
    private var urgencyDragging = false
    private var urgencyBand = 0
    private var urgencyHoldStep = 0
    private var urgencyHeldLong = false
    private var urgencyDecayJob: Job? = null
    private var urgencyHoldJob: Job? = null
    private var lastUrgencyHapticStep = 0

    // Anti-spam timers
    private var lastPokeMs = Long.MIN_VALUE
    private var pokeBurstCount = 0
    private var pokeSpamTier = 0
    private var pokeSpamLockUntilMs = 0L

    private var achieveLastClickMs = Long.MIN_VALUE
    private var achieveBurstCount = 0
    private var achieveSpamTier = 0
    private var achieveSpamLockUntilMs = 0L

    private var lastStatusText: String = _uiState.value.statusText
    private var irisCounter = 0L

    private data class TaskStage(
        val waitMs: Long,
        val pct: Int,
        val durMs: Int,
        val label: String,
    )

    init {
        orb.wake(nowMs())
        startClock()
    }

    fun updateReducedMotion(reduced: Boolean) {
        val prev = isReducedMotion
        isReducedMotion = reduced
        if (prev && !reduced && isForeground) {
            wakeOrb()
        }
    }

    fun onForeground() {
        val wasBackgrounded = !isForeground
        if (wasBackgrounded) {
            foregroundStartMs = SystemClock.elapsedRealtime()
        }
        isForeground = true
        if (clockJob?.isActive != true) {
            startClock()
        }
        if (wasBackgrounded) {
            wakeOrb()
        }
        confetti.resumeIfNeeded()
    }

    fun onBackground() {
        if (isForeground) {
            accumulatedForegroundMs += (SystemClock.elapsedRealtime() - foregroundStartMs).coerceAtLeast(0L)
        }
        isForeground = false
        stopClock()
        reducedSleepJob?.cancel()
        reducedSleepJob = null
        statusJob?.cancel()
        statusJob = null
        brandNudgeJob?.cancel()
        brandNudgeJob = null
        doneTeaseJob?.cancel()
        doneTeaseJob = null
        taskStageJob?.cancel()
        taskStageJob = null
        taskResetJob?.cancel()
        taskResetJob = null
        prodJob?.cancel()
        prodJob = null
        urgencyDecayJob?.cancel()
        urgencyDecayJob = null
        stopUrgencyHold()

        taskRunning = false
        currentTaskPct = 0
        impatientClicks = 0
        prodBusy = false
        urgencyDragging = false
        orb.dragging = false
        resetUrgencyToZero(announce = false)
        _uiState.update {
            it.copy(
                isBrandNudged = false,
                doneCount = 0,
                isDoneTeasing = false,
                taskLabel = "Do something",
                taskPercentText = "",
                taskProgress = 0f,
                taskProgressVisible = false,
                prodOn = false,
                prodTilting = false,
                prodSlidingBack = false,
            )
        }
        audio.stopAll()
        orb.pauseForBackground()
        confetti.pauseForBackground()
    }

    override fun onCleared() {
        super.onCleared()
        audio.release()
    }

    // ------------------------------------------------------------------------
    // Status Line & Rolling Odometer
    // ------------------------------------------------------------------------

    fun setStatus(text: String, delayMs: Long = 0L) {
        if (text.isBlank()) return
        statusJob?.cancel()
        if (delayMs <= 0L) {
            if (text == lastStatusText) return
            lastStatusText = text
            _uiState.update { it.copy(statusText = text) }
        } else {
            statusJob = viewModelScope.launch {
                delay(delayMs)
                if (text == lastStatusText) return@launch
                lastStatusText = text
                _uiState.update { it.copy(statusText = text) }
            }
        }
    }

    private fun startClock() {
        clockJob?.cancel()
        clockJob = viewModelScope.launch {
            while (isActive && isForeground) {
                val activeMs = accumulatedForegroundMs +
                    (SystemClock.elapsedRealtime() - foregroundStartMs).coerceAtLeast(0L)
                val elapsedSec = (activeMs / 1000L).coerceAtLeast(0L)
                val hrs = min(99L, elapsedSec / 3600L)
                val mins = (elapsedSec % 3600L) / 60L
                val secs = elapsedSec % 60L
                val formatted = "%02d%02d%02d".format(hrs, mins, secs)
                if (_uiState.value.odometerDigits != formatted) {
                    _uiState.update { it.copy(odometerDigits = formatted) }
                }
                // Even the clock occasionally hesitates and catches up lazily
                val jitter = if (Random.nextFloat() < 0.22f) 1320L else 940L
                delay(jitter)
            }
        }
    }

    private fun stopClock() {
        clockJob?.cancel()
        clockJob = null
    }

    private fun teaseDoneCount() {
        doneTeaseJob?.cancel()
        _uiState.update { it.copy(doneCount = 1, isDoneTeasing = true) }
        doneTeaseJob = viewModelScope.launch {
            delay(680L)
            _uiState.update { it.copy(doneCount = 0, isDoneTeasing = false) }
        }
    }

    // ------------------------------------------------------------------------
    // Orb Lifecycle, Poke, Drag, Splash & Sleep
    // ------------------------------------------------------------------------

    fun wakeOrb() {
        reducedSleepJob?.cancel()
        reducedSleepJob = null
        orb.wake(nowMs())
        if (_uiState.value.isDozing) {
            _uiState.update { it.copy(isDozing = false) }
        }
    }

    fun onOrbEnteredDeepSleep() {
        reducedSleepJob?.cancel()
        reducedSleepJob = null
        _uiState.update { it.copy(isDozing = true) }
        setStatus(
            SeasonalCalendar.pickWithSeasonal(
                regularPool = SLEEP_LINES,
                avoid = lastStatusText,
                chance = 0.35f,
            ),
            delayMs = 80L,
        )
    }

    fun scheduleReducedMotionSleep(delayMs: Long) {
        reducedSleepJob?.cancel()
        reducedSleepJob = viewModelScope.launch {
            delay(max(80L, delayMs))
            if (!isForeground || orb.isAsleep || orb.dragging || orb.urgency >= 2f) return@launch
            val remaining = 12_500L - (nowMs() - orb.lastActiveMs)
            if (remaining > 80L) {
                scheduleReducedMotionSleep(remaining)
                return@launch
            }
            orb.forceSleep(nowMs())
            onOrbEnteredDeepSleep()
        }
    }

    fun onOrbPoke(
        localX: Float = orb.cx + orb.x,
        localY: Float = orb.cy + orb.y,
        customLine: String? = null,
        silent: Boolean = false,
    ) {
        wakeOrb()
        orb.applyPoke(localX, localY, nowMs())

        if (!silent) {
            if (customLine == null && Random.nextFloat() < 0.28f) {
                audio.boing(0.82f)
                haptics.boing()
            } else {
                audio.squish(1.0f)
                haptics.squish()
            }
        }

        if (customLine != null) {
            setStatus(customLine, delayMs = 140L)
            return
        }

        val now = nowMs()
        val sinceLast = if (lastPokeMs == Long.MIN_VALUE) Long.MAX_VALUE else now - lastPokeMs
        lastPokeMs = now

        if (sinceLast >= 900L) {
            pokeBurstCount = 1
            pokeSpamTier = 0
            pokeSpamLockUntilMs = 0L
            setStatus(
                SeasonalCalendar.pickWithSeasonal(POKE_LINES, lastStatusText, chance = 0.45f),
                delayMs = 140L,
            )
        } else {
            pokeBurstCount++
            if (pokeBurstCount >= 3 && now >= pokeSpamLockUntilMs) {
                val line = POKE_SPAM_LINES[min(pokeSpamTier, POKE_SPAM_LINES.lastIndex)]
                setStatus(line, delayMs = 80L)
                pokeSpamTier++
                pokeSpamLockUntilMs = now + 2200L
            }
        }
    }

    fun onDishSplash(localX: Float, localY: Float) {
        wakeOrb()
        orb.spawnRipple(localX, localY, 0.7f)
        audio.splash()
        haptics.pop()
        setStatus(SeasonalCalendar.pickDistinct(SPLASH_LINES, lastStatusText))
    }

    fun onOrbDragStarted() {
        audio.squish(0.75f)
        haptics.squish()
    }

    fun onOrbStretchCreak(stretch: Float) {
        audio.creak(stretch)
        haptics.creakTick(stretch)
    }

    fun onOrbRimBoing() {
        audio.boing(0.7f)
        haptics.boing()
    }

    fun onOrbReleasedAfterDrag(stretchRatio: Float) {
        orb.spawnRipple(orb.cx + orb.x, orb.cy + orb.y, 0.9f)
        audio.boing(stretchRatio)
        haptics.boing()
        setStatus(SeasonalCalendar.pickDistinct(DRAG_RELEASE_LINES, lastStatusText), delayMs = 100L)
    }

    // ------------------------------------------------------------------------
    // Header Controls: Wordmark Nudge & Sound Toggle
    // ------------------------------------------------------------------------

    fun onBrandNudge() {
        wakeOrb()
        audio.pop()
        haptics.pop()
        _uiState.update { it.copy(isBrandNudged = true) }
        setStatus(SeasonalCalendar.pickDistinct(BRAND_LINES, lastStatusText))
        brandNudgeJob?.cancel()
        brandNudgeJob = viewModelScope.launch {
            delay(1400L)
            _uiState.update { it.copy(isBrandNudged = false) }
        }
    }

    fun toggleSound() {
        wakeOrb()
        val next = !_uiState.value.isSoundEnabled
        audio.enabled = next
        prefs.isSoundEnabled = next
        if (next) {
            audio.toggleOnChime()
        } else {
            audio.stopAll()
        }
        haptics.pop()
        _uiState.update { it.copy(isSoundEnabled = next) }
        setStatus(if (next) "physical foley enabled." else "back to silence.")
    }

    // ------------------------------------------------------------------------
    // Control 1: Reluctant "Do something" Button
    // ------------------------------------------------------------------------

    fun onDoSomethingClicked() {
        wakeOrb()
        if (taskRunning) {
            impatientClicks++
            var appliedPenalty = false
            if (taskStageJob?.isActive == true && impatientClicks <= 5) {
                appliedPenalty = true
                val remaining = max(120L, taskStageDeadlineMs - nowMs())
                val penalty = if (isReducedMotion) 180L else 620L
                scheduleTaskStep(pendingStageIdx, remaining + penalty)
                if (currentTaskPct > 6 && pendingStageIdx <= taskStages.size) {
                    currentTaskPct = max(4, currentTaskPct - 2)
                    _uiState.update {
                        it.copy(
                            taskProgress = currentTaskPct / 100f,
                            taskPercentText = "$currentTaskPct%",
                            taskDurationMs = 340,
                        )
                    }
                }
            }
            haptics.pop()
            val pool = if (appliedPenalty) {
                listOf(
                    "already not doing it.",
                    "clicking harder slows it down.",
                    if (isReducedMotion) "added 0.2s out of spite." else "added 0.6s out of spite.",
                    "patience. nothing takes time.",
                )
            } else {
                listOf(
                    "already not doing it.",
                    "patience. nothing takes time.",
                )
            }
            setStatus(SeasonalCalendar.pickDistinct(pool, lastStatusText))
            return
        }

        taskRunning = true
        impatientClicks = 0
        currentTaskPct = 0
        audio.clickOn()
        haptics.switchOn()

        _uiState.update {
            it.copy(
                taskLabel = "Starting…",
                taskPercentText = "0%",
                taskProgress = 0f,
                taskProgressVisible = true,
                taskDurationMs = 0,
            )
        }
        setStatus("fine. attempting something.")

        taskStages = listOf(
            TaskStage(if (isReducedMotion) 40L else 70L, 19, 420, "Doing it…"),
            TaskStage(if (isReducedMotion) 220L else 550L, 63, 980, "Still doing…"),
            TaskStage(if (isReducedMotion) 340L else 1230L, 58, 650, "Second thoughts"),
            TaskStage(if (isReducedMotion) 300L else 800L, 99, 1100, "Almost…"),
        )
        scheduleTaskStep(0, taskStages.first().waitMs)
    }

    private fun scheduleTaskStep(idx: Int, delayMs: Long) {
        pendingStageIdx = idx
        taskStageDeadlineMs = nowMs() + delayMs
        taskStageJob?.cancel()
        taskStageJob = viewModelScope.launch {
            delay(delayMs)
            if (idx >= taskStages.size) {
                finishLazyTask()
                return@launch
            }
            val stage = taskStages[idx]
            currentTaskPct = stage.pct
            val slowFactor = 1f + min(impatientClicks, 5) * 0.22f
            val dur = if (isReducedMotion) 160 else (stage.durMs * slowFactor).roundToInt()

            _uiState.update {
                it.copy(
                    taskLabel = stage.label,
                    taskPercentText = "${stage.pct}%",
                    taskProgress = stage.pct / 100f,
                    taskDurationMs = dur,
                )
            }

            val nextWait = if (idx + 1 < taskStages.size) {
                taskStages[idx + 1].waitMs
            } else {
                if (isReducedMotion) 420L else 1500L
            }
            val scaledWait = if (isReducedMotion) nextWait else (nextWait * slowFactor).toLong()
            scheduleTaskStep(idx + 1, scaledWait)
        }
    }

    private fun finishLazyTask() {
        taskStageJob = null
        teaseDoneCount()
        audio.fizzle()
        haptics.squish()

        _uiState.update {
            it.copy(
                taskLabel = "Actually, no.",
                taskPercentText = "",
                taskProgress = 0f,
                taskProgressVisible = false,
                taskDurationMs = 520,
                taskMistPulseId = it.taskMistPulseId + 1,
            )
        }

        onOrbPoke(
            localX = orb.cx,
            localY = orb.cy - orb.baseRadius * 0.25f,
            customLine = SeasonalCalendar.pickWithSeasonal(TASK_DROP_LINES, lastStatusText, chance = 0.35f),
            silent = true,
        )

        taskResetJob?.cancel()
        taskResetJob = viewModelScope.launch {
            delay(950L)
            currentTaskPct = 0
            taskRunning = false
            _uiState.update { it.copy(taskLabel = "Do something") }
        }
    }

    // ------------------------------------------------------------------------
    // Control 2: Weighted Gravity "Productivity" Switch
    // ------------------------------------------------------------------------

    fun onProductivityToggled() {
        wakeOrb()
        if (prodBusy) return
        prodBusy = true
        prodCount++

        audio.clickOn()
        haptics.switchOn()
        _uiState.update {
            it.copy(prodOn = true, prodTilting = false, prodSlidingBack = false)
        }
        setStatus(PROD_PRE_LINES[min(prodCount - 1, PROD_PRE_LINES.lastIndex)])

        val hangDelay = if (isReducedMotion) 320L else if (prodCount > 2) 620L else 880L
        prodJob?.cancel()
        prodJob = viewModelScope.launch {
            delay(hangDelay)
            _uiState.update { it.copy(prodTilting = true, prodSlidingBack = true) }
            audio.creak(0.32f)
            haptics.creakTick(0.32f)

            delay(if (isReducedMotion) 120L else 280L)
            audio.clickOff()
            haptics.switchGravityOff()
            _uiState.update { it.copy(prodOn = false) }
            setStatus(PROD_OFF_LINES[(prodCount - 1) % PROD_OFF_LINES.size], delayMs = 90L)

            delay(560L)
            _uiState.update { it.copy(prodTilting = false, prodSlidingBack = false) }
            prodBusy = false
        }
    }

    // ------------------------------------------------------------------------
    // Control 3: Oiled-Hydraulic "Urgency" Slider
    // ------------------------------------------------------------------------

    fun onUrgencyDragStart() {
        urgencyDragging = true
        urgencyDecayJob?.cancel()
        urgencyDecayJob = null
        wakeOrb()
    }

    fun onUrgencyChanged(rawValue: Float) {
        wakeOrb()
        urgencyDecayJob?.cancel()
        urgencyDecayJob = null

        val pct = rawValue.coerceIn(0f, 100f)
        orb.urgency = pct
        _uiState.update { it.copy(urgencyValue = pct) }

        val detentStep = (pct / 12f).toInt()
        if (detentStep != lastUrgencyHapticStep) {
            lastUrgencyHapticStep = detentStep
            haptics.urgencyDetent(pct.roundToInt())
        }

        val nextBand = when {
            pct >= 85f -> 3
            pct >= 50f -> 2
            pct >= 20f -> 1
            else -> 0
        }
        if (nextBand != urgencyBand) {
            urgencyBand = nextBand
            when (nextBand) {
                3 -> setStatus(SeasonalCalendar.pickDistinct(URGENCY_HIGH_LINES, lastStatusText))
                2 -> setStatus(SeasonalCalendar.pickDistinct(URGENCY_MID_LINES, lastStatusText))
                1 -> setStatus(SeasonalCalendar.pickDistinct(URGENCY_LOW_LINES, lastStatusText))
            }
        }

        if (pct >= 98f) {
            if (urgencyHoldJob?.isActive != true) {
                scheduleUrgencyHoldTick()
            }
        } else {
            stopUrgencyHold()
        }
    }

    fun onUrgencyDragEnd() {
        if (!urgencyDragging && _uiState.value.urgencyValue <= 0f) return
        urgencyDragging = false
        stopUrgencyHold()
        if (_uiState.value.urgencyValue > 0f) {
            startUrgencyDecay()
        }
    }

    private fun stopUrgencyHold() {
        urgencyHoldJob?.cancel()
        urgencyHoldJob = null
    }

    private fun scheduleUrgencyHoldTick() {
        stopUrgencyHold()
        val delayMs = if (urgencyHoldStep == 0) 1850L else 2650L
        urgencyHoldJob = viewModelScope.launch {
            delay(delayMs)
            if (_uiState.value.urgencyValue < 98f || !isForeground) return@launch
            wakeOrb()
            urgencyHeldLong = true
            val line = if (urgencyHoldStep < URGENCY_HOLD_ESCALATION.size) {
                URGENCY_HOLD_ESCALATION[urgencyHoldStep]
            } else {
                SeasonalCalendar.pickDistinct(URGENCY_HOLD_OVERFLOW, lastStatusText)
            }
            urgencyHoldStep++
            audio.creak(0.82f)
            haptics.creakTick(0.85f)
            setStatus(line)
            scheduleUrgencyHoldTick()
        }
    }

    private fun startUrgencyDecay() {
        urgencyDecayJob?.cancel()
        val startVal = _uiState.value.urgencyValue
        if (startVal <= 0.2f) {
            resetUrgencyToZero(announce = false)
            return
        }

        if (isReducedMotion) {
            urgencyDecayJob = viewModelScope.launch {
                delay(280L)
                if (urgencyDragging) return@launch
                resetUrgencyToZero(announce = false)
                setStatus("urgency returned to 0%. much better.")
            }
            return
        }

        urgencyDecayJob = viewModelScope.launch {
            var current = startVal
            var lastTs = nowMs()
            while (isActive && !urgencyDragging && current > 0.25f) {
                delay(16L)
                val now = nowMs()
                val dt = ((now - lastTs).coerceIn(1L, 34L)).toFloat() / 16.667f
                lastTs = now
                val drag = max(0.18f, current * 0.048f)
                current = max(0f, current - drag * dt)
                orb.urgency = current
                _uiState.update { it.copy(urgencyValue = current) }
                wakeOrb()
            }
            if (!urgencyDragging) {
                resetUrgencyToZero(announce = true)
            }
        }
    }

    private fun resetUrgencyToZero(announce: Boolean) {
        orb.urgency = 0f
        urgencyBand = 0
        lastUrgencyHapticStep = 0
        val wasLongHold = urgencyHeldLong
        urgencyHeldLong = false
        urgencyHoldStep = 0
        _uiState.update { it.copy(urgencyValue = 0f) }
        if (announce) {
            val pool = if (wasLongHold) URGENCY_RELIEF_LINES else URGENCY_ZERO_LINES
            setStatus(SeasonalCalendar.pickDistinct(pool, lastStatusText))
        }
    }

    // ------------------------------------------------------------------------
    // Control 4: "Nap mode" Circular Iris Transition (Persisted)
    // ------------------------------------------------------------------------

    fun toggleNapMode(buttonCenter: Offset) {
        wakeOrb()
        val nextNight = !_uiState.value.isNightMode
        prefs.isNightMode = nextNight
        audio.nap(nextNight)
        haptics.pop()
        irisCounter++

        _uiState.update {
            it.copy(
                isNightMode = nextNight,
                irisRequest = IrisTransitionRequest(
                    id = irisCounter,
                    origin = buttonCenter,
                    toNight = nextNight,
                ),
            )
        }
        orb.invalidateVisuals()

        setStatus(
            if (nextNight) "lights dimmed. 3 am ceiling-fan mode."
            else "sunlight restored. still not getting up.",
            delayMs = 180L,
        )
    }

    // ------------------------------------------------------------------------
    // Control 5: "Achieve" Exhausted Anti-Confetti + Anti-Spam Roasts
    // ------------------------------------------------------------------------

    fun onAchieveClicked(
        originX: Float,
        originY: Float,
        density: Float,
        palette: List<Color>,
    ) {
        wakeOrb()
        audio.pop()
        haptics.pop()
        confetti.spawn(
            originX = originX,
            originY = originY,
            density = density,
            palette = palette,
            isReducedMotion = isReducedMotion,
        )

        val now = nowMs()
        val sinceLast = if (achieveLastClickMs == Long.MIN_VALUE) Long.MAX_VALUE else now - achieveLastClickMs
        achieveLastClickMs = now

        if (sinceLast >= 1350L) {
            achieveBurstCount = 1
            achieveSpamTier = 0
            achieveSpamLockUntilMs = 0L
            setStatus(SeasonalCalendar.pickWithSeasonal(ACHIEVE_LINES, lastStatusText, chance = 0.40f))
        } else {
            achieveBurstCount++
            if (achieveBurstCount >= 3 && now >= achieveSpamLockUntilMs) {
                val line = ACHIEVE_SPAM_LINES[min(achieveSpamTier, ACHIEVE_SPAM_LINES.lastIndex)]
                setStatus(line)
                achieveSpamTier++
                achieveSpamLockUntilMs = now + 2600L
            }
        }
    }

    private fun nowMs(): Long = SystemClock.uptimeMillis()

    private companion object {
        val SLEEP_LINES = listOf(
            "perfect. don’t touch anything.",
            "out cold. do not disturb.",
            "conserving energy for later.",
            "dozing off. wake me next tuesday.",
        )

        val POKE_LINES = listOf(
            "moved 4mm. taking five.",
            "poked. acknowledged. ignored.",
            "that counts as cardio.",
            "effort logged: 0.00%.",
            "almost cared for a second there.",
            "still nothing. impressively consistent.",
            "please don’t make it a habit.",
        )

        val POKE_SPAM_LINES = listOf(
            "gentle. i’m load-bearing jelly.",
            "okay, okay. i’m awake. mostly.",
            "poking faster won’t summon productivity.",
        )

        val SPLASH_LINES = listOf(
            "missed. close enough.",
            "ripples are easier than work.",
            "splashed. zero effect.",
        )

        val DRAG_RELEASE_LINES = listOf(
            "oozing back to my spot.",
            "too far. returning to comfort.",
            "momentum politely declined.",
        )

        val BRAND_LINES = listOf(
            "even the punctuation wants out.",
            "later. still later.",
            "procrastination, artfully typeset.",
        )

        val TASK_DROP_LINES = listOf(
            "postponed indefinitely.",
            "99% was honestly plenty.",
            "task gracefully abandoned.",
            "filed under “tomorrow”.",
            "done (never started).",
        )

        val PROD_PRE_LINES = listOf(
            "ambitious.",
            "bold move.",
            "locking in… briefly.",
            "again? really?",
        )

        val PROD_OFF_LINES = listOf(
            "gravity always wins.",
            "productivity politely declined.",
            "the switch prefers off.",
            "you’re not getting a raise for this.",
            "stop fighting physics.",
        )

        val URGENCY_LOW_LINES = listOf(
            "mildly brisk. careful.",
            "easy there. pace yourself.",
            "a little hasty, no?",
        )

        val URGENCY_MID_LINES = listOf(
            "this feels wildly unnecessary.",
            "who exactly are we rushing for?",
            "elevated haste. zero reason.",
        )

        val URGENCY_HIGH_LINES = listOf(
            "calm down. nobody asked for this.",
            "no. too urgent. i hate it.",
            "please. i’m allergic to deadlines.",
        )

        val URGENCY_HOLD_ESCALATION = listOf(
            "okay, stop. this feels like a monday.",
            "why is everything an emergency now.",
            "i can’t work under these conditions. (or any.)",
            "this is way too much pressure for doing nothing.",
            "my fight-or-flight just picked nap.",
            "you’re giving me hustle-culture hives.",
            "i’m breaking out in a cold sweat over zero tasks.",
        )

        val URGENCY_HOLD_OVERFLOW = listOf(
            "fine. panic scheduled for next week.",
            "still 100% urgent. still 0% moving.",
            "please lower the stakes. there are none.",
            "i refuse to hurry on principle.",
        )

        val URGENCY_ZERO_LINES = listOf(
            "urgency: 0%. optimal.",
            "crisis successfully postponed.",
            "back to zero. breathe.",
        )

        val URGENCY_RELIEF_LINES = listOf(
            "oh thank god. zero urgency again.",
            "false alarm. back to doing nothing.",
            "crisis cancelled. never rush me like that.",
        )

        val ACHIEVE_LINES = listOf(
            "hurray. (lowercase)",
            "celebration scaled to effort.",
            "not sweeping that up.",
            "a modest triumph of nothing.",
            "confetti gave it 12%.",
        )

        val ACHIEVE_SPAM_LINES = listOf(
            "easy. that’s plenty of celebration.",
            "spamming won’t make it an achievement.",
            "confetti budget depleted. please rest.",
            "this is suspiciously close to effort.",
        )
    }
}
