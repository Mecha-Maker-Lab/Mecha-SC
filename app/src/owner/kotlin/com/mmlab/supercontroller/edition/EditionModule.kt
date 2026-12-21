package com.mmlab.supercontroller.edition

import com.mmlab.supercontroller.core.domain.devices.CloudApi
import com.mmlab.supercontroller.core.domain.devices.NoCloud
import com.mmlab.supercontroller.core.domain.edition.Edition
import com.mmlab.supercontroller.core.domain.monetization.PurchaseResult
import com.mmlab.supercontroller.core.domain.monetization.RewardKind
import com.mmlab.supercontroller.core.domain.monetization.RewardedAds
import com.mmlab.supercontroller.core.domain.monetization.ServerApi
import com.mmlab.supercontroller.core.domain.monetization.StoreGateway
import com.mmlab.supercontroller.core.domain.monetization.StoreState
import com.mmlab.supercontroller.core.domain.sync.AccountLinker
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** نسخة المالك: كل الميزات مفتوحة، بلا إعلانات ولا شراء ولا خادم. هذا الملف لا يُبنى في نسخة المتجر. */
@Module
@InstallIn(SingletonComponent::class)
object EditionModule {
    @Provides
    fun edition(): Edition = OwnerUnlock

    @Provides
    fun store(): StoreGateway = OwnerStore

    @Provides
    fun rewarded(): RewardedAds = OwnerRewarded

    @Provides
    fun server(): ServerApi = OwnerServer

    @Provides
    fun linker(): AccountLinker = NoLinker

    @Provides
    fun cloud(): CloudApi = NoCloud
}

/** فتح المالك: موجود في مصدر owner وحده، ويتحقق اختبار من غيابه عن APK المتجر. */
object OwnerUnlock : Edition {
    override val ownerUnlocked: Boolean = true
}

private object OwnerStore : StoreGateway {
    override val state: StateFlow<StoreState> = MutableStateFlow(StoreState.Unavailable)
    override suspend fun refresh() = Unit
    override suspend fun buy(host: Any, productId: String) = PurchaseResult.CANCELLED
    override suspend fun restore() = PurchaseResult.CANCELLED
}

private object OwnerRewarded : RewardedAds {
    override val available = false
    override suspend fun show(host: Any, reward: RewardKind) = false
}

private object OwnerServer : ServerApi {
    override val configured = false
    override suspend fun verifyPurchase(productId: String, purchaseToken: String): String? = null
    override suspend fun entitlement(): String? = null
    override suspend fun lease(): String? = null
    override suspend fun reconcile(runIds: List<Pair<String, String>>): Set<String> = emptySet()
}

// نسخة المالك بلا خادم ولا رصيد: المزامنة مع Drive وحدها
private object NoLinker : AccountLinker {
    override val available = false
    override suspend fun link(idToken: String) = false
}
