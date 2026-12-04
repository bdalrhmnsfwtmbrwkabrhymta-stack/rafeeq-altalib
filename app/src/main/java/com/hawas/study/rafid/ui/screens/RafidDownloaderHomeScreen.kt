package com.hawas.study.rafid.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ui.theme.ReadexProFontFamily
import com.hawas.study.rafid.models.RafidActivityFilter
import com.hawas.study.rafid.models.RafidConfigState
import com.hawas.study.rafid.models.RafidDownloadEntity
import com.hawas.study.rafid.models.RafidDownloadStatus
import com.hawas.study.rafid.models.RafidFormatUtils
import com.hawas.study.rafid.ui.components.RafidLogoEmblem
import com.hawas.study.rafid.ui.components.StackedHeroCardContainer
import com.hawas.study.rafid.ui.theme.LocalRafidIsEnglish
import com.hawas.study.rafid.ui.theme.LocalRafidPalette
import kotlin.math.abs

@Composable
fun RafidDownloaderHomeScreen(
    downloads: List<RafidDownloadEntity>,
    config: RafidConfigState,
    showSearchBar: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onBackToApp: () -> Unit,
    onToggleDarkMode: () -> Unit,
    onOpenLanguageSheet: () -> Unit = {},
    onOpenNewDownloadSheet: (String?) -> Unit,
    onOpenClipboardAction: () -> Unit,
    onInspectClipboardUrl: () -> String = { "" },
    onQuickDownloadYoutube: (rawUrl: String, audioOnly: Boolean) -> Unit = { _, _ -> },
    onAnalyzeDirectUrl: (String) -> Unit = {},
    onOpenPlaylists: () -> Unit,
    onOpenQueues: () -> Unit,
    onOpenProtection: () -> Unit,
    onOpenBrowser: () -> Unit,
    onPauseDownload: (String) -> Unit,
    onResumeDownload: (String) -> Unit,
    onDeleteDownload: (String) -> Unit,
    onOpenCompletedFile: (RafidDownloadEntity) -> Unit,
    onShareCompletedFile: (RafidDownloadEntity) -> Unit = {},
    onShareAudioFile: (RafidDownloadEntity) -> Unit = {},
    onShowItemInfo: (RafidDownloadEntity) -> Unit,
    onClearCompleted: () -> Unit
) {
    val palette = LocalRafidPalette.current
    val isEnglish = LocalRafidIsEnglish.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var selectedFilter by remember { mutableStateOf(RafidActivityFilter.ALL) }
    var fastYoutubeUrl by remember { mutableStateOf("") }

    val activeDownload = remember(downloads) {
        downloads.firstOrNull {
            it.status == RafidDownloadStatus.DOWNLOADING.name || it.status == RafidDownloadStatus.MUXING.name
        }
    }
    val totalActiveSpeed = remember(downloads) {
        downloads.filter { it.status == RafidDownloadStatus.DOWNLOADING.name }
            .sumOf { it.speedBytesPerSec }
    }

    val filteredDownloads = remember(downloads, selectedFilter, searchQuery) {
        downloads.filter { item ->
            val matchesFilter = when (selectedFilter) {
                RafidActivityFilter.ALL -> true
                RafidActivityFilter.ACTIVE -> item.status in setOf(
                    RafidDownloadStatus.DOWNLOADING.name,
                    RafidDownloadStatus.MUXING.name,
                    RafidDownloadStatus.PAUSED.name
                )
                RafidActivityFilter.COMPLETED -> item.status == RafidDownloadStatus.COMPLETED.name
                RafidActivityFilter.QUEUED -> item.status == RafidDownloadStatus.QUEUED.name
            }
            val matchesQuery = searchQuery.isBlank() ||
                item.title.contains(searchQuery, ignoreCase = true) ||
                item.sourceDomain.contains(searchQuery, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .testTag("rafid_home_screen"),
        contentPadding = PaddingValues(
            start = 18.dp,
            end = 18.dp,
            top = 10.dp,
            bottom = 100.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Clean Top Header Bar (without side translate button; smooth Dark/Light toggle)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onBackToApp,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("rafid_back_to_app")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (isEnglish) "Back to Mutaallim" else "العودة لتطبيق مُتعلِّم",
                            tint = palette.textPrimary
                        )
                    }

                    RafidLogoEmblem(size = 48.dp)

                    Column {
                        Text(
                            text = if (isEnglish) "Al-Risalah" else "الرسالة",
                            fontFamily = ReadexProFontFamily,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                            modifier = Modifier.testTag("rafid_brand_title")
                        )
                        Text(
                            text = if (activeDownload != null) {
                                if (totalActiveSpeed > 0L) {
                                    "${RafidFormatUtils.formatSpeed(totalActiveSpeed, isEnglish)} " +
                                        if (isEnglish) "now" else "الآن"
                                } else {
                                    if (isEnglish) "Processing media..." else "جاري التجهيز والدمج..."
                                }
                            } else {
                                if (isEnglish) "No active downloads" else "لا تحميل جارٍ الآن"
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (activeDownload != null) palette.heroBlue else palette.textSecondary
                        )
                    }
                }

                Surface(
                    onClick = onToggleDarkMode,
                    shape = CircleShape,
                    color = palette.surfaceVariant,
                    border = BorderStroke(1.dp, palette.borderSubtle),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("rafid_btn_dark_mode")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        AnimatedContent(
                            targetState = palette.isDark,
                            transitionSpec = {
                                (fadeIn(tween(240)) + scaleIn(initialScale = 0.8f)) togetherWith
                                    (fadeOut(tween(180)) + scaleOut(targetScale = 0.8f))
                            },
                            label = "rafidThemeIcon"
                        ) { dark ->
                            Icon(
                                imageVector = if (dark) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                contentDescription = if (isEnglish) "Toggle Dark/Light Mode" else "تبديل الوضع الليلي والنهاري",
                                tint = palette.textPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }

        // 2. Clean Welcome Headline
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (isEnglish) {
                        "Welcome, what enters your phone stays with you"
                    } else {
                        "أَهلاً بك، ما يدخل هاتفك يبقى معك"
                    },
                    fontFamily = ReadexProFontFamily,
                    fontSize = 25.sp,
                    lineHeight = 35.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    modifier = Modifier.testTag("rafid_welcome_title")
                )
                Text(
                    text = if (isEnglish) {
                        "Choose what benefits your study journey."
                    } else {
                        "اختر ما ينفعك وينظم محاضراتك بسهولة."
                    },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.textSecondary
                )
            }
        }

        // 3. Stacked Hero Download Card (#1565C0, 28.dp)
        item {
            StackedHeroDownloadCard(
                activeDownload = activeDownload,
                onNewDownloadClick = { onOpenNewDownloadSheet(null) },
                onPauseActive = { id -> onPauseDownload(id) },
                onInfoClick = { item -> onShowItemInfo(item) }
            )
        }

        // 3B. Integrated Fast YouTube & Multi-Platform Downloader Box (inside Al-Risalah Video Downloader)
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = palette.surface,
                border = BorderStroke(1.2.dp, palette.heroBlue.copy(alpha = 0.35f)),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rafid_fast_youtube_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bolt,
                                contentDescription = null,
                                tint = palette.heroBlue,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = if (isEnglish) "Fast YouTube & Video Download ⚡" else "التحميل السريع لليوتيوب والفيديوهات ⚡",
                                fontFamily = ReadexProFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.5.sp,
                                color = palette.textPrimary
                            )
                        }
                        TextButton(
                            onClick = {
                                val clip = onInspectClipboardUrl()
                                if (clip.isNotBlank()) {
                                    fastYoutubeUrl = clip
                                }
                            }
                        ) {
                            Text(
                                text = if (isEnglish) "Paste Link" else "لصق الرابط 📋",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.heroBlue
                            )
                        }
                    }

                    OutlinedTextField(
                        value = fastYoutubeUrl,
                        onValueChange = { fastYoutubeUrl = it },
                        placeholder = {
                            Text(
                                text = if (isEnglish) {
                                    "Paste YouTube, TikTok, Facebook or video link..."
                                } else {
                                    "الصق رابط يوتيوب أو تيك توك أو فيسبوك للتحميل أو المشاركة..."
                                },
                                fontSize = 13.sp,
                                color = palette.textSecondary
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.heroBlue,
                            unfocusedBorderColor = palette.borderSubtle,
                            focusedContainerColor = palette.surfaceVariant,
                            unfocusedContainerColor = palette.surfaceVariant,
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("rafid_fast_youtube_input")
                    )

                    // Row 1: Fast Download Video | Fast Download Audio | Choose Quality
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = {
                                val target = fastYoutubeUrl.ifBlank { onInspectClipboardUrl() }
                                if (target.isNotBlank()) {
                                    fastYoutubeUrl = target
                                    onQuickDownloadYoutube(target, false)
                                } else {
                                    onOpenNewDownloadSheet(null)
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = palette.heroBlue,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 46.dp)
                                .testTag("btn_fast_youtube_video")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Videocam,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isEnglish) "Fast Video" else "تحميل فيديو سريع ⚡",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }

                        Surface(
                            onClick = {
                                val target = fastYoutubeUrl.ifBlank { onInspectClipboardUrl() }
                                if (target.isNotBlank()) {
                                    fastYoutubeUrl = target
                                    onQuickDownloadYoutube(target, true)
                                } else {
                                    onOpenNewDownloadSheet(null)
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = DownloadingGreen,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 46.dp)
                                .testTag("btn_fast_youtube_audio")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Audiotrack,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isEnglish) "Fast Audio" else "تحميل صوت سريع 🎵",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    // Row 2: Choose Quality + Share Video + Share Audio right next to download option
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = {
                                val target = fastYoutubeUrl.ifBlank { onInspectClipboardUrl() }
                                if (target.isNotBlank()) {
                                    fastYoutubeUrl = target
                                    onAnalyzeDirectUrl(target)
                                } else {
                                    onOpenNewDownloadSheet(null)
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = palette.surfaceVariant,
                            border = BorderStroke(1.dp, palette.borderSubtle),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                                Text(
                                    text = if (isEnglish) "All Qualities" else "كل الجودات 🎚️",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textPrimary
                                )
                            }
                        }

                        Surface(
                            onClick = {
                                val latestCompletedVideo = downloads.firstOrNull {
                                    it.status == RafidDownloadStatus.COMPLETED.name && !it.isAudioOnly
                                } ?: downloads.firstOrNull { it.status == RafidDownloadStatus.COMPLETED.name }
                                val typedUrl = fastYoutubeUrl.trim()
                                if (typedUrl.isNotBlank()) {
                                    val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(android.content.Intent.EXTRA_SUBJECT, "مشاركة الفيديو")
                                        putExtra(android.content.Intent.EXTRA_TEXT, "🎬 فيديو:\n$typedUrl")
                                    }
                                    runCatching {
                                        context.startActivity(
                                            android.content.Intent.createChooser(shareIntent, "مشاركة الفيديو").apply {
                                                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                        )
                                    }
                                } else if (latestCompletedVideo != null) {
                                    onShareCompletedFile(latestCompletedVideo)
                                } else {
                                    android.widget.Toast.makeText(
                                        context,
                                        "الصق رابط الفيديو أو اختر فيديو محمّل لمشاركته",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = palette.heroBlue.copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, palette.heroBlue.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .testTag("btn_home_share_video")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = "مشاركة الفيديو",
                                    tint = palette.heroBlue,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isEnglish) "Share Video" else "مشاركة الفيديو",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.heroBlue
                                )
                            }
                        }

                        Surface(
                            onClick = {
                                val latestCompletedAudio = downloads.firstOrNull {
                                    it.status == RafidDownloadStatus.COMPLETED.name && it.isAudioOnly
                                } ?: downloads.firstOrNull { it.status == RafidDownloadStatus.COMPLETED.name }
                                val typedUrl = fastYoutubeUrl.trim()
                                if (typedUrl.isNotBlank()) {
                                    val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(android.content.Intent.EXTRA_SUBJECT, "مشاركة الصوت")
                                        putExtra(android.content.Intent.EXTRA_TEXT, "🎵 مقطع صوتي:\n$typedUrl")
                                    }
                                    runCatching {
                                        context.startActivity(
                                            android.content.Intent.createChooser(shareIntent, "مشاركة الصوت").apply {
                                                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                        )
                                    }
                                } else if (latestCompletedAudio != null) {
                                    onShareAudioFile(latestCompletedAudio)
                                } else {
                                    android.widget.Toast.makeText(
                                        context,
                                        "الصق رابط الصوت أو اختر ملفاً محمّلاً لمشاركته",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = DownloadingGreen.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, DownloadingGreen.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .testTag("btn_home_share_audio")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Audiotrack,
                                    contentDescription = "مشاركة الصوت",
                                    tint = DownloadingGreen,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isEnglish) "Share Audio" else "مشاركة الصوت",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DownloadingGreen
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Four Quick Shortcut Tiles (الحافظة | قوائم تشغيل | الطوابير | الحماية)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickShortcutTile(
                    title = if (isEnglish) "Clipboard" else "الحافظة",
                    icon = Icons.Filled.ContentPaste,
                    iconTint = Color(0xFF7C3AED),
                    onClick = onOpenClipboardAction,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("shortcut_clipboard")
                )
                QuickShortcutTile(
                    title = if (isEnglish) "Playlists" else "قوائم تشغيل",
                    icon = Icons.Filled.PlaylistPlay,
                    iconTint = Color(0xFFB91C1C),
                    onClick = onOpenPlaylists,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("shortcut_playlists")
                )
                QuickShortcutTile(
                    title = if (isEnglish) "Queues" else "الطوابير",
                    icon = Icons.Filled.FormatListBulleted,
                    iconTint = Color(0xFF15803D),
                    onClick = onOpenQueues,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("shortcut_queues")
                )
                QuickShortcutTile(
                    title = if (isEnglish) "Protection" else "الحماية",
                    icon = Icons.Filled.Security,
                    iconTint = Color(0xFF0369A1),
                    onClick = onOpenProtection,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("shortcut_protection")
                )
            }
        }

        // Optional inline search box when user taps search in bottom bar
        if (showSearchBar || searchQuery.isNotBlank()) {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    textStyle = TextStyle(fontSize = 15.5.sp, fontWeight = FontWeight.Medium),
                    placeholder = {
                        Text(
                            text = if (isEnglish) "Search saved downloads (Muqtana)..." else "ابحث في مُقتَنَى والتنزيلات...",
                            fontSize = 14.5.sp,
                            color = palette.textSecondary
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.heroBlue,
                        unfocusedBorderColor = palette.borderSubtle,
                        focusedContainerColor = palette.surface,
                        unfocusedContainerColor = palette.surface,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rafid_activity_search_input")
                )
            }
        }

        // 5. Activity Section Header + Filter Chips
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isEnglish) "Muqtana & Activity (${downloads.size})" else "مُقتَنَى والنشاط (${downloads.size})",
                        fontFamily = ReadexProFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp,
                        color = palette.textPrimary
                    )
                    if (downloads.any { it.status == RafidDownloadStatus.COMPLETED.name }) {
                        TextButton(onClick = onClearCompleted) {
                            Text(
                                text = if (isEnglish) "Clear completed" else "تنظيف المكتمل",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.heroBlue
                            )
                        }
                    }
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(RafidActivityFilter.entries) { filter ->
                        val selected = selectedFilter == filter
                        FilterChip(
                            selected = selected,
                            onClick = { selectedFilter = filter },
                            label = {
                                Text(
                                    text = if (isEnglish) filter.labelEn else filter.labelAr,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = palette.heroBlue,
                                selectedLabelColor = Color.White,
                                containerColor = palette.surface,
                                labelColor = palette.textSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = palette.borderSubtle
                            ),
                            modifier = Modifier.testTag("activity_chip_${filter.name}")
                        )
                    }
                }
            }
        }

        // 6. Real Downloads List or Clean Empty State
        if (filteredDownloads.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.borderSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rafid_activity_empty")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Videocam,
                            contentDescription = null,
                            tint = palette.heroBlue,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = if (isEnglish) "Your smart vault (Al-Risalah) is ready" else "الرسالة — خزينة الوسائط والمحاضرات جاهزة",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = palette.textPrimary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (isEnglish) {
                                "Paste a link from YouTube, Pinterest, TikTok or open the Smart Browser. Files save directly in Download/HawasElDirasa."
                            } else {
                                "الصق رابط محاضرة أو فيديو من يوتيوب أو بينتيريست أو تيك توك، أو افتح المتصفح الذكي للالتقاط التلقائي. تُحفظ الملفات في Download/HawasElDirasa."
                            },
                            fontSize = 12.5.sp,
                            color = palette.textSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            onClick = onOpenBrowser,
                            shape = RoundedCornerShape(18.dp),
                            color = palette.heroBlue.copy(alpha = 0.1f)
                        ) {
                            Text(
                                text = if (isEnglish) "Open Smart Browser" else "افتح المتصفح الذكي",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = palette.heroBlue,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }
        } else {
            items(filteredDownloads, key = { it.id }) { item ->
                DownloadActivityCard(
                    item = item,
                    onPause = { onPauseDownload(item.id) },
                    onResume = { onResumeDownload(item.id) },
                    onDelete = { onDeleteDownload(item.id) },
                    onOpen = { onOpenCompletedFile(item) },
                    onShare = { onShareCompletedFile(item) },
                    onShareAudio = { onShareAudioFile(item) },
                    onInfo = { onShowItemInfo(item) }
                )
            }
        }
    }
}

