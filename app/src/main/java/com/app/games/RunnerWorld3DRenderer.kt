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
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin

/**
 * Dynamic sub-zone atmosphere evolution inside EVERY stage!
 * As the player clears gates and runs forward, the track energy, horizon atmosphere,
 * side architecture lighting, and speed visuals evolve noticeably at every step.
 */
data class DynamicZoneAtmosphere(
    val zoneIndex: Int,
    val zoneTitleAr: String,
    val skyTint: Color,
    val trackAccent: Color,
    val sleeperColor: Color,
    val speedLineAlpha: Float
)

object RunnerWorld3DRenderer {

    fun atmosphereForProgress(
        gatesCleared: Int,
        gatesPerStage: Int,
        isBossActive: Boolean,
        palette: StageVisualPalette
    ): DynamicZoneAtmosphere {
        if (isBossActive) {
            return DynamicZoneAtmosphere(
                zoneIndex = 4,
                zoneTitleAr = "ساحة الزعيم الذهبية 👑",
                skyTint = Color(0x38F59E0B),
                trackAccent = Color(0xFFFACC15),
                sleeperColor = Color(0xFFFDE047),
                speedLineAlpha = 0.48f
            )
        }
        val ratio = if (gatesPerStage > 0) gatesCleared.toFloat() / gatesPerStage.toFloat() else 0f
        return when {
            ratio < 0.25f -> DynamicZoneAtmosphere(
                zoneIndex = 0,
                zoneTitleAr = "منطقة الانطلاق",
                skyTint = Color.Transparent,
                trackAccent = palette.laneLineColor,
                sleeperColor = palette.railColor,
                speedLineAlpha = 0.12f
            )
            ratio < 0.55f -> DynamicZoneAtmosphere(
                zoneIndex = 1,
                zoneTitleAr = "ممر التسارع ⚡",
                skyTint = Color(0x220EA5E9),
                trackAccent = Color(0xFF22D3EE),
                sleeperColor = Color(0xFF38BDF8),
                speedLineAlpha = 0.24f
            )
            ratio < 0.85f -> DynamicZoneAtmosphere(
                zoneIndex = 2,
                zoneTitleAr = "نفق الطاقة المتوهج 🔥",
                skyTint = Color(0x28A855F7),
                trackAccent = Color(0xFFE879F9),
                sleeperColor = Color(0xFFC084FC),
                speedLineAlpha = 0.34f
            )
            else -> DynamicZoneAtmosphere(
                zoneIndex = 3,
                zoneTitleAr = "الاقتراب من القمة ✨",
                skyTint = Color(0x2DF97316),
                trackAccent = Color(0xFFFBBF24),
                sleeperColor = Color(0xFFF59E0B),
                speedLineAlpha = 0.42f
            )
        }
    }

