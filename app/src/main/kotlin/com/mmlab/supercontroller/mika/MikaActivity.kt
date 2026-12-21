package com.mmlab.supercontroller.mika

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.mmlab.supercontroller.MainActivity
import com.mmlab.supercontroller.core.control.ControlBus
import com.mmlab.supercontroller.core.control.ControlRequest
import com.mmlab.supercontroller.core.data.AppScope
import com.mmlab.supercontroller.core.domain.control.Assignment
import com.mmlab.supercontroller.core.domain.repo.DarkStyle
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import com.mmlab.supercontroller.core.domain.repo.ThemeMode
import com.mmlab.supercontroller.designsystem.theme.OzTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/**
 * لوحة ميكا فوق أي تطبيق: نشاط شفاف بنصف ارتفاع يبقى التطبيق المتحكَّم به ظاهرًا خلفه.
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
        // الرسالة السريعة تأتي من داخل التطبيق فقط، لا من بيانات النية (النشاط مُصدَّر لإيماءة المساعد)
        val quick = inbox.take()
        setContent {
            val s by settings.settings.collectAsState(initial = null)
            val current = s ?: return@setContent
            val dark = when (current.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            OzTheme(dark = dark, navy = current.darkStyle == DarkStyle.NAVY_NIGHT, highContrast = current.highContrast) {
                MikaPanel(
                    onDismiss = ::finish,
                    onStore = { openApp(MainActivity.DESTINATION_STORE) },
                    onNewAutomation = { openApp(MainActivity.DESTINATION_NEW_AUTOMATION) },
                    quickMessage = quick,
                )
            }
        }
    }

    private fun openApp(destination: String) {
        startActivity(Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_DESTINATION, destination).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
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

/** رسالة سريعة تنتظر تأكيد ميكا (داخل العملية فقط). */
@Singleton
class MikaInbox @Inject constructor() {
    @Volatile private var pending: Assignment.QuickMessage? = null

    fun put(message: Assignment.QuickMessage) {
        pending = message
    }

    fun take(): Assignment.QuickMessage? = pending.also { pending = null }
}

/** يستقبل طلبات ميكا من الأزرار: «ابدأ ميكا» و«رسالة سريعة» (تحتاج تأكيدًا). */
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
            if (r is ControlRequest.ConfirmQuickMessage) inbox.put(r.message)
            MikaActivity.open(context)
        }.launchIn(scope)
    }
}
