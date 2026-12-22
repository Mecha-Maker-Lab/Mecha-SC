# إعلان استخدام خدمة إمكانية الوصول (Play Console ← محتوى التطبيق ← واجهة Accessibility)

## هل يستخدم التطبيق AccessibilityService؟
نعم. `ControlAccessibilityService` (مقيّدة بإذن `BIND_ACCESSIBILITY_SERVICE`).

## هل التطبيق أداة لذوي الاحتياجات (isAccessibilityTool)؟
لا. لذلك يعرض إفصاحًا بارزًا وموافقة صريحة داخل التطبيق قبل توجيه المستخدم لتفعيل الخدمة.

## الوصف المقترح للنموذج (إنجليزي — يُلصق في Play Console)
Mecha SM lets users control social media apps (TikTok, Instagram, YouTube, X, Facebook, Snapchat and Threads) with the phone's volume buttons, Bluetooth headphones or remotes, a timer, or words they record. The AccessibilityService is used only to: (1) read the package name of the active window, so the app acts only while a supported app is in front; (2) perform the swipe or tap the user mapped to a button, with dispatchGesture; (3) in X only, find the like button by its view ID and click it, because a double tap there opens the post; (4) receive volume-button and Bluetooth key events through the key-event filter, only for the methods the user enabled and only while a supported app is in front; all other key presses pass through unchanged. The service does not read, collect, store or share text, screen content or personal data, and does not act in any app outside the supported list. Every action starts from the user: a press, a spoken word, or an auto-scroll timer the user turned on. Gesture maps ship inside the app and are never downloaded remotely.

## الوصف بالعربية
يتيح Mecha SM التحكم في تطبيقات السوشال ميديا بأزرار الصوت أو سماعات وريموتات Bluetooth أو مؤقت أو كلمات يسجّلها المستخدم. تُستخدم الخدمة فقط: (1) لقراءة اسم حزمة النافذة الظاهرة كي يعمل داخل التطبيقات المدعومة وحدها، (2) لتنفيذ السحبة أو اللمسة التي ربطها المستخدم بزر، (3) في X فقط: لإيجاد زر الإعجاب بمعرّفه وضغطه لأن النقر المزدوج هناك يفتح المنشور، (4) لاستقبال أزرار الصوت وBluetooth للطرق المفعّلة وفقط والتطبيق المدعوم ظاهر، وبقية الضغطات تمر كما هي. لا تقرأ نصًا ولا محتوى ولا بيانات شخصية ولا تجمعها ولا تحفظها ولا تشاركها.

## إعدادات الخدمة (accessibility_config.xml)
- `canPerformGestures="true"`: لتنفيذ السحبة أو اللمسة.
- `canRequestFilterKeyEvents="true"` و`flagRequestFilterKeyEvents`: لأزرار الصوت وBluetooth التي فعّلها المستخدم.
- `canRetrieveWindowContent="true"` و`flagRetrieveInteractiveWindows` و`flagReportViewIds`: لاسم حزمة النافذة النشطة، ولإيجاد زر الإعجاب في X بمعرّفه (`inline_like`). لا يقرأ الكود أي نص.
- لا يوجد فلتر `packageNames` عمدًا: يجب أن تعرف الخدمة متى يحل تطبيق آخر محل التطبيق المدعوم لتتوقف فورًا.
- أحداث `typeWindowStateChanged|typeWindowsChanged` فقط، و`isAccessibilityTool="false"`.

## الإفصاح البارز داخل التطبيق
الخطوة 2 من أول تشغيل، وصفحة «الصلاحيات»: النقاط أعلاه بلغة بسيطة مع زر «أوافق، افتح الإعدادات» وزر «لاحقًا». لا يُفتح إعداد النظام إلا بعد الموافقة.

## فيديو العرض (مطلوب في النموذج)
سجّل فيديو قصيرًا (≤ 30 ثانية) وارفعه على YouTube «غير مدرج»:
1. فتح Mecha SM والوصول لشاشة الإفصاح والموافقة.
2. تفعيل الخدمة من إعدادات النظام والعودة للتطبيق.
3. الضغط على «تشغيل» في بطاقة تطبيق فيديو، ثم زر الصوت، وظهور التمرير.
4. فتح تطبيق غير مدعوم وضغط زر الصوت: يتغيّر الصوت كالمعتاد.
