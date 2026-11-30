package com.example.booktrainer

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.shantaty.ShantatyRepository
import com.example.ui.theme.DisplayArabicFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val TrainerGreen = Color(0xFF16A34A)
private val TrainerDarkGreen = Color(0xFF15803D)
private val TrainerMintBg = Color(0xFFE8F7EE)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookTrainerScreen(
    initialBookId: String? = null,
    onNavigateBack: () -> Unit = {},
    onNavigateToShantaty: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        OfflineCurriculumBooksRepository.ensureLoaded(context)
        ShantatyRepository.ensureLoaded(context)
    }

    val trainedBooks by OfflineCurriculumBooksRepository.trainedBooks.collectAsState()
    val allOfflineCatalog = remember { OfflineCurriculumBooksRepository.getAllBuiltInOfflineBooks() }

    var bookNameInput by remember { mutableStateOf("") }
    var selectedSourceUri by remember { mutableStateOf<Uri?>(null) }
    var selectedSourceTemplate by remember { mutableStateOf<TrainedBookRecord?>(null) }
    var selectedSourceBadge by remember { mutableStateOf<String?>(null) }

    var showSourcePickerSheet by remember { mutableStateOf(false) }
    var showOfflineLibraryPickerDialog by remember { mutableStateOf(false) }
    var showHowToUseDialog by remember { mutableStateOf(false) }

    // Battery charging animation state ("بطارية بتتشحن وهو بيقرأ")
    var isTrainingInProgress by remember { mutableStateOf(false) }
    var trainingProgressPercent by remember { mutableIntStateOf(0) }
    var trainingStageText by remember { mutableStateOf("جارٍ فتح صفحات الكتاب...") }

    // Active book details / full page
    var inspectedBookId by remember(initialBookId) { mutableStateOf(initialBookId) }
    val inspectedBook = remember(trainedBooks, allOfflineCatalog, inspectedBookId) {
        trainedBooks.firstOrNull { it.id == inspectedBookId }
            ?: allOfflineCatalog.firstOrNull { it.id == inspectedBookId }
    }

    // "تذاكر أي دروس؟" Bottom sheet state
    var bookForLessonSelection by remember { mutableStateOf<TrainedBookRecord?>(null) }

    // Active study workspace for selected lessons
    var activeStudySession by remember {
        mutableStateOf<Pair<TrainedBookRecord, List<TrainedBookLesson>>?>(null)
    }

    // Offline full PDF reader state
    var offlinePdfBookToRead by remember { mutableStateOf<Pair<TrainedBookRecord, Int>?>(null) }

    var pendingCameraPageFile by remember { mutableStateOf<File?>(null) }

    // 1. File Picker (PDF or Word)
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedSourceUri = uri
            selectedSourceTemplate = null
            selectedSourceBadge = "تم اختيار ملف من جهازك 📄"
            if (bookNameInput.isBlank()) {
                bookNameInput = "كتابي المدرسي"
            }
        }
    }

    // 2. Gallery Multi-Photo Picker
    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            selectedSourceUri = uris.first()
            selectedSourceTemplate = null
            selectedSourceBadge = "تم اختيار ${uris.size} صور صفحات من الاستوديو 🖼️"
            if (bookNameInput.isBlank()) {
                bookNameInput = "كتاب مصور (${uris.size} صفحات)"
            }
        }
    }

    // 3. Camera Page Capture
    val cameraCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val file = pendingCameraPageFile
        if (success && file != null && file.exists()) {
            selectedSourceUri = Uri.fromFile(file)
            selectedSourceTemplate = null
            selectedSourceBadge = "تم تصوير صفحة الكتاب بالكاميرا 📸"
            if (bookNameInput.isBlank()) {
                bookNameInput = "كتاب مصور بالكاميرا"
            }
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val f = File(context.cacheDir, "book_page_${System.currentTimeMillis()}.jpg")
            pendingCameraPageFile = f
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
            cameraCaptureLauncher.launch(uri)
        } else {
            Toast.makeText(context, "يلزم إذن الكاميرا لتصوير صفحات الكتاب", Toast.LENGTH_SHORT).show()
        }
    }

    fun startBookTraining() {
        if (isTrainingInProgress) return
        val template = selectedSourceTemplate
            ?: allOfflineCatalog.firstOrNull {
                bookNameInput.isNotBlank() &&
                        (it.title.contains(bookNameInput, ignoreCase = true) ||
                                bookNameInput.contains(it.subjectName, ignoreCase = true))
            }
        val titleToTrain = bookNameInput.trim().ifBlank {
            template?.title ?: "كتاب العلوم — تانية إعدادي"
        }

        scope.launch {
            isTrainingInProgress = true
            trainingProgressPercent = 8
            trainingStageText = "جارٍ قراءة صفحات «$titleToTrain»..."
            delay(320L)
            trainingProgressPercent = 32
            trainingStageText = "جارٍ تحليل الفهرس واستخراج عناوين الدروس..."
            delay(350L)
            trainingProgressPercent = 64
            trainingStageText = "جارٍ تقسيم الدروس وربط أرقام الصفحات..."
            delay(350L)
            trainingProgressPercent = 88
            trainingStageText = "جارٍ تجهيز الملخصات والاختبارات الأوفلاين..."
            val trained = OfflineCurriculumBooksRepository.trainAndRegisterBook(
                context = context,
                customBookTitle = titleToTrain,
                sourceUri = selectedSourceUri,
                templateBook = template
            )
            trainingProgressPercent = 100
            trainingStageText = "تم تدريب الكتاب بالكامل! ⚡"
            delay(300L)
            isTrainingInProgress = false
            bookNameInput = ""
            selectedSourceUri = null
            selectedSourceTemplate = null
            selectedSourceBadge = null
            inspectedBookId = trained.id
        }
    }

    BackHandler(
        enabled = activeStudySession != null || inspectedBook != null || offlinePdfBookToRead != null
    ) {
        when {
            offlinePdfBookToRead != null -> offlinePdfBookToRead = null
            activeStudySession != null -> activeStudySession = null
            inspectedBook != null -> inspectedBookId = null
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        if (activeStudySession != null) {
            val (book, selectedLessons) = activeStudySession!!
            TrainedBookLessonsStudyWorkspace(
                book = book,
                selectedLessons = selectedLessons,
                onBack = { activeStudySession = null },
                onOpenBookPdfAtPage = { startPage ->
                    offlinePdfBookToRead = book to startPage
                },
                onNavigateToShantaty = onNavigateToShantaty
            )
        } else if (inspectedBook != null) {
            TrainedBookFullDetailView(
                book = inspectedBook,
                onBack = { inspectedBookId = null },
                onStartStudyingClick = {
                    bookForLessonSelection = inspectedBook
                },
                onLessonClick = { lesson ->
                    activeStudySession = inspectedBook to listOf(lesson)
                },
                onReadFullBookOfflinePdf = { startPage ->
                    offlinePdfBookToRead = inspectedBook to startPage
                },
                onRetrainBook = {
                    selectedSourceTemplate = inspectedBook
                    bookNameInput = inspectedBook.title
                    inspectedBookId = null
                    startBookTraining()
                },
                onForgetBook = {
                    OfflineCurriculumBooksRepository.forgetTrainedBook(context, inspectedBook.id)
                    inspectedBookId = null
                    Toast.makeText(context, "تم مسح الكتاب من قائمة كتبك المدربة", Toast.LENGTH_SHORT).show()
                }
            )
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 2.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = onNavigateBack) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "رجوع"
                                    )
                                }
                                Surface(
                                    onClick = { showHowToUseDialog = true },
                                    shape = RoundedCornerShape(12.dp),
                                    color = TrainerGreen.copy(alpha = 0.12f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PlayCircle,
                                            contentDescription = null,
                                            tint = TrainerGreen,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "فيديو الشرح",
                                            fontFamily = DisplayArabicFontFamily,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TrainerDarkGreen
                                        )
                                    }
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "درب على كتابك",
                                    fontFamily = DisplayArabicFontFamily,
                                    fontSize = 23.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                CheckedBookStickerIcon(size = 34.dp)
                            }
                        }
                    }
                }
            ) { innerPadding ->
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // 1. Hero Explanation Card (Exact copy from Video 2)
                    item {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = TrainerMintBg,
                            border = BorderStroke(1.5.dp, TrainerGreen.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                CheckedBookStickerIcon(size = 46.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "ارفع الكتاب مرة واحدة — والتطبيق يعرفه",
                                        fontFamily = DisplayArabicFontFamily,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF0F172A)
                                    )
                                    Text(
                                        text = "يتدرب عليه في الخلفية: يقراه ويقسمه دروس. بعدها تختار أي درس وتشغل عليه أي أداة على طول من غير رفع تاني",
                                        fontFamily = DisplayArabicFontFamily,
                                        fontSize = 14.sp,
                                        color = Color(0xFF166534),
                                        lineHeight = 21.sp
                                    )
                                }
                            }
                        }
                    }

                    // 2. Upload / Choose Book Source Card + Name Input + "⚡ درّب عليه"
                    item {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shadowElevation = 2.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                // Dashed Upload Box
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(126.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(TrainerMintBg.copy(alpha = 0.55f))
                                        .clickable { showSourcePickerSheet = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        drawRoundRect(
                                            color = TrainerGreen.copy(alpha = 0.55f),
                                            style = Stroke(
                                                width = 4f,
                                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 14f), 0f)
                                            ),
                                            cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx())
                                        )
                                    }
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(42.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(TrainerGreen.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Add,
                                                contentDescription = null,
                                                tint = TrainerDarkGreen,
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                        Text(
                                            text = selectedSourceBadge ?: "ارفع الكتاب PDF أو صور",
                                            fontFamily = DisplayArabicFontFamily,
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFF0F172A)
                                        )
                                        Text(
                                            text = "أو اختر من مكتبتك (مدمجة 100% بدون إنترنت)",
                                            fontFamily = DisplayArabicFontFamily,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = TrainerDarkGreen
                                        )
                                    }
                                }

                                // Book Name Field: "سمّيه إيه؟ (تقدر تغيره بعدين)"
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "سمّيه إيه؟ (تقدر تغيره بعدين)",
                                        fontFamily = DisplayArabicFontFamily,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    OutlinedTextField(
                                        value = bookNameInput,
                                        onValueChange = { bookNameInput = it },
                                        placeholder = {
                                            Text(
                                                text = "مثلاً: كتاب العلوم — تانية إعدادي",
                                                fontFamily = DisplayArabicFontFamily,
                                                fontSize = 15.sp
                                            )
                                        },
                                        singleLine = true,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                // "⚡ درّب عليه" Button
                                Button(
                                    onClick = { startBookTraining() },
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = TrainerGreen),
                                    contentPadding = PaddingValues(vertical = 14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "⚡ درّب عليه",
                                        fontFamily = DisplayArabicFontFamily,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }

                    // 3. Battery Charging Animation Card when training is running
                    if (isTrainingInProgress) {
                        item {
                            BatteryChargingTrainingCard(
                                percent = trainingProgressPercent,
                                stageText = trainingStageText
                            )
                        }
                    }

                    // 4. "كتبك المدربة (N)" Section (Exact match to Video 2)
                    item {
                        Text(
                            text = "كتبك المدربة (${trainedBooks.size})",
                            fontFamily = DisplayArabicFontFamily,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    items(trainedBooks, key = { it.id }) { book ->
                        TrainedBookListCard(
                            book = book,
                            onClick = { inspectedBookId = book.id }
                        )
                    }

                    // 5. 100% Offline Built-In Curriculum Library Quick Section
                    item {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "مكتبة الكتب المدمجة (100% أوفلاين)",
                                    fontFamily = DisplayArabicFontFamily,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "جميع كتب المواد جاهزة ومحملة بالكامل داخل التطبيق بدون إنترنت",
                                    fontFamily = DisplayArabicFontFamily,
                                    fontSize = 13.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    items(
                        allOfflineCatalog.filterNot { cat -> trainedBooks.any { it.id == cat.id } },
                        key = { "catalog_${it.id}" }
                    ) { offlineBook ->
                        Surface(
                            onClick = {
                                selectedSourceTemplate = offlineBook
                                bookNameInput = offlineBook.title
                                selectedSourceBadge = "كتاب مدمج أوفلاين: ${offlineBook.title} ✅"
                                startBookTraining()
                            },
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CheckedBookStickerIcon(size = 42.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = offlineBook.title,
                                        fontFamily = DisplayArabicFontFamily,
                                        fontSize = 16.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${offlineBook.lessons.size} دروس · ${offlineBook.totalPages} صفحة · جاهز بدون إنترنت",
                                        fontFamily = DisplayArabicFontFamily,
                                        fontSize = 13.sp,
                                        color = TrainerDarkGreen,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = TrainerMintBg
                                ) {
                                    Text(
                                        text = "⚡ درّب الآن",
                                        fontFamily = DisplayArabicFontFamily,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = TrainerDarkGreen,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Sheet: "الكتاب من فين؟" (4 Options matching Video 2 frame-by-frame)
        if (showSourcePickerSheet) {
            ModalBottomSheet(
                onDismissRequest = { showSourcePickerSheet = false },
                shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "الكتاب من فين؟",
                        fontFamily = DisplayArabicFontFamily,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    // Option 1: ارفع ملف
                    BookSourceOptionCard(
                        icon = Icons.Default.Description,
                        iconTint = Color(0xFFEA580C),
                        title = "ارفع ملف",
                        subtitle = "PDF أو وورد — الكتاب كله مرة واحدة",
                        onClick = {
                            showSourcePickerSheet = false
                            filePickerLauncher.launch(
                                arrayOf(
                                    "application/pdf",
                                    "application/msword",
                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                                )
                            )
                        }
                    )

                    // Option 2: صور من الاستوديو
                    BookSourceOptionCard(
                        icon = Icons.Default.PhotoLibrary,
                        iconTint = Color(0xFF16A34A),
                        title = "صور من الاستوديو",
                        subtitle = "لو مصور صفحات الكتاب على موبايلك",
                        onClick = {
                            showSourcePickerSheet = false
                            galleryPickerLauncher.launch("image/*")
                        }
                    )

                    // Option 3: صور صفحاتك
                    BookSourceOptionCard(
                        icon = Icons.Default.PhotoCamera,
                        iconTint = Color(0xFF2563EB),
                        title = "صور صفحاتك",
                        subtitle = "وجه الكاميرا على الكتاب صفحة صفحة",
                        onClick = {
                            showSourcePickerSheet = false
                            val hasCam = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasCam) {
                                val f = File(context.cacheDir, "book_page_${System.currentTimeMillis()}.jpg")
                                pendingCameraPageFile = f
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                                cameraCaptureLauncher.launch(uri)
                            } else {
                                cameraPermLauncher.launch(Manifest.permission.CAMERA)
                            }
                        }
                    )

                    // Option 4: من مكتبتي (100% Offline Built-in Books + Uploaded Files)
                    BookSourceOptionCard(
                        icon = Icons.Default.MenuBook,
                        iconTint = Color(0xFF9333EA),
                        title = "من مكتبتي",
                        subtitle = "كتب المنهج المدمجة بدون إنترنت أو ملفات رفعتها قبل كده",
                        onClick = {
                            showSourcePickerSheet = false
                            showOfflineLibraryPickerDialog = true
                        }
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }

        // Offline Library Book Picker Dialog ("من مكتبتي")
        if (showOfflineLibraryPickerDialog) {
            AlertDialog(
                onDismissRequest = { showOfflineLibraryPickerDialog = false },
                title = {
                    Text(
                        text = "📚 اختر كتاباً من مكتبتك الأوفلاين",
                        fontFamily = DisplayArabicFontFamily,
                        fontWeight = FontWeight.ExtraBold
                    )
                },
                text = {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(allOfflineCatalog, key = { it.id }) { book ->
                            Surface(
                                onClick = {
                                    selectedSourceTemplate = book
                                    bookNameInput = book.title
                                    selectedSourceBadge = "تم اختيار: ${book.title} ✅"
                                    showOfflineLibraryPickerDialog = false
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = TrainerMintBg,
                                border = BorderStroke(1.dp, TrainerGreen.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CheckedBookStickerIcon(size = 36.dp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = book.title,
                                            fontFamily = DisplayArabicFontFamily,
                                            fontSize = 15.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFF0F172A)
                                        )
                                        Text(
                                            text = "${book.lessons.size} دروس · ${book.totalPages} صفحة · يعمل 100% أوفلاين",
                                            fontFamily = DisplayArabicFontFamily,
                                            fontSize = 12.5.sp,
                                            color = TrainerDarkGreen
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showOfflineLibraryPickerDialog = false }) {
                        Text("إغلاق", fontFamily = DisplayArabicFontFamily)
                    }
                }
            )
        }

        // Bottom Sheet: "تذاكر أي دروس؟" (Multi-Lesson Selector matching Video 2)
        bookForLessonSelection?.let { targetBook ->
            val selectedLessonIds = remember(targetBook.id) {
                mutableStateListOf(
                    targetBook.lessons.firstOrNull()?.id ?: "",
                    targetBook.lessons.getOrNull(1)?.id ?: ""
                ).apply { removeAll { it.isBlank() } }
            }

            ModalBottomSheet(
                onDismissRequest = { bookForLessonSelection = null },
                shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "تذاكر أي دروس؟",
                        fontFamily = DisplayArabicFontFamily,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "من ${targetBook.title} — اختار درس أو أكتر",
                        fontFamily = DisplayArabicFontFamily,
                        fontSize = 14.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(targetBook.lessons, key = { it.id }) { lesson ->
                            val isChecked = selectedLessonIds.contains(lesson.id)
                            Surface(
                                onClick = {
                                    if (isChecked) {
                                        selectedLessonIds.remove(lesson.id)
                                    } else {
                                        selectedLessonIds.add(lesson.id)
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = if (isChecked) TrainerMintBg else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                border = BorderStroke(
                                    width = if (isChecked) 1.5.dp else 1.dp,
                                    color = if (isChecked) TrainerGreen else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (isChecked) TrainerGreen else MaterialTheme.colorScheme.surface
                                        ) {
                                            Text(
                                                text = "${lesson.lessonNumber}",
                                                fontFamily = DisplayArabicFontFamily,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (isChecked) Color.White else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = lesson.title,
                                                fontFamily = DisplayArabicFontFamily,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (isChecked) Color(0xFF0F172A) else MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "ص ${lesson.startPage}",
                                                fontFamily = DisplayArabicFontFamily,
                                                fontSize = 12.5.sp,
                                                color = TrainerDarkGreen
                                            )
                                        }
                                    }

                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = {
                                            if (isChecked) selectedLessonIds.remove(lesson.id)
                                            else selectedLessonIds.add(lesson.id)
                                        },
                                        colors = CheckboxDefaults.colors(checkedColor = TrainerGreen)
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        onClick = {
                            val chosen = targetBook.lessons.filter { selectedLessonIds.contains(it.id) }
                                .ifEmpty { listOf(targetBook.lessons.first()) }
                            bookForLessonSelection = null
                            activeStudySession = targetBook to chosen
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = TrainerGreen),
                        contentPadding = PaddingValues(vertical = 14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "⚡ ذاكر منهم (${selectedLessonIds.size.coerceAtLeast(1)})",
                            fontFamily = DisplayArabicFontFamily,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                    }
                }
            }
        }

        // How to Use "درب على كتابك" Walkthrough Dialog (Exact steps from Video 2)
        if (showHowToUseDialog) {
            HowToUseBookTrainerDialog(onDismiss = { showHowToUseDialog = false })
        }

        // Built-in Offline Book PDF Reader Dialog
        offlinePdfBookToRead?.let { (book, startPage) ->
            OfflineBookPdfReaderDialog(
                book = book,
                initialPage = startPage,
                onDismiss = { offlinePdfBookToRead = null }
            )
        }
    }
}

@Composable
fun CheckedBookStickerIcon(size: androidx.compose.ui.unit.Dp = 36.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(11.dp))
            .background(TrainerMintBg)
            .border(1.5.dp, TrainerGreen, RoundedCornerShape(11.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.Check,
            contentDescription = null,
            tint = TrainerDarkGreen,
            modifier = Modifier.size(size * 0.62f)
        )
    }
}

@Composable
private fun BookSourceOptionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(iconTint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = DisplayArabicFontFamily,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    fontFamily = DisplayArabicFontFamily,
                    fontSize = 13.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun BatteryChargingTrainingCard(
    percent: Int,
    stageText: String
) {
    val animatedFill by animateFloatAsState(
        targetValue = (percent / 100f).coerceIn(0.05f, 1f),
        animationSpec = tween(durationMillis = 280),
        label = "battery_fill"
    )

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xFF0F172A),
        border = BorderStroke(2.dp, TrainerGreen),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.BatteryChargingFull,
                    contentDescription = null,
                    tint = Color(0xFF4ADE80),
                    modifier = Modifier.size(32.dp)
                )
                Text(
                    text = "جارٍ شحن وتدريب الكتاب... $percent%",
                    fontFamily = DisplayArabicFontFamily,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
            }

            // Visual Battery Body with Terminal Tip
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(2.dp, Color(0xFF4ADE80), RoundedCornerShape(10.dp))
                        .padding(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(animatedFill)
                            .clip(RoundedCornerShape(6.dp))
                            .background(TrainerGreen)
                    )
                }
                Spacer(modifier = Modifier.width(3.dp))
                Box(
                    modifier = Modifier
                        .width(6.dp)
                        .height(16.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(0xFF4ADE80))
                )
            }

            Text(
                text = stageText,
                fontFamily = DisplayArabicFontFamily,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF86EFAC)
            )
            Text(
                text = "🔔 تقدر تسيبه في الخلفية وهيبعتلك إشعار أول ما يخلص",
                fontFamily = DisplayArabicFontFamily,
                fontSize = 12.5.sp,
                color = Color(0xFFCBD5E1)
            )
        }
    }
}

@Composable
private fun TrainedBookListCard(
    book: TrainedBookRecord,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CheckedBookStickerIcon(size = 46.dp)
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = book.title,
                    fontFamily = DisplayArabicFontFamily,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "${book.lessons.size} دروس · ${book.totalPages} صفحة",
                    fontFamily = DisplayArabicFontFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "فتح تفاصيل الكتاب",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TrainedBookFullDetailView(
    book: TrainedBookRecord,
    onBack: () -> Unit,
    onStartStudyingClick: () -> Unit,
    onLessonClick: (TrainedBookLesson) -> Unit,
    onReadFullBookOfflinePdf: (Int) -> Unit,
    onRetrainBook: () -> Unit,
    onForgetBook: () -> Unit
) {
    val context = LocalContext.current
    var editableTitle by remember(book.id, book.title) { mutableStateOf(book.title) }
    var isEditingTitle by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "رجوع"
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "درب على كتابك",
                            fontFamily = DisplayArabicFontFamily,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        CheckedBookStickerIcon(size = 32.dp)
                    }
                    AssistChip(
                        onClick = { onReadFullBookOfflinePdf(1) },
                        label = {
                            Text(
                                "قراءة PDF",
                                fontFamily = DisplayArabicFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Top Trained Book Hero Card with Editable Name & Stats Chips (Exact match to Video 2)
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.5.dp, TrainerGreen.copy(alpha = 0.4f)),
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CheckedBookStickerIcon(size = 64.dp)

                        // Editable "الاسم" row
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "الاسم",
                                    fontFamily = DisplayArabicFontFamily,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (isEditingTitle) {
                                    OutlinedTextField(
                                        value = editableTitle,
                                        onValueChange = { editableTitle = it },
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 8.dp)
                                    )
                                    TextButton(
                                        onClick = {
                                            OfflineCurriculumBooksRepository.renameTrainedBook(
                                                context,
                                                book.id,
                                                editableTitle
                                            )
                                            isEditingTitle = false
                                            Toast.makeText(context, "تم تحديث اسم الكتاب ✅", Toast.LENGTH_SHORT).show()
                                        }
                                    ) {
                                        Text("حفظ", fontWeight = FontWeight.ExtraBold, color = TrainerGreen)
                                    }
                                } else {
                                    Text(
                                        text = book.title,
                                        fontFamily = DisplayArabicFontFamily,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 10.dp),
                                        textAlign = TextAlign.Center
                                    )
                                    IconButton(
                                        onClick = { isEditingTitle = true },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "تعديل الاسم",
                                            tint = TrainerDarkGreen,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // 3 Status Badges: "8 دروس" | "قريت 68 صفحة" | "منذ 3 أيام"
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatPillBadge(text = "${book.lessons.size} دروس", highlight = true)
                            StatPillBadge(text = "قريت ${book.totalPages} صفحة", highlight = false)
                            StatPillBadge(text = book.trainedAgoLabel, highlight = false)
                        }
                    }
                }
            }

            // 2. Section: "اللي فهمته من الكتاب" (Numbered Lessons with Page Numbers)
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "اللي فهمته من الكتاب",
                            fontFamily = DisplayArabicFontFamily,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        book.lessons.forEach { lesson ->
                            Surface(
                                onClick = { onLessonClick(lesson) },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = TrainerMintBg
                                        ) {
                                            Text(
                                                text = "${lesson.lessonNumber}",
                                                fontFamily = DisplayArabicFontFamily,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = TrainerDarkGreen,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = lesson.title,
                                            fontFamily = DisplayArabicFontFamily,
                                            fontSize = 16.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }

                                    Text(
                                        text = "ص ${lesson.startPage}",
                                        fontFamily = DisplayArabicFontFamily,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Action Buttons: "▶ ابدأ ذاكر منه", "↻ درّب تاني" / "+ كتاب تاني", and "🗑️ انساه"
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onStartStudyingClick,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = TrainerGreen),
                        contentPadding = PaddingValues(vertical = 15.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "▶ ابدأ ذاكر منه",
                            fontFamily = DisplayArabicFontFamily,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onRetrainBook,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "↻ درّب تاني",
                                fontFamily = DisplayArabicFontFamily,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        OutlinedButton(
                            onClick = onBack,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "+ كتاب تاني",
                                fontFamily = DisplayArabicFontFamily,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        OutlinedButton(
                            onClick = onForgetBook,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                            border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "🗑️ انساه",
                                fontFamily = DisplayArabicFontFamily,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatPillBadge(text: String, highlight: Boolean) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (highlight) TrainerMintBg else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    ) {
        Text(
            text = text,
            fontFamily = DisplayArabicFontFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            color = if (highlight) TrainerDarkGreen else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

/**
 * Interactive 100% Offline Study Workspace for the lessons selected in "تذاكر أي دروس؟".
 * Supports:
 * 1) 📖 قراءة الدروس أوفلاين (+ فتح الـ PDF الكامل للكتاب)
 * 2) 📝 ملزمة وملخص (+ حفظ بضغطة واحدة في "اللي عملته في التطبيق" داخل شنطتي)
 * 3) 🧠 اختبرني (Quiz)
 * 4) 🃏 بطاقات المراجعة (Flashcards)
 */
@Composable
private fun TrainedBookLessonsStudyWorkspace(
    book: TrainedBookRecord,
    selectedLessons: List<TrainedBookLesson>,
    onBack: () -> Unit,
    onOpenBookPdfAtPage: (Int) -> Unit,
    onNavigateToShantaty: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("📖 شرح الدرس", "📝 ملزمة وملخص", "🧠 اختبرني", "🃏 بطاقات")

    val allQuizQuestions = remember(selectedLessons) {
        selectedLessons.flatMap { it.quizQuestions }
    }
    val allFlashcards = remember(selectedLessons) {
        selectedLessons.flatMap { it.flashcards }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(top = 10.dp, bottom = 10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = book.title,
                                fontFamily = DisplayArabicFontFamily,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "مذاكرة ${selectedLessons.size} دروس مختارة • 100% أوفلاين",
                                fontFamily = DisplayArabicFontFamily,
                                fontSize = 12.5.sp,
                                color = TrainerDarkGreen,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        AssistChip(
                            onClick = {
                                val firstPage = selectedLessons.firstOrNull()?.startPage ?: 1
                                onOpenBookPdfAtPage(firstPage)
                            },
                            label = { Text("PDF الكتاب", fontFamily = DisplayArabicFontFamily, fontWeight = FontWeight.Bold) }
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        tabs.forEachIndexed { idx, label ->
                            val selected = activeTab == idx
                            Surface(
                                onClick = { activeTab = idx },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) TrainerGreen else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            ) {
                                Text(
                                    text = label,
                                    fontFamily = DisplayArabicFontFamily,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            when (activeTab) {
                0 -> {
                    // Tab 0: Full Offline Lesson Content
                    items(selectedLessons, key = { it.id }) { lesson ->
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "الدرس ${lesson.lessonNumber}: ${lesson.title}",
                                        fontFamily = DisplayArabicFontFamily,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = TrainerDarkGreen
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = TrainerMintBg
                                    ) {
                                        Text(
                                            text = "ص ${lesson.startPage} - ${lesson.endPage}",
                                            fontFamily = DisplayArabicFontFamily,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = TrainerDarkGreen,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                HorizontalDivider()
                                Text(
                                    text = lesson.fullOfflineText,
                                    fontFamily = DisplayArabicFontFamily,
                                    fontSize = 15.5.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    lineHeight = 25.sp
                                )
                            }
                        }
                    }
                }

                1 -> {
                    // Tab 1: Summary Handout + 1-Tap Save to Shantaty ("اللي عملته في التطبيق")
                    item {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = TrainerMintBg,
                            border = BorderStroke(1.5.dp, TrainerGreen),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "✨ ملزمة المراجعة المركزة (${selectedLessons.size} دروس)",
                                    fontFamily = DisplayArabicFontFamily,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF0F172A)
                                )
                                selectedLessons.forEach { lesson ->
                                    Text(
                                        text = "📌 الدرس ${lesson.lessonNumber}: ${lesson.title} (ص ${lesson.startPage})",
                                        fontFamily = DisplayArabicFontFamily,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = TrainerDarkGreen
                                    )
                                    lesson.summaryPoints.forEach { pt ->
                                        Text(
                                            text = "• $pt",
                                            fontFamily = DisplayArabicFontFamily,
                                            fontSize = 14.5.sp,
                                            color = Color(0xFF1E293B)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                }

                                Button(
                                    onClick = {
                                        scope.launch {
                                            val pages = selectedLessons.map { l ->
                                                "ملخص الدرس ${l.lessonNumber}: ${l.title}" to (l.summaryPoints + l.fullOfflineText.lines())
                                            }
                                            ShantatyRepository.saveAppGeneratedStudyPdf(
                                                context = context,
                                                title = "ملزمة ${book.title} (${selectedLessons.joinToString(" + ") { it.title }})",
                                                subjectName = book.subjectName,
                                                pagesContent = pages
                                            )
                                            Toast.makeText(
                                                context,
                                                "تم حفظ الملزمة تلقائياً في «اللي عملته في التطبيق» داخل شنطتي 🎒✅",
                                                Toast.LENGTH_LONG
                                            ).show()
                                            onNavigateToShantaty()
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = TrainerGreen),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "🎒 احفظ الملزمة في شنطتي وافتحها",
                                        fontFamily = DisplayArabicFontFamily,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }

                2 -> {
                    // Tab 2: Interactive Quiz on Selected Lessons
                    items(allQuizQuestions.size) { qIdx ->
                        val q = allQuizQuestions[qIdx]
                        var chosenOption by remember(qIdx) { mutableIntStateOf(-1) }

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "سؤال ${qIdx + 1} من ${allQuizQuestions.size}",
                                    fontFamily = DisplayArabicFontFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = TrainerDarkGreen
                                )
                                Text(
                                    text = q.question,
                                    fontFamily = DisplayArabicFontFamily,
                                    fontSize = 16.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                q.options.forEachIndexed { optIdx, optText ->
                                    val isCorrect = optIdx == q.correctIndex
                                    val isChosen = chosenOption == optIdx
                                    val bg = when {
                                        chosenOption == -1 -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                        isCorrect -> Color(0xFFDCFCE7)
                                        isChosen -> Color(0xFFFEE2E2)
                                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                                    }
                                    Surface(
                                        onClick = { chosenOption = optIdx },
                                        shape = RoundedCornerShape(12.dp),
                                        color = bg,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = optText,
                                            fontFamily = DisplayArabicFontFamily,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF0F172A),
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                }
                                if (chosenOption != -1) {
                                    Text(
                                        text = q.explanation,
                                        fontFamily = DisplayArabicFontFamily,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TrainerDarkGreen
                                    )
                                }
                            }
                        }
                    }
                }

                3 -> {
                    // Tab 3: Interactive Flip Flashcards
                    items(allFlashcards.size) { fIdx ->
                        val card = allFlashcards[fIdx]
                        var isFlipped by remember(fIdx) { mutableStateOf(false) }
                        Surface(
                            onClick = { isFlipped = !isFlipped },
                            shape = RoundedCornerShape(20.dp),
                            color = if (isFlipped) TrainerMintBg else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.5.dp, TrainerGreen.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = if (isFlipped) "💡 الإجابة (اضغط لقلب البطاقة)" else "❓ السؤال (اضغط لإظهار الإجابة)",
                                    fontFamily = DisplayArabicFontFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = TrainerDarkGreen
                                )
                                Text(
                                    text = if (isFlipped) card.back else card.front,
                                    fontFamily = DisplayArabicFontFamily,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF0F172A),
                                    textAlign = TextAlign.Center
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
private fun OfflineBookPdfReaderDialog(
    book: TrainedBookRecord,
    initialPage: Int,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var pdfFile by remember { mutableStateOf<File?>(null) }
    var currentPageIdx by remember { mutableIntStateOf(0) }
    var totalPdfPages by remember { mutableIntStateOf(book.lessons.size.coerceAtLeast(1)) }
    var renderedBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(book.id) {
        val file = OfflineCurriculumBooksRepository.ensureOfflineBookPdfFile(context, book)
        pdfFile = file
        val matchingLessonIdx = book.lessons.indexOfFirst { initialPage in it.startPage..it.endPage }
        currentPageIdx = if (matchingLessonIdx >= 0) matchingLessonIdx else 0
    }

    LaunchedEffect(pdfFile, currentPageIdx) {
        val file = pdfFile ?: return@LaunchedEffect
        withContext(Dispatchers.IO) {
            runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)?.use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        totalPdfPages = renderer.pageCount.coerceAtLeast(1)
                        val safeIdx = currentPageIdx.coerceIn(0, totalPdfPages - 1)
                        renderer.openPage(safeIdx).use { page ->
                            val bmp = Bitmap.createBitmap(
                                (page.width * 2).coerceAtLeast(600),
                                (page.height * 2).coerceAtLeast(850),
                                Bitmap.Config.ARGB_8888
                            )
                            bmp.eraseColor(android.graphics.Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            renderedBitmap = bmp
                        }
                    }
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 3.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "إغلاق")
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = book.title,
                                fontFamily = DisplayArabicFontFamily,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "نسخة أوفلاين مدمجة بالكامل • درس ${currentPageIdx + 1} من $totalPdfPages",
                                fontFamily = DisplayArabicFontFamily,
                                fontSize = 12.5.sp,
                                color = TrainerDarkGreen,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.width(40.dp))
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = renderedBitmap
                    if (bmp != null) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            shadowElevation = 4.dp,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = book.title,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.White)
                            )
                        }
                    } else {
                        CircularProgressIndicator(color = TrainerGreen)
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { if (currentPageIdx > 0) currentPageIdx-- },
                            enabled = currentPageIdx > 0,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("الدرس السابق", fontFamily = DisplayArabicFontFamily, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = "${currentPageIdx + 1} / $totalPdfPages",
                            fontFamily = DisplayArabicFontFamily,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Button(
                            onClick = { if (currentPageIdx < totalPdfPages - 1) currentPageIdx++ },
                            enabled = currentPageIdx < totalPdfPages - 1,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = TrainerGreen)
                        ) {
                            Text("الدرس التالي ←", fontFamily = DisplayArabicFontFamily, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HowToUseBookTrainerDialog(onDismiss: () -> Unit) {
    val steps = listOf(
        Triple("1️⃣ ارفع الكتاب مرة واحدة بس", "اضغط على المربع، واختار الكتاب PDF أو صور من الاستوديو أو صوره بالكاميرا أو اختار من الكتب المدمجة بدون إنترنت.", "📄"),
        Triple("2️⃣ سمّيه واضغط «⚡ درّب عليه»", "اكتب اسم الكتاب واضغط درب عليه، هتظهر بطارية بتتشحن وهو بيقرأ الكتاب ويقسمه دروس في الخلفية ويبعتلك إشعار أول ما يخلص.", "🔋"),
        Triple("3️⃣ شوف اللي فهمته من الكتاب", "بعد التدريب هتلاقي الكتاب اتقسم لدروس مرقمة مع رقم صفحة كل درس، وتقدر تعدل اسم الكتاب أو تدربه تاني أو تمسحه.", "📗"),
        Triple("4️⃣ اختار «تذاكر أي دروس؟»", "اضغط «ابدأ ذاكر منه» وحدد درس أو أكتر، واشغل عليهم الملخص والملزمة والاختبار التفاعلي والبطاقات بضغطة واحدة!", "⚡")
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CheckedBookStickerIcon(size = 32.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "إزاي تستخدم «درب على كتابك»؟",
                    fontFamily = DisplayArabicFontFamily,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                steps.forEach { (title, desc, emoji) ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(text = emoji, fontSize = 24.sp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = title,
                                    fontFamily = DisplayArabicFontFamily,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = desc,
                                    fontFamily = DisplayArabicFontFamily,
                                    fontSize = 13.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = TrainerGreen)
            ) {
                Text("فهمت، يلا نبدأ! ⚡", fontFamily = DisplayArabicFontFamily, fontWeight = FontWeight.ExtraBold)
            }
        }
    )
}
