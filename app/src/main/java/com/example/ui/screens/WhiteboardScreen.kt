package com.example.ui.screens

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.domain.pdf.PenType
import com.example.ui.MainViewModel
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class WhiteboardTool {
    PEN, HIGHLIGHTER, ERASER, TEXT, SHAPE
}

enum class WhiteboardShapeKind(val labelAr: String) {
    LINE("خط مستقيم"),
    ARROW("سهم"),
    RECTANGLE("مستطيل"),
    CIRCLE("دائرة"),
    AXES("محاور س/ص")
}

enum class CanvasBackground(val labelAr: String) {
    WHITE("بيضاء"),
    GRID("مربعات"),
    RULED("مسطرة"),
    BLACKBOARD("سبورة سوداء")
}

data class DrawingPoint(val offset: Offset)

data class DrawingPathData(
    val points: List<Offset>,
    val color: Color,
    val strokeWidth: Float,
    val isHighlighter: Boolean = false,
    val isEraser: Boolean = false,
    val penType: PenType = PenType.BALLPOINT,
    val shapeKind: WhiteboardShapeKind? = null
)

data class TextAnnotation(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val position: Offset,
    val color: Color,
    val fontSize: Float = 18f
)

enum class WhiteboardActionType {
    DRAW_PATH, ERASE_STROKES, CLEAR_ALL
}

data class WhiteboardHistoryAction(
    val type: WhiteboardActionType,
    val pathsAdded: List<DrawingPathData> = emptyList(),
    val pathsErased: List<Pair<Int, DrawingPathData>> = emptyList(),
    val clearedTexts: List<TextAnnotation> = emptyList()
)

