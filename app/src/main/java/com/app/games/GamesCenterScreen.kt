package com.app.games

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay

private val RoyalBlue = Color(0xFF1A6FE3)
private val DeepRoyalBlue = Color(0xFF1252B0)
private val GoldAccent = Color(0xFFD97706)
private val GoldSoftBg = Color(0xFFFEF3C7)
private val EmeraldSoftBg = Color(0xFFD1FAE5)
private val SkySoftBg = Color(0xFFDBEAFE)
private val HubCanvasBg = Color(0xFFF8FAFC)

private enum class GamesHubTab(val titleAr: String, val icon: ImageVector) {
    HOME("الرئيسية", Icons.Default.Home),
    MAP("الخريطة", Icons.Default.Map),
    CHALLENGES("التحديات", Icons.Default.EmojiEvents),
    STORE("المتجر", Icons.Default.Storefront)
}

@Composable
fun GamesCenterScreen(
    viewModel: GamesHubViewModel,
    onNavigateBackToApp: () -> Unit
) {
    val shopState by viewModel.shopState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var activeTab by remember { mutableStateOf(GamesHubTab.HOME) }

    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importPdfForGame(uri)
        }
    }

    BackHandler {
        if (activeTab != GamesHubTab.HOME) {
            activeTab = GamesHubTab.HOME
        } else {
            onNavigateBackToApp()
        }
    }

    LaunchedEffect(uiState.statusBannerMessage) {
        if (uiState.statusBannerMessage != null && !uiState.isGeneratingQuestions) {
            delay(3600)
            viewModel.clearStatusBanner()
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Scaffold(
            containerColor = HubCanvasBg,
            topBar = {
                GamesCenterTopBar(
                    coins = shopState.coins,
                    unlockedStage = shopState.unlockedStage,
                    onBack = onNavigateBackToApp,
                    onOpenMap = { activeTab = GamesHubTab.MAP }
                )
            },
            bottomBar = {
                NavigationBar(
                    containerColor = Color.White,
                    tonalElevation = 8.dp,
                    modifier = Modifier.navigationBarsPadding()
                ) {
                    GamesHubTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { activeTab = tab },
                            modifier = Modifier.testTag("games_tab_${tab.name.lowercase()}"),
                            icon = { Icon(tab.icon, contentDescription = tab.titleAr) },
                            label = {
                                Text(
                                    text = tab.titleAr,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 12.sp
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = RoyalBlue,
                                selectedTextColor = RoyalBlue,
                                indicatorColor = SkySoftBg,
                                unselectedIconColor = Color(0xFF64748B),
                                unselectedTextColor = Color(0xFF64748B)
                            )
                        )
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                AnimatedVisibility(visible = uiState.statusBannerMessage != null) {
                    Surface(
                        color = Color(0xFF0F172A),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (uiState.isGeneratingQuestions) {
                                CircularProgressIndicator(
                                    color = Color(0xFFFACC15),
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                            }
                            Text(
                                text = uiState.statusBannerMessage.orEmpty(),
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { viewModel.clearStatusBanner() },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "إغلاق", tint = Color.White)
                            }
                        }
                    }
                }

                when (activeTab) {
                    GamesHubTab.HOME -> GamesHomeTabContent(
                        shopState = shopState,
                        uiState = uiState,
                        onPlayNow = { viewModel.openPreGameSetup(uiState.selectedStageNumber) },
                        onToggleEndlessMode = viewModel::toggleEndlessMode,
                        onSelectStage = viewModel::selectStage,
                        onSelectGrade = viewModel::selectGrade,
                        onSelectSubject = viewModel::selectSubject,
                        onSelectChapter = viewModel::selectChapter,
                        onPickPdf = { pdfLauncher.launch(arrayOf("application/pdf")) },
                        onClearPdf = viewModel::clearCustomPdf,
                        onBuyOrEquip = viewModel::buyOrEquipCharacter,
                        onOpenFullStore = { activeTab = GamesHubTab.STORE },
                        onOpenMap = { activeTab = GamesHubTab.MAP }
                    )
                    GamesHubTab.MAP -> StageProgressionMapTab(
                        shopState = shopState,
                        selectedStage = uiState.selectedStageNumber,
                        onPlayStage = { stageNum ->
                            viewModel.selectStage(stageNum)
                            if (stageNum <= shopState.unlockedStage) {
                                viewModel.openPreGameSetup(stageNum)
                            }
                        }
                    )
                    GamesHubTab.CHALLENGES -> ChallengesAndStatsTab(
                        shopState = shopState,
                        uiState = uiState,
                        onPlayStage = { stageNum ->
                            if (stageNum <= shopState.unlockedStage) viewModel.openPreGameSetup(stageNum)
                        }
                    )
                    GamesHubTab.STORE -> FullShopAndPowerUpsTab(
                        shopState = shopState,
                        onBuyOrEquip = viewModel::buyOrEquipCharacter,
                        onUpgradePowerUp = viewModel::upgradePowerUp,
                        onBuyHoverboardPack = viewModel::buyHoverboardPack
                    )
                }

                if (uiState.showPreGameSetupDialog) {
                    PreGameCurriculumAiSetupDialog(
                        uiState = uiState,
                        hoverboardCount = shopState.hoverboardCount,
                        onToggleEndlessMode = viewModel::toggleEndlessMode,
                        onSelectGrade = viewModel::selectGrade,
                        onSelectSubject = viewModel::selectSubject,
                        onSelectChapter = viewModel::selectChapter,
                        onSaveDeepSeekKey = viewModel::saveDeepSeekApiKey,
                        onStartWithAiGeneration = {
                            viewModel.generateAiQuestionsAndStartStage(uiState.pendingStageToStart)
                        },
                        onStartInstant = {
                            viewModel.startStage(uiState.pendingStageToStart)
                        },
                        onDismiss = viewModel::dismissPreGameSetup
                    )
                }
            }
        }
    }
}

