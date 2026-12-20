package com.mmlab.supercontroller.core.domain.control

/** الإجراء الذي ينفّذه Super Controller على TikTok. */
enum class ControlAction {
    NEXT_VIDEO,
    PREVIOUS_VIDEO,
    TOGGLE_PLAY,
    ;

    /** فقط التالي والسابق تمريرات تُحتسب للإعلان القادم؛ التشغيل/الإيقاف لا يُحتسب. */
    val isScroll: Boolean get() = this != TOGGLE_PLAY
}

/**
 * رموز أزرار الوسائط كما يعرّفها Android (KeyEvent). نكررها هنا كي تبقى طبقة المجال
 * بلا اعتماد على Android ويمكن اختبارها مباشرة.
 */
object MediaKeyCodes {
    const val PLAY_PAUSE = 85
    const val NEXT = 87
    const val PREVIOUS = 88
    const val PLAY = 126
    const val PAUSE = 127
}

/** تحويل زر الوسائط إلى إجراء، مع إعداد عكس التالي/السابق. */
object KeyMapper {
    fun map(keyCode: Int, reversed: Boolean): ControlAction? = when (keyCode) {
        MediaKeyCodes.NEXT -> if (reversed) ControlAction.PREVIOUS_VIDEO else ControlAction.NEXT_VIDEO
        MediaKeyCodes.PREVIOUS -> if (reversed) ControlAction.NEXT_VIDEO else ControlAction.PREVIOUS_VIDEO
        MediaKeyCodes.PLAY_PAUSE, MediaKeyCodes.PLAY, MediaKeyCodes.PAUSE -> ControlAction.TOGGLE_PLAY
        else -> null
    }

    /**
     * هل يُحتسب هذا الحدث ضغطة؟ نأخذ لحظة النزول الأولى فقط: الضغط الطويل (التكرار) يساوي ضغطة واحدة،
     * ولا يوجد أي تأخير أو منع للضغطات السريعة المتتالية.
     */
    fun isPress(isActionDown: Boolean, repeatCount: Int): Boolean = isActionDown && repeatCount == 0
}
