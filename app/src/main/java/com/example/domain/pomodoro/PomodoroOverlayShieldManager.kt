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
 * شاشة الحظر الفوري الكاملة (Real Full-Screen Blocking Overlay)
 * تعمل عبر TYPE_APPLICATION_OVERLAY (مع إذن الظهور فوق التطبيقات)
 * أو عبر TYPE_ACCESSIBILITY_OVERLAY مباشرة من خدمة إمكانية الوصول (StrictFocusAccessibilityService)
 * وتغطي الشاشة بالكامل فور فتح أي تطبيق محظور مع عرض الوقت المتبقي وعبارة تحفيزية وزر واحد للعودة لشاشة المؤقت في «مُتعلِّم».
 */
object PomodoroOverlayShieldManager {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var overlayView: View? = null
    private var activeWindowManager: WindowManager? = null
    private var countdownTextView: TextView? = null
    private var titleTextView: TextView? = null
    private var subtitleTextView: TextView? = null
    private var quoteTextView: TextView? = null
    private var tickRunnable: Runnable? = null

    private val MOTIVATIONAL_QUOTES = listOf(
        "«كل دقيقة تركيز الآن تصنع تفوقك يوم النتيجة — لا تستسلم للمشتتات! 💪»",
        "«حلمك يستحق أن تصبر عن الهاتف قليلاً.. ركّز الآن وستفخر بنفسك لاحقاً 🌟»",
        "«الناجحون يلتزمون بوقت مذاكرتهم حتى النهاية — أنت قدّها! 🚀»",
        "«لن يخذلك الله وأنت تجتهد وتقاوم الكسل والمشتتات من أجل مستقبلك 📖»"
    )

    fun showShield(context: Context, decision: BlockDecision) {
        val canDrawAppOverlay = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)
        val a11yService = StrictFocusAccessibilityService.instance
        if (!canDrawAppOverlay && a11yService == null) {
            return
        }

        val appCtx = context.applicationContext ?: context
        mainHandler.post {
            try {
                if (overlayView != null) {
                    updateOverlayContent(appCtx, decision)
                    return@post
                }

                // Prefer AccessibilityService WindowManager when available or when app overlay is not granted
                val hostContext: Context = if (canDrawAppOverlay) {
                    appCtx
                } else {
                    a11yService ?: appCtx
                }

                val wm = hostContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return@post
                activeWindowManager = wm

                val rootContainer = object : FrameLayout(hostContext) {
                    override fun dispatchKeyEvent(event: KeyEvent?): Boolean {
                        if (event?.keyCode == KeyEvent.KEYCODE_BACK) {
                            // Pressing Back on the blocking overlay returns to the Study Timer inside Mutaallim
                            AppFocusManager.bringAppToFront(appCtx, decision.appDisplayName)
                            dismissShieldWithDelay(250L)
                            return true
                        }
                        return super.dispatchKeyEvent(event)
                    }
                }.apply {
                    setBackgroundColor(Color.parseColor("#FA080D1A"))
                    isClickable = true
                    isFocusable = true
                    isFocusableInTouchMode = true
                }

                val cardLayout = LinearLayout(hostContext).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    val pad = dp(appCtx, 24)
                    setPadding(pad, pad, pad, pad)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(appCtx, 28).toFloat()
                        setColor(Color.parseColor("#131C31"))
                        setStroke(dp(appCtx, 2), Color.parseColor("#EF4444"))
                    }
                }

