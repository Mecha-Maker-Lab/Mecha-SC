package com.mmlab.supercontroller

import androidx.activity.ComponentActivity
import com.mmlab.supercontroller.core.domain.monetization.PurchaseResult
import com.mmlab.supercontroller.core.domain.monetization.StoreGateway
import com.mmlab.supercontroller.core.sync.GoogleAuth
import com.mmlab.supercontroller.core.sync.RestoreHint
import javax.inject.Inject

/**
 * عند أول تشغيل بعد التثبيت (أو إعادة التثبيت): نعيد حساب Google المرتبط سابقًا بصمت، ثم نستعيد المشتريات
 * والاشتراكات من Google Play، فيجد المستخدم بياناته جاهزة. كل خطوة مرة واحدة لكل تثبيت.
 */
class ReturningUser @Inject constructor(private val google: GoogleAuth, private val store: StoreGateway, private val hint: RestoreHint) {
    suspend fun run(activity: ComponentActivity) {
        runCatching { google.restoreReturning(activity) }
        if (!hint.firstTime(PURCHASES_KEY)) return
        val result = runCatching { store.restore() }.getOrDefault(PurchaseResult.OFFLINE)
        // دون اتصال أو خادم: نحاول مجددًا في التشغيل التالي
        if (result == PurchaseResult.OFFLINE) hint.retryLater(PURCHASES_KEY)
    }

    private companion object {
        const val PURCHASES_KEY = "purchases"
    }
}
