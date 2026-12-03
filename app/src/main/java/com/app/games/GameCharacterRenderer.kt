package com.app.games

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Maps each character to its exact 3D front-facing showcase portrait (from 02_characters_3d_showcase).
 */
@DrawableRes
fun GameCharacterId.frontShowcaseDrawableRes(): Int = when (this) {
    GameCharacterId.WALKING_BOOK -> R.drawable.img_char_front_walking_book
    GameCharacterId.FLYING_BOOK_TOWER -> R.drawable.img_char_front_flying_book_tower
    GameCharacterId.GENIUS_LAMP -> R.drawable.img_char_front_genius_lamp
    GameCharacterId.SCIENCE_ASTRONAUT -> R.drawable.img_char_front_science_astronaut
    GameCharacterId.FAHIM_SMART -> R.drawable.img_char_front_fahim_smart
    GameCharacterId.ROYAL_GOLDEN_HERO -> R.drawable.img_char_front_royal_golden_hero
}

/**
 * Maps each character to its exact 3D back-facing runner sprite (turned 180° looking forward into the stage).
 */
@DrawableRes
fun GameCharacterId.backRunnerDrawableRes(): Int = when (this) {
    GameCharacterId.WALKING_BOOK -> R.drawable.img_char_back_walking_book
    GameCharacterId.FLYING_BOOK_TOWER -> R.drawable.img_char_back_flying_book_tower
    GameCharacterId.GENIUS_LAMP -> R.drawable.img_char_back_genius_lamp
    GameCharacterId.SCIENCE_ASTRONAUT -> R.drawable.img_char_back_science_astronaut
    GameCharacterId.FAHIM_SMART -> R.drawable.img_char_back_fahim_smart
    GameCharacterId.ROYAL_GOLDEN_HERO -> R.drawable.img_char_back_royal_golden_hero
}

/**
 * Exact 3D studio character portrait for Shop cards, Home Hub, Profile, and Victory dialogs.
 */
@Composable
fun CharacterPortraitCanvas(
    character: GameCharacterId,
    modifier: Modifier = Modifier.size(106.dp),
    animPhase: Float = 0f
) {
    val floatOffsetY = (sin(animPhase * 6.28318f) * 3.5f)
    Box(
        modifier = modifier.clip(RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = character.frontShowcaseDrawableRes()),
            contentDescription = character.titleAr,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = floatOffsetY
                }
        )
    }
}

/**
 * Draws the 3D ground contact shadow, dual nitro/friction speed trails, footstep dust puffs,
 * jump launch rings, and power-up auras beneath the running character on the track.
 */
