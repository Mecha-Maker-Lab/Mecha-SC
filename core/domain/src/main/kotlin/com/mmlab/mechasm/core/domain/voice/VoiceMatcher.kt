package com.mmlab.mechasm.core.domain.voice

import com.mmlab.mechasm.core.domain.control.Command

/** يختار الأمر الأقرب لما قيل من الكلمات المتعلَّمة، أو null إن لم تشبه أيًا منها بما يكفي. */
class VoiceMatcher(words: Map<Command, List<Array<FloatArray>>>) {
    private val matchers = words.filterValues { it.size >= WordMatcher.MIN_TEMPLATES }.mapValues { WordMatcher(it.value) }
    val ready: Boolean = matchers.isNotEmpty()

    fun match(features: Array<FloatArray>): Command? = matchers
        .mapValues { (_, m) -> m.score(features) }
        .minByOrNull { it.value }
        ?.takeIf { it.value <= 1f }
        ?.key
}
