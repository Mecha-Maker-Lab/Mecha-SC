package com.mmlab.supercontroller.core.data.ads

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mmlab.supercontroller.core.data.AppScope
import com.mmlab.supercontroller.core.domain.ads.AdBreakSchedule
import com.mmlab.supercontroller.core.domain.ads.AdBreakState
import com.mmlab.supercontroller.core.domain.ads.ScrollResult
import com.mmlab.supercontroller.core.domain.repo.AdBreakRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Context.adBreakStore by preferencesDataStore("ad_breaks")

/**
 * عدّاد الاستراحات الإعلانية: الحالة في الذاكرة كي تُحسب كل ضغطة فورًا دون انتظار القرص،
 * وتُحفظ في DataStore في الخلفية كي لا يُصفَّر العدّاد بإغلاق التطبيق أو إعادة تشغيل الهاتف.
 * لا يُمسح مع "مسح البيانات" حتى لا يصير المسح طريقًا لتخطي الإعلان.
 */
@Singleton
class DataStoreAdBreakRepository @Inject constructor(@ApplicationContext private val context: Context, @AppScope private val scope: CoroutineScope) :
    AdBreakRepository {
    private object Keys {
        val scrolls = intPreferencesKey("scrolls_since_break")
        val index = intPreferencesKey("interval_index")
    }

    private val mutex = Mutex()
    private val state = MutableStateFlow(AdBreakState())

    // التحميل الأول من القرص مرة واحدة؛ كل عملية تنتظره قبل أن تعدّل الحالة
    private val loaded = scope.async {
        val p = context.adBreakStore.data.first()
        state.value = AdBreakState(scrollsSinceBreak = p[Keys.scrolls] ?: 0, intervalIndex = p[Keys.index] ?: 0)
    }

    override val untilBreak: StateFlow<Int> = state.map(AdBreakSchedule::untilBreak)
        .stateIn(scope, SharingStarted.Eagerly, AdBreakSchedule.untilBreak(state.value))

    override suspend fun onScroll(): ScrollResult = update { AdBreakSchedule.onScroll(it) }

    override suspend fun complete() {
        update { AdBreakSchedule.complete(it) to Unit }
    }

    /** الحالة بعد التحميل من القرص (للاختبارات). */
    internal suspend fun snapshot(): AdBreakState {
        loaded.await()
        return state.value
    }

    /** تعديل الحالة بالترتيب (Mutex) ثم الحفظ في الخلفية دون تأخير الضغطة. */
    private suspend fun <T> update(block: (AdBreakState) -> Pair<AdBreakState, T>): T {
        loaded.await()
        return mutex.withLock {
            val (next, result) = block(state.value)
            if (next != state.value) {
                state.value = next
                scope.launch { save(next) }
            }
            result
        }
    }

    private suspend fun save(s: AdBreakState) {
        context.adBreakStore.edit {
            it[Keys.scrolls] = s.scrollsSinceBreak
            it[Keys.index] = s.intervalIndex
        }
    }
}
