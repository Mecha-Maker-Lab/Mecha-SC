package com.mmlab.oztok.core.data.balance

import com.mmlab.oztok.core.data.AppScope
import com.mmlab.oztok.core.data.Clock
import com.mmlab.oztok.core.data.server.ServerApi
import com.mmlab.oztok.core.domain.balance.DeductResult
import com.mmlab.oztok.core.domain.balance.Ledger
import com.mmlab.oztok.core.domain.balance.LedgerState
import com.mmlab.oztok.core.domain.balance.ServerBalance
import com.mmlab.oztok.core.domain.config.AppFeatures
import com.mmlab.oztok.core.domain.repo.AuthRepository
import com.mmlab.oztok.core.domain.repo.BalanceRepository
import com.mmlab.oztok.core.domain.repo.BalanceView
import com.mmlab.oztok.core.domain.repo.PlanRepository
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** طلب مزامنة لاحقة عند عودة الإنترنت (WorkManager في التطبيق الحقيقي). */
fun interface SyncScheduler {
    fun schedule()
}

/**
 * الرصيد: الخصم فوري في الذاكرة (لا ننتظر القرص ولا الشبكة قبل الإيماءة)، ثم يُحفظ ويُزامَن في الخلفية.
 * دون إنترنت نخصم محليًا ونحفظ الطابور، والخادم يوفّق عند العودة ولا ينزل الرصيد تحت الصفر.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class LedgerBalanceRepository @Inject constructor(
    private val store: LedgerStore,
    private val api: ServerApi,
    private val plans: PlanRepository,
    private val auth: AuthRepository,
    private val clock: Clock,
    private val scheduler: SyncScheduler,
    @AppScope private val scope: CoroutineScope,
    private val features: AppFeatures,
) : BalanceRepository {
    private val state = MutableStateFlow<LedgerState?>(null)
    private val mutex = Mutex()
    private val loaded = CompletableDeferred<Unit>()
    private val syncMutex = Mutex()

    init {
        scope.launch {
            val stored = store.load()
            state.compareAndSet(null, stored)
            loaded.complete(Unit)
        }
        // متابعة الخادم: الشراء ومكافآت الإعلانات تصل من هنا
        auth.userId.flatMapLatest { uid -> if (uid == null) emptyFlow() else api.observe(uid) }
            .filterNotNull()
            .onEach { onServer(it) }
            .launchIn(scope)
        auth.userId.filterNotNull().onEach {
            runCatching { onServer(api.ensureAccount()) }
            sync()
        }.launchIn(scope)
    }

    override val balance: StateFlow<BalanceView> = combine(state, plans.catalog, auth.userId) { s, catalog, uid ->
        // نسخة التجربة دون حساب: تمرير بلا حد محليًا
        if (isGuest(uid)) return@combine BalanceView(true, catalog.plan(null).id, null, 0, null, false)
        val ledger = s ?: LedgerState()
        val server = ledger.server
        val now = clock.now()
        val plan = catalog.plan(server?.planId)
        BalanceView(
            loaded = server != null,
            planId = plan.id,
            remaining = Ledger.effectiveRemaining(ledger, now),
            quota = server?.quota ?: (plan.quota ?: 0),
            nextResetMillis = Ledger.nextReset(ledger, plan.period, now),
            isSubscriber = server != null && !plan.isFree,
        )
    }.stateIn(scope, SharingStarted.Eagerly, BalanceView(false, "free", 0, 0, null, false))

    private fun isGuest(uid: String?) = features.guestMode && uid == null

    override suspend fun deduct(): DeductResult {
        if (isGuest(auth.userId.value)) return DeductResult.Allowed(null)
        loaded.await()
        val result = mutex.withLock {
            val current = state.value ?: LedgerState()
            val (next, r) = Ledger.deduct(current, UUID.randomUUID().toString(), clock.now())
            state.value = next
            r
        }
        if (result is DeductResult.Allowed && result.remaining != null) {
            scope.launch {
                persist()
                if (!sync()) scheduler.schedule()
            }
        }
        return result
    }

    override suspend fun sync(): Boolean = syncMutex.withLock {
        loaded.await()
        val pending = state.value?.pending.orEmpty()
        if (pending.isEmpty()) return true
        val result = runCatching { api.syncUsage(pending) }.getOrNull() ?: return false
        mutex.withLock { state.value = Ledger.applyServer(state.value ?: LedgerState(), result.balance, result.acknowledged) }
        persist()
        true
    }

    private suspend fun onServer(server: ServerBalance) {
        loaded.await()
        mutex.withLock { state.value = Ledger.applyServer(state.value ?: LedgerState(), server) }
        persist()
    }

    private suspend fun persist() {
        state.value?.let { store.save(it) }
    }
}
