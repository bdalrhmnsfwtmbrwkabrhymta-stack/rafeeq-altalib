package com.example.domain.pomodoro

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

class PomodoroLockShieldActivity : ComponentActivity() {

    companion object {
        const val EXTRA_BLOCKED_PACKAGE = "extra_blocked_package"
        const val EXTRA_BLOCKED_APP_NAME = "extra_blocked_app_name"
        const val EXTRA_IS_SETTINGS_TAMPER = "extra_is_settings_tamper"
        const val EXTRA_REMAINING_SECONDS = "extra_remaining_seconds"
    }

    private var blockedPackageState by mutableStateOf("")
    private var blockedAppNameState by mutableStateOf("تطبيق مقيد")
    private var isSettingsTamperState by mutableStateOf(false)
    private var remainingSecondsState by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureLockscreenFlags()
        extractIntentExtras(intent)

        // When this full-screen Activity is visible, we can dismiss the duplicate raw WindowManager overlay
        // and clear the temporary full-screen trigger notification.
        PomodoroOverlayShieldManager.dismissShieldWithDelay(200L)
        AppFocusManager.cancelShieldTriggerNotification(this)

        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                LaunchedEffect(Unit) {
                    delay(350L)
                    AppFocusManager.cancelShieldTriggerNotification(this@PomodoroLockShieldActivity)
                    while (true) {
                        val rem = AppFocusManager.getEffectiveRemainingSeconds(this@PomodoroLockShieldActivity)
                        remainingSecondsState = rem
                        if (rem <= 0 || !AppFocusManager.isAppLockSessionActiveNow(this@PomodoroLockShieldActivity)) {
                            PomodoroOverlayShieldManager.dismissShield()
                            AppFocusManager.cancelShieldTriggerNotification(this@PomodoroLockShieldActivity)
                            finish()
                            break
                        }
                        delay(500L)
                    }
                }

                // Never allow pressing Back to return to the blocked app!
                BackHandler(enabled = true) {
                    PomodoroOverlayShieldManager.dismissShield()
                    AppFocusManager.cancelShieldTriggerNotification(this@PomodoroLockShieldActivity)
                    AppFocusManager.goHomeScreen(this@PomodoroLockShieldActivity)
                    finish()
                }

                LockShieldScreenContent(
                    blockedAppName = blockedAppNameState,
                    isSettingsTamper = isSettingsTamperState,
                    remainingSeconds = remainingSecondsState,
                    subjectName = PomodoroService.currentSubjectName.value,
                    onReturnToPomodoro = {
                        PomodoroOverlayShieldManager.dismissShield()
                        AppFocusManager.cancelShieldTriggerNotification(this@PomodoroLockShieldActivity)
                        AppFocusManager.bringAppToFront(this@PomodoroLockShieldActivity, blockedAppNameState)
                        finish()
                    },
                    onGoHome = {
                        PomodoroOverlayShieldManager.dismissShield()
                        AppFocusManager.cancelShieldTriggerNotification(this@PomodoroLockShieldActivity)
                        AppFocusManager.goHomeScreen(this@PomodoroLockShieldActivity)
                        finish()
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractIntentExtras(intent)
        PomodoroOverlayShieldManager.dismissShieldWithDelay(200L)
        AppFocusManager.cancelShieldTriggerNotification(this)
    }

    private fun extractIntentExtras(intent: Intent?) {
        if (intent == null) return
        blockedPackageState = intent.getStringExtra(EXTRA_BLOCKED_PACKAGE) ?: ""
        blockedAppNameState = intent.getStringExtra(EXTRA_BLOCKED_APP_NAME)
            ?: AppFocusManager.getAppDisplayName(this, blockedPackageState)
        isSettingsTamperState = intent.getBooleanExtra(EXTRA_IS_SETTINGS_TAMPER, false)
        val initialRem = intent.getIntExtra(
            EXTRA_REMAINING_SECONDS,
            AppFocusManager.getEffectiveRemainingSeconds(this)
        )
        remainingSecondsState = initialRem
    }

    private fun configureLockscreenFlags() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(true)
                setTurnScreenOn(true)
            } else {
                @Suppress("DEPRECATION")
                window.addFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                )
            }
        } catch (_: Exception) {}
    }
}

