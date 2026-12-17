package com.mmlab.oztok

import android.app.Activity
import android.app.Application
import android.os.Bundle
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.mmlab.oztok.core.data.CurrentActivity
import com.mmlab.oztok.crash.CrashGuard
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/** نقطة البداية: معالج الأعطال أولًا، وWorkManager عبر Hilt، وتتبع النشاط الظاهر لواجهات Google. */
@HiltAndroidApp
class OzTokApp :
    Application(),
    Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory

    @Inject lateinit var crashGuard: CrashGuard

    @Inject lateinit var currentActivity: CurrentActivity

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        crashGuard.install()
        crashGuard.onProcessStart()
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
