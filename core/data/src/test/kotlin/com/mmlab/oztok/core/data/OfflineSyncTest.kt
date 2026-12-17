package com.mmlab.oztok.core.data

import com.google.common.truth.Truth.assertThat
import com.mmlab.oztok.core.data.balance.LedgerBalanceRepository
import com.mmlab.oztok.core.data.balance.LedgerStore
import com.mmlab.oztok.core.data.server.ServerApi
import com.mmlab.oztok.core.data.server.SyncResult
import com.mmlab.oztok.core.domain.balance.DeductResult
import com.mmlab.oztok.core.domain.balance.LedgerState
import com.mmlab.oztok.core.domain.balance.PendingOp
import com.mmlab.oztok.core.domain.balance.ServerBalance
import com.mmlab.oztok.core.domain.plan.PlanCatalog
import com.mmlab.oztok.core.domain.repo.AuthRepository
import com.mmlab.oztok.core.domain.repo.PlanRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OfflineSyncTest {
    private val now = 1_000_000L
    private val start = ServerBalance("free", 3, false, 0L, now + 100_000, quota = 10)

    private class MemoryStore(var saved: LedgerState) : LedgerStore {
        override suspend fun load() = saved
        override suspend fun save(state: LedgerState) {
            saved = state
        }
    }

    /** خادم وهمي يطبّق منطق الخادم الحقيقي: لا خصم مكرر ولا رصيد تحت الصفر. */
    private class FakeServer(var remaining: Int) : ServerApi {
        var online = false
        val applied = mutableSetOf<String>()
        override suspend fun ensureAccount() = error("offline")
        override suspend fun syncUsage(ops: List<PendingOp>): SyncResult {
            check(online) { "offline" }
            val fresh = ops.filter { applied.add(it.id) }
            remaining = (remaining - fresh.size).coerceAtLeast(0)
            return SyncResult(ServerBalance("free", remaining, false, 0L, 1_100_000L, 10), ops.map { it.id })
        }
        override suspend fun verifyPurchase(productId: String, purchaseToken: String) = error("unused")
        override fun observe(uid: String) = emptyFlow<ServerBalance?>()
    }

    private fun repo(scope: TestScope, store: LedgerStore, server: ServerApi, scheduled: MutableList<Unit>, guest: Boolean = false) = LedgerBalanceRepository(
        features = com.mmlab.oztok.core.domain.config.AppFeatures(guestMode = guest),
        store = store,
        api = server,
        plans = object : PlanRepository {
            override val catalog = MutableStateFlow(PlanCatalog.DEFAULT)
            override suspend fun refresh() = Unit
        },
        auth = object : AuthRepository {
            override val userId = MutableStateFlow<String?>(null)
            override suspend fun signInWithGoogle() = com.mmlab.oztok.core.domain.repo.AppResult.Success(Unit)
            override suspend fun signOut() = Unit
        },
        clock = { now },
        scheduler = { scheduled.add(Unit) },
        scope = scope.backgroundScope,
    )

    @Test fun offlineDeductsLocallyQueuesAndSchedulesSync() = runTest(UnconfinedTestDispatcher()) {
        val store = MemoryStore(LedgerState(start))
        val scheduled = mutableListOf<Unit>()
        val repo = repo(this, store, FakeServer(3), scheduled)
        assertThat(repo.deduct()).isEqualTo(DeductResult.Allowed(2))
        assertThat(repo.deduct()).isEqualTo(DeductResult.Allowed(1))
        advanceUntilIdle()
        assertThat(store.saved.pending).hasSize(2)
        assertThat(scheduled).isNotEmpty()
        assertThat(repo.balance.value.remaining).isEqualTo(1)
    }

    @Test fun guestModeWithoutAccountIsUnlimitedAndQueuesNothing() = runTest(UnconfinedTestDispatcher()) {
        val store = MemoryStore(LedgerState())
        val scheduled = mutableListOf<Unit>()
        val repo = repo(this, store, FakeServer(0), scheduled, guest = true)
        repeat(100) { assertThat(repo.deduct()).isEqualTo(DeductResult.Allowed(null)) }
        advanceUntilIdle()
        assertThat(store.saved.pending).isEmpty()
        assertThat(scheduled).isEmpty()
        assertThat(repo.balance.value.remaining).isNull()
        assertThat(repo.balance.value.loaded).isTrue()
    }

    @Test fun storeBuildWithoutAccountHasNoScrolls() = runTest(UnconfinedTestDispatcher()) {
        val repo = repo(this, MemoryStore(LedgerState()), FakeServer(0), mutableListOf(), guest = false)
        assertThat(repo.deduct()).isEqualTo(DeductResult.Exhausted)
    }

    @Test fun syncWhenBackOnlineClearsQueueAndUsesServerValue() = runTest(UnconfinedTestDispatcher()) {
        val store = MemoryStore(LedgerState(start))
        val server = FakeServer(3)
        val repo = repo(this, store, server, mutableListOf())
        repo.deduct()
        repo.deduct()
        advanceUntilIdle()
        server.online = true
        assertThat(repo.sync()).isTrue()
        assertThat(store.saved.pending).isEmpty()
        assertThat(server.remaining).isEqualTo(1)
        assertThat(repo.balance.value.remaining).isEqualTo(1)
    }

    @Test fun serverNeverGoesBelowZeroAfterSync() = runTest(UnconfinedTestDispatcher()) {
        // الجهاز ظنّ أن لديه 3، لكن الخادم صار 1 (استُهلك من جهاز آخر)
        val store = MemoryStore(LedgerState(start))
        val server = FakeServer(1)
        val repo = repo(this, store, server, mutableListOf())
        repeat(3) { repo.deduct() }
        advanceUntilIdle()
        server.online = true
        repo.sync()
        assertThat(server.remaining).isEqualTo(0)
        assertThat(repo.balance.value.remaining).isEqualTo(0)
        assertThat(repo.deduct()).isEqualTo(DeductResult.Exhausted)
    }

    @Test fun queueSurvivesRestart() = runTest(UnconfinedTestDispatcher()) {
        val store = MemoryStore(LedgerState(start, listOf(PendingOp("old", now))))
        val repo = repo(this, store, FakeServer(3), mutableListOf())
        assertThat(repo.deduct()).isEqualTo(DeductResult.Allowed(1))
    }
}
