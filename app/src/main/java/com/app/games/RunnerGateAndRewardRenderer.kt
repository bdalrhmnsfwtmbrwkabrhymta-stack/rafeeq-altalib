package com.app.games

import android.graphics.Paint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Draws the 6 distinct 3D architectural portal gate styles matching the stage themes.
 */
internal fun DrawScope.drawStagePortalGate(
    style: GatePortalStyle,
    gx: Float,
    gy: Float,
    gateW: Float,
    gateH: Float,
    gateZ: Float,
    frameColor: Color,
    glowColor: Color,
    highlightGold: Boolean,
    optionLabel: String,
    textPaint: Paint
) {
    val scaleZ = gateZ.coerceAtLeast(0.32f)
    when (style) {
        GatePortalStyle.TECH_ARCH -> {
            val pillarW = 10f * scaleZ
            for (side in listOf(-1f, 1f)) {
                val px = gx + side * (gateW * 0.45f)
                drawRoundRect(
                    color = Color(0xFF475569),
                    topLeft = Offset(px - pillarW * 0.8f, gy - 12f * scaleZ),
                    size = Size(pillarW * 1.6f, 14f * scaleZ),
                    cornerRadius = CornerRadius(4f, 4f)
                )
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(frameColor, Color.White, frameColor)),
                    topLeft = Offset(px - pillarW * 0.5f, gy - gateH),
                    size = Size(pillarW, gateH),
                    cornerRadius = CornerRadius(pillarW * 0.5f, pillarW * 0.5f)
                )
            }
            val signH = (28f + gateZ * 34f)
            drawRoundRect(
                color = if (highlightGold) Color(0xFFFACC15) else Color(0xFF1E3A8A),
                topLeft = Offset(gx - gateW * 0.50f, gy - gateH - signH * 0.45f),
                size = Size(gateW, signH),
                cornerRadius = CornerRadius(12f * scaleZ, 12f * scaleZ)
            )
            drawRoundRect(
                color = glowColor,
                topLeft = Offset(gx - gateW * 0.50f, gy - gateH - signH * 0.45f),
                size = Size(gateW, signH),
                cornerRadius = CornerRadius(12f * scaleZ, 12f * scaleZ),
                style = Stroke(width = if (highlightGold) 6f else 3f * scaleZ)
            )
            if (gateZ > 0.12f) {
                drawGateOptionText(optionLabel, gx, gy - gateH + signH * 0.05f, gateZ, textPaint, darkText = highlightGold)
            }
        }

        GatePortalStyle.COSMIC_PORTAL_ARCH -> {
            val archPath = Path().apply {
                moveTo(gx - gateW * 0.48f, gy)
                lineTo(gx - gateW * 0.48f, gy - gateH * 0.55f)
                quadraticTo(gx, gy - gateH * 1.18f, gx + gateW * 0.48f, gy - gateH * 0.55f)
                lineTo(gx + gateW * 0.48f, gy)
                close()
            }
            drawPath(
                path = archPath,
                brush = Brush.radialGradient(
                    colors = listOf(glowColor.copy(alpha = 0.65f), Color(0xCC090D16)),
                    center = Offset(gx, gy - gateH * 0.45f),
                    radius = gateW * 0.7f
                )
            )
            drawPath(
                path = archPath,
                color = frameColor,
                style = Stroke(width = if (highlightGold) 8f else (4f + gateZ * 5f))
            )
            val pillH = (24f + gateZ * 28f)
            val pillW = gateW * 0.88f
            val pillTop = gy - gateH * 1.04f - pillH
            drawRoundRect(
                color = if (highlightGold) Color(0xFFFEF08A) else Color.White,
                topLeft = Offset(gx - pillW * 0.5f, pillTop),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(10f * scaleZ, 10f * scaleZ)
            )
            if (gateZ > 0.12f) {
                drawGateOptionText(optionLabel, gx, pillTop + pillH * 0.52f, gateZ, textPaint, darkText = true)
            }
        }

        GatePortalStyle.GOLDEN_ISLAMIC_ARCH, GatePortalStyle.PHARAONIC_PILLAR_GATE, GatePortalStyle.ROYAL_MARBLE_ARCH -> {
            val archPath = Path().apply {
                moveTo(gx - gateW * 0.48f, gy)
                lineTo(gx - gateW * 0.48f, gy - gateH * 0.65f)
                quadraticTo(gx, gy - gateH * 1.15f, gx + gateW * 0.48f, gy - gateH * 0.65f)
                lineTo(gx + gateW * 0.48f, gy)
                close()
            }
            drawPath(
                path = archPath,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xDDFFFBEB), glowColor.copy(alpha = 0.78f), frameColor.copy(alpha = 0.55f))
                )
            )
            drawPath(
                path = archPath,
                brush = Brush.verticalGradient(listOf(Color(0xFFFEF08A), Color(0xFFD97706), Color(0xFF92400E))),
                style = Stroke(width = if (highlightGold) 9f else (5f + gateZ * 5f))
            )
            val colW = 8f * scaleZ
            drawRect(Color(0xFFB45309), Offset(gx - gateW * 0.50f, gy - gateH * 0.70f), Size(colW, gateH * 0.70f))
            drawRect(Color(0xFFB45309), Offset(gx + gateW * 0.50f - colW, gy - gateH * 0.70f), Size(colW, gateH * 0.70f))

            if (gateZ > 0.12f) {
                drawGateOptionText(optionLabel, gx, gy - gateH * 0.44f, gateZ, textPaint, darkText = true)
            }
        }

        GatePortalStyle.NEON_HOLO_FRAME -> {
            drawRoundRect(
                color = glowColor.copy(alpha = if (highlightGold) 0.58f else 0.26f),
                topLeft = Offset(gx - gateW * 0.54f, gy - gateH - 6f),
                size = Size(gateW * 1.08f, gateH + 10f),
                cornerRadius = CornerRadius(16f * scaleZ, 16f * scaleZ)
            )
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(frameColor.copy(alpha = 0.55f), Color(0xCC0F172A))
                ),
                topLeft = Offset(gx - gateW * 0.5f, gy - gateH),
                size = Size(gateW, gateH),
                cornerRadius = CornerRadius(14f * scaleZ, 14f * scaleZ)
            )
            drawRoundRect(
                color = frameColor,
                topLeft = Offset(gx - gateW * 0.5f, gy - gateH),
                size = Size(gateW, gateH),
                cornerRadius = CornerRadius(14f * scaleZ, 14f * scaleZ),
                style = Stroke(width = if (highlightGold) 8f else (3.5f + gateZ * 4.5f))
            )
            val badgeR = (9f + gateZ * 11f)
            val badgeCenter = Offset(gx, gy - gateH)
            drawCircle(frameColor, radius = badgeR, center = badgeCenter)
            drawCircle(Color.White, radius = badgeR, center = badgeCenter, style = Stroke(width = 2f * scaleZ))

            if (gateZ > 0.12f) {
                drawGateOptionText(optionLabel, gx, gy - gateH * 0.48f, gateZ, textPaint, darkText = false)
            }
        }
    }
}

