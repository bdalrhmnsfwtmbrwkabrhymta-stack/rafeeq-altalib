package com.app.games

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

enum class RunPhase {
    OBSTACLE_SPRINT,
    QUESTION_WARNING,
    QUESTION_APPROACH,
    BOSS_CELEBRATION
}

enum class ObstacleType {
    TIRE_STACK,     // Low-medium rubber tire stack -> Jump over OR change lane
    LOW_BARRICADE,  // Striped Subway road barrier -> Jump over OR change lane
    OVERHEAD_BEAM,  // High gantry/laser barrier -> Slide/Roll under OR change lane
    TALL_BLOCKER    // Tall 3D Subway Metro train car -> Must switch lane left/right
}

data class TrackObstacleEntity(
    val id: Long,
    val waveId: Int,
    var lane: Int, // 0 = Left, 1 = Center, 2 = Right
    val type: ObstacleType,
    var z: Float,  // 0.0 (horizon) -> 1.0 (player)
    var resolved: Boolean = false,
    var wasDodgedCleanly: Boolean = false,
    var nearMissAwarded: Boolean = false
)

data class TrackCoinEntity(
    val id: Long,
    var lane: Int,
    var z: Float,
    val elevationOffset: Float = 0f, // > 0f for jumping coin arcs over tires/hurdles
    var collected: Boolean = false
)

data class CelebrationParticle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val color: Color,
    val size: Float,
    val isCoin: Boolean,
    var life: Float = 1f
)

data class FloatingScorePopup(
    val id: Long,
    val text: String,
    val color: Color,
    var x: Float,
    var y: Float,
    var life: Float = 1f
)

enum class ObstacleHitOutcome {
    NO_CONTACT,
    CLEARED_BY_JUMP,
    CLEARED_BY_SLIDE,
    HIT_OBSTACLE
}

/**
 * Pure, deterministic collision and answer-evaluation engine (100% unit-testable).
 */
object RunnerCollisionEvaluator {

    /**
     * Evaluates collision between the runner and an approaching obstacle when obstacle.z enters the player zone.
     * - TIRE_STACK / LOW_BARRICADE: cleared if jumping (jumpArcNormalized >= 0.22f)
     * - OVERHEAD_BEAM: cleared if sliding (isSliding == true)
     * - TALL_BLOCKER: always hits if in the same lane (must change lane)
     */
    fun evaluateObstacle(
        playerLane: Int,
        obstacleLane: Int,
        obstacleType: ObstacleType,
        jumpArcNormalized: Float,
        isSliding: Boolean
    ): ObstacleHitOutcome {
        if (playerLane != obstacleLane) return ObstacleHitOutcome.NO_CONTACT
        return when (obstacleType) {
            ObstacleType.TIRE_STACK, ObstacleType.LOW_BARRICADE -> {
                if (jumpArcNormalized >= 0.22f) ObstacleHitOutcome.CLEARED_BY_JUMP
                else ObstacleHitOutcome.HIT_OBSTACLE
            }
            ObstacleType.OVERHEAD_BEAM -> {
                if (isSliding) ObstacleHitOutcome.CLEARED_BY_SLIDE
                else ObstacleHitOutcome.HIT_OBSTACLE
            }
            ObstacleType.TALL_BLOCKER -> ObstacleHitOutcome.HIT_OBSTACLE
        }
    }

    /**
     * Evaluates collision using continuous horizontal lane coordinate `playerLaneX` (0f..2f)
     * for ultra-responsive, fair Subway Surfers hitbox feel!
     */
    fun evaluateObstacleContinuous(
        playerLaneX: Float,
        obstacleLane: Int,
        obstacleType: ObstacleType,
        jumpHeightNorm: Float,
        isSliding: Boolean
    ): ObstacleHitOutcome {
        // Forgiving 0.42-lane overlap radius so mid-switch dodges feel crisp & fair
        if (abs(playerLaneX - obstacleLane.toFloat()) > 0.42f) {
            return ObstacleHitOutcome.NO_CONTACT
        }
        return when (obstacleType) {
            ObstacleType.TIRE_STACK, ObstacleType.LOW_BARRICADE -> {
                if (jumpHeightNorm >= 0.20f) ObstacleHitOutcome.CLEARED_BY_JUMP
                else ObstacleHitOutcome.HIT_OBSTACLE
            }
            ObstacleType.OVERHEAD_BEAM -> {
                if (isSliding) ObstacleHitOutcome.CLEARED_BY_SLIDE
                else ObstacleHitOutcome.HIT_OBSTACLE
            }
            ObstacleType.TALL_BLOCKER -> ObstacleHitOutcome.HIT_OBSTACLE
        }
    }