fun DrawScope.drawRunnerCharacterGroundEffects3D(
    character: GameCharacterId,
    centerX: Float,
    footY: Float,
    scale: Float = 1f,
    runPhase: Float = 0f,
    hasShield: Boolean = false,
    hasMagnet: Boolean = false,
    isHoverboardActive: Boolean = false,
    jumpArcNormalized: Float = 0f,
    isSliding: Boolean = false,
    combo: Int = 1
) {
    val s = scale * (size.width / 390f).coerceIn(0.8f, 1.45f)
    val strideAngle = runPhase * 6.28318f
    val strideSin = sin(strideAngle)
    val strideCos = cos(strideAngle)
    val bounce = if (isSliding) 0f else if (isHoverboardActive) (sin(strideAngle) * 7f * s) else abs(strideSin) * 15f * s

    val trailColor = when {
        isHoverboardActive -> Color(0xFF00E5FF)
        isSliding -> Color(0xFF38BDF8)
        combo >= 4 -> Color(0xFFFACC15)
        character == GameCharacterId.FAHIM_SMART || character == GameCharacterId.SCIENCE_ASTRONAUT -> Color(0xFF00E5FF)
        character == GameCharacterId.ROYAL_GOLDEN_HERO || character == GameCharacterId.GENIUS_LAMP -> Color(0xFFFFD54F)
        else -> Color(0xFF38BDF8)
    }

    // 1. High-energy twin hover/sprint jet trails behind feet
    val trailOpacity = if (isHoverboardActive) 0.92f else if (jumpArcNormalized > 0.15f) 0.28f else if (isSliding) 0.88f else 0.65f
    for (leg in -1..1 step 2) {
        val legX = centerX + leg * (if (isHoverboardActive) 28f else if (isSliding) 32f else 22f) * s
        val trailLen = (if (isHoverboardActive) 152f else if (isSliding) 138f else (88f + (if (leg == -1) strideSin else -strideSin) * 32f + combo * 6f)) * s
        drawLine(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = trailOpacity * 0.85f),
                    trailColor.copy(alpha = trailOpacity),
                    trailColor.copy(alpha = 0.0f)
                ),
                startY = footY - 8f * s,
                endY = footY + trailLen
            ),
            start = Offset(legX, footY - 8f * s),
            end = Offset(legX + leg * 14f * s, footY + trailLen),
            strokeWidth = (if (isHoverboardActive) 18f else if (isSliding) 16f else 12f) * s
        )
    }

    // 2. Realistic 3D ground contact shadow ellipse
    val jumpShadowShrink = (1f - jumpArcNormalized * 0.56f).coerceIn(0.36f, 1f)
    val shadowScale = (1f - (abs(bounce) / (48f * s))).coerceIn(0.72f, 1f) * jumpShadowShrink
    val shadowW = (if (isHoverboardActive) 146f else if (isSliding) 138f else 114f) * s * shadowScale
    val shadowH = (if (isHoverboardActive) 42f else if (isSliding) 38f else 32f) * s * shadowScale
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(
                Color.Black.copy(alpha = 0.62f * jumpShadowShrink),
                Color.Black.copy(alpha = 0.26f * jumpShadowShrink),
                Color.Transparent
            ),
            center = Offset(centerX, footY - 2f * s),
            radius = shadowW * 0.62f
        ),
        topLeft = Offset(centerX - shadowW * 0.5f, footY - shadowH * 0.5f),
        size = Size(shadowW, shadowH)
    )

    // 2B. 3D Neon Hoverboard ("زلاجة المتفوقين النفاثة") OR Active Alternating 3D Running Feet
    val liftYForBoard = jumpArcNormalized * 136f * s
    if (isHoverboardActive) {
        val boardY = footY - 12f * s - bounce - liftYForBoard
        val boardW = 136f * s
        val boardH = 38f * s
        // Outer neon plasma glow under hoverboard
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF00E5FF).copy(alpha = 0.78f),
                    Color(0xFF06B6D4).copy(alpha = 0.35f),
                    Color.Transparent
                ),
                center = Offset(centerX, boardY + 4f * s),
                radius = boardW * 0.65f
            ),
            topLeft = Offset(centerX - boardW * 0.6f, boardY - boardH * 0.5f),
            size = Size(boardW * 1.2f, boardH * 1.25f)
        )
        // Metallic 3D Hoverboard deck
        drawOval(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF0F172A), Color(0xFF0284C7), Color(0xFF38BDF8), Color(0xFFFACC15))
            ),
            topLeft = Offset(centerX - boardW * 0.5f, boardY - boardH * 0.5f),
            size = Size(boardW, boardH)
        )
        // Golden neon rim on hoverboard
        drawOval(
            color = Color(0xFFFDE047),
            topLeft = Offset(centerX - boardW * 0.5f, boardY - boardH * 0.5f),
            size = Size(boardW, boardH),
            style = Stroke(width = 3.5f * s)
        )
        // Twin rear plasma thruster cores
        for (thruster in -1..1 step 2) {
            val tx = centerX + thruster * 28f * s
            val ty = boardY + boardH * 0.38f
            drawCircle(
                color = Color(0xFF00E5FF),
                radius = 9.5f * s,
                center = Offset(tx, ty)
            )
            drawCircle(
                color = Color.White,
                radius = 5.0f * s,
                center = Offset(tx, ty)
            )
        }
    } else if (!isSliding && jumpArcNormalized < 0.12f) {
        // Active alternating 3D sprinting shoes/footsteps so the character visibly pumps legs while running
        val leftFootForward = strideSin * 18f * s
        val rightFootForward = -strideSin * 18f * s
        val leftFootLift = (strideCos.coerceAtLeast(0f)) * 12f * s
        val rightFootLift = ((-strideCos).coerceAtLeast(0f)) * 12f * s

        drawOval(
            color = Color(0xFF1E293B),
            topLeft = Offset(centerX - 28f * s, footY - 12f * s + leftFootForward - leftFootLift),
            size = Size(20f * s, 14f * s)
        )
        drawOval(
            color = trailColor.copy(alpha = 0.85f),
            topLeft = Offset(centerX - 28f * s, footY - 12f * s + leftFootForward - leftFootLift),
            size = Size(20f * s, 14f * s),
            style = Stroke(width = 2.2f * s)
        )

        drawOval(
            color = Color(0xFF1E293B),
            topLeft = Offset(centerX + 8f * s, footY - 12f * s + rightFootForward - rightFootLift),
            size = Size(20f * s, 14f * s)
        )
        drawOval(
            color = trailColor.copy(alpha = 0.85f),
            topLeft = Offset(centerX + 8f * s, footY - 12f * s + rightFootForward - rightFootLift),
            size = Size(20f * s, 14f * s),
            style = Stroke(width = 2.2f * s)
        )
    }

    // 3. Rhythmic footstep dust puffs & slide friction sparks shooting backward
    val particleCount = if (isHoverboardActive) 12 else if (isSliding) 12 else if (jumpArcNormalized > 0.1f) 4 else 8
    for (i in 0 until particleCount) {
        val pPhase = (runPhase * 2.5f + i * (1f / particleCount)) % 1f
        val spread = if (isHoverboardActive || isSliding) 48f else 34f
        val px = centerX + sin(i * 2.3f + runPhase * 6.28f) * (spread * s)
        val py = footY + pPhase * (if (isHoverboardActive || isSliding) 84f else 58f) * s
        val pAlpha = (1f - pPhase) * (if (isHoverboardActive || isSliding) 0.92f else 0.78f)
        val pColor = if ((isSliding || isHoverboardActive) && i % 2 == 0) Color(0xFFFEF08A) else trailColor
        drawCircle(
            color = pColor.copy(alpha = pAlpha),
            radius = (5.4f - pPhase * 2.8f).coerceAtLeast(1.6f) * s,
            center = Offset(px, py)
        )
    }

    // 4. Active Magnet Golden Vortex Ring
    if (hasMagnet) {
        val pulse = 1f + 0.10f * sin(runPhase * 12.56f)
        drawOval(
            color = Color(0xFFFFD54F).copy(alpha = 0.72f),
            topLeft = Offset(centerX - 78f * s * pulse, footY - 26f * s * pulse),
            size = Size(156f * s * pulse, 52f * s * pulse),
            style = Stroke(width = 4f * s)
        )
    }

    // 5. Active Shield 3D Energy Dome Aura
    if (hasShield) {
        val liftY = jumpArcNormalized * 136f * s
        val domeCenter = Offset(centerX, footY - (if (isSliding) 50f else 84f) * s - bounce - liftY)
        val domeRadius = (if (isSliding) 78f else 98f) * s
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF00E5FF).copy(alpha = 0.08f),
                    Color(0xFF00E5FF).copy(alpha = 0.30f),
                    Color(0xFF38BDF8).copy(alpha = 0.68f)
                ),
                center = domeCenter,
                radius = domeRadius
            ),
            radius = domeRadius,
            center = domeCenter
        )
        drawCircle(
            color = Color(0xFFBAE6FD).copy(alpha = 0.90f),
            radius = domeRadius,
            center = domeCenter,
            style = Stroke(width = 3.2f * s)
        )
    }
}

