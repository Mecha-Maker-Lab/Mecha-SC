# سياسة الخصوصية — Mecha 0

آخر تحديث: 21 ديسمبر 2026 · الناشر: MMLab (Mecha Maker Lab) · التواصل: osam4hyazea@gmail.com

## ما الذي يفعله التطبيق
Mecha 0 يتحكم بتطبيقات هاتفك وبيتك الذكي وتلفازك وكمبيوترك بالأزرار والصوت والحركة، ويشغّل أتمتة («إذا حدث هذا فافعل ذاك») على هاتفك، مع ميكا: مساعد بالصوت والكتابة. التطبيق للبالغين (18+).

## ما يبقى على هاتفك فقط
| البيانات | لماذا |
|---|---|
| الإعدادات، ربط الأزرار، الأتمتة، سجل التشغيل (30 يومًا)، إحصاءات الأوامر | تشغيل التطبيق وتذكّر اختياراتك |
| كلمات مرور الأجهزة ورموزها (Hue، Home Assistant، MQTT، التلفاز…) | الاتصال بأجهزتك؛ **مشفّرة** بـ Tink ومفتاح Android Keystore، ولا تدخل النسخ الاحتياطي ولا المزامنة ولا ملفات المشاركة |
| الكلام الذي تقوله لميكا | يُحوَّل إلى نص بخدمة التعرّف على الكلام في هاتفك ولا نحفظه. نستخدم التعرّف على الجهاز أولًا؛ وإن لم تتوفر لغتك فيه تستخدم خدمة هاتفك (مثل خدمة Google) الإنترنت، ويخبرك ميكا بذلك |
| الكاميرا الأمامية (التحكم بالرأس والعين، إن فعّلته) | تُحلَّل الصور على الهاتف لمعرفة اتجاه الرأس وإغماض العينين فقط، ولا تُحفظ ولا تُرسل |
| الميكروفون لكلمة التنبيه «ميكا» (مطفأة افتراضيًا) | يُحلَّل الصوت على الهاتف ولا يُحفظ؛ تبقى بصمة صوت صغيرة من تسجيلاتك الثلاثة على الهاتف خارج النسخ الاحتياطي |
| سجل الأعطال المحلي (اسم الخطأ وسطور الشيفرة فقط) | إصلاح الأعطال؛ لا يُرسل إلا إن أرفقته بنفسك في رسالة بريد |

## ما يصل إلى خدماتنا وخدمات Google
| البيانات | لماذا | أين |
|---|---|---|
| معرّف مجهول لكل تثبيت (Firebase Authentication)، والرصيد، وإيصالات الشراء، وأذونات الاستخدام دون اتصال، وسجلات المكافآت | التحقق من المشتريات والرصيد على الخادم | Firebase (Firestore وCloud Functions) في المنطقة me-central2، والسجلات المؤقتة تُحذف تلقائيًا خلال 90 يومًا |
| نتيجة سلامة التطبيق والجهاز (Play Integrity / App Check) | منع العبث بالمشتريات والمكافآت | Google وخادمنا |
| رموز الدخول إلى SmartThings أو Tuya (إن ربطتها) | التحكم بأجهزتك عبر خدماتها السحابية؛ **مشفّرة** على الخادم ومرتبطة بمعرّفك المجهول | Firebase؛ تُحذف عند إلغاء الربط |
| حساب Google (اختياري) | ربط الرصيد بحسابك ليبقى بعد إعادة التثبيت، ومزامنة Drive | Google |
| نسخة الأتمتة والإعدادات والأوضاع وقائمة الأجهزة (بلا كلمات مرور أو رموز) | المزامنة الاختيارية بين هواتفك | مجلد التطبيق الخاص في Google Drive لحسابك أنت |
| تقارير الأعطال (نوع الخطأ، سطور الشيفرة، طراز الجهاز وإصدار النظام) | إصلاح الأعطال | Firebase Crashlytics (يمكن إيقافها من الإعدادات) |
| أسماء الميزات والشاشات المستخدمة، دون أي محتوى | تحسين التطبيق | Firebase Analytics (يمكن إيقافها من الإعدادات) |

