package com.app.games

import android.graphics.Paint
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

private const val OBSTACLE_WAVES_PER_QUESTION = 3

private fun selectQuestionAt(questions: List<GameQuestion>, index: Int): GameQuestion {
    if (questions.isNotEmpty()) {
        val safeIdx = ((index % questions.size) + questions.size) % questions.size
        return questions[safeIdx]
    }
    return GameQuestion(
        id = "fallback_q",
        prompt = "ما هي وحدة قياس شدة التيار الكهربي؟",
        options = listOf("الأمبير", "الفولت", "الأوم"),
        correctIndex = 0
    )
}

@Composable
fun StudyRunnerGameScreen(
    stageNumber: Int,
    runSessionId: Long = 0L,
    questions: List<GameQuestion>,
    shopState: GameShopState,
    onQuestionShown: (String) -> Unit,
    onRunFinished: suspend (
        stageNumber: Int,
        victory: Boolean,
        trackCoins: Int,
        score: Int,
        correctAnswers: Int,
        wrongAnswers: Int,
        maxCombo: Int
    ) -> RunSummaryResult,
    onAdvanceToStage: (Int) -> Unit,
    onRestartStage: (Int) -> Unit,
    onExitToHub: () -> Unit
) {
    val stageSpec = remember(stageNumber) { StageThemeEngine.stageFor(stageNumber) }
    val palette = remember(stageNumber) { StageThemeEngine.paletteFor(stageNumber) }
    val character = shopState.equippedCharacter
    val scope = rememberCoroutineScope()
    val gatesPerStage = stageSpec.standardGatesCount

    // Always read the freshest question list inside LaunchedEffect without restarting the loop
    val latestQuestions by rememberUpdatedState(questions)

    // Core Gameplay State (keyed by stageNumber AND runSessionId so Retry resets 100% cleanly!)
    var isPaused by remember(stageNumber, runSessionId) { mutableStateOf(false) }
    var hearts by remember(stageNumber, runSessionId) { mutableIntStateOf(3) }
    var currentLane by remember(stageNumber, runSessionId) { mutableIntStateOf(1) } // 0 = Left, 1 = Center, 2 = Right
    var laneTiltTarget by remember(stageNumber, runSessionId) { mutableFloatStateOf(0f) }

    // Subway Surfers Sprint -> 3 Obstacle Waves -> Question Warning -> Question Gate Loop
    var runPhase by remember(stageNumber, runSessionId) { mutableStateOf(RunPhase.OBSTACLE_SPRINT) }
    var wavesSpawnedInCycle by remember(stageNumber, runSessionId) { mutableIntStateOf(0) }
    var wavesClearedInCycle by remember(stageNumber, runSessionId) { mutableIntStateOf(0) }
    var totalWavesGenerated by remember(stageNumber, runSessionId) { mutableIntStateOf(0) }
    var waveSpawnCooldown by remember(stageNumber, runSessionId) { mutableFloatStateOf(0.40f) }
    var warningCountdownSec by remember(stageNumber, runSessionId) { mutableFloatStateOf(0f) }
    val clearedWaveIds = remember(stageNumber, runSessionId) { mutableSetOf<Int>() }

    // Locked Active Question for the Current/Upcoming Gate (NEVER mutates mid-gate!)
    var gatesCleared by remember(stageNumber, runSessionId) { mutableIntStateOf(0) }
    var currentQuestionIdx by remember(stageNumber, runSessionId) { mutableIntStateOf(0) }
    var activeGateQuestion by remember(stageNumber, runSessionId) {
        mutableStateOf(selectQuestionAt(questions, 0))
    }
    var gateZ by remember(stageNumber, runSessionId) { mutableFloatStateOf(0.04f) }
    var gateResolved by remember(stageNumber, runSessionId) { mutableStateOf(false) }

    // Score, Economy & Distance Stats
    var trackCoinsEarned by remember(stageNumber, runSessionId) { mutableIntStateOf(0) }
    var score by remember(stageNumber, runSessionId) { mutableIntStateOf(0) }
    var combo by remember(stageNumber, runSessionId) { mutableIntStateOf(1) }
    var maxComboReached by remember(stageNumber, runSessionId) { mutableIntStateOf(1) }
    var correctAnswers by remember(stageNumber, runSessionId) { mutableIntStateOf(0) }
    var wrongAnswers by remember(stageNumber, runSessionId) { mutableIntStateOf(0) }
    var obstaclesDodged by remember(stageNumber, runSessionId) { mutableIntStateOf(0) }
    var distanceMeters by remember(stageNumber, runSessionId) { mutableFloatStateOf(0f) }

    // Animation, Jump, Slide, Invulnerability & Camera Shake Physics
    var scrollPhase by remember(stageNumber, runSessionId) { mutableFloatStateOf(0f) }
    var runTimeSec by remember(stageNumber, runSessionId) { mutableFloatStateOf(0f) }
    var jumpPhase by remember(stageNumber, runSessionId) { mutableFloatStateOf(-1f) } // -1 = ground, 0..1 = airborne
    var slideRemainingSec by remember(stageNumber, runSessionId) { mutableFloatStateOf(0f) }
    var invulnerableSec by remember(stageNumber, runSessionId) { mutableFloatStateOf(0f) }
    var cameraShakeSec by remember(stageNumber, runSessionId) { mutableFloatStateOf(0f) }

    var screenFlashColor by remember(stageNumber, runSessionId) { mutableStateOf<Color?>(null) }
    var screenFlashAlpha by remember(stageNumber, runSessionId) { mutableFloatStateOf(0f) }
    var feedbackToast by remember(stageNumber, runSessionId) { mutableStateOf<String?>(null) }
    var feedbackTimer by remember(stageNumber, runSessionId) { mutableFloatStateOf(0f) }

    // Boss Celebration & End-of-Run Summary
    var bossChestOpeningPhase by remember(stageNumber, runSessionId) { mutableFloatStateOf(0f) }
    var runSummary by remember(stageNumber, runSessionId) { mutableStateOf<RunSummaryResult?>(null) }

    // Power-Up Runtime Charges & Timers
    var magnetCharges by remember(stageNumber, runSessionId) { mutableIntStateOf(shopState.magnetLevel) }
    var magnetRemainingSec by remember(stageNumber, runSessionId) { mutableFloatStateOf(0f) }
    var shieldCharges by remember(stageNumber, runSessionId) { mutableIntStateOf(shopState.shieldLevel) }
    var shieldActive by remember(stageNumber, runSessionId) { mutableStateOf(character.startsWithFreeShield) }
    var detectorCharges by remember(stageNumber, runSessionId) { mutableIntStateOf(shopState.detectorLevel) }
    var detectorActiveForGate by remember(stageNumber, runSessionId) { mutableStateOf(false) }

    // Track Entities & VFX
    val obstaclesOnTrack = remember(stageNumber, runSessionId) { mutableStateListOf<TrackObstacleEntity>() }
    val coinsOnTrack = remember(stageNumber, runSessionId) { mutableStateListOf<TrackCoinEntity>() }
    val particles = remember(stageNumber, runSessionId) { mutableStateListOf<CelebrationParticle>() }
    val floatingPopups = remember(stageNumber, runSessionId) { mutableStateListOf<FloatingScorePopup>() }
    var nextEntityId by remember(stageNumber, runSessionId) { mutableLongStateOf(1L) }
    var coinSpawnCooldown by remember(stageNumber, runSessionId) { mutableFloatStateOf(0.55f) }

    // Live Canvas dimensions for accurate VFX placement
    var canvasWidthPx by remember { mutableFloatStateOf(1080f) }
    var canvasHeightPx by remember { mutableFloatStateOf(2200f) }

    val isBossGateActive = gatesCleared >= gatesPerStage
    val zoneAtmosphere = remember(gatesCleared, gatesPerStage, isBossGateActive, palette) {
        RunnerWorld3DRenderer.atmosphereForProgress(
            gatesCleared = gatesCleared,
            gatesPerStage = gatesPerStage,
            isBossActive = isBossGateActive,
            palette = palette
        )
    }

    // Smooth Spring Lane X (-1f, 0f, +1f) & Banking Tilt
    val animatedLaneOffset by animateFloatAsState(
        targetValue = (currentLane - 1).toFloat(),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "laneSpring"
    )
    val animatedTilt by animateFloatAsState(
        targetValue = laneTiltTarget,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "tiltSpring"
    )

    BackHandler {
        if (runSummary != null) {
            onExitToHub()
        } else {
            isPaused = !isPaused
        }
    }

    fun triggerLaneSwitch(delta: Int) {
        if (isPaused || runSummary != null || runPhase == RunPhase.BOSS_CELEBRATION) return
        val next = (currentLane + delta).coerceIn(0, 2)
        if (next != currentLane) {
            currentLane = next
            laneTiltTarget = delta * 14f
        }
    }

    fun triggerJump() {
        if (isPaused || runSummary != null || runPhase == RunPhase.BOSS_CELEBRATION) return
        if (jumpPhase < 0f) {
            slideRemainingSec = 0f // Cancel slide immediately into a crisp jump!
            jumpPhase = 0f
        }
    }

    fun triggerSlide() {
        if (isPaused || runSummary != null || runPhase == RunPhase.BOSS_CELEBRATION) return
        // Subway Surfers fast-drop! Swiping down mid-air slams straight down into a slide!
        if (jumpPhase >= 0f) {
            jumpPhase = -1f
        }
        slideRemainingSec = 0.66f
    }

    fun spawnBurstParticles(centerX: Float, centerY: Float, count: Int, includeCoins: Boolean) {
        val confettiColors = listOf(
            Color(0xFFFACC15), Color(0xFF38BDF8), Color(0xFF22C55E),
            Color(0xFFF43F5E), Color(0xFFA855F7), Color(0xFFF97316)
        )
        repeat(count) { idx ->
            val angle = Random.nextFloat() * 2f * PI.toFloat()
            val speed = 160f + Random.nextFloat() * 440f
            particles.add(
                CelebrationParticle(
                    x = centerX,
                    y = centerY,
                    vx = cos(angle) * speed,
                    vy = sin(angle) * speed - 240f,
                    color = confettiColors[idx % confettiColors.size],
                    size = if (includeCoins && idx % 3 == 0) 14f else (7f + Random.nextFloat() * 8f),
                    isCoin = includeCoins && idx % 3 == 0,
                    life = 1.0f
                )
            )
        }
    }

    fun spawnFloatingPopup(text: String, color: Color) {
        val px = canvasWidthPx * 0.5f + (currentLane - 1) * (canvasWidthPx * 0.27f)
        val py = canvasHeightPx * 0.68f
        floatingPopups.add(
            FloatingScorePopup(
                id = nextEntityId++,
                text = text,
                color = color,
                x = px,
                y = py,
                life = 1f
            )
        )
    }

    fun concludeRun(victory: Boolean) {
        if (runSummary != null) return
        scope.launch {
            runSummary = onRunFinished(
                stageNumber,
                victory,
                trackCoinsEarned,
                score,
                correctAnswers,
                wrongAnswers,
                maxComboReached
            )
        }
    }

    // ========================================================================
    // 60 FPS AAA SUBWAY SURFERS + QUIZ ENGINE LOOP
    // (Reads ONLY MutableState / State — ZERO stale closures!)
    // ========================================================================
    LaunchedEffect(stageNumber, runSessionId, isPaused, runSummary != null) {
        var lastFrameNs = 0L
        while (runSummary == null) {
            withFrameNanos { nowNs ->
                if (lastFrameNs == 0L) {
                    lastFrameNs = nowNs
                    return@withFrameNanos
                }
                val rawDt = (nowNs - lastFrameNs) / 1_000_000_000f
                lastFrameNs = nowNs
                val dt = rawDt.coerceIn(0f, 0.05f)

                if (isPaused) return@withFrameNanos

                runTimeSec += dt
                val progressionBoost = (gatesCleared * 0.045f).coerceAtMost(0.45f)
                val endlessBoost = if (stageSpec.isEndlessStage) (gatesCleared * 0.035f).coerceAtMost(0.65f) else 0f
                val worldSpeed = (stageSpec.speedMultiplier + progressionBoost + endlessBoost) * 0.92f

                // Continuous forward motion — world NEVER stands still!
                scrollPhase = (scrollPhase + dt * worldSpeed * 0.88f) % 1f
                distanceMeters += dt * worldSpeed * 28f

                // Smoothly settle lane banking tilt
                if (abs(laneTiltTarget) > 0.2f) {
                    laneTiltTarget *= (1f - dt * 8.5f).coerceAtLeast(0f)
                }

                // Jump arc physics
                if (jumpPhase >= 0f) {
                    val jumpSpeed = 1.52f / character.jumpDurationMultiplier
                    jumpPhase += dt * jumpSpeed
                    if (jumpPhase >= 1f) jumpPhase = -1f
                }
                val liveJumpNorm = if (jumpPhase >= 0f) sin(jumpPhase * PI.toFloat()).coerceIn(0f, 1f) else 0f

                // Slide, Invulnerability, Camera Shake & Magnet timers
                if (slideRemainingSec > 0f) slideRemainingSec = (slideRemainingSec - dt).coerceAtLeast(0f)
                if (invulnerableSec > 0f) invulnerableSec = (invulnerableSec - dt).coerceAtLeast(0f)
                if (cameraShakeSec > 0f) cameraShakeSec = (cameraShakeSec - dt).coerceAtLeast(0f)
                if (magnetRemainingSec > 0f) magnetRemainingSec = (magnetRemainingSec - dt).coerceAtLeast(0f)

                // Screen flash & toast timers
                if (screenFlashAlpha > 0f) screenFlashAlpha = (screenFlashAlpha - dt * 2.5f).coerceAtLeast(0f)
                if (feedbackTimer > 0f) {
                    feedbackTimer -= dt
                    if (feedbackTimer <= 0f) feedbackToast = null
                }

                // Update particles
                val pIter = particles.listIterator()
                while (pIter.hasNext()) {
                    val p = pIter.next()
                    p.x += p.vx * dt
                    p.y += p.vy * dt
                    p.vy += 680f * dt
                    p.life -= dt * 0.90f
                    if (p.life <= 0f) pIter.remove()
                }

                // Update floating score popups
                val popIter = floatingPopups.listIterator()
                while (popIter.hasNext()) {
                    val pop = popIter.next()
                    pop.y -= 130f * dt
                    pop.life -= dt * 1.15f
                    if (pop.life <= 0f) popIter.remove()
                }

                // Boss Chest Celebration sequence
                if (runPhase == RunPhase.BOSS_CELEBRATION) {
                    bossChestOpeningPhase = (bossChestOpeningPhase + dt * 0.85f).coerceAtMost(1.35f)
                    if (bossChestOpeningPhase >= 1.25f) {
                        concludeRun(victory = true)
                    }
                    return@withFrameNanos
                }

                // Advance Coins & check pickups (handles aerial jump arcs + Magnet!)
                val cIter = coinsOnTrack.listIterator()
                while (cIter.hasNext()) {
                    val coin = cIter.next()
                    coin.z += dt * worldSpeed * 0.50f
                    val inPickupZone = coin.z in 0.82f..1.05f
                    val laneMatches = coin.lane == currentLane || magnetRemainingSec > 0f
                    val heightMatches = coin.elevationOffset <= 26f || liveJumpNorm >= 0.14f || magnetRemainingSec > 0f
                    if (!coin.collected && inPickupZone && laneMatches && heightMatches) {
                        coin.collected = true
                        val gain = (5 * stageSpec.coinMultiplier * character.coinBonusMultiplier).toInt().coerceAtLeast(5)
                        trackCoinsEarned += gain
                        score += gain * combo
                    }
                    if (coin.collected || coin.z > 1.16f) {
                        cIter.remove()
                    }
                }

                // State Machine: OBSTACLE_SPRINT -> QUESTION_WARNING -> QUESTION_APPROACH -> repeat!
                when (runPhase) {
                    RunPhase.OBSTACLE_SPRINT -> {
                        // Spawn up to 3 Subway Surfers obstacle waves per question cycle
                        if (wavesSpawnedInCycle < OBSTACLE_WAVES_PER_QUESTION) {
                            waveSpawnCooldown -= dt
                            if (waveSpawnCooldown <= 0f) {
                                totalWavesGenerated += 1
                                wavesSpawnedInCycle += 1
                                val wave = ObstacleWaveGenerator.generateWave(
                                    waveId = totalWavesGenerated,
                                    stageNumber = stageNumber,
                                    nextObstacleIdStart = nextEntityId,
                                    nextCoinIdStart = nextEntityId + 10L
                                )
                                nextEntityId += 24L
                                obstaclesOnTrack.addAll(wave.obstacles)
                                coinsOnTrack.addAll(wave.coins)
                                waveSpawnCooldown = (1.58f / worldSpeed).coerceIn(1.05f, 1.85f)
                            }
                        }

                        // Advance Obstacles & Evaluate Jump/Slide/Dodge Collisions
                        val obsIter = obstaclesOnTrack.listIterator()
                        while (obsIter.hasNext()) {
                            val obs = obsIter.next()
                            obs.z += dt * worldSpeed * 0.52f

                            if (!obs.resolved && obs.z in 0.85f..0.98f) {
                                val outcome = RunnerCollisionEvaluator.evaluateObstacle(
                                    playerLane = currentLane,
                                    obstacleLane = obs.lane,
                                    obstacleType = obs.type,
                                    jumpArcNormalized = liveJumpNorm,
                                    isSliding = slideRemainingSec > 0f
                                )
                                when (outcome) {
                                    ObstacleHitOutcome.NO_CONTACT -> {
                                        // Still could switch lanes before z > 0.98f
                                    }
                                    ObstacleHitOutcome.CLEARED_BY_JUMP -> {
                                        obs.resolved = true
                                        obs.wasDodgedCleanly = true
                                        obstaclesDodged += 1
                                        val bonus = (15 * stageSpec.coinMultiplier).toInt().coerceAtLeast(15)
                                        trackCoinsEarned += bonus
                                        score += bonus * combo
                                        spawnFloatingPopup("+$bonus 🦘 قفزة بطل!", Color(0xFF4ADE80))
                                        spawnBurstParticles(
                                            centerX = canvasWidthPx * 0.5f + (currentLane - 1) * (canvasWidthPx * 0.25f),
                                            centerY = canvasHeightPx * 0.72f,
                                            count = 10,
                                            includeCoins = false
                                        )
                                    }
                                    ObstacleHitOutcome.CLEARED_BY_SLIDE -> {
                                        obs.resolved = true
                                        obs.wasDodgedCleanly = true
                                        obstaclesDodged += 1
                                        val bonus = (15 * stageSpec.coinMultiplier).toInt().coerceAtLeast(15)
                                        trackCoinsEarned += bonus
                                        score += bonus * combo
                                        spawnFloatingPopup("+$bonus ⚡ انزلاق محترف!", Color(0xFF38BDF8))
                                        spawnBurstParticles(
                                            centerX = canvasWidthPx * 0.5f + (currentLane - 1) * (canvasWidthPx * 0.25f),
                                            centerY = canvasHeightPx * 0.76f,
                                            count = 10,
                                            includeCoins = false
                                        )
                                    }
                                    ObstacleHitOutcome.HIT_OBSTACLE -> {
                                        obs.resolved = true
                                        if (invulnerableSec <= 0f) {
                                            if (shieldActive) {
                                                shieldActive = false
                                                invulnerableSec = 1.25f
                                                screenFlashColor = Color(0xFFF59E0B)
                                                screenFlashAlpha = 0.36f
                                                feedbackToast = "درع المعرفة حطّم الحاجز وحماك! 🛡️"
                                                feedbackTimer = 1.6f
                                                spawnFloatingPopup("🛡️ درع حامٍ!", Color(0xFFFACC15))
                                                spawnBurstParticles(
                                                    centerX = canvasWidthPx * 0.5f + (currentLane - 1) * (canvasWidthPx * 0.25f),
                                                    centerY = canvasHeightPx * 0.74f,
                                                    count = 18,
                                                    includeCoins = false
                                                )
                                            } else {
                                                hearts = (hearts - 1).coerceAtLeast(0)
                                                combo = 1
                                                cameraShakeSec = 0.32f
                                                invulnerableSec = 1.35f
                                                screenFlashColor = Color(0xFFEF4444)
                                                screenFlashAlpha = 0.45f
                                                feedbackToast = if (hearts > 0) {
                                                    "اصطدمت بحاجز! تبقّى $hearts قلوب 💥"
                                                } else {
                                                    "نفدت قلوبك! أعد المحاولة لتجاوز الحواجز 💪"
                                                }
                                                feedbackTimer = 1.7f
                                                spawnFloatingPopup("-1 ❤️ اصطدام!", Color(0xFFF87171))
                                                if (hearts <= 0) {
                                                    concludeRun(victory = false)
                                                    return@withFrameNanos
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (obs.z > 1.06f) {
                                if (!obs.wasDodgedCleanly && !obs.resolved) {
                                    obstaclesDodged += 1
                                }
                                if (clearedWaveIds.add(obs.waveId)) {
                                    wavesClearedInCycle = (wavesClearedInCycle + 1).coerceAtMost(OBSTACLE_WAVES_PER_QUESTION)
                                }
                                obsIter.remove()
                            }
                        }

                        // After clearing all 3 obstacle waves -> Lock the exact next Question & announce the Gate!
                        if (wavesSpawnedInCycle >= OBSTACLE_WAVES_PER_QUESTION && obstaclesOnTrack.isEmpty()) {
                            val lockedNext = selectQuestionAt(latestQuestions, currentQuestionIdx)
                            activeGateQuestion = lockedNext
                            onQuestionShown(lockedNext.prompt)
                            warningCountdownSec = 0.90f
                            runPhase = RunPhase.QUESTION_WARNING
                        }
                    }

                    RunPhase.QUESTION_WARNING -> {
                        warningCountdownSec -= dt
                        if (warningCountdownSec <= 0f) {
                            gateZ = 0.04f
                            gateResolved = false
                            runPhase = RunPhase.QUESTION_APPROACH
                        }
                    }

                    RunPhase.QUESTION_APPROACH -> {
                        // Spawn subtle ambient track coins during question approach
                        coinSpawnCooldown -= dt
                        if (coinSpawnCooldown <= 0f && gateZ < 0.72f) {
                            val lane = Random.nextInt(0, 3)
                            coinsOnTrack.add(
                                TrackCoinEntity(
                                    id = nextEntityId++,
                                    lane = lane,
                                    z = 0.04f,
                                    elevationOffset = 0f
                                )
                            )
                            coinSpawnCooldown = (0.70f / worldSpeed).coerceAtLeast(0.32f)
                        }

                        // Advance Question Gate smoothly at readable speed
                        val gateApproachRate = 0.145f * (0.86f + stageSpec.speedMultiplier * 0.18f) * character.gateSpeedFactor
                        gateZ += dt * gateApproachRate

                        // Resolve Gate Collision using the EXACT locked activeGateQuestion!
                        if (gateZ >= 0.90f && !gateResolved) {
                            gateResolved = true
                            val lockedQ = activeGateQuestion
                            val isCorrect = RunnerCollisionEvaluator.isAnswerGateCorrect(
                                playerLane = currentLane,
                                lockedQuestion = lockedQ
                            )
                            val bossGateNow = gatesCleared >= gatesPerStage

                            if (isCorrect) {
                                correctAnswers += 1
                                combo = (combo + 1).coerceAtMost(stageSpec.maxComboCap)
                                if (combo > maxComboReached) maxComboReached = combo

                                val gateCoins = (25 * stageSpec.coinMultiplier * character.coinBonusMultiplier).toInt()
                                val comboPoints = (100 * combo * character.comboBonusMultiplier).toInt()
                                trackCoinsEarned += gateCoins
                                score += comboPoints

                                screenFlashColor = Color(0xFF22C55E)
                                screenFlashAlpha = 0.34f
                                feedbackToast = "إجابة صحيحة! +$gateCoins عملة • COMBO x$combo 🎯"
                                feedbackTimer = 1.6f
                                spawnFloatingPopup("+$gateCoins 🪙 صح! x$combo", Color(0xFF4ADE80))
                                spawnBurstParticles(
                                    centerX = canvasWidthPx * 0.5f + (currentLane - 1) * (canvasWidthPx * 0.25f),
                                    centerY = canvasHeightPx * 0.68f,
                                    count = 24,
                                    includeCoins = true
                                )

                                if (bossGateNow && !stageSpec.isEndlessStage) {
                                    // Trigger Boss Golden Treasure Chest Celebration!
                                    runPhase = RunPhase.BOSS_CELEBRATION
                                    bossChestOpeningPhase = 0f
                                    spawnBurstParticles(
                                        centerX = canvasWidthPx * 0.5f,
                                        centerY = canvasHeightPx * 0.55f,
                                        count = 64,
                                        includeCoins = true
                                    )
                                    feedbackToast = "انتصار! فتح ${stageSpec.chestNameAr} (+${stageSpec.bossRewardCoins} عملة) 🎉"
                                    feedbackTimer = 2.6f
                                    return@withFrameNanos
                                } else if (bossGateNow && stageSpec.isEndlessStage) {
                                    gatesCleared = 0
                                    trackCoinsEarned += stageSpec.bossRewardCoins
                                    spawnBurstParticles(
                                        centerX = canvasWidthPx * 0.5f,
                                        centerY = canvasHeightPx * 0.55f,
                                        count = 52,
                                        includeCoins = true
                                    )
                                    feedbackToast = "تاج أسطورة الثانوية! +${stageSpec.bossRewardCoins} عملة 👑"
                                    feedbackTimer = 2.5f
                                } else {
                                    gatesCleared += 1
                                }
                            } else {
                                val correctText = lockedQ.options.getOrElse(lockedQ.correctIndex) { "" }
                                if (shieldActive) {
                                    shieldActive = false
                                    screenFlashColor = Color(0xFFF59E0B)
                                    screenFlashAlpha = 0.38f
                                    feedbackToast = "درع المعرفة حماك! 🛡️ الإجابة الصحيحة: $correctText"
                                    feedbackTimer = 2.1f
                                    spawnFloatingPopup("🛡️ درع المعرفة!", Color(0xFFFACC15))
                                } else {
                                    wrongAnswers += 1
                                    hearts = (hearts - 1).coerceAtLeast(0)
                                    combo = 1
                                    cameraShakeSec = 0.30f
                                    screenFlashColor = Color(0xFFEF4444)
                                    screenFlashAlpha = 0.45f
                                    feedbackToast = "إجابة خاطئة! الصحيح: $correctText"
                                    feedbackTimer = 2.1f
                                    spawnFloatingPopup("-1 ❤️ خطأ!", Color(0xFFF87171))
                                    if (hearts <= 0) {
                                        concludeRun(victory = false)
                                        return@withFrameNanos
                                    }
                                }
                            }
                        }

                        // Gate passed -> Launch into the next thrilling 3-wave Obstacle Sprint!
                        if (gateZ >= 1.12f) {
                            currentQuestionIdx += 1
                            detectorActiveForGate = false
                            wavesSpawnedInCycle = 0
                            wavesClearedInCycle = 0
                            clearedWaveIds.clear()
                            waveSpawnCooldown = 0.55f
                            gateZ = 0.04f
                            gateResolved = false
                            runPhase = RunPhase.OBSTACLE_SPRINT
                        }
                    }

                    RunPhase.BOSS_CELEBRATION -> Unit
                }
            }
        }
    }

    // Native Paints for crisp Arabic labels on Canvas
    val gateTextPaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(6f, 0f, 2f, android.graphics.Color.argb(200, 0, 0, 0))
        }
    }
    val coinLetterPaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.rgb(146, 64, 14)
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val popupTextPaint = remember {
        Paint().apply {
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }

    // Dynamic camera shake offsets on obstacle/wrong-gate hits
    val shakeStrength = if (cameraShakeSec > 0f) (cameraShakeSec / 0.32f) * 18f else 0f
    val shakeX = if (shakeStrength > 0f) sin(runTimeSec * 65f) * shakeStrength else 0f
    val shakeY = if (shakeStrength > 0f) cos(runTimeSec * 52f) * shakeStrength * 0.7f else 0f

    val liveJumpNorm = if (jumpPhase >= 0f) sin(jumpPhase * PI.toFloat()).coerceIn(0f, 1f) else 0f
    val liveJumpArcPx = liveJumpNorm * (132f * character.jumpDurationMultiplier)
    val isSlidingNow = slideRemainingSec > 0f
    val isInvulnerableBlink = invulnerableSec > 0f && (sin(runTimeSec * 36f) > 0f)

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.skyTop)
                .pointerInput(stageNumber, runSessionId) {
                    var dragAccumX = 0f
                    var dragAccumY = 0f
                    var consumed = false
                    detectDragGestures(
                        onDragStart = {
                            dragAccumX = 0f
                            dragAccumY = 0f
                            consumed = false
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            if (consumed) return@detectDragGestures
                            dragAccumX += dragAmount.x
                            dragAccumY += dragAmount.y
                            if (abs(dragAccumX) > 34f && abs(dragAccumX) > abs(dragAccumY)) {
                                // dragAmount.x > 0 is ALWAYS finger moving physically right (lane 0->1->2)
                                triggerLaneSwitch(if (dragAccumX > 0f) 1 else -1)
                                consumed = true
                            } else if (dragAccumY < -40f && abs(dragAccumY) > abs(dragAccumX)) {
                                triggerJump()
                                consumed = true
                            } else if (dragAccumY > 40f && abs(dragAccumY) > abs(dragAccumX)) {
                                triggerSlide()
                                consumed = true
                            }
                        }
                    )
                }
                .pointerInput(stageNumber, runSessionId) {
                    detectTapGestures { offset ->
                        if (isPaused || runSummary != null || runPhase == RunPhase.BOSS_CELEBRATION) return@detectTapGestures
                        val third = size.width / 3f
                        val tappedLane = when {
                            offset.x < third -> 0
                            offset.x < third * 2f -> 1
                            else -> 2
                        }
                        if (tappedLane != currentLane) {
                            laneTiltTarget = (tappedLane - currentLane) * 14f
                            currentLane = tappedLane
                        }
                    }
                }
        ) {
            // 1. Dynamic Parallax 3D Stage Artwork Backdrop (Moves with Lane Sway, Jump, Breathing Zoom & Impact Shake!)
            val dynamicZoom = 1.12f + sin(runTimeSec * 1.4f) * 0.016f + (zoneAtmosphere.zoneIndex * 0.015f)
            Image(
                painter = painterResource(id = StageThemeEngine.backdropResForStage(stageNumber)),
                contentDescription = stageSpec.nameAr,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = dynamicZoom
                        scaleY = dynamicZoom
                        translationX = (-animatedLaneOffset * 28f) + shakeX
                        translationY = (liveJumpArcPx * 0.14f) + shakeY
                    }
            )

            // 2. 60 FPS 3D Dynamic World, Obstacles, Coins, Portals & Ground FX Canvas
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = shakeX
                        translationY = shakeY
                    }
            ) {
                val w = size.width
                val h = size.height
                canvasWidthPx = w
                canvasHeightPx = h

                val horizonY = h * 0.36f
                val playerY = h * 0.80f
                val topHalfW = w * 0.25f
                val bottomHalfW = w * 0.45f

                fun projectY(z: Float): Float {
                    val depth = z.coerceIn(0f, 1.25f).pow(1.22f)
                    return horizonY + depth * (playerY - horizonY)
                }

                fun halfWidthAt(z: Float): Float {
                    val depth = z.coerceIn(0f, 1.25f).pow(1.22f)
                    return topHalfW + depth * (bottomHalfW - topHalfW)
                }

                fun laneCenterX(laneIndex: Float, z: Float): Float {
                    val hw = halfWidthAt(z)
                    val laneWidth = (hw * 2f) / 3f
                    return w * 0.5f + (laneIndex - 1f) * laneWidth
                }

                // 2A. 60 FPS Scrolling 3D Runway Deck, Sleepers, Rails, Roadside Landmarks, Speed Arches & Speed Lines!
                with(RunnerWorld3DRenderer) {
                    drawDynamicScrollingWorld3D(
                        stageNumber = stageNumber,
                        palette = palette,
                        atmosphere = zoneAtmosphere,
                        scrollPhase = scrollPhase,
                        distanceMeters = distanceMeters,
                        timeSec = runTimeSec,
                        combo = combo,
                        horizonY = horizonY,
                        playerY = playerY,
                        topHalfW = topHalfW,
                        bottomHalfW = bottomHalfW
                    )
                }

                // 2B. Draw 3D Gold Coins (Including Parabolic Jump Arcs over Tires!)
                coinsOnTrack.sortedBy { it.z }.forEach { coin ->
                    if (coin.z in 0.04f..1.05f) {
                        val effectiveLane = if (magnetRemainingSec > 0f && coin.z > 0.50f) {
                            val pull = ((coin.z - 0.50f) / 0.36f).coerceIn(0f, 1f)
                            coin.lane.toFloat() * (1f - pull) + (animatedLaneOffset + 1f) * pull
                        } else {
                            coin.lane.toFloat()
                        }
                        val cx = laneCenterX(effectiveLane, coin.z)
                        val cy = projectY(coin.z) - (22f + coin.elevationOffset) * (0.35f + coin.z * 0.65f)
                        val r = 13f + coin.z * 19f
                        draw3DGoldCoin(Offset(cx, cy), r, runTimeSec + coin.id * 0.4f, coinLetterPaint)
                    }
                }

                // 2C. Draw Approaching 3D Subway Surfers Obstacles (Sorted back-to-front by Z!)
                obstaclesOnTrack.sortedBy { it.z }.forEach { obs ->
                    if (obs.z in 0.03f..1.05f) {
                        val ox = laneCenterX(obs.lane.toFloat(), obs.z)
                        val oy = projectY(obs.z)
                        val laneW = (halfWidthAt(obs.z) * 2f) / 3f
                        drawTrackObstacle3D(
                            obstacle = obs,
                            cx = ox,
                            groundY = oy,
                            laneWidth = laneW,
                            z = obs.z,
                            timeSec = runTimeSec,
                            palette = palette
                        )
                    }
                }

                // 2D. Draw Boss Golden Treasure Chest & Floating Trophies on Boss Gate!
                if ((isBossGateActive && runPhase == RunPhase.QUESTION_APPROACH) || runPhase == RunPhase.BOSS_CELEBRATION) {
                    val chestZ = if (runPhase == RunPhase.BOSS_CELEBRATION) 0.72f else (gateZ * 0.85f).coerceIn(0.18f, 0.75f)
                    val chestY = projectY(chestZ)
                    val chestScale = 0.58f + chestZ * 0.95f
                    drawGoldenTreasureChest(
                        center = Offset(w * 0.5f, chestY - 28f * chestScale),
                        scale = chestScale,
                        openProgress = bossChestOpeningPhase.coerceIn(0f, 1f),
                        timeSec = runTimeSec
                    )
                }

                // 2E. Draw 3 Stage-Specific 3D Architectural Answer Gates (Only during QUESTION_APPROACH!)
                if (runPhase == RunPhase.QUESTION_APPROACH && gateZ in 0.04f..1.03f) {
                    val gy = projectY(gateZ)
                    val hw = halfWidthAt(gateZ)
                    val gateW = (hw * 2f) / 3f * 0.90f
                    val gateH = (112f + gateZ * 142f)

                    for (laneIdx in 0..2) {
                        val gx = laneCenterX(laneIdx.toFloat(), gateZ)
                        val isCorrectGate = laneIdx == activeGateQuestion.correctIndex
                        val highlightGold = detectorActiveForGate && isCorrectGate && (sin(runTimeSec * 14f) > -0.2f)
                        val frameColor = when {
                            highlightGold -> Color(0xFFFACC15)
                            isBossGateActive -> Color(0xFFF59E0B)
                            else -> palette.gateFrameColors[laneIdx % palette.gateFrameColors.size]
                        }
                        val glowColor = if (highlightGold) Color(0xFFFEF08A) else palette.gateGlowColors[laneIdx % palette.gateGlowColors.size]
                        val optionLabel = activeGateQuestion.options.getOrElse(laneIdx) { "" }

                        drawStagePortalGate(
                            style = stageSpec.gateStyle,
                            gx = gx,
                            gy = gy,
                            gateW = gateW,
                            gateH = gateH,
                            gateZ = gateZ,
                            frameColor = frameColor,
                            glowColor = glowColor,
                            highlightGold = highlightGold,
                            optionLabel = optionLabel,
                            textPaint = gateTextPaint
                        )
                    }
                }

                // 2F. Draw 3D Ground Shadow, Jump/Slide Speed Trail & Shield/Magnet Aura under Character
                val playerX = laneCenterX(animatedLaneOffset + 1f, 0.98f)
                drawRunnerCharacterGroundEffects3D(
                    character = character,
                    centerX = playerX,
                    footY = playerY,
                    scale = (w / 375f).coerceIn(1.0f, 1.38f),
                    runPhase = (runTimeSec * 2.35f) % 1f,
                    hasShield = shieldActive,
                    hasMagnet = magnetRemainingSec > 0f,
                    jumpArcNormalized = liveJumpNorm,
                    isSliding = isSlidingNow
                )
            }

            // 3. 3D Back-Facing Running Character Sprite (Facing Forward Into the Stage with Jump/Slide/Blink!)
            val playerDepth = 0.98f.pow(1.22f)
            val livePlayerFootY = canvasHeightPx * 0.80f
            val liveHalfW = (canvasWidthPx * 0.25f) + playerDepth * (canvasWidthPx * 0.20f)
            val liveLaneW = (liveHalfW * 2f) / 3f
            val livePlayerX = canvasWidthPx * 0.5f + animatedLaneOffset * liveLaneW + shakeX

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                RunnerBackCharacter3DOverlay(
                    character = character,
                    centerX = livePlayerX,
                    footY = livePlayerFootY - liveJumpArcPx + shakeY,
                    runPhase = (runTimeSec * 2.35f) % 1f,
                    laneTilt = animatedTilt / 14f,
                    isHitFlashing = screenFlashColor == Color(0xFFEF4444) && screenFlashAlpha > 0.15f,
                    jumpArcNormalized = liveJumpNorm,
                    isSliding = isSlidingNow,
                    isInvulnerableBlink = isInvulnerableBlink
                )
            }

            // 4. Foreground Confetti, Floating Score Popups & Impact Flash Canvas
            Canvas(modifier = Modifier.fillMaxSize()) {
                particles.forEach { p ->
                    if (p.isCoin) {
                        draw3DGoldCoin(Offset(p.x, p.y), p.size * p.life.coerceAtLeast(0.4f), runTimeSec * 3f, coinLetterPaint)
                    } else {
                        drawRoundRect(
                            color = p.color.copy(alpha = p.life.coerceIn(0f, 1f)),
                            topLeft = Offset(p.x, p.y),
                            size = Size(p.size, p.size * 0.6f),
                            cornerRadius = CornerRadius(3f, 3f)
                        )
                    }
                }
                drawFloatingScorePopups(floatingPopups, popupTextPaint)
                if (screenFlashAlpha > 0f && screenFlashColor != null) {
                    drawRect(color = screenFlashColor!!.copy(alpha = screenFlashAlpha))
                }
            }

            // ================================================================
            // TOP HUD (Pause, Hearts, Stage Badge, Coins, Combo, Dynamic Sprint/Question Card)
            // ================================================================
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        onClick = { isPaused = !isPaused },
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.50f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("game_pause_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                contentDescription = "إيقاف مؤقت",
                                tint = Color.White
                            )
                        }
                    }

                    // 3 Red Hearts
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.50f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            for (i in 1..3) {
                                Icon(
                                    imageVector = if (i <= hearts) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = "قلب",
                                    tint = if (i <= hearts) Color(0xFFEF4444) else Color.White.copy(alpha = 0.38f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Stage Badge
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = palette.hudBadgeBg,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = "المرحلة ${stageSpec.number} • ${stageSpec.nameAr}",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }

                    // Live Gold Coins
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xDD451A03),
                        border = BorderStroke(1.dp, Color(0xFFFACC15))
                    ) {
                        Text(
                            text = "${shopState.coins + trackCoinsEarned} عملة",
                            color = Color(0xFFFEF08A),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                // Combo + Live Distance + Feedback Toast Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (combo >= 4) Color(0xFFD97706) else Color.Black.copy(alpha = 0.50f),
                            border = BorderStroke(1.dp, Color(0xFFFDE047))
                        ) {
                            Text(
                                text = "COMBO x$combo",
                                color = Color(0xFFFEF08A),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Black.copy(alpha = 0.50f),
                            border = BorderStroke(1.dp, zoneAtmosphere.trackAccent.copy(alpha = 0.7f))
                        ) {
                            Text(
                                text = "${distanceMeters.toInt()}م • ${zoneAtmosphere.zoneTitleAr}",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (feedbackToast != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xE60F172A),
                            border = BorderStroke(1.dp, Color(0xFF38BDF8))
                        ) {
                            Text(
                                text = feedbackToast.orEmpty(),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                // Phase-Aware Center Banner:
                // - OBSTACLE_SPRINT: Crisp Subway Surfers Obstacle Wave Tracker (0/3 -> 3/3)
                // - QUESTION_WARNING: Exciting "استعد لبوابة السؤال!" preview banner
                // - QUESTION_APPROACH: Full High-Contrast Question Card (Royal Gold for Boss!)
                when (runPhase) {
                    RunPhase.OBSTACLE_SPRINT -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xCC0F172A),
                            border = BorderStroke(1.5.dp, zoneAtmosphere.trackAccent),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = "🚧 تخطَّ الحواجز للوصول للسؤال!",
                                        color = Color(0xFFFEF08A),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "اسحب للأعلى للقفز ⬆️ • للأسفل للانزلاق ⬇️ • يمين/يسار للمناورة",
                                        color = Color.White.copy(alpha = 0.85f),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = zoneAtmosphere.trackAccent.copy(alpha = 0.25f),
                                    border = BorderStroke(1.dp, zoneAtmosphere.trackAccent)
                                ) {
                                    Text(
                                        text = "موجة ${wavesClearedInCycle.coerceAtMost(OBSTACLE_WAVES_PER_QUESTION)}/$OBSTACLE_WAVES_PER_QUESTION",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }

                    RunPhase.QUESTION_WARNING -> {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color(0xEB1E3A8A),
                            border = BorderStroke(2.5.dp, Color(0xFFFACC15)),
                            shadowElevation = 6.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = if (isBossGateActive) "👑 استعد لتحدي الزعيم الآن!" else "🎯 أحسنت! استعد لبوابة السؤال الآن...",
                                    color = Color(0xFFFACC15),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = activeGateQuestion.prompt,
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 19.sp
                                )
                            }
                        }
                    }

                    RunPhase.QUESTION_APPROACH, RunPhase.BOSS_CELEBRATION -> {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (isBossGateActive) Color(0xEB291705) else Color(0xF5FFFFFF),
                            border = BorderStroke(
                                width = 2.5.dp,
                                color = if (isBossGateActive) Color(0xFFFACC15) else Color(0xFF38BDF8)
                            ),
                            shadowElevation = 6.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                if (isBossGateActive) {
                                    Text(
                                        text = "👑 تحدي الزعيم • افتح ${stageSpec.chestNameAr} (+${stageSpec.bossRewardCoins} عملة)",
                                        color = Color(0xFFFACC15),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Spacer(Modifier.height(3.dp))
                                }
                                Text(
                                    text = activeGateQuestion.prompt,
                                    color = if (isBossGateActive) Color.White else Color(0xFF0F172A),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 20.sp
                                )
                            }
                        }
                    }
                }
            }

            // ================================================================
            // BOTTOM HUD (Quick Jump/Slide + 3 Power-Up Buttons + Golden Stage Progress)
            // ================================================================
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Ergonomic Jump & Slide Quick Controls (Complementing Swipe Up / Swipe Down!)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = { triggerJump() },
                        shape = RoundedCornerShape(16.dp),
                        color = if (jumpPhase >= 0f) Color(0xFF16A34A) else Color(0xCC0F172A),
                        border = BorderStroke(1.5.dp, Color(0xFF4ADE80)),
                        modifier = Modifier.testTag("runner_jump_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.ArrowUpward, contentDescription = "اقفز", tint = Color(0xFF4ADE80), modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("اقفز", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }

                    Surface(
                        onClick = { triggerSlide() },
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSlidingNow) Color(0xFF0284C7) else Color(0xCC0F172A),
                        border = BorderStroke(1.5.dp, Color(0xFF38BDF8)),
                        modifier = Modifier.testTag("runner_slide_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.ArrowDownward, contentDescription = "انزلق", tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("انزلق", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }

                // 3 Power-Up Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    PowerUpHudButton(
                        title = "مغناطيس",
                        icon = Icons.Default.Bolt,
                        accent = Color(0xFFF59E0B),
                        badge = if (magnetRemainingSec > 0f) "${magnetRemainingSec.toInt()}ث" else "$magnetCharges",
                        active = magnetRemainingSec > 0f,
                        enabled = magnetCharges > 0 && magnetRemainingSec <= 0f,
                        onClick = {
                            if (magnetCharges > 0) {
                                magnetCharges -= 1
                                magnetRemainingSec = PowerUpType.COIN_MAGNET.magnetDurationSeconds(shopState.magnetLevel)
                                feedbackToast = "تم تفعيل مغناطيس العملات 🧲"
                                feedbackTimer = 1.5f
                            }
                        }
                    )
                    PowerUpHudButton(
                        title = "درع",
                        icon = Icons.Default.Shield,
                        accent = Color(0xFF1A6FE3),
                        badge = if (shieldActive) "نشط" else "$shieldCharges",
                        active = shieldActive,
                        enabled = shieldCharges > 0 && !shieldActive,
                        onClick = {
                            if (shieldCharges > 0 && !shieldActive) {
                                shieldCharges -= 1
                                shieldActive = true
                                feedbackToast = "درع المعرفة نشط الآن 🛡️"
                                feedbackTimer = 1.5f
                            }
                        }
                    )
                    PowerUpHudButton(
                        title = "كاشف",
                        icon = Icons.Default.RemoveRedEye,
                        accent = Color(0xFF10B981),
                        badge = if (detectorActiveForGate) "مضيء" else "$detectorCharges",
                        active = detectorActiveForGate,
                        enabled = detectorCharges > 0 && !detectorActiveForGate,
                        onClick = {
                            if (detectorCharges > 0 && !detectorActiveForGate) {
                                detectorCharges -= 1
                                detectorActiveForGate = true
                                feedbackToast = "تم تجهيز الكاشف الذهبي للبوابة القادمة ✨"
                                feedbackTimer = 1.5f
                            }
                        }
                    )
                }

                // Golden Stage Progress Bar with Boss Treasure Chest Endpoint
                GoldenStageProgressBar(
                    gatesCleared = gatesCleared,
                    totalStandardGates = gatesPerStage,
                    isBossActive = isBossGateActive
                )
            }

            // ================================================================
            // PAUSE OVERLAY DIALOG
            // ================================================================
            if (isPaused && runSummary == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "إيقاف مؤقت ⏸️",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF0F172A)
                            )
                            Text(
                                text = "المرحلة ${stageSpec.number}: ${stageSpec.nameAr}",
                                fontSize = 13.sp,
                                color = Color(0xFF64748B)
                            )
                            Button(
                                onClick = { isPaused = false },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1A6FE3)),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("متابعة السباق", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { onRestartStage(stageNumber) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("إعادة المرحلة", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onExitToHub,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Home, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("العودة لمركز الألعاب", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // ================================================================
            // STAGE COMPLETE / BOSS TREASURE VICTORY / GAME OVER & RETRY CARD
            // ================================================================
            runSummary?.let { summary ->
                StageResultOverlayCard(
                    summary = summary,
                    character = character,
                    obstaclesDodged = obstaclesDodged,
                    distanceMeters = distanceMeters.toInt(),
                    onNextStage = {
                        val nextStage = (summary.stageNumber + 1).coerceAtMost(TOTAL_GAME_STAGES)
                        onAdvanceToStage(nextStage)
                    },
                    onRetryStage = { onRestartStage(summary.stageNumber) },
                    onExitToHub = onExitToHub
                )
            }
        }
    }
}

@Composable
private fun PowerUpHudButton(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    badge: String,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color = if (active) accent else Color.Black.copy(alpha = 0.58f),
        border = BorderStroke(1.5.dp, if (enabled || active) accent else Color.White.copy(alpha = 0.22f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = title, tint = Color.White, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(5.dp))
            Text(title, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(5.dp))
            Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.22f)
            ) {
                Text(
                    text = badge,
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun GoldenStageProgressBar(
    gatesCleared: Int,
    totalStandardGates: Int,
    isBossActive: Boolean
) {
    val progress = ((gatesCleared.toFloat() + if (isBossActive) 0.5f else 0f) / (totalStandardGates + 1f)).coerceIn(0f, 1f)
    Surface(
        shape = RoundedCornerShape(50),
        color = Color(0xCC1E1405),
        border = BorderStroke(1.5.dp, Color(0xFFF59E0B)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "البوابات $gatesCleared/$totalStandardGates",
                color = Color(0xFFFEF08A),
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.16f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Brush.horizontalGradient(listOf(Color(0xFFF59E0B), Color(0xFFFEF08A))))
                )
            }
            Spacer(Modifier.width(10.dp))
            Icon(
                imageVector = Icons.Default.EmojiEvents,
                contentDescription = "بوابة الزعيم وصندوق الكنز",
                tint = if (isBossActive) Color(0xFFFACC15) else Color(0xFFD97706),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun StageResultOverlayCard(
    summary: RunSummaryResult,
    character: GameCharacterId,
    obstaclesDodged: Int,
    distanceMeters: Int,
    onNextStage: () -> Unit,
    onRetryStage: () -> Unit,
    onExitToHub: () -> Unit
) {
    val stageSpec = StageThemeEngine.stageFor(summary.stageNumber)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.74f)),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(2.5.dp, if (summary.victory) Color(0xFFF59E0B) else Color(0xFFEF4444)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp)
                .testTag("stage_result_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CharacterPortraitCanvas(
                    character = character,
                    modifier = Modifier.size(92.dp)
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (summary.victory) "مبارك! أتممت المرحلة ${summary.stageNumber} 🏆" else "انتهت المحاولة • لم تُفتح المرحلة بعد!",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (summary.victory) Color(0xFFB45309) else Color(0xFFB91C1C),
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (summary.victory) stageSpec.nameAr else "${stageSpec.nameAr} • أعد المحاولة وتفادَ الحواجز!",
                    fontSize = 13.sp,
                    color = Color(0xFF64748B),
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(14.dp))

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (summary.victory) Color(0xFFFEF3C7) else Color(0xFFFEF2F2),
                    border = BorderStroke(1.dp, if (summary.victory) Color(0xFFFCD34D) else Color(0xFFFCA5A5)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SummaryStatRow("المسافة المقطوعة • الحواجز المجتازة", "${distanceMeters}م • $obstaclesDodged حاجز")
                        SummaryStatRow("الإجابات الصحيحة / أعلى Combo", "${summary.correctAnswers} صحيحة • x${summary.maxCombo}")
                        SummaryStatRow("عملات المسار والبوابات", "+${summary.coinsEarnedFromTrack} عملة")
                        if (summary.victory) {
                            SummaryStatRow("مكافأة ${summary.chestNameAr}", "+${summary.bossChestBonus} عملة 🎁")
                        }
                        SummaryStatRow("إجمالي العملات المضافة", "+${summary.totalCoinsAdded} عملة 🪙", bold = true)
                        if (summary.newlyUnlockedStage != null) {
                            Text(
                                text = "🔓 تم فتح المرحلة ${summary.newlyUnlockedStage}: ${StageThemeEngine.stageFor(summary.newlyUnlockedStage).nameAr}!",
                                color = Color(0xFF047857),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                if (summary.victory && summary.stageNumber < TOTAL_GAME_STAGES) {
                    Button(
                        onClick = onNextStage,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1A6FE3)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("next_stage_button")
                    ) {
                        Text(
                            text = "الانتقال للمرحلة التالية ➔",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                } else if (!summary.victory) {
                    Button(
                        onClick = onRetryStage,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("retry_stage_primary_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "إعادة المحاولة الآن 🔄",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (summary.victory) {
                        OutlinedButton(
                            onClick = onRetryStage,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("retry_stage_button")
                        ) {
                            Text("العب مجدداً", fontWeight = FontWeight.Bold)
                        }
                    }
                    OutlinedButton(
                        onClick = onExitToHub,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("exit_to_hub_button")
                    ) {
                        Text("مركز الألعاب", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryStatRow(label: String, value: String, bold: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = Color(0xFF78350F),
            fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Medium
        )
        Text(
            text = value,
            fontSize = 13.sp,
            color = Color(0xFF92400E),
            fontWeight = FontWeight.ExtraBold
        )
    }
}
