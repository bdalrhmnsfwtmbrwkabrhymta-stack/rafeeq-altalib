package com.example.ui.screens.exam

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.firebase.CloudExamAttempt
import com.example.ui.MainViewModel
import com.example.ui.screens.onboarding.AstraEducationStage
import com.example.ui.screens.onboarding.AstraOnboardingCatalog
import com.example.ui.screens.onboarding.AstraTutorPersona
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamSimulatorScreen(
    viewModel: MainViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val userSettings by viewModel.userSettings.collectAsStateWithLifecycle()
    val firebaseUser by viewModel.firebaseUser.collectAsStateWithLifecycle()

    val engine = remember { ExamSimulatorEngine() }
    val tutorPersona = remember(userSettings.tutorPersona) { AstraTutorPersona.fromId(userSettings.tutorPersona) }

    // Available subjects tailored to student's stage/track
    val availableSubjects = remember(userSettings.educationalStage, userSettings.highSchoolBranch, userSettings.studySubjectsCsv) {
        val stage = AstraEducationStage.entries.firstOrNull {
            it.id.equals(userSettings.educationalStage, true) || it.titleAr.contains(userSettings.educationalStage)
        } ?: AstraEducationStage.HIGH_SCHOOL
        val custom = userSettings.studySubjectsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
        (custom + AstraOnboardingCatalog.subjectsFor(stage, userSettings.highSchoolBranch)).distinct()
    }

    // State machine
    var phase by remember { mutableStateOf(ExamSimulatorPhase.SETUP) }
    var selectedSubject by remember(userSettings.focusSubject) {
        mutableStateOf(userSettings.focusSubject.ifBlank { availableSubjects.firstOrNull() ?: "الفيزياء" })
    }
    var selectedTarget by remember { mutableStateOf(ExamSimulatorDefaults.targetScores[2]) } // 90% default
    var teacherStyleInput by remember { mutableStateOf("") }
    var focusTopicsInput by remember { mutableStateOf("") }
    var questionCount by remember { mutableIntStateOf(6) }
    var attachedBitmaps by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Active exam & evaluation state
    var currentPaper by remember { mutableStateOf<GeneratedExamPaper?>(null) }
    var selectedAnswers by remember { mutableStateOf<Map<Int, Int>>(emptyMap()) }
    var remainingSeconds by remember { mutableIntStateOf(0) }
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var evaluation by remember { mutableStateOf<ExamEvaluationResult?>(null) }
    var extraTutorExplanations by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }
    var loadingExplanationForId by remember { mutableStateOf<Int?>(null) }

    // Cloud exam attempts history (keyed by signed-in uid)
    val pastAttempts = remember { mutableStateListOf<CloudExamAttempt>() }
    val activeUid = firebaseUser?.uid
    LaunchedEffect(activeUid) {
        pastAttempts.clear()
        if (!activeUid.isNullOrBlank()) {
            viewModel.firestoreRepo.observeExamAttempts(activeUid).collect { list ->
                pastAttempts.clear()
                pastAttempts.addAll(list)
            }
        }
    }

    // TTS Engine for Tutor Voice Read-Aloud
    var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(context) {
        var engineRef: TextToSpeech? = null
        try {
            engineRef = TextToSpeech(context.applicationContext) { status ->
                try {
                    if (status == TextToSpeech.SUCCESS) {
                        engineRef?.language = Locale("ar", "EG")
                    }
                } catch (_: Throwable) {}
            }
            ttsEngine = engineRef
        } catch (_: Throwable) {
            ttsEngine = null
        }
        onDispose {
            try {
                engineRef?.stop()
                engineRef?.shutdown()
            } catch (_: Throwable) {}
            ttsEngine = null
        }
    }

    fun speakExplanation(text: String) {
        val tts = ttsEngine ?: return
        try {
            tts.setPitch(tutorPersona.ttsPitch)
            tts.setSpeechRate(tutorPersona.ttsRate)
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "exam_explain_${System.currentTimeMillis()}")
        } catch (_: Throwable) {}
    }

    // Zero-permission Photo Picker & Camera preview
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) { decodeScaledBitmap(context, uri) }
                if (bmp != null) {
                    attachedBitmaps = (attachedBitmaps + bmp).take(3)
                }
            }
        }
    }

    val cameraPreviewLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bmp: Bitmap? ->
        if (bmp != null) {
            attachedBitmaps = (attachedBitmaps + bmp).take(3)
        }
    }

    fun submitCurrentExam() {
        val paper = currentPaper ?: return
        var correct = 0
        val weak = mutableListOf<String>()
        paper.questions.forEach { q ->
            val picked = selectedAnswers[q.id]
            if (picked == q.correctOptionIndex) {
                correct++
            } else {
                weak.add(q.topicTag)
            }
        }
        val total = paper.questions.size.coerceAtLeast(1)
        val scorePct = ((correct * 100f) / total.toFloat()).toInt().coerceIn(0, 100)
        val uniqueWeak = weak.distinct().take(10)
        val result = ExamEvaluationResult(
            paper = paper,
            selectedAnswers = selectedAnswers,
            correctCount = correct,
            totalCount = total,
            scorePercent = scorePct,
            passedTarget = scorePct >= paper.targetScorePercent,
            weakTopics = uniqueWeak,
            elapsedSeconds = elapsedSeconds
        )
        evaluation = result
        phase = ExamSimulatorPhase.RESULTS

        // Persist exam attempt to Cloud Firestore if signed in
        val uid = firebaseUser?.uid
        if (!uid.isNullOrBlank()) {
            scope.launch {
                viewModel.firestoreRepo.saveExamAttempt(
                    CloudExamAttempt(
                        userId = uid,
                        subject = paper.subject,
                        gradeYear = paper.gradeYear,
                        targetScorePercent = paper.targetScorePercent,
                        achievedScorePercent = scorePct,
                        totalQuestions = total,
                        correctAnswers = correct,
                        teacherStyleNote = teacherStyleInput.take(350).ifBlank { paper.teacherStyleSummary.take(350) },
                        aiFeedbackSummary = if (result.passedTarget) {
                            "أداء رائع! حققت هدفك ${paper.targetScorePercent}% بنجاح."
                        } else {
                            "قريب جداً من الهدف! ركز على: ${uniqueWeak.joinToString("، ")}"
                        },
                        weakTopics = uniqueWeak
                    )
                )
            }
        }
    }

    fun launchExamGeneration(overrideTopics: String = focusTopicsInput) {
        errorMessage = null
        phase = ExamSimulatorPhase.GENERATING
        scope.launch {
            val res = engine.generateExam(
                subject = selectedSubject,
                gradeYear = userSettings.studentGradeYear,
                educationalStage = userSettings.educationalStage,
                track = userSettings.highSchoolBranch,
                country = userSettings.countryLocation,
                targetScorePercent = selectedTarget.percent,
                teacherStyleNotes = teacherStyleInput,
                focusTopics = overrideTopics,
                questionCount = questionCount,
                tutorPersona = tutorPersona,
                attachedImages = attachedBitmaps
            )
            res.fold(
                onSuccess = { paper ->
                    currentPaper = paper
                    selectedAnswers = emptyMap()
                    extraTutorExplanations = emptyMap()
                    remainingSeconds = paper.durationMinutes * 60
                    elapsedSeconds = 0
                    phase = ExamSimulatorPhase.TAKING
                },
                onFailure = { err ->
                    errorMessage = err.localizedMessage ?: "تعذر إنشاء الامتحان الآن. تأكد من الاتصال بالإنترنت وحاول مرة أخرى."
                    phase = ExamSimulatorPhase.SETUP
                }
            )
        }
    }

    // Live countdown during exam
    LaunchedEffect(phase, currentPaper) {
        if (phase == ExamSimulatorPhase.TAKING) {
            while (phase == ExamSimulatorPhase.TAKING && remainingSeconds > 0) {
                delay(1000L)
                remainingSeconds--
                elapsedSeconds++
            }
            if (phase == ExamSimulatorPhase.TAKING && remainingSeconds <= 0) {
                submitCurrentExam()
            }
        }
    }

    BackHandler {
        when (phase) {
            ExamSimulatorPhase.SETUP -> onNavigateBack()
            ExamSimulatorPhase.GENERATING -> phase = ExamSimulatorPhase.SETUP
            ExamSimulatorPhase.TAKING -> phase = ExamSimulatorPhase.SETUP
            ExamSimulatorPhase.RESULTS -> phase = ExamSimulatorPhase.SETUP
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "في صيغة الامتحان 🎯",
                            fontWeight = FontWeight.Black,
                            fontSize = 18.sp
                        )
                        Text(
                            text = "${userSettings.studentGradeYear} • المعلم ${tutorPersona.nameAr}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (phase == ExamSimulatorPhase.SETUP) onNavigateBack() else phase = ExamSimulatorPhase.SETUP
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("exam_sim_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                },
                actions = {
                    if (phase == ExamSimulatorPhase.TAKING) {
                        val mins = remainingSeconds / 60
                        val secs = remainingSeconds % 60
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (remainingSeconds < 60) Color(0xFFEF4444) else MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.padding(end = 12.dp)
                        ) {
                            Text(
                                text = String.format(Locale.US, "⏱ %02d:%02d", mins, secs),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = if (remainingSeconds < 60) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            when (phase) {
                ExamSimulatorPhase.SETUP -> ExamSetupView(
                    subjects = availableSubjects,
                    selectedSubject = selectedSubject,
                    onSelectSubject = { selectedSubject = it },
                    selectedTarget = selectedTarget,
                    onSelectTarget = { selectedTarget = it },
                    teacherStyleInput = teacherStyleInput,
                    onTeacherStyleChange = { teacherStyleInput = it },
                    focusTopicsInput = focusTopicsInput,
                    onFocusTopicsChange = { focusTopicsInput = it },
                    questionCount = questionCount,
                    onQuestionCountChange = { questionCount = it },
                    attachedBitmaps = attachedBitmaps,
                    onRemoveBitmap = { idx -> attachedBitmaps = attachedBitmaps.filterIndexed { i, _ -> i != idx } },
                    onPickGallery = {
                        photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onTakePhoto = { cameraPreviewLauncher.launch(null) },
                    errorMessage = errorMessage,
                    pastAttempts = pastAttempts,
                    onStartExam = { launchExamGeneration() }
                )

                ExamSimulatorPhase.GENERATING -> ExamGeneratingView(
                    subject = selectedSubject,
                    targetPercent = selectedTarget.percent,
                    tutorName = tutorPersona.nameAr
                )

                ExamSimulatorPhase.TAKING -> currentPaper?.let { paper ->
                    ExamTakingView(
                        paper = paper,
                        selectedAnswers = selectedAnswers,
                        onSelectAnswer = { qId, optIdx ->
                            selectedAnswers = selectedAnswers + (qId to optIdx)
                        },
                        onSubmit = { submitCurrentExam() }
                    )
                }

                ExamSimulatorPhase.RESULTS -> evaluation?.let { result ->
                    ExamResultsView(
                        result = result,
                        tutorPersona = tutorPersona,
                        extraExplanations = extraTutorExplanations,
                        loadingExplanationForId = loadingExplanationForId,
                        onAskDeepExplanation = { question ->
                            loadingExplanationForId = question.id
                            scope.launch {
                                val expRes = engine.explainMistakeWithTutor(
                                    question = question,
                                    studentChosenIndex = result.selectedAnswers[question.id],
                                    tutorPersona = tutorPersona,
                                    gradeYear = userSettings.studentGradeYear
                                )
                                loadingExplanationForId = null
                                expRes.onSuccess { text ->
                                    extraTutorExplanations = extraTutorExplanations + (question.id to text)
                                }.onFailure { err ->
                                    Toast.makeText(context, err.localizedMessage ?: "تعذر الشرح الآن", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onSpeakText = { speakExplanation(it) },
                        onRetestWeakTopics = {
                            val weakStr = result.weakTopics.joinToString("، ")
                            focusTopicsInput = weakStr
                            launchExamGeneration(overrideTopics = weakStr)
                        },
                        onNewExam = { phase = ExamSimulatorPhase.SETUP }
                    )
                }
            }
        }
    }
}

@Composable
private fun ExamSetupView(
    subjects: List<String>,
    selectedSubject: String,
    onSelectSubject: (String) -> Unit,
    selectedTarget: ExamTargetScoreOption,
    onSelectTarget: (ExamTargetScoreOption) -> Unit,
    teacherStyleInput: String,
    onTeacherStyleChange: (String) -> Unit,
    focusTopicsInput: String,
    onFocusTopicsChange: (String) -> Unit,
    questionCount: Int,
    onQuestionCountChange: (Int) -> Unit,
    attachedBitmaps: List<Bitmap>,
    onRemoveBitmap: (Int) -> Unit,
    onPickGallery: () -> Unit,
    onTakePhoto: () -> Unit,
    errorMessage: String?,
    pastAttempts: List<CloudExamAttempt>,
    onStartExam: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Error banner if any
        if (!errorMessage.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "⚠️ $errorMessage",
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }

        // 1. Target Score Selection ("انت عاوز تجيب 80% ولا 90% ولا متفوق؟")
        Text("1. ما الدرجة التي تستهدفها في الامتحان؟ 🏆", fontWeight = FontWeight.Black, fontSize = 15.sp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ExamSimulatorDefaults.targetScores.forEach { opt ->
                val isSelected = selectedTarget.percent == opt.percent
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.5.dp, if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 74.dp)
                        .clickable { onSelectTarget(opt) }
                        .testTag("target_score_${opt.percent}")
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(opt.emoji, fontSize = 18.sp)
                        Text(
                            text = opt.labelAr,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            textAlign = TextAlign.Center,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
        Text(
            text = selectedTarget.difficultyHintAr,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Medium
        )

        // 2. Subject Picker
        Text("2. اختر المادة الدراسية 📚", fontWeight = FontWeight.Black, fontSize = 15.sp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            subjects.forEach { subj ->
                FilterChip(
                    selected = selectedSubject == subj,
                    onClick = { onSelectSubject(subj) },
                    label = { Text(subj, fontWeight = FontWeight.Bold) },
                    modifier = Modifier.heightIn(min = 44.dp)
                )
            }
        }

        // 3. Teacher Thinking Style Input ("طريقة تفكير الأستاذ")
        Text("3. كيف يفكر أستاذك في وضع الامتحان؟ 🧠", fontWeight = FontWeight.Black, fontSize = 15.sp)
        OutlinedTextField(
            value = teacherStyleInput,
            onValueChange = onTeacherStyleChange,
            placeholder = { Text("مثال: أستاذي يجيب مسائل بلفّة، يحب المقارنات والأسئلة غير المباشرة...") },
            minLines = 2,
            maxLines = 4,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("teacher_style_input")
        )
        // Quick teacher style chips
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ExamSimulatorDefaults.teacherStylePresets.forEach { preset ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onTeacherStyleChange(preset) }
                ) {
                    Text(
                        text = "💡 $preset",
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }
        }

        // 4. Optional Focus Lessons & Notebook Photos (Multimodal!)
        Text("4. الدروس المطلوبة أو صور من مذكرة الأستاذ 📸", fontWeight = FontWeight.Black, fontSize = 15.sp)
        OutlinedTextField(
            value = focusTopicsInput,
            onValueChange = onFocusTopicsChange,
            placeholder = { Text("اختياري: اكتب اسم الوحدة أو الفصل (مثال: الباب الأول الكهربية)") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onPickGallery,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("exam_pick_photo_btn")
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = "اختيار صورة", modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("صورة من المعرض", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = onTakePhoto,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("exam_camera_btn")
            ) {
                Icon(Icons.Default.CameraAlt, contentDescription = "تصوير دفتر", modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("صوّر دفترك", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (attachedBitmaps.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                attachedBitmaps.forEachIndexed { idx, bmp ->
                    Box(modifier = Modifier.size(78.dp)) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "صورة مرفقة",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(12.dp))
                        )
                        IconButton(
                            onClick = { onRemoveBitmap(idx) },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.65f))
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "حذف الصورة", tint = Color.White, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }

        // 5. Question count slider
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("عدد الأسئلة: $questionCount أسئلة", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 6, 8, 10).forEach { count ->
                    FilterChip(
                        selected = questionCount == count,
                        onClick = { onQuestionCountChange(count) },
                        label = { Text("$count") }
                    )
                }
            }
        }

        // Start CTA
        Button(
            onClick = onStartExam,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .testTag("start_ai_exam_btn")
        ) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("اصنع الامتحان الآن بالذكاء الاصطناعي 🚀", fontWeight = FontWeight.Black, fontSize = 15.sp)
        }

        // Cloud Firestore Past Attempts History
        if (pastAttempts.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text("سجل امتحاناتك السحابي (Firebase) ☁️", fontWeight = FontWeight.Black, fontSize = 15.sp)
            pastAttempts.take(5).forEach { attempt ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${attempt.subject} • هدف ${attempt.targetScorePercent}%", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(
                                text = attempt.aiFeedbackSummary ?: "${attempt.correctAnswers}/${attempt.totalQuestions} إجابة صحيحة",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (attempt.achievedScorePercent >= attempt.targetScorePercent) Color(0xFF10B981) else Color(0xFFF59E0B)
                        ) {
                            Text(
                                text = "${attempt.achievedScorePercent}%",
                                color = Color.White,
                                fontWeight = FontWeight.Black,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(30.dp))
    }
}

@Composable
private fun ExamGeneratingView(
    subject: String,
    targetPercent: Int,
    tutorName: String
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(modifier = Modifier.size(64.dp), strokeWidth = 5.dp)
        Spacer(modifier = Modifier.height(22.dp))
        Text(
            text = "المعلم $tutorName يضع امتحان $subject الآن... ✍️",
            fontWeight = FontWeight.Black,
            fontSize = 19.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "نحاكي أسلوب أستاذك ونضبط مستوى الأسئلة لتصل لهدفك ($targetPercent%) بدقة عالية.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun ExamTakingView(
    paper: GeneratedExamPaper,
    selectedAnswers: Map<Int, Int>,
    onSelectAnswer: (Int, Int) -> Unit,
    onSubmit: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        LinearProgressIndicator(
            progress = { (selectedAnswers.size.toFloat() / paper.questions.size.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth()
        )
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(paper.examTitle, fontWeight = FontWeight.Black, fontSize = 16.sp)
                        Text("أسلوب الامتحان: ${paper.teacherStyleSummary}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            itemsIndexed(paper.questions) { index, q ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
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
                            Text("سؤال ${index + 1} من ${paper.questions.size}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp)
                            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                                Text(q.topicTag, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                            }
                        }
                        Text(q.questionText, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 23.sp)
                        q.options.forEachIndexed { optIdx, optText ->
                            val isChosen = selectedAnswers[q.id] == optIdx
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isChosen) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(1.4.dp, if (isChosen) MaterialTheme.colorScheme.primary else Color.Transparent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { onSelectAnswer(q.id, optIdx) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(selected = isChosen, onClick = { onSelectAnswer(q.id, optIdx) })
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(optText, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = onSubmit,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("submit_exam_btn")
                ) {
                    Text(
                        text = "تسليم ورقة الامتحان والتصحيح الفوري (${selectedAnswers.size}/${paper.questions.size}) ✅",
                        fontWeight = FontWeight.Black
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun ExamResultsView(
    result: ExamEvaluationResult,
    tutorPersona: AstraTutorPersona,
    extraExplanations: Map<Int, String>,
    loadingExplanationForId: Int?,
    onAskDeepExplanation: (GeneratedExamQuestion) -> Unit,
    onSpeakText: (String) -> Unit,
    onRetestWeakTopics: () -> Unit,
    onNewExam: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color.Transparent,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                if (result.passedTarget) listOf(Color(0xFF065F46), Color(0xFF10B981))
                                else listOf(Color(0xFF312E81), Color(0xFF6366F1))
                            )
                        )
                        .padding(20.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = if (result.passedTarget) "مبارك! حققت هدفك يا بطل 🏆" else "تدريب قوي جداً! قريب من القمة 💪",
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 19.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "${result.scorePercent}%",
                            color = Color(0xFFFDE047),
                            fontWeight = FontWeight.Black,
                            fontSize = 48.sp
                        )
                        Text(
                            text = "أجبت ${result.correctCount} من ${result.totalCount} صح • الهدف: ${result.paper.targetScorePercent}%",
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }

        if (result.weakTopics.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("نقاط تحتاج مراجعة سريعة 📌", fontWeight = FontWeight.Black, fontSize = 14.sp)
                        Text(result.weakTopics.joinToString(" • "), fontSize = 13.sp)
                        Button(
                            onClick = onRetestWeakTopics,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("retest_weak_topics_btn")
                        ) {
                            Text("أعد الامتحان على نقاط الضعف فقط 🎯", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        itemsIndexed(result.paper.questions) { idx, q ->
            val picked = result.selectedAnswers[q.id]
            val isCorrect = picked == q.correctOptionIndex
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, if (isCorrect) Color(0xFF10B981) else Color(0xFFEF4444)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${if (isCorrect) "✅" else "❌"} س${idx + 1}: ${q.questionText}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    if (!isCorrect) {
                        Text(
                            text = "إجابتك: ${picked?.let { q.options.getOrNull(it) } ?: "لم تُجب"}",
                            color = Color(0xFFEF4444),
                            fontSize = 12.sp
                        )
                    }
                    Text(
                        text = "الإجابة الصحيحة: ${q.options.getOrNull(q.correctOptionIndex).orEmpty()}",
                        color = Color(0xFF10B981),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Text("🎯 فكرة الأستاذ: ${q.teacherTrickNote}", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                    Text("🧑‍🚀 شرح ${tutorPersona.nameAr}: ${q.stepByStepExplanation}", fontSize = 12.sp, lineHeight = 18.sp)

                    val deepText = extraExplanations[q.id]
                    if (!deepText.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(deepText, fontSize = 12.sp, lineHeight = 19.sp, modifier = Modifier.padding(10.dp))
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onSpeakText(deepText ?: q.stepByStepExplanation) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(42.dp)
                        ) {
                            Icon(Icons.Default.VolumeUp, contentDescription = "استماع", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("اسمع الشرح", fontSize = 11.sp)
                        }
                        if (!isCorrect && deepText == null) {
                            FilledTonalButton(
                                onClick = { onAskDeepExplanation(q) },
                                enabled = loadingExplanationForId != q.id,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.height(42.dp)
                            ) {
                                if (loadingExplanationForId == q.id) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Text("شرح أعمق من ${tutorPersona.nameAr} ✨", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onNewExam,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("create_another_exam_btn")
            ) {
                Text("إنشاء امتحان جديد 🔄", fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

private fun decodeScaledBitmap(context: android.content.Context, uri: Uri): Bitmap? {
    return try {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        val maxDim = maxOf(opts.outWidth, opts.outHeight).coerceAtLeast(1)
        var sample = 1
        while (maxDim / sample > 1024) sample *= 2
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
    } catch (_: Exception) {
        null
    }
}
