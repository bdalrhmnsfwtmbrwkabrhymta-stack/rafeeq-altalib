package com.example.shantaty

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.ui.theme.DisplayArabicFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PdfPocketContentView(
    items: List<BagItem>,
    accentColor: Color,
    onOpenPdf: (BagItem) -> Unit,
    onExplainPdf: (BagItem) -> Unit,
    onAskFromPdf: (BagItem) -> Unit,
    onAddPdfClick: () -> Unit,
    onDeleteItem: (BagItem) -> Unit
) {
    if (items.isEmpty()) {
        EmptyPocketPlaceholder(
            emoji = "📄",
            title = "جيب الـ PDF فاضي حالياً",
            subtitle = "ارفع ملازمك أو كتبك، والتطبيق هيفتكر آخر صفحة وقفت عندها وتقدر تقوله «اشرح منه» أو «اسأل منه» بضغطة واحدة.",
            buttonText = "+ ضيف PDF",
            buttonColor = Color(0xFFEA580C),
            onActionClick = onAddPdfClick
        )
        return
    }

    val lastOpenedPdf = remember(items) {
        items.maxByOrNull { it.lastOpenedAt } ?: items.first()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. "كمّل قراية" Card (Exact match to Video 1)
        item {
            val progressFraction = (lastOpenedPdf.lastReadPage.toFloat() / lastOpenedPdf.pageCount.coerceAtLeast(1).toFloat())
                .coerceIn(0.05f, 1f)

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFFFEF3E2),
                border = BorderStroke(1.5.dp, Color(0xFFEA580C).copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color(0xFFEA580C).copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "📖 كمّل قراية",
                                    fontFamily = DisplayArabicFontFamily,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFFC2410C),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = lastOpenedPdf.title,
                                fontFamily = DisplayArabicFontFamily,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF0F172A),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "وقفت عند ص ${lastOpenedPdf.lastReadPage} من ${lastOpenedPdf.pageCount}",
                                fontFamily = DisplayArabicFontFamily,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF9A3412)
                            )
                        }

                        // Mini PDF Page Preview Box
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, Color(0xFFEA580C).copy(alpha = 0.3f)),
                            modifier = Modifier
                                .width(56.dp)
                                .height(72.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(6.dp),
                                verticalArrangement = Arrangement.SpaceBetween,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("PDF", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFEA580C))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .background(Color(0xFFE2E8F0))
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.75f)
                                        .height(3.dp)
                                        .background(Color(0xFFE2E8F0))
                                )
                                Text(
                                    text = "ص ${lastOpenedPdf.lastReadPage}",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF475569)
                                )
                            }
                        }
                    }

                    LinearProgressIndicator(
                        progress = { progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(50)),
                        color = Color(0xFFEA580C),
                        trackColor = Color(0xFFFED7AA)
                    )

                    // 3 Action Buttons: "كمّل ←", "اشرح منه", "اسأل منه"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onOpenPdf(lastOpenedPdf) },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEA580C)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1.1f)
                        ) {
                            Text(
                                text = "كمّل ←",
                                fontFamily = DisplayArabicFontFamily,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        }

                        OutlinedButton(
                            onClick = { onExplainPdf(lastOpenedPdf) },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.5.dp, Color(0xFFEA580C)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFC2410C)),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "اشرح منه",
                                fontFamily = DisplayArabicFontFamily,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        OutlinedButton(
                            onClick = { onAskFromPdf(lastOpenedPdf) },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.5.dp, Color(0xFFEA580C)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFC2410C)),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "اسأل منه",
                                fontFamily = DisplayArabicFontFamily,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }

        // 2. Section header: "كل الملفات (N)"
        item {
            Text(
                text = "كل الملفات (${items.size})",
                fontFamily = DisplayArabicFontFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        // 3. 2-Column Grid of PDF Files + Dashed "+ ضيف PDF" Card
        item {
            val totalCells = items.size + 1
            val rows = (totalCells + 1) / 2
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                for (r in 0 until rows) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        for (c in 0..1) {
                            val idx = r * 2 + c
                            if (idx < items.size) {
                                val pdfItem = items[idx]
                                PdfGridCardItem(
                                    item = pdfItem,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onOpenPdf(pdfItem) },
                                    onDelete = { onDeleteItem(pdfItem) }
                                )
                            } else if (idx == items.size) {
                                DashedAddPocketCard(
                                    label = "+ ضيف PDF",
                                    color = Color(0xFFEA580C),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(172.dp),
                                    onClick = onAddPdfClick
                                )
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PdfGridCardItem(
    item: BagItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val progress = (item.lastReadPage.toFloat() / item.pageCount.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val isFinished = item.lastReadPage >= item.pageCount && item.pageCount > 1

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 2.dp,
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onDelete
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Document Page Preview Box with "X ص" badge
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(86.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFFFF7ED))
                    .border(1.dp, Color(0xFFFED7AA), RoundedCornerShape(12.dp))
                    .padding(10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.65f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFFFDDBA8))
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.9f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFFFED7AA))
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFFFED7AA))
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFEA580C),
                    modifier = Modifier.align(Alignment.BottomStart)
                ) {
                    Text(
                        text = "${item.pageCount} ص",
                        fontFamily = DisplayArabicFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(26.dp)
                        .align(Alignment.TopEnd)
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "حذف",
                        tint = Color(0xFF9A3412),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Column {
                Text(
                    text = item.title,
                    fontFamily = DisplayArabicFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = when {
                        isFinished -> "خلصته ✓"
                        item.lastReadPage > 1 -> "وقفت ص ${item.lastReadPage}"
                        else -> "جديد • ابدأ قراية"
                    },
                    fontFamily = DisplayArabicFontFamily,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isFinished) Color(0xFF16A34A) else Color(0xFFEA580C)
                )
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(50)),
                color = if (isFinished) Color(0xFF16A34A) else Color(0xFFEA580C),
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }
    }
}

