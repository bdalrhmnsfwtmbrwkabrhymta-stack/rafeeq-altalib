package com.example.ui.screens.onboarding

import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.preferences.UserSettings
import com.example.ui.MainViewModel
import kotlinx.coroutines.delay
import java.util.Locale

private const val TOTAL_ASTRA_STEPS = 11

private val OnboardingPrimaryBlue = Color(0xFF1A6FE3)
private val OnboardingDeepText = Color(0xFF0F172A)
private val OnboardingSubText = Color(0xFF475569)
private val OnboardingCardBg = Color(0xFFF8FAFC)
private val OnboardingSelectedCardBg = Color(0xFFEFF6FF)
private val OnboardingBorderColor = Color(0xFFE2E8F0)

@Composable
fun AstraOnboardingFlowScreen(
    viewModel: MainViewModel,
    userSettings: UserSettings,
    onFinishSetup: () -> Unit
) {
    val context = LocalContext.current
    val firebaseUser by viewModel.firebaseUser.collectAsState()
    val isAuthLoading by viewModel.isAuthLoading.collectAsState()

    var currentStep by remember { mutableIntStateOf(0) }

    // Collected student onboarding profile state
    var displayName by remember {
        mutableStateOf(
            userSettings.userName.takeIf { it.isNotBlank() && it != "الطالب المثالي" && it != "عبد الرحمن صفوت" }
                ?: firebaseUser?.displayName.orEmpty()
        )
    }
    var userEmail by remember {
        mutableStateOf(firebaseUser?.email ?: userSettings.userGmail)
    }
    var selectedRole by remember {
        mutableStateOf(
            AstraUserRole.entries.firstOrNull { it.id == userSettings.userRole } ?: AstraUserRole.STUDENT
        )
    }
    var studentAge by remember { mutableIntStateOf(userSettings.studentAge.coerceIn(6, 35)) }
    var selectedCountry by remember {
        mutableStateOf(
            AstraOnboardingCatalog.countries.firstOrNull { it.nameAr == userSettings.countryLocation }
                ?: AstraOnboardingCatalog.countries.first()
        )
    }
    var selectedStage by remember {
        mutableStateOf(
            AstraEducationStage.entries.firstOrNull {
                it.id.equals(userSettings.educationalStage, ignoreCase = true) ||
                    it.titleAr.contains(userSettings.educationalStage)
            } ?: AstraEducationStage.HIGH_SCHOOL
        )
    }
    var selectedGrade by remember {
        mutableStateOf(
            userSettings.studentGradeYear.ifBlank { selectedStage.defaultGrades.last() }
        )
    }
    var selectedTrack by remember {
        mutableStateOf(
            userSettings.highSchoolBranch.ifBlank {
                AstraOnboardingCatalog.tracksForStage(selectedStage).first().id
            }
        )
    }
    var selectedGoal by remember {
        mutableStateOf(
            AstraOnboardingCatalog.studyGoals.firstOrNull { it.titleAr == userSettings.studyGoal }
                ?: AstraOnboardingCatalog.studyGoals[1]
        )
    }
    var focusSubject by remember { mutableStateOf(userSettings.focusSubject.ifBlank { "الفيزياء" }) }
    var selectedCurriculumScope by remember {
        mutableStateOf(userSettings.selectedCurriculumScope.ifBlank { "المنهج كامل" })
    }
    var customSubjectInput by remember { mutableStateOf("") }
    var subjectSearchQuery by remember { mutableStateOf("") }
    var customSubjects by remember { mutableStateOf<List<String>>(emptyList()) }
    var examStressLevel by remember { mutableIntStateOf(userSettings.examStressLevel.coerceIn(0, 100)) }
    var selectedConcern by remember { mutableStateOf(userSettings.examConcern.ifBlank { AstraOnboardingCatalog.examConcerns.first() }) }
    var dailyMinutes by remember { mutableIntStateOf(userSettings.dailyStudyMinutes.takeIf { it in AstraOnboardingCatalog.dailyMinuteOptions } ?: 60) }
    var isCommitmentLocked by remember { mutableStateOf(false) }
    var selectedTimeSlot by remember {
        mutableStateOf(
            AstraOnboardingCatalog.studyTimeSlots.firstOrNull {
                userSettings.preferredStudySlot.contains(it.titleAr)
            } ?: AstraOnboardingCatalog.studyTimeSlots[2]
        )
    }
    var selectedTutor by remember { mutableStateOf(AstraTutorPersona.fromId(userSettings.tutorPersona)) }
    var selectedTheme by remember {
        mutableStateOf(
            AstraThemeMode.entries.firstOrNull { it.id == userSettings.themePreference } ?: AstraThemeMode.LIGHT
        )
    }
    var isSpeakingSample by remember { mutableStateOf(false) }

    // Keep email & name synced when Google Sign-In finishes
    LaunchedEffect(firebaseUser, userSettings.userGmail) {
        val emailCandidate = firebaseUser?.email ?: userSettings.userGmail
        if (emailCandidate.isNotBlank()) userEmail = emailCandidate
        firebaseUser?.let { user ->
            if (displayName.isBlank() && !user.displayName.isNullOrBlank()) {
                displayName = user.displayName.orEmpty()
            }
        }
    }

    // Real Android TextToSpeech for Arabic Tutor Voice Preview (Sally / Neil / Buzz)
    var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(context) {
        var engine: TextToSpeech? = null
        try {
            engine = TextToSpeech(context.applicationContext) { status ->
                try {
                    if (status == TextToSpeech.SUCCESS) {
                        engine?.language = Locale("ar", "EG")
                    }
                } catch (_: Throwable) {}
            }
            ttsEngine = engine
        } catch (_: Throwable) {
            ttsEngine = null
        }
        onDispose {
            try {
                engine?.stop()
                engine?.shutdown()
            } catch (_: Throwable) {}
            ttsEngine = null
        }
    }

    fun speakTutorSample(persona: AstraTutorPersona) {
        val tts = ttsEngine ?: return
        try {
            tts.setPitch(persona.ttsPitch)
            tts.setSpeechRate(persona.ttsRate)
            isSpeakingSample = true
            tts.speak(persona.sampleSpeechAr, TextToSpeech.QUEUE_FLUSH, null, "astra_tutor_${persona.id}")
        } catch (_: Throwable) {
            isSpeakingSample = false
        }
    }

    LaunchedEffect(isSpeakingSample) {
        if (isSpeakingSample) {
            delay(3600L)
            isSpeakingSample = false
        }
    }

    BackHandler(enabled = currentStep in 1 until TOTAL_ASTRA_STEPS) {
        currentStep = (currentStep - 1).coerceAtLeast(0)
    }

    val activeAccent = if (currentStep == 9) selectedTutor.accentColor else OnboardingPrimaryBlue

    AstraCosmicBackground(accentColor = activeAccent) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 14.dp)
        ) {
            // Top segmented progress bar + back button (hidden on final plan builder step)
            if (currentStep < TOTAL_ASTRA_STEPS) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (currentStep > 0) {
                        IconButton(
                            onClick = { currentStep-- },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFF1F5F9))
                                .testTag("onboarding_back_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "رجوع",
                                tint = OnboardingDeepText
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.size(48.dp))
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    // 3-segment progress bar
                    val overallProgress = (currentStep + 1).toFloat() / TOTAL_ASTRA_STEPS.toFloat()
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (seg in 0 until 3) {
                            val segStart = seg / 3f
                            val segFill = ((overallProgress - segStart) * 3f).coerceIn(0f, 1f)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color(0xFFE2E8F0))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(segFill)
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(OnboardingPrimaryBlue, Color(0xFF4F46E5))
                                            )
                                        )
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Text(
                        text = "${currentStep + 1}/$TOTAL_ASTRA_STEPS",
                        color = OnboardingSubText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(18.dp))
            }

            // Step content area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                AnimatedContent(
                    targetState = currentStep,
                    transitionSpec = {
                        fadeIn(tween(240)) + slideInHorizontally { it / 6 } togetherWith
                            fadeOut(tween(180)) + slideOutHorizontally { -it / 6 }
                    },
                    label = "astra_step_transition"
                ) { step ->
                    when (step) {
                        0 -> StepWelcomeGoogleAndName(
                            displayName = displayName,
                            onNameChange = { displayName = it },
                            firebaseEmail = userEmail.takeIf { it.isNotBlank() },
                            isAuthLoading = isAuthLoading,
                            onGoogleSignIn = {
                                viewModel.signInWithGoogle(
                                    context = context,
                                    fallbackEmail = userEmail,
                                    fallbackName = displayName
                                ) { ok, msg ->
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    if (ok) {
                                        val latestEmail = viewModel.userSettings.value.userGmail
                                        if (latestEmail.isNotBlank()) userEmail = latestEmail
                                        if (displayName.isBlank()) {
                                            displayName = viewModel.userSettings.value.userName
                                                .takeIf { it != "الطالب المثالي" }.orEmpty()
                                        }
                                        if (viewModel.userSettings.value.isOnboardingCompleted) {
                                            onFinishSetup()
                                        }
                                    }
                                }
                            }
                        )
                        1 -> StepRolePicker(
                            selectedRole = selectedRole,
                            onSelectRole = { selectedRole = it }
                        )
                        2 -> StepAgeCurvedRuler(
                            age = studentAge,
                            onAgeChange = { studentAge = it }
                        )
                        3 -> StepCountryCurriculum(
                            selectedCountry = selectedCountry,
                            onSelectCountry = { selectedCountry = it }
                        )
                        4 -> StepStageGradeTrack(
                            selectedStage = selectedStage,
                            selectedGrade = selectedGrade,
                            selectedTrack = selectedTrack,
                            selectedCurriculumScope = selectedCurriculumScope,
                            onSelectStage = { stage ->
                                selectedStage = stage
                                selectedGrade = stage.defaultGrades.last()
                                selectedTrack = AstraOnboardingCatalog.tracksForStage(stage).first().id
                                focusSubject = AstraOnboardingCatalog.subjectsFor(stage, selectedTrack).first()
                            },
                            onSelectGrade = { selectedGrade = it },
                            onSelectTrack = { track ->
                                selectedTrack = track
                                focusSubject = AstraOnboardingCatalog.subjectsFor(selectedStage, track).first()
                            },
                            onSelectCurriculumScope = { selectedCurriculumScope = it }
                        )
                        5 -> StepStudyGoal(
                            selectedGoal = selectedGoal,
                            onSelectGoal = { selectedGoal = it }
                        )
                        6 -> StepSubjectSelection(
                            stage = selectedStage,
                            track = selectedTrack,
                            selectedSubject = focusSubject,
                            selectedCurriculumScope = selectedCurriculumScope,
                            onSelectCurriculumScope = { selectedCurriculumScope = it },
                            searchQuery = subjectSearchQuery,
                            onSearchChange = { subjectSearchQuery = it },
                            customSubjects = customSubjects,
                            customInput = customSubjectInput,
                            onCustomInputChange = { customSubjectInput = it },
                            onAddCustomSubject = {
                                val clean = customSubjectInput.trim()
                                if (clean.isNotBlank()) {
                                    if (!customSubjects.contains(clean)) {
                                        customSubjects = customSubjects + clean
                                    }
                                    focusSubject = clean
                                    customSubjectInput = ""
                                }
                            },
                            onSelectSubject = { focusSubject = it }
                        )
                        7 -> StepStressAndConcern(
                            stressLevel = examStressLevel,
                            onStressChange = { examStressLevel = it },
                            selectedConcern = selectedConcern,
                            onSelectConcern = { selectedConcern = it }
                        )
                        8 -> StepDailyCommitment(
                            dailyMinutes = dailyMinutes,
                            onMinutesChange = {
                                dailyMinutes = it
                                isCommitmentLocked = false
                            },
                            isCommitted = isCommitmentLocked,
                            onCommit = { isCommitmentLocked = true }
                        )
                        9 -> StepStudyTimeAndTutor(
                            selectedSlot = selectedTimeSlot,
                            onSelectSlot = { selectedTimeSlot = it },
                            selectedTutor = selectedTutor,
                            isSpeaking = isSpeakingSample,
                            onSelectTutor = {
                                selectedTutor = it
                                speakTutorSample(it)
                            },
                            onSpeakSample = { speakTutorSample(selectedTutor) }
                        )
                        10 -> StepThemeSelection(
                            selectedTheme = selectedTheme,
                            onSelectTheme = { selectedTheme = it }
                        )
                        else -> StepBuildingStudyPlan(
                            country = selectedCountry,
                            displayName = displayName.ifBlank { "يا بطل" },
                            gradeYear = selectedGrade,
                            track = selectedTrack,
                            focusSubject = focusSubject,
                            dailyMinutes = dailyMinutes,
                            preferredSlot = "${selectedTimeSlot.titleAr} (${selectedTimeSlot.rangeAr})",
                            tutor = selectedTutor,
                            onFinishedBuilding = {
                                val finalName = displayName.trim().ifBlank { "طالب مُتعلِّم" }
                                val cohortId = AstraOnboardingCatalog.buildCohortId(
                                    countryId = selectedCountry.id,
                                    stage = selectedStage,
                                    gradeYear = selectedGrade,
                                    track = selectedTrack
                                )
                                val allSubjects = (AstraOnboardingCatalog.subjectsFor(selectedStage, selectedTrack) + customSubjects).distinct()
                                val planSummary = AstraOnboardingCatalog.buildPersonalizedPlanSummary(
                                    name = finalName,
                                    gradeYear = selectedGrade,
                                    track = selectedTrack,
                                    focusSubject = focusSubject,
                                    dailyMinutes = dailyMinutes,
                                    preferredSlot = "${selectedTimeSlot.titleAr} (${selectedTimeSlot.rangeAr})",
                                    tutor = selectedTutor
                                )
                                viewModel.saveAstraOnboardingAndSync(
                                    displayName = finalName,
                                    email = userEmail,
                                    userRole = selectedRole.id,
                                    studentAge = studentAge,
                                    country = selectedCountry.nameAr,
                                    educationalStage = selectedStage.id,
                                    gradeYear = selectedGrade,
                                    studyTrack = selectedTrack,
                                    studyGoal = selectedGoal.titleAr,
                                    focusSubject = focusSubject,
                                    examStressLevel = examStressLevel,
                                    examConcern = selectedConcern,
                                    dailyMinutes = dailyMinutes,
                                    preferredStudySlot = "${selectedTimeSlot.titleAr} (${selectedTimeSlot.rangeAr})",
                                    tutorPersona = selectedTutor.id,
                                    themePreference = selectedTheme.id,
                                    cohortId = cohortId,
                                    planSummary = planSummary,
                                    studySubjects = allSubjects,
                                    selectedCurriculumScope = selectedCurriculumScope
                                ) { _, msg ->
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    onFinishSetup()
                                }
                            }
                        )
                    }
                }
            }

            // Bottom Primary CTA button (Royal Blue rounded pill on White background)
            if (currentStep < TOTAL_ASTRA_STEPS) {
                Spacer(modifier = Modifier.height(14.dp))
                val canAdvance = when (currentStep) {
                    0 -> displayName.trim().length >= 2 || firebaseUser != null || userEmail.isNotBlank()
                    else -> true
                }
                Button(
                    onClick = {
                        if (currentStep == 8 && !isCommitmentLocked) {
                            isCommitmentLocked = true
                        } else {
                            currentStep++
                        }
                    },
                    enabled = canAdvance,
                    shape = RoundedCornerShape(30.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OnboardingPrimaryBlue,
                        contentColor = Color.White,
                        disabledContainerColor = Color(0xFFCBD5E1),
                        disabledContentColor = Color(0xFF64748B)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("onboarding_next_btn")
                ) {
                    Text(
                        text = when (currentStep) {
                            0 -> "ابدأ بناء خطتك"
                            8 -> if (isCommitmentLocked) "أكمل" else "تثبيت الهدف والمتابعة"
                            10 -> "جهّز خطتي الدراسية ✨"
                            else -> "أكمل"
                        },
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }
        }
    }
}