## خدمة إمكانية الوصول
نستخدم واجهة AccessibilityService لتنفيذ التمرير أو اللمسة أو الزر الذي طلبته داخل التطبيق الظاهر، ولمعرفة **اسم** ذلك التطبيق، ولاستقبال أزرار أجهزة Bluetooth وأزرار الصوت، ولرسم فقاعة ميكا إن فعّلتها. **لا نقرأ محتوى الشاشة ولا ما تكتبه، ولا نحفظ أو نرسل أي بيانات من هذه الخدمة.** البيت الذكي والأتمتة والتلفاز وميكا تعمل بدونها.

## الأذونات الأخرى
- **الإشعارات** (مشغّل «إشعار من تطبيق»): نقرأ اسم التطبيق الذي أرسل الإشعار فقط، لا نصّه.
- **حالة الهاتف** (مشغّل «مكالمة واردة»): نعرف أن الهاتف يرنّ فقط، لا الرقم.
- **الموقع الدقيق**: يطلبه Android لقراءة اسم شبكة Wi-Fi أو للبحث عن أجهزة Bluetooth القريبة، ويُطلب فقط عند إنشاء مشغّل يحتاجه. لا نجمع موقعك ولا نحفظه، ولا نطلب الموقع في الخلفية. الشروق والغروب يعتمدان على مدينة تختارها يدويًا.
- **الشبكة المحلية وBluetooth والأشعة تحت الحمراء وNFC**: للتواصل مع أجهزتك مباشرة. اتصالات HTTP غير المشفّرة مسموحة فقط لعناوين شبكتك المحلية.
- **الظهور فوق التطبيقات**: لفقاعة ميكا فقط حين تكون خدمة إمكانية الوصول متوقفة.

