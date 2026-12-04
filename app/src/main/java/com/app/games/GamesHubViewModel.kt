package com.app.games

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class GamesHubUiState(
    val selectedGrade: HighSchoolGrade = HighSchoolGrade.GRADE_3,
    val selectedSubject: HighSchoolSubject = HighSchoolSubject.PHYSICS,
    val selectedChapter: String = "المنهج كامل",
    val selectedStageNumber: Int = 1,
    val isEndlessMode: Boolean = true,
    val studentBranch: String = "علمي علوم",
    val customPdfTitle: String? = null,
    val customPdfQuestions: List<GameQuestion> = emptyList(),
    val isUsingCustomPdf: Boolean = false,
    val isGeneratingQuestions: Boolean = false,
    val statusBannerMessage: String? = null,
    val activeRunStageNumber: Int? = null,
    val activeRunSessionId: Long = 0L,
    val activeRunQuestions: List<GameQuestion> = emptyList(),
    val showPreGameSetupDialog: Boolean = false,
    val pendingStageToStart: Int = 1,
    val deepSeekApiKey: String = "",
    val studentAge: Int = 17
)

class GamesHubViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = GameShopRepository(application)
    private val userPrefsRepository = UserPreferencesRepository(application)

    val shopState: StateFlow<GameShopState> = repository.shopStateFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = GameShopState()
    )

    private val _uiState = MutableStateFlow(GamesHubUiState())
    val uiState: StateFlow<GamesHubUiState> = _uiState.asStateFlow()

    private val askedPromptHistory = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            try {
                userPrefsRepository.userSettingsFlow.collect { userSettings ->
                    val detectedGrade = HighSchoolGrade.fromStudentAgeOrText(
                        age = userSettings.studentAge,
                        gradeText = userSettings.studentGradeYear
                    )
                    val branch = userSettings.highSchoolBranch.ifBlank { "علمي علوم" }
                    val defaultSubject = when {
                        detectedGrade in listOf(
                            HighSchoolGrade.PREP_1,
                            HighSchoolGrade.PREP_2,
                            HighSchoolGrade.PREP_3
                        ) -> HighSchoolSubject.SCIENCE
                        branch.contains("رياض") -> HighSchoolSubject.MATH
                        branch.contains("أدب") || branch.contains("ادب") -> HighSchoolSubject.HISTORY
                        else -> HighSchoolSubject.PHYSICS
                    }
                    val savedScope = userSettings.selectedCurriculumScope.ifBlank { "المنهج كامل" }
                    _uiState.update { current ->
                        val chapterToUse = if (savedScope in defaultSubject.chapters) {
                            savedScope
                        } else {
                            defaultSubject.chapters.first()
                        }
                        current.copy(
                            selectedGrade = detectedGrade,
                            studentBranch = branch,
                            selectedSubject = defaultSubject,
                            selectedChapter = chapterToUse,
                            studentAge = userSettings.studentAge
                        )
                    }
                }
            } catch (_: Exception) {
            }
        }
        viewModelScope.launch {
            repository.deepSeekApiKeyFlow.collect { key ->
                _uiState.update { it.copy(deepSeekApiKey = key) }
            }
        }
        viewModelScope.launch {
            shopState.collect { shop ->
                _uiState.update { current ->
                    val clampedStage = current.selectedStageNumber.coerceIn(1, shop.unlockedStage)
                    current.copy(selectedStageNumber = if (current.selectedStageNumber == 1) shop.unlockedStage else clampedStage)
                }
            }
        }
    }

    fun toggleEndlessMode(enabled: Boolean) {
        _uiState.update { it.copy(isEndlessMode = enabled) }
    }

    fun selectGrade(grade: HighSchoolGrade) {
        _uiState.update { it.copy(selectedGrade = grade, isUsingCustomPdf = false) }
    }

    fun selectSubject(subject: HighSchoolSubject) {
        _uiState.update { current ->
            val keepCurrentScope = current.selectedChapter in listOf("المنهج كامل", "الفصل الأول", "الفصل الثاني", "الفصل الثالث") &&
                current.selectedChapter in subject.chapters
            current.copy(
                selectedSubject = subject,
                selectedChapter = if (keepCurrentScope) current.selectedChapter else subject.chapters.first(),
                isUsingCustomPdf = false
            )
        }
    }

    fun selectChapter(chapter: String) {
        _uiState.update { it.copy(selectedChapter = chapter, isUsingCustomPdf = false) }
    }

    fun selectStage(stageNumber: Int) {
        val unlocked = shopState.value.unlockedStage
        if (stageNumber in 1..unlocked) {
            _uiState.update { it.copy(selectedStageNumber = stageNumber) }
        } else {
            showStatus("أكمل المرحلة ${stageNumber - 1} أولاً لفتح هذه المرحلة 🔒")
        }
    }

    fun openPreGameSetup(stageNumber: Int = _uiState.value.selectedStageNumber) {
        val unlocked = shopState.value.unlockedStage
        if (stageNumber !in 1..unlocked) {
            showStatus("أكمل المرحلة ${stageNumber - 1} أولاً لفتح هذه المرحلة 🔒")
            return
        }
        _uiState.update {
            it.copy(
                selectedStageNumber = stageNumber,
                pendingStageToStart = stageNumber,
                showPreGameSetupDialog = true
            )
        }
    }

    fun dismissPreGameSetup() {
        _uiState.update { it.copy(showPreGameSetupDialog = false) }
    }

    fun saveDeepSeekApiKey(apiKey: String) {
        _uiState.update { it.copy(deepSeekApiKey = apiKey) }
        viewModelScope.launch {
            repository.saveDeepSeekApiKey(apiKey)
            if (apiKey.isNotBlank()) {
                showStatus("تم حفظ مفتاح DeepSeek لتوليد أسئلة المنهج الذكية ✅")
            }
        }
    }

    fun clearStatusBanner() {
        _uiState.update { it.copy(statusBannerMessage = null) }
    }

    private fun showStatus(msg: String) {
        _uiState.update { it.copy(statusBannerMessage = msg) }
    }

    fun buyOrEquipCharacter(character: GameCharacterId) {
        viewModelScope.launch {
            val (_, message) = repository.purchaseOrEquipCharacter(character)
            showStatus(message)
        }
    }

    fun upgradePowerUp(type: PowerUpType) {
        viewModelScope.launch {
            val (_, message) = repository.upgradePowerUp(type)
            showStatus(message)
        }
    }

    fun buyHoverboardPack() {
        viewModelScope.launch {
            val (_, message) = repository.buyHoverboardPack()
            showStatus(message)
        }
    }

    fun consumeHoverboard() {
        viewModelScope.launch {
            repository.consumeHoverboard()
        }
    }

    fun addCoinsLive(amount: Int) {
        if (amount <= 0) return
        viewModelScope.launch {
            repository.addCoinsImmediately(amount)
        }
    }

    fun importPdfForGame(uri: Uri) {
        viewModelScope.launch {
            val fileTitle = resolveDisplayName(uri) ?: "ملف دراسي.pdf"
            _uiState.update {
                it.copy(
                    isGeneratingQuestions = true,
                    statusBannerMessage = "جارٍ تحليل «$fileTitle» وتجهيز بوابات الأسئلة..."
                )
            }
            val extracted = HighSchoolCurriculumBank.generateQuestionsFromPdf(
                context = getApplication(),
                pdfUri = uri,
                fileTitle = fileTitle
            )
            if (extracted.isNotEmpty()) {
                _uiState.update {
                    it.copy(
                        customPdfTitle = fileTitle,
                        customPdfQuestions = extracted,
                        isUsingCustomPdf = true,
                        isGeneratingQuestions = false,
                        statusBannerMessage = "تم استخراج ${extracted.size} أسئلة من «$fileTitle» — اضغط العب فوراً! 🚀"
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isGeneratingQuestions = false,
                        statusBannerMessage = "تعذّر قراءة نص هذا الـ PDF (قد يكون مصوّراً بدون نص). جرب ملفاً نصياً أو العب من المنهج المدمج."
                    )
                }
            }
        }
    }

    fun clearCustomPdf() {
        _uiState.update {
            it.copy(
                isUsingCustomPdf = false,
                statusBannerMessage = "تم الرجوع إلى شجرة المناهج الدراسية المدمجة."
            )
        }
    }

    /**
     * يولّد أسئلة جديدة بالذكاء الاصطناعي (DeepSeek أو Gemini) قبل دخول السباق مباشرة حسب الصف والمادة المختارة!
     */
    fun generateAiQuestionsAndStartStage(stageNumber: Int = _uiState.value.pendingStageToStart) {
        val unlocked = shopState.value.unlockedStage
        val safeStage = stageNumber.coerceIn(1, unlocked)
        val state = _uiState.value

        if (state.isUsingCustomPdf && state.customPdfQuestions.isNotEmpty()) {
            _uiState.update { it.copy(showPreGameSetupDialog = false) }
            startStage(safeStage)
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isGeneratingQuestions = true,
                    statusBannerMessage = "جارٍ توليد أسئلة «${state.selectedSubject.titleAr}» (${state.selectedGrade.titleAr}) بالذكاء الاصطناعي..."
                )
            }
            val stageSpec = StageThemeEngine.stageFor(safeStage)
            val offlineFallback = HighSchoolCurriculumBank.getOfflineQuestions(
                grade = state.selectedGrade,
                subject = state.selectedSubject,
                chapter = state.selectedChapter
            )
            val aiQuestions = HighSchoolCurriculumBank.generateFreshQuestionsWithAi(
                grade = state.selectedGrade,
                subject = state.selectedSubject,
                chapter = state.selectedChapter,
                stageSpec = stageSpec,
                excludePrompts = askedPromptHistory.toSet(),
                deepSeekApiKey = state.deepSeekApiKey
            )
            val combinedPool = if (aiQuestions.isNotEmpty()) {
                aiQuestions + offlineFallback
            } else {
                offlineFallback
            }
            val orderedPool = buildRunQuestionDeck(combinedPool, stageSpec.standardGatesCount)
            val newSessionId = _uiState.value.activeRunSessionId + 1L

            _uiState.update {
                it.copy(
                    isGeneratingQuestions = false,
                    showPreGameSetupDialog = false,
                    statusBannerMessage = null,
                    selectedStageNumber = safeStage,
                    activeRunStageNumber = safeStage,
                    activeRunSessionId = newSessionId,
                    activeRunQuestions = orderedPool
                )
            }
        }
    }

    /**
     * يطلق المرحلة المحددة فوراً ببنك المنهج الأوفلاين (أو ملف الـ PDF) مع توليد أسئلة متجددة من الذكاء الاصطناعي في الخلفية!
     */
    fun startStage(stageNumber: Int = _uiState.value.selectedStageNumber) {
        val unlocked = shopState.value.unlockedStage
        val safeStage = stageNumber.coerceIn(1, unlocked)
        val state = _uiState.value

        val initialPool = if (state.isUsingCustomPdf && state.customPdfQuestions.isNotEmpty()) {
            state.customPdfQuestions
        } else {
            HighSchoolCurriculumBank.getOfflineQuestions(
                grade = state.selectedGrade,
                subject = state.selectedSubject,
                chapter = state.selectedChapter
            )
        }

        val stageSpec = StageThemeEngine.stageFor(safeStage)
        val orderedPool = buildRunQuestionDeck(initialPool, stageSpec.standardGatesCount)
        val newSessionId = state.activeRunSessionId + 1L

        _uiState.update {
            it.copy(
                showPreGameSetupDialog = false,
                selectedStageNumber = safeStage,
                activeRunStageNumber = safeStage,
                activeRunSessionId = newSessionId,
                activeRunQuestions = orderedPool
            )
        }

        // Background AI refresh: ONLY append fresh questions for UPCOMING gates —
        // NEVER overwrite early indices that the player may already be reading or approaching!
        if (!state.isUsingCustomPdf) {
            viewModelScope.launch {
                val aiQuestions = HighSchoolCurriculumBank.generateFreshQuestionsWithAi(
                    grade = state.selectedGrade,
                    subject = state.selectedSubject,
                    chapter = state.selectedChapter,
                    stageSpec = stageSpec,
                    excludePrompts = askedPromptHistory.toSet(),
                    deepSeekApiKey = state.deepSeekApiKey
                )
                if (aiQuestions.isNotEmpty()) {
                    _uiState.update { current ->
                        if (current.activeRunStageNumber == safeStage && current.activeRunSessionId == newSessionId) {
                            val preservedPrefix = current.activeRunQuestions.take(2)
                            val refreshedTail = buildRunQuestionDeck(aiQuestions + initialPool, stageSpec.standardGatesCount)
                            current.copy(activeRunQuestions = preservedPrefix + refreshedTail)
                        } else {
                            current
                        }
                    }
                }
            }
        }
    }

    fun exitActiveRun() {
        _uiState.update { it.copy(activeRunStageNumber = null) }
    }

    suspend fun finishRunAndPersist(
        stageNumber: Int,
        victory: Boolean,
        trackCoins: Int,
        score: Int,
        correctAnswers: Int,
        wrongAnswers: Int,
        maxCombo: Int
    ): RunSummaryResult {
        val spec = StageThemeEngine.stageFor(stageNumber)
        val bossBonus = if (victory) spec.bossRewardCoins else 0
        val totalCoinsAdded = trackCoins + bossBonus

        val newlyUnlocked = repository.recordRunOutcome(
            stageNumber = stageNumber,
            victory = victory,
            totalCoinsAdded = totalCoinsAdded,
            alreadyPersistedTrackCoins = trackCoins,
            score = score,
            correctAnswers = correctAnswers,
            maxCombo = maxCombo
        )

        if (newlyUnlocked != null) {
            _uiState.update { it.copy(selectedStageNumber = newlyUnlocked) }
        }

        return RunSummaryResult(
            stageNumber = stageNumber,
            victory = victory,
            coinsEarnedFromTrack = trackCoins,
            bossChestBonus = bossBonus,
            totalCoinsAdded = totalCoinsAdded,
            score = score,
            correctAnswers = correctAnswers,
            wrongAnswers = wrongAnswers,
            maxCombo = maxCombo,
            newlyUnlockedStage = newlyUnlocked,
            chestNameAr = spec.chestNameAr,
            bonusPowerUpGranted = if (victory) spec.bonusPowerUp else null
        )
    }

    fun markQuestionAsked(prompt: String) {
        if (askedPromptHistory.size > 120) askedPromptHistory.clear()
        askedPromptHistory.add(prompt)
    }

    private fun buildRunQuestionDeck(raw: List<GameQuestion>, standardGatesCount: Int): List<GameQuestion> {
        val shuffledRaw = raw.map { HighSchoolCurriculumBank.shuffleQuestionOptions(it) }
        val normal = shuffledRaw.filterNot { it.isBossQuestion }.shuffled()
        val boss = shuffledRaw.filter { it.isBossQuestion }.shuffled()
        val fallbackNormal = if (normal.isEmpty()) shuffledRaw else normal
        val combined = mutableListOf<GameQuestion>()
        while (combined.size < standardGatesCount && fallbackNormal.isNotEmpty()) {
            combined.addAll(fallbackNormal.map { HighSchoolCurriculumBank.shuffleQuestionOptions(it) })
        }
        val firstStandard = combined.take(standardGatesCount)
        val bossQuestion = boss.firstOrNull()
            ?: fallbackNormal.lastOrNull()?.copy(isBossQuestion = true)
        return buildList {
            addAll(firstStandard)
            if (bossQuestion != null) add(HighSchoolCurriculumBank.shuffleQuestionOptions(bossQuestion))
            addAll(fallbackNormal.shuffled().map { HighSchoolCurriculumBank.shuffleQuestionOptions(it) })
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return try {
            getApplication<Application>().contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        } catch (_: Exception) {
            uri.lastPathSegment?.substringAfterLast('/')
        }
    }
}