@Composable
private fun StepWelcomeGoogleAndName(
    displayName: String,
    onNameChange: (String) -> Unit,
    firebaseEmail: String?,
    isAuthLoading: Boolean,
    onGoogleSignIn: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(10.dp))
        Surface(
            shape = RoundedCornerShape(50),
            color = OnboardingSelectedCardBg,
            border = BorderStroke(1.2.dp, OnboardingPrimaryBlue.copy(alpha = 0.45f))
        ) {
            Text(
                text = "أهلاً بك في مُتعلِّم ✨",
                color = OnboardingPrimaryBlue,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 7.dp)
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = "أهلاً بك في مُتعلِّم!\nلنبنِ خطتك الدراسية معاً",
            color = OnboardingDeepText,
            fontSize = 27.sp,
            fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center,
            lineHeight = 36.sp
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "سجّل الدخول بحساب Google لمزامنة خطتك وامتحاناتك ودردشة دفعتك على السحابة مجاناً.",
            color = OnboardingSubText,
            fontSize = 13.5.sp,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Google Sign-In Card (White / Soft Blue Surface)
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = OnboardingCardBg,
            border = BorderStroke(
                1.5.dp,
                if (firebaseEmail != null) Color(0xFF10B981) else OnboardingPrimaryBlue.copy(alpha = 0.45f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (firebaseEmail != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.Verified, contentDescription = "متصل", tint = Color(0xFF10B981))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "تم ربط حساب Google بنجاح ☁️",
                                color = OnboardingDeepText,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Text(firebaseEmail, color = OnboardingSubText, fontSize = 12.sp)
                        }
                    }
                } else {
                    Button(
                        onClick = onGoogleSignIn,
                        enabled = !isAuthLoading,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = OnboardingPrimaryBlue,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("onboarding_google_signin_btn")
                    ) {
                        if (isAuthLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.AccountCircle, contentDescription = "Google", modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("المتابعة باستخدام Google (Gmail)", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "يحفظ خطتك، نتائج الامتحانات، ورسائل دفعتك تلقائياً في مُتعلِّم",
                        color = OnboardingSubText,
                        fontSize = 11.5.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        Text(
            text = "ما هو اسمك الذي تفضل أن نناديك به في مُتعلِّم؟",
            color = OnboardingDeepText,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = displayName,
            onValueChange = onNameChange,
            placeholder = { Text("اكتب اسمك هنا (مثال: أحمد محمد)", color = Color(0xFF94A3B8)) },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = OnboardingDeepText,
                unfocusedTextColor = OnboardingDeepText,
                focusedBorderColor = OnboardingPrimaryBlue,
                unfocusedBorderColor = OnboardingBorderColor,
                focusedContainerColor = OnboardingCardBg,
                unfocusedContainerColor = OnboardingCardBg
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("onboarding_name_input")
        )
    }
}

@Composable
private fun StepRolePicker(
    selectedRole: AstraUserRole,
    onSelectRole: (AstraUserRole) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        StepHeader(title = "من يستخدم تطبيق مُتعلِّم؟", subtitle = "نخصص لك الواجهة والأدوات لتناسب دورك تماماً")
        Spacer(modifier = Modifier.height(18.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AstraUserRole.entries.forEach { role ->
                AstraOptionCard(
                    title = role.labelAr,
                    subtitle = role.subtitleAr,
                    emoji = role.emoji,
                    selected = selectedRole == role,
                    onClick = { onSelectRole(role) },
                    testTag = "role_${role.id}"
                )
            }
        }
    }
}

@Composable
private fun StepAgeCurvedRuler(
    age: Int,
    onAgeChange: (Int) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        StepHeader(title = "كم عمرك؟", subtitle = "يساعدنا العمر على ضبط أسلوب الشرح والاختبارات المناسبة لك")
        Spacer(modifier = Modifier.height(28.dp))
        AstraCurvedRulerAgePicker(age = age, onAgeChange = onAgeChange)
    }
}

@Composable
private fun StepCountryCurriculum(
    selectedCountry: AstraCountryOption,
    onSelectCountry: (AstraCountryOption) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        StepHeader(
            title = "هل تدرس في هذا البلد؟",
            subtitle = "سنضبط الكتب الدراسية والمناهج الرسمية والامتحانات حسب بلدك"
        )
        Spacer(modifier = Modifier.height(14.dp))
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(AstraOnboardingCatalog.countries) { country ->
                AstraOptionCard(
                    title = country.nameAr,
                    subtitle = country.curriculumLabel,
                    emoji = country.flagEmoji,
                    selected = selectedCountry.id == country.id,
                    onClick = { onSelectCountry(country) },
                    testTag = "country_${country.id}"
                )
            }
        }
    }
}

