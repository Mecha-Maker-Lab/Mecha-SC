// مواضع أزرار التطبيقات بنسب من الشاشة
@file:Suppress("MagicNumber")

package com.mmlab.mechasm.core.domain.control

/** تطبيقات السوشال ميديا كما تظهر بطاقاتها في الرئيسية. الاسم علامة تجارية فلا يُترجم. */
enum class SocialApp(val label: String, val packages: List<String>) {
    TIKTOK("TikTok", listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.zhiliaoapp.musically.go", "com.tiktok.lite.go")),
    INSTAGRAM("Instagram", listOf("com.instagram.android")),
    YOUTUBE("YouTube", listOf("com.google.android.youtube")),
    X("X", listOf("com.twitter.android")),
    FACEBOOK("Facebook", listOf("com.facebook.katana")),
    SNAPCHAT("Snapchat", listOf("com.snapchat.android")),
    THREADS("Threads", listOf("com.instagram.barcelona")),
}

/**
 * الإيماءة لكل أمر في كل تطبيق، وتتبدّل تلقائيًا حسب التطبيق الظاهر.
 * أي تطبيق آخر في المقدمة ⇒ لا نفعل شيئًا.
 */
object SupportedApps {
    private val s = GestureSpec

    // أزرار الشريط الجانبي في الفيديو القصير (نسب تقريبية ثابتة على الحافة اليمنى)
    private fun rail(y: Float) = Gesture.Tap(0.92f, y)

    private val shortVideo = mapOf(
        Command.NEXT to s.swipeUp,
        Command.PREVIOUS to s.swipeDown,
        Command.PLAY_PAUSE to s.centerTap,
        Command.LIKE to s.doubleCenterTap,
    )
    private val reels = shortVideo + mapOf(Command.COMMENTS to rail(0.64f), Command.SHARE to rail(0.72f), Command.SAVE to rail(0.80f))
    private val posts = mapOf(Command.NEXT to s.postUp, Command.PREVIOUS to s.postDown)

    private fun gestures(app: SocialApp): Map<Command, Gesture> = when (app) {
        SocialApp.TIKTOK -> shortVideo + mapOf(Command.COMMENTS to rail(0.60f), Command.SAVE to rail(0.68f), Command.SHARE to rail(0.76f))

        SocialApp.INSTAGRAM, SocialApp.FACEBOOK, SocialApp.SNAPCHAT -> reels

        SocialApp.YOUTUBE -> shortVideo + mapOf(
            Command.LIKE to rail(0.48f),
            Command.COMMENTS to rail(0.62f),
            Command.SHARE to rail(0.70f),
            Command.SEEK_FORWARD to Gesture.Tap(0.85f, 0.5f, count = 2),
            Command.SEEK_BACK to Gesture.Tap(0.15f, 0.5f, count = 2),
        )

        // النقر المزدوج في X يفتح المنشور، فنضغط زر الإعجاب نفسه
        SocialApp.X -> posts + mapOf(Command.LIKE to Gesture.Click("com.twitter.android:id/inline_like"))

        SocialApp.THREADS -> posts + mapOf(Command.LIKE to s.doubleCenterTap)
    }

    val profiles: Map<String, Map<Command, Gesture>> = SocialApp.entries.flatMap { app -> app.packages.map { it to gestures(app) } }.toMap()

    fun isSupported(packageName: CharSequence?): Boolean = packageName?.toString() in profiles

    /** الإيماءة للأمر في التطبيق الظاهر، أو null إن لم يدعمه. */
    fun gestureFor(packageName: CharSequence?, command: Command): Gesture? = profiles[packageName?.toString()]?.get(command)
}
