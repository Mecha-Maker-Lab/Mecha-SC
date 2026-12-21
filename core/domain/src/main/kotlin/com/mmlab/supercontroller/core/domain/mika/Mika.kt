// محلل أوامر صوتية يرجع مبكرًا عند أول تطابق
@file:Suppress("MagicNumber", "ReturnCount")

package com.mmlab.supercontroller.core.domain.mika

import com.mmlab.supercontroller.core.domain.control.Command
import com.mmlab.supercontroller.core.domain.control.GlobalAction
import com.mmlab.supercontroller.core.domain.text.Fuzzy
import com.mmlab.supercontroller.core.domain.text.TextNormalizer

/** عنصر باسم يعرفه ميكا: جهاز، تطبيق، أتمتة، أو سؤال شائع. */
data class Named(val id: String, val name: String, val aliases: List<String> = emptyList()) {
    val allNames: List<String> get() = listOf(name) + aliases
}

/** ما يعرفه ميكا لحظة الفهم (كله على الجهاز، بلا إنترنت). */
data class MikaContext(
    val language: String,
    val devices: List<Named> = emptyList(),
    val apps: List<Named> = emptyList(),
    val automations: List<Named> = emptyList(),
    val faq: List<Named> = emptyList(),
    /** ما تعلّمه من اختيارات المستخدم: نص موحَّد ← عبارة. */
    val learned: Map<String, Phrase> = emptyMap(),
)

/** ما فهمه ميكا. */
sealed interface MikaIntent {
    data class Control(val command: Command) : MikaIntent
    data class System(val action: GlobalAction) : MikaIntent
    data class Simple(val phrase: Phrase) : MikaIntent
    data class OpenApp(val packageName: String) : MikaIntent
    data class DevicePower(val deviceId: String, val on: Boolean) : MikaIntent
    data class DeviceStatus(val deviceId: String) : MikaIntent
    data class RunAutomation(val automationId: String) : MikaIntent

    /** رسالة سريعة من زر: تُرسل فقط بعد «أكيد؟». */
    data class QuickMessage(val targetPackage: String, val text: String) : MikaIntent
    data class Faq(val id: String) : MikaIntent

    /** جملة قاعدة («لما أركب السيارة شغّل التحكم»): تُحلَّل إلى مسودة وتُعرض للتأكيد. */
    data class CreateAutomation(val sentence: String) : MikaIntent

    /** معلومة ناقصة: يسأل عنها فقط («أي مكيف؟ الصالة ولا الغرفة؟»). */
    data class AskWhich(val kind: Kind, val candidates: List<Named>, val on: Boolean? = null) : MikaIntent

    /** الشراء لا يتم بالصوت أبدًا. */
    data object PurchaseNotByVoice : MikaIntent

    /** لم يفهم: أقرب 3 عبارات كأزرار، ويتعلّم من الاختيار محليًا. */
    data class Unknown(val suggestions: List<Phrase>) : MikaIntent

    enum class Kind { DEVICE, APP }
}

/**
 * فهم الأوامر على الجهاز: قواعد + مرادفات + مطابقة تقريبية. لا شبكة ولا نموذج سحابي.
 */
object MikaParser {
    private const val PHRASE_THRESHOLD = 0.8
    private const val NAME_THRESHOLD = 0.75

    fun parse(input: String, ctx: MikaContext): MikaIntent {
        val text = TextNormalizer.normalize(input)
        val lang = ctx.language
        if (text.isEmpty()) return MikaIntent.Unknown(emptyList())
        ctx.learned[text]?.let { return fromPhrase(it) }
        if (containsAny(text, Lexicon.forLang(Lexicon.purchaseWords, lang))) return MikaIntent.PurchaseNotByVoice
        // جملة قاعدة تبدأ بكلمة شرط/وقت وفيها فعل: إنشاء أتمتة
        if (startsWithAny(text, Lexicon.forLang(Lexicon.ruleWords, lang)) && text.split(' ').size >= 3) {
            return MikaIntent.CreateAutomation(input.trim())
        }
        exactPhrase(text, lang)?.let { return fromPhrase(it) }
        deviceIntent(text, ctx)?.let { return it }
        appIntent(text, ctx)?.let { return it }
        automationIntent(text, ctx)?.let { return it }
        faqIntent(text, ctx)?.let { return it }
        fuzzyPhrase(text, lang)?.let { return fromPhrase(it) }
        return MikaIntent.Unknown(closest(text, lang, 3))
    }

    /** يحوّل العبارة إلى نية تنفيذ. */
    fun fromPhrase(p: Phrase): MikaIntent = when (p) {
        Phrase.NEXT -> MikaIntent.Control(Command.NEXT)
        Phrase.PREVIOUS -> MikaIntent.Control(Command.PREVIOUS)
        Phrase.PLAY_PAUSE -> MikaIntent.Control(Command.PLAY_PAUSE)
        Phrase.LIKE -> MikaIntent.Control(Command.LIKE)
        Phrase.SAVE -> MikaIntent.Control(Command.SAVE)
        Phrase.COMMENTS -> MikaIntent.Control(Command.COMMENTS)
        Phrase.SHARE -> MikaIntent.Control(Command.SHARE)
        Phrase.SEEK_FORWARD -> MikaIntent.Control(Command.SEEK_FORWARD)
        Phrase.SEEK_BACK -> MikaIntent.Control(Command.SEEK_BACK)
        Phrase.BACK -> MikaIntent.System(GlobalAction.BACK)
        Phrase.HOME -> MikaIntent.System(GlobalAction.HOME)
        else -> MikaIntent.Simple(p)
    }

