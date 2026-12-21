package com.mmlab.supercontroller.core.automation

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.mmlab.supercontroller.core.domain.automation.Automation
import com.mmlab.supercontroller.core.domain.automation.AutomationRepository
import com.mmlab.supercontroller.core.domain.automation.Scheduler
import com.mmlab.supercontroller.core.domain.automation.Trigger
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * يسجّل منبّهًا لكل أتمتة وقتية مفعّلة. يُعاد الحساب كاملًا بعد إعادة التشغيل والتحديث
 * وتغيّر المنطقة الزمنية أو الوقت، وبعد كل حفظ. المنبّه الدقيق إن سمح النظام، وإلا تقريبي مع إشعار في صفحة الجاهزية.
 */
@Singleton
class AlarmPlanner @Inject constructor(@ApplicationContext private val context: Context, private val repo: AutomationRepository) {
    private val am = context.getSystemService(AlarmManager::class.java)
    private val registered = mutableSetOf<String>()

    fun exactAllowed(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()

    suspend fun rescheduleAll() {
        val list = repo.all()
        val keep = list.filter { it.enabled && it.trigger.isTimed() }.map { it.id }.toSet()
        (registered - keep).forEach { cancel(it) }
        list.forEach { schedule(it) }
    }

    fun schedule(a: Automation) {
        if (!a.enabled || !a.trigger.isTimed()) {
            cancel(a.id)
            return
        }
        // العد التنازلي يبدأ من آخر حفظ للأتمتة ويعمل مرة واحدة
        val at = Scheduler.nextFire(a.trigger, ZonedDateTime.now(), a.updatedAt) ?: return cancel(a.id)
        if (at <= System.currentTimeMillis()) return cancel(a.id)
        val pi = pending(a.id)
        if (exactAllowed()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        synchronized(registered) { registered += a.id }
    }

    fun cancel(id: String) {
        am.cancel(pending(id))
        synchronized(registered) { registered -= id }
    }

    private fun pending(id: String): PendingIntent = PendingIntent.getBroadcast(
        context,
        id.hashCode(),
        Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION).putExtra(AlarmReceiver.EXTRA_ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun Trigger.isTimed() = this is Trigger.TimeOfDay || this is Trigger.Sun || this is Trigger.Countdown
}
