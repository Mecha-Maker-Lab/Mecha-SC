package com.mmlab.supercontroller.core.automation

import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import com.mmlab.supercontroller.core.domain.automation.TriggerEvent
import com.mmlab.supercontroller.core.domain.di.DefaultDispatcher
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * مُشغِّل «إشعار من تطبيق»: نقرأ اسم الحزمة فقط، ولا نقرأ عنوان الإشعار ولا نصه أبدًا.
 * يفعّله المستخدم بنفسه من إعدادات «الوصول إلى الإشعارات» عند إنشاء هذا المُشغِّل.
 */
@AndroidEntryPoint
class NotificationWatcher : NotificationListenerService() {
    @Inject lateinit var hub: AutomationHub

    @Inject @DefaultDispatcher
    lateinit var dispatcher: CoroutineDispatcher

    private val scope by lazy { CoroutineScope(SupervisorJob() + dispatcher) }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName || sbn.isOngoing) return
        scope.launch { hub.dispatch(TriggerEvent.NotificationPosted(sbn.packageName)) }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        fun isEnabled(context: Context): Boolean = context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)

        fun component(context: Context) = ComponentName(context, NotificationWatcher::class.java)
    }
}
