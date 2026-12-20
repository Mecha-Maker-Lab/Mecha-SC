package com.mmlab.supercontroller.core.domain.edition

/**
 * نسخة التطبيق المبنية. نسخة المتجر (play) تعتمد على الخادم في كل ما هو مدفوع،
 * ونسخة المالك (owner) تفتح كل شيء بلا إعلانات ولا شراء. التنفيذ في مصدر كل نسخة فقط،
 * فلا يوجد أي كود فتح داخل نسخة المتجر.
 */
interface Edition {
    /** true في نسخة المالك فقط. */
    val ownerUnlocked: Boolean
}
