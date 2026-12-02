package com.example.ui.screens.islamic.tasbeeh

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class BokehSpec(
    val nx: Float,
    val ny: Float,
    val nr: Float,
    val alpha: Float,
    val driftSpeed: Float,
    val phaseOffset: Float,
    val isRing: Boolean = false
)

private val BOKEH_ORBS = listOf(
    BokehSpec(0.10f, 0.14f, 0.22f, 0.13f, 0.7f, 0.0f),
    BokehSpec(0.86f, 0.12f, 0.24f, 0.11f, 0.6f, 1.1f),
    BokehSpec(0.24f, 0.34f, 0.17f, 0.12f, 0.9f, 2.2f, isRing = true),
    BokehSpec(0.76f, 0.28f, 0.19f, 0.10f, 0.8f, 3.0f),
    BokehSpec(0.14f, 0.62f, 0.23f, 0.15f, 0.7f, 4.1f),
    BokehSpec(0.88f, 0.56f, 0.20f, 0.12f, 0.85f, 5.2f),
    BokehSpec(0.32f, 0.72f, 0.14f, 0.13f, 1.1f, 1.7f, isRing = true),
    BokehSpec(0.72f, 0.78f, 0.18f, 0.11f, 0.75f, 2.9f),
    BokehSpec(0.52f, 0.45f, 0.28f, 0.14f, 0.55f, 0.5f),
    BokehSpec(0.06f, 0.42f, 0.12f, 0.16f, 1.0f, 3.7f),
    BokehSpec(0.94f, 0.38f, 0.11f, 0.14f, 1.2f, 4.8f, isRing = true),
    BokehSpec(0.58f, 0.18f, 0.13f, 0.09f, 0.95f, 2.4f),
    BokehSpec(0.42f, 0.88f, 0.16f, 0.09f, 0.8f, 5.9f)
)

internal fun DrawScope.drawTasbeehAtmosphere(
    bgTop: Color,
    bgMid: Color,
    bgBottom: Color,
    bokehPrimary: Color,
    bokehSecondary: Color,
    ambientPhase: Float,
    lightIntensity: Float,
    focalCenter: Offset
) {
    val w = size.width
    val h = size.height

    // 1. Deep atmospheric vertical gradient
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(bgTop, bgMid, bgBottom),
            startY = 0f,
            endY = h
        )
    )

    // 2. Soft centered radial glow behind focal zone
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                bokehPrimary.copy(alpha = 0.22f + lightIntensity * 0.24f),
                bokehSecondary.copy(alpha = 0.08f + lightIntensity * 0.10f),
                Color.Transparent
            ),
            center = Offset(focalCenter.x, focalCenter.y * 0.96f),
            radius = w * (0.85f + lightIntensity * 0.35f)
        ),
        radius = w * (0.85f + lightIntensity * 0.35f),
        center = Offset(focalCenter.x, focalCenter.y * 0.96f)
    )

    // 3. Drifting multi-layered cinematic bokeh spheres
    val twoPi = (2.0 * PI).toFloat()
    BOKEH_ORBS.forEachIndexed { idx, spec ->
        val angle = ambientPhase * twoPi * spec.driftSpeed + spec.phaseOffset
        val bx = w * spec.nx + cos(angle) * w * 0.028f
        val by = h * spec.ny + sin(angle * 0.85f) * h * 0.018f
        val radius = (w * spec.nr) * (0.94f + 0.08f * sin(angle * 1.3f))
        val orbColor = if (idx % 2 == 0) bokehPrimary else bokehSecondary
        val alphaBoost = spec.alpha * (1f + lightIntensity * 0.45f)

        if (spec.isRing) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        orbColor.copy(alpha = alphaBoost * 0.35f),
                        orbColor.copy(alpha = alphaBoost * 0.85f),
                        Color.Transparent
                    ),
                    center = Offset(bx, by),
                    radius = radius
                ),
                radius = radius,
                center = Offset(bx, by)
            )
            drawCircle(
                color = orbColor.copy(alpha = alphaBoost * 0.45f),
                radius = radius * 0.86f,
                center = Offset(bx, by),
                style = Stroke(width = 1.6.dp.toPx())
            )
        } else {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        orbColor.copy(alpha = alphaBoost),
                        orbColor.copy(alpha = alphaBoost * 0.45f),
                        Color.Transparent
                    ),
                    center = Offset(bx, by),
                    radius = radius
                ),
                radius = radius,
                center = Offset(bx, by)
            )
        }
    }
}

