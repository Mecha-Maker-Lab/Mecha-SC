# بنية OzTok

## الطبقات والوحدات

```mermaid
flowchart TD
    app[":app<br/>MainActivity · NavHost · Ads · CrashGuard · Telemetry"]
    onb[":feature:onboarding"]
    home[":feature:home"]
    set[":feature:settings"]
    ab[":feature:adbreak"]
    ctl[":core:control<br/>MediaSession · Accessibility · BT · FGS"]
    data[":core:data<br/>DataStore: الإعدادات · عدّاد الإعلانات"]
    dom[":core:domain<br/>KeyMapper · ControlEngine · AdBreakSchedule"]
    ds[":designsystem"]
    fb[("Firebase: Crashlytics + Analytics<br/>(اختياري)")]

    app --> onb & home & set & ab
    app --> data & ctl & ds
    app -. google-services.json .-> fb
    onb & home & set & ab --> dom
    onb & home & set --> ctl
    onb & home & set & ab --> ds
    ctl --> dom
    data --> dom
```

- `core:domain` Kotlin خالص بلا Android (يتحقق منه Konsist).
- الميزات لا تعرف بعضها؛ التنقل بينها في `:app` بمسارات `@Serializable`.
- `core:control` يعرّف `AppLinks` و`:app` ينفّذها، فلا تعتمد طبقة التحكم على الواجهة.

## مسار ضغطة الزر (الهدف < 150ms)

```mermaid
sequenceDiagram
    participant Car as السيارة (Bluetooth AVRCP)
    participant MS as MediaSession (ControlSessionService)
    participant E as ControlEngine
    participant A as DataStoreAdBreakRepository
    participant G as GesturePerformer (AccessibilityService)
    participant TT as TikTok
    Car->>MS: KEYCODE_MEDIA_NEXT
    MS->>E: onKey (Main.immediate، بلا تبديل خيط)
    E->>E: التطبيق الظاهر TikTok؟ مفعّل؟ (عكس الأزرار)
    E->>A: onScroll() في الذاكرة
    A-->>E: Allowed(untilBreak)
    E-->>MS: Perform(NEXT)
    MS->>G: dispatchGesture(سحب 60ms)
    G->>TT: الفيديو التالي
    MS->>MS: تحديث العنوان «OzTok — إعلان بعد n تمريرة»
    A--)A: حفظ في DataStore في الخلفية
```

## الاستراحة الإعلانية (50 ثم 30 بالتناوب)

```mermaid
sequenceDiagram
    participant MS as ControlSessionService
    participant E as ControlEngine
    participant UI as شاشة الاستراحة (OzTok)
    participant Ad as AdMob (بيني)
    participant TT as TikTok
    MS->>E: الضغطة رقم 51
    E-->>MS: AdBreak (لا تمرير)
    MS->>UI: فتح شاشة الاستراحة
    UI->>Ad: تحميل الإعلان
    UI->>UI: نقرة «مشاهدة الإعلان والمتابعة»
    UI->>Ad: عرض الإعلان فوق نشاطنا
    Ad-->>UI: أُغلق الإعلان
    UI->>UI: complete() ⇒ الفترة التالية 30
    UI->>TT: moveTaskToBack ⇒ عودة إلى TikTok
```

## القرارات وأسبابها

| القرار | السبب |
|---|---|
| **التقاط الأزرار بـ MediaSession نشطة فقط و TikTok ظاهر** | أزرار السيارة تذهب لآخر جلسة تشغّل صوتًا. نجعل جلستنا «تشغّل» صوتًا صامتًا بلا Audio Focus كي لا نوقف صوت TikTok ولا نسرق الأزرار حين لا يكون TikTok مفتوحًا. |
| **الإيماءات عبر AccessibilityService (`dispatchGesture`)** | الطريقة الرسمية الوحيدة بلا root للتحكم في تطبيق آخر. الإفصاح البارز يسبق التفعيل، و`isAccessibilityTool=false`. |
| **فحص التطبيق الظاهر قبل كل إجراء** | لا عدّ ولا إيماءة خارج TikTok أبدًا. |
| **أبعاد الإيماءات ثابتة في `GestureSpec`** | طلب المواصفات: غير قابلة للتغيير عن بُعد. أي تغيير في TikTok يُصلح بتحديث. |
| **نموذج إعلانات فقط بلا رصيد ولا اشتراك** | قرار المستخدم: بلا خطة Blaze وبلا نظام دفع حاليًا. أُزيل الرصيد على الخادم وCloud Functions وFirestore وRemote Config وPlay Billing وتسجيل الدخول. |
| **إعلان بيني إجباري بعد 50 ثم 30 تمريرة** | طلب المستخدم صراحة؛ يتجاوز قاعدة «لا إعلانات بينية» العامة. المنطق في `AdBreakSchedule` (Kotlin خالص ومختبر). |
| **الإعلان في شاشة استراحة داخل OzTok بعد نقرة، لا فوق TikTok** | عرض إعلان تلقائيًا فوق تطبيق آخر يُعد «إعلانًا خارج التطبيق» ويخالف سياسة Google Play وAdMob. التمرير يبقى متوقفًا حتى تكتمل الاستراحة، فيبقى الإعلان إجباريًا. |
| **دون إنترنت أو عند فشل الإعلان تكتمل الاستراحة دون إعلان** | التطبيق لا يحبس المستخدم أبدًا؛ زر «المتابعة» مع «إعادة المحاولة». |
| **العدّاد محلي في DataStore ومنسوخ احتياطيًا، ولا يُمسح مع "مسح البيانات"** | لا يُصفَّر بإغلاق التطبيق أو إعادة التشغيل أو المسح، فلا يصير ذلك طريقًا لتخطي الإعلان. |
| **Firebase لـ Crashlytics وAnalytics فقط، واختياري وقت البناء** | طلب المستخدم؛ يتجاوز قاعدة «لا Firebase» العامة. يعمل على خطة Spark المجانية، وبلا معرّف الإعلانات، ومعطّل في نسخ debug. |
| **الخدمة الأمامية من نوع `connectedDevice`** | تبدأ عند اتصال سيارة المستخدم المختارة فقط، وعند الانفصال لا نلمس TikTok. |
| **KSP غير تزايدي** | KSP التزايدي يفشل أحيانًا بعد تغيير `core:domain`؛ البناء الموثوق أهم من ثوانٍ قليلة. |
| **لا كود أصلي (NDK)** | لا حاجة: المسار الحرج قصير وفي Kotlin، ولا قياس يبرر غير ذلك. |

## البيانات

| أين | ماذا |
|---|---|
| DataStore `settings` | الإعدادات (المفتاح، السيارة، العكس، المظهر، عدد الجلسات). تُنسخ احتياطيًا (Auto Backup). |
| DataStore `ad_breaks` | التمريرات منذ آخر إعلان، وموضع الدورة (50 أو 30). تُنسخ احتياطيًا. |
| `noBackupFilesDir/crash` | آخر 5 أعطال (بيانات تقنية فقط). |
| Firebase (إن وُجد `google-services.json`) | تقارير الأعطال، وأسماء الشاشات العامة. لا بيانات شخصية. |
