package com.example.ui.screens.islamic.tasbeeh

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Exact 99-sphere 3D pyramid row layout: 17+16+15+13+12+10+8+5+3 = 99 spheres!
private val PYRAMID_ROW_COUNTS = intArrayOf(17, 16, 15, 13, 12, 10, 8, 5, 3)

private data class SphereSlot(
    val row: Int,
    val colOffsetNorm: Float // -0.5f .. +0.5f relative to platter inner width
)

private val PYRAMID_SLOTS: List<SphereSlot> = buildList {
    val maxCols = PYRAMID_ROW_COUNTS.first().toFloat()
    PYRAMID_ROW_COUNTS.forEachIndexed { rowIdx, count ->
        val halfSpan = (count - 1) / 2f
        for (c in 0 until count) {
            val norm = (c - halfSpan) / maxCols
            add(SphereSlot(row = rowIdx, colOffsetNorm = norm))
        }
    }
}

/**
 * Draws the entire lower storytelling half matching the video:
 * - Articulated 3D-shaded white/cream figure carrying the golden bronze platter of 99 dark spheres ("الذنوب / SINS")
 * - Progressive inverse-kinematics straightening as each Tasbih removes 1 sphere and lightens the load
 * - Lifting glowing light-orb dissolve animation from the top dark sphere up toward the focal bead
 * - At Count 100: golden platter dissolves into rising dust sparkles and the character stands up straight
 *   and walks happily away completely unburdened!
 */
