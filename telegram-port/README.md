

---

## نقشهٔ راه مهاجرت کل کلاینت روژیناگرام به سورس Telegram Android

**تصمیم محصول:** هدف از این مرحله، تبدیل تدریجی کلاینت اندروید روژیناگرام به یک کلاینت با ساختار و تجربهٔ کاربری مبتنی بر سورس رسمی Telegram Android است؛ انتقال فقط به صفحهٔ چت محدود نیست. کار به‌ترتیب و مرحله‌ای انجام می‌شود تا در هر مرحله برنامه قابل build و قابل بازگشت باشد.

**مرز معماری که فعلاً حفظ می‌شود:** هویت محصول Rozhinagram، شناسهٔ برنامه و انتشار مستقل، Supabase Auth/Database/Realtime/Storage، ثبت‌نام بدون پیامک با نام کاربری و شماره، و Pushy باقی می‌مانند. منظور از جایگزینی کلاینت، جایگزینی لایهٔ Android UI، navigation، rendererها و اجزای تعاملی با کد رسمی یا مشتق‌شدهٔ تلگرام است؛ نه اتصال برنامه به حساب‌ها، سرورها یا پروتکل MTProto تلگرام. هر تغییری در این مرز فقط با تصمیم صریح جداگانه مجاز است.

### اصول اجرای همهٔ مراحل

1. **اول بررسی، بعد انتقال:** قبل از هر مرحله، فایل‌ها و dependency graph متناظر در upstream قفل‌شده بررسی می‌شوند؛ از کپی یک کلاس بزرگ بدون وابستگی‌هایش خودداری می‌شود.
2. **انتقال واقعی، نه بازطراحی ظاهری:** تا جای ممکن فایل‌ها و زیرسیستم‌های رسمی Telegram Android منتقل یا با تغییرات مستند مشتق می‌شوند. اگر وابستگی به MTProto وجود دارد، فقط همان مرز با adapter روژیناگرام جایگزین می‌شود؛ اجزای UI دوباره از صفر با Compose تقلید نمی‌شوند مگر انتقال فنی ناممکن یا پرریسک باشد.
3. **یک زیرسیستم در هر مرحله:** هر مرحله باید قابل build و تست باشد و پیش از رفتن به مرحلهٔ بعد، معیار پذیرش آن پاس شود.
4. **بدون حذف قابلیت موجود:** قابلیت‌های تأییدشدهٔ روژیناگرام تا زمان برابری عملکردی در کلاینت جدید حفظ می‌شوند.
5. **ثبت منبع و مجوز:** برای هر فایل منتقل‌شده، مسیر upstream، commit، نوع تغییر (کپی/اقتباس/بازنویسی)، مجوز و انتساب در `THIRD_PARTY_NOTICES.md` ثبت می‌شود. الزامات GPL-2.0-or-later برای انتشار سورس متناظر رعایت می‌شود.
6. **گزارش دائمی:** بعد از هر commit، همین README با فایل‌ها، تصمیم‌ها، تست‌ها، نتیجهٔ CI و commit به‌روز می‌شود. وضعیت برنامه‌ریزی‌شده هرگز به‌عنوان قابلیت تکمیل‌شده نوشته نمی‌شود.
7. **دروازهٔ انتشار:** تا وقتی CI و تست دستگاه واقعی هر مرحله موفق نشده‌اند، APK آن مرحله آزمایشی است و جایگزین نسخهٔ پایدار نیست.

### ترتیب مهاجرت

