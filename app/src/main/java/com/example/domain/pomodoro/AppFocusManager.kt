package com.example.domain.pomodoro

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.admin.DevicePolicyManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.domain.notification.NotificationReliabilityManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

data class BlockableApp(
    val id: String,
    val nameArabic: String,
    val packageName: String,
    val category: String = "SOCIAL", // SOCIAL, VIDEO, GAMES, BROWSER, INSTALLED
    val isInstalledOnDevice: Boolean = false,
    val defaultBlocked: Boolean = true
)

data class BlockDecision(
    val shouldBlock: Boolean,
    val packageName: String,
    val appDisplayName: String,
    val isSettingsTamperAttempt: Boolean = false,
    val remainingSeconds: Int = 0
)

object AppFocusManager {

    private const val TAG = "AppFocusManager"
    private const val PREFS_NAME = "pomodoro_strict_lock_prefs"
    private const val SHIELD_CHANNEL_ID = "pomodoro_instant_shield_channel"
    const val SHIELD_NOTIFICATION_ID = 2199

    private const val KEY_APP_LOCK_ENABLED = "app_lock_enabled"
    private const val KEY_STRICT_MODE_ENABLED = "strict_mode_enabled"
    private const val KEY_BLOCK_SETTINGS_TAMPER = "block_settings_tamper"
    private const val KEY_LOCKED_PACKAGES = "locked_packages_set"
    private const val KEY_SESSION_ACTIVE = "strict_session_active"
    private const val KEY_TARGET_END_EPOCH_MS = "target_end_epoch_ms"
    private const val KEY_TOTAL_DURATION_SEC = "total_duration_sec"
    private const val KEY_SESSION_MODE = "session_mode"
    private const val KEY_SESSION_SUBJECT = "session_subject"
    private const val KEY_SETTINGS_GRACE_UNTIL_MS = "settings_grace_until_ms"

    val DEFAULT_SOCIAL_APPS = listOf(
        BlockableApp("youtube", "يوتيوب (YouTube)", "com.google.android.youtube", "VIDEO"),
        BlockableApp("tiktok", "تيك توك (TikTok)", "com.zhiliaoapp.musically", "VIDEO"),
        BlockableApp("tiktok_lite", "تيك توك لايت (TikTok Lite)", "com.zhiliaoapp.musically.go", "VIDEO"),
        BlockableApp("instagram", "إنستغرام (Instagram)", "com.instagram.android", "SOCIAL"),
        BlockableApp("facebook", "فيسبوك (Facebook)", "com.facebook.katana", "SOCIAL"),
        BlockableApp("facebook_lite", "فيسبوك لايت (FB Lite)", "com.facebook.lite", "SOCIAL"),
        BlockableApp("messenger", "ماسنجر (Messenger)", "com.facebook.orca", "SOCIAL"),
        BlockableApp("whatsapp", "واتساب (WhatsApp)", "com.whatsapp", "SOCIAL"),
        BlockableApp("whatsapp_business", "واتساب للأعمال (WA Business)", "com.whatsapp.w4b", "SOCIAL"),
        BlockableApp("telegram", "تيليجرام (Telegram)", "org.telegram.messenger", "SOCIAL"),
        BlockableApp("snapchat", "سناب شات (Snapchat)", "com.snapchat.android", "SOCIAL"),
        BlockableApp("twitter", "منصة إكس / تويتر (X)", "com.twitter.android", "SOCIAL"),
        BlockableApp("threads", "ثريدز (Threads)", "com.instagram.barcelona", "SOCIAL"),
        BlockableApp("discord", "ديسكورد (Discord)", "com.discord", "SOCIAL"),
        BlockableApp("reddit", "ريديت (Reddit)", "com.reddit.frontpage", "SOCIAL"),
        BlockableApp("pinterest", "بينتريست (Pinterest)", "com.pinterest", "SOCIAL"),
        BlockableApp("kwai", "كواي (Kwai)", "com.kwai.video", "VIDEO"),
        BlockableApp("netflix", "نتفليكس (Netflix)", "com.netflix.mediaclient", "VIDEO"),
        BlockableApp("twitch", "تويتش (Twitch)", "tv.twitch.android.app", "VIDEO"),
        BlockableApp("capcut", "كاب كات (CapCut)", "com.lemon.lvoverseas", "VIDEO"),
        BlockableApp("chrome", "متصفح كروم (Chrome)", "com.android.chrome", "BROWSER", defaultBlocked = false),
        BlockableApp("pubg", "ببجي موبايل (PUBG Mobile)", "com.tencent.ig", "GAMES"),
        BlockableApp("freefire", "فري فاير (Free Fire)", "com.dts.freefireth", "GAMES"),
        BlockableApp("freefire_max", "فري فاير ماكس (Free Fire MAX)", "com.dts.freefiremax", "GAMES"),
        BlockableApp("roblox", "روبلوكس (Roblox)", "com.roblox.client", "GAMES"),
        BlockableApp("brawlstars", "براول ستارز (Brawl Stars)", "com.supercell.brawlstars", "GAMES"),
        BlockableApp("clashroyale", "كلاش رويال (Clash Royale)", "com.supercell.clashroyale", "GAMES"),
        BlockableApp("clashofclans", "كلاش أوف كلانس (Clash of Clans)", "com.supercell.clashofclans", "GAMES"),
        BlockableApp("efootball", "بيس موبايل (eFootball)", "jp.konami.pesam", "GAMES"),
        BlockableApp("fc_mobile", "فيفا موبايل (EA SPORTS FC)", "com.ea.gp.fifamobile", "GAMES"),
        BlockableApp("subway", "صب واي (Subway Surfers)", "com.kiloo.subwaysurf", "GAMES"),
        BlockableApp("candycrush", "كاندي كراش (Candy Crush)", "com.king.candycrushsaga", "GAMES")
    )

