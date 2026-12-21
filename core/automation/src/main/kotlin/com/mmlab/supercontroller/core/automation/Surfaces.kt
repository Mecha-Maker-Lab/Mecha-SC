package com.mmlab.supercontroller.core.automation

import android.app.Activity
import android.app.AlertDialog
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.RemoteViews
import androidx.core.content.edit
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.mmlab.supercontroller.core.domain.automation.AutomationRepository
import com.mmlab.supercontroller.core.domain.automation.AutomationSurfaces
import com.mmlab.supercontroller.core.domain.automation.Clock
import com.mmlab.supercontroller.core.domain.automation.PauseState
import com.mmlab.supercontroller.core.domain.automation.RunHistoryRepository
import com.mmlab.supercontroller.core.domain.automation.RunOutcome
import com.mmlab.supercontroller.core.domain.di.DefaultDispatcher
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** تنفيذ أسطح النظام: الويدجت ومربع الإعدادات السريعة والاختصار المثبّت. */
@Singleton
class AndroidAutomationSurfaces @Inject constructor(@ApplicationContext private val context: Context) : AutomationSurfaces {
    override fun refresh() {
        AutomationWidget.updateAll(context)
        runCatching { TileService.requestListeningState(context, ComponentName(context, PauseTileService::class.java)) }
    }

    override fun canPin(): Boolean = ShortcutManagerCompat.isRequestPinShortcutSupported(context)

    override fun pin(id: String, name: String): Boolean {
        if (!canPin()) return false
        val info = ShortcutInfoCompat.Builder(context, "run_$id")
            .setShortLabel(name.take(SHORT_LABEL))
            .setLongLabel(name)
            .setIcon(IconCompat.createWithResource(context, R.drawable.au_ic_bolt))
            .setIntent(RunAutomationActivity.intent(context, id))
            .build()
        return ShortcutManagerCompat.requestPinShortcut(context, info, null)
    }

    private companion object {
        const val SHORT_LABEL = 25
    }
}

/** ما يحتاجه الويدجت والمربع والاختصار من Hilt (لا يمكن حقن AppWidgetProvider بالمُنشئ). */
@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface SurfaceDeps {
    fun hub(): AutomationHub
    fun repo(): AutomationRepository
    fun history(): RunHistoryRepository
    fun clock(): Clock

    @DefaultDispatcher fun dispatcher(): CoroutineDispatcher
}

internal fun Context.surfaceDeps(): SurfaceDeps = EntryPointAccessors.fromApplication(applicationContext, SurfaceDeps::class.java)

/** نطاق مستقل لعمل قصير يتجاوز عمر النشاط أو المستقبِل. */
internal fun SurfaceDeps.launch(block: suspend () -> Unit) {
    CoroutineScope(SupervisorJob() + dispatcher()).launch { block() }
}

/** نشاط شفاف للاختصار المثبّت: يشغّل الأتمتة ثم يُغلق فورًا. */
class RunAutomationActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getStringExtra(EXTRA_ID)
        if (intent.action == ACTION && id != null) {
            val deps = surfaceDeps()
            deps.launch { deps.hub().runNow(id) }
        }
        finish()
    }

    companion object {
        const val ACTION = "com.mmlab.supercontroller.automation.RUN"
        const val EXTRA_ID = "id"

        fun intent(context: Context, id: String): Intent = Intent(ACTION).setClass(context, RunAutomationActivity::class.java).putExtra(EXTRA_ID, id)
    }
}

/** مربع الإعدادات السريعة: لمسة تُوقف كل الأتمتات مؤقتًا أو تستأنفها. */
class PauseTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        val deps = surfaceDeps()
        deps.launch {
            val paused = deps.history().pause().isPaused(deps.clock().nowUtcMs())
            show(paused)
        }
    }

    override fun onClick() {
        super.onClick()
        val deps = surfaceDeps()
        deps.launch {
            val paused = deps.history().pause().isPaused(deps.clock().nowUtcMs())
            deps.history().setPause(if (paused) PauseState.None else PauseState.Indefinite)
            show(!paused)
            AutomationWidget.updateAll(applicationContext)
        }
    }

    private fun show(paused: Boolean) {
        val tile = qsTile ?: return
        tile.state = if (paused) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
        tile.label = getString(R.string.au_tile_label)
        tile.subtitle = getString(if (paused) R.string.au_tile_paused else R.string.au_tile_on)
        tile.updateTile()
    }
}