data class WhiteboardPage(
    val pageNumber: Int,
    val paths: MutableList<DrawingPathData> = mutableListOf(),
    val undonePaths: MutableList<DrawingPathData> = mutableListOf(),
    val actionUndoStack: MutableList<WhiteboardHistoryAction> = mutableListOf(),
    val actionRedoStack: MutableList<WhiteboardHistoryAction> = mutableListOf(),
    val textAnnotations: MutableList<TextAnnotation> = mutableListOf()
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhiteboardScreen(
    viewModel: MainViewModel,
    onNavigateBack: () -> Unit = {},
    onOpenAiWhiteboard: (() -> Unit)? = null
) {
    val context = LocalContext.current

    BackHandler {
        onNavigateBack()
    }

    var pages by remember {
        mutableStateOf(listOf(WhiteboardPage(pageNumber = 1)))
    }
    var currentPageIndex by remember { mutableIntStateOf(0) }
    var boardVersion by remember { mutableIntStateOf(0) }

    // Active tool state
    var selectedTool by remember { mutableStateOf(WhiteboardTool.PEN) }
    var selectedShapeKind by remember { mutableStateOf(WhiteboardShapeKind.LINE) }
    var selectedColor by remember { mutableStateOf(Color(0xFF0F172A)) }
    var strokeWidth by remember { mutableFloatStateOf(7f) }
    var canvasBackground by remember { mutableStateOf(CanvasBackground.GRID) }
    var canvasPixelSize by remember { mutableStateOf(IntSize(1080, 1600)) }

    // Current drawing path in progress
    var currentPathPoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var eraserIndicatorPos by remember { mutableStateOf<Offset?>(null) }
    val currentlyErasedInDrag = remember { mutableStateListOf<Pair<Int, DrawingPathData>>() }

    // Dialogs
    var showClearDialog by remember { mutableStateOf(false) }
    var showAddTextDialog by remember { mutableStateOf(false) }
    var textInput by remember { mutableStateOf("") }
    var textPosition by remember { mutableStateOf(Offset(200f, 300f)) }

    val currentPage = pages.getOrNull(currentPageIndex) ?: pages.first()

    val canUndo = remember(boardVersion, currentPageIndex, pages) {
        currentPage.actionUndoStack.isNotEmpty() || currentPage.paths.isNotEmpty()
    }
    val canRedo = remember(boardVersion, currentPageIndex, pages) {
        currentPage.actionRedoStack.isNotEmpty() || currentPage.undonePaths.isNotEmpty()
    }

    fun undoAction() {
        if (currentPage.actionUndoStack.isNotEmpty()) {
            val action = currentPage.actionUndoStack.removeAt(currentPage.actionUndoStack.size - 1)
            when (action.type) {
                WhiteboardActionType.DRAW_PATH -> {
                    action.pathsAdded.forEach { p -> currentPage.paths.remove(p) }
                }
                WhiteboardActionType.ERASE_STROKES -> {
                    action.pathsErased.forEach { (idx, p) ->
                        if (idx in 0..currentPage.paths.size) {
                            currentPage.paths.add(idx, p)
                        } else {
                            currentPage.paths.add(p)
                        }
                    }
                }
                WhiteboardActionType.CLEAR_ALL -> {
                    currentPage.paths.clear()
                    currentPage.paths.addAll(action.pathsErased.map { it.second })
                    currentPage.textAnnotations.clear()
                    currentPage.textAnnotations.addAll(action.clearedTexts)
                }
            }
            currentPage.actionRedoStack.add(action)
            boardVersion++
        } else if (currentPage.paths.isNotEmpty()) {
            val removed = currentPage.paths.removeAt(currentPage.paths.size - 1)
            currentPage.undonePaths.add(removed)
            boardVersion++
        }
    }

    fun redoAction() {
        if (currentPage.actionRedoStack.isNotEmpty()) {
            val action = currentPage.actionRedoStack.removeAt(currentPage.actionRedoStack.size - 1)
            when (action.type) {
                WhiteboardActionType.DRAW_PATH -> {
                    action.pathsAdded.forEach { p -> currentPage.paths.add(p) }
                }
                WhiteboardActionType.ERASE_STROKES -> {
                    action.pathsErased.forEach { (_, p) -> currentPage.paths.remove(p) }
                }
                WhiteboardActionType.CLEAR_ALL -> {
                    currentPage.paths.clear()
                    currentPage.textAnnotations.clear()
                }
            }
            currentPage.actionUndoStack.add(action)
            boardVersion++
        } else if (currentPage.undonePaths.isNotEmpty()) {
            val restored = currentPage.undonePaths.removeAt(currentPage.undonePaths.size - 1)
            currentPage.paths.add(restored)
            boardVersion++
        }
    }

    fun clearAllCanvas() {
        if (currentPage.paths.isEmpty() && currentPage.textAnnotations.isEmpty()) return
        val snapshotPaths = currentPage.paths.mapIndexed { idx, p -> idx to p }
        val snapshotTexts = currentPage.textAnnotations.toList()
        currentPage.actionUndoStack.add(
            WhiteboardHistoryAction(
                type = WhiteboardActionType.CLEAR_ALL,
                pathsErased = snapshotPaths,
                clearedTexts = snapshotTexts
            )
        )
        currentPage.actionRedoStack.clear()
        currentPage.paths.clear()
        currentPage.undonePaths.clear()
        currentPage.textAnnotations.clear()
        boardVersion++
        Toast.makeText(context, "تم مسح السبورة بالكامل (يمكنك التراجع ↩️)", Toast.LENGTH_SHORT).show()
    }

    val colorsList = remember {
        listOf(
            Color(0xFF0F172A), // فحمي / أسود
            Color(0xFFFFFFFF), // طباشير أبيض للسبورة السوداء
            Color(0xFF2563EB), // أزرق ملكي
            Color(0xFFDC2626), // أحمر
            Color(0xFF16A34A), // أخضر زمردي
            Color(0xFFD97706), // ذهبي / كهرماني
            Color(0xFF9333EA), // بنفسجي
            Color(0xFFEA580C), // برتقالي
            Color(0xFF0891B2), // سماوي
            Color(0xFFDB2777), // وردي
            Color(0xFF4F46E5), // نيلي
            Color(0xFF65A30D)  // ليموني
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        IconButton(
                            onClick = { if (currentPageIndex > 0) currentPageIndex-- },
                            enabled = currentPageIndex > 0
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "الصفحة السابقة")
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        ) {
                            Text(
                                text = "سبورة ${currentPageIndex + 1} / ${pages.size}",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }

                        IconButton(
                            onClick = {
                                if (currentPageIndex < pages.size - 1) {
                                    currentPageIndex++
                                } else {
                                    val newPage = WhiteboardPage(pageNumber = pages.size + 1)
                                    pages = pages + newPage
                                    currentPageIndex = pages.size - 1
                                    boardVersion++
                                    Toast.makeText(context, "تمت إضافة سبورة جديدة 📝", Toast.LENGTH_SHORT).show()
                                }
                            }
                        ) {
                            Icon(
                                if (currentPageIndex < pages.size - 1) Icons.AutoMirrored.Filled.ArrowForward else Icons.Default.Add,
                                contentDescription = "الصفحة التالية"
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("interactive_whiteboard_back")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                },
                actions = {
                    if (onOpenAiWhiteboard != null) {
                        IconButton(
                            onClick = onOpenAiWhiteboard,
                            modifier = Modifier.testTag("btn_open_fahim_ai_whiteboard")
                        ) {
                            Icon(
                                Icons.Default.AutoAwesome,
                                contentDescription = "سبورة فهيم بالذكاء الاصطناعي",
                                tint = Color(0xFF2563EB)
                            )
                        }
                    }

                    // Undo
                    IconButton(
                        onClick = { undoAction() },
                        enabled = canUndo,
                        modifier = Modifier.testTag("whiteboard_btn_undo")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Undo,
                            contentDescription = "تراجع للخلف ↩️",
                            tint = if (canUndo) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.35f)
                        )
                    }

                    // Redo
                    IconButton(
                        onClick = { redoAction() },
                        enabled = canRedo,
                        modifier = Modifier.testTag("whiteboard_btn_redo")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Redo,
                            contentDescription = "إعادة للأمام ↪️",
                            tint = if (canRedo) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.35f)
                        )
                    }

                    // Clear Canvas
                    IconButton(
                        onClick = { showClearDialog = true },
                        modifier = Modifier.testTag("whiteboard_btn_clear_all")
                    ) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = "مسح الكل",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }

                    // Save & Share PNG
                    IconButton(
                        onClick = {
                            val savedUri = exportWhiteboardPageToImage(
                                context = context,
                                page = currentPage,
                                background = canvasBackground,
                                widthPx = canvasPixelSize.width.coerceAtLeast(800),
                                heightPx = canvasPixelSize.height.coerceAtLeast(1200),
                                shareAfterSave = false
                            )
                            val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                            viewModel.insertDocument(
                                title = "سبورة تفاعلية - $timeStamp",
                                uriString = savedUri ?: "",
                                fileType = "WHITEBOARD",
                                extractedText = "سبورة تفاعلية صفحة ${currentPageIndex + 1} (${currentPage.paths.size} عنصر مرسوم)"
                            )
                        },
                        modifier = Modifier.testTag("whiteboard_btn_save")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = "حفظ السبورة كصورة")
                    }

                    IconButton(
                        onClick = {
                            exportWhiteboardPageToImage(
                                context = context,
                                page = currentPage,
                                background = canvasBackground,
                                widthPx = canvasPixelSize.width.coerceAtLeast(800),
                                heightPx = canvasPixelSize.height.coerceAtLeast(1200),
                                shareAfterSave = true
                            )
                        },
                        modifier = Modifier.testTag("whiteboard_btn_share")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "مشاركة السبورة")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    .navigationBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 1. Primary Tool Selection Row (قلم | تظليل | أشكال | ممحاة | نص | مسح الكل | الخلفية)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ToolButton(
                        icon = Icons.Default.Edit,
                        label = "قلم حر",
                        isSelected = selectedTool == WhiteboardTool.PEN,
                        onClick = { selectedTool = WhiteboardTool.PEN }
                    )

                    ToolButton(
                        icon = Icons.Default.Brush,
                        label = "تظليل",
                        isSelected = selectedTool == WhiteboardTool.HIGHLIGHTER,
                        onClick = { selectedTool = WhiteboardTool.HIGHLIGHTER }
                    )

                    ToolButton(
                        icon = Icons.Default.Category,
                        label = "أشكال",
                        isSelected = selectedTool == WhiteboardTool.SHAPE,
                        onClick = { selectedTool = WhiteboardTool.SHAPE }
                    )

                    ToolButton(
                        icon = Icons.Default.AutoFixNormal,
                        label = "ممحاة",
                        isSelected = selectedTool == WhiteboardTool.ERASER,
                        onClick = { selectedTool = WhiteboardTool.ERASER }
                    )

                    ToolButton(
                        icon = Icons.Default.TextFields,
                        label = "نص",
                        isSelected = selectedTool == WhiteboardTool.TEXT,
                        onClick = {
                            selectedTool = WhiteboardTool.TEXT
                            showAddTextDialog = true
                        }
                    )

                    ToolButton(
                        icon = Icons.Default.GridOn,
                        label = canvasBackground.labelAr,
                        isSelected = false,
                        onClick = {
                            val nextBg = when (canvasBackground) {
                                CanvasBackground.WHITE -> CanvasBackground.GRID
                                CanvasBackground.GRID -> CanvasBackground.RULED
                                CanvasBackground.RULED -> CanvasBackground.BLACKBOARD
                                CanvasBackground.BLACKBOARD -> CanvasBackground.WHITE
                            }
                            canvasBackground = nextBg
                            if (nextBg == CanvasBackground.BLACKBOARD && selectedColor == Color(0xFF0F172A)) {
                                selectedColor = Color.White
                            } else if (nextBg != CanvasBackground.BLACKBOARD && selectedColor == Color.White) {
                                selectedColor = Color(0xFF0F172A)
                            }
                        }
                    )

                    ToolButton(
                        icon = Icons.Default.DeleteSweep,
                        label = "مسح الكل",
                        isSelected = false,
                        onClick = { clearAllCanvas() }
                    )
                }

                // 1B. Shape Sub-Picker Row when SHAPE tool is active
                if (selectedTool == WhiteboardTool.SHAPE) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(WhiteboardShapeKind.entries) { kind ->
                            val selected = selectedShapeKind == kind
                            FilterChip(
                                selected = selected,
                                onClick = { selectedShapeKind = kind },
                                label = {
                                    Text(
                                        text = kind.labelAr,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            )
                        }
                    }
                }

                // 2. Color Palette Row
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(colorsList) { color ->
                        val isColorSelected = selectedColor == color && selectedTool != WhiteboardTool.ERASER
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(
                                    width = if (isColorSelected) 3.dp else 1.2.dp,
                                    color = if (isColorSelected) MaterialTheme.colorScheme.primary else Color(0xFF94A3B8),
                                    shape = CircleShape
                                )
                                .clickable {
                                    selectedColor = color
                                    if (selectedTool == WhiteboardTool.ERASER) {
                                        selectedTool = WhiteboardTool.PEN
                                    }
                                }
                        )
                    }
                }

                // 3. Continuous Stroke Thickness Slider + Quick Size Presets
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (selectedTool == WhiteboardTool.ERASER) {
                            "حجم الممحاة: ${(strokeWidth * 3).toInt()}"
                        } else {
                            "السُمك: ${strokeWidth.toInt()}px"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.width(88.dp)
                    )

                    Slider(
                        value = strokeWidth,
                        onValueChange = { strokeWidth = it },
                        valueRange = 2f..36f,
                        modifier = Modifier
                            .weight(1f)
                            .height(28.dp)
                            .testTag("whiteboard_stroke_slider")
                    )

                    val strokeSizes = listOf(4f to "رفيع", 10f to "متوسط", 22f to "عريض")
                    strokeSizes.forEach { (size, label) ->
                        val isSelectedSize = kotlin.math.abs(strokeWidth - size) < 2f
                        Surface(
                            onClick = { strokeWidth = size },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelectedSize) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                if (isSelectedSize) MaterialTheme.colorScheme.primary else Color.Transparent
                            )
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = if (isSelectedSize) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelectedSize) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    ) { paddingValues ->
        // Read boardVersion to ensure Canvas recomposes on any undo/redo/clear/erase
        val currentVersion = boardVersion
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .onSizeChanged { canvasPixelSize = it }
                .background(
                    when (canvasBackground) {
                        CanvasBackground.WHITE -> Color(0xFFFCFCFD)
                        CanvasBackground.GRID -> Color(0xFFF8FAFC)
                        CanvasBackground.RULED -> Color(0xFFFDFBF7)
                        CanvasBackground.BLACKBOARD -> Color(0xFF0F172A)
                    }
                )
                .pointerInput(selectedTool, selectedShapeKind, selectedColor, strokeWidth, currentPageIndex) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            if (selectedTool == WhiteboardTool.ERASER) {
                                eraserIndicatorPos = offset
                                currentlyErasedInDrag.clear()
                                val eraseRadius = (strokeWidth * 3.5f).coerceIn(24f, 110f)
                                eraseWhiteboardStrokesAt(currentPage, offset, eraseRadius, currentlyErasedInDrag)
                                boardVersion++
                            } else if (selectedTool == WhiteboardTool.SHAPE) {
                                currentPage.undonePaths.clear()
                                currentPathPoints = listOf(offset, offset)
                            } else {
                                currentPage.undonePaths.clear()
                                currentPathPoints = listOf(offset)
                            }
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            if (selectedTool == WhiteboardTool.ERASER) {
                                eraserIndicatorPos = change.position
                                val eraseRadius = (strokeWidth * 3.5f).coerceIn(24f, 110f)
                                eraseWhiteboardStrokesAt(currentPage, change.position, eraseRadius, currentlyErasedInDrag)
                                boardVersion++
                            } else if (selectedTool == WhiteboardTool.SHAPE) {
                                val startPt = currentPathPoints.firstOrNull() ?: change.position
                                currentPathPoints = listOf(startPt, change.position)
                            } else {
                                currentPathPoints = currentPathPoints + change.position
                            }
                        },
                        onDragEnd = {
                            if (selectedTool == WhiteboardTool.ERASER) {
                                eraserIndicatorPos = null
                                if (currentlyErasedInDrag.isNotEmpty()) {
                                    currentPage.actionUndoStack.add(
                                        WhiteboardHistoryAction(
                                            type = WhiteboardActionType.ERASE_STROKES,
                                            pathsErased = currentlyErasedInDrag.toList()
                                        )
                                    )
                                    currentPage.actionRedoStack.clear()
                                    currentlyErasedInDrag.clear()
                                }
                                boardVersion++
                            } else {
                                if (currentPathPoints.isNotEmpty()) {
                                    val newPath = DrawingPathData(
                                        points = currentPathPoints,
                                        color = selectedColor,
                                        strokeWidth = if (selectedTool == WhiteboardTool.HIGHLIGHTER) strokeWidth * 2.6f else strokeWidth,
                                        isHighlighter = selectedTool == WhiteboardTool.HIGHLIGHTER,
                                        isEraser = false,
                                        shapeKind = if (selectedTool == WhiteboardTool.SHAPE) selectedShapeKind else null
                                    )
                                    currentPage.paths.add(newPath)
                                    currentPage.actionUndoStack.add(
                                        WhiteboardHistoryAction(
                                            type = WhiteboardActionType.DRAW_PATH,
                                            pathsAdded = listOf(newPath)
                                        )
                                    )
                                    currentPage.actionRedoStack.clear()
                                    currentPathPoints = emptyList()
                                    boardVersion++
                                }
                            }
                        },
                        onDragCancel = {
                            eraserIndicatorPos = null
                            currentlyErasedInDrag.clear()
                            currentPathPoints = emptyList()
                        }
                    )
                }
                .pointerInput(selectedTool, selectedColor, strokeWidth, currentPageIndex) {
                    detectTapGestures { tapOffset ->
                        if (selectedTool == WhiteboardTool.TEXT) {
                            textPosition = tapOffset
                            showAddTextDialog = true
                        } else if (selectedTool == WhiteboardTool.ERASER) {
                            val removed = mutableListOf<Pair<Int, DrawingPathData>>()
                            val eraseRadius = (strokeWidth * 3.5f).coerceIn(24f, 110f)
                            eraseWhiteboardStrokesAt(currentPage, tapOffset, eraseRadius, removed)
                            if (removed.isNotEmpty()) {
                                currentPage.actionUndoStack.add(
                                    WhiteboardHistoryAction(
                                        type = WhiteboardActionType.ERASE_STROKES,
                                        pathsErased = removed
                                    )
                                )
                                currentPage.actionRedoStack.clear()
                                boardVersion++
                            }
                        } else if (selectedTool == WhiteboardTool.PEN || selectedTool == WhiteboardTool.HIGHLIGHTER) {
                            val dotPath = DrawingPathData(
                                points = listOf(tapOffset),
                                color = selectedColor,
                                strokeWidth = if (selectedTool == WhiteboardTool.HIGHLIGHTER) strokeWidth * 2.6f else strokeWidth,
                                isHighlighter = selectedTool == WhiteboardTool.HIGHLIGHTER
                            )
                            currentPage.paths.add(dotPath)
                            currentPage.actionUndoStack.add(
                                WhiteboardHistoryAction(
                                    type = WhiteboardActionType.DRAW_PATH,
                                    pathsAdded = listOf(dotPath)
                                )
                            )
                            currentPage.actionRedoStack.clear()
                            boardVersion++
                        }
                    }
                }
                .testTag("interactive_whiteboard_canvas")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Reference currentVersion so Compose redraws on state mutations
                if (currentVersion >= 0) {
                    when (canvasBackground) {
                        CanvasBackground.GRID -> drawNotebookGrid(this, isDark = false)
                        CanvasBackground.RULED -> drawNotebookRuledLines(this)
                        CanvasBackground.BLACKBOARD -> drawNotebookGrid(this, isDark = true)
                        CanvasBackground.WHITE -> Unit
                    }

                    currentPage.paths.forEach { pathData ->
                        if (!pathData.isEraser) {
                            drawWhiteboardElement(pathData)
                        }
                    }

                    if (currentPathPoints.isNotEmpty() && selectedTool != WhiteboardTool.ERASER) {
                        val inProgressPath = DrawingPathData(
                            points = currentPathPoints,
                            color = selectedColor,
                            strokeWidth = if (selectedTool == WhiteboardTool.HIGHLIGHTER) strokeWidth * 2.6f else strokeWidth,
                            isHighlighter = selectedTool == WhiteboardTool.HIGHLIGHTER,
                            isEraser = false,
                            shapeKind = if (selectedTool == WhiteboardTool.SHAPE) selectedShapeKind else null
                        )
                        drawWhiteboardElement(inProgressPath)
                    }

                    if (selectedTool == WhiteboardTool.ERASER) {
                        eraserIndicatorPos?.let { pos ->
                            val eraseRadius = (strokeWidth * 3.5f).coerceIn(24f, 110f)
                            drawCircle(
                                color = Color(0x28EF4444),
                                radius = eraseRadius,
                                center = pos
                            )
                            drawCircle(
                                color = Color(0xFFEF4444),
                                radius = eraseRadius,
                                center = pos,
                                style = Stroke(
                                    width = 2.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                                )
                            )
                        }
                    }
                }
            }

            // Text Annotations on Canvas
            currentPage.textAnnotations.forEach { annotation ->
                Box(
                    modifier = Modifier
                        .offset(
                            x = (annotation.position.x / 2.75f).dp,
                            y = (annotation.position.y / 2.75f).dp
                        )
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .border(1.dp, annotation.color.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = annotation.text,
                        color = annotation.color,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (currentPage.paths.isEmpty() && currentPathPoints.isEmpty() && currentPage.textAnnotations.isEmpty()) {
                val hintColor = if (canvasBackground == CanvasBackground.BLACKBOARD) {
                    Color.White.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Draw,
                        contentDescription = null,
                        tint = hintColor,
                        modifier = Modifier.size(58.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "السبورة التفاعلية جاهزة للرسم الحر وحل المسائل 📐",
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = hintColor,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "ارسم باللمس أو الماوس، غيّر الألوان والسُمك، أضف أشكالاً هندسية، أو استخدم الممحاة والتراجع.",
                        fontSize = 12.sp,
                        color = hintColor,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("مسح السبورة بالكامل 🗑️", fontWeight = FontWeight.Bold) },
            text = { Text("هل تريد مسح جميع الرسومات والأشكال والنصوص في السبورة الحالية؟ (يمكنك التراجع بعد المسح)") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearDialog = false
                        clearAllCanvas()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("مسح الكل الآن")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("إلغاء")
                }
            }
        )
    }

    if (showAddTextDialog) {
        AlertDialog(
            onDismissRequest = { showAddTextDialog = false },
            title = { Text("إضافة نص أو معادلة على السبورة ✍️", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    OutlinedTextField(
                        value = textInput,
                        onValueChange = { textInput = it },
                        label = { Text("اكتب النص أو المعادلة...") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = false,
                        maxLines = 3
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (textInput.isNotBlank()) {
                            currentPage.textAnnotations.add(
                                TextAnnotation(
                                    text = textInput,
                                    position = textPosition,
                                    color = selectedColor
                                )
                            )
                            textInput = ""
                            boardVersion++
                        }
                        showAddTextDialog = false
                    }
                ) {
                    Text("إضافة")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddTextDialog = false }) {
                    Text("إلغاء")
                }
            }
        )
    }
}

@Composable
private fun ToolButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() },
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(21.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun DrawScope.drawNotebookGrid(drawScope: DrawScope, isDark: Boolean) {
    val gridSize = 40f
    val gridColor = if (isDark) {
        Color(0xFF334155).copy(alpha = 0.45f)
    } else {
        Color(0xFFCBD5E1).copy(alpha = 0.45f)
    }
    var x = 0f
    while (x < drawScope.size.width) {
        drawLine(
            color = gridColor,
            start = Offset(x, 0f),
            end = Offset(x, drawScope.size.height),
            strokeWidth = 1f
        )
        x += gridSize
    }
    var y = 0f
    while (y < drawScope.size.height) {
        drawLine(
            color = gridColor,
            start = Offset(0f, y),
            end = Offset(drawScope.size.width, y),
            strokeWidth = 1f
        )
        y += gridSize
    }
}

private fun DrawScope.drawNotebookRuledLines(drawScope: DrawScope) {
    val lineSpacing = 50f
    val lineColor = Color(0xFF93C5FD).copy(alpha = 0.55f)
    var y = 80f
    while (y < drawScope.size.height) {
        drawLine(
            color = lineColor,
            start = Offset(0f, y),
            end = Offset(drawScope.size.width, y),
            strokeWidth = 1.2f
        )
        y += lineSpacing
    }
}

private fun DrawScope.drawWhiteboardElement(pathData: DrawingPathData) {
    val points = pathData.points
    if (points.isEmpty()) return
    val paintColor = if (pathData.isHighlighter) pathData.color.copy(alpha = 0.38f) else pathData.color
    val shape = pathData.shapeKind

    if (shape != null && points.size >= 2) {
        val start = points.first()
        val end = points.last()
        when (shape) {
            WhiteboardShapeKind.LINE -> {
                drawLine(
                    color = paintColor,
                    start = start,
                    end = end,
                    strokeWidth = pathData.strokeWidth,
                    cap = StrokeCap.Round
                )
            }
            WhiteboardShapeKind.ARROW -> {
                drawLine(
                    color = paintColor,
                    start = start,
                    end = end,
                    strokeWidth = pathData.strokeWidth,
                    cap = StrokeCap.Round
                )
                val angle = atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble())
                val headLen = (pathData.strokeWidth * 3.2f).coerceAtLeast(22f)
                val wingAngle = Math.toRadians(28.0)
                val p1 = Offset(
                    x = (end.x - headLen * cos(angle - wingAngle)).toFloat(),
                    y = (end.y - headLen * sin(angle - wingAngle)).toFloat()
                )
                val p2 = Offset(
                    x = (end.x - headLen * cos(angle + wingAngle)).toFloat(),
                    y = (end.y - headLen * sin(angle + wingAngle)).toFloat()
                )
                drawLine(paintColor, end, p1, strokeWidth = pathData.strokeWidth, cap = StrokeCap.Round)
                drawLine(paintColor, end, p2, strokeWidth = pathData.strokeWidth, cap = StrokeCap.Round)
            }
            WhiteboardShapeKind.RECTANGLE -> {
                val left = min(start.x, end.x)
                val top = min(start.y, end.y)
                val w = max(4f, kotlin.math.abs(end.x - start.x))
                val h = max(4f, kotlin.math.abs(end.y - start.y))
                drawRect(
                    color = paintColor,
                    topLeft = Offset(left, top),
                    size = Size(w, h),
                    style = Stroke(width = pathData.strokeWidth, join = StrokeJoin.Round)
                )
            }
            WhiteboardShapeKind.CIRCLE -> {
                val radius = hypot(end.x - start.x, end.y - start.y).coerceAtLeast(4f)
                drawCircle(
                    color = paintColor,
                    radius = radius,
                    center = start,
                    style = Stroke(width = pathData.strokeWidth)
                )
            }
            WhiteboardShapeKind.AXES -> {
                val left = min(start.x, end.x)
                val right = max(start.x, end.x)
                val top = min(start.y, end.y)
                val bottom = max(start.y, end.y)
                val midX = (left + right) / 2f
                val midY = (top + bottom) / 2f
                drawLine(paintColor, Offset(left, midY), Offset(right, midY), strokeWidth = pathData.strokeWidth, cap = StrokeCap.Round)
                drawLine(paintColor, Offset(midX, top), Offset(midX, bottom), strokeWidth = pathData.strokeWidth, cap = StrokeCap.Round)
            }
        }
        return
    }

    if (points.size == 1) {
        drawCircle(
            color = paintColor,
            radius = pathData.strokeWidth / 2f,
            center = points[0]
        )
        return
    }

    val path = Path()
    path.moveTo(points[0].x, points[0].y)
    for (i in 1 until points.size) {
        val prev = points[i - 1]
        val current = points[i]
        val midX = (prev.x + current.x) / 2f
        val midY = (prev.y + current.y) / 2f
        path.quadraticTo(prev.x, prev.y, midX, midY)
    }

    drawPath(
        path = path,
        color = paintColor,
        style = Stroke(
            width = pathData.strokeWidth,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )
}

private fun eraseWhiteboardStrokesAt(
    page: WhiteboardPage,
    touch: Offset,
    radius: Float,
    erasedCollector: MutableList<Pair<Int, DrawingPathData>>
) {
    val toRemove = mutableListOf<Pair<Int, DrawingPathData>>()
    page.paths.forEachIndexed { index, pathData ->
        if (!pathData.isEraser && isWhiteboardStrokeNearPoint(pathData, touch, radius)) {
            toRemove.add(index to pathData)
        }
    }
    for (i in toRemove.indices.reversed()) {
        val pair = toRemove[i]
        page.paths.remove(pair.second)
        erasedCollector.add(pair)
    }
}

private fun isWhiteboardStrokeNearPoint(pathData: DrawingPathData, touch: Offset, radius: Float): Boolean {
    val totalRadius = radius + pathData.strokeWidth / 2f
    val rSq = totalRadius * totalRadius
    val points = pathData.points
    if (points.isEmpty()) return false
    if (points.size == 1) {
        val dx = points[0].x - touch.x
        val dy = points[0].y - touch.y
        return (dx * dx + dy * dy) <= rSq
    }
    for (i in 0 until points.size - 1) {
        val p1 = points[i]
        val p2 = points[i + 1]
        val distSq = whiteboardDistanceSqToSegment(touch, p1, p2)
        if (distSq <= rSq) return true
    }
    return false
}

private fun whiteboardDistanceSqToSegment(p: Offset, a: Offset, b: Offset): Float {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val l2 = dx * dx + dy * dy
    if (l2 == 0f) {
        val dpx = p.x - a.x
        val dpy = p.y - a.y
        return dpx * dpx + dpy * dpy
    }
    val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / l2).coerceIn(0f, 1f)
    val projX = a.x + t * dx
    val projY = a.y + t * dy
    val diffX = p.x - projX
    val diffY = p.y - projY
    return diffX * diffX + diffY * diffY
}