private fun DrawScope.drawGateOptionText(
    optionLabel: String,
    gx: Float,
    centerY: Float,
    gateZ: Float,
    textPaint: Paint,
    darkText: Boolean
) {
    drawIntoCanvas { canvas ->
        textPaint.textSize = (15f + gateZ * 25f).coerceIn(16f, 38f)
        if (darkText) {
            textPaint.color = android.graphics.Color.rgb(15, 23, 42)
            textPaint.setShadowLayer(3f, 0f, 1f, android.graphics.Color.argb(110, 255, 255, 255))
        } else {
            textPaint.color = android.graphics.Color.WHITE
            textPaint.setShadowLayer(6f, 0f, 2f, android.graphics.Color.argb(210, 0, 0, 0))
        }
        val lines = wrapShortGateText(optionLabel, maxChars = 12)
        val lineHeight = textPaint.textSize * 1.16f
        val startTextY = centerY - ((lines.size - 1) * lineHeight * 0.5f) + textPaint.textSize * 0.34f
        lines.forEachIndexed { idx, line ->
            canvas.nativeCanvas.drawText(line, gx, startTextY + idx * lineHeight, textPaint)
        }
    }
}

internal fun DrawScope.draw3DGoldCoin(
    center: Offset,
    radius: Float,
    phase: Float,
    letterPaint: Paint,
    coinSprite: androidx.compose.ui.graphics.ImageBitmap? = null
) {
    val spinFactor = 0.28f + 0.72f * abs(cos(phase * 3.1f))
    val spinWidth = spinFactor * radius

    // Ground contact shadow beneath hovering coin
    drawOval(
        color = Color.Black.copy(alpha = 0.30f),
        topLeft = Offset(center.x - spinWidth * 0.92f, center.y + radius * 0.90f),
        size = Size(spinWidth * 1.84f, radius * 0.44f)
    )

    // Warm metallic golden radiance halo
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x55FEF08A), Color(0x22F59E0B), Color.Transparent),
            center = center,
            radius = radius * 1.65f
        ),
        radius = radius * 1.65f,
        center = center
    )

    if (coinSprite != null) {
        val drawW = (spinWidth * 2.18f).toInt().coerceAtLeast(6)
        val drawH = (radius * 2.18f).toInt().coerceAtLeast(6)
        // Subtle thick metallic gold rim when viewed partially edge-on
        if (spinFactor < 0.85f) {
            drawOval(
                color = Color(0xFFB45309),
                topLeft = Offset(center.x - drawW * 0.5f - 3.2f, center.y - drawH * 0.5f),
                size = Size(drawW + 6.4f, drawH.toFloat())
            )
        }
        drawImage(
            image = coinSprite,
            dstOffset = androidx.compose.ui.unit.IntOffset(
                x = (center.x - drawW * 0.5f).toInt(),
                y = (center.y - drawH * 0.5f).toInt()
            ),
            dstSize = androidx.compose.ui.unit.IntSize(drawW, drawH),
            filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium
        )
        // Animated star specular gleam on coin edge
        val glint = sin(phase * 5.2f)
        if (glint > 0.55f && radius > 11f) {
            val gx = center.x - spinWidth * 0.38f
            val gy = center.y - radius * 0.42f
            val gAlpha = ((glint - 0.55f) / 0.45f).coerceIn(0f, 1f)
            drawCircle(Color.White.copy(alpha = gAlpha * 0.92f), radius = radius * 0.22f, center = Offset(gx, gy))
        }
        return
    }

    // Crisp vector fallback while sprite atlas initializes
    drawOval(
        color = Color(0xFFB45309),
        topLeft = Offset(center.x - spinWidth - 3.5f, center.y - radius),
        size = Size(spinWidth * 2f + 7f, radius * 2f)
    )
    drawOval(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFFFFFBEB), Color(0xFFFACC15), Color(0xFFD97706)),
            start = Offset(center.x - spinWidth, center.y - radius),
            end = Offset(center.x + spinWidth, center.y + radius)
        ),
        topLeft = Offset(center.x - spinWidth, center.y - radius),
        size = Size(spinWidth * 2f, radius * 2f)
    )
    drawOval(
        color = Color(0xFFB45309).copy(alpha = 0.65f),
        topLeft = Offset(center.x - spinWidth * 0.72f, center.y - radius * 0.72f),
        size = Size(spinWidth * 1.44f, radius * 1.44f),
        style = Stroke(width = 2.2f)
    )
    if (radius > 13f && spinWidth > radius * 0.55f) {
        drawIntoCanvas { canvas ->
            letterPaint.textSize = radius * 0.92f
            canvas.nativeCanvas.drawText("ع", center.x, center.y + radius * 0.32f, letterPaint)
        }
    }
}

