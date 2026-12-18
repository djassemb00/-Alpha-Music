# Alpha Music 🎵

تطبيق أندرويد لتشغيل الموسيقى — ملفات محلية + كتالوج Audius المباشر + راديو الإنترنت،
بواجهة Compose عربية RTL أصلي.  
An Android music player built with Kotlin & Jetpack Compose — local files, the
Audius online catalog, and internet radio in one Arabic-first, RTL-native UI.

## 📥 التحميل / Download

| الإصدار | الرابط |
|---|---|
| مستقر (Release) | [AlphaMusic.apk](https://github.com/djassemb00/-Alpha-Music/releases/download/latest/AlphaMusic.apk) |
| تطوير (Debug) | [AlphaMusic-debug.apk](https://github.com/djassemb00/-Alpha-Music/releases/download/latest-debug/AlphaMusic-debug.apk) |

كل جولة جديدة تحدّث نفس الروابط تلقائيًا (CI عبر GitHub Actions).

📚 **دليل الاستخدام الشامل:** [docs/USER_GUIDE.md](docs/USER_GUIDE.md) — كل المزايا شرحًا خطوة بخطوة (تشغيل، قوائم، كلمات، Jam، البث، النسخ الاحتياطي…) · **Full user guide** (Arabic).

## ✨ المميزات / Features

**المكتبة والمكتبة السحابية**
- أغاني محلية عبر MediaStore: بحث، فلاتر مزاج، ترتيب، ألبومات/فنانون/مجلدات، تكرارات متقدمة.
- أغاني مباشرة عبر Audius: بحث + رائج + تشغيل بلا تسجيل أو مفاتيح.
- راديو إنترنت: محطات مدمجة (SomaFM) + محطات مخصصة (**https** فقط).
- تنزيلات للمباشر مع سقف وحالة وضع عدم الاتصال + استيراد/تصدير M3U.

**التشغيل والصوت**
- مشغّل خلفي بإشعار تحكم (Media3 MediaSessionService)، طابور قابل للسحب، crossfade، gapless.
- محرّك DSP مخصص: EQ عشر نطاقات +10 قوالب + limiter + توسيع ستيريو (يعمل على كل الأجهزة).
- ReplayGain تلقائي (MP3/FLAC) + pre-amp يدوي −6…+6dB.
- مؤقّت نوم، منبه استيقاظ بالموسيقى، سرعة تشغيل، كلمات متزامنة (LRCLIB).

**الحسابات والمزامنة (Supabase)**
- حساب بريدي + مزامنة المفضلة ثنائية الاتجاه (مطابقة بعنوان+فنان عبر الأجهزة).
- قوائم تشغيل مشتركة: إنشاء، تصفّح، إضافة من قائمة أي أغنية.
- **Jam (استماع مشترك)**: جلسة حيّة — المضيف يدفع حالة التشغيل والمتابعون يطبّقونها.

**الاكتشاف والتخصيص**
- Daylist محلي: خلطات يومية حتمية حسب فترة اليوم.
- بودكاست: بحث iTunes + اشتراكات RSS.
- توصيات بأوزان الفنانين + أهداف مشابهة (Audius).
- تعرّف على الأغاني + محرّر وسوم كامل + بوابة تحليل تلقائي عبر Wi-Fi.

**التكامل**
- Android Auto (شجرة مكتبة كاملة)، Chromecast، Wear OS (تحكم من الودجت)، ودجت شاشة رئيسية، اختصارات أيقونة.
- تسجيل استماع: **ListenBrainz** و **Libre.fm** (مجاني، بلا مفتاح) — ≥50% أو4 دقائق.
- نسخ احتياطي كامل (مفضلات+قوائم+إعدادات)، مشاركة نص أغنية، ألوان ديناميكية + AMOLED + جدول ليلي.

**اللغات**: العربية (RTL أصلي) · English · Français · Tamazight — وكلها مدعومة في CI باختبارات.

## 🛠️ البناء / Build

```bash
./gradlew assembleDebug        # نسخة تطوير
./gradlew assembleRelease      # نسخة مستقرة (تحتاج keystore/ — انظر أدناه)
```

- **التوقيع (Release):** يقرأ `keystore/keystore.properties` + `keystore/release.p12`.
  الملفات موجودة محليًا للبناء فقط — **أُزيلت من المستودع ومن كل التاريخ** ولا تُرفع أبدًا.
  في CI تُستعاد من Secrets (`ALPHAMUSIC_KEYSTORE_B64`,
  `ALPHAMUSIC_KEYSTORE_PASSWORD`, `ALPHAMUSIC_KEY_ALIAS`, `ALPHAMUSIC_KEY_PASSWORD`)
  مع فحص صارم: يفشل البناء فورًا إذا غابت Secrets أو فُسِّد الملف
  (لا توقيع debug صامت أبدًا).
- لا مكتبات طرف ثالث للوسوم/الصوت: كل شيء خام (`HttpURLConnection` / `org.json` / Media3).

## 🔐 الخصوصية / Privacy

- لا حسابات إلزامية؛ الحساب اختياري لمزامنة المفضلة والقوائم المشتركة.
- بياناتك: تفضيلات محلية + (اختياريًا) صفوف مفضلة/قوائم/جلسات في Supabase بإدارة RLS لحسابك فقط.
- سجلات الاستماع تُرسل فقط عند تفعيل ListenBrainz/Libre.fm برمزك أنت.
- `allowBackup="false"` — الجلسات لا تخرج عبر النسخ الاحتياطي.
- [سياسة الخصوصية الكاملة](PRIVACY_POLICY.md).

## 📄 الرخصة / License

انظر [PRIVACY_POLICY.md](PRIVACY_POLICY.md) ومستودع المشروع.
