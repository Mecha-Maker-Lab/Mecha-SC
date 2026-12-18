# إعلان استخدام خدمة إمكانية الوصول (Play Console ← محتوى التطبيق ← واجهة Accessibility)

## هل يستخدم التطبيق AccessibilityService؟
نعم. `TikTokAccessibilityService` (مقيّدة بإذن `BIND_ACCESSIBILITY_SERVICE`).

## هل التطبيق أداة لذوي الاحتياجات (isAccessibilityTool)؟
لا. لذلك يعرض التطبيق إفصاحًا بارزًا وطلب موافقة صريحة داخل التطبيق قبل توجيه المستخدم لتفعيل الخدمة.

## الوصف المقترح للنموذج (إنجليزي — يُلصق في Play Console)
OzTok lets users control TikTok with their car's Bluetooth media buttons. The AccessibilityService is used only to (1) read only the package name of the active window to check whether TikTok or TikTok Lite is in the foreground, and (2) perform a single swipe gesture (next/previous video) or tap (play/pause) with dispatchGesture when the user presses a car media button. The service does not read, collect, store or share any screen content, text or personal data, and does not act in any other app. Gesture coordinates are fixed in the app and never downloaded remotely.

## الوصف بالعربية
يتيح OzTok التحكم في TikTok بأزرار الوسائط في السيارة عبر البلوتوث. تُستخدم الخدمة فقط (1) لمعرفة هل TikTok أو TikTok Lite هو التطبيق الظاهر، و(2) لتنفيذ سحبة واحدة (الفيديو التالي/السابق) أو نقرة (تشغيل/إيقاف) عبر dispatchGesture عند ضغط المستخدم زرًا في السيارة. لا تقرأ الخدمة أي محتوى أو نص أو بيانات شخصية من الشاشة ولا تجمعها ولا تحفظها ولا تشاركها، ولا تعمل في أي تطبيق آخر. إحداثيات الإيماءة ثابتة داخل التطبيق ولا تُنزَّل عن بُعد.

## إعدادات الخدمة (accessibility_service_config)
- `canPerformGestures="true"`: لتنفيذ السحبة أو النقرة.
- `canRetrieveWindowContent="true"`: يقرأ الكود **اسم حزمة** النافذة النشطة فقط (`rootInActiveWindow.packageName`) للتأكد من أن TikTok هو الظاهر قبل كل إيماءة، ولا يقرأ أي عقدة أو نص.
- لا يوجد فلتر `packageNames` عمدًا: يجب أن تعرف الخدمة متى يحل تطبيق آخر محل TikTok لتتوقف فورًا.
- أحداث `typeWindowStateChanged|typeWindowsChanged` فقط، و`isAccessibilityTool="false"`.

## الإفصاح البارز داخل التطبيق
شاشة في الإعداد الأولي (قبل فتح إعدادات النظام) تعرض النقاط الأربع أعلاه مع زرّي «أوافق» و«لا شكرًا»، ولا يُفتح إعداد النظام إلا بعد الموافقة.

## فيديو العرض (مطلوب في النموذج)
سجّل فيديو قصيرًا (≤ 30 ثانية) ورفعه على YouTube كـ «غير مدرج»:
1. فتح OzTok والوصول لشاشة الإفصاح والموافقة.
2. تفعيل الخدمة من إعدادات النظام.
3. فتح TikTok وضغط زر «التالي» من السيارة (أو سماعة بلوتوث) وظهور التمرير.