@Composable
private fun StepStageGradeTrack(
    selectedStage: AstraEducationStage,
    selectedGrade: String,
    selectedTrack: String,
    selectedCurriculumScope: String,
    onSelectStage: (AstraEducationStage) -> Unit,
    onSelectGrade: (String) -> Unit,
    onSelectTrack: (String) -> Unit,
    onSelectCurriculumScope: (String) -> Unit
) {
    val tracks = remember(selectedStage) { AstraOnboardingCatalog.tracksForStage(selectedStage) }
    val curriculumScopes = remember {
        listOf("الفصل الأول", "الفصل الثاني", "الفصل الثالث", "المنهج كامل")
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        StepHeader(
            title = "حدد مرحلتك وصفّك وشعبتك",
            subtitle = "ستظهر لك الكتب، الألعاب، الامتحانات، ودفعتك مطابقة لصفّك وشعبتك وفصلك تلقائياً"
        )
        Spacer(modifier = Modifier.height(14.dp))

        Text("1. المرحلة التعليمية", color = OnboardingPrimaryBlue, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Spacer(modifier = Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AstraEducationStage.entries.forEach { stage ->
                AstraOptionCard(
                    title = stage.titleAr,
                    subtitle = stage.subtitleAr,
                    emoji = stage.emoji,
                    selected = selectedStage == stage,
                    onClick = { onSelectStage(stage) },
                    testTag = "stage_${stage.id}"
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
        Text("2. الصف الدراسي", color = OnboardingPrimaryBlue, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Spacer(modifier = Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            selectedStage.defaultGrades.forEach { grade ->
                val isSelected = selectedGrade == grade
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) OnboardingSelectedCardBg else OnboardingCardBg,
                    border = BorderStroke(1.2.dp, if (isSelected) OnboardingPrimaryBlue else OnboardingBorderColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { onSelectGrade(grade) }
                        .testTag("grade_option")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            grade,
                            color = OnboardingDeepText,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        if (isSelected) Icon(Icons.Default.CheckCircle, contentDescription = null, tint = OnboardingPrimaryBlue, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }

        if (tracks.size > 1) {
            Spacer(modifier = Modifier.height(18.dp))
            Text("3. الشعبة / المسار التخصصي (علمي علوم / علمي رياضة / أدبي)", color = OnboardingPrimaryBlue, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                tracks.forEach { track ->
                    AstraOptionCard(
                        title = track.titleAr,
                        subtitle = track.subtitleAr,
                        emoji = track.emoji,
                        selected = selectedTrack == track.id,
                        onClick = { onSelectTrack(track.id) },
                        testTag = "track_${track.id}"
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
        Text("4. نطاق المنهج الدراسي والامتحانات والألعاب", color = OnboardingPrimaryBlue, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            curriculumScopes.forEach { scopeLabel ->
                val isScopeSelected = selectedCurriculumScope == scopeLabel
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isScopeSelected) OnboardingPrimaryBlue else OnboardingCardBg,
                    border = BorderStroke(1.2.dp, if (isScopeSelected) OnboardingPrimaryBlue else OnboardingBorderColor),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clickable { onSelectCurriculumScope(scopeLabel) }
                        .testTag("curriculum_scope_chip")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = scopeLabel,
                            color = if (isScopeSelected) Color.White else OnboardingDeepText,
                            fontWeight = if (isScopeSelected) FontWeight.Black else FontWeight.SemiBold,
                            fontSize = 11.5.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun StepStudyGoal(
    selectedGoal: AstraStudyGoalOption,
    onSelectGoal: (AstraStudyGoalOption) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        StepHeader(title = "ما هو هدفك الرئيسي الآن؟", subtitle = "سنبني جدولك واختباراتك الذكية لخدمة هذا الهدف")
        Spacer(modifier = Modifier.height(18.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AstraOnboardingCatalog.studyGoals.forEach { goal ->
                AstraOptionCard(
                    title = goal.titleAr,
                    subtitle = goal.subtitleAr,
                    emoji = goal.emoji,
                    selected = selectedGoal.id == goal.id,
                    onClick = { onSelectGoal(goal) },
                    testTag = "goal_${goal.id}"
                )
            }
        }
    }
}

@Composable
private fun StepSubjectSelection(
    stage: AstraEducationStage,
    track: String,
    selectedSubject: String,
    selectedCurriculumScope: String,
    onSelectCurriculumScope: (String) -> Unit,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    customSubjects: List<String>,
    customInput: String,
    onCustomInputChange: (String) -> Unit,
    onAddCustomSubject: () -> Unit,
    onSelectSubject: (String) -> Unit
) {
    val allSubjects = remember(stage, track, customSubjects, searchQuery) {
        (AstraOnboardingCatalog.subjectsFor(stage, track) + customSubjects)
            .distinct()
            .filter { searchQuery.isBlank() || it.contains(searchQuery.trim(), ignoreCase = true) }
    }
    val curriculumScopes = remember {
        listOf("الفصل الأول", "الفصل الثاني", "الفصل الثالث", "المنهج كامل")
    }

    Column(modifier = Modifier.fillMaxSize()) {
        StepHeader(
            title = "اختر المادة ونطاق الفصول الدراسية",
            subtitle = "حدد المادة الأساسية والفصل الدراسي (الأول / الثاني / الثالث / المنهج كامل)"
        )
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            curriculumScopes.forEach { scopeLabel ->
                val isScopeSelected = selectedCurriculumScope == scopeLabel
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isScopeSelected) OnboardingPrimaryBlue else OnboardingCardBg,
                    border = BorderStroke(1.dp, if (isScopeSelected) OnboardingPrimaryBlue else OnboardingBorderColor),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .clickable { onSelectCurriculumScope(scopeLabel) }
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = scopeLabel,
                            color = if (isScopeSelected) Color.White else OnboardingDeepText,
                            fontWeight = if (isScopeSelected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("ابحث عن مادة...", color = Color(0xFF94A3B8)) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "بحث", tint = OnboardingPrimaryBlue) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = OnboardingDeepText,
                unfocusedTextColor = OnboardingDeepText,
                focusedBorderColor = OnboardingPrimaryBlue,
                unfocusedBorderColor = OnboardingBorderColor,
                focusedContainerColor = OnboardingCardBg,
                unfocusedContainerColor = OnboardingCardBg
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(allSubjects) { subj ->
                val isSelected = selectedSubject == subj
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isSelected) OnboardingPrimaryBlue else OnboardingCardBg,
                    border = BorderStroke(1.2.dp, if (isSelected) OnboardingPrimaryBlue else OnboardingBorderColor),
                    modifier = Modifier
                        .heightIn(min = 56.dp)
                        .clickable { onSelectSubject(subj) }
                        .testTag("subject_chip")
                ) {
                    Box(
                        modifier = Modifier.padding(12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = subj,
                            color = if (isSelected) Color.White else OnboardingDeepText,
                            fontWeight = if (isSelected) FontWeight.Black else FontWeight.SemiBold,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = customInput,
                onValueChange = onCustomInputChange,
                placeholder = { Text("+ أضف مادتك", color = Color(0xFF94A3B8), fontSize = 13.sp) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = OnboardingDeepText,
                    unfocusedTextColor = OnboardingDeepText,
                    focusedBorderColor = OnboardingPrimaryBlue,
                    unfocusedBorderColor = OnboardingBorderColor,
                    focusedContainerColor = OnboardingCardBg,
                    unfocusedContainerColor = OnboardingCardBg
                ),
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(
                onClick = onAddCustomSubject,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = OnboardingSelectedCardBg,
                    contentColor = OnboardingPrimaryBlue
                ),
                modifier = Modifier
                    .height(52.dp)
                    .testTag("add_custom_subject_btn")
            ) {
                Text("إضافة", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun StepStressAndConcern(
    stressLevel: Int,
    onStressChange: (Int) -> Unit,
    selectedConcern: String,
    onSelectConcern: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        StepHeader(
            title = "ما مدى توترك بشأن الامتحان؟",
            subtitle = "سنصمم لك تدريبات ترفع ثقتك وتكسر رهبة اللجنة"
        )
        Spacer(modifier = Modifier.height(14.dp))
        AstraStressEmojiCanvas(stressLevel = stressLevel)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = AstraOnboardingCatalog.stressLabel(stressLevel),
            color = OnboardingDeepText,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
        Slider(
            value = stressLevel.toFloat(),
            onValueChange = { onStressChange(it.toInt()) },
            valueRange = 0f..100f,
            colors = SliderDefaults.colors(
                thumbColor = OnboardingPrimaryBlue,
                activeTrackColor = OnboardingPrimaryBlue,
                inactiveTrackColor = Color(0xFFCBD5E1)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("exam_stress_slider")
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("هادئ نوعاً ما", color = OnboardingSubText, fontSize = 11.sp)
            Text("أنا في حالة ذعر", color = OnboardingSubText, fontSize = 11.sp)
        }

        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = "ما أكثر ما يقلقك في هذا الامتحان؟",
            color = OnboardingPrimaryBlue,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AstraOnboardingCatalog.examConcerns.forEach { concern ->
                val selected = selectedConcern == concern
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) OnboardingSelectedCardBg else OnboardingCardBg,
                    border = BorderStroke(1.2.dp, if (selected) OnboardingPrimaryBlue else OnboardingBorderColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { onSelectConcern(concern) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(concern, color = OnboardingDeepText, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        if (selected) Icon(Icons.Default.Check, contentDescription = null, tint = OnboardingPrimaryBlue, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun StepDailyCommitment(
    dailyMinutes: Int,
    onMinutesChange: (Int) -> Unit,
    isCommitted: Boolean,
    onCommit: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        StepHeader(
            title = "كم دقيقة تلتزم بها يومياً؟",
            subtitle = "الاستمرارية اليومية أهم من الساعات الطويلة المتقطعة"
        )
        Spacer(modifier = Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AstraOnboardingCatalog.dailyMinuteOptions.forEach { mins ->
                val isSelected = dailyMinutes == mins
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (isSelected) OnboardingPrimaryBlue else OnboardingCardBg,
                    border = BorderStroke(1.5.dp, if (isSelected) OnboardingPrimaryBlue else OnboardingBorderColor),
                    modifier = Modifier
                        .weight(1f)
                        .height(78.dp)
                        .clickable { onMinutesChange(mins) }
                        .testTag("minutes_$mins")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            "$mins",
                            color = if (isSelected) Color.White else OnboardingDeepText,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            "دقيقة/يوم",
                            color = if (isSelected) Color.White.copy(alpha = 0.9f) else OnboardingSubText,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(34.dp))

        AstraSwipeToCommitControl(
            dailyMinutes = dailyMinutes,
            isCommitted = isCommitted,
            onCommitted = onCommit
        )
    }
}

@Composable
private fun StepStudyTimeAndTutor(
    selectedSlot: AstraTimeSlotOption,
    onSelectSlot: (AstraTimeSlotOption) -> Unit,
    selectedTutor: AstraTutorPersona,
    isSpeaking: Boolean,
    onSelectTutor: (AstraTutorPersona) -> Unit,
    onSpeakSample: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        StepHeader(
            title = "اختر أسلوب معلّمك ووقتك",
            subtitle = "يمكنك تغيير صوت معلّمك لاحقاً من الإعدادات"
        )
        Spacer(modifier = Modifier.height(8.dp))

        AstraTutorSpaceCharacter(
            persona = selectedTutor,
            isSpeaking = isSpeaking,
            onSpeakSample = onSpeakSample
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Horizontal 3-tutor selector pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFFF1F5F9))
                .padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AstraTutorPersona.entries.forEach { persona ->
                val isSelected = selectedTutor == persona
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (isSelected) persona.accentColor else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clickable { onSelectTutor(persona) }
                        .testTag("tutor_${persona.id}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = persona.nameAr,
                            color = if (isSelected) Color.White else OnboardingDeepText,
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text("اضغط على أي اسم لتسمع صوته مباشرة", color = OnboardingSubText, fontSize = 11.sp)

        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = "متى تذاكر عادةً؟",
            color = OnboardingDeepText,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth()
        )
        AstraSunArcTimePicker(selectedSlot = selectedSlot)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AstraOnboardingCatalog.studyTimeSlots.forEach { slot ->
                val selected = selectedSlot.id == slot.id
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) OnboardingPrimaryBlue else OnboardingCardBg,
                    border = BorderStroke(1.dp, if (selected) OnboardingPrimaryBlue else OnboardingBorderColor),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 64.dp)
                        .clickable { onSelectSlot(slot) }
                ) {
                    Column(
                        modifier = Modifier.padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(slot.emoji, fontSize = 16.sp)
                        Text(
                            slot.titleAr,
                            color = if (selected) Color.White else OnboardingDeepText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 1
                        )
                        Text(
                            slot.rangeAr,
                            color = if (selected) Color.White.copy(alpha = 0.9f) else OnboardingSubText,
                            fontSize = 9.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StepThemeSelection(
    selectedTheme: AstraThemeMode,
    onSelectTheme: (AstraThemeMode) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        StepHeader(
            title = "اختر مظهر التطبيق المفضل",
            subtitle = "يمكنك تبديل المظهر في أي وقت من الإعدادات"
        )
        Spacer(modifier = Modifier.height(22.dp))
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            AstraThemeMode.entries.forEach { mode ->
                AstraOptionCard(
                    title = mode.titleAr,
                    subtitle = mode.subtitleAr,
                    emoji = mode.emoji,
                    selected = selectedTheme == mode,
                    onClick = { onSelectTheme(mode) },
                    testTag = "theme_${mode.id}"
                )
            }
        }
    }
}

@Composable
private fun StepBuildingStudyPlan(
    country: AstraCountryOption,
    displayName: String,
    gradeYear: String,
    track: String,
    focusSubject: String,
    dailyMinutes: Int,
    preferredSlot: String,
    tutor: AstraTutorPersona,
    onFinishedBuilding: () -> Unit
) {
    var progressTarget by remember { mutableFloatStateOf(0.15f) }
    var statusText by remember { mutableStateOf("نجهّز خطتك الدراسية في مُتعلِّم...") }
    val animatedProgress by animateFloatAsState(
        targetValue = progressTarget,
        animationSpec = tween(700),
        label = "plan_progress"
    )

    LaunchedEffect(Unit) {
        delay(500L)
        progressTarget = 0.48f
        statusText = "نطابق الكتب والألعاب مع $gradeYear..."
        delay(750L)
        progressTarget = 0.82f
        statusText = "نربط المعلم ${tutor.nameAr} واختبارات $focusSubject..."
        delay(750L)
        progressTarget = 1f
        statusText = "خطتك جاهزة في مُتعلِّم يا $displayName! 🚀"
        delay(550L)
        onFinishedBuilding()
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        AstraCircularFlagBadge(countryId = country.id, flagEmoji = country.flagEmoji)
        Spacer(modifier = Modifier.height(18.dp))
        Surface(
            shape = RoundedCornerShape(50),
            color = OnboardingSelectedCardBg,
            border = BorderStroke(1.dp, OnboardingPrimaryBlue.copy(alpha = 0.45f))
        ) {
            Text(
                text = "خطتك في مُتعلِّم",
                color = OnboardingPrimaryBlue,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "خطة دراسية ذكية",
            color = OnboardingDeepText,
            fontSize = 32.sp,
            fontWeight = FontWeight.Black
        )
        Spacer(modifier = Modifier.height(26.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .height(8.dp)
                .clip(RoundedCornerShape(50))
                .background(Color(0xFFE2E8F0))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(animatedProgress)
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.horizontalGradient(listOf(OnboardingPrimaryBlue, Color(0xFF4F46E5)))
                    )
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = statusText,
            color = OnboardingSubText,
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(26.dp))
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = OnboardingCardBg,
            border = BorderStroke(1.dp, OnboardingBorderColor),
            modifier = Modifier.fillMaxWidth(0.92f)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("📌 $gradeYear • $track", color = OnboardingDeepText, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("🎯 التركيز: $focusSubject • $dailyMinutes دقيقة يومياً", color = OnboardingPrimaryBlue, fontSize = 12.sp)
                Text("🧑‍🚀 المعلم: ${tutor.nameAr} • $preferredSlot", color = OnboardingSubText, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun StepHeader(title: String, subtitle: String) {
    Text(
        text = title,
        color = OnboardingDeepText,
        fontSize = 25.sp,
        fontWeight = FontWeight.Black,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = subtitle,
        color = OnboardingSubText,
        fontSize = 13.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun AstraOptionCard(
    title: String,
    subtitle: String,
    emoji: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (selected) OnboardingSelectedCardBg else OnboardingCardBg,
        border = BorderStroke(
            width = if (selected) 1.8.dp else 1.dp,
            color = if (selected) OnboardingPrimaryBlue else OnboardingBorderColor
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = emoji, fontSize = 26.sp)
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, color = OnboardingDeepText, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                if (subtitle.isNotBlank()) {
                    Text(text = subtitle, color = OnboardingSubText, fontSize = 12.sp)
                }
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "محدد",
                    tint = OnboardingPrimaryBlue,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
