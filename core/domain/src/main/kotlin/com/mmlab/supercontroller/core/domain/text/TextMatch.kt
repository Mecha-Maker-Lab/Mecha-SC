package com.mmlab.supercontroller.core.domain.text

/**
 * توحيد النص للبحث والفهم: يزيل التشكيل والتطويل، ويوحّد الهمزات والألف والتاء المربوطة والياء،
 * ويحوّل الأرقام الهندية إلى لاتينية، ويصغّر الحروف ويجمع المسافات. «احمد» يجد «أحمد» و«مدرسه» يجد «مدرسة».
 */
object TextNormalizer {
    private val diacritics = Regex("[\u064B-\u065F\u0670\u0640\u06D6-\u06ED]")
    private val spaces = Regex("\\s+")
    private val punctuation = Regex("[\\p{Punct}،؟؛«»]")

    fun normalize(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in diacritics.replace(input, "")) {
            sb.append(
                when (ch) {
                    'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                    'ة' -> 'ه'
                    'ى' -> 'ي'
                    'ؤ' -> 'و'
                    'ئ' -> 'ي'
                    in '\u0660'..'\u0669' -> '0' + (ch - '\u0660')
                    in '\u06F0'..'\u06F9' -> '0' + (ch - '\u06F0')
                    else -> ch.lowercaseChar()
                },
            )
        }
        return spaces.replace(punctuation.replace(sb, " "), " ").trim()
    }
}

/** مطابقة تقريبية تتحمّل الأخطاء الإملائية. */
object Fuzzy {
    /** مسافة Levenshtein بذاكرة سطرين. */
    fun distance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            val t = prev
            prev = cur
            cur = t
        }
        return prev[b.length]
    }

    /** تشابه بين 0 و1. */
    fun similarity(a: String, b: String): Double {
        val max = maxOf(a.length, b.length)
        return if (max == 0) 1.0 else 1.0 - distance(a, b).toDouble() / max
    }

    /**
     * درجة مطابقة الاستعلام لنص: 1 للاحتواء الكامل، وإلا أفضل تشابه لكل كلمة من الاستعلام مع كلمات النص (متوسط).
     * الطرفان يُوحَّدان أولًا.
     */
    fun score(query: String, text: String): Double {
        val q = TextNormalizer.normalize(query)
        val t = TextNormalizer.normalize(text)
        if (q.isEmpty()) return 0.0
        if (t.contains(q)) return 1.0
        val words = t.split(' ')
        val qWords = q.split(' ')
        return qWords.sumOf { w -> words.maxOfOrNull { similarity(w, it) } ?: 0.0 } / qWords.size
    }

    /** بحث عام: العناصر التي تتجاوز العتبة مرتبة بالأفضل. */
    fun <T> search(query: String, items: List<T>, threshold: Double = 0.7, text: (T) -> String): List<T> =
        items.map { it to score(query, text(it)) }.filter { it.second >= threshold }.sortedByDescending { it.second }.map { it.first }
}
