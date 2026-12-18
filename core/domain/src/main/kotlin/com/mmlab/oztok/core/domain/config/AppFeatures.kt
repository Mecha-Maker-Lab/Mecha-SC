package com.mmlab.oztok.core.domain.config

/**
 * مزايا تختلف حسب نوع البناء (يحددها التطبيق من BuildConfig).
 *
 * @property guestMode نسخة المطوّر للتجربة فقط (build type `personal`): تسجيل الدخول اختياري،
 *   ومن لا يسجّل الدخول يحصل على تمرير بلا حد محليًا. دائمًا false في نسخة المتجر.
 */
data class AppFeatures(val guestMode: Boolean)
