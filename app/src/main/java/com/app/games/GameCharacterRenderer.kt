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
    jumpArcNormalized: Float = 0f,
    isSliding: Boolean = false,
    combo: Int = 1
) {
    val s = scale * (size.width / 390f).coerceIn(0.8f, 1.45f)
    val strideSin = sin(runPhase * 6.28318f)
    val bounce = if (isSliding) 0f else abs(strideSin) * 14f * s

    val trailColor = when {
        isSliding -> Color(0xFF38BDF8)
        combo >= 4 -> Color(0xFFFACC15)
        character == GameCharacterId.FAHIM_SMART || character == GameCharacterId.SCIENCE_ASTRONAUT -> Color(0xFF00E5FF)
        character == GameCharacterId.ROYAL_GOLDEN_HERO || character == GameCharacterId.GENIUS_LAMP -> Color(0xFFFFD54F)
        else -> Color(0xFF38BDF8)
    }

    // 1. High-energy twin hover/sprint jet trails behind feet (blazing wide friction sparks when sliding!)
    val trailOpacity = if (jumpArcNormalized > 0.15f) 0.28f else if (isSliding) 0.88f else 0.62f
    for (leg in -1..1 step 2) {
        val legX = centerX + leg * (if (isSliding) 32f else 22f) * s
        val trailLen = (if (isSliding) 138f else (82f + (if (leg == -1) strideSin else -strideSin) * 26f + combo * 6f)) * s
        drawLine(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = trailOpacity * 0.8f),
                    trailColor.copy(alpha = trailOpacity),
                    trailColor.copy(alpha = 0.0f)
                ),
                startY = footY - 8f * s,
                endY = footY + trailLen
            ),
            start = Offset(legX, footY - 8f * s),
            end = Offset(legX + leg * 14f * s, footY + trailLen),
            strokeWidth = (if (isSliding) 16f else 11f) * s
        )
    }

    // 2. Realistic 3D ground contact shadow ellipse (shrinks & softens naturally with true jump height!)
    val jumpShadowShrink = (1f - jumpArcNormalized * 0.56f).coerceIn(0.36f, 1f)
    val shadowScale = (1f - (bounce / (48f * s))).coerceIn(0.72f, 1f) * jumpShadowShrink
    val shadowW = (if (isSliding) 138f else 112f) * s * shadowScale
    val shadowH = (if (isSliding) 38f else 32f) * s * shadowScale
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

    // 3. Rhythmic footstep dust puffs & slide friction sparks shooting backward
    val particleCount = if (isSliding) 12 else if (jumpArcNormalized > 0.1f) 4 else 8
    for (i in 0 until particleCount) {
        val pPhase = (runPhase * 2.5f + i * (1f / particleCount)) % 1f
        val spread = if (isSliding) 48f else 34f
        val px = centerX + sin(i * 2.3f + runPhase * 6.28f) * (spread * s)
        val py = footY + pPhase * (if (isSliding) 84f else 58f) * s
        val pAlpha = (1f - pPhase) * (if (isSliding) 0.92f else 0.78f)
        val pColor = if (isSliding && i % 2 == 0) Color(0xFFFEF08A) else trailColor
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
 * Renders the 3D Back-Facing Running Character with true AAA arcade squash-and-stretch physics:
 * - Dynamic sprinting stride cadence & lane-bank lean
 * - Jump upward stretch + apex hover tuck
 * - Fast-Drop vertical slam + landing touchdown squash spring
 * - Low aerodynamic slide dash crouch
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
    isInvulnerableBlink: Boolean = false
) {
    val strideAngle = runPhase * 6.283185f
    val strideSin = sin(strideAngle)
    val strideCos = cos(strideAngle * 2f)

    val isAirborne = jumpArcNormalized > 0.02f
    val verticalBouncePx = when {
        isAirborne -> 0f
        isSliding -> 30f
        else -> -abs(strideSin) * 26f
    }
    val cadenceRockDeg = if (isAirborne || isSliding) 0f else strideSin * 5.8f
    val airTiltDeg = if (isAirborne) (laneTilt * 22f) else 0f
    val totalTiltDeg = (laneTilt * 18f + cadenceRockDeg + airTiltDeg * 0.35f).coerceIn(-28f, 28f)

    // True Disney/Arcade Squash & Stretch based on velocity + landing impact!
    val velocityStretch = if (isAirborne) (abs(verticalVelocity) * 0.022f).coerceIn(0f, 0.18f) else 0f
    val squashBoost = landingSquashNorm.coerceIn(0f, 1f) * 0.24f

    val scaleXAnim = when {
        isSliding -> 1.24f
        isAirborne -> (1.0f - velocityStretch * 0.65f).coerceIn(0.84f, 1.04f)
        else -> 1f + strideCos * 0.038f + squashBoost
    }
    val scaleYAnim = when {
        isSliding -> 0.52f
        isAirborne -> (1.0f + velocityStretch).coerceIn(0.96f, 1.18f)
        else -> (1f - strideCos * 0.038f - squashBoost * 0.85f).coerceIn(0.74f, 1.12f)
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
                        x = (centerX - (charWidthDp.toPx() * 0.5f)).roundToInt(),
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