    /**
     * Evaluates whether the player's physical lane (0 = Left, 1 = Center, 2 = Right) matches the
     * locked Question Gate's exact correctIndex.
     */
    fun isAnswerGateCorrect(playerLane: Int, lockedQuestion: GameQuestion): Boolean {
        val safeCorrect = lockedQuestion.correctIndex.coerceIn(0, (lockedQuestion.options.size - 1).coerceAtLeast(0))
        return playerLane == safeCorrect
    }
}

/**
 * Generates fair, thrilling Subway Surfers-style obstacle waves + guiding coin arcs.
 * Mathematically guarantees EVERY wave has at least one cleanly passable lane or jump/slide solution.
 */
object ObstacleWaveGenerator {

    data class GeneratedWave(
        val obstacles: List<TrackObstacleEntity>,
        val coins: List<TrackCoinEntity>
    )

    fun generateWave(
        waveId: Int,
        stageNumber: Int,
        nextObstacleIdStart: Long,
        nextCoinIdStart: Long,
        random: Random = Random.Default
    ): GeneratedWave {
        var obsId = nextObstacleIdStart
        var coinId = nextCoinIdStart
        val obstacles = mutableListOf<TrackObstacleEntity>()
        val coins = mutableListOf<TrackCoinEntity>()

        val safeLane = random.nextInt(0, 3)
        val otherLanes = listOf(0, 1, 2).filter { it != safeLane }.shuffled(random)
        val patternRoll = (waveId + stageNumber + random.nextInt(4)) % 4

        when (patternRoll) {
            0 -> {
                val jumpLane = otherLanes[0]
                val tallLane = otherLanes[1]
                obstacles += TrackObstacleEntity(
                    id = obsId++,
                    waveId = waveId,
                    lane = jumpLane,
                    type = ObstacleType.TIRE_STACK,
                    z = 0.03f
                )
                if (stageNumber >= 2 || waveId >= 2) {
                    obstacles += TrackObstacleEntity(
                        id = obsId++,
                        waveId = waveId,
                        lane = tallLane,
                        type = ObstacleType.TALL_BLOCKER,
                        z = 0.03f
                    )
                }
                for (c in 0..4) {
                    val arcZ = (0.01f + c * 0.042f).coerceAtLeast(0.01f)
                    val elev = sin((c / 4f) * PI.toFloat()) * 84f
                    coins += TrackCoinEntity(
                        id = coinId++,
                        lane = jumpLane,
                        z = arcZ,
                        elevationOffset = elev
                    )
                }
            }
            1 -> {
                obstacles += TrackObstacleEntity(
                    id = obsId++,
                    waveId = waveId,
                    lane = otherLanes[0],
                    type = ObstacleType.LOW_BARRICADE,
                    z = 0.03f
                )
                obstacles += TrackObstacleEntity(
                    id = obsId++,
                    waveId = waveId,
                    lane = otherLanes[1],
                    type = ObstacleType.TIRE_STACK,
                    z = 0.03f
                )
                for (c in 0..4) {
                    coins += TrackCoinEntity(
                        id = coinId++,
                        lane = safeLane,
                        z = 0.02f + c * 0.048f,
                        elevationOffset = 0f
                    )
                }
            }
            2 -> {
                val slideLane = otherLanes[0]
                obstacles += TrackObstacleEntity(
                    id = obsId++,
                    waveId = waveId,
                    lane = slideLane,
                    type = ObstacleType.OVERHEAD_BEAM,
                    z = 0.03f
                )
                obstacles += TrackObstacleEntity(
                    id = obsId++,
                    waveId = waveId,
                    lane = otherLanes[1],
                    type = ObstacleType.TALL_BLOCKER,
                    z = 0.03f
                )
                for (c in 0..3) {
                    coins += TrackCoinEntity(
                        id = coinId++,
                        lane = slideLane,
                        z = 0.02f + c * 0.050f,
                        elevationOffset = 0f
                    )
                }
            }
            else -> {
                obstacles += TrackObstacleEntity(
                    id = obsId++,
                    waveId = waveId,
                    lane = otherLanes[0],
                    type = ObstacleType.TALL_BLOCKER,
                    z = 0.03f
                )
                obstacles += TrackObstacleEntity(
                    id = obsId++,
                    waveId = waveId,
                    lane = otherLanes[1],
                    type = ObstacleType.LOW_BARRICADE,
                    z = 0.03f
                )
                for (c in 0..4) {
                    coins += TrackCoinEntity(
                        id = coinId++,
                        lane = safeLane,
                        z = 0.02f + c * 0.048f,
                        elevationOffset = 0f
                    )
                }
            }
        }

        return GeneratedWave(obstacles = obstacles, coins = coins)
    }
}

/**
 * Renders AAA 3D-extruded Subway Surfers obstacles with true 1-point perspective depth walls,
 * volumetric headlights, neon floor hazard glow, animated laser beams, and crisp action indicators.
 */
