package com.mmlab.supercontroller.core.domain.mika

/** معاني العبارات المباشرة التي يفهمها ميكا. */
enum class Phrase {
    NEXT,
    PREVIOUS,
    PLAY_PAUSE,
    LIKE,
    SAVE,
    COMMENTS,
    SHARE,
    SEEK_FORWARD,
    SEEK_BACK,
    BACK,
    HOME,
    BALANCE,
    PAUSE_AUTOMATIONS,
    RESUME_AUTOMATIONS,
    START_CONTROL,
    STOP_CONTROL,
    AUTO_SCROLL,
}

/**
 * المعجم لكل لغة. العربية تشمل الفصحى والخليجية والمصرية؛ اللغات الأخرى صيغتها العامة.
 * كل العبارات تُوحَّد بـ TextNormalizer قبل المطابقة، فتكتب هنا بأي همزة أو تشكيل.
 */
object Lexicon {
    val phrases: Map<String, Map<Phrase, List<String>>> = mapOf(
        "ar" to mapOf(
            Phrase.NEXT to listOf("التالي", "اللي بعده", "اللي بعدو", "بعده", "بعدين", "الجاي", "التالية", "قلب", "نزل", "مرر", "عدي", "فوت"),
            Phrase.PREVIOUS to listOf("السابق", "اللي قبله", "اللي قبلو", "قبله", "ارجع", "رجع", "السابقة", "طلع"),
            Phrase.PLAY_PAUSE to listOf("وقف", "أوقف", "ايقاف", "استمر", "كمل", "شغل الفيديو", "إيقاف مؤقت", "بوز", "اقف", "خلاص وقف"),
            Phrase.LIKE to listOf("لايك", "أعجبني", "اعجاب", "حط لايك", "عجبني"),
            Phrase.SAVE to listOf("احفظ", "حفظ", "احفظه", "خزن"),
            Phrase.COMMENTS to listOf("التعليقات", "افتح التعليقات", "الكومنتات", "كومنت"),
            Phrase.SHARE to listOf("شارك", "مشاركة", "شير"),
            Phrase.SEEK_FORWARD to listOf("قدم عشر ثواني", "تقديم", "قدم"),
            Phrase.SEEK_BACK to listOf("رجع عشر ثواني", "ترجيع", "أخر"),
            Phrase.BACK to listOf("رجوع", "ارجع ورا", "للخلف"),
            Phrase.HOME to listOf("الرئيسية", "الشاشة الرئيسية", "روح للرئيسية", "هوم"),
            Phrase.BALANCE to listOf("كم رصيدي", "كم باقي رصيدي", "رصيدي", "كم باقي رموزي", "الرصيد", "كم معاي رموز", "رصيدي كام"),
            Phrase.PAUSE_AUTOMATIONS to listOf("أوقف الأتمتة", "وقف الأتمتة", "إيقاف الأتمتة"),
            Phrase.RESUME_AUTOMATIONS to listOf("شغل الأتمتة", "استئناف الأتمتة", "رجع الأتمتة"),
            Phrase.START_CONTROL to listOf("شغل التحكم", "ابدأ التحكم", "فعل التحكم"),
            Phrase.STOP_CONTROL to listOf("وقف التحكم", "أوقف التحكم", "اطفي التحكم"),
            Phrase.AUTO_SCROLL to listOf("تمرير تلقائي", "قلب تلقائي", "مرر لحالك"),
        ),
        "en" to mapOf(
            Phrase.NEXT to listOf("next", "next one", "skip", "go next", "scroll down", "forward"),
            Phrase.PREVIOUS to listOf("previous", "back one", "go back one", "last one", "scroll up"),
            Phrase.PLAY_PAUSE to listOf("pause", "play", "resume", "stop video", "continue"),
            Phrase.LIKE to listOf("like", "like it", "like this"),
            Phrase.SAVE to listOf("save", "save it", "bookmark"),
            Phrase.COMMENTS to listOf("comments", "open comments", "show comments"),
            Phrase.SHARE to listOf("share", "share it"),
            Phrase.SEEK_FORWARD to listOf("skip ten seconds", "forward ten", "fast forward"),
            Phrase.SEEK_BACK to listOf("back ten seconds", "rewind", "go back ten"),
            Phrase.BACK to listOf("go back", "back"),
            Phrase.HOME to listOf("home", "home screen", "go home"),
            Phrase.BALANCE to listOf("how many tokens", "my balance", "token balance", "what is my balance", "tokens left"),
            Phrase.PAUSE_AUTOMATIONS to listOf("pause automations", "stop automations"),
            Phrase.RESUME_AUTOMATIONS to listOf("resume automations", "start automations"),
            Phrase.START_CONTROL to listOf("start control", "turn on control"),
            Phrase.STOP_CONTROL to listOf("stop control", "turn off control"),
            Phrase.AUTO_SCROLL to listOf("auto scroll", "keep scrolling"),
        ),
        "fr" to mapOf(
            Phrase.NEXT to listOf("suivant", "suivante"),
            Phrase.PREVIOUS to listOf("précédent", "précédente"),
            Phrase.PLAY_PAUSE to listOf("pause", "lecture", "reprendre"),
            Phrase.LIKE to listOf("j'aime", "aimer"),
            Phrase.BALANCE to listOf("mon solde", "combien de jetons"),
        ),
        "es" to mapOf(
            Phrase.NEXT to listOf("siguiente"),
            Phrase.PREVIOUS to listOf("anterior"),
            Phrase.PLAY_PAUSE to listOf("pausa", "reproducir", "continuar"),
            Phrase.LIKE to listOf("me gusta"),
            Phrase.BALANCE to listOf("mi saldo", "cuántas fichas"),
        ),
        "pt" to mapOf(
            Phrase.NEXT to listOf("próximo", "seguinte"),
            Phrase.PREVIOUS to listOf("anterior"),
            Phrase.PLAY_PAUSE to listOf("pausar", "tocar", "continuar"),
            Phrase.LIKE to listOf("curtir"),
            Phrase.BALANCE to listOf("meu saldo", "quantas fichas"),
        ),
        "tr" to mapOf(
            Phrase.NEXT to listOf("sonraki", "ileri"),
            Phrase.PREVIOUS to listOf("önceki", "geri"),
            Phrase.PLAY_PAUSE to listOf("duraklat", "oynat", "devam"),
            Phrase.LIKE to listOf("beğen"),
            Phrase.BALANCE to listOf("bakiyem", "kaç jeton"),
        ),
        "ur" to mapOf(
            Phrase.NEXT to listOf("اگلا", "اگلی"),
            Phrase.PREVIOUS to listOf("پچھلا", "پچھلی"),
            Phrase.PLAY_PAUSE to listOf("روکو", "چلاؤ"),
            Phrase.LIKE to listOf("لائک"),
            Phrase.BALANCE to listOf("میرا بیلنس", "کتنے ٹوکن"),
        ),
        "id" to mapOf(
            Phrase.NEXT to listOf("berikutnya", "lanjut"),
            Phrase.PREVIOUS to listOf("sebelumnya"),
            Phrase.PLAY_PAUSE to listOf("jeda", "putar", "lanjutkan"),
            Phrase.LIKE to listOf("suka"),
            Phrase.BALANCE to listOf("saldo saya", "berapa token"),
        ),
        "zh" to mapOf(
            Phrase.NEXT to listOf("下一个", "下一条"),
            Phrase.PREVIOUS to listOf("上一个", "上一条"),
            Phrase.PLAY_PAUSE to listOf("暂停", "播放", "继续"),
            Phrase.LIKE to listOf("点赞"),
            Phrase.BALANCE to listOf("我的余额", "还有多少代币"),
        ),
        "ja" to mapOf(
            Phrase.NEXT to listOf("次", "次へ"),
            Phrase.PREVIOUS to listOf("前", "前へ"),
            Phrase.PLAY_PAUSE to listOf("一時停止", "再生", "続けて"),
            Phrase.LIKE to listOf("いいね"),
            Phrase.BALANCE to listOf("残高", "トークンはいくつ"),
        ),
    )

