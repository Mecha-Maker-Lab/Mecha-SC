package com.mmlab.mechasm.core.domain.edition

/**
 * نسخة التطبيق المبنية: المتجر (play) برصيد وإعلانات، والمالك (owner) بلا حدود ولا إعلانات.
 * التنفيذ في مصدر كل نسخة فقط، فلا يوجد أي كود فتح داخل نسخة المتجر.
 */
interface Edition {
    /** true في نسخة المالك فقط. */
    val ownerUnlocked: Boolean
}