    private fun phrasesFor(lang: String): Map<Phrase, List<String>> = Lexicon.phrases[lang] ?: Lexicon.phrases.getValue("en")

    private fun exactPhrase(text: String, lang: String): Phrase? =
        phrasesFor(lang).entries.firstOrNull { (_, list) -> list.any { TextNormalizer.normalize(it) == text } }?.key

    private fun fuzzyPhrase(text: String, lang: String): Phrase? {
        val best = phrasesFor(lang).flatMap { (p, list) -> list.map { p to Fuzzy.similarity(TextNormalizer.normalize(it), text) } }
            .maxByOrNull { it.second } ?: return null
        return best.first.takeIf { best.second >= PHRASE_THRESHOLD }
    }

    /** أقرب العبارات (بلا تكرار المعنى) للاقتراح. */
    fun closest(text: String, lang: String, n: Int): List<Phrase> =
        phrasesFor(lang).map { (p, list) -> p to list.maxOf { Fuzzy.similarity(TextNormalizer.normalize(it), text) } }
            .sortedByDescending { it.second }.take(n).map { it.first }

    private fun deviceIntent(text: String, ctx: MikaContext): MikaIntent? {
        val on = startsWithAny(text, Lexicon.forLang(Lexicon.onVerbs, ctx.language))
        val off = startsWithAny(text, Lexicon.forLang(Lexicon.offVerbs, ctx.language))
        val status = !on && !off && containsAny(text, Lexicon.forLang(Lexicon.statusWords, ctx.language))
        if (!on && !off && !status) return null
        val rest = stripVerb(text, ctx.language)
        val matches = matchNames(rest, ctx.devices)
        if (matches.isEmpty()) return null
        // عدة أجهزة بنفس الدرجة (مكيف الصالة ومكيف الغرفة): نسأل عن الناقص فقط
        val top = matches.first().second
        val tied = matches.filter { top - it.second < 0.05 }.map { it.first }
        if (tied.size > 1) return MikaIntent.AskWhich(MikaIntent.Kind.DEVICE, tied, on = if (status) null else on)
        val device = tied.first()
        return if (status) MikaIntent.DeviceStatus(device.id) else MikaIntent.DevicePower(device.id, on)
    }

    private fun appIntent(text: String, ctx: MikaContext): MikaIntent? {
        val verbs = Lexicon.forLang(Lexicon.openVerbs, ctx.language)
        if (!startsWithAny(text, verbs)) return null
        val rest = verbs.map { TextNormalizer.normalize(it) }.sortedByDescending { it.length }
            .firstOrNull { text.startsWith(it) }?.let { text.removePrefix(it).trim() } ?: return null
        if (rest.isEmpty()) return MikaIntent.AskWhich(MikaIntent.Kind.APP, emptyList())
        val app = matchNames(rest, ctx.apps).firstOrNull()?.first ?: return null
        return MikaIntent.OpenApp(app.id)
    }

    private fun automationIntent(text: String, ctx: MikaContext): MikaIntent? {
        val rest = stripAny(text, Lexicon.forLang(Lexicon.runVerbs, ctx.language)) ?: text
        val a = matchNames(rest, ctx.automations).firstOrNull()?.first ?: return null
        return MikaIntent.RunAutomation(a.id)
    }

    private fun faqIntent(text: String, ctx: MikaContext): MikaIntent? = ctx.faq.map { it to it.allNames.maxOf { q -> Fuzzy.score(text, q) } }
        .filter { it.second >= NAME_THRESHOLD }.maxByOrNull { it.second }?.let { MikaIntent.Faq(it.first.id) }

    /** يطابق الاسم مع الأسماء المعروفة: الأفضل أولًا، فوق العتبة فقط. */
    private fun matchNames(query: String, items: List<Named>): List<Pair<Named, Double>> {
        if (query.isBlank()) return emptyList()
        return items.map { n -> n to n.allNames.maxOf { Fuzzy.score(query, it).coerceAtLeast(Fuzzy.score(it, query)) } }
            .filter { it.second >= NAME_THRESHOLD }.sortedByDescending { it.second }
    }

    private fun stripVerb(text: String, lang: String): String =
        stripAny(text, Lexicon.forLang(Lexicon.onVerbs, lang) + Lexicon.forLang(Lexicon.offVerbs, lang) + Lexicon.forLang(Lexicon.statusWords, lang))
            ?: text

    private fun stripAny(text: String, words: List<String>): String? {
        var out = text
        var changed = false
        words.map { TextNormalizer.normalize(it) }.sortedByDescending { it.length }.forEach { w ->
            if (out.startsWith("$w ") || out == w) {
                out = out.removePrefix(w).trim()
                changed = true
            }
        }
        // إزالة أداة التعريف وحروف الجر الشائعة في أول الاسم
        out = out.removePrefix("ال").trim().ifEmpty { out }
        return if (changed) out else null
    }

    private fun startsWithAny(text: String, words: List<String>): Boolean = words.any {
        val w = TextNormalizer.normalize(it)
        text == w || text.startsWith("$w ")
    }

    private fun containsAny(text: String, words: List<String>): Boolean = words.any {
        val w = TextNormalizer.normalize(it)
        text == w || text.startsWith("$w ") || text.contains(" $w")
    }
}