    // Social Media & Video platforms ONLY (used by "تحديد السوشيال ميديا فقط" so it never selects all phone apps or games)
    val SOCIAL_MEDIA_ONLY_PACKAGES: Set<String> = setOf(
        "com.google.android.youtube",
        "com.zhiliaoapp.musically",
        "com.zhiliaoapp.musically.go",
        "com.instagram.android",
        "com.facebook.katana",
        "com.facebook.lite",
        "com.facebook.orca",
        "com.whatsapp",
        "com.whatsapp.w4b",
        "org.telegram.messenger",
        "com.snapchat.android",
        "com.twitter.android",
        "com.instagram.barcelona",
        "com.discord",
        "com.reddit.frontpage",
        "com.pinterest",
        "com.kwai.video",
        "com.netflix.mediaclient",
        "tv.twitch.android.app"
    )

    private val SYSTEM_SETTINGS_PACKAGES = setOf(
        "com.android.settings",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.miui.securitycenter",
        "com.coloros.safecenter",
        "com.oplus.safecenter",
        "com.iqoo.secure",
        "com.vivo.permissionmanager",
        "com.samsung.android.lool",
        "com.huawei.systemmanager",
        "com.hihonor.systemmanager"
    )

    // System packages that must NEVER be blocked so the phone lockscreen, launcher, and emergency dialer work safely
    private val ESSENTIAL_SYSTEM_WHITELIST = setOf(
        "com.android.systemui",
        "android",
        "com.google.android.inputmethod.latin",
        "com.samsung.android.honeyboard",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.incallui",
        "com.google.android.dialer",
        "com.samsung.android.incallui",
        "com.samsung.android.dialer",
        "com.android.contacts",
        "com.android.emergency"
    )

    private var previousRingerMode: Int? = null
    private var previousInterruptionFilter: Int? = null

    @Volatile
    private var lastKnownNonSystemForegroundPackage: String? = null

    @Volatile
    private var cachedLauncherPackages: Set<String>? = null

    @Volatile
    private var cachedDialerPackages: Set<String>? = null

    private val appLabelCache = ConcurrentHashMap<String, String>()
    private val appIconCache = ConcurrentHashMap<String, Drawable>()

    private val _appLockEnabledFlow = MutableStateFlow(false)
    val appLockEnabledFlow: StateFlow<Boolean> = _appLockEnabledFlow.asStateFlow()

    private val _strictModeEnabledFlow = MutableStateFlow(true)
    val strictModeEnabledFlow: StateFlow<Boolean> = _strictModeEnabledFlow.asStateFlow()

    private val _blockSettingsTamperFlow = MutableStateFlow(true)
    val blockSettingsTamperFlow: StateFlow<Boolean> = _blockSettingsTamperFlow.asStateFlow()

    private val _lockedPackagesFlow = MutableStateFlow<Set<String>>(
        DEFAULT_SOCIAL_APPS.filter { it.defaultBlocked }.map { it.packageName }.toSet()
    )
    val lockedPackagesFlow: StateFlow<Set<String>> = _lockedPackagesFlow.asStateFlow()

    private val _isStrictSessionActiveFlow = MutableStateFlow(false)
    val isStrictSessionActiveFlow: StateFlow<Boolean> = _isStrictSessionActiveFlow.asStateFlow()

    private val _lastBlockedAppWarningFlow = MutableStateFlow<String?>(null)
    val lastBlockedAppWarningFlow: StateFlow<String?> = _lastBlockedAppWarningFlow.asStateFlow()

    @Volatile
    private var isInitialized = false

