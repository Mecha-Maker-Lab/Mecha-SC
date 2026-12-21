package com.mmlab.supercontroller.core.devices.ir

import android.content.Context
import com.mmlab.supercontroller.core.domain.devices.DeviceKind
import com.mmlab.supercontroller.core.domain.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

/** زر في ريموت: إما كود بروتوكول معروف أو نمط خام. */
sealed interface IrCode {
    data class Parsed(val protocol: String, val address: Long, val command: Long) : IrCode
    class Raw(val frequency: Int, val pattern: IntArray) : IrCode

    fun transmission(): IrTransmission? = when (this) {
        is Parsed -> IrEncoder.encode(protocol, address, command)
        is Raw -> IrEncoder.raw(frequency, pattern)
    }
}

data class IrButton(val name: String, val code: IrCode)

/** ريموت من القاعدة. المعرّف ثابت: الفئة/الشركة/الطراز. */
data class IrRemote(val category: String, val brand: String, val model: String, val buttons: List<IrButton>) {
    val id: String get() = "$category/$brand/$model"
    val title: String get() = if (brand.isBlank() || model.startsWith(brand, true)) model.replace('_', ' ') else "$brand ${model.replace('_', ' ')}"

    val kind: DeviceKind get() = when (category) {
        "TVs", "Projectors", "Monitors" -> DeviceKind.TV
        "ACs" -> DeviceKind.AC
        "Fans", "Air_Purifiers" -> DeviceKind.FAN
        "SoundBars", "Speakers", "Audio_and_Video_Receivers" -> DeviceKind.SPEAKER
        "LED_Lighting" -> DeviceKind.LIGHT
        else -> DeviceKind.OTHER
    }
}

/**
 * قاعدة الأكواد المضمّنة (assets/ir/codes.json، من Flipper-IRDB بترخيص CC0 1.0؛ انظر tools/ir).
 * تُقرأ عند أول حاجة فقط وتبقى في الذاكرة.
 */
@Singleton
class IrDatabase @Inject constructor(@ApplicationContext private val context: Context, @IoDispatcher private val io: CoroutineDispatcher) {
    private val lock = Mutex()
    private var cache: List<IrRemote>? = null

    suspend fun all(): List<IrRemote> = lock.withLock {
        cache ?: withContext(io) { context.assets.open(ASSET).bufferedReader().use { parse(it.readText()) } }.also { cache = it }
    }

    suspend fun find(id: String): IrRemote? = all().firstOrNull { it.id == id }

    /** بحث بكلمات الشركة أو الطراز أو الفئة (كل الكلمات يجب أن تظهر). */
    suspend fun search(query: String, limit: Int = MAX_RESULTS): List<IrRemote> {
        val words = query.lowercase().split(' ', '_', '-').filter { it.isNotBlank() }
        return all().filter { r -> "${r.category} ${r.brand} ${r.model}".lowercase().replace('_', ' ').let { t -> words.all { it in t } } }
            .sortedWith(compareBy({ it.brand.lowercase() }, { it.model.lowercase() }))
            .take(limit)
    }

    companion object {
        const val ASSET = "ir/codes.json"
        private const val MAX_RESULTS = 50
        private const val COMMAND = 3

        /** تحليل الملف (خالص، يُختبر وحده). */
        fun parse(text: String): List<IrRemote> = Json.parseToJsonElement(text).jsonObject["remotes"]!!.jsonArray.map { e ->
            val o = e.jsonObject
            IrRemote(o.s("c"), o.s("b"), o.s("m"), o["k"]!!.jsonArray.mapNotNull { button(it.jsonArray) })
        }

        private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.content.orEmpty()

        private fun button(a: JsonArray): IrButton? {
            val name = a[0].jsonPrimitive.content
            val second = a[1].jsonPrimitive
            return if (second.isString) {
                IrButton(name, IrCode.Parsed(second.content, a[2].jsonPrimitive.long, a[COMMAND].jsonPrimitive.long))
            } else {
                IrButton(name, IrCode.Raw(second.int, a[2].jsonArray.map { it.jsonPrimitive.int }.toIntArray()))
            }
        }
    }
}
