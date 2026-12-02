package com.example.ui.screens.onboarding

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*

/**
 * Deep cosmic starry backdrop inspired by Astra AI's sleek onboarding aesthetic.
 */
@Composable
fun AstraCosmicBackground(
    accentColor: Color = Color(0xFF6366F1),
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "cosmic_stars")
    val twinkle by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "star_twinkle"
    )

    val starPositions = remember {
        listOf(
            Offset(0.12f, 0.08f) to 2.2f,
            Offset(0.31f, 0.16f) to 1.6f,
            Offset(0.78f, 0.11f) to 2.5f,
            Offset(0.88f, 0.24f) to 1.4f,
            Offset(0.18f, 0.34f) to 1.8f,
            Offset(0.66f, 0.31f) to 2.0f,
            Offset(0.45f, 0.48f) to 1.5f,
            Offset(0.84f, 0.54f) to 2.1f,
            Offset(0.11f, 0.65f) to 1.7f,
            Offset(0.73f, 0.72f) to 1.9f,
            Offset(0.28f, 0.84f) to 2.2f,
            Offset(0.91f, 0.88f) to 1.5f
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0B10))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Subtle ambient nebula glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.18f),
                        accentColor.copy(alpha = 0.04f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.24f),
                    radius = size.width * 0.72f
                ),
                radius = size.width * 0.72f,
                center = Offset(size.width * 0.5f, size.height * 0.24f)
            )
            // Twinkling cosmic dust dots
            starPositions.forEachIndexed { idx, (pos, radiusDp) ->
                val phaseAlpha = if (idx % 2 == 0) twinkle else (1.25f - twinkle).coerceIn(0.25f, 1f)
                drawCircle(
                    color = Color.White.copy(alpha = 0.38f * phaseAlpha),
                    radius = radiusDp.dp.toPx(),
                    center = Offset(size.width * pos.x, size.height * pos.y)
                )
            }
        }
        content()
    }
}

/**
 * Interactive Curved Ruler Age Picker (drag horizontally or tap +/-).
 */
