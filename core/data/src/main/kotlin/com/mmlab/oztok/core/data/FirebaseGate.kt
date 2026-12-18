package com.mmlab.oztok.core.data

import android.content.Context
import com.google.firebase.FirebaseApp
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** هل أُعدّ Firebase (وُضع ملف google-services.json قبل البناء)؟ بدونه نعرض رسالة بدل الانهيار. */
@Singleton
class FirebaseGate @Inject constructor(@ApplicationContext context: Context) {
    val available: Boolean = FirebaseApp.getApps(context).isNotEmpty()
}
