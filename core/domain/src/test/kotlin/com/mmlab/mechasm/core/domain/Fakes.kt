package com.mmlab.mechasm.core.domain

import com.mmlab.mechasm.core.domain.ads.BalanceRules
import com.mmlab.mechasm.core.domain.ads.SpendResult
import com.mmlab.mechasm.core.domain.repo.BalanceRepository
import com.mmlab.mechasm.core.domain.repo.Settings
import com.mmlab.mechasm.core.domain.repo.SettingsChange
import com.mmlab.mechasm.core.domain.repo.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow

/** إعدادات في الذاكرة للاختبارات. */
class FakeSettings(private val s: Settings = Settings()) : SettingsRepository {
    override val settings = MutableStateFlow(s)
    override suspend fun current() = s
    override suspend fun apply(change: SettingsChange) = Unit
    override suspend fun clear() = Unit
}

/** رصيد حقيقي (منطق BalanceRules) في الذاكرة. */
class FakeBalance(start: Int = BalanceRules.REFILL) : BalanceRepository {
    override val balance = MutableStateFlow(start)
    override suspend fun spend(): SpendResult {
        val (next, r) = BalanceRules.spend(balance.value)
        balance.value = next
        return r
    }
    override suspend fun refund() {
        balance.value = BalanceRules.refund(balance.value)
    }
    override suspend fun refill() {
        balance.value = BalanceRules.refill(balance.value)
    }
    override suspend fun reward() {
        balance.value = BalanceRules.reward(balance.value)
    }
}
