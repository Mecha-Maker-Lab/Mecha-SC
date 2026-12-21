package com.mmlab.supercontroller.mika

import android.content.Context
import com.mmlab.supercontroller.core.control.wake.MicSource
import com.mmlab.supercontroller.core.control.wake.WakeWordService
import com.mmlab.supercontroller.core.control.wake.WakeWordStore
import com.mmlab.supercontroller.core.data.AppScope
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import com.mmlab.supercontroller.core.domain.repo.WakeWordMode
import com.mmlab.supercontroller.core.domain.wake.WakeWordMatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/**
 * يشغّل خدمة كلمة التنبيه حين يختار المستخدم وضعًا ويكتمل تسجيل صوته ويُمنح الميكروفون، ويوقفها غير ذلك.
 * Android لا يسمح ببدء خدمة ميكروفون من الخلفية، لذلك نعيد المحاولة كلما ظهر التطبيق ([sync]).
 */
@Singleton
class WakeWordController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val store: WakeWordStore,
    @AppScope private val scope: CoroutineScope,
) {
    @Volatile private var wanted = false

    fun start() {
        combine(settings.settings, store.samples) { s, n -> s.wakeWord != WakeWordMode.OFF && n >= WakeWordMatcher.MIN_TEMPLATES }
            .distinctUntilChanged()
            .onEach {
                wanted = it
                sync()
            }.launchIn(scope)
    }

    fun sync() {
        if (wanted && MicSource.granted(context)) WakeWordService.start(context) else WakeWordService.stop(context)
    }
}
