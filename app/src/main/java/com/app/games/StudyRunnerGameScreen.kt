package com.app.games

import android.graphics.Paint
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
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
    isEndlessMode: Boolean = true,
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
    onExitToHub: () -> Unit,
    onCoinCollectedImmediate: (Int) -> Unit = {},
    onConsumeHoverboard: () -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val stageSpec = remember(stageNumber) { StageThemeEngine.stageFor(stageNumber) }
    val character = shopState.equippedCharacter
    val scope = rememberCoroutineScope()
    val gatesPerStage = stageSpec.standardGatesCount
    val endlessActive = isEndlessMode || stageSpec.isEndlessStage

    val latestQuestions by rememberUpdatedState(questions)

    // Procedural Studio AAA Audio Engine (13 SoundPool SFX + Adaptive Runner BGM)
    val audioEngine = remember { RunnerAudioEngine(context) }
    var isSoundMuted by remember { mutableStateOf(false) }
    DisposableEffect(audioEngine) {
        onDispose {
            audioEngine.release()
        }
    }

    // Photorealistic 3D Unreal-Engine-5 Sprite Atlas (Trains, Barricades, Tires, Laser Gantry, Gold Coin)
    var spriteAtlas by remember { mutableStateOf(RunnerSpriteAtlas()) }
    LaunchedEffect(context) {
        spriteAtlas = RunnerSpriteAtlasLoader.loadOrGet(context)
    }

    // Core Gameplay State (keyed by stageNumber AND runSessionId so Retry resets 100% cleanly!)
    var isPaused by remember(stageNumber, runSessionId) { mutableStateOf(false) }
    var hearts by remember(stageNumber, runSessionId) { mutableIntStateOf(3) }
    var currentLane by remember(stageNumber, runSessionId) { mutableIntStateOf(1) } // 0 = Left, 1 = Center, 2 = Right

    // True 60 FPS Kinematic Physics State (100% synced between visual & collision!)
    var playerLaneX by remember(stageNumber, runSessionId) { mutableFloatStateOf(1f) } // Smooth 0f..2f
    var laneTiltDeg by remember(stageNumber, runSessionId) { mutableFloatStateOf(0f) }
    var playerHeightNorm by remember(stageNumber, runSessionId) { mutableFloatStateOf(0f) } // 0f = ground, ~1.0f = peak
    var playerVelY by remember(stageNumber, runSessionId) { mutableFloatStateOf(0f) }
    var isFastDropping by remember(stageNumber, runSessionId) { mutableStateOf(false) }
    var pendingSlideOnLand by remember(stageNumber, runSessionId) { mutableStateOf(false) }
    var jumpBufferSec by remember(stageNumber, runSessionId) { mutableFloatStateOf(0f) }
    var landingSquashSec by remember(stageNumber, runSessionId) { mutableFloatStateOf(0f) }
    var slideRemainingSec by remember(stageNumber, runSessionId) { mutableFloatStateOf(0f) }
    var invulnerableSec by remember(stageNumber, runSessionId) { mutableFloatStateOf(0f) }
    var cameraShakeSec by remember(stageNumber, runSessionId) { mutableFloatStateOf(0f) }
    var fovPulse by remember(stageNumber, runSessionId) { mutableFloatStateOf(0f) }

    // Subway Surfers Sprint -> 3 Obstacle Waves -> Question Warning -> Question Gate Loop
    var runPhase by remember(stageNumber, runSessionId) { mutableStateOf(RunPhase.OBSTACLE_SPRINT) }
    var wavesSpawnedInCycle by remember(stageNumber, runSessionId) { mutableIntStateOf(0) }
    var wavesClearedInCycle by remember(stageNumber, runSessionId) { mutableIntStateOf(0) }
    var totalWavesGenerated by remember(stageNumber, runSessionId) { mutableIntStateOf(0) }
    var waveSpawnCooldown by remember(stageNumber, runSessionId) { mutableFloatStateOf(0.42f) }
    var warningCountdownSec by remember(stageNumber, runSessionId) { mutableFloatStateOf(0f) }
    val clearedWaveIds = remember(stageNumber, runSessionId) { mutableSetOf<Int>() }

    // Locked Active Question for the Current/Upcoming Gate
    var gatesCleared by remember(stageNumber, runSessionId) { mutableIntStateOf(0) }
    var totalGatesClearedInRun by remember(stageNumber, runSessionId) { mutableIntStateOf(0) }
    var currentQuestionIdx by remember(stageNumber, runSessionId) { mutableIntStateOf(0) }
    var activeGateQuestion by remember(stageNumber, runSessionId) {
        mutableStateOf(selectQuestionAt(questions, 0))
    }
    var gateZ by remember(stageNumber, runSessionId) { mutableFloatStateOf(0.04f) }
    var gateResolved by remember(stageNumber, runSessionId) { mutableStateOf(false) }

    // Dynamic 3D World Theme Progression: changes graphics, sky, 3D architecture & portals as you advance!
    val dynamicThemeStage = remember(stageNumber, totalGatesClearedInRun, endlessActive) {
        if (endlessActive) {
            ((stageNumber - 1 + (totalGatesClearedInRun / 2)) % TOTAL_GAME_STAGES) + 1
        } else {
            stageNumber
        }
    }
    val activeThemeSpec = remember(dynamicThemeStage) { StageThemeEngine.stageFor(dynamicThemeStage) }
    val palette = remember(dynamicThemeStage) { StageThemeEngine.paletteFor(dynamicThemeStage) }

    // Score, Economy & Distance Stats
    var trackCoinsEarned by remember(stageNumber, runSessionId) { mutableIntStateOf(0) }
    var score by remember(stageNumber, runSessionId) { mutableIntStateOf(0) }
    var combo by remember(stageNumber, runSessionId) { mutableIntStateOf(1) }
    var maxComboReached by remember(stageNumber, runSessionId) { mutableIntStateOf(1) }
    var correctAnswers by remember(stageNumber, runSessionId) { mutableIntStateOf(0) }
    var wrongAnswers by remember(stageNumber, runSessionId) { mutableIntStateOf(0) }
    var obstaclesDodged by remember(stageNumber, runSessionId) { mutableIntStateOf(0) }
    var distanceMeters by remember(stageNumber, runSessionId) { mutableFloatStateOf(0f) }

    // World Clock & Visual Feedback
    var scrollPhase by remember(stageNumber, runSessionId) { mutableFloatStateOf(0f) }
    var runTimeSec by remember(stageNumber, runSessionId) { mutableFloatStateOf(0f) }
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
    var hoverboardCharges by remember(stageNumber, runSessionId) { mutableIntStateOf(shopState.hoverboardCount) }
    var hoverboardRemainingSec by remember(stageNumber, runSessionId) { mutableFloatStateOf(0f) }
    var lastTapTimestampMs by remember(stageNumber, runSessionId) { mutableLongStateOf(0L) }

    // Track Entities & VFX
    val obstaclesOnTrack = remember(stageNumber, runSessionId) { mutableStateListOf<TrackObstacleEntity>() }
    val coinsOnTrack = remember(stageNumber, runSessionId) { mutableStateListOf<TrackCoinEntity>() }
    val particles = remember(stageNumber, runSessionId) { mutableStateListOf<CelebrationParticle>() }
    val floatingPopups = remember(stageNumber, runSessionId) { mutableStateListOf<FloatingScorePopup>() }
    val shockwaves = remember(stageNumber, runSessionId) { mutableStateListOf<TrackShockwave>() }
    var nextEntityId by remember(stageNumber, runSessionId) { mutableLongStateOf(1L) }
    var coinSpawnCooldown by remember(stageNumber, runSessionId) { mutableFloatStateOf(0.55f) }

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

    // Sync BGM playback & adaptive energy with game state
    LaunchedEffect(dynamicThemeStage, combo, isPaused, runSummary != null, isSoundMuted) {
        audioEngine.isMuted = isSoundMuted
        audioEngine.updateBgmState(
            stageNumber = dynamicThemeStage,
            combo = combo,
            shouldPlay = !isPaused && runSummary == null
        )
    }

    BackHandler {
        if (runSummary != null) {
            onExitToHub()
        } else {
            isPaused = !isPaused
        }
    }

    fun spawnBurstParticles(centerX: Float, centerY: Float, count: Int, includeCoins: Boolean) {
        val confettiColors = listOf(
            Color(0xFFFACC15), Color(0xFF38BDF8), Color(0xFF22C55E),
            Color(0xFFF43F5E), Color(0xFFA855F7), Color(0xFFF97316)
        )
        repeat(count) { idx ->
            val angle = Random.nextFloat() * 2f * PI.toFloat()
            val speed = 170f + Random.nextFloat() * 480f
            particles.add(
                CelebrationParticle(
                    x = centerX,
                    y = centerY,
                    vx = cos(angle) * speed,
                    vy = sin(angle) * speed - 260f,
                    color = confettiColors[idx % confettiColors.size],
                    size = if (includeCoins && idx % 3 == 0) 14f else (7f + Random.nextFloat() * 9f),
                    isCoin = includeCoins && idx % 3 == 0,
                    life = 1.0f
                )
            )
        }
    }

    fun spawnShockwave(laneNorm: Float, color: Color) {
        shockwaves.add(
            TrackShockwave(
                id = nextEntityId++,
                laneXNorm = laneNorm,
                color = color,
                progress = 0f
            )
        )
    }

    fun spawnFloatingPopup(text: String, color: Color) {
        val px = canvasWidthPx * 0.5f + (playerLaneX - 1f) * (canvasWidthPx * 0.27f)
        val py = canvasHeightPx * 0.66f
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

    fun executeJumpNow() {
        slideRemainingSec = 0f
        isFastDropping = false
        pendingSlideOnLand = false
        landingSquashSec = 0f
        val jumpFactor = sqrt(character.jumpDurationMultiplier.coerceIn(0.85f, 1.35f))
        playerVelY = 4.75f * jumpFactor
        playerHeightNorm = 0.01f
        audioEngine.playJump()
        spawnShockwave(playerLaneX - 1f, Color(0xFF38BDF8))
        spawnBurstParticles(
            centerX = canvasWidthPx * 0.5f + (playerLaneX - 1f) * (canvasWidthPx * 0.25f),
            centerY = canvasHeightPx * 0.79f,
            count = 7,
            includeCoins = false
        )
    }

    fun triggerLaneSwitch(delta: Int) {
        if (isPaused || runSummary != null || runPhase == RunPhase.BOSS_CELEBRATION) return
        val next = (currentLane + delta).coerceIn(0, 2)
        if (next != currentLane) {
            // Check for Subway Surfers Near-Miss Dodge Bonus!
            val escapingDanger = obstaclesOnTrack.any { obs ->
                !obs.resolved && !obs.nearMissAwarded && obs.lane == currentLane && obs.z in 0.62f..0.88f
            }
            if (escapingDanger) {
                obstaclesOnTrack
                    .filter { !it.resolved && !it.nearMissAwarded && it.lane == currentLane && it.z in 0.62f..0.88f }
                    .forEach { it.nearMissAwarded = true }
                val bonus = (20 * stageSpec.coinMultiplier).toInt().coerceAtLeast(20)
                trackCoinsEarned += bonus
                onCoinCollectedImmediate(bonus)
                score += bonus * combo
                fovPulse = 0.045f
                spawnFloatingPopup("+$bonus ⚡ تفادي خارق!", Color(0xFFFDE047))
                audioEngine.playDodgeBonus()
            } else {
                audioEngine.playSwipe(delta)
            }
            currentLane = next
            laneTiltDeg = delta * 17f
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun activateHoverboardNow() {
        if (isPaused || runSummary != null || runPhase == RunPhase.BOSS_CELEBRATION) return
        if (hoverboardCharges > 0 && hoverboardRemainingSec <= 0f) {
            hoverboardCharges -= 1
            onConsumeHoverboard()
            hoverboardRemainingSec = PowerUpType.HOVERBOARD.hoverboardDurationSeconds(shopState.hoverboardLevel)
            feedbackToast = "تم تفعيل زلاجة المتفوقين النفاثة! 🛹⚡"
            feedbackTimer = 1.6f
            audioEngine.playPowerUp()
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            spawnShockwave(playerLaneX - 1f, Color(0xFF00E5FF))
            spawnFloatingPopup("🛹 زلاجة نفاثة!", Color(0xFF00E5FF))
        }
    }

    fun triggerJump() {
        if (isPaused || runSummary != null || runPhase == RunPhase.BOSS_CELEBRATION) return
        if (playerHeightNorm <= 0.02f) {
            executeJumpNow()
        } else {
            // Subway Surfers 180ms Jump Input Buffer: executes on the exact frame feet touch ground!
            jumpBufferSec = 0.18f
        }
    }

    fun triggerSlide() {
        if (isPaused || runSummary != null || runPhase == RunPhase.BOSS_CELEBRATION) return
        if (playerHeightNorm > 0.02f) {
            // True Subway Surfers Fast-Drop Slam (smooth high-speed slam instead of teleport!)
            isFastDropping = true
            pendingSlideOnLand = true
            playerVelY = -10.8f
            audioEngine.playSlide()
        } else {
            slideRemainingSec = 0.68f
            landingSquashSec = 0.12f
            audioEngine.playSlide()
            spawnBurstParticles(
                centerX = canvasWidthPx * 0.5f + (playerLaneX - 1f) * (canvasWidthPx * 0.25f),
                centerY = canvasHeightPx * 0.79f,
                count = 8,
                includeCoins = false
            )
        }
    }

    fun concludeRun(victory: Boolean) {
        if (runSummary != null) return
        if (victory) audioEngine.playVictoryFanfare()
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
    // 60 FPS AAA KINEMATIC PHYSICS + SUBWAY SURFERS + QUIZ ENGINE LOOP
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
                // Calm, comfortable world speed so the player can read questions and control the character smoothly
                val calmBaseSpeed = 0.50f + (stageNumber - 1) * 0.022f
                val progressionBoost = (gatesCleared * 0.020f).coerceAtMost(0.18f)
                val endlessBoost = if (stageSpec.isEndlessStage) (gatesCleared * 0.015f).coerceAtMost(0.28f) else 0f
                val worldSpeed = (calmBaseSpeed + progressionBoost + endlessBoost).coerceIn(0.48f, 1.05f)

                // Smooth forward track scroll while the character moves actively
                scrollPhase = (scrollPhase + dt * worldSpeed * 0.62f) % 1f
                distanceMeters += dt * worldSpeed * 22f

                // 1. Snappy, Critically-Damped Horizontal Lane Physics (Visual == Collision!)
                val targetLaneX = currentLane.toFloat()
                val laneLerp = 1f - exp(-19.5f * dt)
                playerLaneX += (targetLaneX - playerLaneX) * laneLerp
                if (abs(targetLaneX - playerLaneX) < 0.004f) playerLaneX = targetLaneX

                // Settle lane banking tilt smoothly
                laneTiltDeg *= (1f - dt * 11f).coerceAtLeast(0f)
                if (fovPulse > 0f) fovPulse = (fovPulse - dt * 0.14f).coerceAtLeast(0f)

                // 2. True Gravity & Fast-Drop Vertical Kinematics + Input Buffer!
                if (jumpBufferSec > 0f) jumpBufferSec = (jumpBufferSec - dt).coerceAtLeast(0f)
                if (landingSquashSec > 0f) landingSquashSec = (landingSquashSec - dt).coerceAtLeast(0f)

                if (playerHeightNorm > 0f || playerVelY > 0f) {
                    val gravity = if (isFastDropping) -32.0f else (-14.4f / character.jumpDurationMultiplier.coerceIn(0.85f, 1.35f))
                    playerVelY += gravity * dt
                    playerHeightNorm += playerVelY * dt

                    if (playerHeightNorm <= 0f) {
                        playerHeightNorm = 0f
                        val slammed = isFastDropping
                        playerVelY = 0f
                        isFastDropping = false
                        landingSquashSec = if (slammed) 0.22f else 0.14f

                        if (slammed) {
                            audioEngine.playFastDropLand()
                            cameraShakeSec = cameraShakeSec.coerceAtLeast(0.11f)
                            spawnShockwave(playerLaneX - 1f, Color(0xFF38BDF8))
                            spawnBurstParticles(
                                centerX = canvasWidthPx * 0.5f + (playerLaneX - 1f) * (canvasWidthPx * 0.25f),
                                centerY = canvasHeightPx * 0.79f,
                                count = 12,
                                includeCoins = false
                            )
                        }
                        if (pendingSlideOnLand) {
                            pendingSlideOnLand = false
                            slideRemainingSec = 0.62f
                        } else if (jumpBufferSec > 0f) {
                            jumpBufferSec = 0f
                            executeJumpNow()
                        }
                    }
                } else if (jumpBufferSec > 0f) {
                    jumpBufferSec = 0f
                    executeJumpNow()
                }

                // 3. Timers & FX
                if (slideRemainingSec > 0f) slideRemainingSec = (slideRemainingSec - dt).coerceAtLeast(0f)
                if (invulnerableSec > 0f) invulnerableSec = (invulnerableSec - dt).coerceAtLeast(0f)
                if (cameraShakeSec > 0f) cameraShakeSec = (cameraShakeSec - dt).coerceAtLeast(0f)
                if (magnetRemainingSec > 0f) magnetRemainingSec = (magnetRemainingSec - dt).coerceAtLeast(0f)
                if (hoverboardRemainingSec > 0f) hoverboardRemainingSec = (hoverboardRemainingSec - dt).coerceAtLeast(0f)
                if (screenFlashAlpha > 0f) screenFlashAlpha = (screenFlashAlpha - dt * 2.6f).coerceAtLeast(0f)
                if (feedbackTimer > 0f) {
                    feedbackTimer -= dt
                    if (feedbackTimer <= 0f) feedbackToast = null
                }

                // Update expanding 3D shockwaves
                val swIter = shockwaves.listIterator()
                while (swIter.hasNext()) {
                    val sw = swIter.next()
                    sw.progress += dt * 3.1f
                    if (sw.progress >= 1f) swIter.remove()
                }

                // Update particles
                val pIter = particles.listIterator()
                while (pIter.hasNext()) {
                    val p = pIter.next()
                    p.x += p.vx * dt
                    p.y += p.vy * dt
                    p.vy += 720f * dt
                    p.life -= dt * 0.95f
                    if (p.life <= 0f) pIter.remove()
                }

                // Update floating score popups
                val popIter = floatingPopups.listIterator()
                while (popIter.hasNext()) {
                    val pop = popIter.next()
                    pop.y -= 140f * dt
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

                // 4. Advance Coins & Sparkling Pickups (Immediate live coin collection!)
                val cIter = coinsOnTrack.listIterator()
                val hasActiveCoinPull = magnetRemainingSec > 0f || hoverboardRemainingSec > 0f
                while (cIter.hasNext()) {
                    val coin = cIter.next()
                    coin.z += dt * worldSpeed * 0.36f
                    val inPickupZone = coin.z in 0.78f..1.06f
                    val laneMatches = abs(playerLaneX - coin.lane.toFloat()) <= 0.62f || hasActiveCoinPull
                    val heightMatches = coin.elevationOffset <= 28f || playerHeightNorm >= 0.14f || hasActiveCoinPull
                    if (!coin.collected && inPickupZone && laneMatches && heightMatches) {
                        coin.collected = true
                        val gain = (5 * stageSpec.coinMultiplier * character.coinBonusMultiplier).toInt().coerceAtLeast(5)
                        trackCoinsEarned += gain
                        onCoinCollectedImmediate(gain)
                        score += gain * combo
                        audioEngine.playCoinPickup()
                        spawnBurstParticles(
                            centerX = canvasWidthPx * 0.5f + (playerLaneX - 1f) * (canvasWidthPx * 0.25f),
                            centerY = canvasHeightPx * 0.72f - (playerHeightNorm * 145f),
                            count = 5,
                            includeCoins = true
                        )
                    }
                    if (coin.collected || coin.z > 1.16f) {
                        cIter.remove()
                    }
                }

                // 5. State Machine: OBSTACLE_SPRINT -> QUESTION_WARNING -> QUESTION_APPROACH
                when (runPhase) {
                    RunPhase.OBSTACLE_SPRINT -> {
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
                                waveSpawnCooldown = (1.54f / worldSpeed).coerceIn(1.02f, 1.82f)
                            }
                        }

                        // Advance Obstacles & Evaluate Continuous Forgiving Collision Physics
                        val obsIter = obstaclesOnTrack.listIterator()
                        while (obsIter.hasNext()) {
                            val obs = obsIter.next()
                            obs.z += dt * worldSpeed * 0.36f

                            if (!obs.resolved && obs.z in 0.85f..0.98f) {
                                val outcome = RunnerCollisionEvaluator.evaluateObstacleContinuous(
                                    playerLaneX = playerLaneX,
                                    obstacleLane = obs.lane,
                                    obstacleType = obs.type,
                                    jumpHeightNorm = playerHeightNorm,
                                    isSliding = slideRemainingSec > 0f
                                )
                                when (outcome) {
                                    ObstacleHitOutcome.NO_CONTACT -> Unit
                                    ObstacleHitOutcome.CLEARED_BY_JUMP -> {
                                        obs.resolved = true
                                        obs.wasDodgedCleanly = true
                                        obstaclesDodged += 1
                                        val bonus = (15 * stageSpec.coinMultiplier).toInt().coerceAtLeast(15)
                                        trackCoinsEarned += bonus
                                        onCoinCollectedImmediate(bonus)
                                        score += bonus * combo
                                        fovPulse = 0.04f
                                        audioEngine.playDodgeBonus()
                                        spawnFloatingPopup("+$bonus 🦘 قفزة بطل!", Color(0xFF4ADE80))
                                        spawnBurstParticles(
                                            centerX = canvasWidthPx * 0.5f + (playerLaneX - 1f) * (canvasWidthPx * 0.25f),
                                            centerY = canvasHeightPx * 0.70f,
                                            count = 12,
                                            includeCoins = false
                                        )
                                    }
                                    ObstacleHitOutcome.CLEARED_BY_SLIDE -> {
                                        obs.resolved = true
                                        obs.wasDodgedCleanly = true
                                        obstaclesDodged += 1
                                        val bonus = (15 * stageSpec.coinMultiplier).toInt().coerceAtLeast(15)
                                        trackCoinsEarned += bonus
                                        onCoinCollectedImmediate(bonus)
                                        score += bonus * combo
                                        fovPulse = 0.04f
                                        audioEngine.playDodgeBonus()
                                        spawnFloatingPopup("+$bonus ⚡ انزلاق محترف!", Color(0xFF38BDF8))
                                        spawnBurstParticles(
                                            centerX = canvasWidthPx * 0.5f + (playerLaneX - 1f) * (canvasWidthPx * 0.25f),
                                            centerY = canvasHeightPx * 0.76f,
                                            count = 12,
                                            includeCoins = false
                                        )
                                    }
                                    ObstacleHitOutcome.HIT_OBSTACLE -> {
                                        obs.resolved = true
                                        if (invulnerableSec <= 0f) {
                                            if (hoverboardRemainingSec > 0f) {
                                                hoverboardRemainingSec = 0f
                                                invulnerableSec = 1.35f
                                                cameraShakeSec = 0.20f
                                                screenFlashColor = Color(0xFF00E5FF)
                                                screenFlashAlpha = 0.34f
                                                feedbackToast = "الزلاجة النفاثة حطّمت الحاجز وحمتك! 🛹💥"
                                                feedbackTimer = 1.7f
                                                audioEngine.playShieldBreak()
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                spawnShockwave(playerLaneX - 1f, Color(0xFF00E5FF))
                                                spawnFloatingPopup("🛹 حماية الزلاجة!", Color(0xFF00E5FF))
                                                spawnBurstParticles(
                                                    centerX = canvasWidthPx * 0.5f + (playerLaneX - 1f) * (canvasWidthPx * 0.25f),
                                                    centerY = canvasHeightPx * 0.74f,
                                                    count = 24,
                                                    includeCoins = false
                                                )
                                            } else if (shieldActive) {
                                                shieldActive = false
                                                invulnerableSec = 1.25f
                                                cameraShakeSec = 0.22f
                                                screenFlashColor = Color(0xFFF59E0B)
                                                screenFlashAlpha = 0.36f
                                                feedbackToast = "درع المعرفة حطّم الحاجز وحماك! 🛡️"
                                                feedbackTimer = 1.6f
                                                audioEngine.playShieldBreak()
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                spawnShockwave(playerLaneX - 1f, Color(0xFFFACC15))
                                                spawnFloatingPopup("🛡️ درع حامٍ!", Color(0xFFFACC15))
                                                spawnBurstParticles(
                                                    centerX = canvasWidthPx * 0.5f + (playerLaneX - 1f) * (canvasWidthPx * 0.25f),
                                                    centerY = canvasHeightPx * 0.74f,
                                                    count = 22,
                                                    includeCoins = false
                                                )
                                            } else {
                                                hearts = (hearts - 1).coerceAtLeast(0)
                                                combo = 1
                                                cameraShakeSec = 0.36f
                                                invulnerableSec = 1.35f
                                                screenFlashColor = Color(0xFFEF4444)
                                                screenFlashAlpha = 0.48f
                                                feedbackToast = if (hearts > 0) {
                                                    "اصطدمت بحاجز! تبقّى $hearts قلوب 💥"
                                                } else {
                                                    "نفدت قلوبك! أعد المحاولة لتجاوز الحواجز 💪"
                                                }
                                                feedbackTimer = 1.7f
                                                audioEngine.playCrash()
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                spawnShockwave(playerLaneX - 1f, Color(0xFFEF4444))
                                                spawnFloatingPopup("-1 ❤️ اصطدام!", Color(0xFFF87171))
                                                spawnBurstParticles(
                                                    centerX = canvasWidthPx * 0.5f + (playerLaneX - 1f) * (canvasWidthPx * 0.25f),
                                                    centerY = canvasHeightPx * 0.74f,
                                                    count = 20,
                                                    includeCoins = false
                                                )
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

                        if (wavesSpawnedInCycle >= OBSTACLE_WAVES_PER_QUESTION && obstaclesOnTrack.isEmpty()) {
                            val lockedNext = selectQuestionAt(latestQuestions, currentQuestionIdx)
                            activeGateQuestion = lockedNext
                            onQuestionShown(lockedNext.prompt)
                            warningCountdownSec = 0.90f
                            audioEngine.playGateWarning()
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

                        val gateApproachRate = 0.088f * (0.85f + worldSpeed * 0.16f) * character.gateSpeedFactor
                        gateZ += dt * gateApproachRate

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
                                onCoinCollectedImmediate(gateCoins)
                                score += comboPoints
                                fovPulse = 0.06f

                                screenFlashColor = Color(0xFF22C55E)
                                screenFlashAlpha = 0.34f
                                feedbackToast = "إجابة صحيحة! +$gateCoins عملة • COMBO x$combo 🎯"
                                feedbackTimer = 1.6f
                                audioEngine.playGateCorrect(combo)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                spawnShockwave(playerLaneX - 1f, Color(0xFF4ADE80))
                                spawnFloatingPopup("+$gateCoins 🪙 صح! x$combo", Color(0xFF4ADE80))
                                spawnBurstParticles(
                                    centerX = canvasWidthPx * 0.5f + (playerLaneX - 1f) * (canvasWidthPx * 0.25f),
                                    centerY = canvasHeightPx * 0.68f,
                                    count = 28,
                                    includeCoins = true
                                )

                                if (bossGateNow && !endlessActive) {
                                    totalGatesClearedInRun += 1
                                    runPhase = RunPhase.BOSS_CELEBRATION
                                    bossChestOpeningPhase = 0f
                                    audioEngine.playVictoryFanfare()
                                    spawnBurstParticles(
                                        centerX = canvasWidthPx * 0.5f,
                                        centerY = canvasHeightPx * 0.55f,
                                        count = 68,
                                        includeCoins = true
                                    )
                                    feedbackToast = "انتصار! فتح ${stageSpec.chestNameAr} (+${stageSpec.bossRewardCoins} عملة) 🎉"
                                    feedbackTimer = 2.6f
                                    return@withFrameNanos
                                } else if (bossGateNow && endlessActive) {
                                    totalGatesClearedInRun += 1
                                    gatesCleared = 0
                                    trackCoinsEarned += activeThemeSpec.bossRewardCoins
                                    onCoinCollectedImmediate(activeThemeSpec.bossRewardCoins)
                                    audioEngine.playVictoryFanfare()
                                    spawnBurstParticles(
                                        centerX = canvasWidthPx * 0.5f,
                                        centerY = canvasHeightPx * 0.55f,
                                        count = 56,
                                        includeCoins = true
                                    )
                                    val nextWorldStage = ((stageNumber - 1 + (totalGatesClearedInRun / 2)) % TOTAL_GAME_STAGES) + 1
                                    val nextWorldSpec = StageThemeEngine.stageFor(nextWorldStage)
                                    feedbackToast = "فتح ${activeThemeSpec.chestNameAr} (+${activeThemeSpec.bossRewardCoins} 🪙) • انتقال لعالم: ${nextWorldSpec.nameAr} 👑"
                                    feedbackTimer = 2.8f
                                } else {
                                    totalGatesClearedInRun += 1
                                    gatesCleared += 1
                                    if (endlessActive && totalGatesClearedInRun % 2 == 0) {
                                        val nextWorldStage = ((stageNumber - 1 + (totalGatesClearedInRun / 2)) % TOTAL_GAME_STAGES) + 1
                                        val nextWorldSpec = StageThemeEngine.stageFor(nextWorldStage)
                                        feedbackToast = "🌍 منطقة جديدة: ${nextWorldSpec.nameAr} • إجابة صحيحة +$gateCoins 🪙"
                                        feedbackTimer = 2.2f
                                    }
                                }
                            } else {
                                val correctText = lockedQ.options.getOrElse(lockedQ.correctIndex) { "" }
                                if (shieldActive) {
                                    shieldActive = false
                                    screenFlashColor = Color(0xFFF59E0B)
                                    screenFlashAlpha = 0.38f
                                    feedbackToast = "درع المعرفة حماك! 🛡️ الإجابة الصحيحة: $correctText"
                                    feedbackTimer = 2.1f
                                    audioEngine.playShieldBreak()
                                    spawnShockwave(playerLaneX - 1f, Color(0xFFFACC15))
                                    spawnFloatingPopup("🛡️ درع المعرفة!", Color(0xFFFACC15))
                                } else {
                                    wrongAnswers += 1
                                    hearts = (hearts - 1).coerceAtLeast(0)
                                    combo = 1
                                    cameraShakeSec = 0.34f
                                    screenFlashColor = Color(0xFFEF4444)
                                    screenFlashAlpha = 0.45f
                                    feedbackToast = "إجابة خاطئة! الصحيح: $correctText"
                                    feedbackTimer = 2.1f
                                    audioEngine.playGateWrong()
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    spawnFloatingPopup("-1 ❤️ خطأ!", Color(0xFFF87171))
                                    if (hearts <= 0) {
                                        // If player cleared at least one full stage cycle in endless mode, count as victory!
                                        concludeRun(victory = endlessActive && totalGatesClearedInRun >= gatesPerStage)
                                        return@withFrameNanos
                                    }
                                }
                            }
                        }

                        if (gateZ >= 1.12f) {
                            currentQuestionIdx += 1
                            detectorActiveForGate = false
                            wavesSpawnedInCycle = 0
                            wavesClearedInCycle = 0
                            clearedWaveIds.clear()
                            waveSpawnCooldown = 0.52f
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

    // Dynamic camera shake & physics projection values
    val shakeStrength = if (cameraShakeSec > 0f) (cameraShakeSec / 0.36f) * 20f else 0f
    val shakeX = if (shakeStrength > 0f) sin(runTimeSec * 68f) * shakeStrength else 0f
    val shakeY = if (shakeStrength > 0f) cos(runTimeSec * 54f) * shakeStrength * 0.7f else 0f

    val activeLaneOffset = playerLaneX - 1f // Smooth -1f..+1f synced to physics
    val liveJumpArcPx = (playerHeightNorm.coerceIn(0f, 1.35f)) * 168f
    val isSlidingNow = slideRemainingSec > 0f
    val isInvulnerableBlink = invulnerableSec > 0f && (sin(runTimeSec * 36f) > 0f)
    val landingSquashNorm = (landingSquashSec / 0.22f).coerceIn(0f, 1f)

    // DPI-aware unified gesture thresholds (ZERO Compose touch-slop lag!)
    val swipeThresholdPx = with(density) { 24.dp.toPx() }
    val tapMaxTravelPx = with(density) { 14.dp.toPx() }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.skyTop)
                .pointerInput(stageNumber, runSessionId) {
                    // UNIFIED ZERO-LATENCY SUBWAY SURFERS GESTURE ENGINE:
                    // Instant swipe recognition from the very first pixel + fluid chained swipes + tap-to-lane!
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var anchor = down.position
                        var swipedAtAll = false
                        var maxTravel = 0f

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                // Clean tap-to-lane or double-tap for Hoverboard ONLY if finger didn't swipe!
                                if (!swipedAtAll && maxTravel <= tapMaxTravelPx) {
                                    if (!isPaused && runSummary == null && runPhase != RunPhase.BOSS_CELEBRATION) {
                                        val nowMs = System.currentTimeMillis()
                                        if (nowMs - lastTapTimestampMs in 40..340) {
                                            lastTapTimestampMs = 0L
                                            activateHoverboardNow()
                                        } else {
                                            lastTapTimestampMs = nowMs
                                            val third = size.width / 3f
                                            val tappedLane = when {
                                                change.position.x < third -> 0
                                                change.position.x < third * 2f -> 1
                                                else -> 2
                                            }
                                            val delta = tappedLane - currentLane
                                            if (delta != 0) {
                                                triggerLaneSwitch(if (delta > 0) 1 else -1)
                                                if (abs(delta) == 2) triggerLaneSwitch(if (delta > 0) 1 else -1)
                                            }
                                        }
                                    }
                                }
                                break
                            }

                            val dx = change.position.x - anchor.x
                            val dy = change.position.y - anchor.y
                            val dist = hypot(dx, dy)
                            if (dist > maxTravel) maxTravel = dist

                            if (abs(dx) >= swipeThresholdPx && abs(dx) > abs(dy) * 1.05f) {
                                triggerLaneSwitch(if (dx > 0f) 1 else -1)
                                anchor = change.position
                                swipedAtAll = true
                                change.consume()
                            } else if (dy <= -swipeThresholdPx && abs(dy) > abs(dx) * 1.05f) {
                                triggerJump()
                                anchor = change.position
                                swipedAtAll = true
                                change.consume()
                            } else if (dy >= swipeThresholdPx && abs(dy) > abs(dx) * 1.05f) {
                                triggerSlide()
                                anchor = change.position
                                swipedAtAll = true
                                change.consume()
                            }
                        }
                    }
                }
        ) {
            // 1. Calm, Steady 3D Stage Artwork Backdrop (Transitions dynamically as player advances through worlds!)
            Image(
                painter = painterResource(id = StageThemeEngine.backdropResForStage(dynamicThemeStage)),
                contentDescription = activeThemeSpec.nameAr,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.04f
                        scaleY = 1.04f
                        translationX = (-activeLaneOffset * 10f) + shakeX
                        translationY = shakeY
                    }
            )

            // 2. 60 FPS AAA 3D World, Twin-Rail Track, Photorealistic 3D Obstacles, Gold Coins & Portals Canvas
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

                val horizonY = h * 0.35f + (liveJumpArcPx * 0.07f)
                val playerY = h * 0.80f
                val topHalfW = w * 0.22f
                val bottomHalfW = w * 0.46f
                val vanishingX = w * 0.5f - (activeLaneOffset * w * 0.055f)

                fun projectDepth(z: Float): Float = z.coerceIn(0f, 1.32f).pow(1.52f)

                fun projectY(z: Float): Float = horizonY + projectDepth(z) * (playerY - horizonY)

                fun centerXAt(z: Float): Float {
                    val d = projectDepth(z)
                    return vanishingX + d * (w * 0.5f - vanishingX)
                }

                fun halfWidthAt(z: Float): Float = topHalfW + projectDepth(z) * (bottomHalfW - topHalfW)

                fun laneCenterX(laneIndex: Float, z: Float): Float {
                    val hw = halfWidthAt(z)
                    val laneWidth = (hw * 2f) / 3f
                    return centerXAt(z) + (laneIndex - 1f) * laneWidth
                }

                // 2A. 60 FPS Photorealistic 3D Subway Track, Chrome Steel Rails, Specular Glints, God-Rays & Shockwaves!
                with(RunnerWorld3DRenderer) {
                    drawDynamicScrollingWorld3D(
                        stageNumber = dynamicThemeStage,
                        palette = palette,
                        atmosphere = zoneAtmosphere,
                        scrollPhase = scrollPhase,
                        distanceMeters = distanceMeters,
                        timeSec = runTimeSec,
                        combo = combo,
                        activeLaneNorm = activeLaneOffset,
                        horizonY = horizonY,
                        playerY = playerY,
                        topHalfW = topHalfW,
                        bottomHalfW = bottomHalfW,
                        vanishingX = vanishingX,
                        shockwaves = shockwaves
                    )
                }

                // 2B. Draw Photorealistic Spinning 3D Gold Coins (Including Parabolic Jump Arcs over Tires!)
                val pullCoinsNow = magnetRemainingSec > 0f || hoverboardRemainingSec > 0f
                coinsOnTrack.sortedBy { it.z }.forEach { coin ->
                    if (coin.z in 0.04f..1.05f) {
                        val effectiveLane = if (pullCoinsNow && coin.z > 0.45f) {
                            val pull = ((coin.z - 0.45f) / 0.36f).coerceIn(0f, 1f)
                            coin.lane.toFloat() * (1f - pull) + playerLaneX * pull
                        } else {
                            coin.lane.toFloat()
                        }
                        val cx = laneCenterX(effectiveLane, coin.z)
                        val scaleDepth = projectDepth(coin.z)
                        val cy = projectY(coin.z) - (22f + coin.elevationOffset) * (0.30f + scaleDepth * 0.74f)
                        val r = 11f + scaleDepth * 23f
                        draw3DGoldCoin(
                            center = Offset(cx, cy),
                            radius = r,
                            phase = runTimeSec + coin.id * 0.4f,
                            letterPaint = coinLetterPaint,
                            coinSprite = spriteAtlas.goldCoin
                        )
                    }
                }

                // 2C. Draw Approaching Photorealistic 3D Subway Obstacles (Sorted back-to-front by Z!)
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
                            palette = palette,
                            spriteAtlas = spriteAtlas
                        )
                    }
                }

                // 2D. Draw Boss Golden Treasure Chest & Floating Trophies on Boss Gate!
                if ((isBossGateActive && runPhase == RunPhase.QUESTION_APPROACH) || runPhase == RunPhase.BOSS_CELEBRATION) {
                    val chestZ = if (runPhase == RunPhase.BOSS_CELEBRATION) 0.72f else (gateZ * 0.85f).coerceIn(0.18f, 0.75f)
                    val chestY = projectY(chestZ)
                    val chestScale = 0.58f + chestZ * 0.95f
                    drawGoldenTreasureChest(
                        center = Offset(centerXAt(chestZ), chestY - 28f * chestScale),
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
                    val gateH = (110f + projectDepth(gateZ) * 155f)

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
                            style = activeThemeSpec.gateStyle,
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

                // 2F. Draw 3D Ground Shadow, Nitro/Spark Speed Trail, Hoverboard & Shield/Magnet Aura under Character
                val playerX = laneCenterX(playerLaneX, 0.98f)
                drawRunnerCharacterGroundEffects3D(
                    character = character,
                    centerX = playerX,
                    footY = playerY,
                    scale = (w / 375f).coerceIn(1.0f, 1.38f),
                    runPhase = (runTimeSec * 2.85f) % 1f,
                    hasShield = shieldActive,
                    hasMagnet = magnetRemainingSec > 0f || hoverboardRemainingSec > 0f,
                    isHoverboardActive = hoverboardRemainingSec > 0f,
                    jumpArcNormalized = playerHeightNorm.coerceIn(0f, 1f),
                    isSliding = isSlidingNow,
                    combo = combo
                )
            }

            // 3. 3D Back-Facing Running Character Sprite (100% Locked to Physics X, Vanishing Point & Gravity Y!)
            val playerDepth = 0.98f.pow(1.52f)
            val livePlayerFootY = canvasHeightPx * 0.80f
            val liveHalfW = (canvasWidthPx * 0.22f) + playerDepth * (canvasWidthPx * 0.24f)
            val liveLaneW = (liveHalfW * 2f) / 3f
            val liveVanishingX = canvasWidthPx * 0.5f - (activeLaneOffset * canvasWidthPx * 0.055f)
            val liveCenterX = liveVanishingX + playerDepth * (canvasWidthPx * 0.5f - liveVanishingX)
            val livePlayerX = liveCenterX + activeLaneOffset * liveLaneW + shakeX

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                RunnerBackCharacter3DOverlay(
                    character = character,
                    centerX = livePlayerX,
                    footY = livePlayerFootY - liveJumpArcPx + shakeY,
                    runPhase = (runTimeSec * 2.85f) % 1f,
                    laneTilt = laneTiltDeg / 17f,
                    isHitFlashing = screenFlashColor == Color(0xFFEF4444) && screenFlashAlpha > 0.15f,
                    jumpArcNormalized = playerHeightNorm.coerceIn(0f, 1f),
                    verticalVelocity = playerVelY,
                    landingSquashNorm = landingSquashNorm,
                    isSliding = isSlidingNow,
                    isHoverboardActive = hoverboardRemainingSec > 0f,
                    isInvulnerableBlink = isInvulnerableBlink
                )
            }

            // 4. Foreground Confetti, Floating Score Popups & Impact Flash Canvas
            Canvas(modifier = Modifier.fillMaxSize()) {
                particles.forEach { p ->
                    if (p.isCoin) {
                        draw3DGoldCoin(
                            center = Offset(p.x, p.y),
                            radius = p.size * p.life.coerceAtLeast(0.4f),
                            phase = runTimeSec * 3f,
                            letterPaint = coinLetterPaint,
                            coinSprite = spriteAtlas.goldCoin
                        )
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
            // ULTRA-CLEAN ZERO-OBSTRUCTION TOP HUD
            // (NO giant box covering the horizon! Crisp 1-line pills only!)
            // ================================================================
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = { isPaused = !isPaused },
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.56f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("game_pause_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                    contentDescription = "إيقاف مؤقت",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        // Sound Mute/Unmute Toggle Button
                        Surface(
                            onClick = { isSoundMuted = !isSoundMuted },
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.56f),
                            border = BorderStroke(
                                1.dp,
                                if (isSoundMuted) Color(0xFFF87171) else Color(0xFF38BDF8)
                            ),
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("game_sound_toggle_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isSoundMuted) {
                                        Icons.AutoMirrored.Filled.VolumeOff
                                    } else {
                                        Icons.AutoMirrored.Filled.VolumeUp
                                    },
                                    contentDescription = if (isSoundMuted) "تشغيل الصوت" else "كتم الصوت",
                                    tint = if (isSoundMuted) Color(0xFFFCA5A5) else Color(0xFF7DD3FC),
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }

                    // 3 Red Hearts
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.54f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            for (i in 1..3) {
                                Icon(
                                    imageVector = if (i <= hearts) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = "قلب",
                                    tint = if (i <= hearts) Color(0xFFEF4444) else Color.White.copy(alpha = 0.35f),
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }

                    // Stage Badge (Shows active dynamic 3D world theme + endless badge)
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = palette.hudBadgeBg,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Text(
                            text = if (endlessActive) {
                                "♾️ ${activeThemeSpec.nameAr}"
                            } else {
                                "م${stageSpec.number} • ${stageSpec.nameAr}"
                            },
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }

                    // Live Gold Coins (persisted immediately to wallet!)
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xDD451A03),
                        border = BorderStroke(1.dp, Color(0xFFFACC15))
                    ) {
                        Text(
                            text = "${shopState.coins} 🪙 (+$trackCoinsEarned)",
                            color = Color(0xFFFEF08A),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                }

                // Compact Single-Line Metrics Strip (Combo + Distance + Non-Blocking Wave Pill!)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (combo >= 4) Color(0xFFD97706) else Color.Black.copy(alpha = 0.54f),
                            border = BorderStroke(1.dp, Color(0xFFFDE047))
                        ) {
                            Text(
                                text = "COMBO x$combo",
                                color = Color(0xFFFEF08A),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Black.copy(alpha = 0.54f),
                            border = BorderStroke(1.dp, zoneAtmosphere.trackAccent.copy(alpha = 0.72f))
                        ) {
                            Text(
                                text = "${distanceMeters.toInt()}م",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    // Compact Wave Progress Pill during Sprint (ZERO obstruction of the 3D track!)
                    if (runPhase == RunPhase.OBSTACLE_SPRINT) {
                        val clearedCount = wavesClearedInCycle.coerceIn(0, OBSTACLE_WAVES_PER_QUESTION)
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color(0xB80F172A),
                            border = BorderStroke(1.dp, zoneAtmosphere.trackAccent)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = "موجة $clearedCount/$OBSTACLE_WAVES_PER_QUESTION",
                                    color = Color(0xFFFEF08A),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    for (dot in 1..OBSTACLE_WAVES_PER_QUESTION) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (dot <= clearedCount) Color(0xFF4ADE80)
                                                    else Color.White.copy(alpha = 0.30f)
                                                )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Compact Toast Chip (only when active, never expands vertically)
                if (feedbackToast != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xE00F172A),
                        border = BorderStroke(1.dp, Color(0xFF38BDF8)),
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text(
                            text = feedbackToast.orEmpty(),
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                // Question Banner — Shown ONLY during Question Warning / Question Approach (NEVER blocks Obstacle Sprint!)
                when (runPhase) {
                    RunPhase.OBSTACLE_SPRINT -> Unit

                    RunPhase.QUESTION_WARNING -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xEB1E3A8A),
                            border = BorderStroke(2.dp, Color(0xFFFACC15)),
                            shadowElevation = 6.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = if (isBossGateActive) "👑 استعد لتحدي الزعيم الآن!" else "🎯 استعد لبوابة السؤال الآن...",
                                    color = Color(0xFFFACC15),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = activeGateQuestion.prompt,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 18.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    RunPhase.QUESTION_APPROACH, RunPhase.BOSS_CELEBRATION -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isBossGateActive) Color(0xEB291705) else Color(0xF5FFFFFF),
                            border = BorderStroke(
                                width = 2.dp,
                                color = if (isBossGateActive) Color(0xFFFACC15) else Color(0xFF38BDF8)
                            ),
                            shadowElevation = 6.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                if (isBossGateActive) {
                                    Text(
                                        text = "👑 تحدي الزعيم • افتح ${stageSpec.chestNameAr} (+${stageSpec.bossRewardCoins} عملة)",
                                        color = Color(0xFFFACC15),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                }
                                Text(
                                    text = activeGateQuestion.prompt,
                                    color = if (isBossGateActive) Color.White else Color(0xFF0F172A),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 19.sp,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // ================================================================
            // BOTTOM HUD (Auto-Fading Micro Hint + Quick Jump/Slide + Power-Ups + Stage Progress)
            // ================================================================
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Brief, non-blocking 1-line gesture hint ONLY in first 3.5 seconds of run, then vanishes completely!
                if (runTimeSec < 3.5f && runPhase == RunPhase.OBSTACLE_SPRINT) {
                    val hintAlpha = ((3.5f - runTimeSec) / 1.0f).coerceIn(0f, 0.90f)
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.50f * hintAlpha),
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .graphicsLayer { alpha = hintAlpha }
                    ) {
                        Text(
                            text = "اسحب للأعلى للقفز ⬆️ • للأسفل للانزلاق ⬇️ • يمين/يسار للمناورة",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }

                // Ergonomic Jump & Slide Quick Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = { triggerJump() },
                        shape = RoundedCornerShape(16.dp),
                        color = if (playerHeightNorm > 0.02f) Color(0xFF16A34A) else Color(0xCC0F172A),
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

                // 4 Power-Up Action Buttons (including Hoverboard / زلاجة 🛹)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    PowerUpHudButton(
                        title = "زلاجة 🛹",
                        icon = Icons.Default.AutoAwesome,
                        accent = Color(0xFF06B6D4),
                        badge = if (hoverboardRemainingSec > 0f) "${hoverboardRemainingSec.toInt()}ث" else "$hoverboardCharges",
                        active = hoverboardRemainingSec > 0f,
                        enabled = hoverboardCharges > 0 && hoverboardRemainingSec <= 0f,
                        onClick = { activateHoverboardNow() }
                    )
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
                                audioEngine.playPowerUp()
                                spawnShockwave(playerLaneX - 1f, Color(0xFFF59E0B))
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
                                audioEngine.playPowerUp()
                                spawnShockwave(playerLaneX - 1f, Color(0xFF38BDF8))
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
                                audioEngine.playPowerUp()
                                spawnShockwave(playerLaneX - 1f, Color(0xFF10B981))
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
                                text = if (endlessActive) {
                                    "الوضع اللانهائي ♾️ • العالم الحالي: ${activeThemeSpec.nameAr} • النقاط: $score"
                                } else {
                                    "المرحلة ${stageSpec.number}: ${stageSpec.nameAr}"
                                },
                                fontSize = 13.sp,
                                color = Color(0xFF64748B),
                                textAlign = TextAlign.Center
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
                            if (endlessActive && (correctAnswers > 0 || trackCoinsEarned > 0)) {
                                Button(
                                    onClick = {
                                        isPaused = false
                                        concludeRun(victory = true)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.EmojiEvents, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("إنهاء الجولة وحفظ النقاط والجوائز 🏆", fontWeight = FontWeight.Bold)
                                }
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
