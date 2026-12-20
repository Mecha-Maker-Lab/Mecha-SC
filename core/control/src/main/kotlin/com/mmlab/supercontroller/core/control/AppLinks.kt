package com.mmlab.supercontroller.core.control

import android.content.Intent

/** شاشات التطبيق التي تفتحها وحدة التحكم (ينفذها :app كي لا تعتمد الوحدة على الواجهة). */
interface AppLinks {
    /** شاشة الاستراحة الإعلانية عند حلول موعد الإعلان. */
    fun adBreakIntent(): Intent

    /** فتح التطبيق من إشعار خدمة الجلسة. */
    fun homeIntent(): Intent
}
