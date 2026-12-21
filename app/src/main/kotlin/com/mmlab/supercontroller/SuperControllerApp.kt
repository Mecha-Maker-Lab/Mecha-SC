package com.mmlab.supercontroller

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import com.google.android.play.core.splitcompat.SplitCompat
import com.mmlab.supercontroller.core.data.AppScope
import com.mmlab.supercontroller.core.data.CurrentActivity
import com.mmlab.supercontroller.core.sync.SyncScheduler
import com.mmlab.supercontroller.crash.CrashGuard
import com.mmlab.supercontroller.crash.Telemetry
import com.mmlab.supercontroller.mika.MikaLauncher
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope

/** نقطة البداية: معالج الأعطال أولًا، ثم Crashlytics والتحليلات، ثم المزامنة الاختيارية، ثم تتبع النشاط الظاهر لواجهات Google. */
@HiltAndroidApp
class SuperControllerApp : Application() {
    @Inject lateinit var crashGuard: CrashGuard

    @Inject lateinit var telemetry: Telemetry

    @Inject lateinit var currentActivity: CurrentActivity

    @Inject lateinit var sync: SyncScheduler

    @Inject lateinit var mika: MikaLauncher

    @Inject @AppScope
    lateinit var appScope: CoroutineScope

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        // الوحدات المنزّلة عند الطلب تصبح متاحة فورًا دون إعادة تشغيل التطبيق
        SplitCompat.install(this)
    }

    override fun onCreate() {
        super.onCreate()
        crashGuard.install()
        crashGuard.onProcessStart()
        telemetry.init()
        // المزامنة الاختيارية: لا تعمل إلا إن فعّلها المستخدم
        sync.start(appScope)
        // ميكا من زر أو رسالة سريعة: تفتح لوحتها فوق التطبيق الظاهر
        mika.start()
        registerActivityLifecycleCallbacks(
            object : ActivityLifecycleCallbacks {
                override fun onActivityResumed(activity: Activity) = currentActivity.set(activity)
                override fun onActivityPaused(activity: Activity) = Unit
                override fun onActivityDestroyed(activity: Activity) = currentActivity.clear(activity)
                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = currentActivity.set(activity)
                override fun onActivityStarted(activity: Activity) = Unit
                override fun onActivityStopped(activity: Activity) = Unit
                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            },
        )
    }
}
