package com.mmlab.supercontroller.core.domain.devices

/**
 * أزرار ريموت موحّدة لكل أنواع التلفاز. الأتمتة وميكا وشاشة الريموت ترسل setValue("key", اسم الزر)،
 * وكل منصة تترجمه إلى رمزها.
 */
enum class TvKey {
    POWER,
    HOME,
    BACK,
    UP,
    DOWN,
    LEFT,
    RIGHT,
    OK,
    PLAY_PAUSE,
    VOLUME_UP,
    VOLUME_DOWN,
    MUTE,
    CHANNEL_UP,
    CHANNEL_DOWN,
    ;

    companion object {
        const val ATTRIBUTE = "key"

        fun parse(value: String): TvKey? = entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
    }
}