internal fun DrawScope.drawCharacterAndBurdenScene(
    focalCenter: Offset,
    remainingBurden: Int, // 0..99
    maxBurden: Int, // 99 in guided mode, or target in free mode
    orbLiftProgress: Float, // 0f..1f on each tap
    activeGlowColor: Color,
    celebrationProgress: Float, // 0f (carrying) -> 1f (platter gone, walking free)
    walkPhase: Float, // continuous 0f..1f loop for happy walking cycle at 100
    textMeasurer: TextMeasurer
) {
    val w = size.width
    val h = size.height

    val safeMax = maxBurden.coerceAtLeast(1)
    val loadFactor = (remainingBurden.toFloat() / safeMax.toFloat()).coerceIn(0f, 1f)

    val groundY = h * 0.935f
    val charHeight = (h * 0.145f).coerceIn(76.dp.toPx(), 126.dp.toPx())
    val platterWidth = (w * 0.47f).coerceIn(155.dp.toPx(), 230.dp.toPx())
    val platterCenterX = focalCenter.x

    // Platter rises steadily as the load lightens and character straightens up!
    val burdenedPlatterY = groundY - charHeight * 0.72f
    val lightPlatterY = groundY - charHeight * 1.12f
    val basePlatterY = burdenedPlatterY + (lightPlatterY - burdenedPlatterY) * (1f - loadFactor)
    val platterY = basePlatterY - celebrationProgress * 22.dp.toPx()

    // 1. Draw the articulated character (either carrying the platter or walking joyfully at 100!)
    if (celebrationProgress < 0.99f) {
        val carryAlpha = (1f - celebrationProgress * 1.2f).coerceIn(0f, 1f)
        if (carryAlpha > 0.02f) {
            drawCarryingCharacter(
                centerX = platterCenterX,
                groundY = groundY,
                platterY = platterY,
                platterWidth = platterWidth,
                charHeight = charHeight,
                loadFactor = loadFactor,
                alpha = carryAlpha
            )
        }
    }

    if (celebrationProgress > 0.08f) {
        val walkAlpha = ((celebrationProgress - 0.08f) / 0.45f).coerceIn(0f, 1f)
        drawUnburdenedWalkingCharacter(
            startX = platterCenterX,
            groundY = groundY,
            charHeight = charHeight,
            celebrationProgress = celebrationProgress,
            walkPhase = walkPhase,
            alpha = walkAlpha
        )
    }

    // 2. Draw the 99 dark glossy sin spheres stacked in a 3D pyramid on top of the platter
    val visibleSpheres = if (safeMax == 99) {
        remainingBurden.coerceIn(0, PYRAMID_SLOTS.size)
    } else {
        ((remainingBurden.toFloat() / safeMax) * PYRAMID_SLOTS.size).toInt().coerceIn(0, PYRAMID_SLOTS.size)
    }

    val sphereRadius = (platterWidth / 34f).coerceIn(3.4.dp.toPx(), 5.4.dp.toPx())
    val rowStepY = sphereRadius * 1.66f
    val innerWidth = platterWidth * 0.86f
    val trayTopSurfaceY = platterY - 2.dp.toPx()

    fun sphereCenterForSlot(slot: SphereSlot): Offset {
        val sx = platterCenterX + slot.colOffsetNorm * innerWidth
        val sy = trayTopSurfaceY - sphereRadius * 0.95f - slot.row * rowStepY
        return Offset(sx, sy)
    }

    if (celebrationProgress < 0.85f) {
        val pileAlpha = (1f - celebrationProgress * 1.4f).coerceIn(0f, 1f)
        if (pileAlpha > 0.01f) {
            for (i in 0 until visibleSpheres) {
                val center = sphereCenterForSlot(PYRAMID_SLOTS[i])
                // Glossy obsidian-black 3D sphere
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF4B5563).copy(alpha = pileAlpha),
                            Color(0xFF181E27).copy(alpha = pileAlpha),
                            Color(0xFF040608).copy(alpha = pileAlpha)
                        ),
                        center = Offset(center.x - sphereRadius * 0.32f, center.y - sphereRadius * 0.34f),
                        radius = sphereRadius * 1.35f
                    ),
                    radius = sphereRadius,
                    center = center
                )
                // Tiny glossy specular dot
                drawCircle(
                    color = Color.White.copy(alpha = 0.42f * pileAlpha),
                    radius = sphereRadius * 0.22f,
                    center = Offset(center.x - sphereRadius * 0.32f, center.y - sphereRadius * 0.34f)
                )
            }
        }
    }

    // 3. Lifting glowing light-orb dissolve animation (transforms the removed dark sphere into rising light!)
    if (orbLiftProgress > 0.01f && orbLiftProgress < 0.99f) {
        val removedSlotIndex = visibleSpheres.coerceIn(0, PYRAMID_SLOTS.lastIndex)
        val startPos = sphereCenterForSlot(PYRAMID_SLOTS[removedSlotIndex])
        val endPos = Offset(focalCenter.x, focalCenter.y + 18.dp.toPx())

        val ease = 1f - (1f - orbLiftProgress) * (1f - orbLiftProgress)
        val curX = startPos.x + (endPos.x - startPos.x) * ease
        val curY = startPos.y + (endPos.y - startPos.y) * ease
        val curPos = Offset(curX, curY)
        val orbFade = if (orbLiftProgress < 0.7f) 1f else ((1f - orbLiftProgress) / 0.3f).coerceIn(0f, 1f)

        // Vertical golden beam connecting sphere burst and focal bead
        drawLine(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFFFF8D6).copy(alpha = 0.45f * orbFade),
                    activeGlowColor.copy(alpha = 0.25f * orbFade),
                    Color.Transparent
                ),
                startY = endPos.y,
                endY = startPos.y
            ),
            start = endPos,
            end = startPos,
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Radiant ascending orb
        val orbRadius = sphereRadius * (1.25f + (1f - ease) * 0.45f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.95f * orbFade),
                    Color(0xFFFFEA8A).copy(alpha = 0.72f * orbFade),
                    activeGlowColor.copy(alpha = 0.28f * orbFade),
                    Color.Transparent
                ),
                center = curPos,
                radius = orbRadius * 3.0f
            ),
            radius = orbRadius * 3.0f,
            center = curPos
        )
        drawCircle(
            color = Color.White.copy(alpha = orbFade),
            radius = orbRadius * 0.75f,
            center = curPos
        )

        // Tiny dispersing sparkles around the lifted sphere
        for (p in 0..4) {
            val angle = p * 1.25f + orbLiftProgress * 4.5f
            val spread = (10.dp.toPx() * ease)
            val px = curPos.x + cos(angle) * spread
            val py = curPos.y + sin(angle) * spread
            drawCircle(
                color = Color(0xFFFFF3B0).copy(alpha = 0.75f * orbFade),
                radius = 1.8.dp.toPx(),
                center = Offset(px, py)
            )
        }
    }

    // 4. Golden Bronze Platter (with embossed "الذنوب" label) — dissolves into golden dust at Count 100!
    val platterAlpha = (1f - celebrationProgress * 1.15f).coerceIn(0f, 1f)
    if (platterAlpha > 0.01f) {
        drawGoldenPlatter(
            centerX = platterCenterX,
            topY = platterY,
            width = platterWidth,
            alpha = platterAlpha,
            textMeasurer = textMeasurer
        )
    }

    // Dissolving golden particles when platter disappears at Count 100
    if (celebrationProgress > 0.02f && celebrationProgress < 0.92f) {
        val dustAlpha = (1f - celebrationProgress) * 0.85f
        for (d in 0 until 18) {
            val norm = (d / 17f) - 0.5f
            val dx = platterCenterX + norm * platterWidth * 0.95f + sin(d * 2.1f + celebrationProgress * 5f) * 8.dp.toPx()
            val dy = platterY - celebrationProgress * (42.dp.toPx() + (d % 5) * 14.dp.toPx())
            drawCircle(
                color = Color(0xFFFFEA8A).copy(alpha = dustAlpha),
                radius = (2.4f - celebrationProgress * 1.2f).coerceAtLeast(0.8f).dp.toPx(),
                center = Offset(dx, dy)
            )
        }
    }
}

