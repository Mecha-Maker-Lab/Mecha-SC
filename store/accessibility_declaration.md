# إعلان استخدام خدمة إمكانية الوصول (Play Console ← محتوى التطبيق ← واجهة Accessibility)

## هل يستخدم التطبيق AccessibilityService؟
نعم. `ControlAccessibilityService` (مقيّدة بإذن `BIND_ACCESSIBILITY_SERVICE`).

## هل التطبيق أداة لذوي الاحتياجات (isAccessibilityTool)؟
لا. التطبيق تطبيق تحكم مع إفصاح. لذلك يعرض إفصاحًا بارزًا وطلب موافقة صريحة داخل التطبيق قبل توجيه المستخدم لتفعيل الخدمة.

## الوصف المقترح للنموذج (إنجليزي — يُلصق في Play Console)
Super Controller lets users control supported apps (short-video apps, e-book and Quran readers, Google Slides, PowerPoint and browsers) with Bluetooth buttons, the phone's volume buttons, voice, phone motions or head gestures. The AccessibilityService is used only to: (1) read the package name of the active window, so the app acts only while a supported app the user chose is in front; (2) perform the swipe, tap or global action (back, home, recents) the user mapped to a button, with dispatchGesture or performGlobalAction; (3) receive volume-button and external keyboard/game-controller key events through the key-event filter, only for the control methods the user enabled and only while a supported app is in front; all other key presses pass through unchanged; (4) draw the optional floating Mika bubble as an accessibility overlay. The service does not read, collect, store or share screen content, text or personal data, and does not act in any app outside the supported list. Gesture maps ship inside the app and are never downloaded remotely. Smart home, automations, TV remotes and the assistant work without the service.

## الوصف بالعربية
يتيح Super Controller التحكم بالتطبيقات المدعومة (الفيديوهات القصيرة، وتطبيقات القراءة والمصحف، وGoogle Slides وPowerPoint والمتصفحات) بأزرار Bluetooth وأزرار الصوت والصوت وحركات الهاتف وإيماءات الرأس. تُستخدم الخدمة فقط: (1) لقراءة اسم حزمة النافذة الظاهرة كي يعمل التطبيق فقط والتطبيق المدعوم الذي اختاره المستخدم أمامه، (2) لتنفيذ السحبة أو اللمسة أو الإجراء العام (رجوع، الرئيسية، التطبيقات الأخيرة) الذي ربطه المستخدم بزر، (3) لاستقبال أزرار الصوت ولوحات المفاتيح وأذرع الألعاب الخارجية عبر مرشّح المفاتيح، فقط للطرق التي فعّلها المستخدم وفقط والتطبيق المدعوم ظاهر، وبقية الضغطات تمر كما هي، (4) لرسم فقاعة ميكا الاختيارية. لا تقرأ الخدمة أي محتوى أو نص أو بيانات شخصية من الشاشة ولا تجمعها ولا تحفظها ولا تشاركها، ولا تعمل في أي تطبيق خارج القائمة المدعومة. خرائط الإيماءات داخل التطبيق ولا تُنزَّل عن بُعد. البيت الذكي والأتمتة والتلفاز والمساعدة تعمل بدون الخدمة.

## إعدادات الخدمة (accessibility_config.xml)
- `canPerformGestures="true"`: لتنفيذ السحبة أو اللمسة.
- `canRequestFilterKeyEvents="true"` و`flagRequestFilterKeyEvents`: لأزرار الصوت ولوحات المفاتيح وأذرع الألعاب التي فعّلها المستخدم.
- `canRetrieveWindowContent="true"` و`flagRetrieveInteractiveWindows`: يقرأ الكود **اسم حزمة** النافذة النشطة فقط (`rootInActiveWindow.packageName`)، ولا يقرأ أي عقدة أو نص.
- لا يوجد فلتر `packageNames` عمدًا: يجب أن تعرف الخدمة متى يحل تطبيق آخر محل التطبيق المدعوم لتتوقف فورًا.
- أحداث `typeWindowStateChanged|typeWindowsChanged` فقط، و`isAccessibilityTool="false"`.

## الإفصاح البارز داخل التطبيق
شاشة في الإعداد الأولي وفي شاشة «الجاهزية» (قبل فتح إعدادات النظام) تعرض النقاط أعلاه مع زرّي «أوافق» و«لا شكرًا»، ولا يُفتح إعداد النظام إلا بعد الموافقة.

## فيديو العرض (مطلوب في النموذج)
سجّل فيديو قصيرًا (≤ 30 ثانية) وارفعه على YouTube «غير مدرج»:
1. فتح Super Controller والوصول لشاشة الإفصاح والموافقة.
2. تفعيل الخدمة من إعدادات النظام والعودة للتطبيق.
3. فتح تطبيق فيديو قصير وضغط زر «التالي» من سماعة Bluetooth أو زر الصوت، وظهور التمرير.
4. فتح تطبيق غير مدعوم وضغط الزر نفسه: لا يحدث شيء (الزر يعمل كالمعتاد).
