package com.hawas.study.dofaati.ui.screens

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.widget.Toast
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.preferences.UserSettings
import com.example.domain.firebase.CloudCohortMessage
import com.example.domain.firebase.CloudCohortRoom
import com.example.domain.firebase.DofaatiCohortFirestoreRepository
import com.example.domain.firebase.FirebaseAuthRepository
import com.example.domain.firebase.authStateFlow
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.hawas.study.dofaati.ui.theme.DofaatiColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

private val QUICK_REACTION_EMOJIS = listOf("❤️", "👍", "🔥", "😂", "🤲", "👏")

@Composable
fun DofaatiCloudCohortChatPanel(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val authRepo = remember(context) { FirebaseAuthRepository(context.applicationContext) }
    val cohortRepo = remember(context) { DofaatiCohortFirestoreRepository(context.applicationContext) }
    val prefsRepo = remember(context) { UserPreferencesRepository(context.applicationContext) }

    val userSettings by prefsRepo.userSettingsFlow.collectAsStateWithLifecycle(initialValue = UserSettings())
    val currentUser by Firebase.auth.authStateFlow().collectAsState(initial = Firebase.auth.currentUser)
    var isSigningIn by remember { mutableStateOf(false) }

    val activeUid = currentUser?.uid
    if (activeUid.isNullOrBlank()) {
        // Strict Google Sign-In Gate (never anonymous auth)
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = CircleShape,
                color = Color(0xFF4F46E5).copy(alpha = 0.14f),
                modifier = Modifier.size(84.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Forum,
                        contentDescription = "شات دفعتي",
                        tint = Color(0xFF4F46E5),
                        modifier = Modifier.size(42.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = "شات دفعتي المباشر (Firebase) 💬",
                fontWeight = FontWeight.Black,
                fontSize = 20.sp,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "سجّل الدخول بحساب Google للانضمام الفوري إلى غرفة ${userSettings.studentGradeYear}، وتبادل الملخصات والصور والأسئلة مع زملائك في الوقت الحقيقي!",
                fontSize = 13.sp,
                color = Color(0xFF64748B),
                textAlign = TextAlign.Center,
                lineHeight = 20.sp
            )
            Spacer(modifier = Modifier.height(22.dp))
            Button(
                onClick = {
                    isSigningIn = true
                    scope.launch {
                        val res = authRepo.signInWithGoogle(context)
                        isSigningIn = false
                        res.onFailure { err ->
                            val msg = if (err is androidx.credentials.exceptions.GetCredentialCancellationException) {
                                "تم إلغاء تسجيل الدخول"
                            } else {
                                err.localizedMessage ?: "تعذر تسجيل الدخول بـ Google"
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                enabled = !isSigningIn,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("dofaati_cloud_google_signin_btn")
            ) {
                if (isSigningIn) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.AccountCircle, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("تسجيل الدخول بـ Google للدخول للغرفة", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
        }
        return
    }

    // Keyed by signed-in uid so switching accounts disposes old Firestore listeners cleanly
    key(activeUid) {
        SignedInCloudCohortChatContent(
            uid = activeUid,
            displayName = userSettings.userName.ifBlank { currentUser?.displayName ?: "طالب" },
            userSettings = userSettings,
            cohortRepo = cohortRepo,
            modifier = modifier
        )
    }
}

@Composable
private fun SignedInCloudCohortChatContent(
    uid: String,
    displayName: String,
    userSettings: UserSettings,
    cohortRepo: DofaatiCohortFirestoreRepository,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val defaultCohortId = remember(userSettings.cohortId) {
        cohortRepo.sanitizeCohortId(userSettings.cohortId)
    }
    var activeCohortId by remember(defaultCohortId) { mutableStateOf(defaultCohortId) }
    var activeRoomTitle by remember(userSettings.studentGradeYear, userSettings.highSchoolBranch) {
        mutableStateOf("دفعة ${userSettings.studentGradeYear} (${userSettings.highSchoolBranch})")
    }

    var rooms by remember { mutableStateOf<List<CloudCohortRoom>>(emptyList()) }
    var messages by remember { mutableStateOf<List<CloudCohortMessage>>(emptyList()) }
    var memberCount by remember { mutableIntStateOf(1) }
    var isJoiningRoom by remember { mutableStateOf(true) }
    var streamError by remember { mutableStateOf<String?>(null) }

    // Composer state
    var messageInput by remember { mutableStateOf("") }
    var replyPreview by remember { mutableStateOf<String?>(null) }
    var pendingImageBase64 by remember { mutableStateOf<String?>(null) }
    var pendingFileTitle by remember { mutableStateOf<String?>(null) }
    var pendingFileUrl by remember { mutableStateOf<String?>(null) }
    var isSending by remember { mutableStateOf(false) }

    var showCreateRoomDialog by remember { mutableStateOf(false) }
    var showAttachLinkDialog by remember { mutableStateOf(false) }
    var reactionMenuForId by remember { mutableStateOf<String?>(null) }

    // Zero-permission Android Photo Picker for compressed image sharing
    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val encoded = DofaatiCohortFirestoreRepository.compressImageUriForFirestore(context, uri)
                if (encoded != null) {
                    pendingImageBase64 = encoded
                    Toast.makeText(context, "تم تجهيز الصورة للإرسال 📸", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "تعذر ضغط الصورة، اختر صورة أخرى", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // 1. Ensure cohort room exists and join member doc before attaching message stream
    LaunchedEffect(activeCohortId, uid) {
        isJoiningRoom = true
        streamError = null
        val joinRes = cohortRepo.ensureCohortRoomAndJoin(
            rawCohortId = activeCohortId,
            title = activeRoomTitle,
            educationalStage = userSettings.educationalStage,
            gradeYear = userSettings.studentGradeYear,
            displayName = displayName
        )
        isJoiningRoom = false
        joinRes.onFailure { err ->
            streamError = err.localizedMessage ?: "تعذر الانضمام لغرفة الدفعة"
        }
    }

    // 2. Observe available public rooms
    LaunchedEffect(uid) {
        cohortRepo.observeCohortRooms()
            .catch { e ->
                if (e is CancellationException) throw e
            }
            .collect { list -> rooms = list }
    }

    // 3. Observe live messages & member count once joined
    LaunchedEffect(activeCohortId, isJoiningRoom) {
        if (!isJoiningRoom) {
            launch {
                cohortRepo.observeCohortMessages(activeCohortId)
                    .catch { e ->
                        if (e is CancellationException) throw e
                        streamError = e.localizedMessage ?: "تعذر تحميل رسائل الدفعة"
                    }
                    .collect { list ->
                        messages = list
                        streamError = null
                    }
            }
            launch {
                cohortRepo.observeCohortMemberCount(activeCohortId)
                    .catch { e -> if (e is CancellationException) throw e }
                    .collect { count -> memberCount = count.coerceAtLeast(1) }
            }
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Room Switcher & Live Member Count Strip
        Surface(
            color = Color(0xFF0F172A),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = rooms.firstOrNull { it.cohortId == activeCohortId }?.title ?: activeRoomTitle,
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "🟢 $memberCount طالب في الدفعة • مزامنة Firebase فورية",
                            color = Color(0xFF86EFAC),
                            fontSize = 11.sp
                        )
                    }
                    FilledTonalButton(
                        onClick = { showCreateRoomDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .height(38.dp)
                            .testTag("create_cloud_cohort_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "غرفة جديدة", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("غرفة جديدة", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (rooms.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rooms.forEach { room ->
                            val isSelected = room.cohortId == activeCohortId
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (isSelected) Color(0xFF4F46E5) else Color(0xFF1E293B),
                                border = BorderStroke(1.dp, if (isSelected) Color.White else Color.Transparent),
                                modifier = Modifier.clickable {
                                    activeCohortId = room.cohortId
                                    activeRoomTitle = room.title
                                }
                            ) {
                                Text(
                                    text = room.title,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!streamError.isNullOrBlank()) {
            Surface(color = Color(0xFFFEE2E2), modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "⚠️ $streamError",
                    color = Color(0xFF991B1B),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }

        // Messages List
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(DofaatiColors.Background)
        ) {
            if (isJoiningRoom) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (messages.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("👋 أهلاً بك في شات دفعتك السحابي!", fontWeight = FontWeight.Black, fontSize = 16.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "ابدأ بأول رسالة، أو شارك صورة ملخص أو رابط امتحان مع زملاء صفك.",
                        color = Color(0xFF64748B),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(messages, key = { it.id.ifBlank { "${it.senderUid}_${it.createdAt}" } }) { msg ->
                        val isMe = msg.senderUid == uid
                        CloudChatMessageBubble(
                            message = msg,
                            isMe = isMe,
                            showReactionPicker = reactionMenuForId == msg.id,
                            onToggleReactionPicker = {
                                reactionMenuForId = if (reactionMenuForId == msg.id) null else msg.id
                            },
                            onReact = { emoji ->
                                reactionMenuForId = null
                                scope.launch {
                                    cohortRepo.reactToMessage(activeCohortId, msg.id, emoji, msg.reactions)
                                }
                            },
                            onReply = {
                                replyPreview = "${msg.senderName}: ${msg.text.ifBlank { msg.attachmentName ?: "مرفق" }}".take(120)
                            },
                            onDelete = {
                                scope.launch {
                                    cohortRepo.deleteOwnMessage(activeCohortId, msg.id)
                                }
                            },
                            onOpenLink = { url ->
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                }.onFailure {
                                    Toast.makeText(context, "الرابط غير صالح", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }
                }
            }
        }

        // Reply or Attachment Preview Strip
        if (replyPreview != null || pendingImageBase64 != null || pendingFileUrl != null) {
            Surface(
                color = Color(0xFFE0E7FF),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = buildString {
                            replyPreview?.let { append("↩️ رد على: $it ") }
                            if (pendingImageBase64 != null) append("📸 صورة جاهزة ")
                            pendingFileTitle?.let { append("📎 $it") }
                        },
                        fontSize = 11.sp,
                        color = Color(0xFF1E1B4B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            replyPreview = null
                            pendingImageBase64 = null
                            pendingFileTitle = null
                            pendingFileUrl = null
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "إلغاء", tint = Color(0xFF1E1B4B), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Bottom Composer Bar
        Surface(
            color = Color.White,
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = {
                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("cloud_chat_attach_photo_btn")
                ) {
                    Icon(Icons.Default.Photo, contentDescription = "إرفاق صورة", tint = Color(0xFF4F46E5))
                }
                IconButton(
                    onClick = { showAttachLinkDialog = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("cloud_chat_attach_link_btn")
                ) {
                    Icon(Icons.Default.AttachFile, contentDescription = "إرفاق ملف أو رابط", tint = Color(0xFF4F46E5))
                }

                OutlinedTextField(
                    value = messageInput,
                    onValueChange = { messageInput = it },
                    placeholder = { Text("اكتب رسالة لدفعتك...", fontSize = 13.sp) },
                    maxLines = 3,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cloud_chat_message_input")
                )

                FilledIconButton(
                    onClick = {
                        if (isSending) return@FilledIconButton
                        val textToSend = messageInput.trim()
                        val attType = when {
                            pendingImageBase64 != null -> "IMAGE"
                            pendingFileUrl != null -> "LINK"
                            else -> "NONE"
                        }
                        if (textToSend.isBlank() && attType == "NONE") return@FilledIconButton
                        isSending = true
                        val replySnapshot = replyPreview
                        val imgSnapshot = pendingImageBase64
                        val fileTitleSnapshot = pendingFileTitle
                        val fileUrlSnapshot = pendingFileUrl
                        messageInput = ""
                        replyPreview = null
                        pendingImageBase64 = null
                        pendingFileTitle = null
                        pendingFileUrl = null
                        scope.launch {
                            val res = cohortRepo.sendMessage(
                                rawCohortId = activeCohortId,
                                senderName = displayName,
                                text = textToSend,
                                replyToPreview = replySnapshot,
                                attachmentType = attType,
                                attachmentName = fileTitleSnapshot,
                                attachmentPreviewBase64 = imgSnapshot,
                                attachmentUrl = fileUrlSnapshot
                            )
                            isSending = false
                            res.onFailure { err ->
                                Toast.makeText(context, err.localizedMessage ?: "تعذر إرسال الرسالة", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    enabled = !isSending,
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xFF4F46E5)),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("cloud_chat_send_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "إرسال", tint = Color.White)
                }
            }
        }
    }

    // Create Custom Cohort Room Dialog
    if (showCreateRoomDialog) {
        var newRoomTitle by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateRoomDialog = false },
            title = { Text("إنشاء غرفة دفعة جديدة 🎓", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newRoomTitle,
                    onValueChange = { newRoomTitle = it },
                    label = { Text("اسم الغرفة (مثال: دفعة 3 ثانوي علمي علوم - فيزياء)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val title = newRoomTitle.trim()
                        if (title.length >= 3) {
                            val slug = "room_${System.currentTimeMillis().toString().takeLast(6)}"
                            activeRoomTitle = title
                            activeCohortId = slug
                            showCreateRoomDialog = false
                        }
                    }
                ) { Text("إنشاء والدخول") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateRoomDialog = false }) { Text("إلغاء") }
            }
        )
    }

    // Attach File / Study Link Dialog
    if (showAttachLinkDialog) {
        var titleInput by remember { mutableStateOf("") }
        var urlInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAttachLinkDialog = false },
            title = { Text("مشاركة ملف PDF أو رابط ملخص 📎", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = { Text("عنوان الملف أو الملخص") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("الرابط (https://...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val url = urlInput.trim()
                        if (url.startsWith("http://") || url.startsWith("https://")) {
                            pendingFileTitle = titleInput.trim().ifBlank { "ملف دراسي مشترك" }
                            pendingFileUrl = url
                            showAttachLinkDialog = false
                        } else {
                            Toast.makeText(context, "أدخل رابطاً يبدأ بـ https://", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) { Text("إرفاق") }
            },
            dismissButton = {
                TextButton(onClick = { showAttachLinkDialog = false }) { Text("إلغاء") }
            }
        )
    }
}

@Composable
private fun CloudChatMessageBubble(
    message: CloudCohortMessage,
    isMe: Boolean,
    showReactionPicker: Boolean,
    onToggleReactionPicker: () -> Unit,
    onReact: (String) -> Unit,
    onReply: () -> Unit,
    onDelete: () -> Unit,
    onOpenLink: (String) -> Unit
) {
    val timeText = remember(message.createdAt) {
        val date = message.createdAt?.toDate()
        if (date != null) SimpleDateFormat("hh:mm a", Locale("ar")).format(date) else "الآن"
    }
    val decodedBitmap = remember(message.attachmentPreviewBase64) {
        message.attachmentPreviewBase64?.let { b64 ->
            runCatching {
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }.getOrNull()
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMe) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isMe) 18.dp else 4.dp,
                bottomEnd = if (isMe) 4.dp else 18.dp
            ),
            color = if (isMe) Color(0xFF4F46E5) else Color.White,
            shadowElevation = 2.dp,
            border = if (isMe) null else BorderStroke(1.dp, Color(0xFFE2E8F0)),
            modifier = Modifier
                .widthIn(max = 310.dp)
                .clickable { onToggleReactionPicker() }
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(if (isMe) Color.White.copy(alpha = 0.2f) else Color(0xFF4F46E5).copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = message.senderInitial.ifBlank { "ط" },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = if (isMe) Color.White else Color(0xFF4F46E5)
                        )
                    }
                    Text(
                        text = message.senderName,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isMe) Color(0xFFE0E7FF) else Color(0xFF4F46E5),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = timeText,
                        fontSize = 10.sp,
                        color = if (isMe) Color.White.copy(alpha = 0.7f) else Color(0xFF94A3B8)
                    )
                }

                if (!message.replyToPreview.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isMe) Color.White.copy(alpha = 0.14f) else Color(0xFFF1F5F9),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "↩️ ${message.replyToPreview}",
                            fontSize = 11.sp,
                            color = if (isMe) Color(0xFFE0E7FF) else Color(0xFF475569),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }

                if (decodedBitmap != null) {
                    Image(
                        bitmap = decodedBitmap.asImageBitmap(),
                        contentDescription = "صورة مرفقة",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 210.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }

                if (!message.attachmentUrl.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isMe) Color.White.copy(alpha = 0.18f) else Color(0xFFE0E7FF),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenLink(message.attachmentUrl) }
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Default.AttachFile,
                                contentDescription = "فتح المرفق",
                                tint = if (isMe) Color.White else Color(0xFF4F46E5),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = message.attachmentName ?: "افتح الملف / الرابط المشترك",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isMe) Color.White else Color(0xFF1E1B4B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (message.text.isNotBlank()) {
                    Text(
                        text = message.text,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = if (isMe) Color.White else Color(0xFF0F172A)
                    )
                }

                // Reactions row
                if (message.reactions.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        message.reactions.forEach { (emoji, count) ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (isMe) Color.White.copy(alpha = 0.22f) else Color(0xFFF1F5F9),
                                modifier = Modifier.clickable { onReact(emoji) }
                            ) {
                                Text(
                                    text = "$emoji $count",
                                    fontSize = 11.sp,
                                    color = if (isMe) Color.White else Color(0xFF0F172A),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Quick reaction & reply/delete action bar on tap
        if (showReactionPicker) {
            Spacer(modifier = Modifier.height(4.dp))
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0xFF0F172A),
                shadowElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QUICK_REACTION_EMOJIS.forEach { emoji ->
                        Text(
                            text = emoji,
                            fontSize = 18.sp,
                            modifier = Modifier
                                .clickable { onReact(emoji) }
                                .padding(horizontal = 3.dp)
                        )
                    }
                    IconButton(onClick = onReply, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = "رد", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    if (isMe) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "حذف", tint = Color(0xFFFCA5A5), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