private fun DrawScope.drawGoldenPlatter(
    centerX: Float,
    topY: Float,
    width: Float,
    alpha: Float,
    textMeasurer: TextMeasurer
) {
    val leftX = centerX - width / 2f
    val rightX = centerX + width / 2f
    val depth = 17.dp.toPx()

    // Platter curved metallic bowl silhouette
    val platterPath = Path().apply {
        moveTo(leftX, topY)
        lineTo(rightX, topY)
        cubicTo(
            rightX - width * 0.04f, topY + depth,
            rightX - width * 0.16f, topY + depth * 1.05f,
            centerX + width * 0.24f, topY + depth * 1.05f
        )
        lineTo(centerX - width * 0.24f, topY + depth * 1.05f)
        cubicTo(
            leftX + width * 0.16f, topY + depth * 1.05f,
            leftX + width * 0.04f, topY + depth,
            leftX, topY
        )
        close()
    }

    drawPath(
        path = platterPath,
        brush = Brush.horizontalGradient(
            colors = listOf(
                Color(0xFF7B561B).copy(alpha = alpha),
                Color(0xFFD6A856).copy(alpha = alpha),
                Color(0xFFF3D58E).copy(alpha = alpha),
                Color(0xFFB58638).copy(alpha = alpha),
                Color(0xFF6B4915).copy(alpha = alpha)
            ),
            startX = leftX,
            endX = rightX
        )
    )

    // Crisp illuminated upper rim highlight
    drawLine(
        brush = Brush.horizontalGradient(
            colors = listOf(
                Color(0xFF9C7228).copy(alpha = alpha),
                Color(0xFFFFF3C2).copy(alpha = alpha),
                Color(0xFF9C7228).copy(alpha = alpha)
            ),
            startX = leftX,
            endX = rightX
        ),
        start = Offset(leftX + 2.dp.toPx(), topY + 0.8.dp.toPx()),
        end = Offset(rightX - 2.dp.toPx(), topY + 0.8.dp.toPx()),
        strokeWidth = 2.2.dp.toPx(),
        cap = StrokeCap.Round
    )

    // Engraved dark bronze label ("الذنوب") centered on platter front
    val labelResult = textMeasurer.measure(
        text = "الذنوب",
        style = TextStyle(
            color = Color(0xFF2B1A06).copy(alpha = 0.88f * alpha),
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.sp
        )
    )
    drawText(
        textLayoutResult = labelResult,
        topLeft = Offset(
            centerX - labelResult.size.width / 2f,
            topY + (depth - labelResult.size.height) * 0.45f
        )
    )
}

/**
 * Draws the stylized 3D white/ivory character holding the platter overhead,
 * smoothly interpolating posture from deeply crushed/hunched (loadFactor=1f)
 * to tall & effortless (loadFactor=0f).
 */
