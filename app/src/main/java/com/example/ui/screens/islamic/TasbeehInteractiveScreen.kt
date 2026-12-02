package com.example.ui.screens.islamic

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.screens.islamic.tasbeeh.FREE_TASBEEH_PHRASES
import com.example.ui.screens.islamic.tasbeeh.HUNDREDTH_LIGHT_MATERIAL
import com.example.ui.screens.islamic.tasbeeh.PHASE_SUBHANALLAH
import com.example.ui.screens.islamic.tasbeeh.TasbeehBeadMaterial
import com.example.ui.screens.islamic.tasbeeh.TasbeehSoundEngine
import com.example.ui.screens.islamic.tasbeeh.VIDEO_TASBEEH_MATERIALS
import com.example.ui.screens.islamic.tasbeeh.drawCharacterAndBurdenScene
import com.example.ui.screens.islamic.tasbeeh.drawHundredthSunbeams
import com.example.ui.screens.islamic.tasbeeh.drawTasbeehAtmosphere
import com.example.ui.screens.islamic.tasbeeh.drawTasbeehStrandAndBeads
import com.example.ui.screens.islamic.tasbeeh.phaseThemeForCycle
import com.example.ui.theme.DisplayArabicFontFamily
import com.example.ui.theme.QuranArabicFontFamily
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasbeehInteractiveScreen(onBack: () -> Unit) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("islamic_tasbeeh_prefs", Context.MODE_PRIVATE) }

    // Zero-latency acoustic SoundPool synthesizer
    val soundEngine = remember { TasbeehSoundEngine(context) }
    DisposableEffect(Unit) {
        onDispose { soundEngine.release() }
    }

    var isGuidedMode by remember { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(prefs.getBoolean("tasbeeh_muted", false)) }
    // -1 = Auto cycle through all 9 materials (every 11 taps), 0..8 = locked manual material
    var lockedMaterialIndex by remember { mutableIntStateOf(prefs.getInt("tasbeeh_locked_material", -1)) }
    var showMaterialPicker by remember { mutableStateOf(false) }

    // Guided Sahih Muslim 597 100-cycle state (0..100)
    var cycleTotal by remember { mutableIntStateOf(prefs.getInt("guided_cycle_total", 0).coerceIn(0, 100)) }

    // Free dhikr mode state
    var selectedFreeIndex by remember { mutableIntStateOf(0) }
    val selectedFreeTriple = FREE_TASBEEH_PHRASES[selectedFreeIndex.coerceIn(0, FREE_TASBEEH_PHRASES.lastIndex)]
    var freeTarget by remember { mutableIntStateOf(33) }
    var freeCount by remember(selectedFreeTriple.first) {
        mutableIntStateOf(prefs.getInt("count_${selectedFreeTriple.first}", 0))
    }
    var grandTotal by remember { mutableIntStateOf(prefs.getInt("grand_total", 0)) }

    val isCycleComplete = isGuidedMode && cycleTotal >= 100

    // Resolve active material (matches video: 1..11 Lapis, 12..22 Kuka, ..., 89..99 Crystal, 100 Light)
    val autoMaterialIndex = if (isGuidedMode) {
        ((cycleTotal.coerceAtLeast(1) - 1) / 11).coerceIn(0, VIDEO_TASBEEH_MATERIALS.lastIndex)
    } else {
        ((freeCount % 99) / 11).coerceIn(0, VIDEO_TASBEEH_MATERIALS.lastIndex)
    }
    val effectiveMaterialIndex = if (lockedMaterialIndex in VIDEO_TASBEEH_MATERIALS.indices) {
        lockedMaterialIndex
    } else {
        autoMaterialIndex
    }
    val activeMaterial: TasbeehBeadMaterial = if (isCycleComplete) {
        HUNDREDTH_LIGHT_MATERIAL
    } else {
        VIDEO_TASBEEH_MATERIALS[effectiveMaterialIndex]
    }

    // Track material wave transition (ripples across beads whenever material shifts!)
    var previousMaterial by remember { mutableStateOf(activeMaterial) }
    val materialWaveAnim = remember { Animatable(1f) }
    LaunchedEffect(activeMaterial.index) {
        if (previousMaterial.index != activeMaterial.index) {
            materialWaveAnim.snapTo(0f)
            materialWaveAnim.animateTo(1f, tween(640, easing = FastOutSlowInEasing))
            previousMaterial = activeMaterial
        }
    }

    // Interactive bead animations
    val slideAnim = remember { Animatable(0f) }
    val rippleAnim = remember { Animatable(0f) }
    val orbLiftAnim = remember { Animatable(0f) }

    // Celebration smooth reveal at Count 100
    val celebrationProgress by animateFloatAsState(
        targetValue = if (isCycleComplete) 1f else 0f,
        animationSpec = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
        label = "tasbeeh_100_celebration"
    )

    // Continuous ambient animations (bokeh drift, sunbeam rotation, joyful walk cycle at 100)
    val infiniteTransition = rememberInfiniteTransition(label = "tasbeeh_ambient")
    val ambientPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(18000, easing = LinearEasing), RepeatMode.Restart),
        label = "bokeh_phase"
    )
    val walkPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1050, easing = LinearEasing), RepeatMode.Restart),
        label = "walk_phase"
    )

    // Atmospheric phase theme (morphs seamlessly across SubhanAllah -> Alhamdulillah -> Allahu Akbar -> 100th Light)
    val targetPhaseTheme = if (isGuidedMode) {
        phaseThemeForCycle(cycleTotal)
    } else {
        when (effectiveMaterialIndex / 3) {
            0 -> PHASE_SUBHANALLAH
            1 -> phaseThemeForCycle(40)
            else -> phaseThemeForCycle(75)
        }
    }

    val bgTop by animateColorAsState(targetPhaseTheme.bgTop, tween(800), label = "bg_top")
    val bgMid by animateColorAsState(targetPhaseTheme.bgMid, tween(800), label = "bg_mid")
    val bgBottom by animateColorAsState(targetPhaseTheme.bgBottom, tween(800), label = "bg_bottom")
    val bokehPrimary by animateColorAsState(targetPhaseTheme.bokehPrimary, tween(800), label = "bokeh_p")
    val bokehSecondary by animateColorAsState(targetPhaseTheme.bokehSecondary, tween(800), label = "bokeh_s")
    val calligraphyColor by animateColorAsState(targetPhaseTheme.calligraphyColor, tween(650), label = "calligraphy")
    val phaseAccentColor by animateColorAsState(targetPhaseTheme.accentColor, tween(650), label = "phase_accent")

    // Display texts & counters
    val displayNumber: String
    val displayDenominator: String
    val arabicDhikr: String
    val subtitlePrimary: String
    val subtitleSecondary: String

    if (isGuidedMode) {
        when {
            cycleTotal < 33 -> {
                displayNumber = "$cycleTotal"
                displayDenominator = "/33"
                arabicDhikr = targetPhaseTheme.arabicDhikr
                subtitlePrimary = targetPhaseTheme.transliteration
                subtitleSecondary = targetPhaseTheme.meaningAr
            }
            cycleTotal < 66 -> {
                displayNumber = "${cycleTotal - 33}"
                displayDenominator = "/33"
                arabicDhikr = targetPhaseTheme.arabicDhikr
                subtitlePrimary = targetPhaseTheme.transliteration
                subtitleSecondary = targetPhaseTheme.meaningAr
            }
            cycleTotal < 99 -> {
                displayNumber = "${cycleTotal - 66}"
                displayDenominator = "/33"
                arabicDhikr = targetPhaseTheme.arabicDhikr
                subtitlePrimary = targetPhaseTheme.transliteration
                subtitleSecondary = targetPhaseTheme.meaningAr
            }
            cycleTotal == 99 -> {
                displayNumber = "99"
                displayDenominator = "/100"
                arabicDhikr = "لَا إِلَٰهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ\nلَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَىٰ كُلِّ شَيْءٍ قَدِيرٌ"
                subtitlePrimary = "تمام المئة • الختام"
                subtitleSecondary = "المس لإتمام المئة ومحو الخطايا بإذن الله"
            }
            else -> {
                displayNumber = "100"
                displayDenominator = ""
                arabicDhikr = targetPhaseTheme.arabicDhikr
                subtitlePrimary = "غُفِرَتْ خَطَايَاهُ"
                subtitleSecondary = "وَإِنْ كَانَتْ مِثْلَ زَبَدِ الْبَحْرِ"
            }
        }
    } else {
        val modVal = if (freeCount > 0 && freeCount % freeTarget == 0) freeTarget else freeCount % freeTarget
        displayNumber = "$modVal"
        displayDenominator = "/$freeTarget"
        arabicDhikr = selectedFreeTriple.first
        subtitlePrimary = selectedFreeTriple.second
        subtitleSecondary = selectedFreeTriple.third
    }

    val remainingBurden = if (isGuidedMode) {
        (99 - cycleTotal).coerceIn(0, 99)
    } else {
        val mod = freeCount % freeTarget
        if (freeCount > 0 && mod == 0) 0 else (freeTarget - mod)
    }
    val maxBurden = if (isGuidedMode) 99 else freeTarget

    fun performTasbeehPull() {
        if (isCycleComplete) return

        val prevMatIdx = effectiveMaterialIndex
        var hitPhaseMilestone = false
        var hitHundredth = false
        var hitMaterialChange = false

        if (isGuidedMode) {
            val next = (cycleTotal + 1).coerceAtMost(100)
            cycleTotal = next
            grandTotal += 1

            val keyToInc = when {
                next <= 33 -> "count_سبحان الله"
                next <= 66 -> "count_الحمد لله"
                next <= 99 -> "count_الله أكبر"
                else -> "count_لا إله إلا الله"
            }
            val prevKeyCount = prefs.getInt(keyToInc, 0)
            prefs.edit()
                .putInt("guided_cycle_total", next)
                .putInt("grand_total", grandTotal)
                .putInt(keyToInc, prevKeyCount + 1)
                .apply()

            hitHundredth = (next == 100)
            hitPhaseMilestone = (next == 33 || next == 66 || next == 99)
            val nextAutoMat = ((next.coerceAtLeast(1) - 1) / 11).coerceIn(0, VIDEO_TASBEEH_MATERIALS.lastIndex)
            hitMaterialChange = (lockedMaterialIndex == -1 && !hitHundredth && nextAutoMat != prevMatIdx)

            haptic.performHapticFeedback(
                if (hitHundredth || hitPhaseMilestone) HapticFeedbackType.LongPress
                else HapticFeedbackType.TextHandleMove
            )
        } else {
            freeCount += 1
            grandTotal += 1
            prefs.edit()
                .putInt("count_${selectedFreeTriple.first}", freeCount)
                .putInt("grand_total", grandTotal)
                .apply()

            hitPhaseMilestone = (freeCount % freeTarget == 0)
            haptic.performHapticFeedback(
                if (hitPhaseMilestone) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove
            )
        }

        val tapSoundProfile = if (lockedMaterialIndex in VIDEO_TASBEEH_MATERIALS.indices) {
            VIDEO_TASBEEH_MATERIALS[lockedMaterialIndex].soundProfile
        } else {
            val nextIdx = if (isGuidedMode) {
                ((cycleTotal.coerceAtLeast(1) - 1) / 11).coerceIn(0, VIDEO_TASBEEH_MATERIALS.lastIndex)
            } else {
                ((freeCount % 99) / 11).coerceIn(0, VIDEO_TASBEEH_MATERIALS.lastIndex)
            }
            VIDEO_TASBEEH_MATERIALS[nextIdx].soundProfile
        }

        // Play acoustic sound
        if (!isMuted) {
            when {
                hitHundredth -> soundEngine.playHundredthLight()
                hitPhaseMilestone -> {
                    soundEngine.playBeadClick(tapSoundProfile)
                    soundEngine.playPhaseMilestone()
                }
                hitMaterialChange -> {
                    soundEngine.playBeadClick(tapSoundProfile)
                    soundEngine.playMaterialShift()
                }
                else -> soundEngine.playBeadClick(tapSoundProfile)
            }
        }

        // Launch snappy bead drop-slide, shockwave ripple & rising sin-dissolve light orb
        scope.launch {
            slideAnim.snapTo(0.01f)
            slideAnim.animateTo(1f, tween(215, easing = FastOutSlowInEasing))
            slideAnim.snapTo(0f)
        }
        scope.launch {
            rippleAnim.snapTo(0.01f)
            rippleAnim.animateTo(1f, tween(390, easing = FastOutSlowInEasing))
            rippleAnim.snapTo(0f)
        }
        scope.launch {
            orbLiftAnim.snapTo(0.01f)
            orbLiftAnim.animateTo(1f, tween(450, easing = FastOutSlowInEasing))
            orbLiftAnim.snapTo(0f)
        }
    }

    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val tapInteraction = remember { MutableInteractionSource() }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBottom)
    ) {
        val fullWidthPx = with(density) { maxWidth.toPx() }
        val fullHeightPx = with(density) { maxHeight.toPx() }
        val focalX = fullWidthPx * 0.405f
        val focalY = fullHeightPx * 0.565f

        // 1. FULL-BLEED 3D INTERACTIVE CANVAS (Tap OR Swipe Down anywhere to pull bead!)
        var dragAccumulator by remember { mutableStateOf(0f) }
        val pullThresholdPx = with(density) { 28.dp.toPx() }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = tapInteraction,
                    indication = null,
                    enabled = !isCycleComplete
                ) { performTasbeehPull() }
                .pointerInput(isCycleComplete, isGuidedMode, selectedFreeIndex, freeTarget) {
                    detectVerticalDragGestures(
                        onDragStart = { dragAccumulator = 0f },
                        onDragEnd = { dragAccumulator = 0f },
                        onDragCancel = { dragAccumulator = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            if (!isCycleComplete && dragAmount > 0f) {
                                dragAccumulator += dragAmount
                                if (dragAccumulator >= pullThresholdPx) {
                                    dragAccumulator = 0f
                                    performTasbeehPull()
                                }
                            }
                        }
                    )
                }
                .testTag("tasbeeh_tap_surface")
        ) {
            val w = size.width
            val h = size.height
            val focalCenter = Offset(w * 0.405f, h * 0.565f)
            val bendCenter = Offset(w * 0.405f, h * 0.445f)
            val topRightEdge = Offset(w * 1.07f, h * 0.255f)

            // Layer 1: Atmospheric deep bokeh gradient
            drawTasbeehAtmosphere(
                bgTop = bgTop,
                bgMid = bgMid,
                bgBottom = bgBottom,
                bokehPrimary = bokehPrimary,
                bokehSecondary = bokehSecondary,
                ambientPhase = ambientPhase,
                lightIntensity = celebrationProgress,
                focalCenter = focalCenter
            )

            // Layer 2: Volumetric golden god-rays at Count 100
            drawHundredthSunbeams(
                origin = focalCenter,
                celebrationProgress = celebrationProgress,
                ambientPhase = ambientPhase
            )

            // Layer 3: Diagonal-to-vertical 3D Tasbih strand, Tassel & active Bead
            drawTasbeehStrandAndBeads(
                focalCenter = focalCenter,
                bendCenter = bendCenter,
                topRightEdge = topRightEdge,
                currentMaterial = activeMaterial,
                previousMaterial = previousMaterial,
                materialWaveProgress = materialWaveAnim.value,
                slideProgress = slideAnim.value,
                rippleProgress = rippleAnim.value,
                cycleCount = if (isGuidedMode) cycleTotal else freeCount,
                ambientPhase = ambientPhase,
                celebrationProgress = celebrationProgress
            )

            // Layer 4: 99 Dark Spheres Pyramid, Golden Bronze Platter, Lifting Light Orb & Character!
            drawCharacterAndBurdenScene(
                focalCenter = focalCenter,
                remainingBurden = remainingBurden,
                maxBurden = maxBurden,
                orbLiftProgress = orbLiftAnim.value,
                activeGlowColor = activeMaterial.ambientGlow,
                celebrationProgress = celebrationProgress,
                walkPhase = walkPhase,
                textMeasurer = textMeasurer
            )
        }

        // 2. FLOATING MATERIAL CAPTION RIGHT NEXT TO THE FOCAL BEAD (Physical right of focalX in both RTL & LTR!)
        val captionOffsetX = (focalX + with(density) { 46.dp.toPx() }).roundToInt()
        val captionOffsetY = (focalY - with(density) { 36.dp.toPx() }).roundToInt()
        val appLayoutDirection = LocalLayoutDirection.current

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(modifier = Modifier.fillMaxSize()) {
                CompositionLocalProvider(LocalLayoutDirection provides appLayoutDirection) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .absoluteOffset { IntOffset(captionOffsetX, captionOffsetY) }
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { showMaterialPicker = true }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .testTag("tasbeeh_material_badge"),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (isCycleComplete) "تمام المئة • THE 100TH" else "السبحة ${activeMaterial.index} / 9",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.sp,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                        AnimatedContent(
                            targetState = activeMaterial,
                            transitionSpec = {
                                (fadeIn(tween(300)) + slideInVertically { it / 3 }) togetherWith fadeOut(tween(180))
                            },
                            label = "material_title"
                        ) { mat ->
                            Column {
                                Text(
                                    text = mat.nameAr,
                                    fontFamily = DisplayArabicFontFamily,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = mat.nameEn,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = mat.highlightColor.copy(alpha = 0.88f)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .padding(top = 3.dp, bottom = 2.dp)
                                .width(56.dp)
                                .height(1.dp)
                                .background(Color.White.copy(alpha = 0.28f))
                        )
                        Text(
                            text = if (isCycleComplete) "نورٌ ومغفرةٌ تامّة" else "كل تسبيحة تخفّف حملك",
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.68f),
                            maxLines = 2
                        )
                    }
                }
            }
        }

        // 3. TOP MINIMAL TRANSLUCENT HUD + CALLIGRAPHY + COUNTER + 3-SEGMENT BAR
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Minimal floating top control row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.24f))
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "رجوع",
                        tint = Color.White
                    )
                }

                // Mode switch glass pill
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.26f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ModeTabPill(
                            label = "الورد ١٠٠",
                            selected = isGuidedMode,
                            accent = phaseAccentColor,
                            onClick = { isGuidedMode = true },
                            tag = "tasbeeh_mode_guided"
                        )
                        ModeTabPill(
                            label = "تسبيح حر",
                            selected = !isGuidedMode,
                            accent = activeMaterial.ambientGlow,
                            onClick = { isGuidedMode = false },
                            tag = "tasbeeh_mode_free"
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = { showMaterialPicker = true },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.24f))
                            .testTag("tasbeeh_material_picker_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Palette,
                            contentDescription = "اختيار خامة السبحة",
                            tint = activeMaterial.highlightColor
                        )
                    }
                    IconButton(
                        onClick = {
                            val nextMuted = !isMuted
                            isMuted = nextMuted
                            prefs.edit().putBoolean("tasbeeh_muted", nextMuted).apply()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.24f))
                            .testTag("tasbeeh_mute_button")
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (isMuted) "تشغيل الصوت" else "كتم الصوت",
                            tint = if (isMuted) Color.White.copy(alpha = 0.45f) else Color.White
                        )
                    }
                    IconButton(
                        onClick = {
                            if (isGuidedMode) {
                                cycleTotal = 0
                                prefs.edit().putInt("guided_cycle_total", 0).apply()
                            } else {
                                freeCount = 0
                                prefs.edit().putInt("count_${selectedFreeTriple.first}", 0).apply()
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.24f))
                            .testTag("tasbeeh_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "تصفير الدورة",
                            tint = Color.White
                        )
                    }
                }
            }

            // Free mode phrase selector chips
            AnimatedVisibility(visible = !isGuidedMode) {
                Column(
                    modifier = Modifier.padding(top = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) {
                        items(FREE_TASBEEH_PHRASES.indices.toList()) { idx ->
                            val item = FREE_TASBEEH_PHRASES[idx]
                            FilterChip(
                                selected = selectedFreeIndex == idx,
                                onClick = { selectedFreeIndex = idx },
                                label = { Text(item.first, fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = Color.Black.copy(alpha = 0.28f),
                                    selectedContainerColor = activeMaterial.midColor.copy(alpha = 0.55f),
                                    selectedLabelColor = Color.White,
                                    labelColor = Color.White.copy(alpha = 0.80f)
                                )
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(33, 99, 100).forEach { t ->
                            FilterChip(
                                selected = freeTarget == t,
                                onClick = { freeTarget = t },
                                label = { Text("الهدف $t", fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = Color.Black.copy(alpha = 0.24f),
                                    selectedContainerColor = phaseAccentColor.copy(alpha = 0.4f),
                                    selectedLabelColor = Color.White,
                                    labelColor = Color.White.copy(alpha = 0.7f)
                                )
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(if (isGuidedMode) 8.dp else 4.dp))

            // Hadith Reference Header ("صحيح مسلم ٥٩٧")
            Text(
                text = if (isGuidedMode) "صحيح مسلم ٥٩٧  •  Sahih Muslim 597" else "تسبيح حر • الهدف $freeTarget",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.68f),
                modifier = Modifier.testTag("tasbeeh_hadith_badge")
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Calligraphic Dhikr Title (Matching the video's soaring golden/emerald/cyan calligraphy!)
            val isLongDhikr = arabicDhikr.length > 30
            Text(
                text = arabicDhikr,
                fontFamily = QuranArabicFontFamily,
                fontSize = if (isLongDhikr) 21.sp else 44.sp,
                lineHeight = if (isLongDhikr) 34.sp else 54.sp,
                fontWeight = FontWeight.Bold,
                color = calligraphyColor,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .testTag("tasbeeh_active_phrase")
            )

            // Subtitle (Transliteration / Glad Tidings at 100)
            Text(
                text = subtitlePrimary,
                fontFamily = DisplayArabicFontFamily,
                fontSize = if (isCycleComplete) 21.sp else 18.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (isCycleComplete) Color(0xFFFFF2B2) else Color.White,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitleSecondary,
                fontSize = if (isCycleComplete) 14.5.sp else 12.5.sp,
                fontWeight = if (isCycleComplete) FontWeight.Bold else FontWeight.Normal,
                color = Color.White.copy(alpha = if (isCycleComplete) 0.92f else 0.72f),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 1.dp)
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Big Bold Counter ("12 /33" or "100")
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.testTag("tasbeeh_counters")
            ) {
                Text(
                    text = displayNumber,
                    fontFamily = DisplayArabicFontFamily,
                    fontSize = if (isCycleComplete) 42.sp else 36.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isCycleComplete) Color(0xFFFFEE9C) else Color.White
                )
                if (displayDenominator.isNotEmpty()) {
                    Text(
                        text = displayDenominator,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.56f),
                        modifier = Modifier.padding(start = 2.dp, bottom = 6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Sleek 3-Segment Progress Bar (Gold -> Emerald -> Sky Blue, exact video silhouette!)
            val p1 = if (isGuidedMode) (cycleTotal.coerceIn(0, 33) / 33f) else {
                val mod = freeCount % freeTarget
                if (freeCount > 0 && mod == 0) 1f else mod.toFloat() / freeTarget
            }
            val p2 = if (isGuidedMode) ((cycleTotal - 33).coerceIn(0, 33) / 33f) else 0f
            val p3 = if (isGuidedMode) ((cycleTotal - 66).coerceIn(0, 34) / 34f) else 0f

            Row(
                modifier = Modifier
                    .width(188.dp)
                    .height(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SleekSegmentBar(fraction = p1, fillColor = Color(0xFFE8B24C), modifier = Modifier.weight(1f))
                if (isGuidedMode) {
                    SleekSegmentBar(fraction = p2, fillColor = Color(0xFF22C55E), modifier = Modifier.weight(1f))
                    SleekSegmentBar(fraction = p3, fillColor = Color(0xFF38BDF8), modifier = Modifier.weight(1f))
                }
            }
        }

        // 4. BOTTOM MINIMAL OVERLAY (Does not hide the character or golden sunbeams!)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            if (isCycleComplete) {
                // Radiant unobtrusive restart action at Count 100 so walking character stays 100% visible!
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tasbeeh_completion_card"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            cycleTotal = 0
                            prefs.edit().putInt("guided_cycle_total", 0).apply()
                        },
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFF5C84B),
                            contentColor = Color(0xFF1A1205)
                        ),
                        modifier = Modifier
                            .fillMaxWidth(0.84f)
                            .defaultMinSize(minHeight = 50.dp)
                            .testTag("tasbeeh_restart_cycle_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "بدء دورة تسبيح جديدة (١٠٠)",
                            fontFamily = DisplayArabicFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp
                        )
                    }
                }
            } else {
                // Ultra-light footer pill: pull hint + Grand Total
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "المس أو اسحب للأسفل للتسبيح",
                        fontSize = 11.5.sp,
                        color = Color.White.copy(alpha = 0.56f)
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.30f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                    ) {
                        Text(
                            text = "الإجمالي: $grandTotal",
                            fontFamily = DisplayArabicFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFDE073),
                            modifier = Modifier
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                                .testTag("tasbeeh_grand_total")
                        )
                    }
                }
            }
        }
    }

    // 5. 9-MATERIAL 3D TASBIH PICKER BOTTOM SHEET
    if (showMaterialPicker) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showMaterialPicker = false },
            sheetState = sheetState,
            containerColor = Color(0xFF111827),
            contentColor = Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "خامات السبحة الثلاثية الأبعاد (٩ خامات)",
                            fontFamily = DisplayArabicFontFamily,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Text(
                            text = "تتحول تلقائياً كل ١١ تسبيحة أو اختر خامة مفضلة",
                            fontSize = 12.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }
                    FilterChip(
                        selected = lockedMaterialIndex == -1,
                        onClick = {
                            lockedMaterialIndex = -1
                            prefs.edit().putInt("tasbeeh_locked_material", -1).apply()
                            showMaterialPicker = false
                        },
                        label = { Text("تلقائي", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFFF59E0B).copy(alpha = 0.28f),
                            selectedLabelColor = Color(0xFFFDE047),
                            labelColor = Color(0xFFCBD5E1)
                        )
                    )
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(310.dp)
                ) {
                    items(VIDEO_TASBEEH_MATERIALS) { mat ->
                        val isSelected = lockedMaterialIndex == (mat.index - 1) ||
                            (lockedMaterialIndex == -1 && activeMaterial.index == mat.index)
                        Surface(
                            onClick = {
                                lockedMaterialIndex = mat.index - 1
                                prefs.edit().putInt("tasbeeh_locked_material", mat.index - 1).apply()
                                if (!isMuted) soundEngine.playBeadClick(mat.soundProfile)
                                showMaterialPicker = false
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = if (isSelected) mat.midColor.copy(alpha = 0.28f) else Color(0xFF1E293B),
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) mat.highlightColor else Color.White.copy(alpha = 0.1f)
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp, horizontal = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.radialGradient(
                                                colors = listOf(mat.highlightColor, mat.midColor, mat.deepColor),
                                                center = Offset(10f, 10f)
                                            )
                                        )
                                )
                                Text(
                                    text = mat.nameAr,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${mat.index}/9 • ${mat.nameEn}",
                                    fontSize = 10.sp,
                                    color = Color(0xFF94A3B8),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun ModeTabPill(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) accent.copy(alpha = 0.28f) else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, accent.copy(alpha = 0.55f)) else null,
        modifier = Modifier
            .defaultMinSize(minHeight = 36.dp)
            .testTag(tag)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) Color.White else Color.White.copy(alpha = 0.65f)
            )
        }
    }
}

@Composable
private fun SleekSegmentBar(
    fraction: Float,
    fillColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(4.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.16f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(4.dp)
                .clip(CircleShape)
                .background(fillColor)
        )
    }
}
