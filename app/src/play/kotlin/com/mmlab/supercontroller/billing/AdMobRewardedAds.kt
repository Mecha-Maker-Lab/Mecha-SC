package com.mmlab.supercontroller.billing

import android.app.Activity
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.gms.ads.rewarded.ServerSideVerificationOptions
import com.mmlab.supercontroller.BuildConfig
import com.mmlab.supercontroller.ads.AdsManager
import com.mmlab.supercontroller.core.domain.monetization.EntitlementRepository
import com.mmlab.supercontroller.core.domain.monetization.RewardKind
import com.mmlab.supercontroller.core.domain.monetization.RewardedAds
import com.mmlab.supercontroller.server.EntitlementSync
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * إعلان مكافأة اختياري. المكافأة لا تُمنح على الجهاز: AdMob يرسل تحقق الخادم (SSV) لخادمنا
 * مع معرّف التثبيت ونوع المكافأة، ثم نزامن الاستحقاق الموقّع.
 */
@Singleton
class AdMobRewardedAds @Inject constructor(private val ads: AdsManager, private val entitlements: EntitlementRepository, private val sync: EntitlementSync) :
    RewardedAds {
    override val available: Boolean get() = ads.ready.value

    override suspend fun show(host: Any, reward: RewardKind): Boolean {
        val activity = host as? Activity ?: return false
        val ad = load(activity) ?: return false
        ad.setServerSideVerificationOptions(
            ServerSideVerificationOptions.Builder().setUserId(entitlements.installId()).setCustomData(reward.name).build(),
        )
        val earned = suspendCancellableCoroutine { cont ->
            var got = false
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    if (cont.isActive) cont.resume(got)
                }
                override fun onAdFailedToShowFullScreenContent(e: com.google.android.gms.ads.AdError) {
                    if (cont.isActive) cont.resume(false)
                }
            }
            ad.show(activity) { got = true }
        }
        if (earned) {
            // يصل تحقق AdMob للخادم خلال ثوانٍ
            delay(SSV_WAIT_MS)
            sync.sync()
        }
        return earned
    }

    private suspend fun load(activity: Activity): RewardedAd? {
        if (!ads.awaitReady(TIMEOUT_MS)) return null
        return suspendCancellableCoroutine { cont ->
            RewardedAd.load(
                activity,
                BuildConfig.ADMOB_REWARDED_ID,
                AdRequest.Builder().build(),
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedAd) = cont.resume(ad)
                    override fun onAdFailedToLoad(e: LoadAdError) = cont.resume(null)
                },
            )
        }
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
        const val SSV_WAIT_MS = 3_000L
    }
}