## الإعلانات
التطبيق مجاني ويعتمد على إعلانات Google AdMob: استراحة إعلانية كل 25 أمرًا (تبدأ من الجلسة الثانية) تُعرض داخل شاشة Mecha 0 وحدها ثم تعود إلى تطبيقك، وإعلان بعد حفظ أتمتة جديدة، وإعلانات بمكافأة اختيارية. قد تستخدم AdMob معرّف الإعلانات وبيانات الجهاز وفق [سياسة Google](https://policies.google.com/technologies/ads). نطلب موافقتك أولًا حيث يلزم القانون (UMP)، ويمكنك تغيير خيارات الخصوصية الإعلانية من الإعدادات. لا إعلانات في الاشتراكات ولا على Android TV.

## المشتريات
باقات الرصيد والاشتراكات تتم عبر Google Play. نستلم إيصال الشراء للتحقق منه على خادمنا فقط، ولا نرى بيانات الدفع.

## ما لا نفعله
لا نبيع بياناتك، ولا نجمع جهات الاتصال أو الصور أو الرسائل أو موقعك، ولا نسجّل الصوت أو الصورة، ولا نربط بيانات التحليلات بهويتك.

## الأمان والاحتفاظ والحذف
كل الاتصالات بالإنترنت مشفّرة (HTTPS). لحذف بياناتك: الإعدادات ← «امسح بياناتي» (من الهاتف، ومن Drive إن اخترت)، أو أزل التطبيق. لحذف بيانات الخادم أو Crashlytics أو Analytics المرتبطة بتثبيتك راسلنا على osam4hyazea@gmail.com وننفّذ الطلب خلال 30 يومًا.

## الأطفال
التطبيق للبالغين (18+) ولا يستهدف الأطفال.

## التغييرات
سننشر أي تعديل على هذه الصفحة مع تاريخ التحديث.

---
# Privacy Policy — Mecha 0

Last updated: December 21, 2026 · Publisher: MMLab (Mecha Maker Lab) · Contact: osam4hyazea@gmail.com

## What the app does
Mecha 0 controls your phone apps, smart home, TV and computer with buttons, voice and motion, runs "if this, then that" automations on your phone, and includes Mika, a voice and text assistant. The app is for adults (18+).

## What stays on your phone only
| Data | Why |
|---|---|
| Settings, button mappings, automations, run history (30 days), command statistics | To run the app and remember your choices |
| Device passwords and tokens (Hue, Home Assistant, MQTT, TVs…) | To reach your devices; **encrypted** with Tink and an Android Keystore key, never included in backups, sync or shared files |
| What you say to Mika | Turned into text by your phone's speech recognition; we do not store it. On-device recognition is used first; if your language is not available there, your phone's speech service (such as Google's) may use the internet, and Mika tells you so |
| The front camera (head and eye control, if you turn it on) | Frames are analyzed on the phone for head direction and eye closure only, never saved or sent |
| The microphone for the "Mika" wake word (off by default) | Sound is analyzed on the phone and never saved; a small voice pattern from your three recordings stays on the phone, outside backups |
| The local crash log (error name and code lines only) | To fix crashes; sent only if you attach it to an email yourself |

## What reaches our services and Google's
| Data | Why | Where |
|---|---|---|
| An anonymous ID per install (Firebase Authentication), balance, purchase receipts, offline allowances and reward records | To verify purchases and balance on the server | Firebase (Firestore and Cloud Functions) in region me-central2; temporary records are deleted automatically within 90 days |
| App and device integrity verdicts (Play Integrity / App Check) | To stop tampering with purchases and rewards | Google and our server |
| SmartThings or Tuya sign-in tokens (if you link them) | To control your devices through their clouds; **encrypted** on the server and tied to your anonymous ID | Firebase; deleted when you unlink |
| Your Google account (optional) | To keep your balance after reinstalling, and for Drive sync | Google |
| A copy of automations, settings, modes and the device list (no passwords or tokens) | Optional sync between your phones | The app's private folder in your own Google Drive |
| Crash reports (error type, code lines, device model and OS version) | To fix crashes | Firebase Crashlytics (can be turned off in Settings) |
| Names of features and screens used, never content | To improve the app | Firebase Analytics (can be turned off in Settings) |

## Accessibility service
We use the AccessibilityService API to perform the swipe, tap or button you asked for inside the app in front, to know the **name** of that app, to receive Bluetooth and volume button presses, and to draw the Mika bubble if you turn it on. **We do not read screen content or what you type, and we do not store or send any data from this service.** Smart home, automations, TVs and Mika work without it.

## Other permissions
- **Notifications** ("notification from an app" trigger): we read only the name of the app that posted it, not its text.
- **Phone state** ("incoming call" trigger): we only learn that the phone is ringing, not the number.
- **Precise location**: Android requires it to read the Wi-Fi network name or to scan for nearby Bluetooth devices. We ask only when you create a trigger that needs it. We never collect or store your location and never ask for background location. Sunrise and sunset use a city you pick manually.
- **Local network, Bluetooth, infrared and NFC**: to talk to your devices directly. Unencrypted HTTP is allowed only to addresses on your home network.
- **Display over other apps**: only for the Mika bubble when the accessibility service is off.

## Ads
The app is free and funded by Google AdMob ads: an ad break every 25 commands (starting from your second session) shown only inside Mecha 0's own screen before you return to your app, an ad after saving a new automation, and optional rewarded ads. AdMob may use the advertising ID and device data under [Google's policy](https://policies.google.com/technologies/ads). We ask for your consent first where the law requires it (UMP), and you can change ad privacy choices in Settings. No ads with a subscription or on Android TV.

## Purchases
Token packs and subscriptions go through Google Play. We receive the purchase receipt only to verify it on our server; we never see payment details.

## What we don't do
We do not sell your data, collect contacts, photos, messages or your location, record audio or images, or link analytics to your identity.

## Security, retention and deletion
All internet connections are encrypted (HTTPS). To delete your data: Settings → "Clear my data" (phone, and Drive if you choose), or uninstall the app. To delete server, Crashlytics or Analytics data tied to your install, email osam4hyazea@gmail.com and we will act within 30 days.

## Children
The app is for adults (18+) and is not directed at children.

## Changes
We will post any change on this page with the update date.
