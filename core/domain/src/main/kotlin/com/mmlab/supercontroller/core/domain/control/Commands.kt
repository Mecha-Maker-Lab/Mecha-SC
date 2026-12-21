package com.mmlab.supercontroller.core.domain.control

/** أوامر التحكم في التطبيقات المدعومة. كل أمر يُنفَّذ إيماءةً حسب التطبيق الظاهر. */
enum class Command {
    NEXT,
    PREVIOUS,
    LIKE,
    SAVE,
    COMMENTS,
    SHARE,
    PLAY_PAUSE,
    SEEK_FORWARD,
    SEEK_BACK,
    NEXT_IN_LIST,
    PAGE_NEXT,
    PAGE_PREVIOUS,
    SLIDE_NEXT,
    SLIDE_PREVIOUS,
    SCROLL_DOWN,
    SCROLL_UP,
}

/** طرق التحكم التي يفعّلها المستخدم (كل طريقة لها شاشة إعداد). */
enum class ControlMethod { BLUETOOTH_MEDIA, BLUETOOTH_KEYS, VOLUME_BUTTONS, VOICE, MOTION, HEAD_EYE, AUTO_SCROLL }

/** أنواع الضغط على أي زر. */
enum class PressType { SINGLE, DOUBLE, TRIPLE, LONG }

/** فئة التطبيق المتحكَّم به: تحدد الأوامر المنطقية له. */
enum class AppCategory { SHORT_VIDEO, READER, PRESENTATION, BROWSER }

/** إجراءات النظام العامة التي تنفذها خدمة Accessibility. */
enum class GlobalAction { BACK, HOME, RECENTS }

/**
 * ما يمكن ربطه بزر أو حركة: أمر تحكم، أو إجراء إضافي.
 * الإجراءات التي تترك الهاتف (رسالة سريعة) تمر بتأكيد ميكا «أكيد؟».
 */
sealed interface Assignment {
    data class Control(val command: Command) : Assignment
    data class OpenApp(val packageName: String) : Assignment
    data object StartMika : Assignment
    data class System(val action: GlobalAction) : Assignment
    data class QuickMessage(val targetPackage: String, val text: String) : Assignment {
        init {
            require(text.length <= MAX_TEXT) { "quick message too long" }
        }
        companion object {
            /** حد طول الرسالة السريعة. */
            const val MAX_TEXT = 300
        }
    }
    data class RunAutomation(val automationId: String) : Assignment
}

/** مُدخل خام من طريقة تحكم: مفتاح (رمز زر أو اسم حركة) ونوع الضغط. */
data class ControlInput(val method: ControlMethod, val key: String, val press: PressType = PressType.SINGLE)
