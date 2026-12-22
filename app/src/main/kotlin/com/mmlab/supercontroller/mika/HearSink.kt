package com.mmlab.supercontroller.mika

/** من يستقبل ما تسمعه [MikaEar]: لوحة ميكا أو صفحة البحث. */
interface HearSink {
    /** يسكت ميكا قبل بدء الاستماع. */
    fun quiet() = Unit
    fun listening(on: Boolean)

    /** النص كما يصل أثناء الكلام. */
    fun hearing(text: String)
    fun onText(text: String)

    /** شدة صوت المستخدم من 0 إلى 1. */
    fun voiceLevel(level: Float) = Unit

    /** لغة المستخدم غير منزّلة على الهاتف فانتقلنا لخدمة تحتاج إنترنت: نخبره. */
    fun onlineNotice()
    fun failedToHear(why: HearFailure)
}
