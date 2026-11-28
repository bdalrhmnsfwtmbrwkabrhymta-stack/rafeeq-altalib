package com.app.games

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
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
    TALL_BLOCKER    // Tall train/monolith block -> Must switch lane left/right
}

data class TrackObstacleEntity(
    val id: Long,
    val waveId: Int,
    var lane: Int, // 0 = Left, 1 = Center, 2 = Right
    val type: ObstacleType,
    var z: Float,  // 0.0 (horizon) -> 1.0 (player)
    var resolved: Boolean = false,
    var wasDodgedCleanly: Boolean = false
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
     * - TIRE_STACK / LOW_BARRICADE: cleared if jumping (jumpArcNormalized >= 0.28f)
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
                if (jumpArcNormalized >= 0.25f) ObstacleHitOutcome.CLEARED_BY_JUMP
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

        // Pick a guaranteed safe open lane for lane-dodging, plus 1 or 2 obstacles in other lanes
        val safeLane = random.nextInt(0, 3)
        val otherLanes = listOf(0, 1, 2).filter { it != safeLane }.shuffled(random)

        // Pattern variety like Subway Surfers:
        // 0: Tire stack in 1 lane + tall blocker in 1 lane (jump arc coins over tire OR run safe lane)
        // 1: Two low barricades/tires + 1 open lane (fun jumping or weaving!)
        // 2: Overhead beam + tall blocker + safe lane (slide under beam OR weave to safe lane)
        // 3: Single dramatic tall train blocker + low tire stack beside it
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
                // Parabolic coin arc floating right over the tire stack to invite a Subway Surfers jump!
                for (c in 0..3) {
                    val arcZ = (0.01f + c * 0.045f).coerceAtLeast(0.01f)
                    val elev = sin((c / 3f) * PI.toFloat()) * 78f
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
                // Ground coin trail down the guaranteed safe lane
                for (c in 0..3) {
                    coins += TrackCoinEntity(
                        id = coinId++,
                        lane = safeLane,
                        z = 0.02f + c * 0.055f,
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
                // Low ground coins rewarding a clean slide underneath the beam
                for (c in 0..2) {
                    coins += TrackCoinEntity(
                        id = coinId++,
                        lane = slideLane,
                        z = 0.02f + c * 0.055f,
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
                for (c in 0..3) {
                    coins += TrackCoinEntity(
                        id = coinId++,
                        lane = safeLane,
                        z = 0.02f + c * 0.055f,
                        elevationOffset = 0f
                    )
                }
            }
        }

        return GeneratedWave(obstacles = obstacles, coins = coins)
    }
}

/**
 * Renders AAA 3D-perspective Subway Surfers obstacles (Tires, Striped Barricades, Overhead Beams, Tall Cars/Blocks).
 */
fun DrawScope.drawTrackObstacle3D(
    obstacle: TrackObstacleEntity,
    cx: Float,
    groundY: Float,
    laneWidth: Float,
    z: Float,
    timeSec: Float,
    palette: StageVisualPalette
) {
    val scale = (0.30f + z * 0.85f).coerceIn(0.25f, 1.35f)
    val obsW = laneWidth * 0.82f

    // Ground drop shadow
    drawOval(
        color = Color.Black.copy(alpha = (0.36f * scale).coerceIn(0.12f, 0.48f)),
        topLeft = Offset(cx - obsW * 0.56f, groundY - 8f * scale),
        size = Size(obsW * 1.12f, 20f * scale)
    )

    when (obstacle.type) {
        ObstacleType.TIRE_STACK -> {
            // Subway Surfers / Street Racer 3D Stacked Rubber Tires with Yellow/Red Racing Stripes & Alloy Rim!
            val tireW = obsW * 0.92f
            val tireH = 34f * scale
            val stackCount = 2
            for (tier in 0 until stackCount) {
                val ty = groundY - tier * (tireH * 0.72f) - tireH * 0.5f
                // Dark rubber sidewall
                drawOval(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFF334155), Color(0xFF0F172A), Color(0xFF020617))
                    ),
                    topLeft = Offset(cx - tireW * 0.5f, ty - tireH * 0.45f),
                    size = Size(tireW, tireH)
                )
                // Tread rib highlights on rubber
                drawOval(
                    color = Color(0xFF475569),
                    topLeft = Offset(cx - tireW * 0.47f, ty - tireH * 0.42f),
                    size = Size(tireW * 0.94f, tireH * 0.86f),
                    style = Stroke(width = 2.6f * scale)
                )
                // High-contrast racing stripe (alternating bright yellow & crimson so player spots it instantly!)
                val stripeColor = if (tier == 0) Color(0xFFFACC15) else Color(0xFFEF4444)
                drawOval(
                    color = stripeColor,
                    topLeft = Offset(cx - tireW * 0.34f, ty - tireH * 0.28f),
                    size = Size(tireW * 0.68f, tireH * 0.56f),
                    style = Stroke(width = 4.5f * scale)
                )
                // Inner metallic hub cavity
                drawOval(
                    color = Color(0xFF1E293B),
                    topLeft = Offset(cx - tireW * 0.22f, ty - tireH * 0.18f),
                    size = Size(tireW * 0.44f, tireH * 0.36f)
                )
            }
            // Floating subtle upward jump chevron hint above tires when approaching
            if (z in 0.22f..0.82f) {
                val pulse = 0.55f + 0.45f * sin(timeSec * 10f)
                val arrowY = groundY - tireH * 1.95f - sin(timeSec * 8f) * 5f * scale
                val chevron = Path().apply {
                    moveTo(cx - 14f * scale, arrowY + 8f * scale)
                    lineTo(cx, arrowY - 6f * scale)
                    lineTo(cx + 14f * scale, arrowY + 8f * scale)
                }
                drawPath(
                    path = chevron,
                    color = Color(0xFFFEF08A).copy(alpha = pulse),
                    style = Stroke(width = 3.5f * scale, cap = StrokeCap.Round)
                )
            }
        }

        ObstacleType.LOW_BARRICADE -> {
            // Classic Subway Surfers Red & White Diagonal Striped Road Barrier with Flashing Amber Beacons!
            val barH = 56f * scale
            val legW = 9f * scale
            // Left & Right steel legs
            drawRoundRect(
                color = Color(0xFF475569),
                topLeft = Offset(cx - obsW * 0.42f, groundY - barH),
                size = Size(legW, barH),
                cornerRadius = CornerRadius(3f * scale, 3f * scale)
            )
            drawRoundRect(
                color = Color(0xFF475569),
                topLeft = Offset(cx + obsW * 0.42f - legW, groundY - barH),
                size = Size(legW, barH),
                cornerRadius = CornerRadius(3f * scale, 3f * scale)
            )
            // Main horizontal hazard board
            val boardH = 28f * scale
            val boardTop = groundY - barH + 4f * scale
            drawRoundRect(
                color = Color(0xFFDC2626),
                topLeft = Offset(cx - obsW * 0.5f, boardTop),
                size = Size(obsW, boardH),
                cornerRadius = CornerRadius(6f * scale, 6f * scale)
            )
            // Crisp white diagonal warning stripes
            val stripeCount = 4
            val step = obsW / stripeCount
            for (s in 0 until stripeCount) {
                val sx = cx - obsW * 0.48f + s * step + step * 0.18f
                val stripePath = Path().apply {
                    moveTo(sx, boardTop + boardH)
                    lineTo(sx + step * 0.36f, boardTop + boardH)
                    lineTo(sx + step * 0.56f, boardTop)
                    lineTo(sx + step * 0.20f, boardTop)
                    close()
                }
                drawPath(stripePath, Color.White)
            }
            drawRoundRect(
                color = Color(0xFF7F1D1D),
                topLeft = Offset(cx - obsW * 0.5f, boardTop),
                size = Size(obsW, boardH),
                cornerRadius = CornerRadius(6f * scale, 6f * scale),
                style = Stroke(width = 2.4f * scale)
            )
            // Flashing top amber safety beacons
            val blink = sin(timeSec * 12f) > 0f
            val beaconColor = if (blink) Color(0xFFFACC15) else Color(0xFFF97316)
            for (side in listOf(-0.38f, 0.38f)) {
                val bx = cx + obsW * side
                val by = boardTop - 5f * scale
                if (blink) {
                    drawCircle(
                        color = Color(0x66FACC15),
                        radius = 12f * scale,
                        center = Offset(bx, by)
                    )
                }
                drawCircle(beaconColor, radius = 5.5f * scale, center = Offset(bx, by))
            }
        }

        ObstacleType.OVERHEAD_BEAM -> {
            // High Subway Surfers Gantry Sign / Laser Beam with Clear Crawl Space Underneath (Swipe DOWN to Slide!)
            val totalH = 128f * scale
            val clearanceH = 54f * scale
            val pillarW = 10f * scale
            // Tall side support posts
            drawRoundRect(
                color = Color(0xFF334155),
                topLeft = Offset(cx - obsW * 0.49f, groundY - totalH),
                size = Size(pillarW, totalH),
                cornerRadius = CornerRadius(4f * scale, 4f * scale)
            )
            drawRoundRect(
                color = Color(0xFF334155),
                topLeft = Offset(cx + obsW * 0.49f - pillarW, groundY - totalH),
                size = Size(pillarW, totalH),
                cornerRadius = CornerRadius(4f * scale, 4f * scale)
            )
            // Elevated hazard crossbar (blocks standing/jumping height, leaves bottom open!)
            val beamH = totalH - clearanceH
            val beamTop = groundY - totalH
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(Color(0xFFF59E0B), Color(0xFFB45309))),
                topLeft = Offset(cx - obsW * 0.52f, beamTop),
                size = Size(obsW * 1.04f, beamH),
                cornerRadius = CornerRadius(8f * scale, 8f * scale)
            )
            // Dark hazard stripes across the overhead sign
            for (s in 0..3) {
                val sx = cx - obsW * 0.44f + s * (obsW * 0.24f)
                val stripe = Path().apply {
                    moveTo(sx, beamTop + beamH)
                    lineTo(sx + obsW * 0.09f, beamTop + beamH)
                    lineTo(sx + obsW * 0.16f, beamTop)
                    lineTo(sx + obsW * 0.07f, beamTop)
                    close()
                }
                drawPath(stripe, Color(0xFF1E293B))
            }
            // Glowing cyan/amber laser edge at bottom of beam + downward slide chevron hint
            drawLine(
                color = Color(0xFFEF4444),
                start = Offset(cx - obsW * 0.46f, groundY - clearanceH),
                end = Offset(cx + obsW * 0.46f, groundY - clearanceH),
                strokeWidth = 3.5f * scale
            )
            if (z in 0.20f..0.82f) {
                val pulse = 0.55f + 0.45f * sin(timeSec * 10f)
                val arrowY = groundY - clearanceH * 0.52f + sin(timeSec * 8f) * 4f * scale
                val downChevron = Path().apply {
                    moveTo(cx - 14f * scale, arrowY - 6f * scale)
                    lineTo(cx, arrowY + 7f * scale)
                    lineTo(cx + 14f * scale, arrowY - 6f * scale)
                }
                drawPath(
                    path = downChevron,
                    color = Color(0xFF38BDF8).copy(alpha = pulse),
                    style = Stroke(width = 3.5f * scale, cap = StrokeCap.Round)
                )
            }
        }

        ObstacleType.TALL_BLOCKER -> {
            // Full-Height 3D Subway Metro Car / Futuristic Knowledge Train Blocker (Must Dodge Left or Right!)
            val carH = 148f * scale
            val carW = obsW * 0.96f
            val topY = groundY - carH

            // 3D Roof perspective bevel
            val roofPath = Path().apply {
                moveTo(cx - carW * 0.44f, topY - 14f * scale)
                lineTo(cx + carW * 0.44f, topY - 14f * scale)
                lineTo(cx + carW * 0.50f, topY + 6f * scale)
                lineTo(cx - carW * 0.50f, topY + 6f * scale)
                close()
            }
            drawPath(
                path = roofPath,
                brush = Brush.verticalGradient(listOf(Color(0xFF64748B), Color(0xFF334155)))
            )

            // Main front facade of 3D Subway Car
            val primaryBodyTop = if (palette.isDarkEnvironment) Color(0xFF1E3A8A) else Color(0xFF0F172A)
            val primaryBodyBot = if (palette.isDarkEnvironment) Color(0xFF0F172A) else Color(0xFF334155)
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(primaryBodyTop, primaryBodyBot)),
                topLeft = Offset(cx - carW * 0.5f, topY),
                size = Size(carW, carH),
                cornerRadius = CornerRadius(14f * scale, 14f * scale)
            )
            drawRoundRect(
                color = palette.laneLineColor,
                topLeft = Offset(cx - carW * 0.5f, topY),
                size = Size(carW, carH),
                cornerRadius = CornerRadius(14f * scale, 14f * scale),
                style = Stroke(width = 3f * scale)
            )

            // Tinted panoramic train windshield
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF38BDF8).copy(alpha = 0.75f), Color(0xFF0C4A6E), Color(0xFF020617)),
                    start = Offset(cx - carW * 0.4f, topY + 14f * scale),
                    end = Offset(cx + carW * 0.4f, topY + carH * 0.46f)
                ),
                topLeft = Offset(cx - carW * 0.40f, topY + 16f * scale),
                size = Size(carW * 0.80f, carH * 0.34f),
                cornerRadius = CornerRadius(9f * scale, 9f * scale)
            )
            // Windshield diagonal specular sheen
            drawLine(
                color = Color.White.copy(alpha = 0.45f),
                start = Offset(cx - carW * 0.32f, topY + 22f * scale),
                end = Offset(cx - carW * 0.14f, topY + carH * 0.44f),
                strokeWidth = 5f * scale,
                cap = StrokeCap.Round
            )

            // Bold hazard chevron bumper stripe
            drawRoundRect(
                color = Color(0xFFF59E0B),
                topLeft = Offset(cx - carW * 0.46f, topY + carH * 0.62f),
                size = Size(carW * 0.92f, 14f * scale),
                cornerRadius = CornerRadius(4f * scale, 4f * scale)
            )

            // Twin glowing train headlights with volumetric glow!
            for (side in listOf(-0.30f, 0.30f)) {
                val hx = cx + carW * side
                val hy = topY + carH * 0.80f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xEEFEF08A), Color(0x55FACC15), Color.Transparent),
                        center = Offset(hx, hy),
                        radius = 22f * scale
                    ),
                    radius = 22f * scale,
                    center = Offset(hx, hy)
                )
                drawCircle(Color(0xFFFFFBEB), radius = 7.5f * scale, center = Offset(hx, hy))
            }
        }
    }
}