    /** أفعال التشغيل والإطفاء للأجهزة، وفتح التطبيقات، وتشغيل الأتمتات، وأسئلة الحالة. */
    val onVerbs = mapOf(
        "ar" to listOf("شغل", "ولع", "افتح", "شعل", "نور", "فعل", "اشعل"),
        "en" to listOf("turn on", "switch on", "power on", "light up"),
    )
    val offVerbs = mapOf(
        "ar" to listOf("اطفي", "أطفئ", "طفي", "سكر", "اقفل", "قفل", "وقف", "عطل", "اطفئ"),
        "en" to listOf("turn off", "switch off", "power off", "shut off"),
    )
    val openVerbs = mapOf(
        "ar" to listOf("افتح", "شغل تطبيق", "افتحلي", "دخلني"),
        "en" to listOf("open", "launch", "start app"),
    )
    val runVerbs = mapOf(
        "ar" to listOf("نفذ", "شغل أتمتة", "شغل الأتمتة", "سو", "طبق"),
        "en" to listOf("run", "do", "execute"),
    )
    val statusWords = mapOf(
        "ar" to listOf("شغال", "مشتغل", "مطفي", "طافي", "حالة", "وش حالة", "هل"),
        "en" to listOf("is the", "is it on", "status of", "running"),
    )
    val ruleWords = mapOf(
        "ar" to listOf("لما", "إذا", "اذا", "كل ما", "كل يوم", "عند", "الساعة"),
        "en" to listOf("when", "whenever", "if", "every day", "at"),
    )
    val purchaseWords = mapOf(
        "ar" to listOf("اشتر", "اشترك", "ادفع", "شراء"),
        "en" to listOf("buy", "purchase", "subscribe", "pay"),
    )

    /** القائمة للغة، مع رجوع إلى الإنجليزية لما لا يوجد له معجم أفعال. */
    fun <T> forLang(map: Map<String, List<T>>, lang: String): List<T> = map[lang] ?: map["en"].orEmpty()
}
