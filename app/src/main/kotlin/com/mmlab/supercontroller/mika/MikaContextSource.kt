package com.mmlab.supercontroller.mika

import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import com.mmlab.supercontroller.core.domain.automation.AutomationRepository
import com.mmlab.supercontroller.core.domain.devices.DeviceHub
import com.mmlab.supercontroller.core.domain.mika.MikaContext
import com.mmlab.supercontroller.core.domain.mika.Named
import com.mmlab.supercontroller.core.domain.mika.Phrase
import com.mmlab.supercontroller.core.domain.text.TextNormalizer
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import java.util.Optional
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.jvm.optionals.getOrNull
import kotlinx.coroutines.flow.first

/** ما يعرفه ميكا الآن: الأجهزة والتطبيقات والأتمتات وما تعلّمه من المستخدم. يستخدمه ميكا والبحث. */
@Singleton
class MikaContextSource @Inject constructor(
    @ApplicationContext private val context: Context,
    private val devices: Optional<DeviceHub>,
    private val automations: AutomationRepository,
) {
    private val prefs = context.getSharedPreferences("mika_learned", Context.MODE_PRIVATE)

    fun learn(text: String, phrase: Phrase) = prefs.edit { putString(TextNormalizer.normalize(text), phrase.name) }

    suspend fun current(): MikaContext {
        val learned = prefs.all.mapNotNull { (k, v) -> runCatching { k to Phrase.valueOf(v as String) }.getOrNull() }.toMap()
        val apps = context.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { Named(it.activityInfo.packageName, it.loadLabel(context.packageManager).toString()) }
        return MikaContext(
            language = Locale.getDefault().language,
            devices = devices.getOrNull()?.devices?.first()?.map {
                Named(it.id, it.name, listOfNotNull(it.room.takeIf(String::isNotBlank)?.let { r -> "${it.name} $r" }))
            }.orEmpty(),
            apps = apps,
            automations = automations.all().map { Named(it.id, it.name) },
            learned = learned,
        )
    }
}
