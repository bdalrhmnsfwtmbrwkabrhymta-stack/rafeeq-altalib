package com.example.ui.screens.ai

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.ai.WhiteboardAnimatedScene
import com.example.domain.ai.WhiteboardDiagramNode
import com.example.domain.ai.WhiteboardSceneLayout
import com.example.domain.ai.WhiteboardSceneScriptBuilder
import com.example.domain.ai.WhiteboardVectorIcon
import com.example.ui.theme.ReadexProFontFamily
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private val WbCardBg = Color(0xFFFCFCFE)
private val WbBorder = Color(0xFFE2E8F0)
private val WbInkDark = Color(0xFF1E293B)
private val WbInkMuted = Color(0xFF64748B)
private val WbBlue = Color(0xFF2563EB)
private val WbRed = Color(0xFFDC2626)
private val WbGreen = Color(0xFF16A34A)
private val WbYellowHi = Color(0xFFFEF08A)
private val WbGoldStar = Color(0xFFF59E0B)

/**
 * مشغّل فيلم السبورة المتحركة باليد والقلم (مطابق تماماً لفيديو «درسك يتشرح على السبورة»):
 * - كارت سبورة أبيض مستدير الحواف بشريط تقدم متعدد الألوان في الأعلى (قابل للنقر للتنقل بين المشاهد).
 * - يد كرتونية بكم أزرق تمسك قلماً أبيض وأزرق تكتب العناوين العربية بانسيابية من اليمين لليسار (بدون تقطيع حروف)،
 *   تمرر قلم الـ Highlighter الأصفر، ترسم الصناديق والأسهم والرسوم المتجهية والدائرة الحمراء وعلامات الصح ✓.
 * - انتقال مسح أفقي ناعم بين المشاهد + مزامنة اختيارية مع صوت فهيم.
 */
