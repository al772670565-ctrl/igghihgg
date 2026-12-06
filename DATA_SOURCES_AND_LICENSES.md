# المصادر القرآنية والتراخيص — DATA SOURCES AND LICENSES

يوثق هذا الملف جميع المصادر القرآنية، والخطوط، وكتب التفسير ومعاني الكلمات، ونموذج التعرف الصوتي المدمجة أو المدعومة في تطبيق **مشكاة (Mishkah)**.

## ١. نصوص القرآن الكريم وتخطيط المصحف المدني (٦٠٤ صفحات، ١٥ سطرًا)

| المكوّن | المصدر | التفاصيل والتوثيق |
|---|---|---|
| **تخطيط المصحف العثماني والسطور** | مجمع الملك فهد لطباعة المصحف الشريف (KFGQPC) / Quran.com QPC Hafs Word-by-Word Layout | ٦٠٤ صفحات، ١٥ سطرًا، ١١٤ سورة، ٦,٢٣٦ آية، ٨٣,٦٦٥ كلمة مخزنة محليًا في `mishkah_quran.db` (`surahs`, `ayahs`, `mushaf_words`). |
| **نصوص البحث القرآني** | `quran-simple-clean` + الرسم العثماني المطبع | مدمج في جدول `ayah_search_index` داخل `mishkah_quran.db` لتسريع البحث المحلي بالتشكيل ودون تشكيل وبالرسم العثماني. |
| **خط المصحف العثماني** | `KFGQPC Uthmanic Script HAFS` (`uthmanic_hafs_v20.ttf`) | مصدر الخط العثماني المعتمد للعرض القرآني في `app/src/main/res/font/`. |
| **مخطوطات عناوين السور** | `sura_names.ttf` (`quran-android` / KFGQPC calligraphy ligatures) | خط مخطوطات السور الكاملة في `app/src/main/res/font/sura_names.ttf`. |
| **زخرفة البسملة** | `ic_bismillah.xml` (مستورد من أصل متجه مرخص مفتوح المصدر) | في `app/src/main/res/drawable/ic_bismillah.xml`، يتكيف لونه مع المظهر الفاتح والداكن. |

## ٢. التفسير ومعاني الكلمات

| المكوّن | المصدر | الترخيص والإسناد |
|---|---|---|
| **التفسير الميسر** | مجمع الملك فهد لطباعة المصحف الشريف (عبر قاعدة `mishkah_quran.db`) | منسوب بوضوح داخل شاشة التفسير وقاعدة البيانات. |
| **تفسير السعدي** | تيسير الكريم الرحمن — الشيخ عبد الرحمن السعدي (`tafsir.net` / `quran.com`) | مدمج محليًا بالكامل للعمل دون إنترنت (١٢,٤١٣ مدخل تفسيري). |
| **معاني الكلمات** | كتاب **السراج في بيان غريب القرآن** — د. محمد بن عبد العزيز الخضيري (`Muhammad95959/Tafsir-Kalimat-DB`) | ٦,١٠٧ مدخلًا مدمجًا محليًا في جدول `word_meanings`، مع إظهار اسم الكتاب والمؤلف داخل نافذة معاني الكلمات وقسم «حول التطبيق». |

## ٣. التعرف الصوتي القرآني دون إنترنت (Offline Quran ASR)

| المكوّن | المصدر | الترخيص والتحقق |
|---|---|---|
| **نموذج التعرف الصوتي** | `Abdou/quran-asr-small` (`model.int8.onnx`, Zipformer-CTC int8, 36,081,762 bytes) | **MIT License** — يتم تنزيله في الخلفية عبر WorkManager من Hugging Face مع التحقق الإلزامي من بصمة `SHA-256`: `88f9df290d57b8890275d79187b77515aeeb12626a42bc76cbd0f8bfcaff00f0`. |
| **الرموز وقاموس الإملاء العثماني** | `tokens.txt` (180 bytes) و`spelling.json` (2,111 مطابقة) من `Abdou/quran-asr-small` | **MIT License** — مدمجة محليًا في `app/src/main/assets/asr/`. |
| **محرك الاستدلال المحلي** | **Sherpa-ONNX** (`sherpa-onnx-2.0.3.aar`) | **Apache-2.0 License** — متضمن في `app/libs/sherpa-onnx-2.0.3.aar` مع المكتبات الأصيلة (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`). |

## ٤. التلاوات الصوتية (Audio Reciters)

تُبث وتُحمل التلاوات عند طلب المستخدم من خدمة الاستضافة الرسمية للقرآن (`verses.quran.foundation`) للقراء:
- مشاري بن راشد العفاسي (`Alafasy/mp3`)
- محمود خليل الحصري (`Husary/mp3`)
- عبد الباسط عبد الصمد (`AbdulBaset/Murattal/mp3`)
- محمد صديق المنشاوي (`Minshawi/Murattal/mp3`)

## ٥. المكتبات البرمجية الرئيسية

- **Jetpack Compose / Material 3 / Navigation Compose / Room / DataStore / WorkManager / Media3 (ExoPlayer & MediaSession)**: Apache-2.0.
- **OkHttp / Kotlin Coroutines / Kotlinx Serialization**: Apache-2.0.
- **Robolectric / JUnit**: MIT / EPL-1.0.
