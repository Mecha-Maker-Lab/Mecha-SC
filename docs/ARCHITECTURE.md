# بنية OzTok

## الطبقات والوحدات

```mermaid
flowchart TD
    app[":app<br/>MainActivity · NavHost · Ads · CrashGuard"]
    onb[":feature:onboarding"]
    home[":feature:home"]
    set[":feature:settings"]
    sub[":feature:subscription"]
    rw[":feature:rewarded"]
    ctl[":core:control<br/>MediaSession · Accessibility · BT · FGS"]
    data[":core:data<br/>Firebase · Billing · DataStore · WorkManager"]
    dom[":core:domain<br/>KeyMapper · ControlEngine · Ledger · Plans"]
    ds[":designsystem"]
    fn["functions/ (Cloud Functions)"]
    fs[("Firestore users/{uid}")]
    rc[("Remote Config")]

    app --> onb & home & set & sub & rw
    app --> data & ctl & ds
    onb & home & set & sub & rw --> dom
    onb & home & set --> ctl
    onb & home & set & sub & rw --> ds
    ctl --> dom
    data --> dom
    data -- callable --> fn
    data -- read only --> fs
    data --> rc
    fn --> fs
    fn --> rc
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
    participant L as LedgerBalanceRepository
    participant G as GesturePerformer (AccessibilityService)
    participant TT as TikTok
    Car->>MS: KEYCODE_MEDIA_NEXT
    MS->>E: onKey (Main.immediate، بلا تبديل خيط)
    E->>E: التطبيق الظاهر TikTok؟ مفعّل؟ (عكس الأزرار)
    E->>L: deduct() في الذاكرة
    L-->>E: Allowed(remaining)
    E-->>MS: Perform(NEXT)
    MS->>G: dispatchGesture(سحب 60ms)
    G->>TT: الفيديو التالي
    MS->>MS: تحديث العنوان «OzTok — n left»
    L--)L: حفظ ومزامنة لاحقًا (WorkManager)
```

## القرارات وأسبابها

| القرار | السبب |
|---|---|
| **التقاط الأزرار بـ MediaSession نشطة فقط و TikTok ظاهر** | أزرار السيارة تذهب لآخر جلسة تشغّل صوتًا. نجعل جلستنا «تشغّل» صوتًا صامتًا بلا Audio Focus كي لا نوقف صوت TikTok ولا نسرق الأزرار حين لا يكون TikTok مفتوحًا. |
| **الإيماءات عبر AccessibilityService (`dispatchGesture`)** | الطريقة الرسمية الوحيدة بلا root للتحكم في تطبيق آخر. الإفصاح البارز يسبق التفعيل، و`isAccessibilityTool=false`. |
| **فحص التطبيق الظاهر قبل كل إجراء** | لا خصم ولا إيماءة خارج TikTok أبدًا. |
| **أبعاد الإيماءات ثابتة في `GestureSpec`** | طلب المواصفات: غير قابلة للتغيير عن بُعد. أي تغيير في TikTok يُصلح بتحديث. |
| **الخادم مصدر الحقيقة للرصيد** | منع التلاعب: Firestore للقراءة فقط من العميل، والكتابة عبر Cloud Functions في معاملات. |
| **العمل دون اتصال بطابور عمليات** | كل ضغطة لها UUID؛ الخصم محلي فورًا ثم `syncUsage` لاحقًا. الخادم يتجاهل المكرر ولا يُنزل الرصيد تحت الصفر، والعمليات من فترة سابقة لا تُخصم. |
| **التجديد بتوقيت UTC وبنفس الدالة على الطرفين** | `QuotaReset.kt` و`ledger.ts` متطابقان ومختبران. |
| **التحقق من الاشتراكات على الخادم (subscriptionsv2)** | لا نثق بالعميل؛ رمز الشراء مربوط بحساب واحد، والإقرار من الخادم. |
| **مكافأة الإعلان عبر AdMob SSV** | المكافأة يمنحها الخادم بعد التحقق من توقيع Google ومنع تكرار المعاملة، والكمية من Remote Config وليست من الطلب. |
| **الخدمة الأمامية من نوع `connectedDevice`** | تبدأ عند اتصال سيارة المستخدم المختارة فقط، وعند الانفصال لا نلمس TikTok. |
| **Firebase وتسجيل الدخول الإلزامي** | يطلبهما المواصفات صراحة (الخادم مصدر الحقيقة)؛ هذا يتجاوز قاعدة «لا Firebase» العامة. |
| **KSP غير تزايدي** | KSP التزايدي يفشل أحيانًا بعد تغيير `core:domain`؛ البناء الموثوق أهم من ثوانٍ قليلة. |
| **لا كود أصلي (NDK)** | لا حاجة: المسار الحرج قصير وفي Kotlin، ولا قياس يبرر غير ذلك. |

## البيانات

| أين | ماذا |
|---|---|
| DataStore `settings` | الإعدادات (المفتاح، السيارة، العكس، المظهر، عدد الجلسات). تُنسخ احتياطيًا (Auto Backup). |
| DataStore `ledger` | آخر نسخة من الخادم + العمليات المعلّقة. لا تُنسخ احتياطيًا. |
| `noBackupFilesDir/crash` | آخر 5 أعطال (بيانات تقنية فقط). |
| Firestore `users/{uid}` | `planId, remaining, unlimited, quota, periodStart, nextReset, recentOps, subscription` |
| Firestore `purchaseTokens/*`, `ssvTransactions/*` | منع إعادة استخدام رمز شراء أو معاملة إعلان (مفاتيح SHA-256). |