@Composable
private fun StackedHeroDownloadCard(
    activeDownload: RafidDownloadEntity?,
    onNewDownloadClick: () -> Unit,
    onPauseActive: (String) -> Unit,
    onInfoClick: (RafidDownloadEntity) -> Unit
) {
    val palette = LocalRafidPalette.current
    val isEnglish = LocalRafidIsEnglish.current

    StackedHeroCardContainer(modifier = Modifier.testTag("rafid_stacked_hero_card")) {
        if (activeDownload == null) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isEnglish) "Nothing downloading right now" else "لا شيء يُحمَّل الآن",
                    fontFamily = ReadexProFontFamily,
                    fontSize = 24.sp,
                    lineHeight = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = if (isEnglish) "Paste a link, or open a site in the browser." else "الصق رابطاً، أو افتح موقعاً في المتصفح.",
                    fontSize = 15.5.sp,
                    lineHeight = 22.sp,
                    color = Color.White.copy(alpha = 0.90f)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Surface(
                    onClick = onNewDownloadClick,
                    shape = RoundedCornerShape(26.dp),
                    color = Color(0xFFE3ECFA),
                    modifier = Modifier
                        .heightIn(min = 52.dp)
                        .testTag("hero_btn_new_download")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            tint = palette.heroBlue,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = if (isEnglish) "New Download" else "تحميل جديد",
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.heroBlue
                        )
                    }
                }
            }
        } else {
            val isMuxing = activeDownload.status == RafidDownloadStatus.MUXING.name
            val isIndeterminate = !isMuxing && activeDownload.totalBytes <= 0L
            val progress = when {
                isMuxing -> 1f
                activeDownload.totalBytes > 0L -> (activeDownload.downloadedBytes.toFloat() / activeDownload.totalBytes.toFloat()).coerceIn(0f, 1f)
                else -> 0f
            }
            val pct = (progress * 100).toInt()
            var swipeOffset by remember(activeDownload.id) { mutableFloatStateOf(0f) }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Top Pills: Animated Green Downloading Badge + Quality badge + Live Speed + ETA
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isMuxing) {
                        GreenDownloadingBadgePill(
                            isEnglish = isEnglish,
                            onDarkHero = true
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFD6E4FA)
                        ) {
                            Text(
                                text = if (isEnglish) "Muxing..." else "دمج سريع...",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.heroBlue,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.heroBlueDarkPill.copy(alpha = 0.72f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bolt,
                                contentDescription = null,
                                tint = Color(0xFFFACC15),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = RafidFormatUtils.formatSpeed(activeDownload.speedBytesPerSec, isEnglish),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.heroBlueDarkPill.copy(alpha = 0.72f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Schedule,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = RafidFormatUtils.formatEta(activeDownload.etaSeconds, isEnglish),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Title & Quality subtitle
                Text(
                    text = activeDownload.title,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )

                // Progress Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (isIndeterminate) "..." else "$pct%",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    if (isIndeterminate) {
                        LinearProgressIndicator(
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.25f),
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier
                                .weight(1f)
                                .height(7.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        LinearProgressIndicator(
                            progress = { progress },
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.25f),
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier
                                .weight(1f)
                                .height(7.dp)
                                .clip(CircleShape)
                        )
                    }
                    Text(
                        text = if (activeDownload.totalBytes > 0L) {
                            "${RafidFormatUtils.formatFileSize(activeDownload.downloadedBytes, isEnglish)} / ${
                                RafidFormatUtils.formatFileSize(activeDownload.totalBytes, isEnglish)
                            }"
                        } else {
                            RafidFormatUtils.formatFileSize(activeDownload.downloadedBytes, isEnglish)
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }

                // Bottom Swipe-to-Pause Bar & Info Circle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = Color.White.copy(alpha = 0.20f),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .pointerInput(activeDownload.id) {
                                detectHorizontalDragGestures(
                                    onDragEnd = {
                                        if (abs(swipeOffset) > 65f) {
                                            onPauseActive(activeDownload.id)
                                        }
                                        swipeOffset = 0f
                                    },
                                    onHorizontalDrag = { _, dragAmount ->
                                        swipeOffset += dragAmount
                                    }
                                )
                            }
                            .clickable { onPauseActive(activeDownload.id) }
                            .testTag("hero_swipe_to_pause")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = palette.heroBlueDarkPill,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Pause,
                                        contentDescription = if (isEnglish) "Pause" else "إيقاف مؤقت",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Text(
                                text = if (isEnglish) "Swipe to pause >>>" else "اسحب للإيقاف <<<",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White.copy(alpha = 0.92f)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                        }
                    }

                    Surface(
                        onClick = { onInfoClick(activeDownload) },
                        shape = CircleShape,
                        color = Color(0xFFD6E4FA),
                        modifier = Modifier
                            .size(50.dp)
                            .testTag("hero_btn_info")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = if (isEnglish) "Download Info" else "معلومات التحميل",
                                tint = palette.heroBlue,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickShortcutTile(
    title: String,
    icon: ImageVector,
    iconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalRafidPalette.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(18.dp),
            color = palette.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = iconTint,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

private val DownloadingGreen = Color(0xFF10B981)
private val DownloadingMintOnHero = Color(0xFF6EE7B7)

@Composable
internal fun GreenDownloadingBadgePill(
    isEnglish: Boolean,
    onDarkHero: Boolean = false,
    extraSuffix: String? = null,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "downloading_arrow")
    val arrowOffsetY by infiniteTransition.animateFloat(
        initialValue = -3f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650),
            repeatMode = RepeatMode.Reverse
        ),
        label = "arrow_bounce"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.62f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650),
            repeatMode = RepeatMode.Reverse
        ),
        label = "arrow_pulse"
    )

    val textAndIconTint = if (onDarkHero) DownloadingMintOnHero else DownloadingGreen
    val circleBg = if (onDarkHero) {
        DownloadingGreen.copy(alpha = 0.28f)
    } else {
        DownloadingGreen.copy(alpha = 0.16f)
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(circleBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.ArrowDownward,
                contentDescription = if (isEnglish) "Downloading" else "جاري التحميل",
                tint = textAndIconTint,
                modifier = Modifier
                    .size(14.dp)
                    .graphicsLayer {
                        translationY = arrowOffsetY.dp.toPx()
                        alpha = pulseAlpha
                    }
            )
        }
        Text(
            text = buildString {
                append(if (isEnglish) "Downloading..." else "جاري التحميل...")
                if (!extraSuffix.isNullOrBlank()) {
                    append(" • ")
                    append(extraSuffix)
                }
            },
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = textAndIconTint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

internal fun resolveDownloadItemThumbnail(item: RafidDownloadEntity): String? {
    item.thumbnailUrl?.takeIf { it.startsWith("http", ignoreCase = true) }?.let { return it }
    val rawUrl = item.originalUrl.ifBlank { item.resolvedUrl }
    val ytId = extractYouTubeVideoIdSafe(rawUrl) ?: extractYouTubeVideoIdSafe(item.resolvedUrl)
    return ytId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }
}

