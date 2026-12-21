package com.mmlab.supercontroller.feature.automations

import android.content.Context
import android.content.Intent
import com.mmlab.supercontroller.core.domain.text.Fuzzy

/** تطبيق قابل للفتح (من قائمة المشغّل فقط، عبر <queries> لا QUERY_ALL_PACKAGES). */
data class LaunchableApp(val packageName: String, val label: String)

object AppList {
    fun launchable(context: Context): List<LaunchableApp> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .map { LaunchableApp(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
            .filter { it.packageName != context.packageName }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    /** بحث متسامح مع الأخطاء الإملائية والتطبيع العربي. */
    fun filter(apps: List<LaunchableApp>, query: String): List<LaunchableApp> = if (query.isBlank()) apps else Fuzzy.search(query, apps) { it.label }
}
