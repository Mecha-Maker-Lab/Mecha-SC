package com.mmlab.oztok.ads

import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.gms.ads.rewarded.ServerSideVerificationOptions
import com.mmlab.oztok.core.data.CurrentActivity
import com.mmlab.oztok.core.domain.repo.AuthRepository
import com.mmlab.oztok.core.domain.repo.RewardedAds
import com.mmlab.oztok.core.domain.repo.RewardedState
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * الإعلان بمكافأة مع التحقق من جهة الخادم (SSV): نرسل معرّف المستخدم مع الإعلان، وتستدعي AdMob
 * دالة admobSsv في Cloud Functions التي تتحقق من التوقيع وتضيف الرصيد. التطبيق لا يضيف رصيدًا بنفسه أبدًا؛
 * الشاشة تنتظر وصول الرصيد الجديد من Firestore.
 * هذا الإعلان يطلبه المستخدم بنقرة، لذلك يُسمح به حتى في الجلسة الأولى (بخلاف الشريط والبيني).
 */
@Singleton
class AdMobRewardedAds @Inject constructor(
    private val ads: AdsManager,
    private val current: CurrentActivity,
    private val auth: AuthRepository,
) : RewardedAds {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(RewardedState.LOADING)
    override val state: StateFlow<RewardedState> = _state.asStateFlow()
    private var ad: RewardedAd? = null

    override fun load() {
        if (_state.value == RewardedState.SHOWING) return
        _state.value = RewardedState.LOADING
        scope.launch {
            val activity = current.activity
            val uid = auth.userId.value
            if (activity == null || uid == null) {
                _state.value = RewardedState.UNAVAILABLE
                return@launch
            }
            ads.gatherConsent(activity)
            if (!ads.awaitReady(READY_TIMEOUT_MS)) {
                _state.value = RewardedState.UNAVAILABLE
                return@launch
            }
            RewardedAd.load(
                activity,
                ads.rewardedUnitId,
                ads.request(),
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(loaded: RewardedAd) {
                        loaded.setServerSideVerificationOptions(ServerSideVerificationOptions.Builder().setUserId(uid).build())
                        ad = loaded
                        _state.value = RewardedState.READY
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        ad = null
                        _state.value = RewardedState.UNAVAILABLE
                    }
                },
            )
        }
    }

    override fun show() {
        val loaded = ad ?: return load()
        val activity = current.activity ?: return
        ad = null
        _state.value = RewardedState.SHOWING
        var earned = false
        loaded.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                _state.value = if (earned) RewardedState.REWARDED else RewardedState.UNAVAILABLE
                if (!earned) load()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                _state.value = RewardedState.UNAVAILABLE
            }
        }
        loaded.show(activity) { earned = true }
    }

    private companion object {
        const val READY_TIMEOUT_MS = 15_000L
    }
}