    /**
     * Draws the 60 FPS animated 3D perspective scrolling runway, rushing sleepers/tiles,
     * dynamic glowing lane rails, rushing roadside 3D props/pillars/lamps, and high-speed motion lines!
     */
    fun DrawScope.drawDynamicScrollingWorld3D(
        stageNumber: Int,
        palette: StageVisualPalette,
        atmosphere: DynamicZoneAtmosphere,
        scrollPhase: Float,
        distanceMeters: Float,
        timeSec: Float,
        combo: Int,
        horizonY: Float,
        playerY: Float,
        topHalfW: Float,
        bottomHalfW: Float
    ) {
        val w = size.width
        val h = size.height

        fun projectY(z: Float): Float {
            val depth = z.coerceIn(0f, 1.25f).pow(1.22f)
            return horizonY + depth * (playerY - horizonY)
        }

        fun halfWidthAt(z: Float): Float {
            val depth = z.coerceIn(0f, 1.25f).pow(1.22f)
            return topHalfW + depth * (bottomHalfW - topHalfW)
        }

        // 1. Dynamic Sub-Zone Atmosphere Wash (visibly shifts lighting as you progress!)
        if (atmosphere.skyTint != Color.Transparent) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(atmosphere.skyTint, Color.Transparent, atmosphere.skyTint.copy(alpha = 0.18f))
                )
            )
        }

        // 2. Horizon Vanishing-Point Glow Portal (pulses with speed & zone!)
        val horizonPulse = 0.85f + 0.15f * sin(timeSec * 3.5f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    atmosphere.trackAccent.copy(alpha = 0.42f * horizonPulse),
                    palette.horizonGlow.copy(alpha = 0.22f),
                    Color.Transparent
                ),
                center = Offset(w * 0.5f, horizonY),
                radius = w * 0.44f
            ),
            radius = w * 0.44f,
            center = Offset(w * 0.5f, horizonY)
        )

        // 3. 3D Perspective Scrolling Track Deck (Semi-translucent rich surface over the stage art so the 3D world blends smoothly while the road clearly moves!)
        val trackTopY = horizonY
        val trackBotY = h * 1.02f
        val botHalfExtended = bottomHalfW * 1.24f
        val trackPath = Path().apply {
            moveTo(w * 0.5f - topHalfW, trackTopY)
            lineTo(w * 0.5f + topHalfW, trackTopY)
            lineTo(w * 0.5f + botHalfExtended, trackBotY)
            lineTo(w * 0.5f - botHalfExtended, trackBotY)
            close()
        }
        drawPath(
            path = trackPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    palette.trackTop.copy(alpha = 0.72f),
                    palette.trackBottom.copy(alpha = 0.86f)
                ),
                startY = trackTopY,
                endY = trackBotY
            )
        )

        // 4. Rapidly Scrolling 3D Perspective Floor Slabs / Subway Track Sleepers (Creates unmistakable forward running motion!)
        val slabCount = 12
        for (i in 0 until slabCount) {
            val z0 = ((i.toFloat() / slabCount + scrollPhase) % 1f)
            val z1 = (z0 + 0.042f).coerceAtMost(1.18f)
            if (z0 < 0.02f) continue

            val y0 = projectY(z0)
            val y1 = projectY(z1)
            val hw0 = halfWidthAt(z0)
            val hw1 = halfWidthAt(z1)

            // Alternating shaded perspective slab bands
            val isAccentSlab = ((i + (distanceMeters / 18f).toInt()) % 2 == 0)
            val slabPath = Path().apply {
                moveTo(w * 0.5f - hw0 * 0.96f, y0)
                lineTo(w * 0.5f + hw0 * 0.96f, y0)
                lineTo(w * 0.5f + hw1 * 0.96f, y1)
                lineTo(w * 0.5f - hw1 * 0.96f, y1)
                close()
            }
            drawPath(
                path = slabPath,
                color = if (isAccentSlab) {
                    atmosphere.sleeperColor.copy(alpha = (0.14f + z0 * 0.24f).coerceAtMost(0.42f))
                } else {
                    Color.Black.copy(alpha = (0.10f + z0 * 0.14f).coerceAtMost(0.26f))
                }
            )

            // Glowing horizontal tie bar across each lane (like Subway rails + sci-fi track!)
            drawLine(
                color = atmosphere.trackAccent.copy(alpha = (0.20f + z0 * 0.45f).coerceAtMost(0.68f)),
                start = Offset(w * 0.5f - hw0 * 0.92f, y0),
                end = Offset(w * 0.5f + hw0 * 0.92f, y0),
                strokeWidth = 1.6f + z0 * 3.2f
            )
        }

        // 5. Outer 3D Glowing Side Curbs / Guardrails
        for (side in listOf(-1f, 1f)) {
            drawLine(
                brush = Brush.verticalGradient(
                    colors = listOf(atmosphere.trackAccent.copy(alpha = 0.55f), atmosphere.trackAccent),
                    startY = trackTopY,
                    endY = trackBotY
                ),
                start = Offset(w * 0.5f + side * topHalfW, trackTopY),
                end = Offset(w * 0.5f + side * botHalfExtended, trackBotY),
                strokeWidth = 8f,
                cap = StrokeCap.Round
            )
            // Secondary metallic inner rail
            drawLine(
                color = Color.White.copy(alpha = 0.60f),
                start = Offset(w * 0.5f + side * (topHalfW * 0.96f), trackTopY),
                end = Offset(w * 0.5f + side * (botHalfExtended * 0.96f), trackBotY),
                strokeWidth = 2.5f
            )
        }

        // 6. Continuous Crisp 3-Lane Divider Rails + Scrolling Energy Dashes
        for (div in listOf(-1f / 3f, 1f / 3f)) {
            drawLine(
                color = atmosphere.trackAccent.copy(alpha = 0.40f),
                start = Offset(w * 0.5f + topHalfW * div, trackTopY),
                end = Offset(w * 0.5f + botHalfExtended * div, trackBotY),
                strokeWidth = 3.2f
            )
            for (p in 0..6) {
                val pz0 = ((p / 7f + scrollPhase) % 1f)
                val pz1 = (pz0 + 0.065f).coerceAtMost(1.15f)
                val sPt = Offset(w * 0.5f + halfWidthAt(pz0) * div, projectY(pz0))
                val ePt = Offset(w * 0.5f + halfWidthAt(pz1) * div, projectY(pz1))
                drawLine(
                    color = Color.White.copy(alpha = (0.35f + pz0 * 0.55f).coerceAtMost(0.92f)),
                    start = sPt,
                    end = ePt,
                    strokeWidth = 2.6f + pz0 * 4.2f,
                    cap = StrokeCap.Round
                )
            }
        }

        // 7. Forward-Rushing Direction Chevrons down the Center Lane
        for (i in 0..5) {
            val z = ((i / 6f + scrollPhase) % 1f)
            val cy = projectY(z)
            val hw = halfWidthAt(z) * 0.14f
            val chevron = Path().apply {
                moveTo(w * 0.5f - hw, cy + hw * 0.34f)
                lineTo(w * 0.5f, cy - hw * 0.22f)
                lineTo(w * 0.5f + hw, cy + hw * 0.34f)
            }
            drawPath(
                path = chevron,
                color = atmosphere.trackAccent.copy(alpha = (0.18f + z * 0.36f).coerceAtMost(0.55f)),
                style = Stroke(width = 2.5f + z * 3.8f, cap = StrokeCap.Round)
            )
        }

        // 8. RUSHING 3D ROADSIDE SCENERY LANDMARKS (Pillars, Lamps, Books, Crystals, Neon Pylons zooming past!)
        drawRushingSideLandmarks3D(
            stageNumber = stageNumber,
            atmosphere = atmosphere,
            scrollPhase = scrollPhase,
            timeSec = timeSec,
            w = w,
            projectY = ::projectY,
            halfWidthAt = ::halfWidthAt
        )

        // 9. Overhead Perspective Speed Arches / Light Ribs (Appears in Zone 1+ and Boss Arena for exhilarating speed!)
        if (atmosphere.zoneIndex >= 1 || stageNumber in listOf(2, 6, 8, 12, 17, 20)) {
            for (a in 0..2) {
                val az = ((a / 3f + scrollPhase * 0.85f) % 1f)
                if (az < 0.08f) continue
                val ay = projectY(az)
                val ahw = halfWidthAt(az) * 1.12f
                val archHeight = 140f * (0.28f + az * 1.15f)
                val archPath = Path().apply {
                    moveTo(w * 0.5f - ahw, ay)
                    lineTo(w * 0.5f - ahw, ay - archHeight * 0.65f)
                    quadraticTo(w * 0.5f, ay - archHeight * 1.25f, w * 0.5f + ahw, ay - archHeight * 0.65f)
                    lineTo(w * 0.5f + ahw, ay)
                }
                drawPath(
                    path = archPath,
                    color = atmosphere.trackAccent.copy(alpha = (0.12f + az * 0.30f).coerceAtMost(0.45f)),
                    style = Stroke(width = 2.5f + az * 6f, cap = StrokeCap.Round)
                )
            }
        }

        // 10. Peripheral Anime/Arcade Speed Lines (intensify with Combo & Zone!)
        val effectiveSpeedAlpha = (atmosphere.speedLineAlpha + (combo - 1) * 0.05f).coerceIn(0f, 0.65f)
        if (effectiveSpeedAlpha > 0.15f) {
            for (s in 0..7) {
                val side = if (s % 2 == 0) -1f else 1f
                val phase = (scrollPhase * 2.2f + s * 0.19f) % 1f
                val startX = w * 0.5f + side * (w * 0.34f + phase * w * 0.24f)
                val startY = horizonY + phase * (h - horizonY) * 0.85f
                val endX = startX + side * (22f + phase * 38f)
                val endY = startY + (45f + phase * 85f)
                drawLine(
                    color = Color.White.copy(alpha = (1f - abs(phase - 0.5f) * 2f) * effectiveSpeedAlpha),
                    start = Offset(startX, startY),
                    end = Offset(endX, endY),
                    strokeWidth = 2.2f + phase * 2.5f,
                    cap = StrokeCap.Round
                )
            }
        }
    }

    private fun DrawScope.drawRushingSideLandmarks3D(
        stageNumber: Int,
        atmosphere: DynamicZoneAtmosphere,
        scrollPhase: Float,
        timeSec: Float,
        w: Float,
        projectY: (Float) -> Float,
        halfWidthAt: (Float) -> Float
    ) {
        val propCount = 5
        val bookPalette = listOf(Color(0xFFEF4444), Color(0xFF22C55E), Color(0xFF3B82F6), Color(0xFFF59E0B), Color(0xFFA855F7))
        for (i in 0 until propCount) {
            val z = ((i.toFloat() / propCount + scrollPhase) % 1f)
            if (z < 0.05f) continue
            val y = projectY(z)
            val hw = halfWidthAt(z)
            val scale = 0.26f + z * 1.15f

            for (side in listOf(-1f, 1f)) {
                val px = w * 0.5f + side * (hw + 24f * scale)
                when (stageNumber % 4) {
                    1 -> {
                        // Library / Scholarly Giant 3D Book Pillar + Warm Lamp Post
                        val pillarW = 26f * scale
                        val pillarH = 98f * scale
                        val col = bookPalette[(i + if (side > 0) 2 else 0) % bookPalette.size]
                        drawRoundRect(
                            color = col,
                            topLeft = Offset(px - pillarW * 0.5f, y - pillarH),
                            size = Size(pillarW, pillarH),
                            cornerRadius = CornerRadius(6f * scale, 6f * scale)
                        )
                        drawRect(Color(0xFFFACC15), Offset(px - pillarW * 0.5f, y - pillarH * 0.80f), Size(pillarW, 7f * scale))
                        drawRect(Color(0xFFFACC15), Offset(px - pillarW * 0.5f, y - pillarH * 0.22f), Size(pillarW, 6f * scale))
                        // Glowing warm orb top
                        drawCircle(
                            color = Color(0xFFFEF08A).copy(alpha = 0.85f),
                            radius = 7f * scale,
                            center = Offset(px, y - pillarH - 10f * scale)
                        )
                    }
                    2 -> {
                        // Science Lab / Cyber Neon Energy Pylon with Pulsing Core
                        val pylonW = 18f * scale
                        val pylonH = 110f * scale
                        drawRoundRect(
                            color = Color(0xFF1E293B),
                            topLeft = Offset(px - pylonW * 0.5f, y - pylonH),
                            size = Size(pylonW, pylonH),
                            cornerRadius = CornerRadius(5f * scale, 5f * scale)
                        )
                        val glowPulse = 0.65f + 0.35f * sin(timeSec * 6f + i)
                        drawRoundRect(
                            color = atmosphere.trackAccent.copy(alpha = glowPulse),
                            topLeft = Offset(px - pylonW * 0.22f, y - pylonH * 0.90f),
                            size = Size(pylonW * 0.44f, pylonH * 0.80f),
                            cornerRadius = CornerRadius(3f * scale, 3f * scale)
                        )
                    }
                    3 -> {
                        // Space / Crystal Floating Diamond Beacon & Pedestal
                        val baseH = 54f * scale
                        drawRoundRect(
                            color = Color(0xFF334155),
                            topLeft = Offset(px - 11f * scale, y - baseH),
                            size = Size(22f * scale, baseH),
                            cornerRadius = CornerRadius(4f * scale, 4f * scale)
                        )
                        val hoverY = y - baseH - 26f * scale + sin(timeSec * 4f + i) * 6f * scale
                        val crystal = Path().apply {
                            moveTo(px, hoverY - 20f * scale)
                            lineTo(px + 13f * scale, hoverY)
                            lineTo(px, hoverY + 20f * scale)
                            lineTo(px - 13f * scale, hoverY)
                            close()
                        }
                        drawPath(crystal, atmosphere.trackAccent.copy(alpha = 0.9f))
                        drawPath(crystal, Color.White.copy(alpha = 0.7f), style = Stroke(width = 2f * scale))
                    }
                    else -> {
                        // Royal Marble / Citadel Golden Torch Column
                        val colW = 22f * scale
                        val colH = 112f * scale
                        drawRoundRect(
                            brush = Brush.horizontalGradient(listOf(Color(0xFFE7E5E4), Color(0xFFFFFFFF), Color(0xFFD6D3D1))),
                            topLeft = Offset(px - colW * 0.5f, y - colH),
                            size = Size(colW, colH),
                            cornerRadius = CornerRadius(4f * scale, 4f * scale)
                        )
                        drawRect(Color(0xFFF59E0B), Offset(px - colW * 0.65f, y - colH), Size(colW * 1.3f, 10f * scale))
                        // Glowing torch flame
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0xFFFFFBEB), Color(0xFFF59E0B), Color.Transparent),
                                center = Offset(px, y - colH - 12f * scale),
                                radius = 16f * scale
                            ),
                            radius = 16f * scale,
                            center = Offset(px, y - colH - 12f * scale)
                        )
                    }
                }
            }
        }
    }
}
