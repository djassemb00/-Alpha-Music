# Alpha Music 🎵

تطبيق أندرويد لتشغيل الموسيقى — يدعم الملفات المحلية على الجهاز والبث عبر الإنترنت (الراديو).
Android music player built with Kotlin & Jetpack Compose.

## المميزات / Features

- **الأغاني المحلية**: يفحص ملفات الموسيقى (MP3…) على الجهاز عبر MediaStore ويعرضها مع الأغلفة والفنان والألبوم والمدة.
- **الراديو عبر الإنترنت**: محطات مدمجة جاهزة (SomaFM) + إمكانية إضافة روابط بث مخصصة.
- **المفضلة**: احفظ أي أغنية بضغطة على القلب.
- **قوائم تشغيل**: إنشاء/حذف قوائم، إضافة الأغاني إليها، تشغيلها بترتيب أو عشوائي.
- **بحث** في الأغاني بالاسم أو الفنان أو الألبوم.
- **شاشة تشغيل كاملة**: ألبوم كبير، شريط تقدم، عشوائي/تكرار (كل/واحدة)، مفضلة، **مؤقت نوم**.
- **التشغيل في الخلفية**: إشعار تحكم بالموسيقى (Media3 MediaSessionService).
- **أزرار السماعة/بلوتوث**: تشغيل/إيقاف/التالي/السابق من السماعات الخارجية مدعومة تلقائياً.
- **واجهة عربية وإنجليزية** تتبع لغة الجهاز مع دعم RTL.
- **وضع فاتح وداكن** يتبع إعدادات النظام.

## التقنيات / Tech stack

| الطبقة | التقنية |
|---|---|
| اللغة | Kotlin 2.0 |
| الواجهة | Jetpack Compose + Material 3 |
| التشغيل | Media3 (ExoPlayer + MediaSessionService) |
| البيانات | Room (المفضلة، القوائم، المحطات) + MediaStore |
| التنقل | Navigation Compose |
| الأغلفة | Coil |
| البناء | Gradle 8.9 + AGP 8.7.3 (JDK 17) |

## بناء المشروع / Build

المتطلبات: [Android Studio](https://developer.android.com/studio) (Ladybug أو أحدث) و JDK 17.

```bash
# فتح المشروع في Android Studio ثم Run ▶
# أو من الطرفية:
./gradlew assembleDebug        # نسخة تجريبية
./gradlew installDebug         # تثبيت على جهاز/محاكي متصل
```

الملف الناتج: `app/build/outputs/apk/debug/app-debug.apk`
`minSdk = 26` (أندرويد 8.0 فأحدث)، `targetSdk = 35`.

## الأذونات / Permissions

| الإذن | السبب |
|---|---|
| `READ_MEDIA_AUDIO` / `READ_EXTERNAL_STORAGE` | قراءة ملفات الموسيقى المحلية |
| `POST_NOTIFICATIONS` | إظهار إشعار التحكم بالموسيقى |
| `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | التشغيل في الخلفية |
| `INTERNET` | بث الراديو عبر الإنترنت |

## بنية المشروع / Project structure

```
app/src/main/java/com/djassemb00/alphamusic/
├── AlphaMusicApp.kt          # نقطة الدخول + حاوية الاعتماديات
├── MainActivity.kt           # التنقل + شريط التحكم السفلي
├── di/AppContainer.kt        # حقن الاعتماديات اليدوي
├── data/
│   ├── db/                   # Room: المفضلة، القوائم، المحطات
│   ├── model/                # نماذج Song / Stream + التحويلات
│   └── repository/           # MediaStore + مستودعات Room
├── playback/
│   ├── PlaybackService.kt    # خدمة Media3 (إشعار + خلفية + أزرار السماعة)
│   └── PlayerController.kt   # الجسر بين الواجهة والمشغّل
├── viewmodel/                # LibraryViewModel / PlayerViewModel
└── ui/
    ├── screens/              # الأغاني، الراديو، المفضلة، القوائم، التشغيل
    ├── components/           # صفوف الأغاني، MiniPlayer، الحوارات
    └── theme/                # الألوان والخطوط
```

## ملاحظات

- روابط الراديو المدمجة من **SomaFM** (استخدام شخصي) ويمكن حذفها أو استبدالها بمحطاتك.
- المشروع تم التحقق من سلامة بنائه (صياغة Kotlin، XML، مراجع الموارد) لكن **لم يُجمَّع APK داخل هذه البيئة** لعدم توفر Android SDK — افتحه في Android Studio للبناء النهائي.
