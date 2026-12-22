package com.mmlab.supercontroller.core.domain.voice

/**
 * اختيار صوت رجالي من أسماء أصوات الهاتف. Android لا يصرّح بجنس الصوت، فنعتمد على تسمية المحركات المعروفة
 * (Samsung: لاحقة SMTm، وGoogle: رموز الأصوات) وعلى كلمة male. تقدير يستطيع المستخدم تغييره من الإعدادات.
 */
object VoicePicker {
    private val googleMale =
        setOf("ard", "are", "iol", "iom", "tpd", "rjs", "gbd", "gbb", "frb", "frd", "esd", "esf", "ptd", "tmc", "ama", "ccd", "cce", "jac", "jad", "idd", "urm")

    fun isMale(name: String): Boolean {
        val n = name.lowercase()
        return when {
            "female" in n || "smtf" in n -> false
            "male" in n || "smtm" in n -> true
            else -> n.split('-', '_', '#').any { it in googleMale }
        }
    }

    fun male(names: List<String>): String? = names.sorted().firstOrNull(::isMale)

    fun sort(names: List<String>): List<String> = names.distinct().sortedWith(compareByDescending<String> { isMale(it) }.thenBy { it })
}

/** وسم اللغة للتعرّف على الكلام: كثير من المحركات ترفض «ar» وحدها وتحتاج البلد. */
object SpeechLocale {
    private val defaults = mapOf(
        "ar" to "ar-SA", "en" to "en-US", "fr" to "fr-FR", "es" to "es-ES", "pt" to "pt-BR",
        "tr" to "tr-TR", "in" to "id-ID", "id" to "id-ID", "ur" to "ur-PK", "zh" to "zh-CN", "ja" to "ja-JP",
    )

    /** [app] لغة التطبيق، و[system] وسوم لغات الهاتف: إن وُجدت اللغة نفسها ببلد نستخدمه (لهجة المستخدم). */
    fun tag(app: String, system: List<String>): String {
        if ('-' in app) return app
        val same = system.firstOrNull {
            val p = it.split('-')
            p.size > 1 && canonical(p[0]) == canonical(app)
        }
        return same ?: defaults[app] ?: app
    }

    private fun canonical(l: String) = if (l == "in") "id" else l
}
