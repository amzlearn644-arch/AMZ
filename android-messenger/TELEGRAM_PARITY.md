# AMZ Messenger — قابلیت‌ها و وضعیت تکمیل

این سند بین «پیاده‌سازی شده»، «نیازمند تنظیمات بیرونی/تکمیل بیشتر» و «هنوز پیاده‌سازی نشده» تفاوت می‌گذارد. وجود زیرساخت یا یک دکمه به‌تنهایی به معنی تکمیل کامل نیست.

## هسته پیام‌رسان
- [x] چت خصوصی، گروه و کانال
- [x] پیام متنی، فایل، تصویر، GIF، ویدئو و پیام صوتی
- [x] پاسخ، فوروارد، ویرایش، حذف، واکنش، سنجاق و ذخیره
- [x] پیش‌نویس تفکیک‌شده برای هر گفتگو
- [x] رسید خواندن، وضعیت تایپ، حضور آنلاین و چنددستگاهی
- [x] بازیابی نشست ذخیره‌شده و وضعیت اتصال
- [x] صف خروجی پایدار، UUID ثابت و جلوگیری از درج تکراری
- [x] تلاش مجدد پس‌زمینه با WorkManager
- [x] کش آفلاین AES-256-GCM برای ۲۵۰ پیام آخر هر گفتگو با کلید Android Keystore
- [x] زمان‌بندی پیام متنی سمت سرور و فهرست/لغو از رابط کاربری
- [x] ارسال هنگام آنلاین‌شدن مخاطب در چت خصوصی
- [x] ارسال بی‌صدا و جلوگیری از Push برای پیام بی‌صدا
- [x] نظرسنجی، آزمون و مخفی‌سازی جواب/نتیجه آزمون تا زمان رأی‌دادن
- [x] محدودیت نرخ ارسال و جلوگیری از پیام در چت خصوصی مسدودشده

## فایل و رسانه
- [x] صف ارسال فایل در پس‌زمینه، تاریخچه، لغو و تلاش مجدد
- [x] تاریخچه دانلود، پیشرفت دانلود و لغو با Android DownloadManager
- [x] دانلود تصویر، ویدئو، صوت و فایل
- [x] فشرده‌سازی/تغییر اندازه تصویر قبل از آپلود
- [x] نمایش GIF متحرک و ارسال استیکرهای پایه
- [x] آپلود TUS قابل ادامه با مکث/ادامه واقعی، شمارنده دقیق بایت و کش رمزنگاری‌شدهٔ Android Keystore
- [ ] ویرایشگر کامل تصویر/ویدئو (برش، نشانه‌گذاری، فیلتر و تدوین)
- [ ] بسته‌های قابل‌جست‌وجوی استیکر و GIF شخص ثالث
- [x] پخش‌کننده ویدئوی درون‌برنامه‌ای و Picture-in-Picture اندروید

## اعلان و مخاطبین
- [x] توکن FCM دستگاه و تنظیمات اعلان خصوصی/گروه/کانال
- [x] Edge Function ارسال Push و فیلتر پیام بی‌صدا/تنظیمات پیش‌نمایش
- [ ] Push واقعی تا زمان افزودن Firebase app config و سه Secret سرور فعال نمی‌شود
- [x] همگام‌سازی اختیاری مخاطبین با رضایت و تطبیق فقط شماره‌های تأییدشده
- [ ] مخاطبانی که شماره تأییدشده ندارند از طریق دفترچه تلفن قابل کشف نیستند

## امنیت و حریم خصوصی
- [x] قفل برنامه با PIN و زیست‌سنجی
- [x] TOTP دومرحله‌ای با Supabase Auth
- [x] ثبت دستگاه‌ها، مشاهده و لغو دسترسی در سطح AMZ و بررسی دوره‌ای
- [x] کنترل نرخ پیام و گزارش هرزنامه
- [x] حذف زمان‌دار پیام و صف پاک‌سازی فایل‌های منقضی‌شده در Storage
- [x] محدودسازی Storage و دسترسی استوری با سیاست‌های دیتابیس
- [ ] رمزنگاری سرتاسری ممیزی‌شده و مدیریت کلید چنددستگاهی
- [ ] تأیید اثرانگشت کلید، بازیابی امن E2EE و ممیزی مستقل
- [ ] لغو توکن Refresh خود Supabase برای هر دستگاه به‌صورت مستقل
- [x] ثبت عامل دوم TOTP به‌عنوان پشتیبان و انتخاب عامل در صفحه ورود
- [ ] کدهای یک‌بارمصرف بازیابی اختصاصی
- [ ] ممیزی جامع RLS/Storage و تست نفوذ بین حساب‌ها

**محدودیت امنیتی مهم:** پیام‌های چت در این نسخه E2EE نیستند؛ HTTPS و RLS جایگزین رمزنگاری سرتاسری نیستند. قفل برنامه نیز کل پایگاه داده و صف خروجی را رمزگذاری نمی‌کند.

