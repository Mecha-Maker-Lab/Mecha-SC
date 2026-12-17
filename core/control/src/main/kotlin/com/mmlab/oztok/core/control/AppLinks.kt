package com.mmlab.oztok.core.control

import android.content.Intent

/** شاشات التطبيق التي تفتحها وحدة التحكم (ينفذها :app كي لا تعتمد الوحدة على الواجهة). */
interface AppLinks {
    /** شاشة الإعلان بمكافأة عند نفاد الرصيد. */
    fun rewardedIntent(): Intent

    /** فتح التطبيق من إشعار خدمة الجلسة. */
    fun homeIntent(): Intent
}
