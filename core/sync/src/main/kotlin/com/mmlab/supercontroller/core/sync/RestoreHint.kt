package com.mmlab.supercontroller.core.sync

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * علامة «مستخدم عائد»: قيمة منطقية واحدة بلا بريد ولا رموز، تُنسخ احتياطيًا (restore_hint.xml في قواعد النسخ)
 * فتعود بعد إعادة التثبيت. ومعها علامة محاولة الاستعادة في ملف لا يُنسخ، كي تُجرّب مرة واحدة لكل تثبيت.
 */
@Singleton
class RestoreHint @Inject constructor(@ApplicationContext context: Context) {
    private val hint = context.getSharedPreferences(HINT_FILE, Context.MODE_PRIVATE)
    private val local = context.getSharedPreferences(LOCAL_FILE, Context.MODE_PRIVATE)

    /** كان المستخدم قد ربط حساب Google قبل إعادة التثبيت. */
    var hadAccount: Boolean
        get() = hint.getBoolean(KEY, false)
        set(value) = hint.edit { putBoolean(KEY, value) }

    /** يعيد true مرة واحدة فقط لكل تثبيت ولكل مفتاح. */
    fun firstTime(key: String): Boolean {
        if (local.getBoolean(key, false)) return false
        local.edit { putBoolean(key, true) }
        return true
    }

    /** السماح بمحاولة جديدة (مثلًا حين لم يكن الخادم متاحًا). */
    fun retryLater(key: String) = local.edit { remove(key) }

    private companion object {
        const val HINT_FILE = "restore_hint"
        const val LOCAL_FILE = "restore_attempts"
        const val KEY = "had_account"
    }
}
