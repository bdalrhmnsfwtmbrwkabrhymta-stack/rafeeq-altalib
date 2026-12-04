package com.example.domain.pomodoro

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun PomodoroStrictAppLockSection(
    isTimerRunning: Boolean,
    remainingSeconds: Int,
    accentColor: Color = Color(0xFF1565C0),
    onStrictRejectionTriggered: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(Unit) {
        AppFocusManager.ensureInitialized(context)
        PomodoroService.restorePersistedSessionIfNeeded(context)
    }

    val appLockEnabled by AppFocusManager.appLockEnabledFlow.collectAsState()
    val strictModeEnabled by AppFocusManager.strictModeEnabledFlow.collectAsState()
    val blockSettingsTamper by AppFocusManager.blockSettingsTamperFlow.collectAsState()
    val lockedPackages by AppFocusManager.lockedPackagesFlow.collectAsState()
    val lastBlockedApp by AppFocusManager.lastBlockedAppWarningFlow.collectAsState()

    var hasUsagePermission by remember { mutableStateOf(AppFocusManager.hasUsageStatsPermission(context)) }
    var hasOverlayPermission by remember { mutableStateOf(AppFocusManager.hasOverlayPermission(context)) }
    var hasAccessibilityPermission by remember { mutableStateOf(AppFocusManager.isAccessibilityServiceEnabled(context)) }
    var hasBatteryExemption by remember { mutableStateOf(AppFocusManager.isIgnoringBatteryOptimizations(context)) }
    var hasDeviceAdmin by remember { mutableStateOf(AppFocusManager.isDeviceAdminActive(context)) }
    var showAppPickerDialog by remember { mutableStateOf(false) }

    val isStrictEnforcedNow = remember(isTimerRunning, appLockEnabled, strictModeEnabled, remainingSeconds) {
        AppFocusManager.isStrictLockCurrentlyEnforced(context)
    }

    // Refresh permission status whenever user returns from system settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasUsagePermission = AppFocusManager.hasUsageStatsPermission(context)
                hasOverlayPermission = AppFocusManager.hasOverlayPermission(context)
                hasAccessibilityPermission = AppFocusManager.isAccessibilityServiceEnabled(context)
                hasBatteryExemption = AppFocusManager.isIgnoringBatteryOptimizations(context)
                hasDeviceAdmin = AppFocusManager.isDeviceAdminActive(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(appLockEnabled) {
        while (appLockEnabled) {
            hasUsagePermission = AppFocusManager.hasUsageStatsPermission(context)
            hasOverlayPermission = AppFocusManager.hasOverlayPermission(context)
            hasAccessibilityPermission = AppFocusManager.isAccessibilityServiceEnabled(context)
            hasBatteryExemption = AppFocusManager.isIgnoringBatteryOptimizations(context)
            hasDeviceAdmin = AppFocusManager.isDeviceAdminActive(context)
            delay(1500L)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Alert banner if a locked app was recently intercepted
        AnimatedVisibility(visible = !lastBlockedApp.isNullOrBlank()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = null,
                        tint = Color(0xFFDC2626),
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "🚫 تم صد محاولة فتح «${lastBlockedApp ?: ""}» وإغلاقه فوراً لأن وقت المؤقت لم ينتهِ بعد!",
                        color = Color(0xFF991B1B),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { AppFocusManager.clearBlockedAppWarning() },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "إغلاق",
                            tint = Color(0xFF991B1B),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Main App Lock Configuration Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = if (isStrictEnforcedNow) 2.dp else 1.dp,
                    color = if (isStrictEnforcedNow) Color(0xFFDC2626) else accentColor.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(20.dp)
                ),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isStrictEnforcedNow) {
                    Color(0xFFFFF5F5)
                } else {
                    MaterialTheme.colorScheme.surface
                }
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isStrictEnforcedNow) Color(0xFFFEE2E2)
                                    else accentColor.copy(alpha = 0.12f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isStrictEnforcedNow) Icons.Default.Lock else Icons.Default.Security,
                                contentDescription = null,
                                tint = if (isStrictEnforcedNow) Color(0xFFDC2626) else accentColor,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "قفل التطبيقات الصارم",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 15.sp,
                                    color = if (isStrictEnforcedNow) Color(0xFF991B1B) else MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    color = if (appLockEnabled) Color(0xFFDCFCE7) else Color(0xFFF1F5F9),
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        text = if (appLockEnabled) "${lockedPackages.size} تطبيق مقيد" else "متوقف",
                                        color = if (appLockEnabled) Color(0xFF166534) else Color(0xFF64748B),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = if (isStrictEnforcedNow) {
                                    "🔒 القفل نشط الآن — ممنوع فتح التطبيقات أو إيقاف المؤقت حتى ينتهي الوقت!"
                                } else {
                                    "حدد التطبيقات التي تُغلق فوراً ولا تفتح بأي طريقة حتى ينتهي المؤقت"
                                },
                                fontSize = 12.sp,
                                color = if (isStrictEnforcedNow) Color(0xFFB91C1C) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Switch(
                        checked = appLockEnabled,
                        onCheckedChange = { wantEnabled ->
                            if (!wantEnabled && isStrictEnforcedNow) {
                                val msg = "🔒 لا يمكن إيقاف قفل التطبيقات أثناء عمل المؤقت الصارم! انتظر حتى ينتهي الوقت المتبقي."
                                onStrictRejectionTriggered(msg)
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                return@Switch
                            }
                            if (wantEnabled && !hasUsagePermission) {
                                AppFocusManager.setAppLockEnabled(context, true)
                                Toast.makeText(
                                    context,
                                    "يرجى منح إذن رصد التطبيقات لتفعيل القفل الفوري 🔒",
                                    Toast.LENGTH_LONG
                                ).show()
                                AppFocusManager.openUsageStatsSettings(context)
                            } else {
                                AppFocusManager.setAppLockEnabled(context, wantEnabled)
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = if (isStrictEnforcedNow) Color(0xFFDC2626) else accentColor
                        )
                    )
                }

                // Expanded details when App Lock is enabled
                AnimatedVisibility(visible = appLockEnabled) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        // 5-Step Smart Permission Wizard + Android 13+ Restricted Settings Helper
                        var showRestrictedHelpDialog by remember { mutableStateOf(false) }
                        val completedStepsCount = listOf(
                            hasUsagePermission,
                            hasOverlayPermission,
                            hasAccessibilityPermission,
                            hasBatteryExemption,
                            hasDeviceAdmin
                        ).count { it }
                        val allFiveGranted = completedStepsCount == 5

                        // Android 13+ (API 33+) Restricted Settings Proactive Guidance Card
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            (!hasUsagePermission || !hasOverlayPermission || !hasAccessibilityPermission)
                        ) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.Warning,
                                            contentDescription = null,
                                            tint = Color(0xFFD97706),
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "🔓 تنبيه مهم لأندرويد 13+ (حل رسالة الإعدادات المقيدة)",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 12.5.sp,
                                            color = Color(0xFF92400E)
                                        )
                                    }
                                    Text(
                                        text = "قبل تفعيل خدمة إمكانية الوصول أو بيانات الاستخدام، إذا ظهر لك خيار رمادي أو «إعداد مقيد»: افتح صفحة معلومات التطبيق واضغط على القائمة (⋮) بالأعلى واختر «إزالة التقييد / السماح بالإعدادات المقيدة».",
                                        fontSize = 11.5.sp,
                                        color = Color(0xFF78350F),
                                        lineHeight = 17.sp
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                Toast.makeText(
                                                    context,
                                                    "اضغط الثلاث نقاط (⋮) بأعلى الشاشة واختر «السماح بالإعدادات المقيدة»",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                                AppFocusManager.openAppDetailsForRestrictedSettings(context)
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706))
                                        ) {
                                            Text(
                                                text = "فتح معلومات التطبيق (لفك التقييد من ⋮)",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { showRestrictedHelpDialog = true },
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text(
                                                text = "الشرح",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF92400E)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 5-Step Ordered Permission Setup Wizard Card
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (allFiveGranted) Color(0xFFECFDF5) else Color(0xFFF8FAFC)
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "🛡️ معالج تفعيل أذونات الحظر الصارم ($completedStepsCount/5)",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.sp,
                                        color = if (allFiveGranted) Color(0xFF065F46) else Color(0xFF1E293B)
                                    )
                                    Surface(
                                        color = if (allFiveGranted) Color(0xFFD1FAE5) else Color(0xFFE2E8F0),
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(
                                            text = if (allFiveGranted) "مكتمل 100% ✅" else "خطوات الإعداد",
                                            color = if (allFiveGranted) Color(0xFF065F46) else Color(0xFF475569),
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                PermissionStepRow(
                                    stepNumber = "1",
                                    title = "إذن الوصول لبيانات الاستخدام",
                                    subtitle = "رصد فتح التطبيقات المحظورة بالخلفية (Usage Stats)",
                                    isGranted = hasUsagePermission,
                                    accentColor = accentColor,
                                    onClick = { AppFocusManager.openUsageStatsSettings(context) }
                                )

                                PermissionStepRow(
                                    stepNumber = "2",
                                    title = "إذن الظهور فوق التطبيقات الأخرى",
                                    subtitle = "عرض شاشة الحظر الكاملة فوراً فوق التطبيق المحظور",
                                    isGranted = hasOverlayPermission,
                                    accentColor = accentColor,
                                    onClick = { AppFocusManager.openOverlaySettings(context) }
                                )

                                PermissionStepRow(
                                    stepNumber = "3",
                                    title = "إذن خدمة إمكانية الوصول",
                                    subtitle = "حظر فوري 0ms ومنع فرض الإيقاف أو التلاعب بالإعدادات",
                                    isGranted = hasAccessibilityPermission,
                                    accentColor = accentColor,
                                    onClick = { AppFocusManager.openAccessibilitySettings(context) }
                                )

                                PermissionStepRow(
                                    stepNumber = "4",
                                    title = "تجاهل تحسين البطارية",
                                    subtitle = "منع النظام من إيقاف خدمة المؤقت والحظر في الخلفية",
                                    isGranted = hasBatteryExemption,
                                    accentColor = accentColor,
                                    onClick = { AppFocusManager.openBatteryOptimizationSettings(context) }
                                )

                                PermissionStepRow(
                                    stepNumber = "5",
                                    title = "تفعيل مسؤول الجهاز (الوضع الصارم)",
                                    subtitle = "منع إلغاء تثبيت تطبيق مُتعلِّم أثناء عمل مؤقت المذاكرة",
                                    isGranted = hasDeviceAdmin,
                                    accentColor = accentColor,
                                    onClick = { AppFocusManager.openDeviceAdminSettings(context) }
                                )
                            }
                        }

                        if (showRestrictedHelpDialog) {
                            AlertDialog(
                                onDismissRequest = { showRestrictedHelpDialog = false },
                                title = {
                                    Text(
                                        text = "🔓 خطوات تفعيل الإعدادات المقيدة في أندرويد 13+",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp
                                    )
                                },
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = "في أنظمة Android 13 وما فوق، يقيد النظام تفعيل إمكانية الوصول أو بيانات الاستخدام للتطبيقات المثبتة خارج المتجر حتى تسمح بها يدوياً لمرة واحدة فقط:",
                                            fontSize = 13.sp,
                                            color = Color(0xFF1E293B),
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "١. اضغط على زر «فتح معلومات التطبيق» بالأسفل.\n" +
                                                "٢. اضغط على أيقونة الثلاث نقاط (⋮) في أعلى زاوية الشاشة (أو في أسفل الشاشة في بعض الهواتف).\n" +
                                                "٣. اختر «السماح بالإعدادات المقيدة» أو «إزالة التقييد» وأكد ببصمة/قفل الهاتف.\n" +
                                                "٤. ارجع الآن لتفعيل الأذونات الخمسة بالترتيب بكل سهولة ✅",
                                            fontSize = 13.sp,
                                            lineHeight = 20.sp
                                        )
                                    }
                                },
                                confirmButton = {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                Toast.makeText(
                                                    context,
                                                    "اضغط الثلاث نقاط (⋮) بأعلى الشاشة واختر «السماح بالإعدادات المقيدة»",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                                AppFocusManager.openAppDetailsForRestrictedSettings(context)
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Text("١. فتح معلومات التطبيق (لفك القيد من ⋮)", fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = { AppFocusManager.openAccessibilitySettings(context) },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Text("٢. فتح إعدادات إمكانية الوصول مباشرة", fontWeight = FontWeight.Bold)
                                        }
                                        TextButton(
                                            onClick = { showRestrictedHelpDialog = false },
                                            modifier = Modifier.align(Alignment.CenterHorizontally)
                                        ) {
                                            Text("تم، إغلاق")
                                        }
                                    }
                                }
                            )
                        }

                        // Select Locked Apps Button
                        Button(
                            onClick = { showAppPickerDialog = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isStrictEnforcedNow) Color(0xFF475569) else accentColor
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.Apps,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isStrictEnforcedNow) {
                                    "عرض أو إضافة تطبيقات للقفل (${lockedPackages.size} محدد)"
                                } else {
                                    "تحديد التطبيقات المراد قفلها (${lockedPackages.size} تطبيق محدد)"
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }

                        // Strict Unbreakable Mode Toggle
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (strictModeEnabled) Color(0xFFFEF2F2) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                )
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "🛡️ وضع القفل الصارم (منع إلغاء المؤقت)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = if (strictModeEnabled) Color(0xFF991B1B) else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "يمنع إيقاف المؤقت أو فك القفل أو التراجع حتى ينتهي الوقت حتى لو أغلقت الهاتف وفتحته",
                                    fontSize = 11.sp,
                                    color = if (strictModeEnabled) Color(0xFFB91C1C) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = strictModeEnabled,
                                onCheckedChange = { enabled ->
                                    if (!enabled && isStrictEnforcedNow) {
                                        val msg = "🔒 لا يمكن إلغاء وضع القفل الصارم أثناء عمل المؤقت! انتظر حتى ينتهي الوقت."
                                        onStrictRejectionTriggered(msg)
                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    } else {
                                        AppFocusManager.setStrictModeEnabled(context, enabled)
                                    }
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = Color(0xFFDC2626)
                                )
                            )
                        }

                        // Settings Tamper Protection Toggle
                        AnimatedVisibility(visible = strictModeEnabled) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "🔐 قفل إعدادات النظام أثناء المؤقت",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "يمنع الدخول إلى إعدادات الهاتف لإيقاف التطبيق إجبارياً أثناء جلسة التركيز",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = blockSettingsTamper,
                                    onCheckedChange = { enabled ->
                                        if (!enabled && isStrictEnforcedNow) {
                                            val msg = "🔒 لا يمكن تعطيل حماية الإعدادات أثناء عمل المؤقت الصارم!"
                                            onStrictRejectionTriggered(msg)
                                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                        } else {
                                            AppFocusManager.setBlockSettingsTamper(context, enabled)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAppPickerDialog) {
        PomodoroAppPickerDialog(
            isStrictEnforcedNow = isStrictEnforcedNow,
            accentColor = accentColor,
            onDismiss = { showAppPickerDialog = false },
            onStrictRejection = onStrictRejectionTriggered
        )
    }
}