internal fun DrawScope.drawHundredthSunbeams(
    origin: Offset,
    celebrationProgress: Float,
    ambientPhase: Float
) {
    if (celebrationProgress <= 0.01f) return
    val maxRayLen = size.height * 0.95f
    val rayCount = 14
    val baseRotation = ambientPhase * 2f * PI.toFloat() * 0.12f

    for (i in 0 until rayCount) {
        val theta = baseRotation + (i.toFloat() / rayCount) * 2f * PI.toFloat()
        val halfSpread = if (i % 2 == 0) 0.085f else 0.048f
        val rayLen = maxRayLen * (0.78f + 0.22f * sin(ambientPhase * 6.28f + i)) * celebrationProgress

        val pLeft = Offset(
            origin.x + cos(theta - halfSpread) * rayLen,
            origin.y + sin(theta - halfSpread) * rayLen
        )
        val pRight = Offset(
            origin.x + cos(theta + halfSpread) * rayLen,
            origin.y + sin(theta + halfSpread) * rayLen
        )
        val rayPath = Path().apply {
            moveTo(origin.x, origin.y)
            lineTo(pLeft.x, pLeft.y)
            lineTo(pRight.x, pRight.y)
            close()
        }
        val rayAlpha = (if (i % 2 == 0) 0.24f else 0.14f) * celebrationProgress
        drawPath(
            path = rayPath,
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFFFF8D6).copy(alpha = rayAlpha * 1.4f),
                    Color(0xFFFDE073).copy(alpha = rayAlpha * 0.7f),
                    Color.Transparent
                ),
                center = origin,
                radius = rayLen.coerceAtLeast(10f)
            )
        )
    }

    // Intense blinding golden-white core flare
    val coreRadius = (size.width * 0.36f) * celebrationProgress
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.95f * celebrationProgress),
                Color(0xFFFFEE9C).copy(alpha = 0.65f * celebrationProgress),
                Color(0xFFF5C142).copy(alpha = 0.22f * celebrationProgress),
                Color.Transparent
            ),
            center = origin,
            radius = coreRadius.coerceAtLeast(10f)
        ),
        radius = coreRadius.coerceAtLeast(10f),
        center = origin
    )
}

/**
 * Evaluates a point along the iconic J-curve Tasbih strand:
 * Diagonal line entering from top-right -> smooth corner bend -> straight vertical drop into focal ring.
 */
internal fun evaluateTasbihStrandPoint(
    s: Float, // 0f = focal bead bottom, 1f = top-right edge
    focalCenter: Offset,
    bendCenter: Offset,
    topRightEdge: Offset
): Offset {
    val verticalFraction = 0.22f
    val bendFraction = 0.14f
    val bendEnd = verticalFraction + bendFraction

    val verticalTop = Offset(focalCenter.x, bendCenter.y + (focalCenter.y - bendCenter.y) * 0.28f)
    val diagStart = Offset(
        bendCenter.x + (topRightEdge.x - bendCenter.x) * 0.12f,
        bendCenter.y + (topRightEdge.y - bendCenter.y) * 0.12f
    )

    return when {
        s <= verticalFraction -> {
            val t = (s / verticalFraction).coerceIn(0f, 1f)
            Offset(
                x = focalCenter.x,
                y = focalCenter.y + (verticalTop.y - focalCenter.y) * t
            )
        }
        s <= bendEnd -> {
            val t = ((s - verticalFraction) / bendFraction).coerceIn(0f, 1f)
            val u = 1f - t
            Offset(
                x = u * u * verticalTop.x + 2f * u * t * bendCenter.x + t * t * diagStart.x,
                y = u * u * verticalTop.y + 2f * u * t * bendCenter.y + t * t * diagStart.y
            )
        }
        else -> {
            val t = ((s - bendEnd) / (1f - bendEnd)).coerceIn(0f, 1f)
            Offset(
                x = diagStart.x + (topRightEdge.x - diagStart.x) * t,
                y = diagStart.y + (topRightEdge.y - diagStart.y) * t
            )
        }
    }
}

