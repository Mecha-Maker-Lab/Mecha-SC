package com.mmlab.supercontroller.core.domain

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.mmlab.supercontroller.core.domain.control.Command
import com.mmlab.supercontroller.core.domain.control.GlobalAction
import com.mmlab.supercontroller.core.domain.mika.Lexicon
import com.mmlab.supercontroller.core.domain.mika.MikaContext
import com.mmlab.supercontroller.core.domain.mika.MikaIntent
import com.mmlab.supercontroller.core.domain.mika.MikaParser
import com.mmlab.supercontroller.core.domain.mika.Named
import com.mmlab.supercontroller.core.domain.mika.Phrase
import com.mmlab.supercontroller.core.domain.text.Fuzzy
import com.mmlab.supercontroller.core.domain.text.TextNormalizer
import org.junit.Test

class MikaTest {
    private val ar = MikaContext(
        language = "ar",
        devices = listOf(Named("ac1", "مكيف الصالة"), Named("ac2", "مكيف الغرفة"), Named("l1", "نور المطبخ", listOf("لمبة المطبخ"))),
        apps = listOf(Named("com.google.android.youtube", "يوتيوب", listOf("YouTube"))),
        automations = listOf(Named("auto1", "وضع النوم")),
        faq = listOf(Named("faq_tokens", "كيف أحصل على رموز", listOf("كيف اجيب رموز"))),
    )
    private fun p(s: String, ctx: MikaContext = ar) = MikaParser.parse(s, ctx)

    @Test fun directControlInFushaGulfAndEgyptian() {
        assertThat(p("التالي")).isEqualTo(MikaIntent.Control(Command.NEXT))
        assertThat(p("اللي بعده")).isEqualTo(MikaIntent.Control(Command.NEXT))
        assertThat(p("اللي بعدو")).isEqualTo(MikaIntent.Control(Command.NEXT))
        assertThat(p("السّابق")).isEqualTo(MikaIntent.Control(Command.PREVIOUS))
        assertThat(p("وقف")).isEqualTo(MikaIntent.Control(Command.PLAY_PAUSE))
        assertThat(p("حط لايك")).isEqualTo(MikaIntent.Control(Command.LIKE))
        assertThat(p("رجوع")).isEqualTo(MikaIntent.System(GlobalAction.BACK))
    }

    @Test fun typosAreTolerated() {
        assertThat(p("التالى")).isEqualTo(MikaIntent.Control(Command.NEXT))
        assertThat(p("التاالي")).isEqualTo(MikaIntent.Control(Command.NEXT))
    }

    @Test fun devicesWithAskingForMissingInfo() {
        assertThat(p("أطفئ نور المطبخ")).isEqualTo(MikaIntent.DevicePower("l1", false))
        assertThat(p("ولع لمبة المطبخ")).isEqualTo(MikaIntent.DevicePower("l1", true))
        assertThat(p("شغل مكيف الصالة")).isEqualTo(MikaIntent.DevicePower("ac1", true))
        val ask = p("شغل المكيف") as MikaIntent.AskWhich
        assertThat(ask.kind).isEqualTo(MikaIntent.Kind.DEVICE)
        assertThat(ask.candidates.map { it.id }).containsExactly("ac1", "ac2")
        assertThat(ask.on).isTrue()
        assertThat(p("المكيف شغال مكيف الغرفة")).isInstanceOf(MikaIntent::class.java)
    }

    @Test fun statusQuestion() {
        val r = p("هل مكيف الصالة شغال")
        assertThat(r).isEqualTo(MikaIntent.DeviceStatus("ac1"))
    }

    @Test fun openAppsRunAutomationsBalanceFaq() {
        assertThat(p("افتح يوتيوب")).isEqualTo(MikaIntent.OpenApp("com.google.android.youtube"))
        assertThat(p("افتح")).isEqualTo(MikaIntent.AskWhich(MikaIntent.Kind.APP, emptyList()))
        assertThat(p("نفذ وضع النوم")).isEqualTo(MikaIntent.RunAutomation("auto1"))
        assertThat(p("وضع النوم")).isEqualTo(MikaIntent.RunAutomation("auto1"))
        assertThat(p("كم باقي رصيدي؟")).isEqualTo(MikaIntent.Simple(Phrase.BALANCE))
        assertThat(p("كيف أحصل على رموز؟")).isEqualTo(MikaIntent.Faq("faq_tokens"))
    }

