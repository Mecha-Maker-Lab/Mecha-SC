package com.mmlab.supercontroller.core.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mmlab.supercontroller.core.domain.automation.Clock
import com.mmlab.supercontroller.core.domain.sync.Remote
import com.mmlab.supercontroller.core.domain.sync.RemoteStore
import com.mmlab.supercontroller.core.domain.sync.SyncController
import com.mmlab.supercontroller.core.domain.sync.SyncEngine
import com.mmlab.supercontroller.core.domain.sync.SyncError
import com.mmlab.supercontroller.core.domain.sync.SyncOutcome
import com.mmlab.supercontroller.core.domain.sync.SyncSection
import com.mmlab.supercontroller.core.domain.sync.SyncStatus
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

@EntryPoint
@InstallIn(SingletonComponent::class)
interface SyncDeps {
    fun engine(): SyncEngine
    fun store(): SyncStore
    fun clock(): Clock
}

/** دورة مزامنة واحدة. الانقطاع يُعاد لاحقًا؛ سحب الإذن وامتلاء التخزين والصيغة الأحدث تتوقف بهدوء مع رسالة في الإعدادات. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val deps = EntryPointAccessors.fromApplication(applicationContext, SyncDeps::class.java)
        if (!deps.store().current().enabled) return Result.success()
        val outcome = try {
            deps.engine().sync()
        } catch (_: IOException) {
            // الكتابة المحلية فشلت (غالبًا امتلاء الهاتف): لا شيء ضاع، والحالة تُعرض في الإعدادات
            deps.store().recordResult(deps.clock().nowUtcMs(), SyncError.STORAGE_FULL)
            return Result.success()
        }
        return when (outcome) {
            is SyncOutcome.Done -> Result.success()
            is SyncOutcome.Failed -> if (outcome.error in RETRYABLE && runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.success()
        }
    }

    private companion object {
        val RETRYABLE = setOf(SyncError.OFFLINE, SyncError.FAILED)
        const val MAX_ATTEMPTS = 5
    }
}

/**
 * صندوق الإرسال: كل تغيير محلي محفوظ أولًا في Room/DataStore، ثم يُجدول إرسال واحد مؤجَّل (يُدمج المتتالي)
 * بشرط وجود شبكة، وعند فتح التطبيق. WorkManager يحفظ الطلب فلا يضيع بإغلاق التطبيق. لا عمل آخر في الخلفية.
 */
@Singleton
class SyncScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sections: Set<@JvmSuppressWildcards SyncSection>,
    private val store: SyncStore,
) {
    fun start(scope: CoroutineScope) {
        scope.launch {
            store.prefs.map { it.enabled }.distinctUntilChanged().collectLatest { on ->
                if (!on) return@collectLatest
                enqueue(0)
                sections.map { it.changes.drop(1) }.merge().collect { enqueue(DEBOUNCE_SECONDS) }
            }
        }
    }

    fun enqueue(delaySeconds: Long) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.REPLACE, request)
    }

    fun cancel() {
        WorkManager.getInstance(context).cancelUniqueWork(NAME)
    }

    val running: Flow<Boolean> = WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(NAME).map { list ->
        list.any { it.state == WorkInfo.State.RUNNING }
    }

    private companion object {
        const val NAME = "drive-sync"
        const val DEBOUNCE_SECONDS = 10L
        const val BACKOFF_SECONDS = 30L
    }
}

/** واجهة الإعدادات للمزامنة. */
@Singleton
class SyncControllerImpl @Inject constructor(
    private val store: SyncStore,
    private val scheduler: SyncScheduler,
    private val remote: RemoteStore,
    private val hint: RestoreHint,
) : SyncController {
    override val status: Flow<SyncStatus> = combine(store.prefs, scheduler.running) { p, running ->
        SyncStatus(available = true, enabled = p.enabled, account = p.account, lastSyncAt = p.lastSyncAt, error = p.error, running = running)
    }

    override suspend fun setEnabled(on: Boolean) {
        store.setEnabled(on)
        if (on) scheduler.enqueue(0) else scheduler.cancel()
    }

    override fun requestSync() = scheduler.enqueue(0)

    override suspend fun clearRemote(): Boolean {
        val ok = remote.clear() is Remote.Ok<*>
        if (ok) store.saveShadow(null)
        return ok
    }

    override suspend fun disconnect() {
        scheduler.cancel()
        store.forget()
        // فصل الحساب يعني ألا نعيد تسجيل الدخول تلقائيًا بعد إعادة التثبيت
        hint.hadAccount = false
    }
}