    fun ensureInitialized(context: Context) {
        if (isInitialized) return
        synchronized(this) {
            if (isInitialized) return
            val prefs = getReadPrefs(context)
            val defaultSet = DEFAULT_SOCIAL_APPS.filter { it.defaultBlocked }.map { it.packageName }.toSet()
            val savedPackages = prefs.getStringSet(KEY_LOCKED_PACKAGES, null)?.toSet() ?: defaultSet
            val appLockEnabled = prefs.getBoolean(KEY_APP_LOCK_ENABLED, false)
            val strictMode = prefs.getBoolean(KEY_STRICT_MODE_ENABLED, true)
            val blockSettings = prefs.getBoolean(KEY_BLOCK_SETTINGS_TAMPER, true)
            val targetEndMs = prefs.getLong(KEY_TARGET_END_EPOCH_MS, 0L)
            val sessionActive = prefs.getBoolean(KEY_SESSION_ACTIVE, false) && targetEndMs > System.currentTimeMillis()

            _lockedPackagesFlow.value = savedPackages
            _appLockEnabledFlow.value = appLockEnabled
            _strictModeEnabledFlow.value = strictMode
            _blockSettingsTamperFlow.value = blockSettings
            _isStrictSessionActiveFlow.value = sessionActive
            isInitialized = true
        }
    }