fun DrawScope.drawTrackObstacle3D(
    obstacle: TrackObstacleEntity,
    cx: Float,
    groundY: Float,
    laneWidth: Float,
    z: Float,
    timeSec: Float,
    palette: StageVisualPalette,
    spriteAtlas: RunnerSpriteAtlas = RunnerSpriteAtlas()
) {
    val depthScale = (0.24f + z.pow(1.25f) * 1.12f).coerceIn(0.22f, 1.52f)
    val fade = ((z - 0.03f) / 0.14f).coerceIn(0f, 1f)
    val obsW = laneWidth * 0.90f
    // Perspective extrusion direction toward screen center (creates real 3D side faces for fallback)
    val centerDelta = (size.width * 0.5f - cx) / (size.width * 0.5f)
    val extrudeX = centerDelta * (36f * depthScale)
    val extrudeY = -28f * depthScale

    // Ambient occlusion ground contact shadow + subtle hazard floor reflection
    val hazardColor = when (obstacle.type) {
        ObstacleType.TALL_BLOCKER -> Color(0xFFEF4444)
        ObstacleType.OVERHEAD_BEAM -> Color(0xFF38BDF8)
        else -> Color(0xFFFACC15)
    }
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(hazardColor.copy(alpha = 0.26f * fade), Color.Transparent),
            center = Offset(cx, groundY + 4f * depthScale),
            radius = obsW * 0.72f
        ),
        topLeft = Offset(cx - obsW * 0.68f, groundY - 12f * depthScale),
        size = Size(obsW * 1.36f, 34f * depthScale)
    )
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(
                Color.Black.copy(alpha = (0.64f * fade).coerceIn(0.12f, 0.68f)),
                Color.Black.copy(alpha = (0.28f * fade).coerceIn(0.05f, 0.34f)),
                Color.Transparent
            ),
            center = Offset(cx, groundY + 2f * depthScale),
            radius = obsW * 0.62f
        ),
        topLeft = Offset(cx - obsW * 0.62f, groundY - 11f * depthScale),
        size = Size(obsW * 1.24f, 28f * depthScale)
    )

    // =========================================================================
    // PHOTOREALISTIC 3D SPRITE RENDERING (UNREAL ENGINE 5 / PIXAR ASSETS!)
    // =========================================================================
    when (obstacle.type) {
        ObstacleType.TALL_BLOCKER -> {
            val sprite = spriteAtlas.subwayTrain
            if (sprite != null) {
                val drawW = (laneWidth * 1.06f).roundToInt().coerceAtLeast(12)
                val aspect = sprite.height.toFloat() / sprite.width.toFloat().coerceAtLeast(1f)
                val drawH = (drawW * aspect).roundToInt().coerceAtLeast(16)
                val topY = groundY - drawH + (8f * depthScale)

                // Volumetric twin headlight floor cones shining onto the subway rails ahead!
                for (side in listOf(-0.27f, 0.27f)) {
                    val hx = cx + drawW * side
                    val hy = topY + drawH * 0.73f
                    val beamPath = Path().apply {
                        moveTo(hx - 7f * depthScale, hy)
                        lineTo(hx + 7f * depthScale, hy)
                        lineTo(hx + 34f * depthScale, groundY + 48f * depthScale)
                        lineTo(hx - 34f * depthScale, groundY + 48f * depthScale)
                        close()
                    }
                    drawPath(
                        path = beamPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(Color(0x99FEF08A).copy(alpha = 0.65f * fade), Color.Transparent),
                            startY = hy,
                            endY = groundY + 48f * depthScale
                        )
                    )
                }

                // Draw the photorealistic 3D Subway Metro Train car
                drawImage(
                    image = sprite,
                    dstOffset = IntOffset((cx - drawW * 0.5f).roundToInt(), topY.roundToInt()),
                    dstSize = IntSize(drawW, drawH),
                    alpha = fade,
                    filterQuality = FilterQuality.Medium
                )

                // Live volumetric bloom over the twin LED headlights
                for (side in listOf(-0.27f, 0.27f)) {
                    val hx = cx + drawW * side
                    val hy = topY + drawH * 0.72f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xCCFFFFFF).copy(alpha = fade), Color(0x55FEF08A).copy(alpha = fade), Color.Transparent),
                            center = Offset(hx, hy),
                            radius = 24f * depthScale
                        ),
                        radius = 24f * depthScale,
                        center = Offset(hx, hy)
                    )
                }
                return
            }
        }

        ObstacleType.LOW_BARRICADE -> {
            val sprite = spriteAtlas.barricade
            if (sprite != null) {
                val drawW = (laneWidth * 1.02f).roundToInt().coerceAtLeast(12)
                val aspect = sprite.height.toFloat() / sprite.width.toFloat().coerceAtLeast(1f)
                val drawH = (drawW * aspect).roundToInt().coerceAtLeast(12)
                val topY = groundY - drawH + (5f * depthScale)

                drawImage(
                    image = sprite,
                    dstOffset = IntOffset((cx - drawW * 0.5f).roundToInt(), topY.roundToInt()),
                    dstSize = IntSize(drawW, drawH),
                    alpha = fade,
                    filterQuality = FilterQuality.Medium
                )

                // Live flashing amber strobe flare halos right on top of the two glass warning lamps!
                val blink = 0.55f + 0.45f * sin(timeSec * 14f)
                for (side in listOf(-0.34f, 0.34f)) {
                    val bx = cx + drawW * side
                    val by = topY + drawH * 0.14f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xEEFEF08A).copy(alpha = blink * fade), Color(0x66F97316).copy(alpha = blink * fade), Color.Transparent),
                            center = Offset(bx, by),
                            radius = 22f * depthScale
                        ),
                        radius = 22f * depthScale,
                        center = Offset(bx, by)
                    )
                }

                // Crisp upward jump chevron hint
                if (z in 0.20f..0.84f) {
                    val pulse = 0.60f + 0.40f * sin(timeSec * 10f)
                    val arrowY = topY - 12f * depthScale - sin(timeSec * 8f) * 5f * depthScale
                    val chevron = Path().apply {
                        moveTo(cx - 14f * depthScale, arrowY + 7f * depthScale)
                        lineTo(cx, arrowY - 6f * depthScale)
                        lineTo(cx + 14f * depthScale, arrowY + 7f * depthScale)
                    }
                    drawPath(
                        path = chevron,
                        color = Color(0xFFFEF08A).copy(alpha = pulse),
                        style = Stroke(width = 3.6f * depthScale, cap = StrokeCap.Round)
                    )
                }
                return
            }
        }

        ObstacleType.TIRE_STACK -> {
            val sprite = spriteAtlas.tireStack
            if (sprite != null) {
                val drawW = (laneWidth * 0.94f).roundToInt().coerceAtLeast(12)
                val aspect = sprite.height.toFloat() / sprite.width.toFloat().coerceAtLeast(1f)
                val drawH = (drawW * aspect).roundToInt().coerceAtLeast(12)
                val topY = groundY - drawH + (7f * depthScale)

                drawImage(
                    image = sprite,
                    dstOffset = IntOffset((cx - drawW * 0.5f).roundToInt(), topY.roundToInt()),
                    dstSize = IntSize(drawW, drawH),
                    alpha = fade,
                    filterQuality = FilterQuality.Medium
                )

                // Animated golden jump chevron above racing tires
                if (z in 0.18f..0.85f) {
                    val pulse = 0.62f + 0.38f * sin(timeSec * 11f)
                    val arrowY = topY - 10f * depthScale - sin(timeSec * 9f) * 6f * depthScale
                    for (k in 0..1) {
                        val yOff = k * 10f * depthScale
                        val chevron = Path().apply {
                            moveTo(cx - 15f * depthScale, arrowY + yOff + 7f * depthScale)
                            lineTo(cx, arrowY + yOff - 6f * depthScale)
                            lineTo(cx + 15f * depthScale, arrowY + yOff + 7f * depthScale)
                        }
                        drawPath(
                            path = chevron,
                            color = Color(0xFFFEF08A).copy(alpha = pulse * (1f - k * 0.35f)),
                            style = Stroke(width = 3.8f * depthScale, cap = StrokeCap.Round)
                        )
                    }
                }
                return
            }
        }

        ObstacleType.OVERHEAD_BEAM -> {
            val sprite = spriteAtlas.laserGantry
            if (sprite != null) {
                val drawW = (laneWidth * 1.12f).roundToInt().coerceAtLeast(14)
                val aspect = sprite.height.toFloat() / sprite.width.toFloat().coerceAtLeast(1f)
                val drawH = (drawW * aspect).roundToInt().coerceAtLeast(18)
                val topY = groundY - drawH + (6f * depthScale)

                drawImage(
                    image = sprite,
                    dstOffset = IntOffset((cx - drawW * 0.5f).roundToInt(), topY.roundToInt()),
                    dstSize = IntSize(drawW, drawH),
                    alpha = fade,
                    filterQuality = FilterQuality.Medium
                )

                // Live pulsing horizontal crimson laser barrier across upper clearance of steel arch!
                val laserY = topY + drawH * 0.36f
                val laserGlow = 0.72f + 0.28f * sin(timeSec * 18f)
                drawLine(
                    color = Color(0xFFEF4444).copy(alpha = 0.45f * laserGlow * fade),
                    start = Offset(cx - drawW * 0.34f, laserY),
                    end = Offset(cx + drawW * 0.34f, laserY),
                    strokeWidth = 12f * depthScale
                )
                drawLine(
                    color = Color(0xFFFEE2E2).copy(alpha = fade),
                    start = Offset(cx - drawW * 0.34f, laserY),
                    end = Offset(cx + drawW * 0.34f, laserY),
                    strokeWidth = 3.2f * depthScale
                )

                // Pulsing cyan downward slide chevrons in the clear archway underneath!
                if (z in 0.18f..0.85f) {
                    val pulse = 0.65f + 0.35f * sin(timeSec * 11f)
                    val arrowY = groundY - drawH * 0.28f + sin(timeSec * 9f) * 5f * depthScale
                    for (k in 0..1) {
                        val yOff = k * 10f * depthScale
                        val downChevron = Path().apply {
                            moveTo(cx - 16f * depthScale, arrowY + yOff - 6f * depthScale)
                            lineTo(cx, arrowY + yOff + 8f * depthScale)
                            lineTo(cx + 16f * depthScale, arrowY + yOff - 6f * depthScale)
                        }
                        drawPath(
                            path = downChevron,
                            color = Color(0xFF38BDF8).copy(alpha = pulse * (1f - k * 0.32f)),
                            style = Stroke(width = 4f * depthScale, cap = StrokeCap.Round)
                        )
                    }
                }
                return
            }
        }
    }

    when (obstacle.type) {
        ObstacleType.TIRE_STACK -> {
            // 3D Deep-Tread Stacked Racing Tires with Glossy Sidewalls & Animated Jump Chevron
            val tireW = obsW * 0.94f
            val tireH = 38f * depthScale
            for (tier in 0 until 2) {
                val ty = groundY - tier * (tireH * 0.72f) - tireH * 0.48f
                // 3D cylindrical bottom depth rim
                drawOval(
                    color = Color(0xFF020617).copy(alpha = fade),
                    topLeft = Offset(cx - tireW * 0.51f, ty - tireH * 0.34f),
                    size = Size(tireW * 1.02f, tireH * 1.05f)
                )
                // Main sculpted rubber body
                drawOval(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFF475569).copy(alpha = fade), Color(0xFF1E293B).copy(alpha = fade), Color(0xFF020617).copy(alpha = fade))
                    ),
                    topLeft = Offset(cx - tireW * 0.5f, ty - tireH * 0.48f),
                    size = Size(tireW, tireH)
                )
                // High-contrast racing ring (bright yellow & glowing orange-red)
                val stripeColor = if (tier == 0) Color(0xFFFACC15).copy(alpha = fade) else Color(0xFFFB7185).copy(alpha = fade)
                drawOval(
                    color = stripeColor,
                    topLeft = Offset(cx - tireW * 0.36f, ty - tireH * 0.32f),
                    size = Size(tireW * 0.72f, tireH * 0.60f),
                    style = Stroke(width = 5f * depthScale)
                )
                // Inner metallic alloy hub
                drawOval(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF94A3B8).copy(alpha = fade), Color(0xFF1E293B).copy(alpha = fade)),
                        center = Offset(cx, ty),
                        radius = tireW * 0.22f
                    ),
                    topLeft = Offset(cx - tireW * 0.22f, ty - tireH * 0.18f),
                    size = Size(tireW * 0.44f, tireH * 0.36f)
                )
            }
            if (z in 0.18f..0.85f) {
                val pulse = 0.60f + 0.40f * sin(timeSec * 11f)
                val arrowY = groundY - tireH * 2.05f - sin(timeSec * 9f) * 6f * depthScale
                for (k in 0..1) {
                    val yOff = k * 11f * depthScale
                    val chevron = Path().apply {
                        moveTo(cx - 16f * depthScale, arrowY + yOff + 8f * depthScale)
                        lineTo(cx, arrowY + yOff - 7f * depthScale)
                        lineTo(cx + 16f * depthScale, arrowY + yOff + 8f * depthScale)
                    }
                    drawPath(
                        path = chevron,
                        color = Color(0xFFFEF08A).copy(alpha = pulse * (1f - k * 0.35f)),
                        style = Stroke(width = 4f * depthScale, cap = StrokeCap.Round)
                    )
                }
            }
        }

        ObstacleType.LOW_BARRICADE -> {
            // 3D Extruded Subway Hazard Barrier with Steel A-Frame Supports & Strobe Beacons!
            val barH = 62f * depthScale
            val legW = 10f * depthScale
            val boardH = 32f * depthScale
            val boardTop = groundY - barH + 4f * depthScale

            // 3D back-depth steel frame
            drawRoundRect(
                color = Color(0xFF1E293B).copy(alpha = fade),
                topLeft = Offset(cx - obsW * 0.48f + extrudeX * 0.22f, boardTop - 5f * depthScale),
                size = Size(obsW * 0.96f, boardH),
                cornerRadius = CornerRadius(7f * depthScale, 7f * depthScale)
            )
            // Twin steel legs with metallic gradient
            for (side in listOf(-0.42f, 0.42f)) {
                val lx = cx + obsW * side - (if (side > 0) legW else 0f)
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(Color(0xFF64748B).copy(alpha = fade), Color(0xFF334155).copy(alpha = fade))),
                    topLeft = Offset(lx, groundY - barH),
                    size = Size(legW, barH),
                    cornerRadius = CornerRadius(3f * depthScale, 3f * depthScale)
                )
            }
            // Front red & white diagonal reflective hazard board
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(Color(0xFFEF4444).copy(alpha = fade), Color(0xFFB91C1C).copy(alpha = fade))),
                topLeft = Offset(cx - obsW * 0.5f, boardTop),
                size = Size(obsW, boardH),
                cornerRadius = CornerRadius(7f * depthScale, 7f * depthScale)
            )
            val stripeCount = 4
            val step = obsW / stripeCount
            for (s in 0 until stripeCount) {
                val sx = cx - obsW * 0.48f + s * step + step * 0.16f
                val stripePath = Path().apply {
                    moveTo(sx, boardTop + boardH)
                    lineTo(sx + step * 0.36f, boardTop + boardH)
                    lineTo(sx + step * 0.56f, boardTop)
                    lineTo(sx + step * 0.20f, boardTop)
                    close()
                }
                drawPath(stripePath, Color.White.copy(alpha = 0.96f * fade))
            }
            // Top metallic bevel sheen
            drawLine(
                color = Color.White.copy(alpha = 0.65f * fade),
                start = Offset(cx - obsW * 0.46f, boardTop + 2f * depthScale),
                end = Offset(cx + obsW * 0.46f, boardTop + 2f * depthScale),
                strokeWidth = 2.5f * depthScale
            )
            drawRoundRect(
                color = Color(0xFF450A0A).copy(alpha = fade),
                topLeft = Offset(cx - obsW * 0.5f, boardTop),
                size = Size(obsW, boardH),
                cornerRadius = CornerRadius(7f * depthScale, 7f * depthScale),
                style = Stroke(width = 2.6f * depthScale)
            )
            // Flashing dual amber strobe beacons
            val blink = sin(timeSec * 14f) > 0f
            val beaconColor = if (blink) Color(0xFFFEF08A) else Color(0xFFF97316)
            for (side in listOf(-0.38f, 0.38f)) {
                val bx = cx + obsW * side
                val by = boardTop - 6f * depthScale
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(beaconColor.copy(alpha = if (blink) 0.75f * fade else 0.30f * fade), Color.Transparent),
                        center = Offset(bx, by),
                        radius = 18f * depthScale
                    ),
                    radius = 18f * depthScale,
                    center = Offset(bx, by)
                )
                drawCircle(beaconColor.copy(alpha = fade), radius = 5.5f * depthScale, center = Offset(bx, by))
            }
        }

        ObstacleType.OVERHEAD_BEAM -> {
            // 3D Steel Laser Gantry Bridge with Animated Red Laser Edge & Neon-Cyan Slide Tunnel!
            val totalH = 142f * depthScale
            val clearanceH = 60f * depthScale
            val pillarW = 12f * depthScale

            // 3D depth rear pillars
            for (side in listOf(-0.48f, 0.48f)) {
                val px = cx + obsW * side - (if (side > 0) pillarW else 0f)
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(Color(0xFF475569).copy(alpha = fade), Color(0xFF1E293B).copy(alpha = fade))),
                    topLeft = Offset(px, groundY - totalH),
                    size = Size(pillarW, totalH),
                    cornerRadius = CornerRadius(4f * depthScale, 4f * depthScale)
                )
            }
            // Overhead 3D roof cap
            val beamH = totalH - clearanceH
            val beamTop = groundY - totalH
            val topBevel = Path().apply {
                moveTo(cx - obsW * 0.48f + extrudeX * 0.25f, beamTop - 10f * depthScale)
                lineTo(cx + obsW * 0.48f + extrudeX * 0.25f, beamTop - 10f * depthScale)
                lineTo(cx + obsW * 0.54f, beamTop + 2f * depthScale)
                lineTo(cx - obsW * 0.54f, beamTop + 2f * depthScale)
                close()
            }
            drawPath(topBevel, Color(0xFF92400E).copy(alpha = fade))

            // Main front overhead gantry hazard fascia
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(Color(0xFFFBBF24).copy(alpha = fade), Color(0xFFD97706).copy(alpha = fade))),
                topLeft = Offset(cx - obsW * 0.54f, beamTop),
                size = Size(obsW * 1.08f, beamH),
                cornerRadius = CornerRadius(9f * depthScale, 9f * depthScale)
            )
            for (s in 0..3) {
                val sx = cx - obsW * 0.46f + s * (obsW * 0.24f)
                val stripe = Path().apply {
                    moveTo(sx, beamTop + beamH)
                    lineTo(sx + obsW * 0.09f, beamTop + beamH)
                    lineTo(sx + obsW * 0.16f, beamTop)
                    lineTo(sx + obsW * 0.07f, beamTop)
                    close()
                }
                drawPath(stripe, Color(0xFF0F172A).copy(alpha = fade))
            }
            // Glowing pulsing red laser beam marking the clearance line
            val laserGlow = 0.72f + 0.28f * sin(timeSec * 18f)
            drawLine(
                color = Color(0xFFEF4444).copy(alpha = 0.35f * laserGlow * fade),
                start = Offset(cx - obsW * 0.48f, groundY - clearanceH),
                end = Offset(cx + obsW * 0.48f, groundY - clearanceH),
                strokeWidth = 11f * depthScale
            )
            drawLine(
                color = Color(0xFFFCA5A5).copy(alpha = fade),
                start = Offset(cx - obsW * 0.48f, groundY - clearanceH),
                end = Offset(cx + obsW * 0.48f, groundY - clearanceH),
                strokeWidth = 3.2f * depthScale
            )
            // Bright cyan animated double downward chevron inviting a smooth Subway slide!
            if (z in 0.18f..0.85f) {
                val pulse = 0.62f + 0.38f * sin(timeSec * 11f)
                val arrowY = groundY - clearanceH * 0.52f + sin(timeSec * 9f) * 5f * depthScale
                for (k in 0..1) {
                    val yOff = k * 10f * depthScale
                    val downChevron = Path().apply {
                        moveTo(cx - 16f * depthScale, arrowY + yOff - 6f * depthScale)
                        lineTo(cx, arrowY + yOff + 8f * depthScale)
                        lineTo(cx + 16f * depthScale, arrowY + yOff - 6f * depthScale)
                    }
                    drawPath(
                        path = downChevron,
                        color = Color(0xFF38BDF8).copy(alpha = pulse * (1f - k * 0.32f)),
                        style = Stroke(width = 4f * depthScale, cap = StrokeCap.Round)
                    )
                }
            }
        }

        ObstacleType.TALL_BLOCKER -> {
            // TRUE 3D EXTRUDED SUBWAY EXPRESS METRO TRAIN CAR (With 1-Point Perspective Side Wall, Roof AC, Headlight Floor Cones!)
            val carH = 164f * depthScale
            val carW = obsW * 0.98f
            val topY = groundY - carH
            val leftX = cx - carW * 0.5f
            val rightX = cx + carW * 0.5f

            // Volumetric twin headlight beams projecting onto the track ahead of the train!
            for (side in listOf(-0.28f, 0.28f)) {
                val hx = cx + carW * side
                val hy = topY + carH * 0.80f
                val beamPath = Path().apply {
                    moveTo(hx - 6f * depthScale, hy)
                    lineTo(hx + 6f * depthScale, hy)
                    lineTo(hx + 28f * depthScale, groundY + 34f * depthScale)
                    lineTo(hx - 28f * depthScale, groundY + 34f * depthScale)
                    close()
                }
                drawPath(
                    path = beamPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0x77FEF08A).copy(alpha = 0.52f * fade), Color.Transparent),
                        startY = hy,
                        endY = groundY + 34f * depthScale
                    )
                )
            }

            // 3D Extruded Perspective Side Wall (visible on inner side of left/right lanes!)
            if (abs(extrudeX) > 3f) {
                val wallAnchorX = if (extrudeX > 0f) rightX else leftX
                val backX = wallAnchorX + extrudeX * 1.15f
                val backTopY = topY + extrudeY * 1.15f
                val backBotY = groundY + extrudeY * 0.65f
                val sideWallPath = Path().apply {
                    moveTo(wallAnchorX, topY + 8f * depthScale)
                    lineTo(backX, backTopY + 8f * depthScale)
                    lineTo(backX, backBotY)
                    lineTo(wallAnchorX, groundY)
                    close()
                }
                drawPath(
                    path = sideWallPath,
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color(0xFF0F172A).copy(alpha = fade), Color(0xFF1E293B).copy(alpha = fade))
                    )
                )
                // Illuminated passenger windows along the 3D train side wall!
                val winTop = topY + carH * 0.22f
                val winBot = topY + carH * 0.48f
                val sideWin = Path().apply {
                    moveTo(wallAnchorX + extrudeX * 0.14f, winTop + extrudeY * 0.14f)
                    lineTo(wallAnchorX + extrudeX * 0.90f, winTop + extrudeY * 0.90f)
                    lineTo(wallAnchorX + extrudeX * 0.90f, winBot + extrudeY * 0.80f)
                    lineTo(wallAnchorX + extrudeX * 0.14f, winBot + extrudeY * 0.12f)
                    close()
                }
                drawPath(sideWin, Color(0xFF38BDF8).copy(alpha = 0.55f * fade))
            }

            // 3D Perspective Train Roof + Metallic AC Unit
            val roofPath = Path().apply {
                moveTo(leftX + 6f * depthScale + extrudeX * 0.85f, topY + extrudeY * 0.85f)
                lineTo(rightX - 6f * depthScale + extrudeX * 0.85f, topY + extrudeY * 0.85f)
                lineTo(rightX, topY + 6f * depthScale)
                lineTo(leftX, topY + 6f * depthScale)
                close()
            }
            drawPath(
                path = roofPath,
                brush = Brush.verticalGradient(listOf(Color(0xFF94A3B8).copy(alpha = fade), Color(0xFF475569).copy(alpha = fade)))
            )

            // Main Front Metro Car Facade (Stage-harmonized sleek express body)
            val primaryBodyTop = if (palette.isDarkEnvironment) Color(0xFF1D4ED8) else Color(0xFF1E293B)
            val primaryBodyBot = if (palette.isDarkEnvironment) Color(0xFF0F172A) else Color(0xFF020617)
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(primaryBodyTop.copy(alpha = fade), primaryBodyBot.copy(alpha = fade))),
                topLeft = Offset(leftX, topY),
                size = Size(carW, carH),
                cornerRadius = CornerRadius(15f * depthScale, 15f * depthScale)
            )
            // Glowing Neon Trim Border
            drawRoundRect(
                color = palette.laneLineColor.copy(alpha = fade),
                topLeft = Offset(leftX, topY),
                size = Size(carW, carH),
                cornerRadius = CornerRadius(15f * depthScale, 15f * depthScale),
                style = Stroke(width = 3.2f * depthScale)
            )

            // Top LED Route Sign Bar
            drawRoundRect(
                color = Color(0xFF020617).copy(alpha = fade),
                topLeft = Offset(cx - carW * 0.34f, topY + 6f * depthScale),
                size = Size(carW * 0.68f, 11f * depthScale),
                cornerRadius = CornerRadius(4f * depthScale, 4f * depthScale)
            )
            drawRoundRect(
                color = Color(0xFFEF4444).copy(alpha = (0.7f + 0.3f * sin(timeSec * 12f)) * fade),
                topLeft = Offset(cx - carW * 0.26f, topY + 9f * depthScale),
                size = Size(carW * 0.52f, 5f * depthScale),
                cornerRadius = CornerRadius(2.5f * depthScale, 2.5f * depthScale)
            )

            // Panoramic Curved Train Windshield with Specular Reflection
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF38BDF8).copy(alpha = 0.85f * fade), Color(0xFF0C4A6E).copy(alpha = fade), Color(0xFF020617).copy(alpha = fade)),
                    start = Offset(cx - carW * 0.4f, topY + 20f * depthScale),
                    end = Offset(cx + carW * 0.4f, topY + carH * 0.50f)
                ),
                topLeft = Offset(cx - carW * 0.41f, topY + 21f * depthScale),
                size = Size(carW * 0.82f, carH * 0.33f),
                cornerRadius = CornerRadius(10f * depthScale, 10f * depthScale)
            )
            drawLine(
                color = Color.White.copy(alpha = 0.55f * fade),
                start = Offset(cx - carW * 0.32f, topY + 26f * depthScale),
                end = Offset(cx - carW * 0.14f, topY + carH * 0.48f),
                strokeWidth = 6f * depthScale,
                cap = StrokeCap.Round
            )

            // Bold Yellow/Black Hazard Express Bumper
            drawRoundRect(
                brush = Brush.horizontalGradient(listOf(Color(0xFFF59E0B).copy(alpha = fade), Color(0xFFFDE047).copy(alpha = fade), Color(0xFFF59E0B).copy(alpha = fade))),
                topLeft = Offset(cx - carW * 0.46f, topY + carH * 0.62f),
                size = Size(carW * 0.92f, 15f * depthScale),
                cornerRadius = CornerRadius(4f * depthScale, 4f * depthScale)
            )

            // Twin Blazing Volumetric Headlights
            for (side in listOf(-0.28f, 0.28f)) {
                val hx = cx + carW * side
                val hy = topY + carH * 0.81f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFFFFBEB).copy(alpha = fade), Color(0x88FACC15).copy(alpha = 0.6f * fade), Color.Transparent),
                        center = Offset(hx, hy),
                        radius = 26f * depthScale
                    ),
                    radius = 26f * depthScale,
                    center = Offset(hx, hy)
                )
                drawCircle(Color(0xFFFFFBEB).copy(alpha = fade), radius = 8f * depthScale, center = Offset(hx, hy))
            }
        }
    }
}
