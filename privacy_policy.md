# سياسة الخصوصية — OzTok

آخر تحديث: 17 ديسمبر 2026 · الناشر: MMLab (Mecha Maker Lab) · التواصل: CONTACT_EMAIL

## ما الذي يفعله التطبيق
OzTok يحوّل أزرار الوسائط في سيارتك (عبر البلوتوث) إلى تمرير ولمس داخل TikTok فقط.

## البيانات التي نعالجها
| البيانات | لماذا | أين تُحفظ |
|---|---|---|
| بيانات تسجيل الدخول بحساب Google: المعرّف (UID) والبريد الإلكتروني والاسم المعروض | إنشاء حسابك وحفظ رصيدك وخطتك ومزامنتهما | Google Firebase Authentication وFirestore |
| رصيد التمريرات، الخطة، تاريخ التجديد، معرّفات عمليات الخصم | احتساب الرصيد ومنع الخصم المكرر | Firestore |
| بصمة (SHA-256) لرمز الشراء من Google Play | التحقق من الاشتراك ومنع إعادة استخدامه | Firestore |
| بصمة معرّف مكافأة الإعلان | منع منح المكافأة مرتين | Firestore |
| اسم سيارة البلوتوث وعنوانها | تشغيل الخدمة مع سيارتك فقط | على هاتفك فقط |
| الإعدادات (المظهر، عكس الأزرار…) | تذكّر تفضيلاتك | على هاتفك فقط |
| سجل الأعطال (اسم الخطأ وسطور الشيفرة فقط، دون رسائل أو محتوى) | إصلاح الأعطال | على هاتفك فقط، ولا يُرسل إلا إن أرفقته بنفسك في رسالة بريد |

## خدمة إمكانية الوصول
يستخدم OzTok واجهة AccessibilityService لغرض واحد: تنفيذ إيماءة تمرير أو لمسة داخل TikTok عند ضغطك زرًا في السيارة، ومعرفة إن كان TikTok هو التطبيق الظاهر. **لا يقرأ محتوى الشاشة، ولا يجمع النصوص، ولا يحفظ أو يرسل أي بيانات من هذه الخدمة**، ولا يتصرف في أي تطبيق آخر.

## الإعلانات
نعرض إعلانات Google AdMob (شريط في الشاشة الرئيسية، إعلان عند الفتح، وإعلان بمكافأة تطلبه بنفسك) لغير المشتركين فقط، ولا نعرض أي إعلان فوق TikTok. قد تجمع AdMob معرّفات الجهاز وبيانات تقريبية وفق [سياسة Google](https://policies.google.com/technologies/ads)، ونطلب موافقتك أولًا حيث يلزم القانون (UMP). يمكنك تغيير خيارات الخصوصية الإعلانية من الإعدادات. لا نستخدم معرّف الإعلانات (AD_ID).

## المشتريات
تتم الاشتراكات عبر Google Play Billing. لا نرى بيانات الدفع.

## ما لا نفعله
لا نبيع بياناتك، ولا نجمع الموقع أو جهات الاتصال أو الصور أو الميكروفون، ولا نستخدم أدوات تحليلات.

## الأمان والاحتفاظ والحذف
كل الاتصالات مشفّرة (HTTPS). يُحتفظ ببيانات الرصيد ما دام حسابك قائمًا. لحذف حسابك وبياناتك: من الإعدادات ← «مسح البيانات»، ثم راسلنا على CONTACT_EMAIL لحذف سجلك على الخادم خلال 30 يومًا.

## الأطفال
التطبيق موجّه للبالغين (18+) ولا يستهدف الأطفال.

## التغييرات
سننشر أي تعديل على هذه الصفحة مع تاريخ التحديث.

---

# Privacy Policy — OzTok

Last updated: December 17, 2026 · Publisher: MMLab (Mecha Maker Lab) · Contact: CONTACT_EMAIL

## What the app does
OzTok turns your car's Bluetooth media buttons into swipes and taps inside TikTok only.

## Data we process
| Data | Why | Where it is stored |
|---|---|---|
| Google sign-in data: account ID (UID), email address and display name | Create your account and keep and sync your balance and plan | Google Firebase Authentication and Firestore |
| Scroll balance, plan, reset date, usage operation IDs | Calculate the balance and prevent double charges | Firestore |
| SHA-256 hash of your Google Play purchase token | Verify the subscription and prevent token reuse | Firestore |
| Hash of the ad reward transaction ID | Prevent granting a reward twice | Firestore |
| Your car's Bluetooth name and address | Run only with your car | On your phone only |
| Settings (theme, reversed buttons…) | Remember your preferences | On your phone only |
| Crash log (error class and code lines only, no messages or content) | Fix crashes | On your phone only; sent only if you attach it to an email yourself |

## Accessibility service
OzTok uses the AccessibilityService API for one purpose: to perform a swipe or tap inside TikTok when you press a car button, and to know whether TikTok is the app in front. **It does not read screen content, does not collect text, and does not store or send any data from this service**, and it never acts in any other app.

## Ads
We show Google AdMob ads (a banner on the home screen, an ad on app open, and a rewarded ad you request yourself) to non-subscribers only, and never over TikTok. AdMob may collect device identifiers and approximate data under [Google's policy](https://policies.google.com/technologies/ads); we ask for your consent first where the law requires (UMP). You can change ad privacy choices in Settings. We do not use the advertising ID (AD_ID).

## Purchases
Subscriptions go through Google Play Billing. We never see your payment details.

## What we do not do
We do not sell your data, and we do not collect location, contacts, photos or the microphone. We use no analytics tools.

## Security, retention and deletion
All traffic is encrypted (HTTPS). Balance data is kept while your account exists. To delete your account and data: Settings → "Clear data", then email CONTACT_EMAIL and we delete your server record within 30 days.

## Children
The app is for adults (18+) and is not directed at children.

## Changes
Any change will be posted on this page with the update date.