@Composable
private fun GamesCenterTopBar(
    coins: Int,
    unlockedStage: Int,
    onBack: () -> Unit,
    onOpenMap: () -> Unit
) {
    Surface(
        color = Color.White,
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("games_hub_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "العودة لتطبيق متعلم",
                    tint = Color(0xFF0F172A)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "مركز الألعاب التعليمية",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF0F172A),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "ركض المتفوقين • $unlockedStage / $TOTAL_GAME_STAGES مرحلة مفتوحة",
                    fontSize = 11.sp,
                    color = Color(0xFF64748B),
                    fontWeight = FontWeight.Medium
                )
            }

            // Stage Map Quick Button
            Surface(
                onClick = onOpenMap,
                shape = CircleShape,
                color = SkySoftBg,
                modifier = Modifier
                    .size(40.dp)
                    .testTag("games_open_map_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Map,
                        contentDescription = "خريطة المراحل",
                        tint = RoyalBlue,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            // Golden Coin Balance Pill
            Surface(
                shape = RoundedCornerShape(50),
                color = GoldSoftBg,
                border = BorderStroke(1.dp, Color(0xFFFCD34D))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF59E0B)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("ع", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "$coins عملة",
                        color = Color(0xFF92400E),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun GamesHomeTabContent(
    shopState: GameShopState,
    uiState: GamesHubUiState,
    onPlayNow: () -> Unit,
    onToggleEndlessMode: (Boolean) -> Unit,
    onSelectStage: (Int) -> Unit,
    onSelectGrade: (HighSchoolGrade) -> Unit,
    onSelectSubject: (HighSchoolSubject) -> Unit,
    onSelectChapter: (String) -> Unit,
    onPickPdf: () -> Unit,
    onClearPdf: () -> Unit,
    onBuyOrEquip: (GameCharacterId) -> Unit,
    onOpenFullStore: () -> Unit,
    onOpenMap: () -> Unit
) {
    val activeStageSpec = StageThemeEngine.stageFor(uiState.selectedStageNumber)

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // 1. Hero Instant Play Button (#1A6FE3) + Endless / Stage Mode Switcher
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Card(
                    onClick = onPlayNow,
                    shape = RoundedCornerShape(24.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("games_instant_play_button")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(RoyalBlue, DeepRoyalBlue)
                                )
                            )
                            .padding(horizontal = 20.dp, vertical = 22.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = Color(0xFFFACC15),
                                    modifier = Modifier.size(34.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Default.Bolt,
                                    contentDescription = null,
                                    tint = Color(0xFF93C5FD),
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = if (uiState.isEndlessMode) {
                                    "العب فوراً • ركض لانهائي متطور ♾️"
                                } else {
                                    "العب فوراً • تحدي المراحل 🎯"
                                },
                                color = Color.White,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(6.dp))
                            val modeLabel = if (uiState.isUsingCustomPdf && uiState.customPdfTitle != null) {
                                "المرحلة ${activeStageSpec.number}: ${activeStageSpec.nameAr} • ملف: ${uiState.customPdfTitle}"
                            } else {
                                "${uiState.selectedGrade.titleAr} (${uiState.studentBranch}) • ${uiState.selectedSubject.titleAr} (${uiState.selectedChapter})"
                            }
                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = modeLabel,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                // Mode Switcher Row: Endless Runner vs Stage Progression
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        onClick = { onToggleEndlessMode(true) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (uiState.isEndlessMode) Color(0xFF0F172A) else Color.White,
                        border = BorderStroke(1.5.dp, if (uiState.isEndlessMode) Color(0xFFFACC15) else Color(0xFFE2E8F0)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "♾️ ركض لانهائي متغير",
                                color = if (uiState.isEndlessMode) Color(0xFFFACC15) else Color(0xFF0F172A),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = "تتغير العوالم والرسومات أثناء تقدمك",
                                color = if (uiState.isEndlessMode) Color(0xFFCBD5E1) else Color(0xFF64748B),
                                fontSize = 10.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    Surface(
                        onClick = { onToggleEndlessMode(false) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (!uiState.isEndlessMode) RoyalBlue else Color.White,
                        border = BorderStroke(1.5.dp, if (!uiState.isEndlessMode) RoyalBlue else Color(0xFFE2E8F0)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "🎯 نظام المراحل الـ $TOTAL_GAME_STAGES",
                                color = if (!uiState.isEndlessMode) Color.White else Color(0xFF0F172A),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = "اجتز البوابات واهزم زعيم المرحلة",
                                color = if (!uiState.isEndlessMode) Color(0xFFDBEAFE) else Color(0xFF64748B),
                                fontSize = 10.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }

        // 2. High School Curriculum Filter Tree (Grade -> 11 Subjects -> Chapters + Upload PDF)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "اختر المرحلة ($TOTAL_GAME_STAGES مرحلة) ومنهج الأسئلة (٢٢٠+ سؤال)",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF0F172A)
                    )
                    Text(
                        text = "خريطة المراحل 🗺️",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = RoyalBlue,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenMap)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }

                // Quick Stage Picker Row (1..20)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(StageThemeEngine.allStages) { stage ->
                        val unlocked = stage.number <= shopState.unlockedStage
                        val selected = uiState.selectedStageNumber == stage.number
                        CurriculumFilterPill(
                            label = if (unlocked) "مرحلة ${stage.number}: ${stage.nameAr}" else "🔒 مرحلة ${stage.number}: ${stage.nameAr}",
                            selected = selected,
                            selectedBg = GoldAccent,
                            unselectedBg = if (unlocked) GoldSoftBg else Color(0xFFE2E8F0),
                            selectedText = Color.White,
                            unselectedText = if (unlocked) Color(0xFF92400E) else Color(0xFF64748B),
                            onClick = { onSelectStage(stage.number) }
                        )
                    }
                }

                // Grade Filter Row
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(HighSchoolGrade.entries) { grade ->
                        val selected = !uiState.isUsingCustomPdf && uiState.selectedGrade == grade
                        CurriculumFilterPill(
                            label = grade.titleAr,
                            selected = selected,
                            selectedBg = RoyalBlue,
                            unselectedBg = SkySoftBg,
                            selectedText = Color.White,
                            unselectedText = Color(0xFF1E3A8A),
                            onClick = { onSelectGrade(grade) }
                        )
                    }
                    item {
                        CurriculumFilterPill(
                            label = if (uiState.isUsingCustomPdf) "PDF نشط ✓" else "اللعب من ملفاتي / رفع PDF",
                            selected = uiState.isUsingCustomPdf,
                            selectedBg = Color(0xFFDC2626),
                            unselectedBg = Color(0xFFFEE2E2),
                            selectedText = Color.White,
                            unselectedText = Color(0xFF991B1B),
                            leadingIcon = Icons.Default.PictureAsPdf,
                            onClick = onPickPdf
                        )
                    }
                }

                // 11 High School Subjects Row
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(HighSchoolSubject.entries) { subject ->
                        val selected = !uiState.isUsingCustomPdf && uiState.selectedSubject == subject
                        CurriculumFilterPill(
                            label = subject.titleAr,
                            selected = selected,
                            selectedBg = Color(0xFF059669),
                            unselectedBg = EmeraldSoftBg,
                            selectedText = Color.White,
                            unselectedText = Color(0xFF065F46),
                            onClick = { onSelectSubject(subject) }
                        )
                    }
                }

                // Chapters Row
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(uiState.selectedSubject.chapters) { chapter ->
                        val selected = !uiState.isUsingCustomPdf && uiState.selectedChapter == chapter
                        CurriculumFilterPill(
                            label = chapter,
                            selected = selected,
                            selectedBg = Color(0xFF0F172A),
                            unselectedBg = Color(0xFFE2E8F0),
                            selectedText = Color.White,
                            unselectedText = Color(0xFF334155),
                            onClick = { onSelectChapter(chapter) }
                        )
                    }
                    if (uiState.isUsingCustomPdf) {
                        item {
                            CurriculumFilterPill(
                                label = "العودة للمنهج المدمج",
                                selected = false,
                                selectedBg = RoyalBlue,
                                unselectedBg = Color(0xFFE2E8F0),
                                selectedText = Color.White,
                                unselectedText = Color(0xFF0F172A),
                                onClick = onClearPdf
                            )
                        }
                    }
                }
            }
        }

        // 3. Character Shop Header + 2-Column 6-Character Grid matching Reference Screen 1 & 2
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "متجر الشخصيات",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF0F172A)
                )
                Text(
                    text = "القدرات والترقيات ➔",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = RoyalBlue,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenFullStore)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }

        items(GameCharacterId.entries.chunked(2)) { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                pair.forEach { character ->
                    CharacterShopCard(
                        character = character,
                        isOwned = character in shopState.ownedCharacters,
                        isEquipped = shopState.equippedCharacter == character,
                        canAfford = shopState.coins >= character.price,
                        onClick = { onBuyOrEquip(character) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (pair.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CurriculumFilterPill(
    label: String,
    selected: Boolean,
    selectedBg: Color,
    unselectedBg: Color,
    selectedText: Color,
    unselectedText: Color,
    leadingIcon: ImageVector? = null,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) selectedBg else unselectedBg,
        shadowElevation = if (selected) 3.dp else 0.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (selected) selectedText else unselectedText,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = label,
                color = if (selected) selectedText else unselectedText,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun CharacterShopCard(
    character: GameCharacterId,
    isOwned: Boolean,
    isEquipped: Boolean,
    canAfford: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = when {
        isEquipped -> RoyalBlue
        isOwned -> Color(0xFF10B981)
        else -> Color(0xFFE2E8F0)
    }

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(if (isEquipped) 2.dp else 1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isEquipped) 5.dp else 2.dp),
        modifier = modifier.testTag("character_card_${character.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CharacterPortraitCanvas(
                character = character,
                modifier = Modifier.size(112.dp)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = character.titleAr,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF0F172A),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = character.perkSummaryAr,
                fontSize = 11.sp,
                color = Color(0xFF64748B),
                textAlign = TextAlign.Center,
                maxLines = 2,
                lineHeight = 14.sp,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.height(30.dp)
            )
            Spacer(Modifier.height(8.dp))

            when {
                isEquipped -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(EmeraldSoftBg)
                            .padding(vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "مُفعَّل",
                            tint = Color(0xFF059669),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "مُفعَّل",
                            color = Color(0xFF047857),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp
                        )
                    }
                }
                isOwned -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(SkySoftBg)
                            .padding(vertical = 6.dp)
                    ) {
                        Text(
                            text = "تفعيل الشخصية",
                            color = RoyalBlue,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
                else -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (canAfford) GoldSoftBg else Color(0xFFF1F5F9))
                            .padding(vertical = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFF59E0B)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("ع", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "${character.price} عملة",
                            color = if (canAfford) Color(0xFF92400E) else Color(0xFF64748B),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StageProgressionMapTab(
    shopState: GameShopState,
    selectedStage: Int,
    onPlayStage: (Int) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "خريطة المراحل الـ $TOTAL_GAME_STAGES المتدرجة 🗺️",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "تتغير البيئة البصرية الثلاثية الأبعاد وبوابات الأسئلة والمضاعفات مع كل مرحلة حتى عرش أسطورة الثانوية!",
                        color = Color(0xFFCBD5E1),
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { shopState.unlockedStage / TOTAL_GAME_STAGES.toFloat() },
                        color = Color(0xFFFACC15),
                        trackColor = Color.White.copy(alpha = 0.2f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(50))
                    )
                }
            }
        }

        items(StageThemeEngine.allStages) { spec ->
            val unlocked = spec.number <= shopState.unlockedStage
            val completed = spec.number in shopState.completedStages
            val palette = StageThemeEngine.paletteFor(spec.number)
            val isCurrent = spec.number == selectedStage

            Card(
                onClick = { onPlayStage(spec.number) },
                shape = RoundedCornerShape(20.dp),
                border = if (isCurrent) BorderStroke(2.dp, GoldAccent) else null,
                elevation = CardDefaults.cardElevation(defaultElevation = if (unlocked) 4.dp else 1.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("stage_map_item_${spec.number}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                colors = if (unlocked) {
                                    listOf(palette.skyTop, palette.skyBottom)
                                } else {
                                    listOf(Color(0xFFCBD5E1), Color(0xFFE2E8F0))
                                }
                            )
                        )
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val textColor = when {
                        !unlocked -> Color(0xFF475569)
                        palette.isDarkEnvironment -> Color.White
                        else -> Color(0xFF0F172A)
                    }
                    val subTextColor = when {
                        !unlocked -> Color(0xFF64748B)
                        palette.isDarkEnvironment -> Color(0xFFE2E8F0)
                        else -> Color(0xFF334155)
                    }

                    // Stage Number Emblem
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(if (unlocked) Color(0xFFF59E0B) else Color(0xFF94A3B8))
                            .border(2.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (unlocked) {
                            Text(
                                text = "${spec.number}",
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        } else {
                            Icon(Icons.Default.Lock, contentDescription = "مغلقة", tint = Color.White)
                        }
                    }

                    Spacer(Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "المرحلة ${spec.number} • ${spec.nameAr}",
                                color = textColor,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            if (completed) {
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "مكتملة",
                                    tint = Color(0xFF22C55E),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = spec.environmentSummaryAr,
                            color = subTextColor,
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StageStatChip("سرعة ${spec.speedMultiplier}x")
                            StageStatChip("عملات ${spec.coinMultiplier}x")
                            StageStatChip("+${spec.bossRewardCoins} 🪙")
                        }
                    }

                    if (unlocked) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = "ابدأ المرحلة",
                                    tint = RoyalBlue
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StageStatChip(text: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color.Black.copy(alpha = 0.25f)
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

private data class LeaderboardCompetitor(
    val nameAr: String,
    val branchAr: String,
    val score: Int,
    val bestCombo: Int,
    val isCurrentStudent: Boolean = false
)

@Composable
private fun ChallengesAndStatsTab(
    shopState: GameShopState,
    uiState: GamesHubUiState,
    onPlayStage: (Int) -> Unit
) {
    val competitors = remember(shopState.highScore, shopState.bestCombo, uiState.studentBranch) {
        val baseList = listOf(
            LeaderboardCompetitor("أحمد خالد • أسطورة الثانوية", "علمي علوم", 18450, 10),
            LeaderboardCompetitor("مريم طارق • متفوقة", "علمي رياضة", 14200, 9),
            LeaderboardCompetitor("يوسف محمود • باحث", "علمي علوم", 9850, 7),
            LeaderboardCompetitor("سارة عبد الرحمن • متميزة", "أدبي", 6400, 6),
            LeaderboardCompetitor("عمر حسن • مجتهد", "علمي رياضة", 3200, 5),
            LeaderboardCompetitor(
                nameAr = "أنت (بطل متعلم 🌟)",
                branchAr = uiState.studentBranch,
                score = shopState.highScore,
                bestCombo = shopState.bestCombo,
                isCurrentStudent = true
            )
        )
        baseList.sortedByDescending { it.score }
    }
    val studentRank = competitors.indexOfFirst { it.isCurrentStudent } + 1

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "إحصائيات المتفوق 🏆",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0F172A)
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = GoldSoftBg,
                            border = BorderStroke(1.dp, GoldAccent)
                        ) {
                            Text(
                                text = "المركز #$studentRank على الجمهورية 🥇",
                                color = Color(0xFF92400E),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricBox("أعلى نقاط", "${shopState.highScore}", RoyalBlue, Modifier.weight(1f))
                        MetricBox("أعلى Combo", "x${shopState.bestCombo}", GoldAccent, Modifier.weight(1f))
                        MetricBox("إجابات صحيحة", "${shopState.totalCorrectAnswers}", Color(0xFF10B981), Modifier.weight(1f))
                    }
                }
            }
        }

        // Leaderboard & Ranking Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                border = BorderStroke(1.5.dp, Color(0xFFFACC15)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("leaderboard_ranking_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "لوحة الصدارة وترتيب الأوائل 👑",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "${uiState.selectedGrade.titleAr} • ${uiState.selectedSubject.titleAr}",
                            color = Color(0xFFFACC15),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    competitors.forEachIndexed { index, entry ->
                        val rank = index + 1
                        val medal = when (rank) {
                            1 -> "🥇"
                            2 -> "🥈"
                            3 -> "🥉"
                            else -> "#$rank"
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (entry.isCurrentStudent) {
                                Color(0xFF1E3A8A)
                            } else {
                                Color.White.copy(alpha = 0.08f)
                            },
                            border = if (entry.isCurrentStudent) {
                                BorderStroke(1.5.dp, Color(0xFFFACC15))
                            } else {
                                null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = medal,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFFFACC15)
                                    )
                                    Column {
                                        Text(
                                            text = entry.nameAr,
                                            color = if (entry.isCurrentStudent) Color(0xFFFEF08A) else Color.White,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            text = "الشعبة: ${entry.branchAr} • أعلى كومبو x${entry.bestCombo}",
                                            color = Color(0xFFCBD5E1),
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                                Text(
                                    text = "${entry.score} نقطة",
                                    color = Color(0xFF4ADE80),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "مصفوفة تحديات الزعماء وصناديق الكنز",
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF0F172A)
            )
        }

        items(StageThemeEngine.allStages) { spec ->
            val unlocked = spec.number <= shopState.unlockedStage
            val completed = spec.number in shopState.completedStages
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, if (completed) Color(0xFF10B981) else Color(0xFFE2E8F0))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "المرحلة ${spec.number}: ${spec.nameAr}",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = spec.bossChallengeTitleAr,
                            fontSize = 12.sp,
                            color = Color(0xFF64748B)
                        )
                        Text(
                            text = "مكافأة الصندوق: +${spec.bossRewardCoins} عملة ذهبية",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = GoldAccent
                        )
                    }
                    Button(
                        onClick = { onPlayStage(spec.number) },
                        enabled = unlocked,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (completed) Color(0xFF059669) else RoyalBlue
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = when {
                                !unlocked -> "مغلق"
                                completed -> "إعادة"
                                else -> "تحدَّ"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricBox(title: String, value: String, accent: Color, modifier: Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(accent.copy(alpha = 0.1f))
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = accent)
        Text(title, fontSize = 11.sp, color = Color(0xFF475569), fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun FullShopAndPowerUpsTab(
    shopState: GameShopState,
    onBuyOrEquip: (GameCharacterId) -> Unit,
    onUpgradePowerUp: (PowerUpType) -> Unit,
    onBuyHoverboardPack: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                border = BorderStroke(1.5.dp, Color(0xFF06B6D4)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("shop_hoverboard_pack_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF06B6D4).copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("🛹", fontSize = 26.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "حزمة زلاجات المتفوقين النفاثة 🛹",
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "معك الآن: ${shopState.hoverboardCount} زلاجات • انزلاق نفاث + جذب عملات + حماية كاملة من الاصطدام!",
                            color = Color(0xFFBAE6FD),
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = onBuyHoverboardPack,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (shopState.coins >= 350) Color(0xFF06B6D4) else Color(0xFF475569)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "+3 بـ 350 🪙",
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        item {
            Text(
                text = "الشخصيات الست القابلة للشراء والتبديل",
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF0F172A)
            )
        }

        items(GameCharacterId.entries.chunked(2)) { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                pair.forEach { character ->
                    CharacterShopCard(
                        character = character,
                        isOwned = character in shopState.ownedCharacters,
                        isEquipped = shopState.equippedCharacter == character,
                        canAfford = shopState.coins >= character.price,
                        onClick = { onBuyOrEquip(character) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "ترقية القدرات المساعدة والزلاجة (Power-Ups)",
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF0F172A)
            )
        }

        items(PowerUpType.entries) { powerUp ->
            val level = shopState.powerUpLevel(powerUp)
            val isMax = level >= powerUp.maxLevel
            val cost = powerUp.upgradePrice(level)
            val icon = when (powerUp) {
                PowerUpType.COIN_MAGNET -> Icons.Default.Bolt
                PowerUpType.KNOWLEDGE_SHIELD -> Icons.Default.Shield
                PowerUpType.GATE_DETECTOR -> Icons.Default.RemoveRedEye
                PowerUpType.HOVERBOARD -> Icons.Default.AutoAwesome
            }

            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("powerup_card_${powerUp.id}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(powerUp.accentColor.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = powerUp.titleAr, tint = powerUp.accentColor, modifier = Modifier.size(28.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${powerUp.titleAr} • المستوى $level/${powerUp.maxLevel}",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            color = Color(0xFF0F172A)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = powerUp.descriptionAr,
                            fontSize = 11.sp,
                            color = Color(0xFF64748B),
                            lineHeight = 15.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { level.toFloat() / powerUp.maxLevel.toFloat() },
                            color = powerUp.accentColor,
                            trackColor = Color(0xFFE2E8F0),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Button(
                        onClick = { onUpgradePowerUp(powerUp) },
                        enabled = !isMax,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (shopState.coins >= cost) GoldAccent else Color(0xFF94A3B8)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = if (isMax) "أقصى مستوى" else "$cost 🪙",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreGameCurriculumAiSetupDialog(
    uiState: GamesHubUiState,
    hoverboardCount: Int,
    onToggleEndlessMode: (Boolean) -> Unit,
    onSelectGrade: (HighSchoolGrade) -> Unit,
    onSelectSubject: (HighSchoolSubject) -> Unit,
    onSelectChapter: (String) -> Unit,
    onSaveDeepSeekKey: (String) -> Unit,
    onStartWithAiGeneration: () -> Unit,
    onStartInstant: () -> Unit,
    onDismiss: () -> Unit
) {
    var localDeepSeekKey by remember(uiState.deepSeekApiKey) { mutableStateOf(uiState.deepSeekApiKey) }
    var showDeepSeekInput by remember { mutableStateOf(uiState.deepSeekApiKey.isNotBlank()) }
    val stageSpec = StageThemeEngine.stageFor(uiState.pendingStageToStart)

    Dialog(onDismissRequest = { if (!uiState.isGeneratingQuestions) onDismiss() }) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pre_game_setup_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "إعداد المنهج قبل السباق 🎯",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "المرحلة ${stageSpec.number}: ${stageSpec.nameAr} • الشعبة: ${uiState.studentBranch} • زلاجاتك: $hoverboardCount 🛹",
                            fontSize = 12.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                    IconButton(
                        onClick = { if (!uiState.isGeneratingQuestions) onDismiss() },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "إغلاق", tint = Color(0xFF64748B))
                    }
                }

                // Mode Toggle inside Pre-Game Setup Dialog
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = { onToggleEndlessMode(true) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (uiState.isEndlessMode) Color(0xFF0F172A) else Color(0xFFF1F5F9),
                        border = BorderStroke(1.dp, if (uiState.isEndlessMode) Color(0xFFFACC15) else Color(0xFFE2E8F0)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "♾️ وضع الركض اللانهائي",
                            color = if (uiState.isEndlessMode) Color(0xFFFACC15) else Color(0xFF334155),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 9.dp)
                        )
                    }
                    Surface(
                        onClick = { onToggleEndlessMode(false) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (!uiState.isEndlessMode) RoyalBlue else Color(0xFFF1F5F9),
                        border = BorderStroke(1.dp, if (!uiState.isEndlessMode) RoyalBlue else Color(0xFFE2E8F0)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "🎯 وضع المرحلة المحددة",
                            color = if (!uiState.isEndlessMode) Color.White else Color(0xFF334155),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 9.dp)
                        )
                    }
                }

                // 1. Grade selection (pre-filled from student's onboarding age)
                Text(
                    text = "1. حدد الصف الدراسي (تم تحديده تلقائياً حسب سنك ${uiState.studentAge} سنة):",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E293B)
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(HighSchoolGrade.entries) { grade ->
                        val selected = uiState.selectedGrade == grade
                        Surface(
                            onClick = { onSelectGrade(grade) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) RoyalBlue else Color(0xFFF1F5F9),
                            border = BorderStroke(1.dp, if (selected) RoyalBlue else Color(0xFFE2E8F0))
                        ) {
                            Text(
                                text = grade.titleAr,
                                color = if (selected) Color.White else Color(0xFF334155),
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                // 2. Subject selection (Arabic, English, Math, Science, Physics, Chemistry, Biology, etc.)
                Text(
                    text = "2. اختر المادة التي تريد اللعب عليها (عربي، إنجليزي، رياضة، علوم، فيزياء، كيمياء...):",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E293B)
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(HighSchoolSubject.entries) { subject ->
                        val selected = uiState.selectedSubject == subject
                        Surface(
                            onClick = { onSelectSubject(subject) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) subject.accentColor else Color(0xFFF8FAFC),
                            border = BorderStroke(1.5.dp, if (selected) subject.accentColor else Color(0xFFE2E8F0))
                        ) {
                            Text(
                                text = subject.titleAr,
                                color = if (selected) Color.White else Color(0xFF0F172A),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                            )
                        }
                    }
                }

                // 3. Chapter selection
                Text(
                    text = "3. اختر الوحدة أو الفصل الدراسي:",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E293B)
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(uiState.selectedSubject.chapters) { chapter ->
                        val selected = uiState.selectedChapter == chapter
                        Surface(
                            onClick = { onSelectChapter(chapter) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) Color(0xFF0F172A) else Color(0xFFF1F5F9)
                        ) {
                            Text(
                                text = chapter,
                                color = if (selected) Color.White else Color(0xFF334155),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                // 4. Built-in AI or DeepSeek API Key toggle
                Surface(
                    onClick = { showDeepSeekInput = !showDeepSeekInput },
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (localDeepSeekKey.isNotBlank()) {
                                "🤖 مولّد الأسئلة: مفتاح DeepSeek مفعّل ✅"
                            } else {
                                "🤖 مولّد الأسئلة: الذكاء الاصطناعي المدمج (أو أضف مفتاح DeepSeek)"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1E293B)
                        )
                        Text(
                            text = if (showDeepSeekInput) "إخفاء" else "تعديل",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = RoyalBlue
                        )
                    }
                }

                AnimatedVisibility(visible = showDeepSeekInput) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = localDeepSeekKey,
                            onValueChange = {
                                localDeepSeekKey = it
                                onSaveDeepSeekKey(it)
                            },
                            label = { Text("مفتاح DeepSeek API (اختياري • sk-...)", fontSize = 12.sp) },
                            placeholder = { Text("اتركه فارغاً لاستخدام الذكاء الاصطناعي المدمج مجاناً", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // 5. Launch Buttons
                Button(
                    onClick = {
                        onSaveDeepSeekKey(localDeepSeekKey)
                        onStartWithAiGeneration()
                    },
                    enabled = !uiState.isGeneratingQuestions,
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("start_game_with_ai_button")
                ) {
                    if (uiState.isGeneratingQuestions) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("جارٍ توليد أسئلة المنهج بالذكاء الاصطناعي...", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                    } else {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color(0xFFFACC15))
                        Spacer(Modifier.width(8.dp))
                        Text("توليد أسئلة بالذكاء الاصطناعي وبدء اللعب ⚡", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                    }
                }

                OutlinedButton(
                    onClick = onStartInstant,
                    enabled = !uiState.isGeneratingQuestions,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.5.dp, RoyalBlue),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("start_game_instant_button")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = RoyalBlue)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "ابدأ اللعب فوراً (${uiState.selectedSubject.titleAr} • ${uiState.selectedGrade.titleAr}) 🚀",
                        color = RoyalBlue,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}
