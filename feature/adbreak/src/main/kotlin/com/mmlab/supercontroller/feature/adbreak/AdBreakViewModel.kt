package com.mmlab.supercontroller.feature.adbreak

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mmlab.supercontroller.core.domain.repo.AdBreakRepository
import com.mmlab.supercontroller.core.domain.repo.InterstitialAds
import com.mmlab.supercontroller.core.domain.repo.InterstitialState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * حالة الشاشة: الإعلان ومرحلته، و[finished] = اكتملت الاستراحة فنعود إلى TikTok.
 */
data class AdBreakUiState(val phase: InterstitialState = InterstitialState.LOADING, val finished: Boolean = false)

sealed interface AdBreakEvent {
    /** نقرة المستخدم: الإعلان يبدأ بعدها فقط، داخل تطبيقنا. */
    data object Watch : AdBreakEvent
    data object Retry : AdBreakEvent

    /** تعذّر الإعلان (لا إنترنت مثلًا): لا نحبس المستخدم، فتكتمل الاستراحة دون إعلان. */
    data object ContinueWithoutAd : AdBreakEvent
}

@HiltViewModel
class AdBreakViewModel @Inject constructor(private val ads: InterstitialAds, private val adBreaks: AdBreakRepository) : ViewModel() {
    private val finished = MutableStateFlow(false)

    val uiState: StateFlow<AdBreakUiState> = combine(ads.state, finished) { phase, done -> AdBreakUiState(phase, done) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), AdBreakUiState())

    init {
        ads.load()
        // أُغلق الإعلان بعد مشاهدته ⇒ تكتمل الاستراحة ويبدأ عدّ الفترة التالية
        viewModelScope.launch {
            ads.state.first { it == InterstitialState.DONE }
            finish()
        }
    }

    fun onEvent(event: AdBreakEvent) {
        when (event) {
            AdBreakEvent.Watch -> if (ads.state.value == InterstitialState.READY) ads.show()
            AdBreakEvent.Retry -> ads.load()
            AdBreakEvent.ContinueWithoutAd -> if (ads.state.value == InterstitialState.UNAVAILABLE) viewModelScope.launch { finish() }
        }
    }

    private suspend fun finish() {
        if (finished.value) return
        adBreaks.complete()
        finished.value = true
    }

    private companion object {
        const val STOP_TIMEOUT = 5_000L
    }
}
