package com.mmlab.supercontroller.core.automation

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.domain.automation.Action
import com.mmlab.supercontroller.core.domain.automation.ActionStep
import com.mmlab.supercontroller.core.domain.automation.Automation
import com.mmlab.supercontroller.core.domain.automation.Trigger
import java.time.Instant
import java.time.ZoneId
import java.util.TimeZone
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager

/** تسجيل المنبّهات وإعادة تسجيلها بعد الإقلاع وتغيّر المنطقة الزمنية. */
@RunWith(RobolectricTestRunner::class)
class AlarmPlannerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val am = context.getSystemService(AlarmManager::class.java)
    private val original = TimeZone.getDefault()

    private fun auto(id: String, trigger: Trigger, enabled: Boolean = true) =
        Automation(id, id, trigger, actions = listOf(ActionStep(Action.Vibrate(100))), enabled = enabled, updatedAt = System.currentTimeMillis())

    /** كل المنبّهات المسجّلة (نسحبها من الظل واحدًا واحدًا). */
    private fun drain(): List<ShadowAlarmManager.ScheduledAlarm> = generateSequence { shadowOf(am).nextScheduledAlarm }.toList()

    @After fun restoreZone() {
        TimeZone.setDefault(original)
    }

    @Test fun onlyEnabledTimedAutomationsGetAlarms() = runBlocking {
        val repo = FakeAutomations(
            auto("time", Trigger.TimeOfDay(8, 0)),
            auto("count", Trigger.Countdown(30)),
            auto("off", Trigger.TimeOfDay(9, 0), enabled = false),
            auto("charge", Trigger.Charging(true)),
        )
        AlarmPlanner(context, repo).rescheduleAll()
        assertThat(drain()).hasSize(2)
    }

    @Test fun disablingCancelsTheAlarm() = runBlocking {
        val a = auto("time", Trigger.TimeOfDay(8, 0))
        val repo = FakeAutomations(a)
        val planner = AlarmPlanner(context, repo)
        planner.rescheduleAll()
        assertThat(shadowOf(am).peekNextScheduledAlarm()).isNotNull()
        repo.save(a.copy(enabled = false))
        planner.rescheduleAll()
        assertThat(shadowOf(am).peekNextScheduledAlarm()).isNull()
    }

    @Test fun timeZoneChangeReRegistersAtLocalTime() = runBlocking {
        val planner = AlarmPlanner(context, FakeAutomations(auto("time", Trigger.TimeOfDay(8, 0))))
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Riyadh"))
        planner.rescheduleAll()
        val riyadh = drain().single().triggerAtMs
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
        // هذا ما يفعله SystemEventsReceiver عند TIMEZONE_CHANGED عبر AutomationRuntime.refresh
        planner.rescheduleAll()
        val ny = drain().single().triggerAtMs
        assertThat(ny).isNotEqualTo(riyadh)
        val local = Instant.ofEpochMilli(ny).atZone(ZoneId.of("America/New_York"))
        assertThat(local.hour to local.minute).isEqualTo(8 to 0)
    }

    @Test fun rebootUpdateAndClockChangesReachTheReceiver() {
        // المستقبِل مسجّل في البيان لكل أحداث إعادة التسجيل
        SystemEventsReceiver.ACTIONS.forEach { action ->
            val found = context.packageManager.queryBroadcastReceivers(Intent(action).setPackage(context.packageName), 0)
            assertThat(found.map { it.activityInfo.name }).contains(SystemEventsReceiver::class.java.name)
        }
        assertThat(SystemEventsReceiver.ACTIONS).containsAtLeast(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
        )
    }
}