## گروه‌ها و کانال‌ها
- [x] موضوعات گروه برای متن، استیکر، فایل/رسانه، پیام صوتی و نظرسنجی/آزمون
- [x] نقش مدیر و مجوزهای دقیق مدیریت اعضا، موضوعات، دعوت و اطلاعات
- [x] گزارش ممیزی عملیات مدیریتی
- [x] لینک دعوت با تأیید عضویت و فهرست/تأیید/رد درخواست‌ها
- [x] آمار پایه کانال: اعضا، پیام‌ها، رسیدها، خوانندگان یکتا و فعالیت ۷ روزه
- [x] چند پیام سنجاق‌شده و تنظیمات مدیریت موجود
- [ ] زمان‌بندی انتشار پیشرفته و آمار تحلیلی کامل
- [ ] اتصال زمان‌بندی پیام‌ها و سایر انواع پیام پشتیبانی‌نشده به موضوعات گروه

## تجربه کاربری
- [x] پوشه‌های گفتگوی سفارشی بر اساس نوع گفتگو
- [x] استوری با مخاطب‌های مجاز، فهرست دوستان نزدیک و پاسخ
- [x] شمارنده خوانده‌نشده برای پوشه‌های استاندارد و سفارشی
- [ ] عملیات گروهی کامل برای گفتگوها
- [x] ذخیره ماندگار انتخاب تم روشن/تاریک
- [ ] تم‌های رنگی قابل‌تنظیم، اندازه متن و ابزارهای دسترس‌پذیری کامل

## تماس‌ها
- خارج از محدوده این نسخه طبق درخواست کاربر؛ هیچ تماس صوتی، تصویری یا گروهی اضافه نشده است.

## اعتبارسنجی فعلی
- [x] اجرای Gradle unit-test task با موفقیت؛ سه تست JUnit شمارندهٔ پوشه‌ها سبز
- [x] ساخت Debug APK با موفقیت
- [x] تولید AMZ.apk و بارگذاری Artifact در اجرای موفق GitHub Actions شمارهٔ 345 (SHA-256: a743fa7daccc663b4db1114a367b2b4b1d8c0ed4000f6328eb0770ff49aa8aed)
- [ ] تست پذیرش واقعی با دو حساب/دو گوشی، قطع و وصل شبکه و اجرای پس‌زمینه
- [ ] تست امنیتی کامل بین کاربران و گفتگوها
- [ ] Release APK امضاشده برای انتشار عمومی

## تنظیمات بیرونی لازم
- FCM: مقدارهای Firebase در gradle.properties محلی و Secretهای FCM_PROJECT_ID، FCM_CLIENT_EMAIL و FCM_PRIVATE_KEY در Supabase لازم‌اند.
- E2EE: پیش از ادعای رمزنگاری سرتاسری، پیاده‌سازی پروتکل استاندارد و ممیزی مستقل لازم است.

## Direct upstream code integration — 2027-01-01

- [x] Imported upstream `ButtonBounce.java` from Telegram Android revision `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7` into `app/src/main/java/org/telegram/ui/Components/`.
- [x] Imported its upstream dependency `CubicBezierInterpolator.java` into the same package.
- [x] Wrapped the actual Telegram bounce animator in `TelegramBounceIconButton.kt` and connected it to the main menu, search and compose ActionBar actions.
- [x] Kept action callbacks and all account/chat data operations on the existing Supabase-backed repositories.
- [x] CI compile/unit-test gate passed in workflow `53190678812` (Android build/tests + backend validation).
- [ ] Device visual/interaction comparison against the pinned Telegram Android client (not yet performed).
- [ ] Next port: larger native RecyclerView/dialog-list cluster and Supabase `ConversationItem` mapper.

This is the first direct upstream runtime code integration. It is not a full Telegram ActionBar or DialogCell port.
## Dialogs list native pipeline — 2027-01-01

- [x] Main Chats tab moved from `LazyColumn` to AndroidX `RecyclerView`.
- [x] `ListAdapter` + `DiffUtil` stable conversation identity keyed by Supabase conversation ID.
- [x] ComposeView holders preserve existing `TelegramDialogCell` presentation and current Supabase callbacks.
- [x] Folder strip, stories rail, loading/empty states and long-press selection retained.
- [x] Added a focused adaptation of Telegram `RecyclerItemsEnterAnimator` for staggered row entrance.
- [x] Added unit tests for list diff identity/content behavior.
- [ ] CI build/unit-test gate for this exact commit.
- [ ] Device tests for fast scroll, selection, rotation, RTL and accessibility.
- [ ] Next: port a larger cohesive native dialog-cell/view cluster, separating Telegram model dependencies.
## Native dialog-cell slice — 2027-01-01

- [x] Conversation rows now use a native Android `TelegramDialogCellView` inside RecyclerView ViewHolders.
- [x] Native avatar image loading uses the existing Coil singleton and Supabase signed URLs.
- [x] Native title/preview/time/unread/verified/muted/selection UI and click/long-click actions wired.
- [x] Delivery ticks remain live through `MessageStatusStore` listener callbacks.
- [x] Selection and theme changes rebind native visible rows.
- [ ] CI build/unit-test gate for this exact commit.
- [ ] Physical-device comparison, TalkBack, RTL and rapid-scroll checks.

Note: upstream `DialogCell.java` itself is not copied because it is coupled to Telegram's internal messaging stack. This is a native Rozhinagram adaptation of its reusable cell structure.