package com.mmlab.mechasm.crash

import android.content.Context
import android.os.Bundle
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.mmlab.mechasm.BuildConfig
import com.mmlab.mechasm.core.domain.repo.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Crashlytics وتحليلات بسيطة بلا أي بيانات شخصية: أسماء الشاشات العامة فقط.
 * يعمل فقط إن وُضع ملف google-services.json عند البناء؛ وإلا لا يفعل شيئًا.
 * يتبع مفتاح «تقارير الأعطال» في الإعدادات، ومعطّل في نسخ التصحيح حتى لا تختلط بيانات الاختبار.
 */
@Singleton
class Telemetry @Inject constructor(@ApplicationContext private val context: Context, private val settings: SettingsRepository) {
    private var analytics: FirebaseAnalytics? = null

    fun init() {
        // بلا google-services.json لا يُهيَّأ Firebase أصلًا
        if (FirebaseApp.getApps(context).isEmpty()) return
        analytics = FirebaseAnalytics.getInstance(context)
        // نطبّق مفتاح المستخدم عند الفتح ومع كل تغيير؛ وFirebase يتذكر آخر قيمة فلا يرسل شيئًا قبل قراءتها
        MainScope().launch {
            settings.settings.map { it.diagnostics && !BuildConfig.DEBUG }.distinctUntilChanged().collect { on ->
                FirebaseCrashlytics.getInstance().isCrashlyticsCollectionEnabled = on
                analytics?.setAnalyticsCollectionEnabled(on)
            }
        }
    }

    /** اسم شاشة عام (مثل "HomeRoute")، وليس أي محتوى. */
    fun screen(name: String) {
        analytics?.logEvent(FirebaseAnalytics.Event.SCREEN_VIEW, Bundle().apply { putString(FirebaseAnalytics.Param.SCREEN_NAME, name) })
    }
}