@Composable
fun AstraCurvedRulerAgePicker(
    age: Int,
    onAgeChange: (Int) -> Unit,
    minAge: Int = 6,
    maxAge: Int = 35,
    modifier: Modifier = Modifier
) {
    var dragAccumulator by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Highlighted age display
        Text(
            text = "$age",
            fontSize = 68.sp,
            fontWeight = FontWeight.Black,
            color = Color.White,
            letterSpacing = (-1).sp
        )
        Surface(
            shape = RoundedCornerShape(50),
            color = Color(0xFF6366F1).copy(alpha = 0.22f),
            border = BorderStroke(1.dp, Color(0xFF818CF8).copy(alpha = 0.5f))
        ) {
            Text(
                text = "سنة",
                color = Color(0xFFC7D2FE),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Curved interactive ruler canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .testTag("age_curved_ruler")
                .pointerInput(age) {
                    detectHorizontalDragGestures(
                        onDragEnd = { dragAccumulator = 0f },
                        onHorizontalDrag = { _, dragAmount ->
                            dragAccumulator += dragAmount
                            val stepPx = 28f
                            if (abs(dragAccumulator) >= stepPx) {
                                val delta = -(dragAccumulator / stepPx).toInt()
                                dragAccumulator %= stepPx
                                val nextAge = (age + delta).coerceIn(minAge, maxAge)
                                if (nextAge != age) onAgeChange(nextAge)
                            }
                        }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val centerX = size.width / 2f
                val baseArcY = size.height * 0.72f
                val arcRadius = size.width * 1.15f

                // Draw curved track
                drawArc(
                    color = Color.White.copy(alpha = 0.14f),
                    startAngle = 215f,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = Offset(centerX - arcRadius, baseArcY - arcRadius * 0.12f),
                    size = Size(arcRadius * 2f, arcRadius * 2f),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )

                // Draw tick marks around current age
                val visibleSpan = 10
                for (offset in -visibleSpan..visibleSpan) {
                    val tickAge = age + offset
                    if (tickAge in minAge..maxAge) {
                        val norm = offset.toFloat() / visibleSpan.toFloat()
                        val x = centerX + norm * (size.width * 0.44f)
                        val curveDrop = (norm * norm) * 30.dp.toPx()
                        val isCenter = offset == 0
                        val isMajor = tickAge % 5 == 0
                        val tickHeight = when {
                            isCenter -> 42.dp.toPx()
                            isMajor -> 26.dp.toPx()
                            else -> 15.dp.toPx()
                        }
                        val alpha = (1f - abs(norm) * 0.72f).coerceIn(0.15f, 1f)
                        val tickColor = if (isCenter) Color(0xFF818CF8) else Color.White.copy(alpha = alpha * 0.75f)
                        drawLine(
                            color = tickColor,
                            start = Offset(x, 22.dp.toPx() + curveDrop),
                            end = Offset(x, 22.dp.toPx() + curveDrop + tickHeight),
                            strokeWidth = if (isCenter) 4.dp.toPx() else if (isMajor) 2.5.dp.toPx() else 1.5.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Accessible +/- quick controls (48dp touch targets)
        Row(
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalIconButton(
                onClick = { if (age > minAge) onAgeChange(age - 1) },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("age_decrease_btn"),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = Color(0xFF1A1D29),
                    contentColor = Color.White
                )
            ) {
                Text("-", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                text = "اسحب المسطرة يميناً أو يساراً",
                color = Color(0xFF94A3B8),
                fontSize = 12.sp
            )
            FilledTonalIconButton(
                onClick = { if (age < maxAge) onAgeChange(age + 1) },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("age_increase_btn"),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = Color(0xFF1A1D29),
                    contentColor = Color.White
                )
            ) {
                Text("+", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * Animated Exam Stress Emoji Canvas (0 = calm green/blue -> 100 = panicked coral/red).
 */
@Composable
fun AstraStressEmojiCanvas(
    stressLevel: Int,
    modifier: Modifier = Modifier
) {
    val norm by animateFloatAsState(
        targetValue = (stressLevel.coerceIn(0, 100) / 100f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "stress_norm"
    )
    val faceColor = lerpColor(
        Color(0xFF34D399),
        lerpColor(Color(0xFFFBBF24), Color(0xFFEF4444), ((norm - 0.35f) / 0.65f).coerceIn(0f, 1f)),
        (norm * 1.4f).coerceIn(0f, 1f)
    )

    Canvas(modifier = modifier.size(136.dp)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = size.minDimension * 0.42f

        // Outer aura glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(faceColor.copy(alpha = 0.35f), Color.Transparent),
                center = Offset(cx, cy),
                radius = radius * 1.38f
            ),
            radius = radius * 1.38f,
            center = Offset(cx, cy)
        )

        // Face body
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(faceColor, faceColor.copy(alpha = 0.82f)),
                start = Offset(cx - radius, cy - radius),
                end = Offset(cx + radius, cy + radius)
            ),
            radius = radius,
            center = Offset(cx, cy)
        )

        val eyeY = cy - radius * 0.14f
        val eyeOffsetX = radius * 0.32f
        val eyeRadius = radius * (0.09f + norm * 0.04f)

        // Eyes
        drawCircle(Color(0xFF0F172A), radius = eyeRadius, center = Offset(cx - eyeOffsetX, eyeY))
        drawCircle(Color(0xFF0F172A), radius = eyeRadius, center = Offset(cx + eyeOffsetX, eyeY))
        // Eye highlights
        drawCircle(Color.White, radius = eyeRadius * 0.35f, center = Offset(cx - eyeOffsetX - eyeRadius * 0.25f, eyeY - eyeRadius * 0.25f))
        drawCircle(Color.White, radius = eyeRadius * 0.35f, center = Offset(cx + eyeOffsetX - eyeRadius * 0.25f, eyeY - eyeRadius * 0.25f))

        // Eyebrows tilt with stress
        val browLift = (norm - 0.3f) * radius * 0.22f
        drawLine(
            color = Color(0xFF0F172A),
            start = Offset(cx - eyeOffsetX - radius * 0.16f, eyeY - radius * 0.24f + browLift),
            end = Offset(cx - eyeOffsetX + radius * 0.14f, eyeY - radius * 0.28f - browLift * 0.6f),
            strokeWidth = 4.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color(0xFF0F172A),
            start = Offset(cx + eyeOffsetX - radius * 0.14f, eyeY - radius * 0.28f - browLift * 0.6f),
            end = Offset(cx + eyeOffsetX + radius * 0.16f, eyeY - radius * 0.24f + browLift),
            strokeWidth = 4.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Mouth morphing from gentle smile (0) to wavy worried frown (1)
        val mouthPath = Path()
        val mouthY = cy + radius * 0.28f
        val mouthHalfW = radius * 0.30f
        val curveOffset = (0.35f - norm) * radius * 0.38f
        mouthPath.moveTo(cx - mouthHalfW, mouthY)
        mouthPath.quadraticTo(cx, mouthY + curveOffset, cx + mouthHalfW, mouthY)
        drawPath(
            path = mouthPath,
            color = Color(0xFF0F172A),
            style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
        )

        // Sweat drop when stress >= 55
        if (norm > 0.55f) {
            val dropAlpha = ((norm - 0.55f) / 0.45f).coerceIn(0f, 1f)
            val dropX = cx + radius * 0.66f
            val dropY = cy - radius * 0.38f
            val dropPath = Path().apply {
                moveTo(dropX, dropY - 12.dp.toPx())
                quadraticTo(dropX + 9.dp.toPx(), dropY + 2.dp.toPx(), dropX, dropY + 10.dp.toPx())
                quadraticTo(dropX - 9.dp.toPx(), dropY + 2.dp.toPx(), dropX, dropY - 12.dp.toPx())
                close()
            }
            drawPath(dropPath, color = Color(0xFF38BDF8).copy(alpha = dropAlpha))
        }
    }
}

private fun lerpColor(start: Color, end: Color, fraction: Float): Color {
    val f = fraction.coerceIn(0f, 1f)
    return Color(
        red = start.red + (end.red - start.red) * f,
        green = start.green + (end.green - start.green) * f,
        blue = start.blue + (end.blue - start.blue) * f,
        alpha = start.alpha + (end.alpha - start.alpha) * f
    )
}

/**
 * Interactive Swipe-to-Commit bar ("اسحب للالتزام") with golden sunburst celebration ("تم تثبيت الهدف").
 */
@Composable
fun AstraSwipeToCommitControl(
    dailyMinutes: Int,
    isCommitted: Boolean,
    onCommitted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    var trackWidthPx by remember { mutableFloatStateOf(0f) }
    val thumbSizePx = with(density) { 54.dp.toPx() }
    var dragOffsetPx by remember(isCommitted) { mutableFloatStateOf(0f) }

    val glowScale by rememberInfiniteTransition(label = "sunburst").animateFloat(
        initialValue = 0.94f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse),
        label = "glow_scale"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (isCommitted) {
            // Golden Sunburst Commitment Dial
            Box(
                modifier = Modifier
                    .size(164.dp)
                    .testTag("commitment_locked_dial"),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val outerR = size.minDimension * 0.48f * glowScale
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFFF59E0B).copy(alpha = 0.45f), Color.Transparent),
                            center = c,
                            radius = outerR
                        ),
                        radius = outerR,
                        center = c
                    )
                    // Sunburst rays
                    for (i in 0 until 12) {
                        val angle = Math.toRadians(i * 30.0)
                        val r1 = size.minDimension * 0.34f
                        val r2 = size.minDimension * 0.45f
                        drawLine(
                            color = Color(0xFFFBBF24).copy(alpha = 0.7f),
                            start = Offset(c.x + (cos(angle) * r1).toFloat(), c.y + (sin(angle) * r1).toFloat()),
                            end = Offset(c.x + (cos(angle) * r2).toFloat(), c.y + (sin(angle) * r2).toFloat()),
                            strokeWidth = 3.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                    drawCircle(
                        color = Color(0xFF1E1B2E),
                        radius = size.minDimension * 0.31f,
                        center = c
                    )
                    drawCircle(
                        color = Color(0xFFFBBF24),
                        radius = size.minDimension * 0.31f,
                        center = c,
                        style = Stroke(width = 3.dp.toPx())
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "تم تثبيت الهدف",
                        tint = Color(0xFFFBBF24),
                        modifier = Modifier.size(30.dp)
                    )
                    Text(
                        text = "$dailyMinutes د",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "تم تثبيت الهدف",
                        color = Color(0xFFFDE68A),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        } else {
            // Swipe track (also supports tap for accessibility)
            val maxDrag = (trackWidthPx - thumbSizePx - with(density) { 12.dp.toPx() }).coerceAtLeast(1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .background(Color(0xFF181B26))
                    .onSizeChanged { trackWidthPx = it.width.toFloat() }
                    .clickable { onCommitted() }
                    .testTag("swipe_to_commit_track"),
                contentAlignment = Alignment.CenterStart
            ) {
                val progress = (abs(dragOffsetPx) / maxDrag).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(fraction = (0.18f + progress * 0.82f).coerceIn(0.18f, 1f))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF4F46E5), Color(0xFFF59E0B))
                            )
                        )
                )

                Text(
                    text = "اسحب للالتزام بـ $dailyMinutes دقيقة يومياً ←",
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Box(
                    modifier = Modifier
                        .padding(horizontal = 5.dp)
                        .offset { IntOffset(dragOffsetPx.roundToInt(), 0) }
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .pointerInput(maxDrag) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    if (abs(dragOffsetPx) >= maxDrag * 0.55f) {
                                        onCommitted()
                                    } else {
                                        dragOffsetPx = 0f
                                    }
                                },
                                onHorizontalDrag = { _, dragAmount ->
                                    val next = dragOffsetPx + dragAmount
                                    // Support both RTL (negative) and LTR (positive) swipe
                                    dragOffsetPx = next.coerceIn(-maxDrag, maxDrag)
                                    if (abs(dragOffsetPx) >= maxDrag * 0.82f) {
                                        onCommitted()
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "اسحب للالتزام",
                        tint = Color(0xFF0F172A),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

/**
 * Interactive Sun-Arc Preferred Study Time visualization.
 */
@Composable
fun AstraSunArcTimePicker(
    selectedSlot: AstraTimeSlotOption,
    modifier: Modifier = Modifier
) {
    val sunProgress by animateFloatAsState(
        targetValue = selectedSlot.sunProgress,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "sun_arc_progress"
    )
    val isNight = sunProgress > 0.8f
    val orbColor = when {
        sunProgress < 0.25f -> Color(0xFFFB923C)
        sunProgress < 0.6f -> Color(0xFFFACC15)
        sunProgress < 0.82f -> Color(0xFFF97316)
        else -> Color(0xFFA5B4FC)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(148.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val paddingX = 28.dp.toPx()
            val arcWidth = size.width - paddingX * 2f
            val horizonY = size.height * 0.84f
            val arcHeight = size.height * 0.65f

            // Horizon line
            drawLine(
                color = Color.White.copy(alpha = 0.16f),
                start = Offset(paddingX * 0.5f, horizonY),
                end = Offset(size.width - paddingX * 0.5f, horizonY),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Dashed trajectory arc
            drawArc(
                color = orbColor.copy(alpha = 0.45f),
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(paddingX, horizonY - arcHeight),
                size = Size(arcWidth, arcHeight * 2f),
                style = Stroke(
                    width = 3.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                )
            )

            // Position of Sun / Moon orb along semicircle
            val angleRad = Math.PI * (1.0 - sunProgress.toDouble())
            val cx = paddingX + arcWidth / 2f + (cos(angleRad) * (arcWidth / 2f)).toFloat()
            val cy = horizonY - (sin(angleRad) * arcHeight).toFloat()

            // Glow halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(orbColor.copy(alpha = 0.55f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = 36.dp.toPx()
                ),
                radius = 36.dp.toPx(),
                center = Offset(cx, cy)
            )

            // Orb
            drawCircle(
                color = orbColor,
                radius = 16.dp.toPx(),
                center = Offset(cx, cy)
            )

            // Crescent cutout for late night moon
            if (isNight) {
                drawCircle(
                    color = Color(0xFF0A0B10),
                    radius = 12.dp.toPx(),
                    center = Offset(cx + 6.dp.toPx(), cy - 4.dp.toPx())
                )
            }
        }
    }
}

/**
 * Custom Astra Space-Tutor Character matching the sleek cosmic astronaut style
 * with dynamic suit accents for Sally, Neil, and Buzz + live TTS trigger.
 */
@Composable
fun AstraTutorSpaceCharacter(
    persona: AstraTutorPersona,
    isSpeaking: Boolean,
    onSpeakSample: () -> Unit,
    modifier: Modifier = Modifier
) {
    val floatAnim by rememberInfiniteTransition(label = "astro_float").animateFloat(
        initialValue = -6f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "float_y"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(188.dp)
                .offset(y = floatAnim.dp)
                .clickable { onSpeakSample() }
                .testTag("tutor_avatar_speak_btn"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val accent = persona.accentColor

                // Ambient cosmic halo behind astronaut
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = if (isSpeaking) 0.48f else 0.28f),
                            Color.Transparent
                        ),
                        center = Offset(cx, cy - 8.dp.toPx()),
                        radius = size.minDimension * 0.48f
                    ),
                    radius = size.minDimension * 0.48f,
                    center = Offset(cx, cy - 8.dp.toPx())
                )

                // Legs
                drawRoundRect(
                    color = Color(0xFF2B3245),
                    topLeft = Offset(cx - 28.dp.toPx(), cy + 36.dp.toPx()),
                    size = Size(22.dp.toPx(), 34.dp.toPx()),
                    cornerRadius = CornerRadius(10.dp.toPx())
                )
                drawRoundRect(
                    color = Color(0xFF2B3245),
                    topLeft = Offset(cx + 6.dp.toPx(), cy + 36.dp.toPx()),
                    size = Size(22.dp.toPx(), 34.dp.toPx()),
                    cornerRadius = CornerRadius(10.dp.toPx())
                )
                // Boots with accent stripe
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(cx - 30.dp.toPx(), cy + 62.dp.toPx()),
                    size = Size(26.dp.toPx(), 12.dp.toPx()),
                    cornerRadius = CornerRadius(6.dp.toPx())
                )
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(cx + 4.dp.toPx(), cy + 62.dp.toPx()),
                    size = Size(26.dp.toPx(), 12.dp.toPx()),
                    cornerRadius = CornerRadius(6.dp.toPx())
                )

                // Arms
                drawRoundRect(
                    color = Color(0xFF333B52),
                    topLeft = Offset(cx - 50.dp.toPx(), cy - 6.dp.toPx()),
                    size = Size(20.dp.toPx(), 42.dp.toPx()),
                    cornerRadius = CornerRadius(10.dp.toPx())
                )
                drawRoundRect(
                    color = Color(0xFF333B52),
                    topLeft = Offset(cx + 30.dp.toPx(), cy - 6.dp.toPx()),
                    size = Size(20.dp.toPx(), 42.dp.toPx()),
                    cornerRadius = CornerRadius(10.dp.toPx())
                )

                // Torso suit
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFF3E4863), Color(0xFF23293A))
                    ),
                    topLeft = Offset(cx - 34.dp.toPx(), cy - 12.dp.toPx()),
                    size = Size(68.dp.toPx(), 54.dp.toPx()),
                    cornerRadius = CornerRadius(18.dp.toPx())
                )
                // Chest control module
                drawRoundRect(
                    color = Color(0xFFCBD5E1),
                    topLeft = Offset(cx - 18.dp.toPx(), cy + 2.dp.toPx()),
                    size = Size(36.dp.toPx(), 24.dp.toPx()),
                    cornerRadius = CornerRadius(6.dp.toPx())
                )
                drawCircle(accent, radius = 4.5.dp.toPx(), center = Offset(cx - 8.dp.toPx(), cy + 14.dp.toPx()))
                drawCircle(Color(0xFF0F172A), radius = 3.5.dp.toPx(), center = Offset(cx + 8.dp.toPx(), cy + 10.dp.toPx()))
                drawCircle(Color(0xFF0F172A), radius = 3.5.dp.toPx(), center = Offset(cx + 8.dp.toPx(), cy + 19.dp.toPx()))

                // Helmet outer shell
                drawCircle(
                    brush = Brush.linearGradient(
                        listOf(Color(0xFF475569), Color(0xFF1E293B))
                    ),
                    radius = 40.dp.toPx(),
                    center = Offset(cx, cy - 42.dp.toPx())
                )
                // Helmet side ear pods
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(cx - 46.dp.toPx(), cy - 52.dp.toPx()),
                    size = Size(9.dp.toPx(), 20.dp.toPx()),
                    cornerRadius = CornerRadius(4.dp.toPx())
                )
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(cx + 37.dp.toPx(), cy - 52.dp.toPx()),
                    size = Size(9.dp.toPx(), 20.dp.toPx()),
                    cornerRadius = CornerRadius(4.dp.toPx())
                )
                // Glossy dark visor
                drawRoundRect(
                    brush = Brush.linearGradient(
                        listOf(Color(0xFF090D18), Color(0xFF172038))
                    ),
                    topLeft = Offset(cx - 29.dp.toPx(), cy - 64.dp.toPx()),
                    size = Size(58.dp.toPx(), 42.dp.toPx()),
                    cornerRadius = CornerRadius(19.dp.toPx())
                )
                // Visor specular reflection arc
                drawArc(
                    color = Color.White.copy(alpha = 0.55f),
                    startAngle = 205f,
                    sweepAngle = 55f,
                    useCenter = false,
                    topLeft = Offset(cx - 24.dp.toPx(), cy - 60.dp.toPx()),
                    size = Size(48.dp.toPx(), 32.dp.toPx()),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
                // Voice wave indicator inside visor when speaking
                if (isSpeaking) {
                    for (bar in -2..2) {
                        val barH = if (bar == 0) 14.dp.toPx() else if (abs(bar) == 1) 10.dp.toPx() else 6.dp.toPx()
                        drawLine(
                            color = accent,
                            start = Offset(cx + bar * 7.dp.toPx(), cy - 43.dp.toPx() - barH / 2f),
                            end = Offset(cx + bar * 7.dp.toPx(), cy - 43.dp.toPx() + barH / 2f),
                            strokeWidth = 3.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = persona.nameAr,
            fontSize = 26.sp,
            fontWeight = FontWeight.Black,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = persona.taglineAr,
            fontSize = 14.sp,
            color = Color(0xFF94A3B8),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(14.dp))

        OutlinedButton(
            onClick = onSpeakSample,
            shape = RoundedCornerShape(50),
            border = BorderStroke(1.dp, persona.accentColor.copy(alpha = 0.6f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("play_tutor_voice_btn")
        ) {
            Icon(
                imageVector = Icons.Default.VolumeUp,
                contentDescription = "استمع لصوت المعلم",
                tint = persona.accentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isSpeaking) "جارٍ التحدث..." else "اسمع صوت ${persona.nameAr}",
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * Circular Country Flag Badge for the "خطة دراسية — نجهّز خطتك الدراسية..." loading screen.
 */
@Composable
fun AstraCircularFlagBadge(
    countryId: String,
    flagEmoji: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(84.dp)
            .clip(CircleShape)
            .background(Color(0xFF181C29)),
        contentAlignment = Alignment.Center
    ) {
        if (countryId == "EG") {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val h = size.height / 3f
                drawRect(Color(0xFFCE1126), topLeft = Offset.Zero, size = Size(size.width, h))
                drawRect(Color.White, topLeft = Offset(0f, h), size = Size(size.width, h))
                drawRect(Color(0xFF111827), topLeft = Offset(0f, h * 2f), size = Size(size.width, h))
                // Golden Eagle emblem
                drawCircle(
                    color = Color(0xFFC09300),
                    radius = size.minDimension * 0.11f,
                    center = Offset(size.width / 2f, size.height / 2f)
                )
            }
        } else {
            Text(text = flagEmoji, fontSize = 42.sp)
        }
    }
}
