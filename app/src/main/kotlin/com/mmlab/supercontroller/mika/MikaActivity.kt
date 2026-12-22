package com.mmlab.supercontroller.mika

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.mmlab.supercontroller.MainActivity
import com.mmlab.supercontroller.core.control.ControlBus
import com.mmlab.supercontroller.core.control.ControlRequest
import com.mmlab.supercontroller.core.data.AppScope
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import com.mmlab.supercontroller.designsystem.theme.LocalMechaFeedback
import com.mmlab.supercontroller.designsystem.theme.OzTheme
import com.mmlab.supercontroller.links.rememberAppFeedback
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/**
 * لوحة ميكا فوق أي تطبيق: نشاط شفاف يبقى التطبيق المتحكَّم به ظاهرًا خلفه.
 * يُفتح من زر (ضغط مطوّل)، أو الفقاعة العائمة، أو إيماءة المساعد في النظام (إن اختاره المستخدم مساعدًا افتراضيًا).
 */
@AndroidEntryPoint
class MikaActivity : AppCompatActivity() {
    @Inject lateinit var settings: SettingsRepository

    @Inject lateinit var inbox: MikaInbox

    @Inject lateinit var bus: ControlBus

    // ما دامت اللوحة ظاهرة تترك خدمة كلمة التنبيه الميكروفون للتعرّف على الكلام
    override fun onStart() {
        super.onStart()
        bus.setMikaVisible(true)
    }

    override fun onStop() {
        bus.setMikaVisible(false)
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // ما يطلبه التطبيق نفسه يأتي من داخله فقط، لا من بيانات النية (النشاط مُصدَّر لإيماءة المساعد)
        val entry = inbox.take() ?: MikaEntry(autoListen = savedInstanceState == null && intent?.action == Intent.ACTION_ASSIST)
        setContent {
            val s by settings.settings.collectAsState(initial = null)
            val current = s ?: return@setContent
            OzTheme(dark = true, navy = true, highContrast = current.highContrast) {
                CompositionLocalProvider(LocalMechaFeedback provides rememberAppFeedback(current.haptics, current.uiSounds)) {
                    MikaPanel(
                        onDismiss = ::finish,
                        onStore = { openApp(MainActivity.DESTINATION_STORE) },
                        onNewAutomation = { openApp(MainActivity.DESTINATION_NEW_AUTOMATION) },
                        entry = entry,
                    )
                }
            }
        }
    }

    private fun openApp(destination: String) {
        startActivity(MainActivity.intent(this, destination))
        finish()
    }

    companion object {
        fun open(context: Context) {
            val i = Intent(context, MikaActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            // قد يمنع النظام الفتح من الخلفية دون خدمة إمكانية الوصول أو إذن الظهور فوق التطبيقات
            runCatching { context.startActivity(i) }
        }
    }
}

/** ما ينتظر لوحة ميكا حين تُفتح (داخل العملية فقط): رسالة سريعة، أو استماع فوري. */
@Singleton
class MikaInbox @Inject constructor() {
    @Volatile private var pending: MikaEntry? = null

    fun put(entry: MikaEntry) {
        pending = entry
    }

    fun take(): MikaEntry? = pending.also { pending = null }
}

/** يستقبل طلبات ميكا: من الأزرار وكلمة التنبيه («ابدأ ميكا» و«رسالة سريعة») ومن الفقاعة. */
@Singleton
class MikaLauncher @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: Context,
    private val bus: ControlBus,
    private val inbox: MikaInbox,
    private val bubble: MikaBubble,
    private val wake: WakeWordController,
    @AppScope private val scope: CoroutineScope,
) {
    fun start() {
        bubble.start()
        wake.start()
        bus.requests.filter { it is ControlRequest.StartMika || it is ControlRequest.ConfirmQuickMessage }.onEach { r ->
            inbox.put(if (r is ControlRequest.ConfirmQuickMessage) MikaEntry(quickMessage = r.message) else MikaEntry(autoListen = true))
            MikaActivity.open(context)
        }.launchIn(scope)
    }
}
