# بنية Mecha SM

## الطبقات والوحدات

```mermaid
flowchart TD
    app[":app<br/>MainActivity · تبويبان · الإعلانات · الصلاحيات · سجل الأعطال"]
    feat[":feature:*<br/>onboarding · home · settings · adbreak"]
    ctl[":core:control<br/>Accessibility · MediaSession · التمرير التلقائي · الاستماع · منطقة التجربة"]
    data[":core:data<br/>DataStore"]
    dom[":core:domain<br/>Kotlin خالص: ControlEngine · PressDetector · SupportedApps · Balance · WordMatcher"]
    ds[":designsystem"]

    app --> feat & ctl & data & ds
    feat --> ctl & dom & ds
    ctl --> dom & ds
    data --> dom
```

- `core:domain` Kotlin خالص بلا Android (يتحقق منه Konsist)، والخيوط تُحقن (`@IoDispatcher` / `@DefaultDispatcher`) ولا تُكتب مباشرة.
- الميزات لا تعرف بعضها؛ التنقل في `:app` بمسارات `@Serializable`.
- نكهتان: `play` (المتجر) و`owner` (بناء المالك الخاص بلا إعلانات ولا حدود، `applicationIdSuffix=.owner`، لا يُرفع إلى Play أبدًا).

## مسار ضغطة الزر

```mermaid
sequenceDiagram
    participant In as المصدر (أزرار الصوت · Bluetooth · المؤقت · الكلمة)
    participant R as PressRouter
    participant D as ControlDispatcher
    participant E as ControlEngine
    participant G as GesturePerformer (AccessibilityService)
    participant App as التطبيق المدعوم
    In->>R: ضغطة
    R->>D: مفردة / مزدوجة / ثلاثية / مطوّلة
    D->>E: onInput (Main.immediate)
    E->>E: التطبيق الظاهر مدعوم؟ الطريقة مفعّلة؟ في الرصيد أمر؟
    alt الرصيد صفر
        E-->>D: استراحة إعلانية
    else
        E-->>G: الإيماءة
        G->>App: dispatchGesture / زر الإعجاب
    end
```

**منطقة التجربة** (أول تشغيل، وصفحة كل طريقة): ما دامت ظاهرة تذهب الضغطات إلى فيديو التدريب (`TryArea`) بدل التطبيقات، ولا تُخصم من الرصيد. تعمل حتى قبل السماح بخدمة إمكانية الوصول لأن الضغطات تصل إلى نشاطنا (`MainActivity.dispatchKeyEvent`).

## الرصيد والإعلانات

كل أمر يخصم واحدًا من 25. عند الصفر يتوقف التحكم وتُفتح شاشة الاستراحة داخل Mecha SM؛ نقرة تعرض الإعلان، ثم يعود الرصيد إلى 25 ويعود المستخدم إلى تطبيقه. إن لم يتوفر إعلان (دون إنترنت مثلًا) يعود الرصيد دون إعلان. إعلان المكافأة من الرئيسية يضيف 50 ويتراكم. لا إعلان فوق تطبيق آخر أبدًا.

## القرارات وأسبابها

| القرار | السبب |
|---|---|
| **الإيماءات عبر AccessibilityService** | الطريقة الرسمية الوحيدة بلا root للتحكم في تطبيق آخر. الإفصاح البارز يسبق التفعيل، و`isAccessibilityTool=false`. |
| **فحص التطبيق الظاهر قبل كل أمر** | لا خصم ولا إيماءة خارج التطبيقات المدعومة. |
| **الإعجاب في X بمعرّف الزر** | النقر المزدوج في X يفتح المنشور، فنبحث عن زر الإعجاب بمعرّفه (`inline_like`) ونضغطه. لا نقرأ نصًا. |
| **خرائط الإيماءات ثابتة داخل التطبيق** | غير قابلة للتنزيل عن بُعد (سياسة Play). أي تغيير يأتي بتحديث. |
| **الكلمات بصوت المستخدم (MFCC + DTW)** | تعمل بأي لغة وعلى الهاتف وحده بلا إنترنت، وبلا نموذج بترخيص غير تجاري. ثلاثة تسجيلات لكل كلمة. |
| **الرصيد على الهاتف بلا خادم** | لا مشتريات ولا حساب، فلا شيء ذا قيمة مالية يستحق خادمًا. |
| **KSP غير تزايدي** | KSP التزايدي يفشل أحيانًا بعد تغيير `core:domain`. |

## البيانات

| أين | ماذا | نسخ احتياطي |
|---|---|---|
| DataStore `settings` | الإعدادات والطرق المفعّلة والمظهر | نعم |
| DataStore `bindings` | ما غيّره المستخدم من أعمال الأزرار | نعم |
| DataStore `balance` | الأوامر المتبقية | نعم |
| `noBackupFilesDir/voice.bin` | بصمات الكلمات (أرقام MFCC، لا صوت) | لا |
| `noBackupFilesDir/crash` | آخر 5 أعطال (بيانات تقنية فقط) | لا |
| Firebase (إن وُجد `google-services.json`) | تقارير الأعطال وأسماء الشاشات، ويوقفها المستخدم من الإعدادات | — |
