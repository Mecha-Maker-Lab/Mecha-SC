package com.mmlab.oztok.core.data.plan

import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings
import com.mmlab.oztok.core.data.FirebaseGate
import com.mmlab.oztok.core.domain.plan.PlanCatalog
import com.mmlab.oztok.core.domain.plan.RemoteConfigParser
import com.mmlab.oztok.core.domain.repo.PlanRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await

/** الخطط والحصص وفترات التجديد ومكافأة الإعلان: كلها من Remote Config وتتغير دون تحديث التطبيق. */
@Singleton
class RemoteConfigPlanRepository @Inject constructor(private val gate: FirebaseGate) : PlanRepository {
    private val state = MutableStateFlow(PlanCatalog.DEFAULT)
    override val catalog: StateFlow<PlanCatalog> = state

    override suspend fun refresh() {
        if (!gate.available) return
        val rc = FirebaseRemoteConfig.getInstance()
        runCatching {
            rc.setConfigSettingsAsync(remoteConfigSettings { minimumFetchIntervalInSeconds = FETCH_INTERVAL_S }).await()
            // نعرض القيم المحفوظة فورًا، ثم نحدّث بعد الجلب
            publish(rc)
            rc.fetchAndActivate().await()
        }
        publish(rc)
    }

    private fun publish(rc: FirebaseRemoteConfig) {
        state.value = RemoteConfigParser.parse(
            rc.getString(RemoteConfigParser.KEY_PLANS),
            rc.getLong(RemoteConfigParser.KEY_REWARD_SCROLLS),
            fallback = state.value,
        )
    }

    private companion object {
        const val FETCH_INTERVAL_S = 3600L
    }
}