private fun exportWhiteboardPageToImage(
    context: Context,
    page: WhiteboardPage,
    background: CanvasBackground,
    widthPx: Int,
    heightPx: Int,
    shareAfterSave: Boolean
): String? {
    return try {
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val androidCanvas = android.graphics.Canvas(bitmap)

        // 1. Background fill
        val bgColorInt = when (background) {
            CanvasBackground.WHITE -> android.graphics.Color.parseColor("#FCFCFD")
            CanvasBackground.GRID -> android.graphics.Color.parseColor("#F8FAFC")
            CanvasBackground.RULED -> android.graphics.Color.parseColor("#FDFBF7")
            CanvasBackground.BLACKBOARD -> android.graphics.Color.parseColor("#0F172A")
        }
        androidCanvas.drawColor(bgColorInt)

        // 2. Grid or ruled lines
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (background == CanvasBackground.BLACKBOARD) {
                android.graphics.Color.argb(90, 51, 65, 85)
            } else {
                android.graphics.Color.argb(110, 203, 213, 225)
            }
            strokeWidth = 1.2f
        }
        if (background == CanvasBackground.GRID || background == CanvasBackground.BLACKBOARD) {
            var x = 0f
            while (x < widthPx) {
                androidCanvas.drawLine(x, 0f, x, heightPx.toFloat(), gridPaint)
                x += 40f
            }
            var y = 0f
            while (y < heightPx) {
                androidCanvas.drawLine(0f, y, widthPx.toFloat(), y, gridPaint)
                y += 40f
            }
        } else if (background == CanvasBackground.RULED) {
            var y = 80f
            while (y < heightPx) {
                androidCanvas.drawLine(0f, y, widthPx.toFloat(), y, gridPaint)
                y += 50f
            }
        }

        // 3. Draw Strokes & Shapes
        page.paths.forEach { pathData ->
            val pts = pathData.points
            if (pts.isEmpty()) return@forEach
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = pathData.color.toArgb()
                if (pathData.isHighlighter) {
                    alpha = 96
                }
                style = Paint.Style.STROKE
                strokeWidth = pathData.strokeWidth
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            val shape = pathData.shapeKind
            if (shape != null && pts.size >= 2) {
                val s = pts.first()
                val e = pts.last()
                when (shape) {
                    WhiteboardShapeKind.LINE, WhiteboardShapeKind.ARROW -> {
                        androidCanvas.drawLine(s.x, s.y, e.x, e.y, strokePaint)
                    }
                    WhiteboardShapeKind.RECTANGLE -> {
                        androidCanvas.drawRect(min(s.x, e.x), min(s.y, e.y), max(s.x, e.x), max(s.y, e.y), strokePaint)
                    }
                    WhiteboardShapeKind.CIRCLE -> {
                        val r = hypot(e.x - s.x, e.y - s.y)
                        androidCanvas.drawCircle(s.x, s.y, r, strokePaint)
                    }
                    WhiteboardShapeKind.AXES -> {
                        val midX = (s.x + e.x) / 2f
                        val midY = (s.y + e.y) / 2f
                        androidCanvas.drawLine(min(s.x, e.x), midY, max(s.x, e.x), midY, strokePaint)
                        androidCanvas.drawLine(midX, min(s.y, e.y), midX, max(s.y, e.y), strokePaint)
                    }
                }
            } else if (pts.size == 1) {
                strokePaint.style = Paint.Style.FILL
                androidCanvas.drawCircle(pts[0].x, pts[0].y, pathData.strokeWidth / 2f, strokePaint)
            } else {
                val androidPath = android.graphics.Path()
                androidPath.moveTo(pts[0].x, pts[0].y)
                for (i in 1 until pts.size) {
                    val prev = pts[i - 1]
                    val curr = pts[i]
                    androidPath.quadTo(prev.x, prev.y, (prev.x + curr.x) / 2f, (prev.y + curr.y) / 2f)
                }
                androidCanvas.drawPath(androidPath, strokePaint)
            }
        }

        // 4. Draw Text Annotations
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 42f
            isFakeBoldText = true
        }
        page.textAnnotations.forEach { ann ->
            textPaint.color = ann.color.toArgb()
            androidCanvas.drawText(ann.text, ann.position.x, ann.position.y, textPaint)
        }

        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val fileName = "Whiteboard_$timeStamp.png"

        // Save to MediaStore Pictures
        var savedMediaUriString: String? = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/MutaallimWhiteboards")
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                savedMediaUriString = uri.toString()
            }
        }

        val cacheDir = File(context.cacheDir, "whiteboards").apply { mkdirs() }
        val localFile = File(cacheDir, fileName)
        FileOutputStream(localFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }

        if (shareAfterSave) {
            val shareUri = savedMediaUriString?.let { android.net.Uri.parse(it) }
                ?: runCatching {
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", localFile)
                }.getOrNull()
            if (shareUri != null) {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, shareUri)
                    putExtra(Intent.EXTRA_TEXT, "رسمة السبورة التفاعلية من تطبيق مُتعلِّم 📐")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(
                    Intent.createChooser(shareIntent, "مشاركة السبورة").apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }
        } else {
            Toast.makeText(context, "تم حفظ صورة السبورة في المعرض والمستندات بنجاح 💾✅", Toast.LENGTH_LONG).show()
        }

        savedMediaUriString ?: localFile.absolutePath
    } catch (e: Exception) {
        Toast.makeText(context, "تعذر حفظ السبورة: ${e.localizedMessage ?: ""}", Toast.LENGTH_SHORT).show()
        null
    }
}
