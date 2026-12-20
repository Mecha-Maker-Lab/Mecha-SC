package com.mmlab.supercontroller.core.data

import android.app.Activity
import java.lang.ref.WeakReference
import javax.inject.Inject
import javax.inject.Singleton

/**
 * النشاط الظاهر الآن (يسجله :app عبر ActivityLifecycleCallbacks). تحتاجه واجهات Google التي تعرض
 * نافذتها فوق التطبيق: اختيار الحساب، والشراء، والإعلانات.
 */
@Singleton
class CurrentActivity @Inject constructor() {
    private var ref: WeakReference<Activity>? = null
    val activity: Activity? get() = ref?.get()?.takeUnless { it.isFinishing || it.isDestroyed }

    fun set(activity: Activity) {
        ref = WeakReference(activity)
    }
    fun clear(activity: Activity) {
        if (ref?.get() === activity) ref = null
    }
}
