# سياسة الخصوصية — OzTok

آخر تحديث: 18 ديسمبر 2026 · الناشر: MMLab (Mecha Maker Lab) · التواصل: CONTACT_EMAIL

## ما الذي يفعله التطبيق
OzTok يحوّل أزرار الوسائط في سيارتك (عبر البلوتوث) إلى تمرير ولمس داخل TikTok فقط.

## البيانات التي نعالجها
| البيانات | لماذا | أين تُحفظ |
|---|---|---|
| عدّاد التمريرات حتى الفاصل الإعلاني التالي | معرفة موعد الإعلان (كل 50 ثم 30 تمريرة بالتناوب) | على هاتفك فقط |
| اسم سيارة البلوتوث وعنوانها | تشغيل الخدمة مع سيارتك فقط | على هاتفك فقط |
| الإعدادات (المظهر، عكس الأزرار…) | تذكّر تفضيلاتك | على هاتفك فقط |
| سجل الأعطال (اسم الخطأ وسطور الشيفرة فقط، دون رسائل أو محتوى) | إصلاح الأعطال | على هاتفك، ولا يُرسل إلا إن أرفقته بنفسك في رسالة بريد |
| تقارير الأعطال التلقائية (نوع الخطأ، سطور الشيفرة، طراز الجهاز وإصدار النظام) | إصلاح الأعطال | Google Firebase Crashlytics |
| أسماء الشاشات التي تفتحها داخل التطبيق ومعرّف تثبيت عشوائي | معرفة الشاشات المستخدمة وتحسينها | Google Firebase Analytics |

## خدمة إمكانية الوصول
يستخدم OzTok واجهة AccessibilityService لغرض واحد: تنفيذ إيماءة تمرير أو لمسة داخل TikTok عند ضغطك زرًا في السيارة، ومعرفة إن كان TikTok هو التطبيق الظاهر. **لا يقرأ محتوى الشاشة، ولا يجمع النصوص، ولا يحفظ أو يرسل أي بيانات من هذه الخدمة**، ولا يتصرف في أي تطبيق آخر.

## الإعلانات
التطبيق مجاني بالكامل ويعتمد على إعلانات Google AdMob: شريط في الشاشة الرئيسية، وإعلان عند فتح التطبيق، و**فاصل إعلاني إجباري** بعد كل 50 تمريرة ثم 30 ثم 50 وهكذا (لا إعلانات في أول جلسة). عند حلول الفاصل يتوقف التمرير وتُفتح شاشة OzTok، وتضغط بنفسك لعرض الإعلان ثم تعود إلى TikTok؛ **لا نعرض أي إعلان فوق TikTok**، وإن تعذّر تحميل الإعلان تكمل بدونه. قد تجمع AdMob معرّفات الجهاز وبيانات تقريبية وفق [سياسة Google](https://policies.google.com/technologies/ads)، ونطلب موافقتك أولًا حيث يلزم القانون (UMP). يمكنك تغيير خيارات الخصوصية الإعلانية من الإعدادات. لا نستخدم معرّف الإعلانات (AD_ID).

## لا حسابات ولا مشتريات
لا يوجد تسجيل دخول ولا اشتراكات ولا مشتريات داخل التطبيق، ولا نحفظ أي بيانات عنك على خوادمنا.

## ما لا نفعله
لا نبيع بياناتك، ولا نجمع الموقع أو جهات الاتصال أو الصور أو الميكروفون، ولا نربط بيانات التحليلات بهويتك أو نستخدمها للإعلانات.

## الأمان والاحتفاظ والحذف
كل الاتصالات مشفّرة (HTTPS). تحتفظ Google ببيانات Crashlytics وAnalytics وفق مدد الاحتفاظ الافتراضية لـ Firebase. لحذف بياناتك من هاتفك: الإعدادات ← «مسح البيانات» أو أزل التطبيق. ولطلب حذف بيانات Crashlytics/Analytics المرتبطة بجهازك راسلنا على CONTACT_EMAIL وننفّذ الطلب خلال 30 يومًا.

## الأطفال
التطبيق موجّه للبالغين (18+) ولا يستهدف الأطفال.

## التغييرات
سننشر أي تعديل على هذه الصفحة مع تاريخ التحديث.

---

# Privacy Policy — OzTok

Last updated: December 18, 2026 · Publisher: MMLab (Mecha Maker Lab) · Contact: CONTACT_EMAIL

## What the app does
OzTok turns your car's Bluetooth media buttons into swipes and taps inside TikTok only.

## Data we process
| Data | Why | Where it is stored |
|---|---|---|
| Scroll counter until the next ad break | Know when the next ad is due (every 50 then 30 scrolls, alternating) | On your phone only |
| Your car's Bluetooth name and address | Run only with your car | On your phone only |
| Settings (theme, reversed buttons…) | Remember your preferences | On your phone only |
| Crash log (error class and code lines only, no messages or content) | Fix crashes | On your phone; sent only if you attach it to an email yourself |
| Automatic crash reports (error type, code lines, device model and OS version) | Fix crashes | Google Firebase Crashlytics |
| Names of the screens you open in the app and a random installation ID | Learn which screens are used and improve them | Google Firebase Analytics |

## Accessibility service
OzTok uses the AccessibilityService API for one purpose: to perform a swipe or tap inside TikTok when you press a car button, and to know whether TikTok is the app in front. **It does not read screen content, does not collect text, and does not store or send any data from this service**, and it never acts in any other app.

## Ads
The app is completely free and funded by Google AdMob ads: a banner on the home screen, an ad on app open, and a **mandatory ad break** after every 50 scrolls, then 30, then 50 and so on (no ads in your first session). When a break is due, scrolling stops and an OzTok screen opens; you tap to show the ad yourself and then return to TikTok. **We never show an ad over TikTok**, and if the ad cannot load you continue without it. AdMob may collect device identifiers and approximate data under [Google's policy](https://policies.google.com/technologies/ads); we ask for your consent first where the law requires (UMP). You can change ad privacy choices in Settings. We do not use the advertising ID (AD_ID).

## No accounts, no purchases
There is no sign-in, no subscription and no in-app purchase, and we keep no data about you on our own servers.

## What we do not do
We do not sell your data, and we do not collect location, contacts, photos or the microphone. We do not link analytics to your identity or use it for advertising.

## Security, retention and deletion
All traffic is encrypted (HTTPS). Google keeps Crashlytics and Analytics data under Firebase's default retention periods. To delete data on your phone: Settings → "Clear data", or uninstall the app. To request deletion of Crashlytics/Analytics data tied to your device, email CONTACT_EMAIL and we handle it within 30 days.

## Children
The app is for adults (18+) and is not directed at children.

## Changes
Any change will be posted on this page with the update date.