| مرحله | زیرسیستم هدف از Telegram Android | کار مورد انتظار | شرط عبور |
|---|---|---|---|
| 0 | پایه و معماری کلاینت | تثبیت upstream، مجوزها، نسخه‌های Gradle/AGP، resource namespace، theme، DI و مرز adapterها؛ تهیهٔ فهرست وابستگی‌ها | build پایه تکرارپذیر، بدون تغییر backend و بدون ورود MTProto |
| 1 | Application shell و navigation | انتقال ساختار Activity، drawer/صفحهٔ اصلی، tabها، toolbar، navigation و lifecycle؛ اتصال به هویت Rozhinagram | جابه‌جایی بین صفحات، back stack، RTL و بازگشت از background بدون crash |
| 2 | Login / onboarding / profile | انتقال UI ورود، ثبت‌نام، بازیابی نشست، پروفایل و ویرایش حساب از ساختار تلگرام؛ جایگزینی منطق حساب با Supabase | ورود و ثبت‌نام بدون SMS با نام کاربری و شماره، خروج/ورود مجدد و حفظ حساب |
| 3 | Contacts / people / search | انتقال سلول‌های مخاطب، فهرست‌ها، جست‌وجو، انتخاب مخاطب و شروع گفتگو؛ منبع داده از repository روژیناگرام | جست‌وجو و شروع چت با دو حساب واقعی و رعایت privacy |
| 4 | Chat surface یکپارچه | انتقال پوستهٔ چت، timeline، renderer/cells، header، composer، context menu، selection، reply/edit/forward و emoji/attachment panels | ارسال/دریافت دوطرفه، عملیات پیام، اسکرول، RTL و کیبورد بدون regression |
| 5 | Media / files / voice / video | انتقال گالری، viewer، دانلود، progress، waveform، player و کنترل‌های ضبط/پخش | آپلود/دانلود واقعی Supabase، پخش/ضبط، retry و تست فایل‌های بزرگ |
| 6 | Groups / channels | انتقال UI اعضا، نقش‌ها، مدیریت، پیش‌نمایش کانال، عضویت، محدودیت ارسال و اطلاعات گفتگو | تست چندحسابی؛ فقط مدیر در کانال ارسال کند؛ پیش‌نمایش قبل از عضویت |
| 7 | Settings / appearance / privacy | انتقال ساختار تنظیمات، theme، فونت، حریم خصوصی، نشست‌ها، اعلان‌ها و تنظیمات چت | ماندگاری تنظیمات، تغییر تم سراسری و حفظ تنظیمات فعلی روژیناگرام |
| 8 | Notifications / background integration | استفاده از الگوهای UI و lifecycle تلگرام در کنار Pushy فعلی؛ نگه‌داشتن منطق حضور در چت فعال | اعلان foreground/background/terminated، reply/read action و عدم اعلان در چت باز |
| 9 | Offline / cache / lifecycle / performance | انتقال الگوهای cache و بارگذاری تدریجی متناسب با repository فعلی؛ بدون انتقال MessagesStorage تلگرام | بازشدن سریع، cache رسانه/پیام، بازیابی اتصال، اسکرول و مصرف حافظه قابل قبول |
| 10 | یکپارچه‌سازی و جایگزینی نهایی | حذف مسیرهای UI قدیمی فقط پس از برابری عملکردی؛ پاک‌سازی کدهای موقت و وابستگی‌های بلااستفاده | تست رگرسیون کامل، CI سبز، تست دو دستگاه و release امضاشده |

### قالب اجباری گزارش هر مرحله

برای هر مرحلهٔ انجام‌شده در همین README یک گزارش با این موارد اضافه می‌شود:

- **وضعیت:** برنامه‌ریزی‌شده / در حال اجرا / پیاده‌سازی‌شده / build-verified / device-tested / تکمیل‌شده.
- **سورس upstream:** مسیر فایل‌ها و commit دقیق Telegram Android.
- **فایل‌های روژیناگرام:** فایل‌های اضافه، تغییر یا حذف‌شده.
- **اتصال‌ها:** adapter یا repositoryهایی که جایگزین وابستگی‌های تلگرام شده‌اند.
- **قابلیت‌های حفظ‌شده:** مواردی مثل Supabase، Pushy، ورود بدون SMS و RTL.
- **تست:** دستور/نوع تست، نتیجه و دستگاه‌ها در صورت تست واقعی.
- **CI و commit:** لینک اجرای workflow، نتیجه و SHA commit.
- **موارد باقی‌مانده:** محدودیت‌ها و کارهایی که هنوز انجام نشده‌اند.

### اولویت شروع اجرا

اولین کار اجرایی پس از این برنامه، مرحلهٔ 0 است: ممیزی ساختار ماژول فعلی، Gradle و dependency graph سورس تلگرام و تهیهٔ جدول دقیق «قابل انتقال مستقیم / نیازمند adapter / وابسته به MTProto و غیرقابل ورود». سپس مرحلهٔ 1 آغاز می‌شود. انتقال بزرگ صفحهٔ چت که قبلاً برنامه‌ریزی شده، در مرحلهٔ 4 اجرا خواهد شد؛ قرارداد gateway فعلی نیز در صورت نیاز در مرحلهٔ 0 بازبینی و تکمیل می‌شود.

**وضعیت این نقشه:** برنامه‌ریزی‌شده؛ این بخش به‌خودی‌خود هیچ زیرسیستم تازه‌ای را منتقل یا فعال نمی‌کند و تا قبل از commitهای پیاده‌سازی نباید به‌عنوان جایگزینی انجام‌شده تلقی شود.


