package com.mmlab.supercontroller.core.devices

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * إذن الشبكة المحلية: على Android 17 (API 37) وما بعده يُحجب الوصول للأجهزة المحلية
 * حتى يمنح المستخدم ACCESS_LOCAL_NETWORK (ضمن مجموعة «الأجهزة القريبة»). قبلها لا يلزم.
 */
object LocalNetwork {
    const val PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"
    private const val API_ENFORCED = 37

    /** هل يلزم طلب الإذن على هذا الهاتف؟ */
    val required: Boolean get() = Build.VERSION.SDK_INT >= API_ENFORCED

    fun granted(context: Context): Boolean = !required || ContextCompat.checkSelfPermission(context, PERMISSION) == PackageManager.PERMISSION_GRANTED
}
