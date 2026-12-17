package com.mmlab.oztok.core.domain.balance

/** عنوان شاشة السيارة: "OzTok — {n} left" (مترجم)، أو "OzTok" للخطط بلا حد. */
object HeadUnitTitle {
    const val APP_NAME = "OzTok"

    fun format(remaining: Int?, leftTemplate: String): String =
        if (remaining == null) APP_NAME else leftTemplate.replace("{remaining}", remaining.toString())
}