---

## مرحلهٔ ۱ مهاجرت کلاینت — انتقال پوستهٔ ریشه (در حال اجرا)

**وضعیت: پیاده‌سازی اولیه انجام شد؛ منتظر اعتبارسنجی CI. مرحلهٔ ۱ هنوز تکمیل نشده است.**

### ممیزی upstream

نسخهٔ مبنا: Telegram Android با commit ثابت `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`.

فایل‌های بررسی‌شده:

- `TMessagesProj/src/main/java/org/telegram/ui/LaunchActivity.java` — حدود ۵۵۶٬۴۵۴ بایت. این Activity مستقیماً به `AccountInstance`، `UserConfig`، `MessagesController`، `MessagesStorage`، `ConnectionsManager`، `TLRPC`، `NotificationCenter`، تماس VoIP، Story، Firebase App Indexing و ده‌ها سرویس داخلی دیگر وابسته است. انتقال مستقیم آن با حفظ Supabase/Pushy سازگار نیست.
- `TMessagesProj/src/main/java/org/telegram/ui/ActionBar/ActionBarLayout.java` — حدود ۱۶۹٬۱۸۶ بایت و وابسته به `BaseFragment`، `MessagesController`، `Theme`، `ChatActivity`، `StoryViewer`، `ChatAttachAlert` و زیرساخت‌های اختصاصی ناوبری تلگرام.
- `TMessagesProj/src/main/java/org/telegram/ui/ActionBar/DrawerLayoutContainer.java` — حدود ۷٬۲۵۷ بایت؛ به `ActionBarLayout`، `INavigationLayout` و `AndroidUtilities` وابسته است.

**تصمیم:** LaunchActivity و ActionBarLayout به‌صورت کورکورانه کپی نمی‌شوند. ابتدا نقش root host و مدیریت اندازه/insets از DrawerLayoutContainer جدا می‌شود؛ سپس لایه‌های navigation و fragment stack در گام‌های مستقل و با جایگزینی controllerها منتقل خواهند شد.

### پیاده‌سازی انجام‌شده

- فایل جدید `android-messenger/app/src/main/java/com/amz/messenger/telegramport/TelegramRootContainer.java` اضافه شد.
- این کلاس اقتباسی از `DrawerLayoutContainer.java` در upstream است و header حق نشر/مجوز GPL را حفظ می‌کند.
- اندازه‌گیری و چیدمان فرزندان، جلوگیری از requestLayout بازگشتی هنگام layout، نگهداری و forward کردن WindowInsets و وضعیت system bars/IME در root container پیاده‌سازی شده است.
- وابستگی‌های `AndroidUtilities`، `FileLog`، `BuildVars`، `ActionBarLayout` و `INavigationLayout` از این adaptation حذف شده‌اند؛ این کلاس از هیچ مدل یا سرویس تلگرام استفاده نمی‌کند.
- `MainActivity.kt` اکنون Compose host را داخل `TelegramRootContainer` قرار می‌دهد. ورود Supabase، AppLockGate، MessengerRoot و راه‌اندازی Pushy دست‌نخورده باقی مانده‌اند.
- Application ID، Manifest، مجوزها، مقصدهای navigation و repositoryها تغییر نکرده‌اند.
- این تغییر فقط root host را منتقل کرده است؛ هنوز Drawer، ActionBarLayout، fragment stack، bottom tabs یا navigation واقعی تلگرام جایگزین نشده‌اند.

### Commitهای این مرحله

- `ae5f8f68e9fa73cbb950a26da4ec487a6dd0017d` — افزودن TelegramRootContainer.
- `e2249c926d0934d37f6a2727567a5e22e7a033b2` — میزبانی Compose app داخل root container مشتق‌شده از تلگرام.

### تست و موارد باقی‌مانده

- CI این تغییر باید از workflow شاخهٔ `experiment/tgport-7k29` عبور کند؛ تا قبل از نتیجهٔ سبز، build-verified نیست.
- هنوز تست دستگاه واقعی، back navigation، بازگشت از background، کیبورد/IME و تغییر اندازهٔ پنجره انجام نشده است.
- مرحلهٔ ۱ برای تکمیل به انتقال/اتصال navigation stack، toolbar/action bar، drawer و tab navigation نیاز دارد.
- هیچ APK جدیدی برای این مرحله تأیید یا منتشر نشده است.
