package com.example.ui.screens.ai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.ai.FahimBookPageParser
import com.example.domain.ai.FahimChatMessage
import com.example.ui.components.AiFormattedContent
import com.example.ui.theme.ReadexProFontFamily

private val BookCardBg = Color(0xFFFFFFFF)
private val BookBorder = Color(0xFFE2E8F0)
private val BookInk = Color(0xFF0F172A)
private val BookMuted = Color(0xFF64748B)
private val BookBlue = Color(0xFF1A6FE3)

/**
 * بطاقة رد «فهيم» الاحترافية بنمط «صفحة كتاب | عادي» وقائمة الثلاث نقاط (⋮) المطابقة لفيديو 2:
 * - زر تبديل [ 📖 كتاب | عادي ] في أعلى كل رد (الافتراضي: كتاب).
 * - في وضع «كتاب»: العنوان الكبير + بطاقة «ببساطة» + صندوق القانون المستقل + بطاقة «مثال محلول» الخضراء
 *   + بطاقة «خطأ شائع» الحمراء الناعمة + بطاقة «الخلاصة» الزرقاء + سؤال تفاعلي «تأكد من فهمك».
 * - قائمة الثلاث نقاط (⋮) أسفل الرد: نسخ، تصدير PDF، تصدير Word، اختبرني، لخّص، خريطة ذهنية، أضف لملزمتي.
 */
