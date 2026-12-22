package com.mmlab.mechasm.core.control

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import androidx.core.net.toUri
import com.mmlab.mechasm.core.domain.control.SocialApp
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** يعرف التطبيقات المثبّتة ويفتحها. الأيقونة من التطبيق نفسه على هاتف المستخدم، فلا ننسخ شعار أحد. */
@Singleton
class SocialLauncher @Inject constructor(@ApplicationContext private val context: Context) {
    private fun launchIntent(app: SocialApp): Intent? = app.packages.firstNotNullOfOrNull { context.packageManager.getLaunchIntentForPackage(it) }

    fun installed(): Set<SocialApp> = SocialApp.entries.filter { launchIntent(it) != null }.toSet()

    fun icon(app: SocialApp): Drawable? = app.packages.firstNotNullOfOrNull { runCatching { context.packageManager.getApplicationIcon(it) }.getOrNull() }

    /** يبدأ خدمة السماعة والصوت والتمرير. يُستدعى وتطبيقنا ظاهر، فيسمح النظام بالميكروفون. */
    fun startSession() = ControlSessionService.start(context)

    /** يفتح التطبيق، أو صفحته في Play إن لم يكن مثبّتًا. */
    fun open(app: SocialApp): Boolean {
        val intent = launchIntent(app) ?: Intent(Intent.ACTION_VIEW, "market://details?id=${app.packages.first()}".toUri())
        return runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }
}
