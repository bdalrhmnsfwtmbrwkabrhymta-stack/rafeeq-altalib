package com.app.games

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
 * As the player clears gates and runs forward, the lighting, volumetric rays,
 * rail energy, and speed visuals evolve noticeably at every step.
 */
data class DynamicZoneAtmosphere(
    val zoneIndex: Int,
    val zoneTitleAr: String,
    val skyTint: Color,
    val trackAccent: Color,
    val sleeperColor: Color,
    val speedLineAlpha: Float
)

data class TrackShockwave(
    val id: Long,
    val laneXNorm: Float, // -1f..1f
    val color: Color,
    var progress: Float = 0f // 0f -> 1f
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
                skyTint = Color(0x30F59E0B),
                trackAccent = Color(0xFFFACC15),
                sleeperColor = Color(0xFFFDE047),
                speedLineAlpha = 0.54f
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
                speedLineAlpha = 0.16f
            )
            ratio < 0.55f -> DynamicZoneAtmosphere(
                zoneIndex = 1,
                zoneTitleAr = "ممر التسارع ⚡",
                skyTint = Color(0x1C0EA5E9),
                trackAccent = Color(0xFF22D3EE),
                sleeperColor = Color(0xFF38BDF8),
                speedLineAlpha = 0.28f
            )
            ratio < 0.85f -> DynamicZoneAtmosphere(
                zoneIndex = 2,
                zoneTitleAr = "نفق الطاقة المتوهج 🔥",
                skyTint = Color(0x22A855F7),
                trackAccent = Color(0xFFE879F9),
                sleeperColor = Color(0xFFC084FC),
                speedLineAlpha = 0.38f
            )
            else -> DynamicZoneAtmosphere(
                zoneIndex = 3,
                zoneTitleAr = "الاقتراب من القمة ✨",
                skyTint = Color(0x26F97316),
                trackAccent = Color(0xFFFBBF24),
                sleeperColor = Color(0xFFF59E0B),
                speedLineAlpha = 0.48f
            )
        }
    }

    /**
     * Photorealistic AAA 3D World Compositing Renderer:
     * - Preserves the Pixar 3D stage environment cleanly (NO flat pasted blue box or flat 2D side rectangles!)
     * - Dynamic shifting 3D vanishing point (`vanishingX`) as the hero carves left/right!
     * - Translucent depth-feathered subway trackbed with glossy wet/metallic reflections
     * - Realistic 3D beveled railroad sleepers + twin chrome steel rails with traveling specular glints
     * - Volumetric horizon god-rays, floating light motes, cinematic vignette, shockwaves, and nitro speed streaks!
     */
    fun DrawScope.drawDynamicScrollingWorld3D(
        stageNumber: Int,
        palette: StageVisualPalette,
        atmosphere: DynamicZoneAtmosphere,
        scrollPhase: Float,
        distanceMeters: Float,
        timeSec: Float,
        combo: Int,
        activeLaneNorm: Float, // -1f..+1f smooth player lane
        horizonY: Float,
        playerY: Float,
        topHalfW: Float,
        bottomHalfW: Float,
        vanishingX: Float = size.width * 0.5f,
        shockwaves: List<TrackShockwave> = emptyList()
    ) {
        val w = size.width
        val h = size.height

        fun projectDepth(z: Float): Float = z.coerceIn(0f, 1.32f).pow(1.52f)

        fun projectY(z: Float): Float = horizonY + projectDepth(z) * (playerY - horizonY)

        fun centerXAt(z: Float): Float {
            val d = projectDepth(z)
            return vanishingX + d * (w * 0.5f - vanishingX)
        }

        fun halfWidthAt(z: Float): Float = topHalfW + projectDepth(z) * (bottomHalfW - topHalfW)

        // 1. Dynamic Sub-Zone Atmospheric Color Grading Wash
        if (atmosphere.skyTint != Color.Transparent) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(atmosphere.skyTint, Color.Transparent, atmosphere.skyTint.copy(alpha = 0.16f))
                )
            )
        }

        // 2. Volumetric Sunbeams / God-Rays Streaming from Horizon Sky (Real Unreal-Engine Atmosphere!)
        val rayPulse = 0.85f + 0.15f * sin(timeSec * 2.4f)
        for (r in -1..1) {
            val topX = vanishingX + r * w * 0.14f
            val botX = vanishingX + r * w * 0.36f + sin(timeSec * 0.7f + r) * 18f
            val rayPath = Path().apply {
                moveTo(topX - w * 0.04f, 0f)
                lineTo(topX + w * 0.04f, 0f)
                lineTo(botX + w * 0.15f, horizonY + h * 0.22f)
                lineTo(botX - w * 0.15f, horizonY + h * 0.22f)
                close()
            }
            drawPath(
                path = rayPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        palette.horizonGlow.copy(alpha = 0.14f * rayPulse),
                        palette.horizonGlow.copy(alpha = 0.05f * rayPulse),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = horizonY + h * 0.22f
                )
            )
        }

        // 3. Soft Volumetric Horizon Mist & Focal Bloom (Smoothly blends the 3D stage into the track!)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.30f * rayPulse),
                    palette.horizonGlow.copy(alpha = 0.36f * rayPulse),
                    atmosphere.trackAccent.copy(alpha = 0.18f),
                    Color.Transparent
                ),
                center = Offset(vanishingX, horizonY),
                radius = w * 0.55f
            ),
            radius = w * 0.55f,
            center = Offset(vanishingX, horizonY)
        )

        // 4. Translucent Feathered 3D Track Deck (Blends organically over Pixar 3D stage floor — NEVER looks like a flat blue sticker!)
        val trackTopY = horizonY
        val trackBotY = h * 1.04f
        val botHalfExtended = bottomHalfW * 1.28f
        val botCenterX = w * 0.5f

        // Soft ambient-occlusion shadow edges grounding the track onto the stage floor
        val aoTrackShadow = Path().apply {
            moveTo(vanishingX - topHalfW * 1.12f, trackTopY)
            lineTo(vanishingX + topHalfW * 1.12f, trackTopY)
            lineTo(botCenterX + botHalfExtended * 1.09f, trackBotY)
            lineTo(botCenterX - botHalfExtended * 1.09f, trackBotY)
            close()
        }
        drawPath(
            path = aoTrackShadow,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.Black.copy(alpha = 0.28f),
                    Color.Black.copy(alpha = 0.44f)
                ),
                startY = trackTopY,
                endY = trackBotY
            )
        )

        // Translucent dark-glass / brushed-slate track deck with glossy specular sheen
        val trackPath = Path().apply {
            moveTo(vanishingX - topHalfW, trackTopY)
            lineTo(vanishingX + topHalfW, trackTopY)
            lineTo(botCenterX + botHalfExtended, trackBotY)
            lineTo(botCenterX - botHalfExtended, trackBotY)
            close()
        }
        drawPath(
            path = trackPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    Color(0xFF0B1324).copy(alpha = 0.34f),
                    palette.trackBottom.copy(alpha = 0.52f),
                    Color(0xFF090E1A).copy(alpha = 0.68f)
                ),
                startY = trackTopY,
                endY = trackBotY
            )
        )

        // Active Player Lane Subtle Floor Reflection Beam (Helps spatial accuracy without overpowering art)
        val clampedLane = activeLaneNorm.coerceIn(-1f, 1f)
        val laneLeftFrac = (clampedLane - 0.46f) / 1.5f
        val laneRightFrac = (clampedLane + 0.46f) / 1.5f
        val activeLanePath = Path().apply {
            moveTo(vanishingX + topHalfW * laneLeftFrac, trackTopY)
            lineTo(vanishingX + topHalfW * laneRightFrac, trackTopY)
            lineTo(botCenterX + botHalfExtended * laneRightFrac, trackBotY)
            lineTo(botCenterX + botHalfExtended * laneLeftFrac, trackBotY)
            close()
        }
        drawPath(
            path = activeLanePath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    atmosphere.trackAccent.copy(alpha = 0.12f),
                    atmosphere.trackAccent.copy(alpha = 0.26f)
                ),
                startY = trackTopY,
                endY = trackBotY
            )
        )

        // 5. Realistic 3D Beveled Subway Railroad Sleepers / Cross-Ties (With depth shading & cast shadows!)
        val tieCount = 15
        for (i in 0 until tieCount) {
            val z0 = ((i.toFloat() / tieCount + scrollPhase) % 1f)
            val z1 = (z0 + 0.026f).coerceAtMost(1.24f)
            if (z0 < 0.05f) continue

            val y0 = projectY(z0)
            val y1 = projectY(z1)
            val cx0 = centerXAt(z0)
            val cx1 = centerXAt(z1)
            val hw0 = halfWidthAt(z0)
            val hw1 = halfWidthAt(z1)
            val fade = ((z0 - 0.05f) / 0.20f).coerceIn(0f, 1f)

            // Draw separate crisp railroad ties inside each of the 3 subway lanes!
            for (laneIdx in -1..1) {
                val lCenter = laneIdx * (2f / 3f)
                val l0 = lCenter - 0.27f
                val r0 = lCenter + 0.27f

                // Cast shadow slightly beneath tie
                val tieShadow = Path().apply {
                    moveTo(cx0 + hw0 * l0, y1)
                    lineTo(cx0 + hw0 * r0, y1)
                    lineTo(cx1 + hw1 * r0, y1 + 3.5f * z0)
                    lineTo(cx1 + hw1 * l0, y1 + 3.5f * z0)
                    close()
                }
                drawPath(tieShadow, Color.Black.copy(alpha = 0.34f * fade))

                // 3D beveled metallic/timber tie surface
                val tiePath = Path().apply {
                    moveTo(cx0 + hw0 * l0, y0)
                    lineTo(cx0 + hw0 * r0, y0)
                    lineTo(cx1 + hw1 * r0, y1)
                    lineTo(cx1 + hw1 * l0, y1)
                    close()
                }
                drawPath(
                    path = tiePath,
                    color = Color(0xFF1E293B).copy(alpha = (0.48f + z0 * 0.28f) * fade)
                )
                // Top specular bevel edge of each sleeper
                drawLine(
                    color = atmosphere.sleeperColor.copy(alpha = (0.28f + z0 * 0.42f) * fade),
                    start = Offset(cx0 + hw0 * l0, y0),
                    end = Offset(cx0 + hw0 * r0, y0),
                    strokeWidth = 1.2f + z0 * 2.2f
                )
            }
        }

        // 6. Photorealistic Twin Metallic Chrome Subway Steel Rails (With Traveling Specular Reflections!)
        for (laneIdx in -1..1) {
            val laneCenterFrac = laneIdx * (2f / 3f)
            for (railSide in listOf(-0.20f, 0.20f)) {
                val railFrac = laneCenterFrac + railSide
                val startPt = Offset(vanishingX + topHalfW * railFrac, trackTopY + 6f)
                val endPt = Offset(botCenterX + botHalfExtended * railFrac, trackBotY)

                // Dark ground recess under steel rail
                drawLine(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.58f)),
                        startY = trackTopY,
                        endY = trackBotY
                    ),
                    start = startPt,
                    end = endPt,
                    strokeWidth = 7.5f
                )
                // Brushed steel body
                drawLine(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0xFF64748B).copy(alpha = 0.72f),
                            Color(0xFFCBD5E1).copy(alpha = 0.88f)
                        ),
                        startY = trackTopY,
                        endY = trackBotY
                    ),
                    start = startPt,
                    end = endPt,
                    strokeWidth = 3.6f
                )
                // Bright chrome top edge highlight
                drawLine(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.55f),
                            Color.White.copy(alpha = 0.90f)
                        ),
                        startY = trackTopY,
                        endY = trackBotY
                    ),
                    start = startPt,
                    end = endPt,
                    strokeWidth = 1.5f
                )

                // Moving high-speed specular gleam traveling along each steel rail!
                val glintZ0 = ((scrollPhase * 1.4f + (laneIdx + 1) * 0.27f) % 1f)
                val glintZ1 = (glintZ0 + 0.10f).coerceAtMost(1.18f)
                if (glintZ0 > 0.08f) {
                    val gp0 = Offset(centerXAt(glintZ0) + halfWidthAt(glintZ0) * railFrac, projectY(glintZ0))
                    val gp1 = Offset(centerXAt(glintZ1) + halfWidthAt(glintZ1) * railFrac, projectY(glintZ1))
                    drawLine(
                        color = Color.White.copy(alpha = (glintZ0 * 0.95f).coerceAtMost(0.95f)),
                        start = gp0,
                        end = gp1,
                        strokeWidth = 2.6f + glintZ0 * 2.5f,
                        cap = StrokeCap.Round
                    )
                }
            }
        }

        // 7. Outer Sculpted Metallic Curbs with Sleek Neon Rim Bloom
        for (side in listOf(-1f, 1f)) {
            val sTop = Offset(vanishingX + side * topHalfW, trackTopY)
            val sBot = Offset(botCenterX + side * botHalfExtended, trackBotY)
            drawLine(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, atmosphere.trackAccent.copy(alpha = 0.42f), atmosphere.trackAccent.copy(alpha = 0.65f)),
                    startY = trackTopY,
                    endY = trackBotY
                ),
                start = sTop,
                end = sBot,
                strokeWidth = 16f,
                cap = StrokeCap.Round
            )
            drawLine(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.85f), atmosphere.trackAccent),
                    startY = trackTopY,
                    endY = trackBotY
                ),
                start = sTop,
                end = sBot,
                strokeWidth = 5.5f,
                cap = StrokeCap.Round
            )
        }

        // 8. Crisp Energy Lane Dividers with Scrolling Dash Lights
        for (div in listOf(-1f / 3f, 1f / 3f)) {
            drawLine(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, atmosphere.trackAccent.copy(alpha = 0.48f)),
                    startY = trackTopY,
                    endY = trackBotY
                ),
                start = Offset(vanishingX + topHalfW * div, trackTopY),
                end = Offset(botCenterX + botHalfExtended * div, trackBotY),
                strokeWidth = 2.6f
            )
            for (p in 0..7) {
                val pz0 = ((p / 8f + scrollPhase) % 1f)
                val pz1 = (pz0 + 0.048f).coerceAtMost(1.18f)
                if (pz0 < 0.06f) continue
                val sPt = Offset(centerXAt(pz0) + halfWidthAt(pz0) * div, projectY(pz0))
                val ePt = Offset(centerXAt(pz1) + halfWidthAt(pz1) * div, projectY(pz1))
                drawLine(
                    color = Color.White.copy(alpha = (0.28f + pz0 * 0.65f).coerceAtMost(0.92f)),
                    start = sPt,
                    end = ePt,
                    strokeWidth = 2.0f + pz0 * 3.8f,
                    cap = StrokeCap.Round
                )
            }
        }

        // 9. Expanding 3D Perspective Shockwave Rings (Fast-Drop Slam / Shield Shatter / Jump Launch!)
        shockwaves.forEach { wave ->
            val p = wave.progress.coerceIn(0f, 1f)
            val alpha = (1f - p).pow(1.4f) * 0.88f
            val hw = halfWidthAt(0.96f)
            val laneW = (hw * 2f) / 3f
            val cx = centerXAt(0.96f) + wave.laneXNorm * laneW
            val rx = 46f + p * 235f
            val ry = 16f + p * 76f
            drawOval(
                color = wave.color.copy(alpha = alpha),
                topLeft = Offset(cx - rx, playerY - ry * 0.5f),
                size = Size(rx * 2f, ry),
                style = Stroke(width = (8.5f * (1f - p)).coerceAtLeast(2f))
            )
        }

        // 10. Sleek Translucent Perspective Energy Tunnel Ribs (Appears on High Speed / Combo / Sci-Fi Zones!)
        val showTunnelRibs = atmosphere.zoneIndex >= 1 || combo >= 3 || stageNumber in listOf(2, 6, 8, 12, 17, 20)
        if (showTunnelRibs) {
            for (a in 0..2) {
                val az = ((a / 3f + scrollPhase * 0.90f) % 1f)
                if (az < 0.10f) continue
                val ay = projectY(az)
                val acx = centerXAt(az)
                val ahw = halfWidthAt(az) * 1.16f
                val archHeight = 148f * (0.25f + az.pow(1.3f) * 1.25f)
                val fade = ((az - 0.10f) / 0.25f).coerceIn(0f, 1f)
                val archPath = Path().apply {
                    moveTo(acx - ahw, ay)
                    lineTo(acx - ahw, ay - archHeight * 0.65f)
                    quadraticTo(acx, ay - archHeight * 1.26f, acx + ahw, ay - archHeight * 0.65f)
                    lineTo(acx + ahw, ay)
                }
                drawPath(
                    path = archPath,
                    color = atmosphere.trackAccent.copy(alpha = (0.10f + az * 0.24f) * fade),
                    style = Stroke(width = 2.0f + az * 5.2f, cap = StrokeCap.Round)
                )
            }
        }

        // 11. Atmospheric Floating Light Bokeh / Dust Particles Drifting in 3D Depth
        for (m in 0..16) {
            val seed = m * 1.91f
            val mx = ((sin(timeSec * 0.55f + seed) * 0.46f + 0.5f) * w)
            val my = (horizonY * 0.25f + ((timeSec * 42f + m * 79f) % (h * 0.75f)))
            val mAlpha = (0.18f + 0.42f * sin(timeSec * 2.8f + seed)).coerceIn(0f, 0.62f)
            val radius = 2.2f + (m % 3) * 1.6f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = mAlpha), atmosphere.trackAccent.copy(alpha = mAlpha * 0.4f), Color.Transparent),
                    center = Offset(mx, my),
                    radius = radius * 2.2f
                ),
                radius = radius * 2.2f,
                center = Offset(mx, my)
            )
        }

        // 12. Peripheral High-Speed Motion Lines (Intensifies smoothly with Combo & Velocity!)
        val effectiveSpeedAlpha = (atmosphere.speedLineAlpha + (combo - 1) * 0.06f).coerceIn(0.12f, 0.68f)
        for (s in 0..9) {
            val side = if (s % 2 == 0) -1f else 1f
            val phase = (scrollPhase * 2.5f + s * 0.137f) % 1f
            val startX = vanishingX + side * (w * 0.30f + phase * w * 0.28f)
            val startY = horizonY + phase * (h - horizonY) * 0.88f
            val endX = startX + side * (26f + phase * 46f)
            val endY = startY + (52f + phase * 100f)
            val lineColor = if (combo >= 4) Color(0xFFFEF08A) else Color.White
            drawLine(
                color = lineColor.copy(alpha = (1f - abs(phase - 0.5f) * 2f) * effectiveSpeedAlpha),
                start = Offset(startX, startY),
                end = Offset(endX, endY),
                strokeWidth = 2.0f + phase * 2.8f,
                cap = StrokeCap.Round
            )
        }

        // 13. Subtle Cinematic Lens Vignette (Adds AAA filmic depth & pops foreground HUD/character!)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = 0.28f)),
                center = Offset(w * 0.5f, h * 0.48f),
                radius = h * 0.72f
            )
        )
    }
}