@Composable
private fun LockShieldScreenContent(
    blockedAppName: String,
    isSettingsTamper: Boolean,
    remainingSeconds: Int,
    subjectName: String,
    onReturnToPomodoro: () -> Unit,
    onGoHome: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    val formattedTime = rememberFormattedCountdown(remainingSeconds)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0A0F1D),
                        Color(0xFF151C32),
                        Color(0xFF1E132A)
                    )
                )
            )
            .systemBarsPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 2.dp,
                    brush = Brush.linearGradient(
                        listOf(Color(0xFFEF4444), Color(0xFFF59E0B), Color(0xFF3B82F6))
                    ),
                    shape = RoundedCornerShape(30.dp)
                ),
            shape = RoundedCornerShape(30.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF162035)),
            elevation = CardDefaults.cardElevation(defaultElevation = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Pulsing Lock Icon
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .scale(pulseScale)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFFEF4444).copy(alpha = 0.35f),
                                    Color(0xFF991B1B).copy(alpha = 0.15f)
                                )
                            )
                        )
                        .border(2.dp, Color(0xFFEF4444), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isSettingsTamper) Icons.Default.Shield else Icons.Default.Lock,
                        contentDescription = "Locked",
                        tint = Color(0xFFF87171),
                        modifier = Modifier.size(44.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Surface(
                    color = Color(0xFF3B1622),
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = if (isSettingsTamper) {
                            "🛡️ حماية المؤقت الصارم ضد الإلغاء"
                        } else {
                            "🔒 قفل التطبيقات الصارم نشط الآن"
                        },
                        color = Color(0xFFFCA5A5),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = if (isSettingsTamper) {
                        "لا يمكن الدخول للإعدادات لإيقاف المؤقت!"
                    } else {
                        "تطبيق «$blockedAppName» مقفل الآن!"
                    },
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = if (isSettingsTamper) {
                        "لقد قمت بتفعيل وضع القفل الصارم في مؤقت البومودورو. لا يوجد أي منفذ لإلغاء المؤقت أو فك القفل حتى ينتهي الوقت المحدد للمذاكرة."
                    } else {
                        "لسه وقت المؤقت مخلصش! هذا التطبيق ضمن قائمة التطبيقات المحظورة أثناء جلسة التركيز ($subjectName)، ولن يفتح أبداً إلا بعد انتهاء المؤقت."
                    },
                    color = Color(0xFFCBD5E1),
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 22.sp
                )

                Spacer(modifier = Modifier.height(22.dp))

                // Countdown Box
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color(0xFF334155), RoundedCornerShape(22.dp)),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "⏳ الوقت المتبقي لفك القفل تلقائياً",
                            color = Color(0xFF94A3B8),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = formattedTime,
                            color = Color(0xFF38BDF8),
                            fontSize = 42.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Button(
                    onClick = onReturnToPomodoro,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                ) {
                    Icon(
                        imageVector = Icons.Default.Timer,
                        contentDescription = null,
                        tint = Color.White
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "العودة لشاشة مؤقت البومودورو 📖",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = onGoHome,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFE2E8F0))
                ) {
                    Icon(
                        imageVector = Icons.Default.Home,
                        contentDescription = null,
                        tint = Color(0xFF94A3B8)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "الخروج للشاشة الرئيسية للهاتف",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFE2E8F0)
                    )
                }
            }
        }
    }
}

@Composable
private fun rememberFormattedCountdown(seconds: Int): String {
    val total = seconds.coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) {
        "%02d:%02d:%02d".format(h, m, s)
    } else {
        "%02d:%02d".format(m, s)
    }
}