@Composable
fun WhiteboardHandMoviePlayer(
    lessonTitle: String,
    scenes: List<WhiteboardAnimatedScene>,
    isDemoMode: Boolean = false,
    autoLoop: Boolean = isDemoMode,
    showControls: Boolean = !isDemoMode,
    canvasHeight: Dp = if (isDemoMode) 270.dp else 330.dp,
    isVoiceActive: Boolean = false,
    onSceneChanged: ((Int, WhiteboardAnimatedScene) -> Unit)? = null,
    onSpeakCurrentScene: ((WhiteboardAnimatedScene) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val safeScenes = remember(scenes) {
        scenes.ifEmpty { WhiteboardSceneScriptBuilder.buildWaterCycleDemoScenes() }
    }

    var currentIndex by remember(safeScenes) { mutableIntStateOf(0) }
    var previousIndex by remember(safeScenes) { mutableIntStateOf(-1) }
    var isPlaying by remember(safeScenes) { mutableStateOf(true) }
    var restartTick by remember { mutableIntStateOf(0) }

    val sceneProgress = remember { Animatable(0f) }
    val wipeProgress = remember { Animatable(1f) }

    val safeIndex = currentIndex.coerceIn(0, safeScenes.lastIndex)
    val activeScene = safeScenes[safeIndex]

    LaunchedEffect(safeIndex, safeScenes) {
        onSceneChanged?.invoke(safeIndex, activeScene)
    }

    LaunchedEffect(safeIndex, isPlaying, restartTick, safeScenes) {
        if (!isPlaying) return@LaunchedEffect

        if (previousIndex >= 0 && previousIndex != safeIndex) {
            wipeProgress.snapTo(0f)
            wipeProgress.animateTo(1f, animationSpec = tween(360, easing = LinearEasing))
        } else {
            wipeProgress.snapTo(1f)
        }

        if (sceneProgress.value >= 0.99f) {
            sceneProgress.snapTo(0f)
        }

        val durationMs = when (activeScene.layout) {
            WhiteboardSceneLayout.INTRO_HERO -> 4200
            WhiteboardSceneLayout.CONCEPT_DEFINITION -> 4900
            WhiteboardSceneLayout.DIAGRAM_CYCLE_4,
            WhiteboardSceneLayout.STEPS_CYCLE_4 -> 5600
            WhiteboardSceneLayout.COMPARISON_VS -> 5500
            WhiteboardSceneLayout.KEY_FACT_CALLOUT -> 4600
            WhiteboardSceneLayout.SUMMARY_CHECKLIST -> 5200
        }
        val remainingMs = ((1f - sceneProgress.value) * durationMs).toInt().coerceAtLeast(350)
        sceneProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = remainingMs, easing = LinearEasing)
        )

        delay(if (isDemoMode) 1150L else 1550L)

        if (isPlaying) {
            if (safeIndex < safeScenes.lastIndex) {
                previousIndex = safeIndex
                sceneProgress.snapTo(0f)
                currentIndex = safeIndex + 1
            } else if (autoLoop) {
                previousIndex = safeIndex
                sceneProgress.snapTo(0f)
                currentIndex = 0
            } else {
                isPlaying = false
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag(if (isDemoMode) "whiteboard_demo_movie_card" else "whiteboard_active_movie_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = WbCardBg,
            border = BorderStroke(1.3.dp, WbBorder),
            shadowElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                // 1. Multi-color Segmented Story Progress Bar (tappable!)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    val segColors = listOf(
                        Color(0xFF2563EB),
                        Color(0xFFDC2626),
                        Color(0xFF0D9488),
                        Color(0xFF7C3AED),
                        Color(0xFFD97706),
                        Color(0xFF16A34A),
                        Color(0xFF0EA5E9)
                    )
                    safeScenes.forEachIndexed { idx, scene ->
                        val segFill = when {
                            idx < safeIndex -> 1f
                            idx == safeIndex -> sceneProgress.value.coerceIn(0f, 1f)
                            else -> 0f
                        }
                        val barColor = if (scene.accentHex != 0L) Color(scene.accentHex) else segColors[idx % segColors.size]
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(5.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color(0xFFE2E8F0))
                                .clickable {
                                    previousIndex = safeIndex
                                    currentIndex = idx
                                    isPlaying = true
                                    restartTick++
                                }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(segFill)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(barColor)
                            )
                        }
                    }
                }

                // 2. Top Whiteboard Header Strip: Title + Dark "فهيم" Pill
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = lessonTitle.ifBlank { activeScene.headerTitle },
                        fontFamily = ReadexProFontFamily,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = WbInkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xFF1E293B)
                    ) {
                        Text(
                            text = "فهيم",
                            fontFamily = ReadexProFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }

                // 3. Main 60 FPS Animated Hand-Drawing Canvas
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(canvasHeight)
                        .clip(RoundedCornerShape(16.dp))
                        .background(WbCardBg)
                        .clickable {
                            isPlaying = !isPlaying
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawSubtleDotGrid()

                        val wipe = wipeProgress.value.coerceIn(0f, 1f)
                        val slideOffsetX = (1f - wipe) * size.width * 0.18f

                        var penTip: Offset? = null
                        var isPenWriting = false

                        withTransform({
                            translate(left = slideOffsetX, top = 0f)
                        }) {
                            val result = drawAnimatedSceneContent(
                                scene = activeScene,
                                progress = sceneProgress.value.coerceIn(0f, 1f)
                            )
                            penTip = result.first
                            isPenWriting = result.second
                        }

                        val activeTip = penTip
                        if (activeTip != null && sceneProgress.value < 0.96f) {
                            val exitBlend = ((sceneProgress.value - 0.88f) / 0.08f).coerceIn(0f, 1f)
                            val targetPos = Offset(
                                x = lerpF(activeTip.x + slideOffsetX, size.width * 1.12f, exitBlend),
                                y = lerpF(activeTip.y, size.height * 1.12f, exitBlend)
                            )
                            drawAnimatedMarkerHand(
                                tip = targetPos,
                                inkColor = Color(activeScene.accentHex),
                                progress = sceneProgress.value,
                                isWriting = isPenWriting && exitBlend < 0.1f
                            )
                        }
                    }

                    // Bottom-left badge ("مثال" in demo mode, scene counter in live mode)
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xFFF1F5F9),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = if (isDemoMode) "مثال" else "مشهد ${safeIndex + 1}/${safeScenes.size}",
                            fontFamily = ReadexProFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = WbInkMuted,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }

        // 4. Interactive Playback Controls Bar
        if (showControls) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                border = BorderStroke(1.dp, WbBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                if (safeIndex > 0) {
                                    previousIndex = safeIndex
                                    currentIndex = safeIndex - 1
                                    isPlaying = true
                                    restartTick++
                                }
                            },
                            enabled = safeIndex > 0,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = "المشهد السابق",
                                tint = if (safeIndex > 0) WbInkDark else Color(0xFFCBD5E1)
                            )
                        }

                        Surface(
                            onClick = {
                                if (!isPlaying && sceneProgress.value >= 0.99f && safeIndex == safeScenes.lastIndex) {
                                    previousIndex = safeIndex
                                    currentIndex = 0
                                    restartTick++
                                }
                                isPlaying = !isPlaying
                            },
                            shape = CircleShape,
                            color = WbBlue,
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("whiteboard_movie_play_pause")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlaying) "إيقاف مؤقت" else "تشغيل",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                if (safeIndex < safeScenes.lastIndex) {
                                    previousIndex = safeIndex
                                    currentIndex = safeIndex + 1
                                    isPlaying = true
                                    restartTick++
                                }
                            },
                            enabled = safeIndex < safeScenes.lastIndex,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ChevronLeft,
                                contentDescription = "المشهد التالي",
                                tint = if (safeIndex < safeScenes.lastIndex) WbInkDark else Color(0xFFCBD5E1)
                            )
                        }
                    }

                    Text(
                        text = activeScene.headerTitle,
                        fontFamily = ReadexProFontFamily,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = WbInkDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 6.dp)
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                previousIndex = -1
                                isPlaying = true
                                restartTick++
                            },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Replay,
                                contentDescription = "إعادة رسم المشهد",
                                tint = WbBlue,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        if (onSpeakCurrentScene != null) {
                            IconButton(
                                onClick = { onSpeakCurrentScene(activeScene) },
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(
                                    imageVector = if (isVoiceActive) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                                    contentDescription = "نطق المشهد",
                                    tint = if (isVoiceActive) WbBlue else WbInkMuted,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawSubtleDotGrid() {
    val step = 22.dp.toPx()
    val dotColor = Color(0xFFE2E8F0).copy(alpha = 0.7f)
    var x = step
    while (x < size.width) {
        var y = step
        while (y < size.height) {
            drawCircle(color = dotColor, radius = 1.1.dp.toPx(), center = Offset(x, y))
            y += step
        }
        x += step
    }
}

/**
 * يرسم المشهد النشط تدريجياً ويعيد (موضع سن القلم الحالي، هل يكتب الآن)
 */
private fun DrawScope.drawAnimatedSceneContent(
    scene: WhiteboardAnimatedScene,
    progress: Float
): Pair<Offset?, Boolean> {
    return when (scene.layout) {
        WhiteboardSceneLayout.INTRO_HERO -> drawIntroHeroScene(scene, progress)
        WhiteboardSceneLayout.CONCEPT_DEFINITION -> drawConceptDefinitionScene(scene, progress)
        WhiteboardSceneLayout.DIAGRAM_CYCLE_4 -> drawDiagramCycle4Scene(scene, progress)
        WhiteboardSceneLayout.STEPS_CYCLE_4 -> drawStepsCycle4Scene(scene, progress)
        WhiteboardSceneLayout.COMPARISON_VS -> drawComparisonVsScene(scene, progress)
        WhiteboardSceneLayout.KEY_FACT_CALLOUT -> drawKeyFactCalloutScene(scene, progress)
        WhiteboardSceneLayout.SUMMARY_CHECKLIST -> drawSummaryChecklistScene(scene, progress)
    }
}

private fun DrawScope.drawIntroHeroScene(
    scene: WhiteboardAnimatedScene,
    p: Float
): Pair<Offset?, Boolean> {
    val accent = Color(scene.accentHex)
    val cx = size.width * 0.5f

    // Phase 1 (0..0.32): Big Arabic Title written right-to-left
    val titleP = phase(p, 0.0f, 0.34f)
    val titleTip = drawArabicTextRtlReveal(
        text = scene.headerTitle,
        centerX = cx,
        baselineY = size.height * 0.25f,
        textSizePx = (size.width * 0.068f).coerceIn(19.sp.toPx(), 27.sp.toPx()),
        color = WbInkDark,
        bold = true,
        reveal = titleP
    )

    // Phase 2 (0.30..0.55): Subtitle
    val subP = phase(p, 0.30f, 0.55f)
    val subTip = if (scene.subtitle.isNotBlank()) {
        drawArabicTextRtlReveal(
            text = scene.subtitle,
            centerX = cx,
            baselineY = size.height * 0.38f,
            textSizePx = (size.width * 0.042f).coerceIn(12.5.sp.toPx(), 16.sp.toPx()),
            color = WbInkMuted,
            bold = false,
            reveal = subP
        )
    } else null

    // Phase 3 (0.52..0.88): Soft Pastel Circle + Hero Vector Icon + Twinkling Stars
    val iconP = phase(p, 0.50f, 0.88f)
    val iconCenter = Offset(cx, size.height * 0.68f)
    val circleR = minOf(size.width, size.height) * 0.19f
    var iconTip: Offset? = null
    if (iconP > 0.01f) {
        drawCircle(
            color = accent.copy(alpha = 0.12f * iconP),
            radius = circleR * (0.7f + 0.3f * iconP),
            center = iconCenter
        )
        drawArc(
            color = accent.copy(alpha = 0.5f),
            startAngle = -90f,
            sweepAngle = 360f * phase(iconP, 0f, 0.45f),
            useCenter = false,
            topLeft = Offset(iconCenter.x - circleR, iconCenter.y - circleR),
            size = Size(circleR * 2, circleR * 2),
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
        )
        iconTip = drawWhiteboardVectorIcon(
            icon = scene.primaryIcon,
            center = iconCenter,
            radius = circleR * 0.62f,
            progress = phase(iconP, 0.25f, 1f),
            tint = accent
        )
    }

    val starP = phase(p, 0.78f, 0.96f)
    if (starP > 0.05f) {
        drawFourPointStar(Offset(cx - circleR * 1.45f, iconCenter.y - circleR * 0.5f), 8.dp.toPx() * starP, WbGoldStar)
        drawFourPointStar(Offset(cx + circleR * 1.45f, iconCenter.y + circleR * 0.25f), 6.5.dp.toPx() * starP, WbGoldStar)
        drawFourPointStar(Offset(cx + circleR * 1.15f, iconCenter.y - circleR * 0.85f), 5.dp.toPx() * starP, accent)
    }

    val tip = when {
        p < 0.34f -> titleTip
        p < 0.55f -> subTip ?: titleTip
        else -> iconTip ?: Offset(iconCenter.x, iconCenter.y)
    }
    return tip to (p < 0.90f)
}

private fun DrawScope.drawConceptDefinitionScene(
    scene: WhiteboardAnimatedScene,
    p: Float
): Pair<Offset?, Boolean> {
    val accent = Color(scene.accentHex)
    val cx = size.width * 0.5f

    // Phase 1 (0..0.30): Rounded Concept Frame + Title inside
    val boxP = phase(p, 0.0f, 0.30f)
    val boxW = size.width * 0.44f
    val boxH = size.height * 0.19f
    val boxLeft = cx - boxW / 2f
    val boxTop = size.height * 0.11f

    val boxTip = if (boxP > 0.01f) {
        drawRoundRect(
            color = accent.copy(alpha = 0.09f * boxP),
            topLeft = Offset(boxLeft, boxTop),
            size = Size(boxW, boxH),
            cornerRadius = CornerRadius(14.dp.toPx())
        )
        val borderTip = drawProgressiveRoundedRect(
            left = boxLeft,
            top = boxTop,
            width = boxW,
            height = boxH,
            radius = 14.dp.toPx(),
            progress = phase(boxP, 0f, 0.6f),
            color = accent,
            strokeWidth = 2.6.dp.toPx()
        )
        val textTip = drawArabicTextRtlReveal(
            text = scene.conceptBoxText.ifBlank { scene.headerTitle },
            centerX = cx,
            baselineY = boxTop + boxH * 0.66f,
            textSizePx = (size.width * 0.056f).coerceIn(16.sp.toPx(), 22.sp.toPx()),
            color = accent,
            bold = true,
            reveal = phase(boxP, 0.45f, 1f)
        )
        if (boxP < 0.6f) borderTip else textTip
    } else null

    // Phase 2 (0.28..0.42): Downward Curved Arrow
    val arrowP = phase(p, 0.28f, 0.42f)
    val arrowTip = if (arrowP > 0.01f) {
        drawAnimatedCurvedArrow(
            start = Offset(cx, boxTop + boxH + 4.dp.toPx()),
            control = Offset(cx + 12.dp.toPx(), size.height * 0.39f),
            end = Offset(cx, size.height * 0.46f),
            progress = arrowP,
            color = WbInkDark
        )
    } else null

    // Phase 3 (0.40..0.78): Yellow Highlighter Sweep + Definition Lines
    val hiP = phase(p, 0.40f, 0.62f)
    val textP = phase(p, 0.50f, 0.80f)
    val bodyLines = wrapArabicLines(scene.highlightBody.ifBlank { scene.subtitle }, maxCharsPerLine = 26).take(3)
    val startY = size.height * 0.56f
    val lineSpacing = size.height * 0.115f
    var textTip: Offset? = null

    bodyLines.forEachIndexed { idx, line ->
        val y = startY + idx * lineSpacing
        val lineHiP = phase(hiP, idx * 0.25f, (idx + 1) * 0.35f + 0.2f)
        if (lineHiP > 0.01f) {
            val hlW = size.width * 0.64f * lineHiP
            val hlRight = size.width * 0.88f
            drawRoundRect(
                color = WbYellowHi.copy(alpha = 0.85f),
                topLeft = Offset(hlRight - hlW, y - 16.dp.toPx()),
                size = Size(hlW, 22.dp.toPx()),
                cornerRadius = CornerRadius(6.dp.toPx())
            )
        }
        val lineTextP = phase(textP, idx * 0.3f, (idx + 1) * 0.36f)
        val tTip = drawArabicTextRtlReveal(
            text = line,
            centerX = size.width * 0.56f,
            baselineY = y,
            textSizePx = (size.width * 0.043f).coerceIn(13.sp.toPx(), 16.5.sp.toPx()),
            color = WbInkDark,
            bold = true,
            reveal = lineTextP
        )
        if (lineTextP in 0.01f..0.99f) textTip = tTip
    }

    // Phase 4 (0.74..0.94): Side Vector Icon on Left
    val iconP = phase(p, 0.72f, 0.94f)
    val sideCenter = Offset(size.width * 0.16f, size.height * 0.64f)
    val sideTip = if (iconP > 0.01f) {
        drawCircle(
            color = accent.copy(alpha = 0.10f * iconP),
            radius = 28.dp.toPx() * iconP,
            center = sideCenter
        )
        drawWhiteboardVectorIcon(
            icon = scene.primaryIcon,
            center = sideCenter,
            radius = 20.dp.toPx(),
            progress = iconP,
            tint = accent
        )
    } else null

    val tip = when {
        p < 0.30f -> boxTip
        p < 0.42f -> arrowTip
        p < 0.78f -> textTip ?: Offset(size.width * 0.3f, startY)
        else -> sideTip
    }
    return tip to (p < 0.93f)
}

private fun DrawScope.drawDiagramCycle4Scene(
    scene: WhiteboardAnimatedScene,
    p: Float
): Pair<Offset?, Boolean> {
    val cx = size.width * 0.5f
    val titleP = phase(p, 0.0f, 0.20f)
    val titleTip = drawArabicTextRtlReveal(
        text = scene.headerTitle,
        centerX = cx,
        baselineY = size.height * 0.14f,
        textSizePx = (size.width * 0.056f).coerceIn(16.sp.toPx(), 21.sp.toPx()),
        color = WbInkDark,
        bold = true,
        reveal = titleP
    )

    // Wavy ground horizon line
    val waveP = phase(p, 0.18f, 0.32f)
    if (waveP > 0.01f) {
        val wavePath = Path()
        val yBase = size.height * 0.87f
        val startX = size.width * 0.10f
        val endX = startX + (size.width * 0.80f) * waveP
        wavePath.moveTo(startX, yBase)
        var x = startX
        while (x <= endX) {
            val y = yBase + sin((x - startX) * 0.06f) * 3.5.dp.toPx()
            wavePath.lineTo(x, y)
            x += 5f
        }
        drawPath(
            path = wavePath,
            color = Color(0xFF94A3B8).copy(alpha = 0.55f),
            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
        )
    }

    val nodes = scene.nodes.take(4).ifEmpty {
        listOf(
            WhiteboardDiagramNode("الخطوة 1", WhiteboardVectorIcon.SUN, "تحوّل", 0xFF2563EBL),
            WhiteboardDiagramNode("الخطوة 2", WhiteboardVectorIcon.CLOUD, "انتقال", 0xFFDC2626L),
            WhiteboardDiagramNode("الخطوة 3", WhiteboardVectorIcon.MOUNTAIN, "تطبيق", 0xFF7C3AEDL),
            WhiteboardDiagramNode("الخطوة 4", WhiteboardVectorIcon.WAVES, "نتيجة", 0xFF059669L)
        )
    }

    // 2x2 Grid positions (Clockwise from Top-Right for Arabic flow)
    val positions = listOf(
        Offset(size.width * 0.72f, size.height * 0.36f),
        Offset(size.width * 0.28f, size.height * 0.36f),
        Offset(size.width * 0.28f, size.height * 0.72f),
        Offset(size.width * 0.72f, size.height * 0.72f)
    )
    val nodeR = minOf(size.width, size.height) * 0.115f
    var activeTip: Offset? = titleTip

    nodes.forEachIndexed { idx, node ->
        val nStart = 0.22f + idx * 0.15f
        val nP = phase(p, nStart, nStart + 0.15f)
        val pos = positions[idx % positions.size]
        val col = Color(node.colorHex)
        if (nP > 0.01f) {
            drawCircle(color = col.copy(alpha = 0.13f * nP), radius = nodeR, center = pos)
            drawArc(
                color = col,
                startAngle = -90f,
                sweepAngle = 360f * nP,
                useCenter = false,
                topLeft = Offset(pos.x - nodeR, pos.y - nodeR),
                size = Size(nodeR * 2, nodeR * 2),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )
            val iTip = drawWhiteboardVectorIcon(
                icon = node.icon,
                center = pos,
                radius = nodeR * 0.56f,
                progress = phase(nP, 0.2f, 1f),
                tint = col
            )
            drawArabicTextRtlReveal(
                text = node.label,
                centerX = pos.x,
                baselineY = pos.y + nodeR + 15.dp.toPx(),
                textSizePx = 12.sp.toPx(),
                color = WbInkDark,
                bold = true,
                reveal = phase(nP, 0.45f, 1f)
            )
            if (nP in 0.01f..0.99f) activeTip = iTip
        }
    }

    // Curved connecting arrows between the 4 nodes
    val arrowPhase = phase(p, 0.76f, 0.94f)
    if (arrowPhase > 0.01f && nodes.size >= 4) {
        val pairs = listOf(
            Triple(positions[0], positions[1], Offset(cx, size.height * 0.25f)),
            Triple(positions[1], positions[2], Offset(size.width * 0.14f, size.height * 0.54f)),
            Triple(positions[2], positions[3], Offset(cx, size.height * 0.82f)),
            Triple(positions[3], positions[0], Offset(size.width * 0.86f, size.height * 0.54f))
        )
        pairs.forEachIndexed { idx, (a, b, ctrl) ->
            val ap = phase(arrowPhase, idx * 0.22f, idx * 0.22f + 0.34f)
            if (ap > 0.01f) {
                val dirStart = Offset(a.x + (ctrl.x - a.x) * 0.30f, a.y + (ctrl.y - a.y) * 0.30f)
                val dirEnd = Offset(b.x + (ctrl.x - b.x) * 0.30f, b.y + (ctrl.y - b.y) * 0.30f)
                val tip = drawAnimatedCurvedArrow(dirStart, ctrl, dirEnd, ap, WbInkMuted)
                if (ap in 0.01f..0.99f) activeTip = tip
                val edgeTxt = nodes[idx].edgeLabel
                if (edgeTxt.isNotBlank() && ap > 0.6f) {
                    drawArabicTextRtlReveal(
                        text = edgeTxt,
                        centerX = ctrl.x,
                        baselineY = ctrl.y + 3.dp.toPx(),
                        textSizePx = 10.5.sp.toPx(),
                        color = Color(nodes[idx].colorHex),
                        bold = true,
                        reveal = 1f
                    )
                }
            }
        }
    }
    return activeTip to (p < 0.94f)
}

private fun DrawScope.drawStepsCycle4Scene(
    scene: WhiteboardAnimatedScene,
    p: Float
): Pair<Offset?, Boolean> {
    val cx = size.width * 0.5f
    val cy = size.height * 0.58f

    val titleP = phase(p, 0.0f, 0.18f)
    var activeTip = drawArabicTextRtlReveal(
        text = scene.headerTitle,
        centerX = cx,
        baselineY = size.height * 0.13f,
        textSizePx = (size.width * 0.056f).coerceIn(16.sp.toPx(), 21.sp.toPx()),
        color = WbInkDark,
        bold = true,
        reveal = titleP
    )

    val ringRx = size.width * 0.27f
    val ringRy = size.height * 0.25f

    // Faint dotted guide ellipse
    if (p > 0.16f) {
        drawOval(
            color = Color(0xFFCBD5E1).copy(alpha = 0.55f),
            topLeft = Offset(cx - ringRx, cy - ringRy),
            size = Size(ringRx * 2, ringRy * 2),
            style = Stroke(width = 1.5.dp.toPx())
        )
    }

    val nodes = scene.nodes.take(4).ifEmpty {
        listOf(
            WhiteboardDiagramNode("المرحلة 1", WhiteboardVectorIcon.LIGHTBULB, "", 0xFF2563EBL),
            WhiteboardDiagramNode("المرحلة 2", WhiteboardVectorIcon.ATOM, "", 0xFFDC2626L),
            WhiteboardDiagramNode("المرحلة 3", WhiteboardVectorIcon.FORMULA, "", 0xFF16A34AL),
            WhiteboardDiagramNode("المرحلة 4", WhiteboardVectorIcon.STAR, "", 0xFF7C3AEDL)
        )
    }

    // Diamond cycle: Top, Right, Bottom, Left
    val positions = listOf(
        Offset(cx, cy - ringRy),
        Offset(cx + ringRx, cy),
        Offset(cx, cy + ringRy),
        Offset(cx - ringRx, cy)
    )
    val nodeR = minOf(size.width, size.height) * 0.105f

    nodes.forEachIndexed { idx, node ->
        val start = 0.18f + idx * 0.17f
        val np = phase(p, start, start + 0.17f)
        val pos = positions[idx % positions.size]
        val col = Color(node.colorHex)
        if (np > 0.01f) {
            drawCircle(color = Color.White, radius = nodeR + 2.dp.toPx(), center = pos)
            drawCircle(color = col.copy(alpha = 0.14f * np), radius = nodeR, center = pos)
            drawArc(
                color = col,
                startAngle = -90f,
                sweepAngle = 360f * np,
                useCenter = false,
                topLeft = Offset(pos.x - nodeR, pos.y - nodeR),
                size = Size(nodeR * 2, nodeR * 2),
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
            )
            val iTip = drawWhiteboardVectorIcon(
                icon = node.icon,
                center = pos,
                radius = nodeR * 0.54f,
                progress = phase(np, 0.2f, 1f),
                tint = col
            )
            val labelY = if (idx == 0) pos.y - nodeR - 6.dp.toPx() else pos.y + nodeR + 14.dp.toPx()
            drawArabicTextRtlReveal(
                text = node.label,
                centerX = pos.x,
                baselineY = labelY,
                textSizePx = 11.5.sp.toPx(),
                color = WbInkDark,
                bold = true,
                reveal = phase(np, 0.4f, 1f)
            )
            if (np in 0.01f..0.99f) activeTip = iTip
        }
    }

    // Sequential arrows around the cycle
    val arrP = phase(p, 0.78f, 0.94f)
    if (arrP > 0.01f && nodes.size >= 4) {
        val arcs = listOf(
            Triple(Offset(cx + nodeR * 1.1f, cy - ringRy * 0.85f), Offset(cx + ringRx * 0.82f, cy - ringRy * 0.72f), Offset(cx + ringRx * 0.92f, cy - nodeR * 1.1f)),
            Triple(Offset(cx + ringRx * 0.92f, cy + nodeR * 1.1f), Offset(cx + ringRx * 0.82f, cy + ringRy * 0.72f), Offset(cx + nodeR * 1.1f, cy + ringRy * 0.85f)),
            Triple(Offset(cx - nodeR * 1.1f, cy + ringRy * 0.85f), Offset(cx - ringRx * 0.82f, cy + ringRy * 0.72f), Offset(cx - ringRx * 0.92f, cy + nodeR * 1.1f)),
            Triple(Offset(cx - ringRx * 0.92f, cy - nodeR * 1.1f), Offset(cx - ringRx * 0.82f, cy - ringRy * 0.72f), Offset(cx - nodeR * 1.1f, cy - ringRy * 0.85f))
        )
        arcs.forEachIndexed { idx, (s, c, e) ->
            val seg = phase(arrP, idx * 0.22f, idx * 0.22f + 0.34f)
            if (seg > 0.01f) {
                val tip = drawAnimatedCurvedArrow(s, c, e, seg, WbBlue)
                if (seg in 0.01f..0.99f) activeTip = tip
            }
        }
    }

    return activeTip to (p < 0.94f)
}

private fun DrawScope.drawComparisonVsScene(
    scene: WhiteboardAnimatedScene,
    p: Float
): Pair<Offset?, Boolean> {
    val cx = size.width * 0.5f
    var activeTip = drawArabicTextRtlReveal(
        text = scene.headerTitle,
        centerX = cx,
        baselineY = size.height * 0.14f,
        textSizePx = (size.width * 0.056f).coerceIn(16.sp.toPx(), 21.sp.toPx()),
        color = WbInkDark,
        bold = true,
        reveal = phase(p, 0.0f, 0.18f)
    )

    val colW = size.width * 0.42f
    val rightColX = size.width * 0.53f
    val leftColX = size.width * 0.05f
    val headerY = size.height * 0.22f
    val headerH = size.height * 0.14f

    // Right Column (Blue)
    val rColP = phase(p, 0.16f, 0.54f)
    if (rColP > 0.01f) {
        drawRoundRect(
            color = Color(0xFFEFF6FF),
            topLeft = Offset(rightColX, headerY),
            size = Size(colW, size.height * 0.68f * phase(rColP, 0f, 0.45f)),
            cornerRadius = CornerRadius(14.dp.toPx())
        )
        val bTip = drawProgressiveRoundedRect(
            left = rightColX,
            top = headerY,
            width = colW,
            height = headerH,
            radius = 12.dp.toPx(),
            progress = phase(rColP, 0f, 0.35f),
            color = WbBlue,
            strokeWidth = 2.dp.toPx()
        )
        drawArabicTextRtlReveal(
            text = scene.rightColumnTitle.ifBlank { "الأول" },
            centerX = rightColX + colW / 2f,
            baselineY = headerY + headerH * 0.68f,
            textSizePx = 14.sp.toPx(),
            color = WbBlue,
            bold = true,
            reveal = phase(rColP, 0.18f, 0.45f)
        )
        if (rColP < 0.35f) activeTip = bTip

        scene.rightColumnPoints.take(3).forEachIndexed { idx, pt ->
            val rowP = phase(rColP, 0.35f + idx * 0.2f, 0.58f + idx * 0.2f)
            val ry = headerY + headerH + 24.dp.toPx() + idx * 34.dp.toPx()
            if (rowP > 0.01f) {
                drawCheckmarkGlyph(Offset(rightColX + colW - 14.dp.toPx(), ry - 4.dp.toPx()), 6.dp.toPx(), WbBlue, rowP)
                val tTip = drawArabicTextRtlReveal(
                    text = pt.take(24),
                    centerX = rightColX + colW * 0.44f,
                    baselineY = ry,
                    textSizePx = 11.sp.toPx(),
                    color = WbInkDark,
                    bold = false,
                    reveal = rowP
                )
                if (rowP in 0.01f..0.99f) activeTip = tTip
            }
        }
    }

    // Left Column (Red)
    val lColP = phase(p, 0.52f, 0.88f)
    if (lColP > 0.01f) {
        drawRoundRect(
            color = Color(0xFFFEF2F2),
            topLeft = Offset(leftColX, headerY),
            size = Size(colW, size.height * 0.68f * phase(lColP, 0f, 0.45f)),
            cornerRadius = CornerRadius(14.dp.toPx())
        )
        val bTip = drawProgressiveRoundedRect(
            left = leftColX,
            top = headerY,
            width = colW,
            height = headerH,
            radius = 12.dp.toPx(),
            progress = phase(lColP, 0f, 0.35f),
            color = WbRed,
            strokeWidth = 2.dp.toPx()
        )
        drawArabicTextRtlReveal(
            text = scene.leftColumnTitle.ifBlank { "الثاني" },
            centerX = leftColX + colW / 2f,
            baselineY = headerY + headerH * 0.68f,
            textSizePx = 14.sp.toPx(),
            color = WbRed,
            bold = true,
            reveal = phase(lColP, 0.18f, 0.45f)
        )
        if (lColP < 0.35f) activeTip = bTip

        scene.leftColumnPoints.take(3).forEachIndexed { idx, pt ->
            val rowP = phase(lColP, 0.35f + idx * 0.2f, 0.58f + idx * 0.2f)
            val ry = headerY + headerH + 24.dp.toPx() + idx * 34.dp.toPx()
            if (rowP > 0.01f) {
                drawCheckmarkGlyph(Offset(leftColX + colW - 14.dp.toPx(), ry - 4.dp.toPx()), 6.dp.toPx(), WbRed, rowP)
                val tTip = drawArabicTextRtlReveal(
                    text = pt.take(24),
                    centerX = leftColX + colW * 0.44f,
                    baselineY = ry,
                    textSizePx = 11.sp.toPx(),
                    color = WbInkDark,
                    bold = false,
                    reveal = rowP
                )
                if (rowP in 0.01f..0.99f) activeTip = tTip
            }
        }
    }

    // Center Dark "VS" Badge
    val vsP = phase(p, 0.82f, 0.95f)
    if (vsP > 0.05f) {
        val badgeCenter = Offset(cx, headerY + headerH * 0.5f)
        drawCircle(color = WbInkDark, radius = 15.dp.toPx() * vsP, center = badgeCenter)
        drawCenteredTextRaw("VS", badgeCenter.x, badgeCenter.y + 4.dp.toPx(), 11.sp.toPx(), Color.White, true)
    }

    return activeTip to (p < 0.94f)
}

private fun DrawScope.drawKeyFactCalloutScene(
    scene: WhiteboardAnimatedScene,
    p: Float
): Pair<Offset?, Boolean> {
    val cx = size.width * 0.5f

    var activeTip = drawArabicTextRtlReveal(
        text = scene.headerTitle.ifBlank { "معلومة مهمة" },
        centerX = cx,
        baselineY = size.height * 0.16f,
        textSizePx = (size.width * 0.056f).coerceIn(16.sp.toPx(), 21.sp.toPx()),
        color = WbRed,
        bold = true,
        reveal = phase(p, 0.0f, 0.20f)
    )

    // Side Icon in Soft Circle
    val iconP = phase(p, 0.18f, 0.40f)
    val iconCenter = Offset(size.width * 0.20f, size.height * 0.46f)
    if (iconP > 0.01f) {
        drawCircle(color = WbRed.copy(alpha = 0.10f * iconP), radius = 26.dp.toPx() * iconP, center = iconCenter)
        val iTip = drawWhiteboardVectorIcon(scene.primaryIcon, iconCenter, 18.dp.toPx(), iconP, WbRed)
        if (iconP in 0.01f..0.99f) activeTip = iTip
    }

    // Big Bold Value (e.g. "100°C" or Formula)
    val valCenter = Offset(size.width * 0.58f, size.height * 0.47f)
    val valP = phase(p, 0.36f, 0.56f)
    if (valP > 0.01f) {
        val vTip = drawArabicTextRtlReveal(
            text = scene.keyFactValue.ifBlank { "قاعدة أساسية" },
            centerX = valCenter.x,
            baselineY = valCenter.y + 10.dp.toPx(),
            textSizePx = (size.width * 0.088f).coerceIn(22.sp.toPx(), 34.sp.toPx()),
            color = WbInkDark,
            bold = true,
            reveal = valP
        )
        if (valP in 0.01f..0.99f) activeTip = vTip
    }

    // Iconic Hand-Drawn Red Oval Looping Around Value
    val ovalP = phase(p, 0.54f, 0.78f)
    if (ovalP > 0.01f) {
        val rx = size.width * 0.26f
        val ry = size.height * 0.16f
        val sweep = 385f * ovalP
        val path = Path()
        val steps = 48
        var lastPt = Offset(valCenter.x + rx, valCenter.y)
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val angle = (-20f + sweep * t) * (PI / 180.0)
            val wobble = 1f + 0.04f * sin(angle * 3).toFloat()
            val pt = Offset(
                x = valCenter.x + (rx * cos(angle) * wobble).toFloat(),
                y = valCenter.y + (ry * sin(angle) * wobble).toFloat()
            )
            if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
            lastPt = pt
        }
        drawPath(
            path = path,
            color = WbRed,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        if (ovalP in 0.01f..0.99f) activeTip = lastPt
    }

    // Yellow Highlighted Caption Bar Below
    val capP = phase(p, 0.74f, 0.94f)
    if (capP > 0.01f) {
        val capY = size.height * 0.79f
        val barW = size.width * 0.80f * capP
        val rightEdge = size.width * 0.90f
        drawRoundRect(
            color = WbYellowHi.copy(alpha = 0.88f),
            topLeft = Offset(rightEdge - barW, capY - 17.dp.toPx()),
            size = Size(barW, 26.dp.toPx()),
            cornerRadius = CornerRadius(8.dp.toPx())
        )
        val cTip = drawArabicTextRtlReveal(
            text = scene.keyFactCaption.take(44),
            centerX = cx,
            baselineY = capY,
            textSizePx = 13.5.sp.toPx(),
            color = WbInkDark,
            bold = true,
            reveal = phase(capP, 0.25f, 1f)
        )
        if (capP in 0.01f..0.99f) activeTip = cTip
    }

    return activeTip to (p < 0.94f)
}

private fun DrawScope.drawSummaryChecklistScene(
    scene: WhiteboardAnimatedScene,
    p: Float
): Pair<Offset?, Boolean> {
    val cx = size.width * 0.5f
    var activeTip = drawArabicTextRtlReveal(
        text = scene.headerTitle.ifBlank { "الخلاصة" },
        centerX = cx,
        baselineY = size.height * 0.16f,
        textSizePx = (size.width * 0.062f).coerceIn(18.sp.toPx(), 23.sp.toPx()),
        color = WbGreen,
        bold = true,
        reveal = phase(p, 0.0f, 0.20f)
    )

    // Twinkling Gold Stars Flanking "الخلاصة"
    val starP = phase(p, 0.12f, 0.26f)
    if (starP > 0.05f) {
        drawFourPointStar(Offset(cx - 64.dp.toPx(), size.height * 0.14f), 8.dp.toPx() * starP, WbGoldStar)
        drawFourPointStar(Offset(cx + 64.dp.toPx(), size.height * 0.14f), 8.dp.toPx() * starP, WbGoldStar)
    }

    val bullets = scene.summaryBullets.take(3).ifEmpty {
        listOf("فهم الفكرة الأساسية للدرس بوضوح", "التركيز على القوانين والخطوات", "التدرب على مثال محلول")
    }

    val startY = size.height * 0.36f
    val rowGap = size.height * 0.20f
    val checkX = size.width * 0.88f

    bullets.forEachIndexed { idx, bullet ->
        val rowStart = 0.20f + idx * 0.24f
        val rowP = phase(p, rowStart, rowStart + 0.24f)
        val y = startY + idx * rowGap
        if (rowP > 0.01f) {
            drawRoundRect(
                color = Color(0xFFECFDF5).copy(alpha = 0.75f * rowP),
                topLeft = Offset(size.width * 0.06f, y - 19.dp.toPx()),
                size = Size(size.width * 0.88f, 34.dp.toPx()),
                cornerRadius = CornerRadius(12.dp.toPx())
            )
            val cCenter = Offset(checkX, y - 2.dp.toPx())
            val cR = 11.dp.toPx()
            drawCircle(color = WbGreen.copy(alpha = 0.18f), radius = cR * phase(rowP, 0f, 0.45f), center = cCenter)
            drawCheckmarkGlyph(cCenter, 6.5.dp.toPx(), WbGreen, phase(rowP, 0.1f, 0.55f))
            val bTip = drawArabicTextRtlReveal(
                text = bullet.take(40),
                centerX = size.width * 0.45f,
                baselineY = y + 3.dp.toPx(),
                textSizePx = 13.sp.toPx(),
                color = WbInkDark,
                bold = true,
                reveal = phase(rowP, 0.25f, 1f)
            )
            if (rowP in 0.01f..0.99f) activeTip = bTip
        }
    }

    return activeTip to (p < 0.94f)
}

/**
 * كتابة نص عربي بكشف أفقي من اليمين إلى اليسار (Right-to-Left Clip) بحيث تظل الحروف المتصلة سليمة 100%
 * مع إرجاع الإحداثي الدقيق لسن القلم على الحافة اليسرى للكتابة!
 */
private fun DrawScope.drawArabicTextRtlReveal(
    text: String,
    centerX: Float,
    baselineY: Float,
    textSizePx: Float,
    color: Color,
    bold: Boolean,
    reveal: Float
): Offset? {
    if (text.isBlank() || reveal <= 0.005f) return null
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color.toArgb()
        this.textSize = textSizePx
        this.textAlign = Paint.Align.CENTER
        this.typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }
    val maxAllowedWidth = size.width * 0.86f
    val rawWidth = paint.measureText(text)
    if (rawWidth > maxAllowedWidth && rawWidth > 1f) {
        paint.textSize = (textSizePx * (maxAllowedWidth / rawWidth)).coerceAtLeast(10.sp.toPx())
    }
    val textW = paint.measureText(text)
    val leftEdge = centerX - textW / 2f
    val rightEdge = centerX + textW / 2f
    val revealedLeft = rightEdge - textW * reveal.coerceIn(0f, 1f)

    val canvas = drawContext.canvas.nativeCanvas
    canvas.save()
    canvas.clipRect(
        revealedLeft - 2f,
        baselineY - paint.textSize * 1.35f,
        rightEdge + 4f,
        baselineY + paint.textSize * 0.55f
    )
    canvas.drawText(text, centerX, baselineY, paint)
    canvas.restore()

    val jitterY = sin(reveal * 34f) * 2.5f
    return Offset(revealedLeft.coerceIn(leftEdge, rightEdge), baselineY - paint.textSize * 0.25f + jitterY)
}

private fun DrawScope.drawCenteredTextRaw(
    text: String,
    centerX: Float,
    baselineY: Float,
    textSizePx: Float,
    color: Color,
    bold: Boolean
) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color.toArgb()
        this.textSize = textSizePx
        this.textAlign = Paint.Align.CENTER
        this.typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }
    drawContext.canvas.nativeCanvas.drawText(text, centerX, baselineY, paint)
}

