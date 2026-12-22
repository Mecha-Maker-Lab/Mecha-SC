package com.mmlab.mechasm.core.domain.control

/** أوامر التحكم في تطبيقات السوشال ميديا. كل أمر يُنفَّذ إيماءةً حسب التطبيق الظاهر. */
enum class Command { NEXT, PREVIOUS, LIKE, PLAY_PAUSE, SAVE, COMMENTS, SHARE, SEEK_FORWARD, SEEK_BACK }

/** طرق التحكم التي يفعّلها المستخدم (كل طريقة لها شاشة إعداد). */
enum class ControlMethod { VOLUME_BUTTONS, BLUETOOTH, AUTO_SCROLL, VOICE }

/** أنواع الضغط على أي زر. */
enum class PressType { SINGLE, DOUBLE, TRIPLE, LONG }

/** مُدخل خام من زر: رمز الزر ونوع الضغط. */
data class ControlInput(val method: ControlMethod, val key: String, val press: PressType = PressType.SINGLE)
