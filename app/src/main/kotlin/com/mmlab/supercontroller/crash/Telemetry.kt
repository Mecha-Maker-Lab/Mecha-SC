package com.mmlab.supercontroller.crash

import android.content.Context
import android.os.Bundle
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.mmlab.supercontroller.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Crashlytics وتحليلات بسيطة بلا أي بيانات شخصية: أسماء الشاشات العامة فقط.
 * يعمل فقط إن وُضع ملف google-services.json عند البناء؛ وإلا لا يفعل شيئًا.
 * معطّل في نسخ التصحيح حتى لا تختلط بيانات الاختبار.
 */
@Singleton
class Telemetry @Inject constructor(@ApplicationContext private val context: Context) {
    private var analytics: FirebaseAnalytics? = null

    fun init() {
        // بلا google-services.json لا يُهيَّأ Firebase أصلًا
        if (FirebaseApp.getApps(context).isEmpty()) return
        val enabled = !BuildConfig.DEBUG
        FirebaseCrashlytics.getInstance().isCrashlyticsCollectionEnabled = enabled
        analytics = FirebaseAnalytics.getInstance(context).apply { setAnalyticsCollectionEnabled(enabled) }
    }

    /** اسم شاشة عام (مثل "HomeRoute")، وليس أي محتوى. */
    fun screen(name: String) {
        analytics?.logEvent(FirebaseAnalytics.Event.SCREEN_VIEW, Bundle().apply { putString(FirebaseAnalytics.Param.SCREEN_NAME, name) })
    }
}
