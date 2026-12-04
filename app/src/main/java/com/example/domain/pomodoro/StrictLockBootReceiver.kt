package com.example.domain.pomodoro

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * مستقبل إقلاع الجهاز (StrictLockBootReceiver)
 * يعيد تفعيل جلسة قفل التطبيقات الصارم ومؤقت المذاكرة فوراً بعد إعادة تشغيل الهاتف
 * إذا كان وقت انتهاء المؤقت المحفوظ (endTimeMillis) لم ينتهِ بعد.
 */
class StrictLockBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        Log.i("StrictLockBootReceiver", "Received boot/unlock broadcast: $action")
        val appCtx = context.applicationContext ?: context
        runCatching {
            AppFocusManager.ensureInitialized(appCtx)
            if (AppFocusManager.getPersistedRemainingSeconds(appCtx) > 0) {
                PomodoroService.restorePersistedSessionIfNeeded(appCtx)
            }
        }.onFailure { e ->
            Log.e("StrictLockBootReceiver", "Failed restoring strict lock session on boot", e)
        }
    }
}