@Composable
fun PomodoroAppPickerDialog(
    isStrictEnforcedNow: Boolean,
    accentColor: Color = Color(0xFF1565C0),
    onDismiss: () -> Unit,
    onStrictRejection: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val lockedPackages by AppFocusManager.lockedPackagesFlow.collectAsState()

    var allApps by remember { mutableStateOf<List<BlockableApp>>(emptyList()) }
    var isLoadingApps by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("ALL") } // ALL, INSTALLED, SOCIAL, GAMES, SELECTED

    LaunchedEffect(Unit) {
        isLoadingApps = true
        val loaded = withContext(Dispatchers.IO) {
            AppFocusManager.getAllSelectableApps(context)
        }
        allApps = loaded
        isLoadingApps = false
    }

    val filteredApps = remember(allApps, searchQuery, selectedCategory, lockedPackages) {
        allApps.filter { app ->
            val matchesQuery = searchQuery.isBlank() ||
                    app.nameArabic.contains(searchQuery, ignoreCase = true) ||
                    app.packageName.contains(searchQuery, ignoreCase = true)
            val matchesCategory = when (selectedCategory) {
                "INSTALLED" -> app.isInstalledOnDevice
                "SOCIAL" -> app.category == "SOCIAL" || app.category == "VIDEO" || app.category == "BROWSER"
                "GAMES" -> app.category == "GAMES"
                "SELECTED" -> lockedPackages.contains(app.packageName)
                else -> true
            }
            matchesQuery && matchesCategory
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.86f),
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp)
            ) {
                // Top Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "🔒 تحديد التطبيقات المحظورة",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isStrictEnforcedNow) {
                                "المؤقت يعمل الآن: يمكنك إضافة تطبيقات جديدة للقفل، ولا يمكن فك قفل أي تطبيق حتى ينتهي الوقت"
                            } else {
                                "التطبيقات المحددة لن تفتح أبداً طوال فترة تشغيل مؤقت البومودورو"
                            },
                            fontSize = 12.sp,
                            color = if (isStrictEnforcedNow) Color(0xFFDC2626) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "إغلاق")
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Search Field
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("ابحث عن تطبيق (يوتيوب، تيك توك، واتساب، ألعاب...)", fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "مسح")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Category Filter Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val categories = listOf(
                        "ALL" to "الكل (${allApps.size})",
                        "SELECTED" to "المحددة 🔒 (${lockedPackages.size})",
                        "INSTALLED" to "على هاتفك 📱",
                        "SOCIAL" to "سوشيال وفيديو 🌐",
                        "GAMES" to "ألعاب 🎮"
                    )
                    categories.forEach { (key, label) ->
                        FilterChip(
                            selected = selectedCategory == key,
                            onClick = { selectedCategory = key },
                            label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accentColor,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }

                // Quick Select Actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            AppFocusManager.selectOnlySocialMediaApps(context)
                            Toast.makeText(
                                context,
                                "تم تحديد تطبيقات السوشيال ميديا فقط ✅",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("تحديد السوشيال ميديا فقط", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = {
                            val allPkgs = allApps.map { it.packageName }.toSet()
                            AppFocusManager.setLockedPackages(context, lockedPackages + allPkgs)
                        },
                        modifier = Modifier.weight(0.65f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("تحديد الكل", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    if (!isStrictEnforcedNow) {
                        TextButton(
                            onClick = {
                                AppFocusManager.setLockedPackages(context, emptySet())
                            }
                        ) {
                            Text("إلغاء الكل", fontSize = 11.sp, color = Color(0xFFDC2626))
                        }
                    }
                }

                // Mandatory Whitelist reassurance badge
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp),
                    color = Color(0xFFF0FDF4),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = "🛡️ القائمة البيضاء الإجبارية: تطبيق مُتعلِّم، تطبيق الهاتف والمكالمات الطارئة، والشاشة الرئيسية مستثناة دائماً لحمايتك.",
                        fontSize = 10.5.sp,
                        color = Color(0xFF166534),
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                // App List
                if (isLoadingApps) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("جاري فحص التطبيقات المثبتة على الهاتف...", fontSize = 14.sp)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filteredApps, key = { it.packageName }) { app ->
                            val isLocked = lockedPackages.contains(app.packageName)
                            AppPickerRowItem(
                                app = app,
                                isLocked = isLocked,
                                isStrictEnforcedNow = isStrictEnforcedNow,
                                accentColor = accentColor,
                                onToggle = {
                                    if (isLocked && isStrictEnforcedNow) {
                                        val msg = "🔒 لا يمكن فك قفل «${app.nameArabic}» أثناء عمل المؤقت الصارم! انتظر حتى ينتهي الوقت."
                                        onStrictRejection(msg)
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    } else {
                                        AppFocusManager.toggleLockedPackage(context, app.packageName)
                                    }
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "حفظ وتطبيق القفل (${lockedPackages.size} تطبيق)",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun AppPickerRowItem(
    app: BlockableApp,
    isLocked: Boolean,
    isStrictEnforcedNow: Boolean,
    accentColor: Color,
    onToggle: () -> Unit
) {
    val context = LocalContext.current
    val iconBitmap = remember(app.packageName) {
        AppFocusManager.getAppIcon(context, app.packageName)?.toComposeImageBitmap()
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onToggle() },
        color = if (isLocked) accentColor.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap,
                    contentDescription = app.nameArabic,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            when (app.category) {
                                "GAMES" -> Color(0xFF7C3AED).copy(alpha = 0.15f)
                                "VIDEO" -> Color(0xFFDC2626).copy(alpha = 0.15f)
                                else -> accentColor.copy(alpha = 0.15f)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when (app.category) {
                            "GAMES" -> Icons.Default.SportsEsports
                            "VIDEO" -> Icons.Default.VideoLibrary
                            else -> Icons.Default.Apps
                        },
                        contentDescription = null,
                        tint = when (app.category) {
                            "GAMES" -> Color(0xFF7C3AED)
                            "VIDEO" -> Color(0xFFDC2626)
                            else -> accentColor
                        },
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = app.nameArabic,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (app.isInstalledOnDevice) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            color = Color(0xFFDBEAFE),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "مثبت",
                                color = Color(0xFF1E40AF),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Text(
                    text = app.packageName,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Checkbox(
                checked = isLocked,
                onCheckedChange = { onToggle() },
                enabled = !(isLocked && isStrictEnforcedNow),
                colors = CheckboxDefaults.colors(
                    checkedColor = if (isStrictEnforcedNow) Color(0xFFDC2626) else accentColor
                )
            )
        }
    }
}

@Composable
fun StrictLockBlockedActionDialog(
    message: String,
    remainingSeconds: Int,
    onDismiss: () -> Unit
) {
    val h = remainingSeconds / 3600
    val m = (remainingSeconds % 3600) / 60
    val s = remainingSeconds % 60
    val formatted = if (h > 0) "%02d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFEE2E2)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = Color(0xFFDC2626),
                    modifier = Modifier.size(34.dp)
                )
            }
        },
        title = {
            Text(
                text = "🔒 القفل الصارم نشط — لا يمكن التراجع!",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 18.sp,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = message,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 21.sp
                )
                Surface(
                    color = Color(0xFFFEF2F2),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "⏳ انتظر حتى ينتهي المؤقت المتبقي:",
                            fontSize = 12.sp,
                            color = Color(0xFF991B1B)
                        )
                        Text(
                            text = formatted,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFFDC2626)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("حسناً، سأواصل المذاكرة حتى ينتهي الوقت 💪", fontWeight = FontWeight.Bold)
            }
        }
    )
}