    private fun getAllPrefs(context: Context): List<SharedPreferences> {
        val list = mutableListOf<SharedPreferences>()
        val appCtx = context.applicationContext ?: context
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                val dpCtx = appCtx.createDeviceProtectedStorageContext()
                list.add(dpCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))
            }
        }
        runCatching {
            list.add(appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))
        }
        return list
    }

    private fun getReadPrefs(context: Context): SharedPreferences {
        val appCtx = context.applicationContext ?: context
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching {
                val dpPrefs = appCtx.createDeviceProtectedStorageContext()
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                if (dpPrefs.contains(KEY_APP_LOCK_ENABLED) || dpPrefs.contains(KEY_TARGET_END_EPOCH_MS)) {
                    return dpPrefs
                }
            }
        }
        return try {
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        } catch (_: Exception) {
            appCtx.createDeviceProtectedStorageContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }
    }

    private fun writePrefs(context: Context, block: SharedPreferences.Editor.() -> Unit) {
        getAllPrefs(context).forEach { prefs ->
            runCatching {
                val editor = prefs.edit()
                editor.block()
                editor.commit()
            }
        }
    }

    fun setAppLockEnabled(context: Context, enabled: Boolean): Boolean {
        ensureInitialized(context)
        if (!enabled && isStrictLockCurrentlyEnforced(context)) {
            // Cannot disable app lock while strict timer is active!
            return false
        }
        _appLockEnabledFlow.value = enabled
        writePrefs(context) {
            putBoolean(KEY_APP_LOCK_ENABLED, enabled)
        }
        return true
    }

    fun setStrictModeEnabled(context: Context, enabled: Boolean): Boolean {
        ensureInitialized(context)
        if (!enabled && isStrictLockCurrentlyEnforced(context)) {
            return false
        }
        _strictModeEnabledFlow.value = enabled
        writePrefs(context) {
            putBoolean(KEY_STRICT_MODE_ENABLED, enabled)
        }
        return true
    }

    fun setBlockSettingsTamper(context: Context, enabled: Boolean): Boolean {
        ensureInitialized(context)
        if (!enabled && isStrictLockCurrentlyEnforced(context)) {
            return false
        }
        _blockSettingsTamperFlow.value = enabled
        writePrefs(context) {
            putBoolean(KEY_BLOCK_SETTINGS_TAMPER, enabled)
        }
        return true
    }

    fun isMandatoryWhitelistedPackage(context: Context, packageName: String): Boolean {
        if (packageName.isBlank()) return true
        if (packageName == context.packageName) return true
        if (ESSENTIAL_SYSTEM_WHITELIST.contains(packageName)) return true
        if (getHomeLauncherPackages(context).contains(packageName)) return true
        if (getDialerPackages(context).contains(packageName)) return true
        return false
    }

    fun setLockedPackages(context: Context, packages: Set<String>): Boolean {
        ensureInitialized(context)
        // During an active strict session, only allow ADDING more apps to the lock list, never removing!
        if (isStrictLockCurrentlyEnforced(context)) {
            val current = _lockedPackagesFlow.value
            if (!packages.containsAll(current)) {
                return false
            }
        }
        val cleanSet = packages
            .filter { it.isNotBlank() && !isMandatoryWhitelistedPackage(context, it) }
            .toSet()
        _lockedPackagesFlow.value = cleanSet
        writePrefs(context) {
            putStringSet(KEY_LOCKED_PACKAGES, cleanSet)
        }
        return true
    }

    /**
     * Selects ONLY actual social media and video apps (YouTube, TikTok, Facebook, Instagram, WhatsApp, Telegram, Snapchat, X, etc.)
     * without selecting all apps on the phone.
     */
    fun selectOnlySocialMediaApps(context: Context): Boolean {
        ensureInitialized(context)
        val targetSet = if (isStrictLockCurrentlyEnforced(context)) {
            _lockedPackagesFlow.value + SOCIAL_MEDIA_ONLY_PACKAGES
        } else {
            SOCIAL_MEDIA_ONLY_PACKAGES
        }
        return setLockedPackages(context, targetSet)
    }

    fun toggleLockedPackage(context: Context, packageName: String): Boolean {
        ensureInitialized(context)
        if (isMandatoryWhitelistedPackage(context, packageName)) return false
        val current = _lockedPackagesFlow.value.toMutableSet()
        val isRemoving = current.contains(packageName)
        if (isRemoving && isStrictLockCurrentlyEnforced(context)) {
            // Cannot unlock an app while strict focus session is running
            return false
        }
        if (isRemoving) {
            current.remove(packageName)
        } else {
            current.add(packageName)
        }
        return setLockedPackages(context, current)
    }

    /**
     * Record the exact wall-clock target end timestamp when a Pomodoro Focus timer starts or resumes.
     * This ensures that even if the phone is locked, put to sleep, or completely rebooted,
     * the exact remaining time and lock enforcement survive with zero loopholes.
     */
    fun onFocusSessionStarted(
        context: Context,
        durationSeconds: Int,
        mode: String,
        subject: String
    ) {
        ensureInitialized(context)
        val isFocusMode = mode == "FOCUS"
        val now = System.currentTimeMillis()
        val targetEndMs = now + (durationSeconds.coerceAtLeast(1) * 1000L)
        val shouldActivateLock = isFocusMode && _appLockEnabledFlow.value
        _isStrictSessionActiveFlow.value = shouldActivateLock
        writePrefs(context) {
            putBoolean(KEY_SESSION_ACTIVE, isFocusMode)
            putLong(KEY_TARGET_END_EPOCH_MS, if (isFocusMode) targetEndMs else 0L)
            putInt(KEY_TOTAL_DURATION_SEC, durationSeconds)
            putString(KEY_SESSION_MODE, mode)
            putString(KEY_SESSION_SUBJECT, subject)
        }
    }

    fun onFocusSessionClearedOnCompletion(context: Context) {
        ensureInitialized(context)
        _isStrictSessionActiveFlow.value = false
        _lastBlockedAppWarningFlow.value = null
        PomodoroOverlayShieldManager.dismissShield()
        cancelShieldTriggerNotification(context)
        writePrefs(context) {
            putBoolean(KEY_SESSION_ACTIVE, false)
            putLong(KEY_TARGET_END_EPOCH_MS, 0L)
        }
    }

    fun cancelShieldTriggerNotification(context: Context) {
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(SHIELD_NOTIFICATION_ID)
        }
    }

    fun clearBlockedAppWarning() {
        _lastBlockedAppWarningFlow.value = null
    }

    /**
     * Returns remaining seconds based on wall-clock target timestamp if a session is persisted.
     */
    fun getPersistedRemainingSeconds(context: Context): Int {
        ensureInitialized(context)
        val prefs = getReadPrefs(context)
        val active = prefs.getBoolean(KEY_SESSION_ACTIVE, false)
        if (!active) return 0
        val targetEndMs = prefs.getLong(KEY_TARGET_END_EPOCH_MS, 0L)
        val now = System.currentTimeMillis()
        if (targetEndMs <= now) {
            return 0
        }
        return ((targetEndMs - now + 999L) / 1000L).toInt().coerceAtLeast(0)
    }

    fun getPersistedSessionMetadata(context: Context): Triple<Int, String, String> {
        val prefs = getReadPrefs(context)
        val totalSec = prefs.getInt(KEY_TOTAL_DURATION_SEC, 25 * 60)
        val mode = prefs.getString(KEY_SESSION_MODE, "FOCUS") ?: "FOCUS"
        val subject = prefs.getString(KEY_SESSION_SUBJECT, "جلسة تركيز") ?: "جلسة تركيز"
        return Triple(totalSec, mode, subject)
    }

    /**
     * Returns true if App Lock is currently active on a running FOCUS timer (or persisted wall-clock timer).
     */
    fun isAppLockSessionActiveNow(context: Context): Boolean {
        ensureInitialized(context)
        if (!_appLockEnabledFlow.value) return false
        val remainingFromService = if (PomodoroService.isRunning.value && PomodoroService.currentMode.value == "FOCUS") {
            PomodoroService.secondsRemaining.value
        } else {
            0
        }
        val remainingFromWallClock = getPersistedRemainingSeconds(context)
        val active = remainingFromService > 0 || remainingFromWallClock > 0
        _isStrictSessionActiveFlow.value = active
        return active
    }

    /**
     * Returns true if Strict Mode is currently enforced (user cannot stop, pause, reset, or unlock apps).
     */
    fun isStrictLockCurrentlyEnforced(context: Context): Boolean {
        ensureInitialized(context)
        return isAppLockSessionActiveNow(context) && _strictModeEnabledFlow.value
    }

    fun getEffectiveRemainingSeconds(context: Context): Int {
        val wallClockSec = getPersistedRemainingSeconds(context)
        val serviceSec = if (PomodoroService.isRunning.value) PomodoroService.secondsRemaining.value else 0
        return maxOf(wallClockSec, serviceSec)
    }

    /**
     * Grant a short 45-second grace window ONLY when the user explicitly clicks a "Grant Permission" button
     * inside our app BEFORE starting the strict timer.
     */
    private fun markSettingsPermissionSetupGrace(context: Context) {
        if (isStrictLockCurrentlyEnforced(context)) return
        val until = System.currentTimeMillis() + 45_000L
        writePrefs(context) {
            putLong(KEY_SETTINGS_GRACE_UNTIL_MS, until)
        }
    }

    fun isSettingsPermissionSetupGraceActive(context: Context): Boolean {
        val prefs = getReadPrefs(context)
        val until = prefs.getLong(KEY_SETTINGS_GRACE_UNTIL_MS, 0L)
        return System.currentTimeMillis() < until
    }

    /**
     * 1. Check if the app has permission to access Usage Stats (PACKAGE_USAGE_STATS)
     */
    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        if (mode == AppOpsManager.MODE_ALLOWED) return true

        return try {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            val now = System.currentTimeMillis()
            val stats = usm?.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 60_000L, now)
            !stats.isNullOrEmpty()
        } catch (_: Exception) {
            false
        }
    }

    /**
     * 2. Check if System Alert Window (Display over other apps) permission is granted
     */
    fun hasOverlayPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }
    }

    /**
     * 3. Check if StrictFocusAccessibilityService is enabled in Android Accessibility Settings
     */
    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        if (StrictFocusAccessibilityService.instance != null) return true
        return try {
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val expectedComponent1 = "${context.packageName}/${StrictFocusAccessibilityService::class.java.canonicalName}"
            val expectedComponent2 = "${context.packageName}/.domain.pomodoro.StrictFocusAccessibilityService"
            enabledServices.contains(expectedComponent1, ignoreCase = true) ||
                enabledServices.contains(expectedComponent2, ignoreCase = true) ||
                enabledServices.contains("StrictFocusAccessibilityService", ignoreCase = true)
        } catch (_: Exception) {
            false
        }
    }

    /**
     * 4. Check if Battery Optimizations are ignored for uninterrupted foreground timer & lock protection
     */
    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.isIgnoringBatteryOptimizations(context.packageName) == true
        } else {
            true
        }
    }

    /**
     * 5. Check if Device Admin Receiver is active (prevents uninstalling the app during strict timer)
     */
    fun isDeviceAdminActive(context: Context): Boolean {
        return try {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            val adminComponent = StrictFocusDeviceAdminReceiver.getComponentName(context)
            dpm?.isAdminActive(adminComponent) == true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Open Usage Access Settings for user to enable permission (Step 1)
     */
    fun openUsageStatsSettings(context: Context) {
        markSettingsPermissionSetupGrace(context)
        try {
            val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                data = Uri.parse("package:${context.packageName}")
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                val fallbackIntent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(fallbackIntent)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    /**
     * Open Display Over Other Apps (SYSTEM_ALERT_WINDOW) Settings (Step 2)
     */
    fun openOverlaySettings(context: Context) {
        markSettingsPermissionSetupGrace(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
            } catch (_: Exception) {
                try {
                    val fallback = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    context.startActivity(fallback)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    /**
     * Open Accessibility Settings so the user can enable "درع التركيز الصارم - مُتعلِّم" (Step 3)
     */
    fun openAccessibilitySettings(context: Context) {
        markSettingsPermissionSetupGrace(context)
        try {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * Request Ignore Battery Optimizations (Step 4)
     */
    fun openBatteryOptimizationSettings(context: Context) {
        markSettingsPermissionSetupGrace(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val intent = Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
            } catch (_: Exception) {
                try {
                    val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    context.startActivity(fallback)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    /**
     * Open Device Admin activation screen for Strict Anti-Uninstall protection (Step 5)
     */
    fun openDeviceAdminSettings(context: Context) {
        markSettingsPermissionSetupGrace(context)
        try {
            val adminComponent = StrictFocusDeviceAdminReceiver.getComponentName(context)
            val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                putExtra(
                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "تفعيل حماية الوضع الصارم لمنع إلغاء تثبيت تطبيق مُتعلِّم أو إيقافه أثناء جلسة المذاكرة النشطة."
                )
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                val fallback = Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(fallback)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    /**
     * Open App Details in System Settings so the user can tap the 3-dots menu (⋮) -> "السماح بالإعدادات المقيدة"
     * if their phone restricts any setting on Android 13+.
     */
    fun openAppDetailsForRestrictedSettings(context: Context) {
        markSettingsPermissionSetupGrace(context)
        NotificationReliabilityManager.openAppSettings(context)
    }

    /**
     * Check if Do Not Disturb (Notification Policy) access is granted
     */
    fun hasDndPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            return notificationManager?.isNotificationPolicyAccessGranted == true
        }
        return true
    }

    /**
     * Open DND Settings
     */
    fun openDndSettings(context: Context) {
        markSettingsPermissionSetupGrace(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    /**
     * Enable Do Not Disturb & Mute Ringtone/Calls 100%
     */
    fun enableDoNotDisturb(context: Context) {
        try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (audioManager != null) {
                if (previousRingerMode == null) {
                    previousRingerMode = audioManager.ringerMode
                }
                audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                if (notificationManager != null && notificationManager.isNotificationPolicyAccessGranted) {
                    if (previousInterruptionFilter == null) {
                        previousInterruptionFilter = notificationManager.currentInterruptionFilter
                    }
                    notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * Disable Do Not Disturb & Restore Ringer
     */
    fun disableDoNotDisturb(context: Context) {
        try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (audioManager != null && previousRingerMode != null) {
                audioManager.ringerMode = previousRingerMode ?: AudioManager.RINGER_MODE_NORMAL
                previousRingerMode = null
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                if (notificationManager != null && notificationManager.isNotificationPolicyAccessGranted) {
                    notificationManager.setInterruptionFilter(
                        previousInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
                    )
                    previousInterruptionFilter = null
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * Discover all launchable apps installed on the device + merge with DEFAULT_SOCIAL_APPS
     * so the user can pick any app on their phone as well as popular social/gaming apps.
     */
    fun getAllSelectableApps(context: Context): List<BlockableApp> {
        ensureInitialized(context)
        val pm = context.packageManager
        val homeLaunchers = getHomeLauncherPackages(context)
        val myPkg = context.packageName

        val installedMap = LinkedHashMap<String, String>()
        runCatching {
            val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(mainIntent, 0)
            }
            for (ri in resolveInfos) {
                val pkg = ri.activityInfo?.packageName ?: continue
                if (isMandatoryWhitelistedPackage(context, pkg) || SYSTEM_SETTINGS_PACKAGES.contains(pkg)) {
                    continue
                }
                val label = runCatching { ri.loadLabel(pm).toString().trim() }.getOrDefault(pkg)
                if (label.isNotBlank()) {
                    installedMap[pkg] = label
                    appLabelCache[pkg] = label
                    runCatching {
                        ri.loadIcon(pm)?.let { icon -> appIconCache[pkg] = icon }
                    }
                }
            }
        }

        val result = mutableListOf<BlockableApp>()
        val addedPackages = HashSet<String>()

        // 1. Add Default Popular Social/Video/Game apps (marking if installed on device)
        for (preset in DEFAULT_SOCIAL_APPS) {
            val isInstalled = installedMap.containsKey(preset.packageName)
            val displayName = if (isInstalled) {
                val devLabel = installedMap[preset.packageName]
                if (!devLabel.isNullOrBlank() && !preset.nameArabic.contains(devLabel, ignoreCase = true)) {
                    "${preset.nameArabic} • $devLabel"
                } else {
                    preset.nameArabic
                }
            } else {
                preset.nameArabic
            }
            appLabelCache.putIfAbsent(preset.packageName, preset.nameArabic)
            result.add(
                preset.copy(
                    nameArabic = displayName,
                    isInstalledOnDevice = isInstalled
                )
            )
            addedPackages.add(preset.packageName)
        }

        // 2. Add all other installed user/launchable apps on the device
        val extraInstalled = installedMap.entries
            .filter { !addedPackages.contains(it.key) }
            .sortedBy { it.value.lowercase() }

        for ((pkg, label) in extraInstalled) {
            result.add(
                BlockableApp(
                    id = pkg,
                    nameArabic = label,
                    packageName = pkg,
                    category = "INSTALLED",
                    isInstalledOnDevice = true,
                    defaultBlocked = false
                )
            )
        }

        return result
    }

    private fun getHomeLauncherPackages(context: Context): Set<String> {
        cachedLauncherPackages?.let { if (it.isNotEmpty()) return it }
        val set = HashSet<String>()
        runCatching {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
            }
            val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            }
            for (ri in list) {
                ri.activityInfo?.packageName?.let { set.add(it) }
            }
        }
        if (set.isNotEmpty()) {
            cachedLauncherPackages = set
        }
        return set
    }

    private fun getDialerPackages(context: Context): Set<String> {
        cachedDialerPackages?.let { if (it.isNotEmpty()) return it }
        val set = HashSet<String>()
        runCatching {
            val pm = context.packageManager
            val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:123"))
            val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(dialIntent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(dialIntent, 0)
            }
            for (ri in list) {
                ri.activityInfo?.packageName?.let { set.add(it) }
            }
        }
        if (set.isNotEmpty()) {
            cachedDialerPackages = set
        }
        return set
    }

    fun getAppDisplayName(context: Context, packageName: String): String {
        appLabelCache[packageName]?.let { return it }
        DEFAULT_SOCIAL_APPS.firstOrNull { it.packageName == packageName }?.let {
            appLabelCache[packageName] = it.nameArabic
            return it.nameArabic
        }
        if (SYSTEM_SETTINGS_PACKAGES.contains(packageName)) {
            return "إعدادات النظام (محاولة إيقاف المؤقت)"
        }
        return runCatching {
            val pm = context.packageManager
            val appInfo = pm.getApplicationInfo(packageName, 0)
            val label = pm.getApplicationLabel(appInfo).toString()
            appLabelCache[packageName] = label
            label
        }.getOrDefault(packageName)
    }

    fun getAppIcon(context: Context, packageName: String): Drawable? {
        appIconCache[packageName]?.let { return it }
        return runCatching {
            val icon = context.packageManager.getApplicationIcon(packageName)
            appIconCache[packageName] = icon
            icon
        }.getOrNull()
    }

    /**
     * Zero-loophole foreground package detection using UsageStatsManager.
     * Handles post-lock/unlock (`ACTION_SCREEN_ON` / `ACTION_USER_PRESENT`) where an app was already open
     * before the screen was turned off and no fresh event fired in the last 10 seconds.
     */
    fun getForegroundPackageName(context: Context): String? {
        if (!hasUsageStatsPermission(context)) return null
        val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val endTime = System.currentTimeMillis()

        // 1. Primary fast scan: last 25 seconds of UsageEvents
        var detectedPkg = queryLatestForegroundEvent(usageStatsManager, endTime - 25_000L, endTime)

        // 2. Extended post-unlock scan: if screen was turned off for minutes and just unlocked,
        // scan the last 30 minutes of events so any locked app that remained on top of the stack is caught immediately!
        if (detectedPkg == null || detectedPkg == "com.android.systemui") {
            val extendedPkg = queryLatestForegroundEvent(usageStatsManager, endTime - 30 * 60_000L, endTime)
            if (extendedPkg != null && extendedPkg != "com.android.systemui") {
                detectedPkg = extendedPkg
            }
        }

        // 3. Fallback to queryUsageStats most recently used package
        if (detectedPkg == null || detectedPkg == "com.android.systemui") {
            runCatching {
                val stats = usageStatsManager.queryUsageStats(
                    UsageStatsManager.INTERVAL_DAILY,
                    endTime - 15 * 60_000L,
                    endTime
                )
                val mostRecent = stats
                    ?.filter { it.packageName != "com.android.systemui" && it.lastTimeUsed > 0L }
                    ?.maxByOrNull { it.lastTimeUsed }
                if (mostRecent != null && (endTime - mostRecent.lastTimeUsed) < 15 * 60_000L) {
                    detectedPkg = mostRecent.packageName
                }
            }
        }

        if (detectedPkg != null && detectedPkg != "com.android.systemui") {
            lastKnownNonSystemForegroundPackage = detectedPkg
        }

        return detectedPkg ?: lastKnownNonSystemForegroundPackage
    }

    private fun queryLatestForegroundEvent(
        usageStatsManager: UsageStatsManager,
        startTime: Long,
        endTime: Long
    ): String? {
        return try {
            val events = usageStatsManager.queryEvents(startTime, endTime)
            val event = UsageEvents.Event()
            var lastForegroundPackage: String? = null
            var lastTimestamp = 0L

            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val pkg = event.packageName ?: continue
                if (pkg == "com.android.systemui") continue
                if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                    event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
                ) {
                    if (event.timeStamp >= lastTimestamp) {
                        lastTimestamp = event.timeStamp
                        lastForegroundPackage = pkg
                    }
                }
            }
            lastForegroundPackage
        } catch (e: Exception) {
            Log.w(TAG, "queryLatestForegroundEvent failed", e)
            null
        }
    }

    /**
     * Checks if a given foreground package must be blocked right now.
     */
    fun evaluateForegroundPackageForBlock(context: Context, foregroundPkg: String?): BlockDecision? {
        if (foregroundPkg.isNullOrBlank()) return null
        if (isMandatoryWhitelistedPackage(context, foregroundPkg)) return null

        ensureInitialized(context)
        if (!isAppLockSessionActiveNow(context)) return null

        val remainingSec = getEffectiveRemainingSeconds(context)
        if (remainingSec <= 0) return null

        // 1. Check if the user is trying to tamper with Android Settings / Force Stop during Strict Mode
        if (_strictModeEnabledFlow.value &&
            _blockSettingsTamperFlow.value &&
            SYSTEM_SETTINGS_PACKAGES.contains(foregroundPkg) &&
            !isSettingsPermissionSetupGraceActive(context)
        ) {
            return BlockDecision(
                shouldBlock = true,
                packageName = foregroundPkg,
                appDisplayName = "إعدادات الهاتف (حماية المؤقت الصارم)",
                isSettingsTamperAttempt = true,
                remainingSeconds = remainingSec
            )
        }

        // 2. Check if the foreground package is in the user's selected locked apps list
        val lockedSet = _lockedPackagesFlow.value
        if (lockedSet.contains(foregroundPkg)) {
            return BlockDecision(
                shouldBlock = true,
                packageName = foregroundPkg,
                appDisplayName = getAppDisplayName(context, foregroundPkg),
                isSettingsTamperAttempt = false,
                remainingSeconds = remainingSec
            )
        }

        return null
    }

    /**
     * Immediately evict the blocked app and launch the full-screen PomodoroLockShieldActivity
     * using non-restricted channels (CATEGORY_HOME eviction + Direct Launch + BAL-exempt AlarmClock
     * + High-Priority FullScreenIntent Notification) so SYSTEM_ALERT_WINDOW is never required.
     */
    fun enforceImmediateBlock(context: Context, decision: BlockDecision) {
        val appCtx = context.applicationContext ?: context
        _lastBlockedAppWarningFlow.value = decision.appDisplayName

        // 1. Show 0ms Full-Screen WindowManager System Overlay immediately (TYPE_APPLICATION_OVERLAY / TYPE_ACCESSIBILITY_OVERLAY)
        runCatching {
            PomodoroOverlayShieldManager.showShield(appCtx, decision)
        }

        // 2. Evict the locked app to the Home Screen immediately via Accessibility GLOBAL_ACTION_HOME + Home Intent
        runCatching {
            StrictFocusAccessibilityService.performHomeActionIfConnected()
        }

        runCatching {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            appCtx.startActivity(homeIntent)
        }

        runCatching {
            val am = appCtx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            am?.killBackgroundProcesses(decision.packageName)
        }

        // 3. Build full-screen PomodoroLockShieldActivity intent & PendingIntent
        val shieldIntent = Intent(appCtx, PomodoroLockShieldActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
            putExtra(PomodoroLockShieldActivity.EXTRA_BLOCKED_PACKAGE, decision.packageName)
            putExtra(PomodoroLockShieldActivity.EXTRA_BLOCKED_APP_NAME, decision.appDisplayName)
            putExtra(PomodoroLockShieldActivity.EXTRA_IS_SETTINGS_TAMPER, decision.isSettingsTamperAttempt)
            putExtra(PomodoroLockShieldActivity.EXTRA_REMAINING_SECONDS, decision.remainingSeconds)
        }

        val shieldPendingIntent = runCatching {
            PendingIntent.getActivity(
                appCtx,
                SHIELD_NOTIFICATION_ID,
                shieldIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }.getOrNull()

        // 4. Channel A: Direct startActivity
        runCatching {
            appCtx.startActivity(shieldIntent)
        }

        // 5. Channel B: BAL-Exempt AlarmManager.setAlarmClock trigger (works on Android 10-16 without SYSTEM_ALERT_WINDOW)
        if (shieldPendingIntent != null) {
            runCatching {
                val alarmManager = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                val triggerAt = System.currentTimeMillis() + 45L
                alarmManager?.setAlarmClock(
                    AlarmManager.AlarmClockInfo(triggerAt, shieldPendingIntent),
                    shieldPendingIntent
                )
            }
        }

        // 6. Channel C: High-Priority Full-Screen Intent Notification (uses non-restricted USE_FULL_SCREEN_INTENT)
        if (shieldPendingIntent != null) {
            runCatching {
                val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                if (nm != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        val channel = NotificationChannel(
                            SHIELD_CHANNEL_ID,
                            "درع قفل التطبيقات الفوري 🔒",
                            NotificationManager.IMPORTANCE_HIGH
                        ).apply {
                            description = "يظهر شاشة القفل الصارم فوراً عند محاولة فتح تطبيق محظور أثناء المذاكرة"
                            setSound(null, null)
                            enableVibration(true)
                            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                        }
                        nm.createNotificationChannel(channel)
                    }

                    val title = if (decision.isSettingsTamperAttempt) {
                        "🛡️ ممنوع إيقاف المؤقت من الإعدادات!"
                    } else {
                        "🔒 تطبيق «${decision.appDisplayName}» مقفل أثناء المذاكرة!"
                    }
                    val body = "لسه وقت المؤقت مخلصش! اضغط للعودة لشاشة مؤقت البومودورو."

                    val notif = NotificationCompat.Builder(appCtx, SHIELD_CHANNEL_ID)
                        .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
                        .setContentTitle(title)
                        .setContentText(body)
                        .setPriority(NotificationCompat.PRIORITY_MAX)
                        .setCategory(NotificationCompat.CATEGORY_ALARM)
                        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                        .setFullScreenIntent(shieldPendingIntent, true)
                        .setContentIntent(shieldPendingIntent)
                        .setAutoCancel(true)
                        .setTimeoutAfter(3500L)
                        .build()

                    nm.notify(SHIELD_NOTIFICATION_ID, notif)
                }
            }
        }
    }

    /**
     * Bring MainActivity to front when user taps "Return to Study Timer"
     */
    fun bringAppToFront(context: Context, blockedAppName: String? = null) {
        try {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                if (!blockedAppName.isNullOrBlank()) {
                    putExtra("BLOCKED_APP_NAME", blockedAppName)
                }
                putExtra("NAVIGATE_TO", "pomodoro")
                putExtra("navigate_to", "pomodoro")
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun goHomeScreen(context: Context) {
        try {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(homeIntent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
