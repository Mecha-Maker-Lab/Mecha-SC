package com.mmlab.supercontroller.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.acknowledgePurchase
import com.android.billingclient.api.consumePurchase
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import com.mmlab.supercontroller.core.domain.di.DefaultDispatcher
import com.mmlab.supercontroller.core.domain.monetization.ProductIds
import com.mmlab.supercontroller.core.domain.monetization.ProductKind
import com.mmlab.supercontroller.core.domain.monetization.PurchaseResult
import com.mmlab.supercontroller.core.domain.monetization.ServerApi
import com.mmlab.supercontroller.core.domain.monetization.StoreGateway
import com.mmlab.supercontroller.core.domain.monetization.StoreProduct
import com.mmlab.supercontroller.core.domain.monetization.StoreState
import com.mmlab.supercontroller.server.EntitlementSync
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Google Play Billing 9. الأسعار تأتي من Play دائمًا. كل شراء يُرسل لخادمنا للتحقق، ولا امتياز
 * إلا باستحقاق موقّع يعود منه. الرموز (قابلة للاستهلاك) تُستهلك بعد قبول الخادم فقط.
 */
@Singleton
class PlayStoreGateway @Inject constructor(
    @ApplicationContext context: Context,
    private val server: ServerApi,
    private val sync: EntitlementSync,
    @DefaultDispatcher dispatcher: CoroutineDispatcher,
) : StoreGateway,
    PurchasesUpdatedListener {
    private val stateFlow = MutableStateFlow<StoreState>(StoreState.Loading)
    override val state: StateFlow<StoreState> = stateFlow.asStateFlow()

    private val client = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()
    private val details = mutableMapOf<String, ProductDetails>()

    @Volatile private var waiting: CompletableDeferred<PurchaseResult>? = null
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    private suspend fun connect(): Boolean {
        if (client.isReady) return true
        return suspendCancellableCoroutine { cont ->
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(r: BillingResult) {
                    if (cont.isActive) cont.resume(r.responseCode == BillingClient.BillingResponseCode.OK)
                }
                override fun onBillingServiceDisconnected() = Unit
            })
        }
    }

    override suspend fun refresh() {
        if (!connect()) {
            stateFlow.value = StoreState.Unavailable
            return
        }
        details.clear()
        query(ProductIds.subscriptions, BillingClient.ProductType.SUBS)
        query(ProductIds.packs, BillingClient.ProductType.INAPP)
        val products = (ProductIds.subscriptions + ProductIds.packs).mapNotNull { id -> details[id]?.let { toProduct(it) } }
        stateFlow.value = if (products.isEmpty()) StoreState.Unavailable else StoreState.Ready(products)
    }

    private suspend fun query(ids: List<String>, type: String) {
        val params = QueryProductDetailsParams.newBuilder().setProductList(
            ids.map { QueryProductDetailsParams.Product.newBuilder().setProductId(it).setProductType(type).build() },
        ).build()
        client.queryProductDetails(params).productDetailsList?.forEach { details[it.productId] = it }
    }

    private fun toProduct(d: ProductDetails): StoreProduct? = if (d.productType == BillingClient.ProductType.SUBS) {
        val offer = d.subscriptionOfferDetails?.minByOrNull { it.pricingPhases.pricingPhaseList.size }
        val phase = offer?.pricingPhases?.pricingPhaseList?.lastOrNull()
        val trial = d.subscriptionOfferDetails?.any { o -> o.pricingPhases.pricingPhaseList.any { it.priceAmountMicros == 0L } } == true
        phase?.let { StoreProduct(d.productId, ProductKind.SUBSCRIPTION, it.formattedPrice, trial) }
    } else {
        d.oneTimePurchaseOfferDetails?.let { StoreProduct(d.productId, ProductKind.TOKENS, it.formattedPrice) }
    }

    override suspend fun buy(host: Any, productId: String): PurchaseResult {
        val activity = host as? Activity ?: return PurchaseResult.FAILED
        if (!server.configured) return PurchaseResult.OFFLINE
        if (!connect()) return PurchaseResult.OFFLINE
        val d = details[productId] ?: return PurchaseResult.FAILED
        val pp = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d)
        // عرض التجربة المجانية إن وُجد، وإلا العرض الأساسي
        d.subscriptionOfferDetails?.let { offers ->
            val offer = offers.firstOrNull { o -> o.pricingPhases.pricingPhaseList.any { it.priceAmountMicros == 0L } } ?: offers.first()
            pp.setOfferToken(offer.offerToken)
        }
        val wait = CompletableDeferred<PurchaseResult>().also { waiting = it }
        val launched = client.launchBillingFlow(activity, BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(pp.build())).build())
        if (launched.responseCode != BillingClient.BillingResponseCode.OK) return mapError(launched.responseCode)
        return wait.await()
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        val w = waiting
        waiting = null
        if (result.responseCode != BillingClient.BillingResponseCode.OK || purchases.isNullOrEmpty()) {
            w?.complete(mapError(result.responseCode))
            return
        }
        // يصل أيضًا بلا انتظار: شراء معلّق اكتمل لاحقًا في Play، فنتحقق منه بصمت
        scope.launch {
            val r = purchases.map { handle(it) }
            w?.complete(r.firstOrNull() ?: PurchaseResult.FAILED)
        }
    }

    /** التحقق في الخادم ثم الإقرار أو الاستهلاك. الشراء المعلّق ينتظر حتى يكتمل في Play. */
    private suspend fun handle(p: Purchase): PurchaseResult {
        if (p.purchaseState == Purchase.PurchaseState.PENDING) return PurchaseResult.PENDING
        if (p.purchaseState != Purchase.PurchaseState.PURCHASED) return PurchaseResult.FAILED
        val id = p.products.firstOrNull() ?: return PurchaseResult.FAILED
        if (!sync.verify(id, p.purchaseToken)) return PurchaseResult.FAILED
        if (id in ProductIds.packs) {
            client.consumePurchase(ConsumeParams.newBuilder().setPurchaseToken(p.purchaseToken).build())
        } else if (!p.isAcknowledged) {
            client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build())
        }
        return PurchaseResult.VERIFIED
    }

    /** استعادة: نعيد إرسال كل الاشتراكات والمشتريات غير المستهلكة للتحقق، ثم نزامن. */
    override suspend fun restore(): PurchaseResult {
        if (!server.configured || !connect()) return PurchaseResult.OFFLINE
        val all = listOf(BillingClient.ProductType.SUBS, BillingClient.ProductType.INAPP).flatMap { type ->
            client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(type).build()).purchasesList
        }
        val results = all.map { handle(it) }
        sync.sync()
        return when {
            results.any { it == PurchaseResult.VERIFIED } -> PurchaseResult.VERIFIED
            results.any { it == PurchaseResult.PENDING } -> PurchaseResult.PENDING
            all.isEmpty() -> PurchaseResult.CANCELLED
            else -> PurchaseResult.FAILED
        }
    }

    private fun mapError(code: Int): PurchaseResult = when (code) {
        BillingClient.BillingResponseCode.USER_CANCELED -> PurchaseResult.CANCELLED
        BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE, BillingClient.BillingResponseCode.NETWORK_ERROR -> PurchaseResult.OFFLINE
        else -> PurchaseResult.FAILED
    }
}