/** ويدجت «شغّل أتمتة»: كل نسخة مرتبطة بأتمتة يختارها المستخدم عند الإضافة. */
class AutomationWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val deps = context.surfaceDeps()
        val pending = goAsync()
        deps.launch {
            try {
                ids.forEach { render(context, manager, it, status = null) }
            } finally {
                pending.finish()
            }
        }
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        ids.forEach { WidgetStore.remove(context, it) }
    }

    companion object {
        /** إعادة رسم كل نسخ الويدجت (بعد تعديل أو حذف أو إيقاف مؤقت). */
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, AutomationWidget::class.java))
            if (ids.isEmpty()) return
            val deps = context.surfaceDeps()
            deps.launch { ids.forEach { render(context, manager, it, status = null) } }
        }

        /** يرسم نسخة واحدة. [status] نص مؤقت بعد التشغيل (وإلا الحالة الافتراضية). */
        internal suspend fun render(context: Context, manager: AppWidgetManager, widgetId: Int, status: String?) {
            val deps = context.surfaceDeps()
            val automation = WidgetStore.get(context, widgetId)?.let { deps.repo().get(it) }
            val views = RemoteViews(context.packageName, R.layout.au_widget)
            if (automation == null) {
                views.setTextViewText(R.id.au_widget_name, context.getString(R.string.au_tile_label))
                views.setTextViewText(R.id.au_widget_status, context.getString(R.string.au_widget_missing))
                val open = context.packageManager.getLaunchIntentForPackage(context.packageName)
                open?.let { views.setOnClickPendingIntent(R.id.au_widget_root, activityIntent(context, widgetId, it)) }
            } else {
                val paused = deps.history().pause().isPaused(deps.clock().nowUtcMs())
                val line = status ?: context.getString(if (paused) R.string.au_tile_paused else R.string.au_widget_tap)
                views.setTextViewText(R.id.au_widget_name, automation.name)
                views.setTextViewText(R.id.au_widget_status, line)
                views.setContentDescription(R.id.au_widget_run, context.getString(R.string.au_widget_run, automation.name))
                val run = PendingIntent.getBroadcast(
                    context,
                    widgetId,
                    Intent(WidgetRunReceiver.ACTION).setClass(context, WidgetRunReceiver::class.java)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                views.setOnClickPendingIntent(R.id.au_widget_root, run)
                views.setOnClickPendingIntent(R.id.au_widget_run, run)
            }
            manager.updateAppWidget(widgetId, views)
        }

        private fun activityIntent(context: Context, requestCode: Int, intent: Intent): PendingIntent =
            PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}

/** لمسة زر الويدجت: تشغيل الأتمتة ثم عرض النتيجة على الويدجت نفسه. */
@AndroidEntryPoint
class WidgetRunReceiver : BroadcastReceiver() {
    @Inject lateinit var hub: AutomationHub

    @Inject @DefaultDispatcher
    lateinit var dispatcher: CoroutineDispatcher

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val id = WidgetStore.get(context, widgetId) ?: return
        val manager = AppWidgetManager.getInstance(context)
        async(dispatcher) {
            AutomationWidget.render(context, manager, widgetId, context.getString(R.string.au_widget_running))
            val outcome = hub.runNow(id)?.record?.outcome
            val text = context.getString(
                when (outcome) {
                    RunOutcome.SUCCESS -> R.string.au_done
                    RunOutcome.SKIPPED -> R.string.au_widget_skipped
                    else -> R.string.au_widget_failed
                },
            )
            AutomationWidget.render(context, manager, widgetId, text)
        }
    }

    companion object {
        const val ACTION = "com.mmlab.supercontroller.automation.WIDGET_RUN"
    }
}

/** اختيار الأتمتة عند إضافة الويدجت (أو إعادة ضبطه). */
class WidgetConfigureActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        // الإلغاء هو الافتراضي حتى يختار المستخدم
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return finish()
        val deps = surfaceDeps()
        deps.launch {
            val list = deps.repo().all()
            runOnUiThread { if (!isFinishing) choose(widgetId, list.map { it.id to it.name }) }
        }
    }

    private fun choose(widgetId: Int, items: List<Pair<String, String>>) {
        val builder = AlertDialog.Builder(this, R.style.AuPickerDialog)
            .setTitle(R.string.au_widget_pick)
            .setOnCancelListener { finish() }
        if (items.isEmpty()) {
            builder.setMessage(R.string.au_widget_none).setPositiveButton(android.R.string.ok) { _, _ -> finish() }
        } else {
            builder.setItems(items.map { it.second }.toTypedArray()) { _, which ->
                WidgetStore.put(this, widgetId, items[which].first)
                AutomationWidget.updateAll(applicationContext)
                setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
                finish()
            }
        }
        builder.show()
    }
}

/** ربط كل نسخة ويدجت بمعرّف أتمتة (ليس بيانات حساسة؛ مستبعد من النسخ الاحتياطي لأن معرّفات الويدجت محلية). */
internal object WidgetStore {
    private const val FILE = "automation_widgets"

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun get(context: Context, widgetId: Int): String? = prefs(context).getString(widgetId.toString(), null)

    fun put(context: Context, widgetId: Int, automationId: String) = prefs(context).edit { putString(widgetId.toString(), automationId) }

    fun remove(context: Context, widgetId: Int) = prefs(context).edit { remove(widgetId.toString()) }
}