internal fun DrawScope.drawGoldenTreasureChest(
    center: Offset,
    scale: Float,
    openProgress: Float,
    timeSec: Float
) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xEEFEF08A), Color(0x77F59E0B), Color.Transparent),
            center = center,
            radius = (76f + openProgress * 58f) * scale
        ),
        radius = (76f + openProgress * 58f) * scale,
        center = center
    )

    val chestW = 82f * scale
    val chestH = 48f * scale
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(Color(0xFFD97706), Color(0xFF78350F))),
        topLeft = Offset(center.x - chestW * 0.5f, center.y - chestH * 0.25f),
        size = Size(chestW, chestH * 0.85f),
        cornerRadius = CornerRadius(8f * scale, 8f * scale)
    )
    drawRoundRect(
        color = Color(0xFFFACC15),
        topLeft = Offset(center.x - chestW * 0.5f, center.y - chestH * 0.25f),
        size = Size(chestW, chestH * 0.85f),
        cornerRadius = CornerRadius(8f * scale, 8f * scale),
        style = Stroke(width = 4.5f * scale)
    )
    drawRect(Color(0xFFFACC15), Offset(center.x - chestW * 0.28f, center.y - chestH * 0.25f), Size(6f * scale, chestH * 0.85f))
    drawRect(Color(0xFFFACC15), Offset(center.x + chestW * 0.22f, center.y - chestH * 0.25f), Size(6f * scale, chestH * 0.85f))
    drawCircle(Color(0xFFFEF08A), radius = 6.5f * scale, center = Offset(center.x, center.y + 4f * scale))

    val lidLift = openProgress * 26f * scale
    if (openProgress > 0.05f) {
        drawOval(
            color = Color(0xFFFFFBEB).copy(alpha = (openProgress * 0.9f).coerceAtMost(0.95f)),
            topLeft = Offset(center.x - chestW * 0.42f, center.y - chestH * 0.4f - lidLift * 0.4f),
            size = Size(chestW * 0.84f, chestH * 0.4f)
        )
    }
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(Color(0xFFFEF08A), Color(0xFFD97706))),
        topLeft = Offset(center.x - chestW * 0.52f, center.y - chestH * 0.62f - lidLift),
        size = Size(chestW * 1.04f, chestH * 0.42f),
        cornerRadius = CornerRadius(10f * scale, 10f * scale)
    )

    val bob = sin(timeSec * 3.2f) * 6f * scale
    for (side in listOf(-1f, 0f, 1f)) {
        val tx = center.x + side * 64f * scale
        val ty = center.y + (if (side == 0f) 46f else 12f) * scale + bob * (if (side == 0f) 1f else side)
        val cup = Path().apply {
            moveTo(tx - 13f * scale, ty - 14f * scale)
            lineTo(tx + 13f * scale, ty - 14f * scale)
            quadraticTo(tx + 10f * scale, ty + 4f * scale, tx, ty + 4f * scale)
            quadraticTo(tx - 10f * scale, ty + 4f * scale, tx - 13f * scale, ty - 14f * scale)
            close()
        }
        drawPath(cup, Brush.linearGradient(listOf(Color(0xFFFEF08A), Color(0xFFD97706))))
        drawRect(Color(0xFFD97706), Offset(tx - 3f * scale, ty + 3f * scale), Size(6f * scale, 10f * scale))
        drawRoundRect(Color(0xFF92400E), Offset(tx - 10f * scale, ty + 12f * scale), Size(20f * scale, 6f * scale), CornerRadius(3f, 3f))
    }
}

