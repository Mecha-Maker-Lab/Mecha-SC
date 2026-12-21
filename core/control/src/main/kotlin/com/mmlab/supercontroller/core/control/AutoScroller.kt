package com.mmlab.supercontroller.core.control

import android.content.Context
import android.os.PowerManager
import com.mmlab.supercontroller.core.domain.control.Command
import com.mmlab.supercontroller.core.domain.control.ControlMethod
import com.mmlab.supercontroller.core.domain.control.SupportedApps
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * التمرير التلقائي: «التالي» كل N ثانية ما دام تطبيق مدعوم ظاهرًا والشاشة مضاءة.
 * يحتاج خدمة Accessibility للإيماءة، ويُحتسب كل أمر نحو الاستراحة الإعلانية مثل أي طريقة.
 */
@Singleton
class AutoScroller @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dispatcher: ControlDispatcher,
    private val bus: ControlBus,
    private val settings: SettingsRepository,
    @ControlScope private val scope: CoroutineScope,
) {
    private val runningFlow = MutableStateFlow(false)
    val running: StateFlow<Boolean> = runningFlow.asStateFlow()
    private var job: Job? = null

    fun start() {
        if (job?.isActive == true) return
        runningFlow.value = true
        job = scope.launch {
            while (isActive) {
                val seconds = settings.current().autoScrollSeconds
                delay(seconds * MS)
                if (canScroll()) dispatcher.onCommand(Command.NEXT, ControlMethod.AUTO_SCROLL)
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        runningFlow.value = false
    }

    fun toggle() = if (runningFlow.value) stop() else start()

    private fun canScroll(): Boolean = bus.accessibilityConnected.value &&
        SupportedApps.isSupported(bus.foregroundPackage.value) &&
        context.getSystemService(PowerManager::class.java)?.isInteractive == true

    private companion object {
        const val MS = 1000L
    }
}