private fun DrawScope.drawCarryingCharacter(
    centerX: Float,
    groundY: Float,
    platterY: Float,
    platterWidth: Float,
    charHeight: Float,
    loadFactor: Float,
    alpha: Float
) {
    val limbWidth = (charHeight * 0.108f).coerceIn(7.dp.toPx(), 11.dp.toPx())
    val headRadius = charHeight * 0.145f

    // Soft elliptical shadow beneath feet
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(Color.Black.copy(alpha = 0.48f * alpha), Color.Transparent),
            center = Offset(centerX, groundY + 2.dp.toPx()),
            radius = charHeight * 0.42f
        ),
        topLeft = Offset(centerX - charHeight * 0.38f, groundY - 4.dp.toPx()),
        size = Size(charHeight * 0.76f, 10.dp.toPx())
    )

    // Facing slightly right just like the video character!
    val hipX = centerX - charHeight * (0.19f * loadFactor + 0.02f)
    val hipY = groundY - charHeight * (0.28f + (1f - loadFactor) * 0.24f)
    val hip = Offset(hipX, hipY)

    // Feet grounded cleanly
    val backFoot = Offset(centerX - charHeight * (0.20f * loadFactor + 0.09f), groundY)
    val frontFoot = Offset(centerX + charHeight * (0.08f * loadFactor + 0.07f), groundY)

    // Knees bend sharply forward when loadFactor is high, straighten cleanly as load drops
    val backKnee = Offset(
        x = (hip.x + backFoot.x) * 0.5f + charHeight * (0.22f * loadFactor + 0.02f),
        y = (hip.y + backFoot.y) * 0.5f - charHeight * (0.04f * loadFactor)
    )
    val frontKnee = Offset(
        x = (hip.x + frontFoot.x) * 0.5f + charHeight * (0.24f * loadFactor + 0.03f),
        y = (hip.y + frontFoot.y) * 0.5f - charHeight * (0.02f * loadFactor)
    )

    // Shoulders rise and pull back as spine straightens
    val shoulderX = centerX + charHeight * (0.15f * loadFactor + 0.01f)
    val shoulderY = (platterY + charHeight * (0.21f + (1f - loadFactor) * 0.12f))
        .coerceAtMost(hipY - charHeight * 0.12f)
    val shoulder = Offset(shoulderX, shoulderY)

    // Head tilts low under the platter when heavy, lifts cleanly upright when light
    val headCenter = Offset(
        x = shoulder.x + headRadius * (1.05f * loadFactor + 0.08f),
        y = shoulder.y - headRadius * (0.15f + (1f - loadFactor) * 1.15f)
    )

    // Hands locked squarely to the underside of the golden platter
    val platterBottomY = platterY + 15.dp.toPx()
    val backHand = Offset(centerX - platterWidth * 0.15f, platterBottomY)
    val frontHand = Offset(centerX + platterWidth * 0.14f, platterBottomY)

    val backElbow = Offset(
        x = (shoulder.x + backHand.x) * 0.5f - charHeight * 0.08f,
        y = (shoulder.y + backHand.y) * 0.5f + charHeight * 0.08f
    )
    val frontElbow = Offset(
        x = (shoulder.x + frontHand.x) * 0.5f + charHeight * 0.10f,
        y = (shoulder.y + frontHand.y) * 0.5f + charHeight * 0.06f
    )

    val backLimbColor = Color(0xFFB7B0A2).copy(alpha = alpha)
    val frontLimbColor = Color(0xFFF0EAE0).copy(alpha = alpha)
    val spineMid = Offset(
        x = (hip.x + shoulder.x) * 0.5f - charHeight * 0.06f * loadFactor,
        y = (hip.y + shoulder.y) * 0.5f - charHeight * 0.05f * loadFactor
    )

    // Back leg & back arm (slightly darker for 3D depth)
    drawLimbSegment(hip, backKnee, backFoot, limbWidth * 0.94f, backLimbColor)
    drawLimbSegment(shoulder, backElbow, backHand, limbWidth * 0.84f, backLimbColor)

    // Curved 3D spine / torso
    val spinePath = Path().apply {
        moveTo(hip.x, hip.y)
        quadraticTo(spineMid.x, spineMid.y, shoulder.x, shoulder.y)
    }
    drawPath(
        path = spinePath,
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFFC9C1B2).copy(alpha = alpha), frontLimbColor),
            start = hip,
            end = shoulder
        ),
        style = Stroke(width = limbWidth * 1.28f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    // Front leg & front arm
    drawLimbSegment(hip, frontKnee, frontFoot, limbWidth, frontLimbColor)
    drawLimbSegment(shoulder, frontElbow, frontHand, limbWidth * 0.88f, frontLimbColor)

    // 3D-shaded round head
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color.White.copy(alpha = alpha),
                Color(0xFFEAE3D6).copy(alpha = alpha),
                Color(0xFFA9A091).copy(alpha = alpha)
            ),
            center = Offset(headCenter.x - headRadius * 0.28f, headCenter.y - headRadius * 0.30f),
            radius = headRadius * 1.35f
        ),
        radius = headRadius,
        center = headCenter
    )
}

/**
 * At Count 100: the character stands 100% upright, drops arms naturally,
 * and walks cheerfully across the sunlit stage completely free of all burdens!
 */
