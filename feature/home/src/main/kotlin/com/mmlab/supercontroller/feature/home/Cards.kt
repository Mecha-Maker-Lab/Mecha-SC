package com.mmlab.supercontroller.feature.home

import com.mmlab.supercontroller.core.domain.control.ControlMethod
import com.mmlab.supercontroller.designsystem.R as DsR

/** بطاقة في شبكة المتحكمات: طريقة تحكم، أو يد الألعاب، أو قسم Under Zero القادم. */
data class CardSpec(val key: String, val icon: Int, val title: Int, val method: ControlMethod? = null)

/** ترتيب البطاقات: المثبّتة أولًا، ثم ترتيب المستخدم، ثم الترتيب الافتراضي لما لم يرتّبه. */
object HomeCards {
    const val GAMEPAD = "GAMEPAD"
    const val UNDER_ZERO = "UNDER_ZERO"

    private fun icon(m: ControlMethod): Int = when (m) {
        ControlMethod.BLUETOOTH_MEDIA -> DsR.drawable.ic_media
        ControlMethod.BLUETOOTH_KEYS -> DsR.drawable.ic_keyboard
        ControlMethod.VOLUME_BUTTONS -> DsR.drawable.ic_volume
        ControlMethod.VOICE -> DsR.drawable.ic_mic
        ControlMethod.MOTION -> DsR.drawable.ic_motion
        ControlMethod.HEAD_EYE -> DsR.drawable.ic_head_eye
        ControlMethod.AUTO_SCROLL -> DsR.drawable.ic_auto_scroll
    }

    val all: List<CardSpec> = ControlMethod.entries.map { CardSpec(it.name, icon(it), Labels.method(it), it) } +
        CardSpec(GAMEPAD, DsR.drawable.ic_gamepad, R.string.card_gamepad) +
        CardSpec(UNDER_ZERO, DsR.drawable.ic_under_zero, R.string.card_under_zero)

    fun arrange(order: List<String>, pinned: Set<String>): List<CardSpec> {
        val rank = order.withIndex().associate { it.value to it.index }
        return all.sortedWith(compareBy({ it.key !in pinned }, { rank[it.key] ?: (order.size + all.indexOf(it)) }))
    }

    /** ينقل بطاقة خانة واحدة ويعيد الترتيب الكامل؛ لا تعبر البطاقة حد المثبّتات. */
    fun move(order: List<String>, pinned: Set<String>, key: String, by: Int): List<String> {
        val keys = arrange(order, pinned).map { it.key }.toMutableList()
        val from = keys.indexOf(key)
        val to = from + by
        if (from < 0 || to !in keys.indices || (keys[to] in pinned) != (key in pinned)) return keys
        keys.add(to, keys.removeAt(from))
        return keys
    }
}