internal fun DrawScope.drawFloatingScorePopups(
    popups: List<FloatingScorePopup>,
    popupPaint: Paint
) {
    if (popups.isEmpty()) return
    drawIntoCanvas { canvas ->
        popups.forEach { p ->
            val alphaInt = (p.life.coerceIn(0f, 1f) * 255).toInt()
            val argb = android.graphics.Color.argb(
                alphaInt,
                (p.color.red * 255).toInt(),
                (p.color.green * 255).toInt(),
                (p.color.blue * 255).toInt()
            )
            popupPaint.color = argb
            popupPaint.textSize = 36f + (1f - p.life) * 8f
            popupPaint.setShadowLayer(8f, 0f, 3f, android.graphics.Color.argb((alphaInt * 0.85f).toInt(), 0, 0, 0))
            canvas.nativeCanvas.drawText(p.text, p.x, p.y, popupPaint)
        }
    }
}

private fun wrapShortGateText(text: String, maxChars: Int): List<String> {
    if (text.length <= maxChars) return listOf(text)
    val words = text.split(' ')
    val lines = mutableListOf<String>()
    var current = StringBuilder()
    for (w in words) {
        if (current.isNotEmpty() && current.length + 1 + w.length > maxChars) {
            lines.add(current.toString())
            current = StringBuilder(w)
        } else {
            if (current.isNotEmpty()) current.append(' ')
            current.append(w)
        }
    }
    if (current.isNotEmpty()) lines.add(current.toString())
    return lines.take(3)
}