/**
 * Renders the 3D Back-Facing Running Character with active physical sprinting movement and Hoverboard surfing:
 * - Dynamic left-right sprinting stride shift & forward-backward stride surge so the character visibly moves on the track
 * - Smooth surfing posture when riding the 3D Hoverboard ("زلاجة")
 * - Jump upward stretch + Fast-Drop slam + low aerodynamic slide crouch
 */
@Composable
fun RunnerBackCharacter3DOverlay(
    character: GameCharacterId,
    centerX: Float,
    footY: Float,
    runPhase: Float,
    laneTilt: Float,
    isHitFlashing: Boolean = false,
    jumpArcNormalized: Float = 0f,
    verticalVelocity: Float = 0f,
    landingSquashNorm: Float = 0f,
    isSliding: Boolean = false,
    isHoverboardActive: Boolean = false,
    isInvulnerableBlink: Boolean = false
) {
    val strideAngle = runPhase * 6.283185f
    val strideSin = sin(strideAngle)
    val strideCos = cos(strideAngle * 2f)

    val isAirborne = jumpArcNormalized > 0.02f
    // Visible active running motion: character shifts left-right with each footstep and surges forward/upward!
    val strideShiftXPx = when {
        isAirborne || isSliding -> 0f
        isHoverboardActive -> sin(strideAngle * 0.5f) * 14f
        else -> strideSin * 13f
    }
    val verticalBouncePx = when {
        isAirborne -> 0f
        isSliding -> 30f
        isHoverboardActive -> -18f + sin(strideAngle) * 9f
        else -> -abs(strideSin) * 32f + strideCos * 7f
    }
    val cadenceRockDeg = when {
        isAirborne || isSliding -> 0f
        isHoverboardActive -> sin(strideAngle * 0.5f) * 6.5f
        else -> strideSin * 8.5f
    }
    val airTiltDeg = if (isAirborne) (laneTilt * 22f) else 0f
    val totalTiltDeg = (laneTilt * 18f + cadenceRockDeg + airTiltDeg * 0.35f).coerceIn(-28f, 28f)

    // True Disney/Arcade Squash & Stretch based on velocity + landing impact!
    val velocityStretch = if (isAirborne) (abs(verticalVelocity) * 0.022f).coerceIn(0f, 0.18f) else 0f
    val squashBoost = landingSquashNorm.coerceIn(0f, 1f) * 0.24f

    val scaleXAnim = when {
        isSliding -> 1.24f
        isAirborne -> (1.0f - velocityStretch * 0.65f).coerceIn(0.84f, 1.04f)
        else -> 1f + strideCos * 0.055f + squashBoost
    }
    val scaleYAnim = when {
        isSliding -> 0.52f
        isAirborne -> (1.0f + velocityStretch).coerceIn(0.96f, 1.18f)
        else -> (1f - strideCos * 0.055f - squashBoost * 0.85f).coerceIn(0.74f, 1.14f)
    }

    // Subtle zoom-out perspective as the runner leaps higher into the air!
    val airPerspectiveScale = 1f - (jumpArcNormalized * 0.06f)

    val charWidthDp = 154.dp
    val charHeightDp = 190.dp

    val effectiveAlpha = when {
        isHitFlashing -> 0.55f
        isInvulnerableBlink -> 0.42f
        else -> 1f
    }

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        Image(
            painter = painterResource(id = character.backRunnerDrawableRes()),
            contentDescription = character.titleAr,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(width = charWidthDp, height = charHeightDp)
                .offset {
                    IntOffset(
                        x = (centerX + strideShiftXPx - (charWidthDp.toPx() * 0.5f)).roundToInt(),
                        y = (footY - (charHeightDp.toPx() * 0.94f) + verticalBouncePx).roundToInt()
                    )
                }
                .graphicsLayer {
                    rotationZ = totalTiltDeg
                    scaleX = scaleXAnim * airPerspectiveScale
                    scaleY = scaleYAnim * airPerspectiveScale
                    alpha = effectiveAlpha
                }
        )
    }
}
