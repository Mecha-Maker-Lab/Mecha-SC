package com.mmlab.mechasm.core.data.ads

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mmlab.mechasm.core.data.AppScope
import com.mmlab.mechasm.core.domain.ads.BalanceRules
import com.mmlab.mechasm.core.domain.ads.SpendResult
import com.mmlab.mechasm.core.domain.repo.BalanceRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Context.balanceStore by preferencesDataStore("balance")

/**
 * رصيد الأوامر: في الذاكرة كي يُخصم فورًا دون انتظار القرص، ويُحفظ في DataStore في الخلفية.
 * لا يُمسح مع "مسح البيانات" حتى لا يصير المسح طريقًا لتخطي الإعلان ولا يضيع رصيد كسبه المستخدم.
 */
@Singleton
class DataStoreBalanceRepository @Inject constructor(@ApplicationContext private val context: Context, @AppScope private val scope: CoroutineScope) :
    BalanceRepository {
    private val key = intPreferencesKey("commands")
    private val mutex = Mutex()
    private val state = MutableStateFlow(BalanceRules.REFILL)
    override val balance: StateFlow<Int> = state.asStateFlow()

    // التحميل الأول من القرص مرة واحدة؛ كل عملية تنتظره قبل أن تعدّل الرصيد
    private val loaded = scope.async { state.value = BalanceRules.clean(context.balanceStore.data.first()[key] ?: BalanceRules.REFILL) }

    override suspend fun spend(): SpendResult = update(BalanceRules::spend)
    override suspend fun refund() = update { BalanceRules.refund(it) to Unit }
    override suspend fun refill() = update { BalanceRules.refill(it) to Unit }
    override suspend fun reward() = update { BalanceRules.reward(it) to Unit }

    /** الرصيد بعد التحميل من القرص (للاختبارات). */
    internal suspend fun snapshot(): Int {
        loaded.await()
        return state.value
    }

    private suspend fun <T> update(block: (Int) -> Pair<Int, T>): T {
        loaded.await()
        return mutex.withLock {
            val (next, result) = block(state.value)
            if (next != state.value) {
                state.value = next
                // نكتب أحدث قيمة وقت الكتابة: ترتيب الحفظ لا يعيد رصيدًا أقدم
                scope.launch { context.balanceStore.edit { it[key] = state.value } }
            }
            result
        }
    }
}
