package com.example.domain.pomodoro

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Instant 0-millisecond WindowManager System Overlay Lock Shield (`TYPE_APPLICATION_OVERLAY`).
 * Blocks touch and visual access to any locked app immediately upon launch or screen unlock,
 * leaving zero gap or loophole even on devices that delay background activity launches.
 */
object PomodoroOverlayShieldManager {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var overlayView: View? = null
    private var windowManager: WindowManager? = null
    private var countdownTextView: TextView? = null
    private var titleTextView: TextView? = null
    private var subtitleTextView: TextView? = null
    private var tickRunnable: Runnable? = null

    fun showShield(context: Context, decision: BlockDecision) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
            return
        }
        val appCtx = context.applicationContext ?: context
        mainHandler.post {
            try {
                if (overlayView != null) {
                    updateOverlayContent(appCtx, decision)
                    return@post
                }

                val wm = appCtx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return@post
                windowManager = wm

                val rootContainer = object : FrameLayout(appCtx) {
                    override fun dispatchKeyEvent(event: KeyEvent?): Boolean {
                        if (event?.keyCode == KeyEvent.KEYCODE_BACK) {
                            // Pressing Back on the shield goes to Home screen, never to the locked app!
                            AppFocusManager.goHomeScreen(appCtx)
                            dismissShieldWithDelay(350L)
                            return true
                        }
                        return super.dispatchKeyEvent(event)
                    }
                }.apply {
                    setBackgroundColor(Color.parseColor("#F50D1322"))
                    isClickable = true
                    isFocusable = true
                    isFocusableInTouchMode = true
                }

                val cardLayout = LinearLayout(appCtx).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    val pad = dp(appCtx, 24)
                    setPadding(pad, pad, pad, pad)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(appCtx, 28).toFloat()
                        setColor(Color.parseColor("#182238"))
                        setStroke(dp(appCtx, 2), Color.parseColor("#EF4444"))
                    }
                }

                val lockBadge = TextView(appCtx).apply {
                    text = if (decision.isSettingsTamperAttempt) "🛡️" else "🔒"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 48f)
                    gravity = Gravity.CENTER
                }

                val headerChip = TextView(appCtx).apply {
                    text = "قفل التركيز الصارم نشط • ممنوع الفتح"
                    setTextColor(Color.parseColor("#FCA5A5"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setTypeface(typeface, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    val hPad = dp(appCtx, 14)
                    val vPad = dp(appCtx, 6)
                    setPadding(hPad, vPad, hPad, vPad)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(appCtx, 50).toFloat()
                        setColor(Color.parseColor("#3B1622"))
                    }
                }

                val titleTv = TextView(appCtx).apply {
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
                    setTypeface(typeface, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    setPadding(0, dp(appCtx, 14), 0, dp(appCtx, 6))
                }
                titleTextView = titleTv

                val subTv = TextView(appCtx).apply {
                    setTextColor(Color.parseColor("#CBD5E1"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    gravity = Gravity.CENTER
                    setPadding(0, 0, 0, dp(appCtx, 16))
                }
                subtitleTextView = subTv

                val timerBox = LinearLayout(appCtx).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    val pad = dp(appCtx, 16)
                    setPadding(pad, pad, pad, pad)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(appCtx, 20).toFloat()
                        setColor(Color.parseColor("#0F172A"))
                        setStroke(dp(appCtx, 1), Color.parseColor("#334155"))
                    }
                }

                val timerLabel = TextView(appCtx).apply {
                    text = "⏳ الوقت المتبقي لفك قفل التطبيقات:"
                    setTextColor(Color.parseColor("#94A3B8"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    gravity = Gravity.CENTER
                }

                val timerValueTv = TextView(appCtx).apply {
                    setTextColor(Color.parseColor("#38BDF8"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 38f)
                    setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    setPadding(0, dp(appCtx, 4), 0, 0)
                }
                countdownTextView = timerValueTv

                timerBox.addView(timerLabel)
                timerBox.addView(timerValueTv)

                val returnStudyBtn = Button(appCtx).apply {
                    text = "📖 العودة لشاشة مؤقت المذاكرة"
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    setTypeface(typeface, Typeface.BOLD)
                    isAllCaps = false
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(appCtx, 16).toFloat()
                        setColor(Color.parseColor("#2563EB"))
                    }
                    setOnClickListener {
                        AppFocusManager.bringAppToFront(appCtx, decision.appDisplayName)
                        dismissShieldWithDelay(250L)
                    }
                }

                val goHomeBtn = Button(appCtx).apply {
                    text = "🏠 الخروج للشاشة الرئيسية للهاتف"
                    setTextColor(Color.parseColor("#E2E8F0"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    isAllCaps = false
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(appCtx, 16).toFloat()
                        setColor(Color.parseColor("#334155"))
                    }
                    setOnClickListener {
                        AppFocusManager.goHomeScreen(appCtx)
                        dismissShieldWithDelay(350L)
                    }
                }

                val btnParams1 = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(appCtx, 52)
                ).apply {
                    topMargin = dp(appCtx, 18)
                }

                val btnParams2 = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(appCtx, 48)
                ).apply {
                    topMargin = dp(appCtx, 10)
                }

                val timerBoxParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )

                cardLayout.addView(lockBadge)
                cardLayout.addView(headerChip)
                cardLayout.addView(titleTv)
                cardLayout.addView(subTv)
                cardLayout.addView(timerBox, timerBoxParams)
                cardLayout.addView(returnStudyBtn, btnParams1)
                cardLayout.addView(goHomeBtn, btnParams2)

                val cardParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER
                ).apply {
                    val margin = dp(appCtx, 22)
                    setMargins(margin, margin, margin, margin)
                }

                rootContainer.addView(cardLayout, cardParams)

                val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }

                val wmParams = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    layoutType,
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                            WindowManager.LayoutParams.FLAG_FULLSCREEN or
                            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.CENTER
                }

                updateOverlayContent(appCtx, decision)
                wm.addView(rootContainer, wmParams)
                overlayView = rootContainer
                startLiveCountdownTicker(appCtx)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun updateOverlayContent(context: Context, decision: BlockDecision) {
        if (decision.isSettingsTamperAttempt) {
            titleTextView?.text = "🚫 ممنوع إلغاء المؤقت من الإعدادات!"
            subtitleTextView?.text = "وضع القفل الصارم مفعل! لا يمكن الدخول لإعدادات النظام أو إيقاف التطبيق حتى ينتهي وقت مؤقت البومودورو بالكامل."
        } else {
            titleTextView?.text = "🚫 تطبيق «${decision.appDisplayName}» مقفل!"
            subtitleTextView?.text = "لسه وقت المؤقت مخلصش! هذا التطبيق محظور تماماً أثناء جلسة المذاكرة ولا يمكن فتحه بأي طريقة حتى ينتهي المؤقت."
        }
        val rem = AppFocusManager.getEffectiveRemainingSeconds(context)
        countdownTextView?.text = formatSeconds(rem)
    }

    private fun startLiveCountdownTicker(context: Context) {
        tickRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = object : Runnable {
            override fun run() {
                if (overlayView == null) return
                val rem = AppFocusManager.getEffectiveRemainingSeconds(context)
                if (rem <= 0 || !AppFocusManager.isAppLockSessionActiveNow(context)) {
                    dismissShield()
                    return
                }
                countdownTextView?.text = formatSeconds(rem)
                mainHandler.postDelayed(this, 500L)
            }
        }
        tickRunnable = runnable
        mainHandler.post(runnable)
    }

    fun dismissShieldWithDelay(delayMs: Long) {
        mainHandler.postDelayed({
            dismissShield()
        }, delayMs)
    }

    fun dismissShield() {
        mainHandler.post {
            tickRunnable?.let { mainHandler.removeCallbacks(it) }
            tickRunnable = null
            val view = overlayView
            overlayView = null
            countdownTextView = null
            titleTextView = null
            subtitleTextView = null
            if (view != null) {
                runCatching {
                    windowManager?.removeViewImmediate(view)
                }
            }
        }
    }

    private fun formatSeconds(sec: Int): String {
        val total = sec.coerceAtLeast(0)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) {
            "%02d:%02d:%02d".format(h, m, s)
        } else {
            "%02d:%02d".format(m, s)
        }
    }

    private fun dp(context: Context, value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }
}