private fun DrawScope.drawProgressiveRoundedRect(
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    radius: Float,
    progress: Float,
    color: Color,
    strokeWidth: Float
): Offset {
    val fullPath = Path().apply {
        addRoundRect(
            androidx.compose.ui.geometry.RoundRect(
                rect = Rect(left, top, left + width, top + height),
                cornerRadius = CornerRadius(radius, radius)
            )
        )
    }
    val pm = PathMeasure()
    pm.setPath(fullPath, false)
    val seg = Path()
    val stopDist = pm.length * progress.coerceIn(0f, 1f)
    pm.getSegment(0f, stopDist, seg, true)
    drawPath(seg, color = color, style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
    return pm.getPosition(stopDist)
}

private fun DrawScope.drawAnimatedCurvedArrow(
    start: Offset,
    control: Offset,
    end: Offset,
    progress: Float,
    color: Color
): Offset {
    val fullPath = Path().apply {
        moveTo(start.x, start.y)
        quadraticTo(control.x, control.y, end.x, end.y)
    }
    val pm = PathMeasure()
    pm.setPath(fullPath, false)
    val seg = Path()
    val stopDist = pm.length * progress.coerceIn(0f, 1f)
    pm.getSegment(0f, stopDist, seg, true)
    drawPath(seg, color = color, style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round))

    val tip = pm.getPosition(stopDist)
    if (progress > 0.85f) {
        val angle = atan2((end.y - control.y).toDouble(), (end.x - control.x).toDouble())
        val headLen = 8.dp.toPx()
        val p1 = Offset(
            (end.x - headLen * cos(angle - 0.55)).toFloat(),
            (end.y - headLen * sin(angle - 0.55)).toFloat()
        )
        val p2 = Offset(
            (end.x - headLen * cos(angle + 0.55)).toFloat(),
            (end.y - headLen * sin(angle + 0.55)).toFloat()
        )
        drawLine(color, end, p1, strokeWidth = 2.2.dp.toPx(), cap = StrokeCap.Round)
        drawLine(color, end, p2, strokeWidth = 2.2.dp.toPx(), cap = StrokeCap.Round)
    }
    return tip
}

