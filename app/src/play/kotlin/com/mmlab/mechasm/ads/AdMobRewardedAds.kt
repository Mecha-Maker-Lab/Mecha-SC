package com.mmlab.mechasm.ads

import android.app.Activity
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.mmlab.mechasm.BuildConfig
import com.mmlab.mechasm.core.data.CurrentActivity
import com.mmlab.mechasm.core.domain.repo.RewardOutcome
import com.mmlab.mechasm.core.domain.repo.RewardedAds
import com.mmlab.mechasm.crash.CrashGuard
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** إعلان مكافأة يطلبه المستخدم بنفسه من الرئيسية ليزيد رصيده؛ يُعرض فوق نشاطنا فقط. */
@Singleton
class AdMobRewardedAds @Inject constructor(private val ads: AdsManager, private val current: CurrentActivity, private val crashGuard: CrashGuard) :
    RewardedAds {
    override suspend fun show(): RewardOutcome {
        val activity = current.activity
        if (activity == null || crashGuard.safeMode.value) return RewardOutcome.UNAVAILABLE
        ads.gatherConsent(activity)
        val ad = load(activity)
        if (ad == null || activity.isFinishing || activity.isDestroyed) return RewardOutcome.UNAVAILABLE
        return suspendCancellableCoroutine { cont ->
            var earned = false
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    if (cont.isActive) cont.resume(if (earned) RewardOutcome.EARNED else RewardOutcome.SKIPPED)
                }

                override fun onAdFailedToShowFullScreenContent(error: AdError) {
                    if (cont.isActive) cont.resume(RewardOutcome.UNAVAILABLE)
                }
            }
            ad.show(activity) { earned = true }
        }
    }

    private suspend fun load(activity: Activity): RewardedAd? {
        if (!ads.awaitReady(TIMEOUT_MS)) return null
        return withTimeoutOrNull(TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                RewardedAd.load(
                    activity,
                    BuildConfig.ADMOB_REWARDED_ID,
                    ads.request(),
                    object : RewardedAdLoadCallback() {
                        override fun onAdLoaded(ad: RewardedAd) {
                            if (cont.isActive) cont.resume(ad)
                        }

                        override fun onAdFailedToLoad(e: LoadAdError) {
                            if (cont.isActive) cont.resume(null)
                        }
                    },
                )
            }
        }
    }

    private companion object {
        const val TIMEOUT_MS = 15_000L
    }
}
