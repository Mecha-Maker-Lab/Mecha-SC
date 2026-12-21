// قيم وحدود واضحة في سياقها
@file:Suppress("MagicNumber")

package com.mmlab.supercontroller.core.domain.control

/** ملف تطبيق مدعوم: فئته، وخريطة أوامره إلى إيماءات. */
data class AppProfile(val category: AppCategory, val gestures: Map<Command, Gesture>)

/**
 * التطبيقات المختارة فقط. الإيماءة تتبدّل تلقائيًا حسب التطبيق الظاهر (من أحداث Accessibility).
 * أي تطبيق آخر في المقدمة ⇒ لا نفعل شيئًا.
 */
object SupportedApps {
    private val s = GestureSpec

    // أزرار الشريط الجانبي في الفيديو القصير (نسب تقريبية ثابتة على الحافة اليمنى)
    private fun rail(y: Float) = Gesture.Tap(0.92f, y)

    private val shortVideoBase = mapOf(
        Command.NEXT to s.swipeUp,
        Command.PREVIOUS to s.swipeDown,
        Command.PLAY_PAUSE to s.centerTap,
        Command.NEXT_IN_LIST to s.swipeUp,
    )

    private val tiktok = AppProfile(
        AppCategory.SHORT_VIDEO,
        shortVideoBase + mapOf(
            Command.LIKE to s.doubleCenterTap,
            Command.COMMENTS to rail(0.60f),
            Command.SAVE to rail(0.68f),
            Command.SHARE to rail(0.76f),
        ),
    )
    private val reelsLike = AppProfile(
        AppCategory.SHORT_VIDEO,
        shortVideoBase + mapOf(
            Command.LIKE to s.doubleCenterTap,
            Command.COMMENTS to rail(0.64f),
            Command.SHARE to rail(0.72f),
            Command.SAVE to rail(0.80f),
        ),
    )
    private val youtube = AppProfile(
        AppCategory.SHORT_VIDEO,
        shortVideoBase + mapOf(
            Command.LIKE to rail(0.48f),
            Command.COMMENTS to rail(0.62f),
            Command.SHARE to rail(0.70f),
            Command.SEEK_FORWARD to Gesture.Tap(0.85f, 0.5f, count = 2),
            Command.SEEK_BACK to Gesture.Tap(0.15f, 0.5f, count = 2),
        ),
    )
    private val reader = AppProfile(
        AppCategory.READER,
        mapOf(
            Command.PAGE_NEXT to s.tapEnd,
            Command.PAGE_PREVIOUS to s.tapStart,
            Command.NEXT to s.tapEnd,
            Command.PREVIOUS to s.tapStart,
        ),
    )

    // القارئ العربي (المصحف): الصفحة التالية على اليسار
    private val rtlReader = AppProfile(
        AppCategory.READER,
        mapOf(
            Command.PAGE_NEXT to s.tapStart,
            Command.PAGE_PREVIOUS to s.tapEnd,
            Command.NEXT to s.tapStart,
            Command.PREVIOUS to s.tapEnd,
        ),
    )
    private val presentation = AppProfile(
        AppCategory.PRESENTATION,
        mapOf(
            Command.SLIDE_NEXT to s.swipeLeft,
            Command.SLIDE_PREVIOUS to s.swipeRight,
            Command.NEXT to s.swipeLeft,
            Command.PREVIOUS to s.swipeRight,
        ),
    )
    private val browser = AppProfile(
        AppCategory.BROWSER,
        mapOf(
            Command.SCROLL_DOWN to s.pageDown,
            Command.SCROLL_UP to s.pageUp,
            Command.NEXT to s.pageDown,
            Command.PREVIOUS to s.pageUp,
        ),
    )

    /** اسم الحزمة ← ملف التطبيق. */
    val profiles: Map<String, AppProfile> = buildMap {
        listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.zhiliaoapp.musically.go", "com.tiktok.lite.go")
            .forEach { put(it, tiktok) }
        put("com.google.android.youtube", youtube)
        put("com.instagram.android", reelsLike)
        put("com.facebook.katana", reelsLike)
        put("com.snapchat.android", reelsLike)
        listOf("com.google.android.apps.books", "com.amazon.kindle", "com.adobe.reader", "org.readera", "com.faultexception.reader")
            .forEach { put(it, reader) }
        listOf("com.quran.labs.androidquran", "com.greentech.quran", "com.hmz.adhkar")
            .forEach { put(it, rtlReader) }
        put("com.google.android.apps.docs.editors.slides", presentation)
        put("com.microsoft.office.powerpoint", presentation)
        listOf("com.android.chrome", "org.mozilla.firefox", "com.sec.android.app.sbrowser", "com.microsoft.emmx")
            .forEach { put(it, browser) }
    }

    val packages: Set<String> get() = profiles.keys

    fun profile(packageName: CharSequence?): AppProfile? = packageName?.let { profiles[it.toString()] }

    fun isSupported(packageName: CharSequence?): Boolean = profile(packageName) != null

    /** الإيماءة للأمر في التطبيق الظاهر، أو null إن لم يدعمه. */
    fun gestureFor(packageName: CharSequence?, command: Command): Gesture? = profile(packageName)?.gestures?.get(command)
}
