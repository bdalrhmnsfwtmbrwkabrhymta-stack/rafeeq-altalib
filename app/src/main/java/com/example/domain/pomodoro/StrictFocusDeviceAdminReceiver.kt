package com.example.domain.pomodoro

import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.Toast

/**
 * مسؤول الجهاز (DeviceAdminReceiver) لمنع إلغاء تثبيت تطبيق «مُتعلِّم» أثناء تفعيل الوضع الصارم للمؤقت.
 */
class StrictFocusDeviceAdminReceiver : DeviceAdminReceiver() {

    companion object {
        fun getComponentName(context: Context): ComponentName {
            return ComponentName(context.applicationContext, StrictFocusDeviceAdminReceiver::class.java)
        }
    }

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        Toast.makeText(
            context,
            "🛡️ تم تفعيل حماية مسؤول الجهاز للوضع الصارم بنجاح",
            Toast.LENGTH_SHORT
        ).show()
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        if (AppFocusManager.isStrictLockCurrentlyEnforced(context)) {
            StrictFocusAccessibilityService.evictSettingsTamperImmediately(
                context = context,
                reasonLabel = "محاولة تعطيل مسؤول الجهاز أثناء المؤقت الصارم"
            )
            return "🔒 الوضع الصارم نشط الآن! لا يمكن تعطيل حماية التطبيق أو إلغاء تثبيته حتى ينتهي وقت مؤقت المذاكرة."
        }
        return "تعطيل مسؤول الجهاز سيسمح بإلغاء تثبيت التطبيق أثناء جلسات المذاكرة."
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
    }
}