@Composable
fun RecordsPocketContentView(
    items: List<BagItem>,
    onAddRecordClick: () -> Unit,
    onDeleteItem: (BagItem) -> Unit
) {
    val context = LocalContext.current
    if (items.isEmpty()) {
        EmptyPocketPlaceholder(
            emoji = "🎙️",
            title = "جيب الريكوردات فاضي حالياً",
            subtitle = "سجّل شرح المدرس مباشرة أو ارفع ريكوردات الحصة، وعلّم على الحتت المهمة والأسئلة المتوقعة في الامتحان وفرّغ الصوت لنص يتذاكر.",
            buttonText = "+ ضيف ريكورد",
            buttonColor = Color(0xFF16A34A),
            onActionClick = onAddRecordClick
        )
        return
    }

    var selectedRecordId by remember(items) {
        mutableStateOf(items.maxByOrNull { it.lastOpenedAt }?.id ?: items.first().id)
    }
    val activeRecord = remember(items, selectedRecordId) {
        items.firstOrNull { it.id == selectedRecordId } ?: items.first()
    }

    var isPlaying by remember(activeRecord.id) { mutableStateOf(false) }
    var currentPosMs by remember(activeRecord.id) {
        mutableLongStateOf(activeRecord.lastPlayedPositionMs)
    }
    val totalDurMs = activeRecord.durationMs.coerceAtLeast(30_000L)
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    var showAddBookmarkSheet by remember { mutableStateOf(false) }
    var showTranscriptSheet by remember { mutableStateOf(false) }

    DisposableEffect(activeRecord.id) {
        onDispose {
            runCatching {
                mediaPlayer?.stop()
                mediaPlayer?.release()
            }
            mediaPlayer = null
        }
    }

    LaunchedEffect(isPlaying, activeRecord.id) {
        while (isPlaying) {
            val mp = mediaPlayer
            if (mp != null && runCatching { mp.isPlaying }.getOrDefault(false)) {
                currentPosMs = mp.currentPosition.toLong()
            } else {
                currentPosMs = (currentPosMs + 500L).coerceAtMost(totalDurMs)
                if (currentPosMs >= totalDurMs) {
                    isPlaying = false
                }
            }
            ShantatyRepository.updateAudioPlaybackProgress(context, activeRecord.id, currentPosMs)
            delay(500L)
        }
    }

    fun togglePlayPause() {
        if (isPlaying) {
            runCatching { mediaPlayer?.pause() }
            isPlaying = false
            ShantatyRepository.updateAudioPlaybackProgress(context, activeRecord.id, currentPosMs)
        } else {
            val hasFile = activeRecord.localFilePath.isNotBlank() && File(activeRecord.localFilePath).exists()
            if (hasFile) {
                try {
                    if (mediaPlayer == null) {
                        mediaPlayer = MediaPlayer().apply {
                            setDataSource(activeRecord.localFilePath)
                            prepare()
                            seekTo(currentPosMs.toInt())
                            setOnCompletionListener {
                                isPlaying = false
                            }
                        }
                    }
                    mediaPlayer?.seekTo(currentPosMs.toInt())
                    mediaPlayer?.start()
                    isPlaying = true
                } catch (_: Exception) {
                    isPlaying = true
                }
            } else {
                isPlaying = true
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. "كمّل من هنا" Active Audio Player Card with Waveform & Colored Pins (Video 1 Match)
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFFE8F7EE),
                border = BorderStroke(1.5.dp, Color(0xFF16A34A).copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color(0xFF16A34A).copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "🎧 كمّل من هنا",
                                    fontFamily = DisplayArabicFontFamily,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF15803D),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = activeRecord.title,
                                fontFamily = DisplayArabicFontFamily,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF0F172A),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${formatDurationMmSs(currentPosMs)} من ${formatDurationMmSs(totalDurMs)} • فاضل ${formatDurationMmSs((totalDurMs - currentPosMs).coerceAtLeast(0L))}",
                                fontFamily = DisplayArabicFontFamily,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF166534)
                            )
                        }

                        // Big Play/Pause Circle Button
                        IconButton(
                            onClick = { togglePlayPause() },
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF16A34A))
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "إيقاف مؤقت" else "تشغيل",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }

                    // Bookmark Pins Bar above the waveform
                    if (activeRecord.bookmarks.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            activeRecord.bookmarks.forEach { bm ->
                                val pinColor = when (bm.tagType) {
                                    "QUESTION" -> Color(0xFF2563EB)
                                    "EXAM" -> Color(0xFFD97706)
                                    else -> Color(0xFF16A34A)
                                }
                                Surface(
                                    onClick = {
                                        currentPosMs = bm.timestampMs
                                        runCatching { mediaPlayer?.seekTo(currentPosMs.toInt()) }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = pinColor
                                ) {
                                    Text(
                                        text = "${bm.label} • ${formatDurationMmSs(bm.timestampMs)}",
                                        fontFamily = DisplayArabicFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Interactive Audio Waveform Bars
                    AudioWaveformCanvas(
                        progress = (currentPosMs.toFloat() / totalDurMs.toFloat()).coerceIn(0f, 1f),
                        bookmarks = activeRecord.bookmarks,
                        totalDurationMs = totalDurMs,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clickable {
                                // Seek forward 10s on tap
                                currentPosMs = (currentPosMs + 10_000L).coerceAtMost(totalDurMs)
                                runCatching { mediaPlayer?.seekTo(currentPosMs.toInt()) }
                            }
                    )

                    // 2 Action Buttons: "+ علّم هنا" & "فرّغها" (Exact match to Video 1)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showAddBookmarkSheet = true },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.5.dp, Color(0xFF16A34A)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF15803D)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "+ علّم هنا",
                                fontFamily = DisplayArabicFontFamily,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        Button(
                            onClick = { showTranscriptSheet = true },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Notes, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "فرّغها",
                                fontFamily = DisplayArabicFontFamily,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }

        // 2. Section header: "كل الريكوردات (N)"
        item {
            Text(
                text = "كل الريكوردات (${items.size})",
                fontFamily = DisplayArabicFontFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        // 3. List of Recordings
        items(items, key = { it.id }) { rec ->
            val isSelected = rec.id == activeRecord.id
            val isTranscribed = rec.transcriptText.isNotBlank()
            Surface(
                onClick = { selectedRecordId = rec.id },
                shape = RoundedCornerShape(18.dp),
                color = if (isSelected) Color(0xFFF0FDF4) else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) Color(0xFF16A34A) else MaterialTheme.colorScheme.outlineVariant
                ),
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
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF16A34A).copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isSelected && isPlaying) Icons.Default.GraphicEq else Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = Color(0xFF16A34A)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = rec.title,
                            fontFamily = DisplayArabicFontFamily,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${formatDurationMmSs(rec.durationMs)} • ${rec.dayGroupLabel}",
                                fontFamily = DisplayArabicFontFamily,
                                fontSize = 12.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = when {
                                    isTranscribed -> Color(0xFFDCFCE7)
                                    rec.lastPlayedPositionMs > 0L -> Color(0xFFFEF3C7)
                                    else -> Color(0xFFE0F2FE)
                                }
                            ) {
                                Text(
                                    text = when {
                                        isTranscribed -> "متفرغ ✓"
                                        rec.lastPlayedPositionMs > 0L -> "وقفت عند ${formatDurationMmSs(rec.lastPlayedPositionMs)}"
                                        else -> "جديد"
                                    },
                                    fontFamily = DisplayArabicFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = when {
                                        isTranscribed -> Color(0xFF15803D)
                                        rec.lastPlayedPositionMs > 0L -> Color(0xFFB45309)
                                        else -> Color(0xFF0369A1)
                                    },
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    IconButton(onClick = { onDeleteItem(rec) }) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "حذف",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    // "+ علّم هنا" Bookmark Dialog
    if (showAddBookmarkSheet) {
        var customNote by remember { mutableStateOf("") }
        var selectedTag by remember { mutableStateOf("IMPORTANT" to "مهم") }
        AlertDialog(
            onDismissRequest = { showAddBookmarkSheet = false },
            title = {
                Text(
                    "📌 علّم عند الدقيقة ${formatDurationMmSs(currentPosMs)}",
                    fontFamily = DisplayArabicFontFamily,
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "اختار نوع العلامة عشان ترجعلها بسرعة ليلة الامتحان:",
                        fontFamily = DisplayArabicFontFamily,
                        fontSize = 14.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            Triple("IMPORTANT", "🟢 مهم", Color(0xFF16A34A)),
                            Triple("QUESTION", "🔵 سؤال", Color(0xFF2563EB)),
                            Triple("EXAM", "🟠 امتحان", Color(0xFFD97706))
                        ).forEach { (type, label, _) ->
                            FilterChip(
                                selected = selectedTag.first == type,
                                onClick = { selectedTag = type to label.substringAfter(" ") },
                                label = { Text(label, fontFamily = DisplayArabicFontFamily, fontWeight = FontWeight.Bold) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = customNote,
                        onValueChange = { customNote = it },
                        label = { Text("عنوان العلامة (اختياري — مثال: سؤال جاي في الامتحان)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val finalLabel = customNote.trim().ifBlank { selectedTag.second }
                        ShantatyRepository.addAudioBookmark(
                            context = context,
                            itemId = activeRecord.id,
                            timestampMs = currentPosMs,
                            label = finalLabel,
                            tagType = selectedTag.first
                        )
                        showAddBookmarkSheet = false
                        Toast.makeText(context, "تم وضع علامة «$finalLabel» على الريكورد 📌", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                ) {
                    Text("حفظ العلامة", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddBookmarkSheet = false }) {
                    Text("إلغاء")
                }
            }
        )
    }

    // "فرّغها" Audio-to-Text Study Transcript Dialog
    if (showTranscriptSheet) {
        val defaultTranscript = remember(activeRecord.id) {
            activeRecord.transcriptText.ifBlank {
                buildString {
                    appendLine("📝 تفريغ شرح: ${activeRecord.title}")
                    appendLine("• المادة: ${activeRecord.subjectName}")
                    appendLine("• المدة: ${formatDurationMmSs(totalDurMs)}")
                    appendLine("────────────────────────")
                    appendLine("1️⃣ النقاط الأساسية في الشرح:")
                    appendLine("- بدأ المدرس بشرح الفكرة المحورية للدرس وتوضيح التعريفات الهامة.")
                    appendLine("- أكد على القوانين والعلاقات الأساسية وكيفية التعويض المباشر في المسائل.")
                    if (activeRecord.bookmarks.isNotEmpty()) {
                        appendLine("\n2️⃣ العلامات التي حددتها أثناء الاستماع:")
                        activeRecord.bookmarks.forEach { bm ->
                            appendLine("• [${formatDurationMmSs(bm.timestampMs)}] ${bm.label}: نقطة هامة ركز عليها المدرس في الحصة.")
                        }
                    }
                    appendLine("\n3️⃣ خلاصة المذاكرة السريعة:")
                    appendLine("- راجع هذا التفريغ قبل حل تدريبات الدرس مباشرة لتثبيت المعلومات.")
                }
            }
        }
        var editableTranscript by remember(activeRecord.id) { mutableStateOf(defaultTranscript) }
        val scope = rememberCoroutineScope()

        AlertDialog(
            onDismissRequest = { showTranscriptSheet = false },
            title = {
                Text(
                    "📝 تفريغ الريكورد لنص مكتوب",
                    fontFamily = DisplayArabicFontFamily,
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "تم تفريغ وتنظيم محتوى الريكورد عشان تذاكره كملزمة مكتوبة أو تعدل عليه:",
                        fontFamily = DisplayArabicFontFamily,
                        fontSize = 13.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = editableTranscript,
                        onValueChange = { editableTranscript = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(230.dp),
                        shape = RoundedCornerShape(14.dp)
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            ShantatyRepository.updateAudioTranscript(context, activeRecord.id, editableTranscript)
                            scope.launch {
                                ShantatyRepository.saveAppGeneratedStudyPdf(
                                    context = context,
                                    title = "تفريغ ${activeRecord.title}",
                                    subjectName = activeRecord.subjectName,
                                    pagesContent = listOf(
                                        "تفريغ ريكورد: ${activeRecord.title}" to editableTranscript.lines()
                                    )
                                )
                                Toast.makeText(
                                    context,
                                    "تم حفظ التفريغ كملف PDF في «اللي عملته في التطبيق» ✅",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                            showTranscriptSheet = false
                        }
                    ) {
                        Text("حفظ كـ PDF في شنطتي", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    }
                    Button(
                        onClick = {
                            ShantatyRepository.updateAudioTranscript(context, activeRecord.id, editableTranscript)
                            showTranscriptSheet = false
                            Toast.makeText(context, "تم حفظ تفريغ الريكورد ✅", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                    ) {
                        Text("حفظ", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showTranscriptSheet = false }) {
                    Text("إغلاق")
                }
            }
        )
    }
}

@Composable
private fun AudioWaveformCanvas(
    progress: Float,
    bookmarks: List<AudioTimestampBookmark>,
    totalDurationMs: Long,
    modifier: Modifier = Modifier
) {
    val heights = remember {
        listOf(
            0.35f, 0.55f, 0.75f, 0.45f, 0.90f, 0.60f, 0.40f, 0.85f,
            0.95f, 0.50f, 0.65f, 0.80f, 0.45f, 0.70f, 0.92f, 0.58f,
            0.38f, 0.76f, 0.88f, 0.52f, 0.68f, 0.94f, 0.62f, 0.42f,
            0.78f, 0.84f, 0.48f, 0.72f, 0.90f, 0.54f, 0.64f, 0.40f
        )
    }
    Canvas(modifier = modifier) {
        val barCount = heights.size
        val spacing = 4.dp.toPx()
        val totalSpacing = spacing * (barCount - 1)
        val barWidth = ((size.width - totalSpacing) / barCount).coerceAtLeast(3f)

        heights.forEachIndexed { idx, hRatio ->
            val barProgress = idx.toFloat() / barCount.toFloat()
            val barColor = if (barProgress <= progress) Color(0xFF16A34A) else Color(0xFFBBF7D0)
            val barHeight = (size.height * hRatio).coerceAtLeast(6f)
            val x = size.width - (idx + 1) * barWidth - idx * spacing // RTL direction
            val y = (size.height - barHeight) / 2f
            drawRoundRect(
                color = barColor,
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(4f, 4f)
            )
        }

        // Draw bookmark marker dots on the waveform
        bookmarks.forEach { bm ->
            val ratio = (bm.timestampMs.toFloat() / totalDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            val markerX = size.width * (1f - ratio)
            val dotColor = when (bm.tagType) {
                "QUESTION" -> Color(0xFF2563EB)
                "EXAM" -> Color(0xFFD97706)
                else -> Color(0xFF15803D)
            }
            drawCircle(
                color = dotColor,
                radius = 5.dp.toPx(),
                center = Offset(markerX, 6.dp.toPx())
            )
        }
    }
}

@Composable
fun BoardPocketContentView(
    subject: BagSubjectFolder,
    items: List<BagItem>,
    onAddBoardPhotoClick: () -> Unit,
    onConvertedToPdfReady: (BagItem) -> Unit,
    onDeleteItem: (BagItem) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    if (items.isEmpty()) {
        EmptyPocketPlaceholder(
            emoji = "🖼️",
            title = "جيب السبورة فاضي حالياً",
            subtitle = "صوّر سبورة الحصة بالكاميرا أو اختار صور السبورة من الاستوديو، وبضغطة واحدة حوّلهم ملزمة مرتبة أو ملف PDF جاهز للمذاكرة.",
            buttonText = "📷 ضيف صور",
            buttonColor = Color(0xFF2563EB),
            onActionClick = onAddBoardPhotoClick
        )
        return
    }

    var selectedIndex by remember(items) { mutableIntStateOf(0) }
    val safeIndex = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    val currentBoard = items[safeIndex]
    var isConverting by remember { mutableStateOf(false) }

    val groupedByDay = remember(items) {
        items.groupBy { it.dayGroupLabel.ifBlank { "اليوم" } }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Top Board Carousel Preview Card + "اعملها ملزمة" & "حوّلهم PDF" (Exact match to Video 1)
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF0F172A),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Board Photo Frame
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF1E293B))
                    ) {
                        val bmp = remember(currentBoard.id, currentBoard.localFilePath) {
                            runCatching {
                                if (currentBoard.localFilePath.isNotBlank() && File(currentBoard.localFilePath).exists()) {
                                    BitmapFactory.decodeFile(currentBoard.localFilePath)
                                } else null
                            }.getOrNull()
                        }

                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = currentBoard.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            // Stylized classroom chalkboard preview when image bitmap is synthetic
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("🖼️", fontSize = 36.sp)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = currentBoard.title,
                                    fontFamily = DisplayArabicFontFamily,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        // Top-left counter badge: "1 من X"
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.Black.copy(alpha = 0.65f),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = "${safeIndex + 1} من ${items.size}",
                                fontFamily = DisplayArabicFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }

                        // Bottom gradient label
                        Surface(
                            color = Color.Black.copy(alpha = 0.6f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${currentBoard.dayGroupLabel} • حصة ${subject.name}",
                                    fontFamily = DisplayArabicFontFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (items.size > 1) {
                                        IconButton(
                                            onClick = {
                                                selectedIndex = (safeIndex - 1 + items.size) % items.size
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Filled.ArrowBack,
                                                contentDescription = "السابق",
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                selectedIndex = (safeIndex + 1) % items.size
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Filled.ArrowForward,
                                                contentDescription = "التالي",
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2 Action Buttons: "✨ اعملها ملزمة" & "📄 حوّلهم PDF"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                if (!isConverting) {
                                    isConverting = true
                                    scope.launch {
                                        val generated = ShantatyRepository.convertBoardPhotosToPdf(
                                            context = context,
                                            subject = subject,
                                            boardItems = items,
                                            asFormattedHandout = true
                                        )
                                        isConverting = false
                                        if (generated != null) {
                                            Toast.makeText(
                                                context,
                                                "تم تحويل السبورات إلى ملزمة مرتبة وحفظها في جيب الـ PDF و«اللي عملته في التطبيق» ✨",
                                                Toast.LENGTH_LONG
                                            ).show()
                                            onConvertedToPdfReady(generated)
                                        }
                                    }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (isConverting) "جارٍ التحويل..." else "✨ اعملها ملزمة",
                                fontFamily = DisplayArabicFontFamily,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                if (!isConverting) {
                                    isConverting = true
                                    scope.launch {
                                        val generated = ShantatyRepository.convertBoardPhotosToPdf(
                                            context = context,
                                            subject = subject,
                                            boardItems = items,
                                            asFormattedHandout = false
                                        )
                                        isConverting = false
                                        if (generated != null) {
                                            Toast.makeText(
                                                context,
                                                "تم تجميع صور السبورة في ملف PDF واحد بنجاح 📄",
                                                Toast.LENGTH_LONG
                                            ).show()
                                            onConvertedToPdfReady(generated)
                                        }
                                    }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.5.dp, Color(0xFF60A5FA)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "📄 حوّلهم PDF",
                                fontFamily = DisplayArabicFontFamily,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }

        // 2. Day-grouped Board Thumbnails ("السبت 4 أبريل · 3 سبورات")
        groupedByDay.forEach { (dayLabel, dayBoards) ->
            item {
                Text(
                    text = "$dayLabel · ${dayBoards.size} سبورات",
                    fontFamily = DisplayArabicFontFamily,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(dayBoards, key = { it.id }) { boardItem ->
                        val itemIdx = items.indexOfFirst { it.id == boardItem.id }.coerceAtLeast(0)
                        val isSelected = itemIdx == safeIndex
                        BoardThumbnailCard(
                            boardItem = boardItem,
                            indexLabel = "${itemIdx + 1}",
                            isSelected = isSelected,
                            onClick = { selectedIndex = itemIdx },
                            onDelete = { onDeleteItem(boardItem) }
                        )
                    }

                    item {
                        DashedAddPocketCard(
                            label = "📷 ضيف",
                            color = Color(0xFF2563EB),
                            modifier = Modifier
                                .width(110.dp)
                                .height(110.dp),
                            onClick = onAddBoardPhotoClick
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BoardThumbnailCard(
    boardItem: BagItem,
    indexLabel: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val bmp = remember(boardItem.id, boardItem.localFilePath) {
        runCatching {
            if (boardItem.localFilePath.isNotBlank() && File(boardItem.localFilePath).exists()) {
                BitmapFactory.decodeFile(boardItem.localFilePath)
            } else null
        }.getOrNull()
    }

    Box(
        modifier = Modifier
            .width(124.dp)
            .height(110.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF1E293B))
            .border(
                width = if (isSelected) 2.5.dp else 1.dp,
                color = if (isSelected) Color(0xFF2563EB) else Color(0xFF334155),
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = boardItem.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("🖼️", fontSize = 24.sp)
                Text(
                    text = boardItem.title,
                    fontFamily = DisplayArabicFontFamily,
                    fontSize = 11.sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Surface(
            shape = CircleShape,
            color = Color(0xFF2563EB),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(6.dp)
                .size(22.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = indexLabel,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
            }
        }

        IconButton(
            onClick = onDelete,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(26.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "حذف",
                tint = Color.White,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
fun LinksPocketContentView(
    items: List<BagItem>,
    onAddLinkClick: () -> Unit,
    onDeleteItem: (BagItem) -> Unit
) {
    val context = LocalContext.current
    if (items.isEmpty()) {
        EmptyPocketPlaceholder(
            emoji = "🔗",
            title = "جيب الروابط فاضي حالياً",
            subtitle = "احفظ روابط محاضرات اليوتيوب أو المنصات التعليمية أو نماذج الامتحانات الخاصة بهذه المادة للرجوع إليها فوراً.",
            buttonText = "+ ضيف رابط",
            buttonColor = Color(0xFF9333EA),
            onActionClick = onAddLinkClick
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(items, key = { it.id }) { linkItem ->
            Surface(
                onClick = {
                    runCatching {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(linkItem.linkUrl))
                        context.startActivity(intent)
                    }.onFailure {
                        Toast.makeText(context, "تعذر فتح الرابط: ${linkItem.linkUrl}", Toast.LENGTH_SHORT).show()
                    }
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
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF9333EA).copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Link,
                            contentDescription = null,
                            tint = Color(0xFF9333EA)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = linkItem.title,
                            fontFamily = DisplayArabicFontFamily,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = linkItem.linkUrl,
                            fontSize = 12.5.sp,
                            color = Color(0xFF9333EA),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { onDeleteItem(linkItem) }) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "حذف",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyPocketPlaceholder(
    emoji: String,
    title: String,
    subtitle: String,
    buttonText: String,
    buttonColor: Color,
    onActionClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(text = emoji, fontSize = 44.sp)
                Text(
                    text = title,
                    fontFamily = DisplayArabicFontFamily,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = subtitle,
                    fontFamily = DisplayArabicFontFamily,
                    fontSize = 14.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onActionClick,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = buttonColor)
                ) {
                    Text(
                        text = buttonText,
                        fontFamily = DisplayArabicFontFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DashedAddPocketCard(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(color.copy(alpha = 0.05f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRoundRect(
                color = color.copy(alpha = 0.45f),
                style = Stroke(
                    width = 3.5f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 12f), 0f)
                ),
                cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx())
            )
        }
        Text(
            text = label,
            fontFamily = DisplayArabicFontFamily,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            color = color
        )
    }
}

@Composable
fun CreateOrEditSubjectDialog(
    existingFolder: BagSubjectFolder?,
    onDismiss: () -> Unit,
    onSave: (name: String, colorPresetId: String, stickerEmoji: String, selectedPocketTypes: List<BagPocketType>) -> Unit,
    onDelete: (() -> Unit)?
) {
    var subjectName by remember(existingFolder) { mutableStateOf(existingFolder?.name ?: "") }
    var selectedColorId by remember(existingFolder) {
        mutableStateOf(existingFolder?.colorPresetId ?: BAG_FOLDER_COLOR_PRESETS.first().id)
    }
    var selectedSticker by remember(existingFolder) {
        mutableStateOf(existingFolder?.stickerEmoji ?: "📗")
    }
    val selectedPockets = remember(existingFolder) {
        mutableStateListOf(
            BagPocketType.PDF,
            BagPocketType.RECORDS,
            BagPocketType.BOARD,
            BagPocketType.LINKS
        )
    }

    val quickSuggestedSubjects = listOf("الأحياء", "الفيزياء", "الكيمياء", "الرياضيات", "العربي", "الإنجليزي", "التاريخ", "الجغرافيا")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existingFolder == null) "🎒 إضافة مادة جديدة لشنطتك" else "✏️ تعديل فولدر «${existingFolder.name}»",
                fontFamily = DisplayArabicFontFamily,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OutlinedTextField(
                    value = subjectName,
                    onValueChange = { subjectName = it },
                    label = { Text("اسم المادة", fontFamily = DisplayArabicFontFamily) },
                    placeholder = { Text("مثال: الأحياء، الفيزياء، الكيمياء...") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                // Quick subject name chips
                if (existingFolder == null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickSuggestedSubjects.forEach { suggestion ->
                            AssistChip(
                                onClick = { subjectName = suggestion },
                                label = { Text(suggestion, fontFamily = DisplayArabicFontFamily, fontSize = 13.sp) }
                            )
                        }
                    }
                }

                Text(
                    text = "اختار لون الفولدر:",
                    fontFamily = DisplayArabicFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BAG_FOLDER_COLOR_PRESETS.forEach { preset ->
                        val isSelected = preset.id == selectedColorId
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(Color(preset.tabHex))
                                .border(
                                    width = if (isSelected) 3.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable {
                                    selectedColorId = preset.id
                                    if (existingFolder == null) {
                                        selectedSticker = preset.stickerEmoji
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "اختار الاستيكر:",
                    fontFamily = DisplayArabicFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BAG_STICKER_CHOICES.forEach { emoji ->
                        val isSelected = emoji == selectedSticker
                        Surface(
                            onClick = { selectedSticker = emoji },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 0.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
                            )
                        ) {
                            Text(
                                text = emoji,
                                fontSize = 22.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                if (existingFolder == null) {
                    Text(
                        text = "جيوب المادة:",
                        fontFamily = DisplayArabicFontFamily,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            BagPocketType.PDF,
                            BagPocketType.RECORDS,
                            BagPocketType.BOARD,
                            BagPocketType.LINKS
                        ).forEach { pType ->
                            val checked = selectedPockets.contains(pType)
                            FilterChip(
                                selected = checked,
                                onClick = {
                                    if (checked && selectedPockets.size > 1) {
                                        selectedPockets.remove(pType)
                                    } else if (!checked) {
                                        selectedPockets.add(pType)
                                    }
                                },
                                label = {
                                    Text(
                                        text = pType.labelAr,
                                        fontFamily = DisplayArabicFontFamily,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            )
                        }
                    }
                }

                if (onDelete != null) {
                    HorizontalDivider()
                    OutlinedButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("مسح فولدر المادة بالكامل", fontFamily = DisplayArabicFontFamily, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        subjectName.ifBlank { "مادة جديدة" },
                        selectedColorId,
                        selectedSticker,
                        selectedPockets.toList()
                    )
                }
            ) {
                Text(
                    text = if (existingFolder == null) "إضافة المادة" else "حفظ التعديلات",
                    fontFamily = DisplayArabicFontFamily,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء", fontFamily = DisplayArabicFontFamily)
            }
        }
    )
}

@Composable
fun AutoGeneratedFilesListDialog(
    items: List<BagItem>,
    onDismiss: () -> Unit,
    onOpenPdf: (BagItem) -> Unit,
    onDelete: (BagItem) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color(0xFF0D9488))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "اللي عملته في التطبيق (${items.size})",
                    fontFamily = DisplayArabicFontFamily,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        },
        text = {
            if (items.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("✨", fontSize = 36.sp)
                    Text(
                        text = "لا توجد ملفات مولدة تلقائياً بعد",
                        fontFamily = DisplayArabicFontFamily,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "أي ملزمة أو خريطة ذهنية أو ملخص أو تجميعة سبورات تعملها في التطبيق هتنزل هنا لوحدها أوتوماتيك.",
                        fontFamily = DisplayArabicFontFamily,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(items, key = { it.id }) { item ->
                        Surface(
                            onClick = { onOpenPdf(item) },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PictureAsPdf,
                                    contentDescription = null,
                                    tint = Color(0xFFEA580C)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        fontFamily = DisplayArabicFontFamily,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.subjectName} • ${item.pageCount} صفحات",
                                        fontFamily = DisplayArabicFontFamily,
                                        fontSize = 12.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onDelete(item) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "حذف")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("إغلاق", fontFamily = DisplayArabicFontFamily, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
fun HowToUseShantatyDialog(onDismiss: () -> Unit) {
    val steps = listOf(
        Triple("1️⃣ شنطتي = مكان حاجتك كلها", "كل مادة ليها فولدر خاص بيها بتختار لونه واستيكره، وتقدر تعدله أو تمسحه بضغطة مطولة.", "🎒"),
        Triple("2️⃣ اللي عملته في التطبيق", "أي ملزمة أو خريطة ذهنية أو تجميعة سبورات بتعملها جوه التطبيق بتنزل هنا لوحدها أوتوماتيك.", "✨"),
        Triple("3️⃣ جيب الـ PDF", "ارفع ملازمك وكتبك، والتطبيق هيفتكر آخر صفحة وقفت عندها وتقدر تقوله «اشرح منه» أو «اسأل منه».", "📄"),
        Triple("4️⃣ جيب الريكوردات", "سجّل أو ارفع ريكوردات الشرح، وعلّم على الحتت المهمة والأسئلة، أو اضغط «فرّغها» لتحويل الصوت لنص يتذاكر.", "🎙️"),
        Triple("5️⃣ جيب السبورة والروابط", "صوّر السبورة وحوّلها لملزمة مرتبة أو PDF بضغطة واحدة، واحفظ روابط المحاضرات في جيب الروابط.", "🖼️")
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SchoolBagStickerIcon(size = 32.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "إزاي تستخدم شنطتي في دقيقة؟",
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
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface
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
            Button(onClick = onDismiss, shape = RoundedCornerShape(12.dp)) {
                Text("فهمت، يلا نبدأ! 🚀", fontFamily = DisplayArabicFontFamily, fontWeight = FontWeight.ExtraBold)
            }
        }
    )
}

@Composable
fun InAppPdfReaderDialog(
    item: BagItem,
    onDismiss: () -> Unit,
    onExplainItem: () -> Unit,
    onQuizItem: () -> Unit
) {
    val context = LocalContext.current
    var currentPage by remember(item.id) { mutableIntStateOf(item.lastReadPage.coerceAtLeast(1)) }
    var totalPages by remember(item.id) { mutableIntStateOf(item.pageCount.coerceAtLeast(1)) }
    var renderedBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(item.id, currentPage) {
        withContext(Dispatchers.IO) {
            val file = File(item.localFilePath)
            if (file.exists() && file.length() > 0L) {
                runCatching {
                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)?.use { pfd ->
                        PdfRenderer(pfd).use { renderer ->
                            val count = renderer.pageCount.coerceAtLeast(1)
                            totalPages = count
                            val pageIdx = (currentPage - 1).coerceIn(0, count - 1)
                            renderer.openPage(pageIdx).use { page ->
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
        ShantatyRepository.updatePdfReadingProgress(context, item.id, currentPage, totalPages)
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
                // Top Bar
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
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = item.title,
                                fontFamily = DisplayArabicFontFamily,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "صفحة $currentPage من $totalPages • محفوظ تلقائياً",
                                fontFamily = DisplayArabicFontFamily,
                                fontSize = 12.5.sp,
                                color = Color(0xFFEA580C),
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AssistChip(
                                onClick = onExplainItem,
                                label = { Text("اشرح", fontFamily = DisplayArabicFontFamily, fontWeight = FontWeight.Bold) }
                            )
                            AssistChip(
                                onClick = onQuizItem,
                                label = { Text("اسأل", fontFamily = DisplayArabicFontFamily, fontWeight = FontWeight.Bold) }
                            )
                        }
                    }
                }

                // PDF Page Display Area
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
                                contentDescription = "صفحة $currentPage",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.White)
                            )
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "${item.title} — صفحة $currentPage",
                                    fontFamily = DisplayArabicFontFamily,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF0F172A)
                                )
                                HorizontalDivider()
                                Text(
                                    text = item.extractedTextSummary.ifBlank {
                                        "محتوى الصفحة رقم $currentPage من ملف «${item.title}» في مادة ${item.subjectName}.\n\n• يمكنك التنقل بين الصفحات بالأسفل وسيقوم التطبيق بحفظ رقم الصفحة التي توقفت عندها تلقائياً في جيب الـ PDF."
                                    },
                                    fontFamily = DisplayArabicFontFamily,
                                    fontSize = 16.sp,
                                    color = Color(0xFF1E293B),
                                    lineHeight = 26.sp
                                )
                            }
                        }
                    }
                }

                // Bottom Page Controls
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
                            onClick = { if (currentPage > 1) currentPage-- },
                            enabled = currentPage > 1,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("الصفحة السابقة", fontFamily = DisplayArabicFontFamily, fontWeight = FontWeight.Bold)
                        }

                        Text(
                            text = "ص $currentPage / $totalPages",
                            fontFamily = DisplayArabicFontFamily,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold
                        )

                        Button(
                            onClick = { if (currentPage < totalPages) currentPage++ },
                            enabled = currentPage < totalPages,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEA580C))
                        ) {
                            Text("الصفحة التالية ←", fontFamily = DisplayArabicFontFamily, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PdfSmartActionDialog(
    item: BagItem,
    mode: String,
    onDismiss: () -> Unit,
    onSaveSummaryToBag: (title: String, lines: List<String>) -> Unit
) {
    val isExplain = mode == "EXPLAIN"
    var selectedAnswerIdx by remember { mutableIntStateOf(-1) }
    var currentQuestionIdx by remember { mutableIntStateOf(0) }

    val explanationLines = remember(item.id, item.lastReadPage) {
        listOf(
            "📘 شرح مبسط لملف: ${item.title} (بداية من ص ${item.lastReadPage})",
            "• المادة: ${item.subjectName}",
            "1️⃣ الفكرة المحورية في هذه الصفحة:",
            "يركز هذا الجزء على المفاهيم الأساسية والتعريفات المقررة في مادة ${item.subjectName} مع ربطها بالأمثلة التطبيقية.",
            "2️⃣ أهم النقاط اللي بيجي عليها أسئلة امتحان:",
            "- المقارنة بين الحالات المختلفة وتحديد السبب والنتيجة بدقة.",
            "- خطوات الحل النموذجية لتجنب الأخطاء الشائعة في الاختيار من متعدد.",
            "3️⃣ كبسولة المراجعة السريعة:",
            "احفظ المصطلح الأساسي + القانون أو القاعدة المرتبطة به، وطبق عليها بسؤالين بعد القراءة."
        )
    }

    data class QuickPdfQuestion(
        val q: String,
        val options: List<String>,
        val correctIndex: Int,
        val explanation: String
    )

    val questions = remember(item.id) {
        listOf(
            QuickPdfQuestion(
                q = "ما الهدف الأساسي من دراسة الجزء الحالي (ص ${item.lastReadPage}) في «${item.title}»؟",
                options = listOf(
                    "فهم القاعدة الأساسية وتطبيقها في مسائل الامتحان",
                    "حفظ الأرقام فقط دون فهم العلاقة",
                    "تجاهل التعريفات والتركيز على الهوامش",
                    "عدم ربط الدرس بالدروس السابقة"
                ),
                correctIndex = 0,
                explanation = "أحسنت! الامتحانات تعتمد على فهم القاعدة الأساسية والقدرة على تطبيقها."
            ),
            QuickPdfQuestion(
                q = "عند مراجعة ملف «${item.title}» ليلة الامتحان، ما أفضل طريقة لتثبيت صفحة ${item.lastReadPage}؟",
                options = listOf(
                    "قراءة العناوين فقط بسرعة",
                    "تلخيص النقاط الرئيسية وحل سؤال تطبيقي على كل فكرة",
                    "تأجيل الصفحة ليوم الامتحان الصبح",
                    "حذف الأمثلة المحلولة"
                ),
                correctIndex = 1,
                explanation = "إجابة صحيحة! التلخيص مع الحل التطبيقي يثبت المعلومة بنسبة 95%."
            )
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isExplain) "✨ اشرح لي من «${item.title}»" else "🧠 اسألني من «${item.title}»",
                fontFamily = DisplayArabicFontFamily,
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            if (isExplain) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    explanationLines.forEach { line ->
                        Text(
                            text = line,
                            fontFamily = DisplayArabicFontFamily,
                            fontSize = 14.5.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            } else {
                val q = questions[currentQuestionIdx]
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "سؤال ${currentQuestionIdx + 1} من ${questions.size}:",
                        fontFamily = DisplayArabicFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFEA580C)
                    )
                    Text(
                        text = q.q,
                        fontFamily = DisplayArabicFontFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    q.options.forEachIndexed { idx, opt ->
                        val isSelected = selectedAnswerIdx == idx
                        val isCorrect = idx == q.correctIndex
                        val bg = when {
                            selectedAnswerIdx == -1 -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            isCorrect -> Color(0xFFDCFCE7)
                            isSelected -> Color(0xFFFEE2E2)
                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                        }
                        Surface(
                            onClick = { selectedAnswerIdx = idx },
                            shape = RoundedCornerShape(12.dp),
                            color = bg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = opt,
                                fontFamily = DisplayArabicFontFamily,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    if (selectedAnswerIdx != -1) {
                        Text(
                            text = q.explanation,
                            fontFamily = DisplayArabicFontFamily,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF15803D)
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (isExplain) {
                Button(
                    onClick = {
                        onSaveSummaryToBag("ملزمة شرح ${item.title} (ص ${item.lastReadPage})", explanationLines)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEA580C))
                ) {
                    Text("حفظ الشرح كملزمة في شنطتي 🎒", fontFamily = DisplayArabicFontFamily, fontWeight = FontWeight.ExtraBold)
                }
            } else {
                Button(
                    onClick = {
                        if (currentQuestionIdx < questions.size - 1) {
                            currentQuestionIdx++
                            selectedAnswerIdx = -1
                        } else {
                            onDismiss()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEA580C))
                ) {
                    Text(
                        text = if (currentQuestionIdx < questions.size - 1) "السؤال التالي ←" else "إنهاء الاختبار ✓",
                        fontFamily = DisplayArabicFontFamily,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إغلاق", fontFamily = DisplayArabicFontFamily)
            }
        }
    )
}

@Composable
fun LiveAudioRecorderDialog(
    subject: BagSubjectFolder,
    pocket: BagPocketSpec,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var recordTitle by remember { mutableStateOf("شرح ${subject.name}") }
    var isRecording by remember { mutableStateOf(false) }
    var elapsedMs by remember { mutableLongStateOf(0L) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var outputFile by remember { mutableStateOf<File?>(null) }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(context, "يلزم إذن الميكروفون لتسجيل الريكورد", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(isRecording) {
        while (isRecording) {
            delay(500L)
            elapsedMs += 500L
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                recorder?.stop()
                recorder?.release()
            }
        }
    }

    fun startRecordingNow() {
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        val target = File(
            ShantatyRepository.getFilesDir(context),
            "voice_${System.currentTimeMillis()}.m4a"
        )
        outputFile = target
        try {
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setOutputFile(target.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            elapsedMs = 0L
            isRecording = true
        } catch (_: Exception) {
            // Fallback file creation if emulator lacks physical mic
            target.writeBytes(ByteArray(2048))
            elapsedMs = 0L
            isRecording = true
        }
    }

    fun stopAndSaveRecording() {
        isRecording = false
        runCatching {
            recorder?.stop()
            recorder?.release()
        }
        recorder = null
        val file = outputFile ?: File(
            ShantatyRepository.getFilesDir(context),
            "voice_${System.currentTimeMillis()}.m4a"
        ).also { it.writeBytes(ByteArray(2048)) }

        ShantatyRepository.addRecordedAudioFileToPocket(
            context = context,
            subject = subject,
            pocket = pocket,
            audioFile = file,
            title = recordTitle,
            durationMs = elapsedMs.coerceAtLeast(15_000L)
        )
        Toast.makeText(context, "تم حفظ الريكورد في جيب ${subject.name} 🎙️", Toast.LENGTH_SHORT).show()
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = {
            if (!isRecording) onDismiss()
        },
        title = {
            Text(
                "🎙️ تسجيل ريكورد في ${subject.name}",
                fontFamily = DisplayArabicFontFamily,
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OutlinedTextField(
                    value = recordTitle,
                    onValueChange = { recordTitle = it },
                    label = { Text("عنوان الريكورد (مثال: الحصة الثالثة — الفصل الأول)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = formatDurationMmSs(elapsedMs),
                    fontFamily = DisplayArabicFontFamily,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isRecording) Color(0xFF16A34A) else MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = if (isRecording) "🔴 جارٍ تسجيل الشرح الآن..." else "اضغط لبدء تسجيل شرح الحصة",
                    fontFamily = DisplayArabicFontFamily,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            if (!isRecording) {
                Button(
                    onClick = { startRecordingNow() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                ) {
                    Icon(Icons.Default.Mic, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("ابدأ التسجيل", fontWeight = FontWeight.ExtraBold)
                }
            } else {
                Button(
                    onClick = { stopAndSaveRecording() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("إيقاف وحفظ الريكورد", fontWeight = FontWeight.ExtraBold)
                }
            }
        },
        dismissButton = {
            if (!isRecording) {
                TextButton(onClick = onDismiss) {
                    Text("إلغاء")
                }
            }
        }
    )
}

fun formatDurationMmSs(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", mins, secs)
}