private fun extractYouTubeVideoIdSafe(url: String): String? {
    if (!url.contains("youtu", ignoreCase = true)) return null
    val shortMatch = Regex("""youtu\.be/([A-Za-z0-9_-]{6,})""").find(url)?.groupValues?.getOrNull(1)
    if (!shortMatch.isNullOrBlank()) return shortMatch
    val shortsMatch = Regex("""youtube\.com/shorts/([A-Za-z0-9_-]{6,})""").find(url)?.groupValues?.getOrNull(1)
    if (!shortsMatch.isNullOrBlank()) return shortsMatch
    return Regex("""[?&]v=([A-Za-z0-9_-]{6,})""").find(url)?.groupValues?.getOrNull(1)
}

@Composable
private fun DownloadActivityCard(
    item: RafidDownloadEntity,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit = {},
    onShareAudio: () -> Unit = {},
    onInfo: () -> Unit
) {
    val palette = LocalRafidPalette.current
    val isEnglish = LocalRafidIsEnglish.current
    val statusEnum = runCatching { RafidDownloadStatus.valueOf(item.status) }
        .getOrDefault(RafidDownloadStatus.QUEUED)

    val typeIcon = when {
        item.isAudioOnly -> Icons.Filled.Audiotrack
        item.containerExt == "pdf" -> Icons.Outlined.Description
        item.containerExt in setOf("jpg", "jpeg", "png", "webp") -> Icons.Outlined.Image
        else -> Icons.Filled.Videocam
    }

    val statusColor = when (statusEnum) {
        RafidDownloadStatus.COMPLETED, RafidDownloadStatus.DOWNLOADING -> DownloadingGreen
        RafidDownloadStatus.FAILED -> palette.dangerTint
        RafidDownloadStatus.MUXING -> palette.heroBlue
        RafidDownloadStatus.PAUSED -> palette.warningTint
        else -> palette.textSecondary
    }

    val statusText = when (statusEnum) {
        RafidDownloadStatus.QUEUED -> if (isEnglish) "Queued" else "في الانتظار"
        RafidDownloadStatus.DOWNLOADING -> if (isEnglish) "Downloading..." else "جاري التحميل..."
        RafidDownloadStatus.MUXING -> if (isEnglish) "Serial Muxing..." else "جاري الدمج المتسلسل..."
        RafidDownloadStatus.PAUSED -> if (isEnglish) "Paused" else "متوقف مؤقتاً"
        RafidDownloadStatus.COMPLETED -> if (isEnglish) "Saved in ${item.displayPath}" else "محفوظ في ${item.displayPath}"
        RafidDownloadStatus.FAILED -> item.errorMessage ?: if (isEnglish) "Failed" else "تعذر التحميل"
        RafidDownloadStatus.CANCELLED -> if (isEnglish) "Cancelled" else "ملغى"
    }

    val resolvedThumbnail = remember(item.thumbnailUrl, item.originalUrl, item.resolvedUrl) {
        resolveDownloadItemThumbnail(item)
    }
    val pct = if (item.totalBytes > 0L) {
        ((item.downloadedBytes.toFloat() / item.totalBytes.toFloat()) * 100f).toInt().coerceIn(0, 100)
    } else 0

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.borderSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                if (statusEnum == RafidDownloadStatus.COMPLETED) onOpen() else onInfo()
            }
            .testTag("download_card_${item.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = statusColor.copy(alpha = 0.12f),
                    modifier = Modifier.size(width = 64.dp, height = 48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = typeIcon,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(22.dp)
                        )
                        if (!resolvedThumbnail.isNullOrBlank()) {
                            AsyncImage(
                                model = resolvedThumbnail,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = item.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.5.sp,
                        color = palette.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val progressSizeLabel = if (statusEnum == RafidDownloadStatus.COMPLETED) {
                        RafidFormatUtils.formatFileSize(item.totalBytes, isEnglish)
                    } else if (item.totalBytes > 0L) {
                        "${RafidFormatUtils.formatFileSize(item.downloadedBytes, isEnglish)} / ${
                            RafidFormatUtils.formatFileSize(item.totalBytes, isEnglish)
                        }"
                    } else {
                        RafidFormatUtils.formatFileSize(item.downloadedBytes, isEnglish)
                    }
                    Text(
                        text = "${item.qualityLabel} • ${item.sourceDomain} • $progressSizeLabel",
                        fontSize = 13.sp,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (statusEnum == RafidDownloadStatus.DOWNLOADING) {
                        val speedSuffix = buildString {
                            if (item.totalBytes > 0L) append("$pct%")
                            if (item.speedBytesPerSec > 0L) {
                                if (isNotEmpty()) append(" • ")
                                append(RafidFormatUtils.formatSpeed(item.speedBytesPerSec, isEnglish))
                            }
                        }.takeIf { it.isNotBlank() }
                        GreenDownloadingBadgePill(
                            isEnglish = isEnglish,
                            onDarkHero = false,
                            extraSuffix = speedSuffix,
                            modifier = Modifier.testTag("downloading_indicator_${item.id}")
                        )
                    } else {
                        Text(
                            text = statusText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = statusColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    when (statusEnum) {
                        RafidDownloadStatus.DOWNLOADING -> {
                            IconButton(onClick = onPause, modifier = Modifier.size(40.dp)) {
                                Icon(Icons.Filled.Pause, contentDescription = "Pause", tint = DownloadingGreen)
                            }
                        }
                        RafidDownloadStatus.PAUSED, RafidDownloadStatus.FAILED -> {
                            IconButton(onClick = onResume, modifier = Modifier.size(40.dp)) {
                                Icon(
                                    imageVector = if (statusEnum == RafidDownloadStatus.FAILED) Icons.Filled.Refresh else Icons.Filled.PlayArrow,
                                    contentDescription = "Resume",
                                    tint = palette.heroBlue
                                )
                            }
                        }
                        RafidDownloadStatus.COMPLETED -> {
                            IconButton(
                                onClick = onOpen,
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("open_download_${item.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = if (isEnglish) "Open" else "تشغيل الفيديو",
                                    tint = DownloadingGreen
                                )
                            }
                            IconButton(
                                onClick = onShare,
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("share_download_${item.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = if (isEnglish) "Share Video" else "مشاركة الفيديو",
                                    tint = palette.heroBlue
                                )
                            }
                        }
                        else -> {
                            IconButton(onClick = onInfo, modifier = Modifier.size(40.dp)) {
                                Icon(Icons.Filled.Info, contentDescription = "Info", tint = palette.textSecondary)
                            }
                        }
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete", tint = palette.dangerTint)
                    }
                }
            }

            if (statusEnum == RafidDownloadStatus.DOWNLOADING || statusEnum == RafidDownloadStatus.MUXING) {
                val barModifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape)
                if (statusEnum == RafidDownloadStatus.DOWNLOADING && item.totalBytes <= 0L) {
                    LinearProgressIndicator(
                        color = DownloadingGreen,
                        trackColor = palette.surfaceVariant,
                        strokeCap = StrokeCap.Round,
                        modifier = barModifier
                    )
                } else {
                    val p = if (statusEnum == RafidDownloadStatus.MUXING) 1f
                    else (item.downloadedBytes.toFloat() / item.totalBytes.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { p },
                        color = if (statusEnum == RafidDownloadStatus.DOWNLOADING) DownloadingGreen else palette.heroBlue,
                        trackColor = palette.surfaceVariant,
                        strokeCap = StrokeCap.Round,
                        modifier = barModifier
                    )
                }
            }

            // Explicit Share Video & Share Audio buttons row on each item card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onShare,
                    shape = RoundedCornerShape(12.dp),
                    color = palette.heroBlue.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, palette.heroBlue.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 38.dp)
                        .testTag("card_btn_share_video_${item.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Videocam,
                            contentDescription = "مشاركة الفيديو",
                            tint = palette.heroBlue,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isEnglish) "Share Video" else "مشاركة الفيديو",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.heroBlue
                        )
                    }
                }

                Surface(
                    onClick = onShareAudio,
                    shape = RoundedCornerShape(12.dp),
                    color = DownloadingGreen.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, DownloadingGreen.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 38.dp)
                        .testTag("card_btn_share_audio_${item.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Audiotrack,
                            contentDescription = "مشاركة الصوت",
                            tint = DownloadingGreen,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isEnglish) "Share Audio" else "مشاركة الصوت",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = DownloadingGreen
                        )
                    }
                }
            }
        }
    }
}