private fun Drawable.toComposeImageBitmap(): ImageBitmap? {
    return try {
        if (this is BitmapDrawable && bitmap != null) {
            return bitmap.asImageBitmap()
        }
        val w = if (intrinsicWidth > 0) intrinsicWidth.coerceAtMost(128) else 96
        val h = if (intrinsicHeight > 0) intrinsicHeight.coerceAtMost(128) else 96
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        setBounds(0, 0, canvas.width, canvas.height)
        draw(canvas)
        bmp.asImageBitmap()
    } catch (_: Exception) {
        null
    }
}

@Composable
private fun PermissionStepRow(
    stepNumber: String,
    title: String,
    subtitle: String,
    isGranted: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() },
        color = if (isGranted) Color(0xFFF0FDF4) else Color.White,
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = if (isGranted) Color(0xFF86EFAC) else Color(0xFFE2E8F0),
                    shape = RoundedCornerShape(12.dp)
                )
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(if (isGranted) Color(0xFF16A34A) else accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (isGranted) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text(
                            text = stepNumber,
                            color = accentColor,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        color = if (isGranted) Color(0xFF14532D) else Color(0xFF0F172A)
                    )
                    Text(
                        text = subtitle,
                        fontSize = 10.5.sp,
                        color = if (isGranted) Color(0xFF166534) else Color(0xFF64748B)
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Surface(
                color = if (isGranted) Color(0xFFDCFCE7) else accentColor,
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = if (isGranted) "مفعل ✅" else "تفعيل",
                    color = if (isGranted) Color(0xFF15803D) else Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