internal fun DrawScope.drawTasbeehStrandAndBeads(
    focalCenter: Offset,
    bendCenter: Offset,
    topRightEdge: Offset,
    currentMaterial: TasbeehBeadMaterial,
    previousMaterial: TasbeehBeadMaterial,
    materialWaveProgress: Float,
    slideProgress: Float,
    rippleProgress: Float,
    cycleCount: Int,
    ambientPhase: Float,
    celebrationProgress: Float
) {
    val beadRadius = (size.width * 0.056f).coerceIn(17.dp.toPx(), 24.dp.toPx())
    val activeRadius = beadRadius * 1.12f

    // 1. Braided golden-champagne cord passing along the full J-curve
    val cordPath = Path()
    val steps = 48
    for (i in 0..steps) {
        val s = i.toFloat() / steps
        val pt = evaluateTasbihStrandPoint(s, focalCenter, bendCenter, topRightEdge)
        if (i == 0) cordPath.moveTo(pt.x, pt.y) else cordPath.lineTo(pt.x, pt.y)
    }

    val cordColor = if (celebrationProgress > 0.05f) {
        lerp(Color(0xFFD6B56A), Color(0xFFFFF5CC), celebrationProgress)
    } else {
        Color(0xFFD6B56A)
    }

    // Subtle shadow behind cord
    drawPath(
        path = cordPath,
        color = Color.Black.copy(alpha = 0.35f),
        style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
    )
    drawPath(
        path = cordPath,
        color = cordColor.copy(alpha = 0.85f),
        style = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round)
    )

    // 2. Vertical subtle light shaft below focal bead toward the platter
    if (celebrationProgress < 0.9f) {
        val shaftAlpha = (0.14f + rippleProgress * 0.22f) * (1f - celebrationProgress)
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    currentMaterial.ambientGlow.copy(alpha = shaftAlpha),
                    Color.Transparent
                ),
                startY = focalCenter.y + activeRadius * 0.8f,
                endY = focalCenter.y + size.height * 0.14f
            ),
            topLeft = Offset(focalCenter.x - activeRadius * 0.45f, focalCenter.y + activeRadius * 0.8f),
            size = Size(activeRadius * 0.9f, size.height * 0.14f)
        )
    }

    // 3. Expanding luminous shockwave ring when a bead drops into the focal ring
    if (rippleProgress > 0.01f && rippleProgress < 0.99f) {
        val easeOut = 1f - (1f - rippleProgress) * (1f - rippleProgress)
        val waveRadius = activeRadius * (1.25f + easeOut * 1.95f)
        val waveAlpha = (1f - rippleProgress) * 0.72f
        drawCircle(
            color = currentMaterial.highlightColor.copy(alpha = waveAlpha),
            radius = waveRadius,
            center = focalCenter,
            style = Stroke(width = (3.2f * (1f - rippleProgress) + 0.8f).dp.toPx())
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    currentMaterial.ambientGlow.copy(alpha = waveAlpha * 0.42f),
                    Color.Transparent
                ),
                center = focalCenter,
                radius = waveRadius
            ),
            radius = waveRadius,
            center = focalCenter
        )
    }

    // 4. Slender golden/silver metallic targeting ring encircling the focal bead
    val ringRadius = activeRadius * 1.46f
    drawCircle(
        color = Color(0xFFF3D999).copy(alpha = 0.42f + celebrationProgress * 0.45f),
        radius = ringRadius,
        center = focalCenter,
        style = Stroke(width = 1.6.dp.toPx())
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.18f),
        radius = ringRadius + 3.dp.toPx(),
        center = focalCenter,
        style = Stroke(width = 0.8.dp.toPx())
    )

    // 5. Render the upper diagonal beads + sliding drop bead + focal bead
    // Strand slots: slot 0 is focal bead (s = 0.0), slot 1..10 sit along bend & diagonal (s = 0.30..1.04)
    val upperSlotCount = 10
    val firstUpperS = 0.31f
    val slotSpacing = 0.078f

    // Determine if the Imam Tassel divider is visible along the diagonal strand (appears every 11 counts)
    val mod11 = cycleCount % 11
    val tasselVisible = celebrationProgress < 0.05f && mod11 in 5..10
    val tasselSlotIndex = if (tasselVisible) (11 - mod11) + 2 else -1

    // Draw upper beads back-to-front (from top-right edge down to the bend)
    for (slot in upperSlotCount downTo 1) {
        val rawS = firstUpperS + (slot - 1) * slotSpacing
        // During tap animation, beads slide smoothly down by 1 slot spacing
        val animatedS = rawS - slideProgress * slotSpacing
        if (animatedS > 1.06f) continue

        val pt = evaluateTasbihStrandPoint(animatedS.coerceIn(0f, 1.05f), focalCenter, bendCenter, topRightEdge)
        val beadMat = resolveWaveMaterial(
            slot = slot,
            current = currentMaterial,
            previous = previousMaterial,
            waveProgress = materialWaveProgress,
            celebrationProgress = celebrationProgress
        )

        // Subtle perspective scale (beads near top-right are slightly smaller)
        val scale = (1.0f - (slot - 1) * 0.024f).coerceIn(0.76f, 1.02f)
        val r = beadRadius * scale

        if (slot == tasselSlotIndex) {
            drawSwingingTassel(
                anchor = pt,
                material = beadMat,
                swayPhase = ambientPhase,
                slideImpulse = slideProgress,
                beadRadius = r
            )
        } else {
            drawDetailed3DBead(
                center = pt,
                radius = r,
                material = beadMat,
                isFocal = false,
                cordColor = cordColor,
                shimmerBoost = computeWaveShimmer(slot, materialWaveProgress)
            )
        }
    }

    // 6. The bead actively dropping vertically from the corner bend into the focal ring!
    val dropS = (firstUpperS * (1f - slideProgress)).coerceIn(0f, firstUpperS)
    val dropPt = evaluateTasbihStrandPoint(dropS, focalCenter, bendCenter, topRightEdge)
    val focalMat = if (celebrationProgress > 0.2f) HUNDREDTH_LIGHT_MATERIAL else currentMaterial

    if (slideProgress > 0.02f && slideProgress < 0.98f) {
        // Outgoing previous focal bead fading/gliding slightly down into energy
        val fadeOutAlpha = (1f - slideProgress * 1.35f).coerceIn(0f, 1f)
        if (fadeOutAlpha > 0.02f) {
            val outCenter = Offset(focalCenter.x, focalCenter.y + slideProgress * activeRadius * 0.55f)
            drawDetailed3DBead(
                center = outCenter,
                radius = activeRadius * (1f - slideProgress * 0.14f),
                material = previousMaterial,
                isFocal = true,
                cordColor = cordColor,
                alphaScale = fadeOutAlpha,
                shimmerBoost = 0.25f
            )
        }
        // Incoming bead dropping smoothly along vertical cord
        val dropRadius = beadRadius + (activeRadius - beadRadius) * slideProgress
        drawDetailed3DBead(
            center = dropPt,
            radius = dropRadius,
            material = focalMat,
            isFocal = true,
            cordColor = cordColor,
            shimmerBoost = slideProgress * 0.45f
        )
    } else {
        // Resting focal bead centered cleanly inside the metallic targeting ring
        drawDetailed3DBead(
            center = focalCenter,
            radius = activeRadius * (1f + celebrationProgress * 0.16f),
            material = focalMat,
            isFocal = true,
            cordColor = cordColor,
            shimmerBoost = celebrationProgress * 0.8f
        )
    }
}