@Composable
fun FahimBookPageReplyCard(
    message: FahimChatMessage,
    tutorName: String,
    isSpeaking: Boolean,
    onCopy: (String) -> Unit,
    onSpeakToggle: () -> Unit,
    onExportPdf: () -> Unit,
    onExportWord: () -> Unit,
    onQuizMe: (String) -> Unit,
    onSummarize: (String) -> Unit,
    onMindMap: (String) -> Unit,
    onSaveToMalzama: (FahimChatMessage) -> Unit,
    onExplainOnWhiteboard: (String) -> Unit,
    onAnswerCheckQuestion: (String) -> Unit
) {
    val bookPage = remember(message.id, message.bookPage, message.text) {
        message.bookPage ?: FahimBookPageParser.buildFromPlainMarkdown(message.text, "")
    }
    var isBookMode by remember(message.id) { mutableStateOf(true) }
    var showActionMenu by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = BookCardBg,
        border = BorderStroke(1.2.dp, BookBorder),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("fahim_book_reply_card_${message.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Header Row: Tutor Avatar/Name + [📖 كتاب | عادي] Segmented Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFEFF6FF),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Psychology,
                                contentDescription = null,
                                tint = BookBlue,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = tutorName,
                        fontFamily = ReadexProFontFamily,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = BookBlue
                    )
                }

                // Segmented View Toggle: [ 📖 كتاب | عادي ]
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xFFF1F5F9),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.testTag("book_plain_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = { isBookMode = true },
                            shape = RoundedCornerShape(50),
                            color = if (isBookMode) Color.White else Color.Transparent,
                            shadowElevation = if (isBookMode) 1.dp else 0.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoStories,
                                    contentDescription = "عرض كتاب",
                                    tint = if (isBookMode) BookBlue else BookMuted,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "كتاب",
                                    fontFamily = ReadexProFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isBookMode) BookInk else BookMuted
                                )
                            }
                        }

                        Surface(
                            onClick = { isBookMode = false },
                            shape = RoundedCornerShape(50),
                            color = if (!isBookMode) Color.White else Color.Transparent,
                            shadowElevation = if (!isBookMode) 1.dp else 0.dp
                        ) {
                            Text(
                                text = "عادي",
                                fontFamily = ReadexProFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (!isBookMode) BookInk else BookMuted,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            // 2. Content Body: Book Mode vs Plain Mode
            if (isBookMode) {
                // Big Crisp Textbook Title
                if (bookPage.title.isNotBlank()) {
                    Text(
                        text = bookPage.title,
                        fontFamily = ReadexProFontFamily,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = BookInk,
                        lineHeight = 28.sp
                    )
                }

                // 💡 ببساطة (Soft Lavender Card)
                if (bookPage.simply.isNotBlank()) {
                    BookSectionBox(
                        title = "ببساطة",
                        icon = Icons.Default.Lightbulb,
                        containerColor = Color(0xFFF8F7FF),
                        borderColor = Color(0xFFE9E5FF),
                        accentColor = Color(0xFF6D28D9),
                        bodyText = bookPage.simply
                    )
                }

                // 📐 Centered Formula Pill Box (LTR) + Symbol Explanation
                if (bookPage.formula.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFF1F5F9),
                        border = BorderStroke(1.2.dp, Color(0xFFCBD5E1)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = bookPage.formula,
                                    fontFamily = ReadexProFontFamily,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = BookInk,
                                    textAlign = TextAlign.Center
                                )
                            }
                            if (bookPage.formulaNote.isNotBlank()) {
                                Text(
                                    text = bookPage.formulaNote,
                                    fontFamily = ReadexProFontFamily,
                                    fontSize = 13.sp,
                                    color = BookMuted,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 20.sp
                                )
                            }
                        }
                    }
                }

                // ✅ مثال محلول (Soft Green Card)
                if (bookPage.solvedExample.isNotBlank()) {
                    BookSectionBox(
                        title = "مثال محلول",
                        icon = Icons.Default.CheckCircle,
                        containerColor = Color(0xFFECFDF5),
                        borderColor = Color(0xFFA7F3D0),
                        accentColor = Color(0xFF047857),
                        bodyText = bookPage.solvedExample
                    )
                }

                // ⚠️ خطأ شائع (Soft Rose-Red Card)
                if (bookPage.commonMistake.isNotBlank()) {
                    BookSectionBox(
                        title = "خطأ شائع",
                        icon = Icons.Default.WarningAmber,
                        containerColor = Color(0xFFFEF2F2),
                        borderColor = Color(0xFFFECACA),
                        accentColor = Color(0xFFB91C1C),
                        bodyText = bookPage.commonMistake
                    )
                }

                // 📌 الخلاصة (Soft Blue Card)
                if (bookPage.summary.isNotBlank()) {
                    BookSectionBox(
                        title = "الخلاصة",
                        icon = Icons.Default.PushPin,
                        containerColor = Color(0xFFEFF6FF),
                        borderColor = Color(0xFFBFDBFE),
                        accentColor = BookBlue,
                        bodyText = bookPage.summary
                    )
                }

                // ❓ Interactive Check Question Card
                if (bookPage.checkQuestion.isNotBlank()) {
                    Surface(
                        onClick = { onAnswerCheckQuestion("إجابتي على سؤال (${bookPage.checkQuestion}): ") },
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFFFFBEB),
                        border = BorderStroke(1.dp, Color(0xFFFDE68A)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "❓ تأكد إنك فهمت (اضغط للإجابة)",
                                fontFamily = ReadexProFontFamily,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFFB45309)
                            )
                            Text(
                                text = bookPage.checkQuestion,
                                fontFamily = ReadexProFontFamily,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = BookInk,
                                lineHeight = 22.sp
                            )
                        }
                    }
                }
            } else {
                // Plain Mode: Clean Continuous Formatted Text
                AiFormattedContent(
                    text = message.text,
                    isUser = false,
                    onCopyMathBlock = onCopy,
                    bodyFontSize = 16.sp,
                    bodyLineHeight = 26.sp,
                    bodyColor = BookInk,
                    headerColor = BookBlue
                )
            }

            HorizontalDivider(thickness = 0.8.dp, color = Color(0xFFF1F5F9))

            // 3. Bottom Action Strip: Listen + Whiteboard + Signature 3-Dot Action Menu (⋮)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = onSpeakToggle,
                        shape = RoundedCornerShape(50),
                        color = if (isSpeaking) Color(0xFFFEF2F2) else Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, if (isSpeaking) Color(0xFFFCA5A5) else BookBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (isSpeaking) Icons.Default.Stop else Icons.Default.VolumeUp,
                                contentDescription = "استماع",
                                tint = if (isSpeaking) Color(0xFFDC2626) else BookBlue,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isSpeaking) "إيقاف" else "استماع",
                                fontFamily = ReadexProFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSpeaking) Color(0xFFDC2626) else BookInk
                            )
                        }
                    }

                    Surface(
                        onClick = { onExplainOnWhiteboard(bookPage.title.ifBlank { message.text.take(60) }) },
                        shape = RoundedCornerShape(50),
                        color = Color(0xFFEFF6FF),
                        border = BorderStroke(1.dp, Color(0xFFBFDBFE))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Brush,
                                contentDescription = "اشرح على السبورة",
                                tint = BookBlue,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "اشرح على السبورة",
                                fontFamily = ReadexProFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = BookBlue
                            )
                        }
                    }
                }

                // Signature 3-Dot Overflow Menu (⋮) from Video 2
                Box {
                    IconButton(
                        onClick = { showActionMenu = true },
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("reply_three_dots_menu")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "خيارات الرد",
                            tint = BookMuted
                        )
                    }

                    DropdownMenu(
                        expanded = showActionMenu,
                        onDismissRequest = { showActionMenu = false },
                        containerColor = Color.White
                    ) {
                        DropdownMenuItem(
                            text = { Text("نسخ", fontFamily = ReadexProFontFamily) },
                            leadingIcon = { Icon(Icons.Default.ContentCopy, null, tint = BookInk, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showActionMenu = false
                                onCopy(bookPage.toPlainReadableText().ifBlank { message.text })
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("تصدير PDF", fontFamily = ReadexProFontFamily) },
                            leadingIcon = { Icon(Icons.Default.PictureAsPdf, null, tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showActionMenu = false
                                onExportPdf()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("تصدير Word", fontFamily = ReadexProFontFamily) },
                            leadingIcon = { Icon(Icons.Default.Description, null, tint = BookBlue, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showActionMenu = false
                                onExportWord()
                            }
                        )
                        HorizontalDivider(thickness = 0.7.dp, color = Color(0xFFF1F5F9))
                        DropdownMenuItem(
                            text = { Text("اختبرني", fontFamily = ReadexProFontFamily) },
                            leadingIcon = { Icon(Icons.Default.Quiz, null, tint = Color(0xFFD97706), modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showActionMenu = false
                                onQuizMe("اختبرني بـ 3 أسئلة ذكية على درس: ${bookPage.title}")
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("لخّص", fontFamily = ReadexProFontFamily) },
                            leadingIcon = { Icon(Icons.Default.Compress, null, tint = Color(0xFF0D9488), modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showActionMenu = false
                                onSummarize("لخّص لي درس (${bookPage.title}) في 5 نقاط ذهبية سريعة للامتحان")
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("خريطة ذهنية", fontFamily = ReadexProFontFamily) },
                            leadingIcon = { Icon(Icons.Default.AccountTree, null, tint = Color(0xFF7C3AED), modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showActionMenu = false
                                onMindMap("ارسم لي خريطة ذهنية ملونة لدرس: ${bookPage.title}")
                            }
                        )
                        HorizontalDivider(thickness = 0.7.dp, color = Color(0xFFF1F5F9))
                        DropdownMenuItem(
                            text = { Text("أضف لملزمتي", fontFamily = ReadexProFontFamily, fontWeight = FontWeight.Bold) },
                            leadingIcon = { Icon(Icons.Default.BookmarkAdd, null, tint = Color(0xFF10B981), modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showActionMenu = false
                                onSaveToMalzama(message)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BookSectionBox(
    title: String,
    icon: ImageVector,
    containerColor: Color,
    borderColor: Color,
    accentColor: Color,
    bodyText: String
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    text = title,
                    fontFamily = ReadexProFontFamily,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = accentColor
                )
            }
            Text(
                text = bodyText,
                fontFamily = ReadexProFontFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Normal,
                color = BookInk,
                lineHeight = 24.sp
            )
        }
    }
}