    @Test fun createAutomationFromSentence() {
        assertThat(p("لما أركب السيارة شغل التحكم")).isEqualTo(MikaIntent.CreateAutomation("لما أركب السيارة شغل التحكم"))
    }

    @Test fun purchasesNeverByVoice() {
        assertThat(p("اشترك في برو")).isEqualTo(MikaIntent.PurchaseNotByVoice)
        assertThat(p("buy tokens", ar.copy(language = "en"))).isEqualTo(MikaIntent.PurchaseNotByVoice)
    }

    @Test fun unknownOffersThreeClosestAndLearns() {
        val u = p("قلب الصفحه يا ميكا") as MikaIntent.Unknown
        assertThat(u.suggestions).hasSize(3)
        val learned = ar.copy(learned = mapOf(TextNormalizer.normalize("قلب الصفحه يا ميكا") to Phrase.NEXT))
        assertThat(p("قلب الصفحة يا ميكا", learned)).isEqualTo(MikaIntent.Control(Command.NEXT))
        assertThat(p("   ")).isEqualTo(MikaIntent.Unknown(emptyList()))
    }

    @Test fun otherLanguages() {
        val en = MikaContext("en", devices = listOf(Named("l1", "kitchen light")))
        assertThat(p("next", en)).isEqualTo(MikaIntent.Control(Command.NEXT))
        assertThat(p("turn off kitchen light", en)).isEqualTo(MikaIntent.DevicePower("l1", false))
        assertThat(p("how many tokens", en)).isEqualTo(MikaIntent.Simple(Phrase.BALANCE))
        listOf("fr" to "suivant", "es" to "siguiente", "pt" to "próximo", "tr" to "sonraki", "ur" to "اگلا", "id" to "berikutnya", "zh" to "下一个", "ja" to "次へ")
            .forEach { (lang, word) -> assertWithMessage(lang).that(p(word, MikaContext(lang))).isEqualTo(MikaIntent.Control(Command.NEXT)) }
        // لغة بلا معجم ⇒ الإنجليزية
        assertThat(p("next", MikaContext("xx"))).isEqualTo(MikaIntent.Control(Command.NEXT))
    }

    @Test fun lexiconCoversAllTenLanguages() {
        assertThat(Lexicon.phrases.keys).containsExactly("ar", "en", "fr", "es", "tr", "ur", "id", "pt", "zh", "ja")
        Phrase.entries.forEach { assertThat(MikaParser.fromPhrase(it)).isNotNull() }
    }

    @Test fun normalizationAndSearch() {
        assertThat(TextNormalizer.normalize("أَحْمَد")).isEqualTo("احمد")
        assertThat(TextNormalizer.normalize("مدرسة")).isEqualTo(TextNormalizer.normalize("مدرسه"))
        assertThat(TextNormalizer.normalize("مستشفى ـــ ١٢٣")).isEqualTo("مستشفي 123")
        assertThat(TextNormalizer.normalize("Hello,  World!")).isEqualTo("hello world")
        assertThat(Fuzzy.distance("kitten", "sitting")).isEqualTo(3)
        assertThat(Fuzzy.distance("", "abc")).isEqualTo(3)
        assertThat(Fuzzy.similarity("", "")).isEqualTo(1.0)
        assertThat(Fuzzy.score("", "x")).isEqualTo(0.0)
        val items = listOf("وضع السيارة", "وضع النوم", "إضاءة المطبخ")
        assertThat(Fuzzy.search("وضع النم", items) { it }).containsExactly("وضع النوم")
        assertThat(Fuzzy.search("اضاءه", items) { it }).containsExactly("إضاءة المطبخ")
    }
}
