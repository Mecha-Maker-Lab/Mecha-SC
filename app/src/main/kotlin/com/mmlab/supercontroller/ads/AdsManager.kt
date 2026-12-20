package com.mmlab.supercontroller.ads

import android.app.Activity
import android.content.Context
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.mmlab.supercontroller.BuildConfig
import com.mmlab.supercontroller.core.domain.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/**
 * الإعلانات على شاشات تطبيقنا فقط، ولا تُرسم فوق TikTok أبدًا.
 * الموافقة عبر UMP أولًا، ثم تهيئة الحزمة في خيط خلفي. لا طلب إعلان قبل ذلك.
 */
@Singleton
class AdsManager @Inject constructor(@ApplicationContext private val context: Context, @IoDispatcher private val io: CoroutineDispatcher) {
    private val scope = CoroutineScope(SupervisorJob() + io)
    private val started = AtomicBoolean(false)
    private val consentAsked = AtomicBoolean(false)
    private val _ready = MutableStateFlow(false)
    private val _privacyOptionsRequired = MutableStateFlow(false)

    /** true بعد الموافقة وتهيئة الحزمة. */
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    /** هل يلزم عرض "خيارات خصوصية الإعلانات" في الإعدادات (المنطقة الأوروبية مثلًا). */
    val privacyOptionsRequired: StateFlow<Boolean> = _privacyOptionsRequired.asStateFlow()

    /** نموذج الموافقة يحتاج Activity. يُستدعى مرة واحدة في كل عملية. */
    fun gatherConsent(activity: Activity) {
        if (!consentAsked.compareAndSet(false, true)) return
        val consent = UserMessagingPlatform.getConsentInformation(activity)
        consent.requestConsentInfoUpdate(
            activity,
            ConsentRequestParameters.Builder().build(),
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) {
                    updatePrivacy(consent)
                    if (consent.canRequestAds()) startSdk()
                }
            },
            { if (consent.canRequestAds()) startSdk() },
        )
        // موافقة سابقة محفوظة: نبدأ فورًا دون انتظار التحديث
        if (consent.canRequestAds()) startSdk()
    }

    fun showPrivacyOptions(activity: Activity) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { }
    }

    /** ننتظر جاهزية الحزمة مدة محدودة. */
    suspend fun awaitReady(timeoutMs: Long): Boolean = withTimeoutOrNull(timeoutMs) {
        ready.first { it }
    } ?: false

    private fun updatePrivacy(consent: ConsentInformation) {
        _privacyOptionsRequired.value =
            consent.privacyOptionsRequirementStatus == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
    }

    private fun startSdk() {
        if (!started.compareAndSet(false, true)) return
        MobileAds.setRequestConfiguration(
            RequestConfiguration.Builder()
                .setMaxAdContentRating(RequestConfiguration.MAX_AD_CONTENT_RATING_T)
                .build(),
        )
        scope.launch { MobileAds.initialize(context) { _ready.value = true } }
    }

    val bannerUnitId: String get() = BuildConfig.ADMOB_BANNER_ID

    fun request(): AdRequest = AdRequest.Builder().build()

    /** تحميل إعلان بيني خلال مهلة محدودة. null إن لم تجهز الحزمة أو فشل التحميل أو انتهت المهلة. */
    suspend fun loadInterstitial(activity: Activity, timeoutMs: Long): InterstitialAd? {
        if (!awaitReady(timeoutMs)) return null
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<InterstitialAd?> { cont ->
                InterstitialAd.load(
                    activity,
                    BuildConfig.ADMOB_INTERSTITIAL_ID,
                    request(),
                    object : InterstitialAdLoadCallback() {
                        override fun onAdLoaded(ad: InterstitialAd) = cont.resume(ad)
                        override fun onAdFailedToLoad(error: LoadAdError) = cont.resume(null)
                    },
                )
            }
        }
    }

    /** إعلان بيني عند فتح التطبيق: يُعرض مرة واحدة إن جهز خلال المهلة، وإلا نتخطاه بصمت. */
    suspend fun showInterstitial(activity: Activity, timeoutMs: Long) {
        val ad = loadInterstitial(activity, timeoutMs) ?: return
        if (activity.isFinishing || activity.isDestroyed) return
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdFailedToShowFullScreenContent(error: AdError) = Unit
        }
        ad.show(activity)
    }
}
