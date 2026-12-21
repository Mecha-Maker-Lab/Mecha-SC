# واجهة الخادم (API v1)

الخادم دالة Firebase واحدة باسم `api` (الجيل الثاني، المنطقة `me-central2` — الدمام).
عنوانها هو قيمة `SC_SERVER_URL` في التطبيق، مثل `https://me-central2-<project>.cloudfunctions.net/api`.

## المصادقة (كل طلبات POST)

| Header | القيمة |
|---|---|
| `Authorization` | `Bearer <Firebase ID token>` (دخول مجهول) |
| `X-Firebase-AppCheck` | رمز App Check (Play Integrity) |
| `X-Install-Id` | معرّف التثبيت العشوائي (8–64 من الحروف والأرقام و`-`). يُربط بأول مستخدم يرسله، ويُنقل فقط لمستخدم سجّل بحساب Google (لا لمجهول) |

الأخطاء ترجع دائمًا بالشكل `{"error":"<code>"}` ومعها `Cache-Control: no-store`.

## الغلاف الموقَّع

```json
{"envelope": {"payload": "<base64url JSON بلا حشو>", "sig": "<base64url Ed25519 على بايتات الحمولة>"}}
```

يتحقق التطبيق من الغلاف بالمفتاح العام المضمَّن (`SC_ENTITLEMENT_PUBLIC_KEY`، وهو 32 بايت بترميز base64).
بعدها يتأكد من `kind` ومن `installId`.

## المسارات

| المسار | الجسم | الرد |
|---|---|---|
| `POST /v1/entitlement` | — | غلاف `kind:"entitlement"`: `tier`, `expiresAt`, `adFreeUntil`, `extraSlots`, `balance` |
| `POST /v1/lease` | — | غلاف `kind:"lease"`: `leaseId`, `allowance`, `issuedAt`, `expiresAt`, `unlimited`, `dailyCap` |
| `POST /v1/lease/reconcile` | `{"spends":[{"runId","leaseId"}]}` (حتى 200) | `{"accepted":["runId", ...]}` |
| `POST /v1/purchases/verify` | `{"productId","purchaseToken"}` | غلاف الاستحقاق بعد التحديث |
| `POST /v1/config` | — | غلاف `kind:"config"` بالقيم البعيدة |
| `GET /v1/rewards/ssv` | استدعاء AdMob SSV | `{"granted":true/false}`، أو 400 للتوقيع غير الصالح |

## قواعد الرموز

- **المنحة اليومية:** 20 للمجاني، و40 لأي اشتراك. تتجدد بيوم UTC.
- **Advanced:** 1000 رمز كل 30 يومًا.
- **Pro:** إيجار بلا حد، مع حد يومي عادل هو `proDailyCap` (2000).
- **الإيجار:** يأخذ من المنحة أولًا، ثم من الرصيد بحد أقصى `leaseMaxFromBalance` (1000).
  - مدته 24 ساعة.
  - طلب إيجار جديد يغلق القديم ويعيد غير المصروف منه.
- **التسوية:** كل `runId` يُحتسب مرة واحدة، وإعادة الإرسال آمنة.
  - إذا جاء صرف متأخر على إيجار مغلق، يُخصم من الرصيد.
- **المكافآت:** `custom_data` هي `AD_FREE_HOUR` أو `TOKENS_30` أو `AUTOMATION_SLOT`.
  - `user_id` هو معرّف التثبيت.
  - كل `transaction_id` يُحتسب مرة واحدة.
  - الحد 10 مكافآت يوميًا.
- **حزم الرموز:** `sc_tokens_500`، `sc_tokens_2000`، `sc_tokens_10000`.
  - كل رمز شراء يُحتسب مرة واحدة، ولا ينتقل لمستخدم آخر.
- **الاشتراكات:** `sc_basic`، `sc_advanced`، `sc_pro`.
  - الاشتراك يتبع آخر مستخدم تحقّق منه، فالاستعادة على هاتف جديد تنقله.
- **RTDN (الموضوع `play-rtdn`):**
  - الإشعارات تحدّث تاريخ الانتهاء.
  - السحب (12) يلغي الاشتراك فورًا.
  - الاسترداد يخصم الحزمة أو يلغي الاشتراك.

## رموز الأخطاء

`app_check_failed`, `unauthenticated`, `invalid_install`, `install_conflict`, `rate_limited`, `invalid_request`,
`unknown_product`, `purchase_invalid`, `purchase_pending`, `purchase_owned_elsewhere`, `subscription_inactive`,
`not_found`, `invalid_signature`, `internal`.

## البيانات (Firestore)

قواعد Firestore ترفض كل وصول من العملاء، والكتابة عبر Admin SDK فقط. المجموعات:

- **دائمة:** `users`, `installs`, `purchases` (المفتاح بصمة SHA-256 للرمز، لا الرمز نفسه), `config/app`.
- **مؤقتة:** `leases`, `spends`, `rewards`, `ratelimits`. لكل منها حقل `expireAt` لسياسة TTL.
