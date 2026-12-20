package com.mmlab.supercontroller.ads

import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.mmlab.supercontroller.core.data.CurrentActivity
import com.mmlab.supercontroller.core.domain.repo.InterstitialAds
import com.mmlab.supercontroller.core.domain.repo.InterstitialState
import com.mmlab.supercontroller.crash.CrashGuard
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * الإعلان الإجباري لشاشة الاستراحة: يُحمَّل عند فتح الشاشة، ويُعرض فوق نشاطنا نحن بعد نقرة المستخدم،
 * فلا يظهر أي إعلان فوق TikTok مباشرة. في الوضع الآمن أو دون إنترنت يصير "غير متاح" فتكمل الاستراحة دون إعلان.
 */
@Singleton
class AdMobInterstitialAds @Inject constructor(private val ads: AdsManager, private val current: CurrentActivity, private val crashGuard: CrashGuard) :
    InterstitialAds {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(InterstitialState.LOADING)
    override val state: StateFlow<InterstitialState> = _state.asStateFlow()
    private var ad: InterstitialAd? = null
    private var loading: Job? = null

    override fun load() {
        if (_state.value == InterstitialState.SHOWING) return
        // نبدأ دائمًا من "جارٍ التحميل" فلا تبقى حالة "تم" من استراحة سابقة
        _state.value = InterstitialState.LOADING
        ad = null
        loading?.cancel()
        loading = scope.launch {
            val activity = current.activity
            if (activity == null || crashGuard.safeMode.value) {
                _state.value = InterstitialState.UNAVAILABLE
                return@launch
            }
            ads.gatherConsent(activity)
            val loaded = ads.loadInterstitial(activity, LOAD_TIMEOUT_MS)
            ad = loaded
            _state.value = if (loaded != null) InterstitialState.READY else InterstitialState.UNAVAILABLE
        }
    }

    override fun show() {
        val loaded = ad ?: return load()
        val activity = current.activity
        if (activity == null || activity.isFinishing || activity.isDestroyed) return
        ad = null
        _state.value = InterstitialState.SHOWING
        loaded.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                _state.value = InterstitialState.DONE
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                _state.value = InterstitialState.UNAVAILABLE
            }
        }
        loaded.show(activity)
    }

    private companion object {
        const val LOAD_TIMEOUT_MS = 15_000L
    }
}