                val lockBadge = TextView(hostContext).apply {
                    text = if (decision.isSettingsTamperAttempt) "🛡️" else "🔒"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 48f)
                    gravity = Gravity.CENTER
                }

                val headerChip = TextView(hostContext).apply {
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

                val titleTv = TextView(hostContext).apply {
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
                    setTypeface(typeface, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    setPadding(0, dp(appCtx, 14), 0, dp(appCtx, 6))
                }
                titleTextView = titleTv

                val subTv = TextView(hostContext).apply {
                    setTextColor(Color.parseColor("#CBD5E1"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    gravity = Gravity.CENTER
                    setPadding(0, 0, 0, dp(appCtx, 12))
                }
                subtitleTextView = subTv

                val quoteTv = TextView(hostContext).apply {
                    val quote = MOTIVATIONAL_QUOTES[(System.currentTimeMillis() / 1000L).toInt().let { kotlin.math.abs(it) } % MOTIVATIONAL_QUOTES.size]
                    text = quote
                    setTextColor(Color.parseColor("#FDE047"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                    setTypeface(typeface, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    val pad = dp(appCtx, 12)
                    setPadding(pad, pad, pad, pad)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(appCtx, 14).toFloat()
                        setColor(Color.parseColor("#1E293B"))
                        setStroke(dp(appCtx, 1), Color.parseColor("#F59E0B"))
                    }
                }
                quoteTextView = quoteTv

                val timerBox = LinearLayout(hostContext).apply {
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

                val timerLabel = TextView(hostContext).apply {
                    text = "⏳ الوقت المتبقي للمؤقت:"
                    setTextColor(Color.parseColor("#94A3B8"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    gravity = Gravity.CENTER
                }

                val timerValueTv = TextView(hostContext).apply {
                    setTextColor(Color.parseColor("#38BDF8"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 40f)
                    setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    setPadding(0, dp(appCtx, 4), 0, 0)
                }
                countdownTextView = timerValueTv

                timerBox.addView(timerLabel)
                timerBox.addView(timerValueTv)

                // Single primary CTA button to return to the Study Timer inside Mutaallim
                val returnStudyBtn = Button(hostContext).apply {
                    text = "📖 العودة لشاشة المؤقت في مُتعلِّم"
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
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

                val quoteParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(appCtx, 14)
                }

                val timerBoxParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )

                val btnParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(appCtx, 54)
                ).apply {
                    topMargin = dp(appCtx, 20)
                }

                cardLayout.addView(lockBadge)
                cardLayout.addView(headerChip)
                cardLayout.addView(titleTv)
                cardLayout.addView(subTv)
                cardLayout.addView(quoteTv, quoteParams)
                cardLayout.addView(timerBox, timerBoxParams)
                cardLayout.addView(returnStudyBtn, btnParams)

                val cardParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER
                ).apply {
                    val margin = dp(appCtx, 22)
                    setMargins(margin, margin, margin, margin)
                }

                rootContainer.addView(cardLayout, cardParams)

                val layoutType = when {
                    canDrawAppOverlay && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ->
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    !canDrawAppOverlay && a11yService != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1 ->
                        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
                    else -> {
                        @Suppress("DEPRECATION")
                        WindowManager.LayoutParams.TYPE_PHONE
                    }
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
            titleTextView?.text = "🚫 ممنوع إلغاء المؤقت أو تعديل الإعدادات!"
            subtitleTextView?.text = "الوضع الصارم مفعل! لا يمكن إلغاء التثبيت أو فرض الإيقاف أو تعطيل الحماية حتى ينتهي وقت مؤقت المذاكرة."
        } else {
            titleTextView?.text = "🚫 تطبيق «${decision.appDisplayName}» محظور الآن!"
            subtitleTextView?.text = "هذا التطبيق مغلق تماماً أثناء جلسة المذاكرة الجارية ولا يمكن استخدامه حتى ينتهي المؤقت."
        }
        val quote = MOTIVATIONAL_QUOTES[(System.currentTimeMillis() / 1000L).toInt().let { kotlin.math.abs(it) } % MOTIVATIONAL_QUOTES.size]
        quoteTextView?.text = quote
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
            quoteTextView = null
            if (view != null) {
                runCatching {
                    activeWindowManager?.removeViewImmediate(view)
                }
            }
            activeWindowManager = null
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