private fun resolveWaveMaterial(
    slot: Int,
    current: TasbeehBeadMaterial,
    previous: TasbeehBeadMaterial,
    waveProgress: Float,
    celebrationProgress: Float
): TasbeehBeadMaterial {
    if (celebrationProgress > 0.25f) return HUNDREDTH_LIGHT_MATERIAL
    if (waveProgress >= 0.99f) return current
    val threshold = (slot.toFloat() / 11f)
    return if (waveProgress >= threshold) current else previous
}

private fun computeWaveShimmer(slot: Int, waveProgress: Float): Float {
    if (waveProgress >= 0.99f || waveProgress <= 0.01f) return 0f
    val threshold = slot.toFloat() / 11f
    val dist = kotlin.math.abs(waveProgress - threshold)
    return (1f - (dist / 0.14f)).coerceIn(0f, 1f)
}

private fun DrawScope.drawSwingingTassel(
    anchor: Offset,
    material: TasbeehBeadMaterial,
    swayPhase: Float,
    slideImpulse: Float,
    beadRadius: Float
) {
    val swayAngle = sin(swayPhase * 2f * PI.toFloat() * 1.15f) * 0.14f + slideImpulse * 0.22f
    val capLen = beadRadius * 1.45f
    val skirtLen = beadRadius * 2.4f

    val capTip = Offset(
        anchor.x + sin(swayAngle) * capLen,
        anchor.y + cos(swayAngle) * capLen
    )

    // Gold decorative collar ring
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFF3B0), Color(0xFFD99A26), Color(0xFF6B4206)),
            center = Offset(anchor.x - 2f, anchor.y - 2f),
            radius = beadRadius * 0.65f
        ),
        radius = beadRadius * 0.56f,
        center = anchor
    )

    // Tapered Imam bead stem
    drawLine(
        brush = Brush.linearGradient(
            colors = listOf(material.highlightColor, material.midColor, material.deepColor),
            start = anchor,
            end = capTip
        ),
        start = anchor,
        end = capTip,
        strokeWidth = beadRadius * 0.62f,
        cap = StrokeCap.Round
    )

    // Gold binding knot
    drawCircle(
        color = material.tasselAccent,
        radius = beadRadius * 0.34f,
        center = capTip
    )

    // Flowing silk tassel strands
    for (s in -3..3) {
        val spreadAngle = swayAngle + s * 0.065f
        val strandEnd = Offset(
            capTip.x + sin(spreadAngle) * skirtLen,
            capTip.y + cos(spreadAngle) * skirtLen
        )
        val strandColor = if (s % 2 == 0) material.tasselPrimary else material.tasselAccent.copy(alpha = 0.88f)
        drawLine(
            color = strandColor,
            start = capTip,
            end = strandEnd,
            strokeWidth = 2.0.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawDetailed3DBead(
    center: Offset,
    radius: Float,
    material: TasbeehBeadMaterial,
    isFocal: Boolean,
    cordColor: Color,
    alphaScale: Float = 1f,
    shimmerBoost: Float = 0f
) {
    if (alphaScale <= 0.01f) return
    val lightOffset = Offset(center.x - radius * 0.34f, center.y - radius * 0.36f)

    // 1. Focal aura halo
    if (isFocal || material.shaderStyle == BeadShaderStyle.PURE_LIGHT || shimmerBoost > 0.1f) {
        val haloMult = if (material.shaderStyle == BeadShaderStyle.PURE_LIGHT) 2.5f else 1.85f
        val haloAlpha = ((if (isFocal) 0.42f else 0.16f) + shimmerBoost * 0.4f).coerceAtMost(0.92f) * alphaScale
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    material.ambientGlow.copy(alpha = haloAlpha),
                    material.ambientGlow.copy(alpha = haloAlpha * 0.3f),
                    Color.Transparent
                ),
                center = center,
                radius = radius * haloMult
            ),
            radius = radius * haloMult,
            center = center
        )
    }

    // 2. Realistic drop shadow
    if (material.shaderStyle != BeadShaderStyle.PURE_LIGHT) {
        drawCircle(
            color = Color.Black.copy(alpha = (if (material.shaderStyle == BeadShaderStyle.CRYSTAL) 0.22f else 0.42f) * alphaScale),
            radius = radius * 1.04f,
            center = Offset(center.x + 2.5.dp.toPx(), center.y + 4.dp.toPx())
        )
    }

    // 3. Per-material physically inspired 3D shading
    when (material.shaderStyle) {
        BeadShaderStyle.CRYSTAL -> {
            // Transparent glass sphere — cord stays visible straight through the inside!
            drawLine(
                color = cordColor.copy(alpha = 0.55f * alphaScale),
                start = Offset(center.x, center.y - radius * 0.9f),
                end = Offset(center.x, center.y + radius * 0.9f),
                strokeWidth = 1.6.dp.toPx()
            )
            // Translucent glass interior body
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.28f * alphaScale),
                        material.midColor.copy(alpha = 0.22f * alphaScale),
                        material.deepColor.copy(alpha = 0.48f * alphaScale)
                    ),
                    center = lightOffset,
                    radius = radius * 1.25f
                ),
                radius = radius,
                center = center
            )
            // Refractive caustic glow pooling at bottom-right inside glass
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFE0F7FF).copy(alpha = 0.72f * alphaScale),
                        material.rimColor.copy(alpha = 0.25f * alphaScale),
                        Color.Transparent
                    ),
                    center = Offset(center.x + radius * 0.26f, center.y + radius * 0.34f),
                    radius = radius * 0.55f
                ),
                radius = radius * 0.55f,
                center = Offset(center.x + radius * 0.26f, center.y + radius * 0.34f)
            )
            // Crisp glass rim refraction outline
            drawCircle(
                color = Color.White.copy(alpha = 0.68f * alphaScale),
                radius = radius - 0.8.dp.toPx(),
                center = center,
                style = Stroke(width = 1.6.dp.toPx())
            )
        }

        BeadShaderStyle.PURE_LIGHT -> {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = alphaScale),
                        Color(0xFFFFF6C2).copy(alpha = 0.96f * alphaScale),
                        Color(0xFFFFD866).copy(alpha = 0.85f * alphaScale)
                    ),
                    center = center,
                    radius = radius * 1.1f
                ),
                radius = radius,
                center = center
            )
        }

        BeadShaderStyle.SILVER, BeadShaderStyle.GOLD -> {
            // Metallic chrome/gold sphere with environment horizon reflection band
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        material.highlightColor.copy(alpha = alphaScale),
                        material.midColor.copy(alpha = alphaScale),
                        material.deepColor.copy(alpha = alphaScale),
                        material.rimColor.copy(alpha = 0.85f * alphaScale)
                    ),
                    center = lightOffset,
                    radius = radius * 1.38f
                ),
                radius = radius,
                center = center
            )
            // Subtle bottom rim bounce light
            drawArc(
                color = material.highlightColor.copy(alpha = 0.45f * alphaScale),
                startAngle = 22f,
                sweepAngle = 115f,
                useCenter = false,
                topLeft = Offset(center.x - radius * 0.85f, center.y - radius * 0.85f),
                size = Size(radius * 1.7f, radius * 1.7f),
                style = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        BeadShaderStyle.AMBER, BeadShaderStyle.JADE -> {
            // Translucent gemstone with glowing inner subsurface core
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        material.highlightColor.copy(alpha = alphaScale),
                        material.midColor.copy(alpha = alphaScale),
                        material.deepColor.copy(alpha = alphaScale)
                    ),
                    center = lightOffset,
                    radius = radius * 1.32f
                ),
                radius = radius,
                center = center
            )
            // Warm translucent subsurface bounce at lower-right interior
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        material.highlightColor.copy(alpha = 0.62f * alphaScale),
                        Color.Transparent
                    ),
                    center = Offset(center.x + radius * 0.24f, center.y + radius * 0.28f),
                    radius = radius * 0.56f
                ),
                radius = radius * 0.56f,
                center = Offset(center.x + radius * 0.24f, center.y + radius * 0.28f)
            )
        }

        else -> {
            // Rich polished stone / wood / pearl / oltu sphere
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        material.highlightColor.copy(alpha = alphaScale),
                        material.midColor.copy(alpha = alphaScale),
                        material.deepColor.copy(alpha = alphaScale)
                    ),
                    center = lightOffset,
                    radius = radius * 1.36f
                ),
                radius = radius,
                center = center
            )

            // Signature mineral details
            if (material.shaderStyle == BeadShaderStyle.LAPIS) {
                // Subtle golden pyrite mineral flecks inside Lapis Lazuli
                drawCircle(
                    color = Color(0xFFF6D365).copy(alpha = 0.45f * alphaScale),
                    radius = radius * 0.08f,
                    center = Offset(center.x + radius * 0.25f, center.y - radius * 0.14f)
                )
                drawCircle(
                    color = Color(0xFFF6D365).copy(alpha = 0.35f * alphaScale),
                    radius = radius * 0.06f,
                    center = Offset(center.x - radius * 0.12f, center.y + radius * 0.32f)
                )
            } else if (material.shaderStyle == BeadShaderStyle.KUKA_WOOD) {
                // Subtle organic warm mahogany grain arc
                drawArc(
                    color = Color(0xFF2B1206).copy(alpha = 0.45f * alphaScale),
                    startAngle = 15f,
                    sweepAngle = 130f,
                    useCenter = false,
                    topLeft = Offset(center.x - radius * 0.68f, center.y - radius * 0.52f),
                    size = Size(radius * 1.36f, radius * 1.04f),
                    style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round)
                )
            } else if (material.shaderStyle == BeadShaderStyle.PEARL) {
                // Soft iridescent nacre rim
                drawCircle(
                    color = Color(0xFFFFF5EB).copy(alpha = 0.42f * alphaScale),
                    radius = radius * 0.92f,
                    center = center,
                    style = Stroke(width = 1.6.dp.toPx())
                )
            }
        }
    }

    // 4. Crisp 3D specular highlight crescent & pinpoint gleam (top-left light source)
    if (material.shaderStyle != BeadShaderStyle.PURE_LIGHT) {
        val gleamAlpha = when (material.shaderStyle) {
            BeadShaderStyle.OLTU_STONE, BeadShaderStyle.CRYSTAL, BeadShaderStyle.SILVER -> 0.88f
            BeadShaderStyle.PEARL, BeadShaderStyle.GOLD -> 0.80f
            else -> 0.66f
        } * alphaScale

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = gleamAlpha),
                    Color.White.copy(alpha = gleamAlpha * 0.25f),
                    Color.Transparent
                ),
                center = Offset(center.x - radius * 0.34f, center.y - radius * 0.35f),
                radius = radius * 0.34f
            ),
            radius = radius * 0.34f,
            center = Offset(center.x - radius * 0.34f, center.y - radius * 0.35f)
        )
        drawCircle(
            color = Color.White.copy(alpha = gleamAlpha),
            radius = radius * 0.13f,
            center = Offset(center.x - radius * 0.38f, center.y - radius * 0.38f)
        )
    }

    // 5. Material transformation wave flash
    if (shimmerBoost > 0.05f) {
        drawCircle(
            color = Color.White.copy(alpha = shimmerBoost * 0.55f * alphaScale),
            radius = radius,
            center = center
        )
    }
}