private fun DrawScope.drawUnburdenedWalkingCharacter(
    startX: Float,
    groundY: Float,
    charHeight: Float,
    celebrationProgress: Float,
    walkPhase: Float,
    alpha: Float
) {
    val limbWidth = (charHeight * 0.105f).coerceIn(7.dp.toPx(), 10.5.dp.toPx())
    val headRadius = charHeight * 0.145f

    // Smooth stroll from center slightly toward left (matching frames 01:03–01:07) + gentle pacing
    val walkAngle = walkPhase * 2f * PI.toFloat()
    val walkTravel = (size.width * 0.14f) * celebrationProgress + sin(walkAngle * 0.25f) * 14.dp.toPx()
    val x = startX - walkTravel
    val bounceY = kotlin.math.abs(sin(walkAngle)) * 4.5.dp.toPx()

    // Soft ground shadow
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(Color.Black.copy(alpha = 0.42f * alpha), Color.Transparent),
            center = Offset(x, groundY + 2.dp.toPx()),
            radius = charHeight * 0.34f
        ),
        topLeft = Offset(x - charHeight * 0.28f, groundY - 3.dp.toPx()),
        size = Size(charHeight * 0.56f, 8.dp.toPx())
    )

    val legLen = charHeight * 0.48f
    val torsoLen = charHeight * 0.36f
    val armLen = charHeight * 0.35f

    val hip = Offset(x, groundY - legLen - bounceY)
    val shoulder = Offset(x - charHeight * 0.03f, hip.y - torsoLen)
    val headCenter = Offset(shoulder.x - headRadius * 0.12f, shoulder.y - headRadius * 1.25f)

    // Walking stride swing (leftward stroll)
    val stride = sin(walkAngle) * 0.48f
    val leg1Angle = stride
    val leg2Angle = -stride
    val arm1Angle = -stride * 0.72f
    val arm2Angle = stride * 0.72f

    fun limbEnd(origin: Offset, length: Float, angleRad: Float): Offset =
        Offset(origin.x + sin(angleRad) * length, origin.y + cos(angleRad) * length)

    val knee1 = limbEnd(hip, legLen * 0.52f, leg1Angle - 0.12f)
    val foot1 = Offset(
        knee1.x + sin(leg1Angle + 0.14f) * legLen * 0.50f,
        (knee1.y + cos(leg1Angle + 0.14f) * legLen * 0.50f).coerceAtMost(groundY)
    )
    val knee2 = limbEnd(hip, legLen * 0.52f, leg2Angle - 0.12f)
    val foot2 = Offset(
        knee2.x + sin(leg2Angle + 0.14f) * legLen * 0.50f,
        (knee2.y + cos(leg2Angle + 0.14f) * legLen * 0.50f).coerceAtMost(groundY)
    )

    val elbow1 = limbEnd(shoulder, armLen * 0.50f, arm1Angle)
    val hand1 = limbEnd(elbow1, armLen * 0.50f, arm1Angle - 0.16f)
    val elbow2 = limbEnd(shoulder, armLen * 0.50f, arm2Angle)
    val hand2 = limbEnd(elbow2, armLen * 0.50f, arm2Angle - 0.16f)

    val backColor = Color(0xFFC2B9A8).copy(alpha = alpha)
    val frontColor = Color(0xFFFFF8EC).copy(alpha = alpha)

    // Back leg & arm
    drawLimbSegment(hip, knee2, foot2, limbWidth * 0.92f, backColor)
    drawLimbSegment(shoulder, elbow2, hand2, limbWidth * 0.80f, backColor)

    // Upright sunlit torso
    drawLine(
        brush = Brush.verticalGradient(
            colors = listOf(frontColor, Color(0xFFDCD3C2).copy(alpha = alpha)),
            startY = shoulder.y,
            endY = hip.y
        ),
        start = shoulder,
        end = hip,
        strokeWidth = limbWidth * 1.25f,
        cap = StrokeCap.Round
    )

    // Front leg & arm
    drawLimbSegment(hip, knee1, foot1, limbWidth, frontColor)
    drawLimbSegment(shoulder, elbow1, hand1, limbWidth * 0.85f, frontColor)

    // Sunlit joyful head
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color.White.copy(alpha = alpha),
                Color(0xFFFFF2D6).copy(alpha = alpha),
                Color(0xFFC4B69D).copy(alpha = alpha)
            ),
            center = Offset(headCenter.x + headRadius * 0.25f, headCenter.y - headRadius * 0.25f),
            radius = headRadius * 1.3f
        ),
        radius = headRadius,
        center = headCenter
    )
}

private fun DrawScope.drawLimbSegment(
    p0: Offset,
    p1: Offset,
    p2: Offset,
    width: Float,
    color: Color
) {
    val path = Path().apply {
        moveTo(p0.x, p0.y)
        lineTo(p1.x, p1.y)
        lineTo(p2.x, p2.y)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}
