package com.mmlab.oztok.core.data.billing

import android.content.Context
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import com.mmlab.oztok.core.data.AppScope
import com.mmlab.oztok.core.data.CurrentActivity
import com.mmlab.oztok.core.data.server.ServerApi
import com.mmlab.oztok.core.domain.repo.AppResult
import com.mmlab.oztok.core.domain.repo.BillingRepository
import com.mmlab.oztok.core.domain.repo.ErrorKind
import com.mmlab.oztok.core.domain.repo.ProductPrice
import com.mmlab.oztok.core.domain.repo.PurchaseStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * اشتراكات Google Play Billing. العميل لا يمنح رصيدًا أبدًا: كل شراء يُرسل إلى الخادم (verifyPurchase)
 * الذي يتحقق منه عبر Google Play Developer API، ثم يقرّه ويحدّث الخطة والرصيد.
 */
@Singleton
class PlayBillingRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val current: CurrentActivity,
    private val api: ServerApi,
    @AppScope private val scope: CoroutineScope,
) : BillingRepository {
    private val pricesState = MutableStateFlow<Map<String, ProductPrice>>(emptyMap())
    override val prices: StateFlow<Map<String, ProductPrice>> = pricesState
    private val statusState = MutableStateFlow(PurchaseStatus.IDLE)
    override val status: StateFlow<PurchaseStatus> = statusState
    private val details = mutableMapOf<String, ProductDetails>()

    private val listener = PurchasesUpdatedListener { result, purchases ->
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> scope.launch { purchases.orEmpty().forEach { handle(it) } }
            BillingClient.BillingResponseCode.USER_CANCELED -> statusState.value = PurchaseStatus.IDLE
            else -> statusState.value = PurchaseStatus.FAILED
        }
    }

    private val client = BillingClient.newBuilder(context)
        .setListener(listener)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().enablePrepaidPlans().build())
        .enableAutoServiceReconnection()
        .build()

    /** الاتصال بخدمة Play مرة واحدة عند الحاجة. */
    private suspend fun ready(): Boolean {
        if (client.isReady) return true
        val done = CompletableDeferred<Boolean>()
        client.startConnection(
            object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    done.complete(result.responseCode == BillingClient.BillingResponseCode.OK)
                }

                override fun onBillingServiceDisconnected() {
                    if (!done.isCompleted) done.complete(false)
                }
            },
        )
        return done.await()
    }

    override suspend fun loadPrices(productIds: List<String>) {
        if (productIds.isEmpty() || !ready()) return
        val params = QueryProductDetailsParams.newBuilder().setProductList(
            productIds.map { QueryProductDetailsParams.Product.newBuilder().setProductId(it).setProductType(BillingClient.ProductType.SUBS).build() },
        ).build()
        val result = client.queryProductDetails(params)
        result.productDetailsList.orEmpty().forEach { d ->
            details[d.productId] = d
        }
        pricesState.value = details.values.mapNotNull { d ->
            val phase = d.subscriptionOfferDetails?.firstOrNull()?.pricingPhases?.pricingPhaseList?.lastOrNull() ?: return@mapNotNull null
            d.productId to ProductPrice(d.productId, phase.formattedPrice, phase.billingPeriod)
        }.toMap()
    }

    override suspend fun purchase(productId: String): AppResult<Unit> {
        if (!ready()) return AppResult.Failure(ErrorKind.NOT_AVAILABLE)
        val d = details[productId] ?: return AppResult.Failure(ErrorKind.NOT_AVAILABLE)
        val offer = d.subscriptionOfferDetails?.firstOrNull() ?: return AppResult.Failure(ErrorKind.NOT_AVAILABLE)
        val activity = current.activity ?: return AppResult.Failure(ErrorKind.NOT_AVAILABLE)
        val params = BillingFlowParams.newBuilder().setProductDetailsParamsList(
            listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d).setOfferToken(offer.offerToken).build()),
        ).build()
        val result = client.launchBillingFlow(activity, params)
        return if (result.responseCode == BillingClient.BillingResponseCode.OK) AppResult.Success(Unit) else AppResult.Failure(ErrorKind.NOT_AVAILABLE)
    }

    override suspend fun restore(): AppResult<Unit> {
        if (!ready()) return AppResult.Failure(ErrorKind.NOT_AVAILABLE)
        val result = client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build())
        if (result.billingResult.responseCode != BillingClient.BillingResponseCode.OK) return AppResult.Failure(ErrorKind.NOT_AVAILABLE)
        result.purchasesList.forEach { handle(it) }
        return AppResult.Success(Unit)
    }

    /** شراء مكتمل ⇒ تحقق على الخادم. شراء معلّق (دفع نقدي مثلًا) ⇒ رسالة "قيد المعالجة" حتى يكتمل. */
    private suspend fun handle(purchase: Purchase) {
        when (purchase.purchaseState) {
            Purchase.PurchaseState.PENDING -> statusState.value = PurchaseStatus.PENDING
            Purchase.PurchaseState.PURCHASED -> {
                statusState.value = PurchaseStatus.VERIFYING
                val productId = purchase.products.firstOrNull() ?: return
                statusState.value = runCatching { api.verifyPurchase(productId, purchase.purchaseToken) }
                    .fold({ PurchaseStatus.ACTIVE }, { PurchaseStatus.FAILED })
            }
            else -> Unit
        }
    }
}
