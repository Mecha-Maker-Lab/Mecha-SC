package com.mmlab.supercontroller.core.automation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.mmlab.supercontroller.core.domain.automation.TriggerEvent
import com.mmlab.supercontroller.core.domain.di.DefaultDispatcher
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** عمل غير متزامن قصير داخل مستقبِل (goAsync) دون حجب الخيط الرئيسي. */
internal fun BroadcastReceiver.async(dispatcher: CoroutineDispatcher, block: suspend () -> Unit) {
    val pending = goAsync()
    CoroutineScope(SupervisorJob() + dispatcher).launch {
        try {
            block()
        } finally {
            pending.finish()
        }
    }
}

/** منبّه أتمتة وقتية: يشغّلها ثم يسجّل موعدها القادم. */
@AndroidEntryPoint
class AlarmReceiver : BroadcastReceiver() {
    @Inject lateinit var hub: AutomationHub

    @Inject @DefaultDispatcher
    lateinit var dispatcher: CoroutineDispatcher

    @Inject lateinit var planner: AlarmPlanner

    @Inject lateinit var repo: com.mmlab.supercontroller.core.domain.automation.AutomationRepository

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(EXTRA_ID) ?: return
        if (intent.action != ACTION) return
        async(dispatcher) {
            hub.dispatch(TriggerEvent.Alarm(id))
            repo.get(id)?.let(planner::schedule)
        }
    }

    companion object {
        const val ACTION = "com.mmlab.supercontroller.automation.ALARM"
        const val EXTRA_ID = "id"
    }
}

/**
 * بعد إعادة التشغيل أو تحديث التطبيق أو تغيّر المنطقة الزمنية/الوقت: نعيد تسجيل كل المنبّهات
 * ونعيد تشغيل خدمة المراقبة إن احتاجتها أتمتة.
 */
@AndroidEntryPoint
class SystemEventsReceiver : BroadcastReceiver() {
    @Inject lateinit var runtime: AutomationRuntime

    @Inject @DefaultDispatcher
    lateinit var dispatcher: CoroutineDispatcher

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in ACTIONS) return
        async(dispatcher) { runtime.refresh(fromBoot = true) }
    }

    companion object {
        val ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
        )
    }
}
