package com.example.domain.pomodoro

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * خدمة إمكانية الوصول الصارمة (StrictFocusAccessibilityService):
 * 1. ترصد فوراً (0ms) فتح أي تطبيق في قائمة الحظر وتنفذ GLOBAL_ACTION_HOME مع عرض شاشة الحظر الكاملة (TYPE_APPLICATION_OVERLAY / TYPE_ACCESSIBILITY_OVERLAY).
 * 2. تحمي المؤقت الصارم من أي محاولة لفتح "معلومات التطبيق" أو "إلغاء التثبيت" أو "فرض الإيقاف" أو "تعطيل مسؤول الجهاز" أو "تغيير الوقت والتاريخ" في إعدادات الهاتف.
 */
class StrictFocusAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())

    companion object {
        @Volatile
        var instance: StrictFocusAccessibilityService? = null
            private set

        @Volatile
        private var lastEvictionElapsedMs: Long = 0L

        private val TAMPER_HOST_PACKAGES = setOf(
            "com.android.settings",
            "com.google.android.packageinstaller",
            "com.android.packageinstaller",
            "com.samsung.android.packageinstaller",
            "com.miui.packageinstaller",
            "com.miui.securitycenter",
            "com.coloros.safecenter",
            "com.oplus.safecenter",
            "com.huawei.systemmanager",
            "com.hihonor.systemmanager",
            "com.iqoo.secure",
            "com.vivo.permissionmanager",
            "com.samsung.android.lool"
        )

        private val APP_IDENTITY_KEYWORDS = listOf(
            "متعلم",
            "مُتعلّم",
            "مُتعلِّم",
            "mutaallim",
            "rafiq"
        )

        private val CRITICAL_TAMPER_KEYWORDS = listOf(
            "إلغاء التثبيت",
            "الغاء التثبيت",
            "إيقاف إجباري",
            "ايقاف اجباري",
            "فرض الإيقاف",
            "فرض الايقاف",
            "مسح البيانات",
            "مسؤول الجهاز",
            "مسؤولي الجهاز",
            "تطبيقات مسؤولي الجهاز",
            "إلغاء التفعيل",
            "الغاء التفعيل",
            "التاريخ والوقت",
            "تاريخ ووقت",
            "ضبط الوقت",
            "ضبط التاريخ",
            "uninstall",
            "force stop",
            "clear data",
            "clear storage",
            "device admin",
            "deactivate",
            "date & time",
            "date and time"
        )

        fun performHomeActionIfConnected(): Boolean {
            val svc = instance ?: return false
            return runCatching {
                svc.performGlobalAction(GLOBAL_ACTION_HOME)
            }.getOrDefault(false)
        }

        fun evictSettingsTamperImmediately(context: Context, reasonLabel: String) {
            val svc = instance
            if (svc != null) {
                runCatching {
                    svc.performGlobalAction(GLOBAL_ACTION_BACK)
                    svc.mainHandler.postDelayed({
                        runCatching { svc.performGlobalAction(GLOBAL_ACTION_HOME) }
                    }, 60L)
                }
            }
            val remaining = AppFocusManager.getEffectiveRemainingSeconds(context)
            val decision = BlockDecision(
                shouldBlock = true,
                packageName = "com.android.settings",
                appDisplayName = reasonLabel,
                isSettingsTamperAttempt = true,
                remainingSeconds = remaining
            )
            AppFocusManager.enforceImmediateBlock(context, decision)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        AppFocusManager.ensureInitialized(this)
        PomodoroService.restorePersistedSessionIfNeeded(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg.isBlank()) return

        // Never block our own app or mandatory whitelisted system/dialer/launcher packages
        if (pkg == packageName || AppFocusManager.isMandatoryWhitelistedPackage(this, pkg)) {
            return
        }

        // Only enforce when an active study timer lock session is running
        if (!AppFocusManager.isAppLockSessionActiveNow(this)) {
            return
        }

        val remainingSec = AppFocusManager.getEffectiveRemainingSeconds(this)
        if (remainingSec <= 0) return

        val eventType = event.eventType

        // 1. Check if this is a blocked app from the user's block list
        if (AppFocusManager.lockedPackagesFlow.value.contains(pkg)) {
            val nowElapsed = SystemClock.elapsedRealtime()
            if (nowElapsed - lastEvictionElapsedMs >= 250L) {
                lastEvictionElapsedMs = nowElapsed
                runCatching { performGlobalAction(GLOBAL_ACTION_HOME) }
                val decision = BlockDecision(
                    shouldBlock = true,
                    packageName = pkg,
                    appDisplayName = AppFocusManager.getAppDisplayName(this, pkg),
                    isSettingsTamperAttempt = false,
                    remainingSeconds = remainingSec
                )
                AppFocusManager.enforceImmediateBlock(this, decision)
            }
            return
        }

        // 2. Anti-Uninstall, Anti-Force-Stop, Anti-DeviceAdmin-Disable & Anti-Time-Tamper in Strict Mode
        if (AppFocusManager.isStrictLockCurrentlyEnforced(this) &&
            (TAMPER_HOST_PACKAGES.contains(pkg) || pkg.contains("packageinstaller") || pkg.contains("settings"))
        ) {
            if (AppFocusManager.isSettingsPermissionSetupGraceActive(this)) {
                return
            }

            // Package Installer during active strict timer is ALWAYS an uninstall attempt -> block immediately
            val isPackageInstaller = pkg.contains("packageinstaller", ignoreCase = true)
            val isWholeSettingsBlocked = AppFocusManager.blockSettingsTamperFlow.value
            val detectedTamperDetail = if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
                eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            ) {
                inspectWindowForTamperKeywords(event)
            } else {
                null
            }

            if (isPackageInstaller || detectedTamperDetail != null || isWholeSettingsBlocked) {
                val nowElapsed = SystemClock.elapsedRealtime()
                if (nowElapsed - lastEvictionElapsedMs >= 300L) {
                    lastEvictionElapsedMs = nowElapsed
                    runCatching {
                        performGlobalAction(GLOBAL_ACTION_BACK)
                        mainHandler.postDelayed({
                            runCatching { performGlobalAction(GLOBAL_ACTION_HOME) }
                        }, 65L)
                    }
                    val reason = detectedTamperDetail ?: if (isPackageInstaller) {
                        "محاولة إلغاء تثبيت التطبيق أثناء المؤقت الصارم"
                    } else {
                        "إعدادات النظام (حماية المؤقت الصارم ضد الإيقاف)"
                    }
                    val decision = BlockDecision(
                        shouldBlock = true,
                        packageName = pkg,
                        appDisplayName = reason,
                        isSettingsTamperAttempt = true,
                        remainingSeconds = remainingSec
                    )
                    AppFocusManager.enforceImmediateBlock(this, decision)
                }
            }
        }
    }

    private fun inspectWindowForTamperKeywords(event: AccessibilityEvent): String? {
        return try {
            val texts = mutableListOf<String>()
            event.text?.forEach { seq ->
                if (!seq.isNullOrBlank()) texts.add(seq.toString())
            }
            event.contentDescription?.let { desc ->
                if (desc.isNotBlank()) texts.add(desc.toString())
            }
            val root = rootInActiveWindow
            if (root != null) {
                collectNodeTexts(root, texts, depth = 0)
            }
            val combined = texts.joinToString(" ").lowercase()
            if (combined.isBlank()) return null

            val mentionsOurApp = APP_IDENTITY_KEYWORDS.any { combined.contains(it.lowercase()) } ||
                    combined.contains(packageName.lowercase())

            val matchedTamperKeyword = CRITICAL_TAMPER_KEYWORDS.firstOrNull { kw ->
                combined.contains(kw.lowercase())
            }

            when {
                mentionsOurApp && matchedTamperKeyword != null ->
                    "محاولة ($matchedTamperKeyword) لتطبيق مُتعلِّم أثناء المؤقت"
                mentionsOurApp && (combined.contains("معلومات التطبيق") || combined.contains("app info")) ->
                    "صفحة معلومات تطبيق مُتعلِّم (محمية أثناء المؤقت)"
                combined.contains("التاريخ والوقت") || combined.contains("date & time") || combined.contains("date and time") ->
                    "تغيير الوقت والتاريخ محظور أثناء المؤقت الصارم"
                combined.contains("مسؤول الجهاز") || combined.contains("مسؤولي الجهاز") || combined.contains("device admin") ->
                    "إعدادات مسؤول الجهاز محمية أثناء المؤقت الصارم"
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun collectNodeTexts(node: AccessibilityNodeInfo?, out: MutableList<String>, depth: Int) {
        if (node == null || depth > 5 || out.size > 80) return
        node.text?.let { if (it.isNotBlank()) out.add(it.toString()) }
        node.contentDescription?.let { if (it.isNotBlank()) out.add(it.toString()) }
        val count = node.childCount
        for (i in 0 until count) {
            if (out.size > 80) break
            val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
            collectNodeTexts(child, out, depth + 1)
        }
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }
}