private fun DrawScope.drawCheckmarkGlyph(center: Offset, r: Float, color: Color, progress: Float) {
    val path = Path().apply {
        moveTo(center.x - r * 0.75f, center.y)
        lineTo(center.x - r * 0.15f, center.y + r * 0.65f)
        lineTo(center.x + r * 0.85f, center.y - r * 0.65f)
    }
    val pm = PathMeasure()
    pm.setPath(path, false)
    val seg = Path()
    pm.getSegment(0f, pm.length * progress.coerceIn(0f, 1f), seg, true)
    drawPath(seg, color = color, style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawFourPointStar(center: Offset, r: Float, color: Color) {
    if (r <= 1f) return
    val path = Path().apply {
        moveTo(center.x, center.y - r)
        quadraticTo(center.x, center.y, center.x + r, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + r)
        quadraticTo(center.x, center.y, center.x - r, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - r)
        close()
    }
    drawPath(path, color = color)
}

/**
 * جميع الأيقونات المتجهية الـ 15 برسم خطي تدريجي حي يتبعه القلم!
 */
private fun DrawScope.drawWhiteboardVectorIcon(
    icon: WhiteboardVectorIcon,
    center: Offset,
    radius: Float,
    progress: Float,
    tint: Color
): Offset {
    val p = progress.coerceIn(0f, 1f)
    val stroke = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    val path = Path()

    when (icon) {
        WhiteboardVectorIcon.WATER_DROP -> {
            path.moveTo(center.x, center.y - radius)
            path.cubicTo(
                center.x + radius * 0.9f, center.y,
                center.x + radius * 0.85f, center.y + radius,
                center.x, center.y + radius
            )
            path.cubicTo(
                center.x - radius * 0.85f, center.y + radius,
                center.x - radius * 0.9f, center.y,
                center.x, center.y - radius
            )
        }
        WhiteboardVectorIcon.SUN -> {
            val coreR = radius * 0.45f
            path.addOval(Rect(center.x - coreR, center.y - coreR, center.x + coreR, center.y + coreR))
            for (i in 0 until 8) {
                val a = i * (PI / 4.0)
                path.moveTo(center.x + (coreR * 1.35f * cos(a)).toFloat(), center.y + (coreR * 1.35f * sin(a)).toFloat())
                path.lineTo(center.x + (radius * cos(a)).toFloat(), center.y + (radius * sin(a)).toFloat())
            }
        }
        WhiteboardVectorIcon.CLOUD -> {
            path.moveTo(center.x - radius * 0.75f, center.y + radius * 0.45f)
            path.cubicTo(center.x - radius * 1.05f, center.y + radius * 0.45f, center.x - radius * 1.0f, center.y - radius * 0.15f, center.x - radius * 0.5f, center.y - radius * 0.15f)
            path.cubicTo(center.x - radius * 0.45f, center.y - radius * 0.75f, center.x + radius * 0.35f, center.y - radius * 0.75f, center.x + radius * 0.45f, center.y - radius * 0.15f)
            path.cubicTo(center.x + radius * 0.95f, center.y - radius * 0.15f, center.x + radius * 1.0f, center.y + radius * 0.45f, center.x + radius * 0.65f, center.y + radius * 0.45f)
            path.close()
        }
        WhiteboardVectorIcon.MOUNTAIN -> {
            path.moveTo(center.x - radius, center.y + radius * 0.65f)
            path.lineTo(center.x - radius * 0.2f, center.y - radius * 0.7f)
            path.lineTo(center.x + radius * 0.25f, center.y + radius * 0.15f)
            path.lineTo(center.x + radius * 0.55f, center.y - radius * 0.35f)
            path.lineTo(center.x + radius, center.y + radius * 0.65f)
            path.close()
        }
        WhiteboardVectorIcon.WAVES -> {
            for (row in -1..1) {
                val y = center.y + row * radius * 0.45f
                path.moveTo(center.x - radius * 0.85f, y)
                path.quadraticTo(center.x - radius * 0.4f, y - radius * 0.28f, center.x, y)
                path.quadraticTo(center.x + radius * 0.4f, y + radius * 0.28f, center.x + radius * 0.85f, y)
            }
        }
        WhiteboardVectorIcon.THERMOMETER -> {
            path.moveTo(center.x - radius * 0.22f, center.y - radius * 0.85f)
            path.lineTo(center.x - radius * 0.22f, center.y + radius * 0.25f)
            path.addOval(Rect(center.x - radius * 0.42f, center.y + radius * 0.15f, center.x + radius * 0.42f, center.y + radius * 0.95f))
            path.moveTo(center.x + radius * 0.22f, center.y + radius * 0.25f)
            path.lineTo(center.x + radius * 0.22f, center.y - radius * 0.85f)
            path.moveTo(center.x, center.y - radius * 0.35f)
            path.lineTo(center.x, center.y + radius * 0.55f)
        }
        WhiteboardVectorIcon.ELECTRIC_BOLT -> {
            path.moveTo(center.x + radius * 0.15f, center.y - radius)
            path.lineTo(center.x - radius * 0.55f, center.y + radius * 0.1f)
            path.lineTo(center.x + radius * 0.05f, center.y + radius * 0.1f)
            path.lineTo(center.x - radius * 0.20f, center.y + radius)
            path.lineTo(center.x + radius * 0.55f, center.y - radius * 0.12f)
            path.lineTo(center.x - radius * 0.02f, center.y - radius * 0.12f)
            path.close()
        }
        WhiteboardVectorIcon.ATOM -> {
            val core = radius * 0.22f
            path.addOval(Rect(center.x - core, center.y - core, center.x + core, center.y + core))
            path.addOval(Rect(center.x - radius, center.y - radius * 0.38f, center.x + radius, center.y + radius * 0.38f))
            path.addOval(Rect(center.x - radius * 0.38f, center.y - radius, center.x + radius * 0.38f, center.y + radius))
        }
        WhiteboardVectorIcon.BOOK -> {
            path.moveTo(center.x, center.y - radius * 0.65f)
            path.lineTo(center.x, center.y + radius * 0.7f)
            path.moveTo(center.x, center.y - radius * 0.65f)
            path.quadraticTo(center.x - radius * 0.5f, center.y - radius * 0.85f, center.x - radius * 0.9f, center.y - radius * 0.55f)
            path.lineTo(center.x - radius * 0.9f, center.y + radius * 0.65f)
            path.quadraticTo(center.x - radius * 0.45f, center.y + radius * 0.45f, center.x, center.y + radius * 0.7f)
            path.quadraticTo(center.x + radius * 0.45f, center.y + radius * 0.45f, center.x + radius * 0.9f, center.y + radius * 0.65f)
            path.lineTo(center.x + radius * 0.9f, center.y - radius * 0.55f)
            path.quadraticTo(center.x + radius * 0.5f, center.y - radius * 0.85f, center.x, center.y - radius * 0.65f)
        }
        WhiteboardVectorIcon.GLOBE -> {
            path.addOval(Rect(center.x - radius * 0.85f, center.y - radius * 0.85f, center.x + radius * 0.85f, center.y + radius * 0.85f))
            path.moveTo(center.x - radius * 0.85f, center.y)
            path.lineTo(center.x + radius * 0.85f, center.y)
            path.addOval(Rect(center.x - radius * 0.4f, center.y - radius * 0.85f, center.x + radius * 0.4f, center.y + radius * 0.85f))
        }
        WhiteboardVectorIcon.STAR -> {
            for (i in 0..10) {
                val r = if (i % 2 == 0) radius else radius * 0.45f
                val a = -PI / 2.0 + i * PI / 5.0
                val x = center.x + (r * cos(a)).toFloat()
                val y = center.y + (r * sin(a)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
        }
        WhiteboardVectorIcon.COMPASS -> {
            path.addOval(Rect(center.x - radius * 0.85f, center.y - radius * 0.85f, center.x + radius * 0.85f, center.y + radius * 0.85f))
            path.moveTo(center.x + radius * 0.42f, center.y - radius * 0.42f)
            path.lineTo(center.x - radius * 0.42f, center.y + radius * 0.42f)
            path.moveTo(center.x - radius * 0.15f, center.y - radius * 0.15f)
            path.lineTo(center.x + radius * 0.15f, center.y + radius * 0.15f)
        }
        WhiteboardVectorIcon.FORMULA -> {
            // Sigma / Math equality emblem
            path.moveTo(center.x + radius * 0.65f, center.y - radius * 0.75f)
            path.lineTo(center.x - radius * 0.6f, center.y - radius * 0.75f)
            path.lineTo(center.x + radius * 0.15f, center.y)
            path.lineTo(center.x - radius * 0.6f, center.y + radius * 0.75f)
            path.lineTo(center.x + radius * 0.65f, center.y + radius * 0.75f)
        }
        WhiteboardVectorIcon.CHECK -> {
            path.moveTo(center.x - radius * 0.7f, center.y)
            path.lineTo(center.x - radius * 0.15f, center.y + radius * 0.65f)
            path.lineTo(center.x + radius * 0.8f, center.y - radius * 0.65f)
        }
        WhiteboardVectorIcon.LIGHTBULB -> {
            path.addArc(Rect(center.x - radius * 0.6f, center.y - radius * 0.9f, center.x + radius * 0.6f, center.y + radius * 0.3f), 140f, 260f)
            path.lineTo(center.x + radius * 0.3f, center.y + radius * 0.65f)
            path.lineTo(center.x - radius * 0.3f, center.y + radius * 0.65f)
            path.close()
            path.moveTo(center.x - radius * 0.25f, center.y + radius * 0.9f)
            path.lineTo(center.x + radius * 0.25f, center.y + radius * 0.9f)
        }
    }

    val pm = PathMeasure()
    pm.setPath(path, false)
    val seg = Path()
    val stop = pm.length * p
    pm.getSegment(0f, stop, seg, true)
    drawPath(seg, color = tint, style = stroke)
    return if (pm.length > 0f) pm.getPosition(stop) else center
}

/**
 * اليد الكرتونية المميزة بكم أزرق تمسك قلماً أبيض وأزرق تلامس سنّته تماماً نقطة [tip] (مطابقة لفيديو 1).
 */
private fun DrawScope.drawAnimatedMarkerHand(
    tip: Offset,
    inkColor: Color,
    progress: Float,
    isWriting: Boolean
) {
    val bob = if (isWriting) sin(progress * 42f) * 1.4.dp.toPx() else 0f
    val outline = Color(0xFF1E293B)
    val skin = Color(0xFFF6C6A5)
    val skinShade = Color(0xFFE9AE89)
    val sleeveBlue = Color(0xFF2563EB)
    val sleeveLight = Color(0xFF3B82F6)

    withTransform({
        translate(left = tip.x, top = tip.y + bob)
        rotate(degrees = -16f, pivot = Offset.Zero)
    }) {
        // 1. Marker Nib touching (0, 0)
        val nibPath = Path().apply {
            moveTo(0f, 0f)
            lineTo(7.dp.toPx(), 2.dp.toPx())
            lineTo(5.dp.toPx(), 8.dp.toPx())
            close()
        }
        drawPath(nibPath, color = inkColor)

        // 2. White & Blue Whiteboard Marker Barrel
        val barrelPath = Path().apply {
            moveTo(6.dp.toPx(), 1.5.dp.toPx())
            lineTo(56.dp.toPx(), 36.dp.toPx())
            lineTo(48.dp.toPx(), 47.dp.toPx())
            lineTo(4.dp.toPx(), 9.dp.toPx())
            close()
        }
        drawPath(barrelPath, color = Color.White)
        drawPath(barrelPath, color = outline, style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round))

        // Colored accent cap stripe on marker
        val capPath = Path().apply {
            moveTo(41.dp.toPx(), 25.dp.toPx())
            lineTo(56.dp.toPx(), 36.dp.toPx())
            lineTo(48.dp.toPx(), 47.dp.toPx())
            lineTo(34.dp.toPx(), 35.dp.toPx())
            close()
        }
        drawPath(capPath, color = WbBlue)
        drawPath(capPath, color = outline, style = Stroke(width = 1.4.dp.toPx(), join = StrokeJoin.Round))

        // 3. Hand Palm & Curled Fingers holding the pen
        drawOval(
            color = skin,
            topLeft = Offset(14.dp.toPx(), 14.dp.toPx()),
            size = Size(34.dp.toPx(), 28.dp.toPx())
        )
        drawOval(
            color = outline,
            topLeft = Offset(14.dp.toPx(), 14.dp.toPx()),
            size = Size(34.dp.toPx(), 28.dp.toPx()),
            style = Stroke(width = 1.6.dp.toPx())
        )

        // Index finger gripping top of marker
        drawRoundRect(
            color = skin,
            topLeft = Offset(12.dp.toPx(), 8.dp.toPx()),
            size = Size(20.dp.toPx(), 9.dp.toPx()),
            cornerRadius = CornerRadius(5.dp.toPx())
        )
        drawRoundRect(
            color = outline,
            topLeft = Offset(12.dp.toPx(), 8.dp.toPx()),
            size = Size(20.dp.toPx(), 9.dp.toPx()),
            cornerRadius = CornerRadius(5.dp.toPx()),
            style = Stroke(width = 1.5.dp.toPx())
        )

        // Thumb wrapping lower edge of marker
        drawRoundRect(
            color = skinShade,
            topLeft = Offset(11.dp.toPx(), 22.dp.toPx()),
            size = Size(19.dp.toPx(), 9.dp.toPx()),
            cornerRadius = CornerRadius(5.dp.toPx())
        )
        drawRoundRect(
            color = outline,
            topLeft = Offset(11.dp.toPx(), 22.dp.toPx()),
            size = Size(19.dp.toPx(), 9.dp.toPx()),
            cornerRadius = CornerRadius(5.dp.toPx()),
            style = Stroke(width = 1.5.dp.toPx())
        )

        // 4. Royal-Blue Sleeve Cuff
        val cuffPath = Path().apply {
            moveTo(42.dp.toPx(), 26.dp.toPx())
            lineTo(74.dp.toPx(), 48.dp.toPx())
            lineTo(57.dp.toPx(), 72.dp.toPx())
            lineTo(29.dp.toPx(), 44.dp.toPx())
            close()
        }
        drawPath(cuffPath, color = sleeveBlue)
        drawLine(
            color = sleeveLight,
            start = Offset(42.dp.toPx(), 29.dp.toPx()),
            end = Offset(66.dp.toPx(), 46.dp.toPx()),
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawPath(cuffPath, color = outline, style = Stroke(width = 1.8.dp.toPx(), join = StrokeJoin.Round))
    }
}

private fun phase(progress: Float, start: Float, end: Float): Float {
    if (end <= start) return 1f
    return ((progress - start) / (end - start)).coerceIn(0f, 1f)
}

private fun lerpF(a: Float, b: Float, t: Float): Float = a + (b - a) * t.coerceIn(0f, 1f)

private fun wrapArabicLines(text: String, maxCharsPerLine: Int): List<String> {
    val words = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (words.isEmpty()) return emptyList()
    val lines = mutableListOf<String>()
    val current = StringBuilder()
    for (w in words) {
        if (current.isEmpty()) {
            current.append(w)
        } else if (current.length + 1 + w.length <= maxCharsPerLine) {
            current.append(' ').append(w)
        } else {
            lines += current.toString()
            current.clear()
            current.append(w)
        }
    }
    if (current.isNotEmpty()) lines += current.toString()
    return lines
}
