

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


### تکمیل ناوبری و نوار ابزار — ادامهٔ مرحلهٔ ۱

**وضعیت: پیاده‌سازی کد انجام شده؛ اعتبارسنجی CI نسخهٔ نهایی در انتظار است.**

#### فایل‌های جدید

- `android-messenger/app/src/main/java/com/amz/messenger/telegramport/TelegramNavigationStack.kt`
  - اقتباس از رفتار push/pop در `ActionBarLayout.java`.
  - نگهداری stack مسیرها، جلوگیری از push تکراری روی مسیر جاری، pop، بازگشت به ریشه و ذخیره‌سازی مسیرها در وضعیت قابل بازیابی.
  - routeها فقط کلیدهای داخلی روژیناگرام هستند و هیچ مدل Telegram/TLRPC وارد برنامه نشده است.
- `android-messenger/app/src/main/java/com/amz/messenger/telegramport/TelegramActionBar.kt`
  - اقتباس از قرارداد چیدمان ActionBar تلگرام با ارتفاع ثابت، slot آیکون ناوبری، عنوان و actionها.
  - محتوا و رنگ‌ها از Compose و MaterialTheme روژیناگرام دریافت می‌شوند.

#### فایل‌های موجود که در این مرحله متصل/تغییر کردند

- `MainActivity.kt`: ComposeView داخل TelegramRootContainer میزبانی می‌شود. import نادرست extension داخلی ComposeView که در اولین CI خطای کامپایل ایجاد کرده بود حذف شد تا از API عضو ComposeView استفاده شود.
- `HomeScreen.kt`: TopAppBar با TelegramActionBar جایگزین شد؛ TelegramNavigationStack به مسیر گفتگوها متصل شد؛ BackHandler اکنون به‌ترتیب بازگشت از گفتگو، بستن Drawer و بازگشت از تب فرعی به گفتگوها را مدیریت می‌کند.

#### اجزای حفظ‌شده و مرزهای دقیق

- Drawer فعلی و gesture آن همچنان از `ModalNavigationDrawer` موجود در Material 3 استفاده می‌کند؛ در این commit هنوز پیاده‌سازی gesture اختصاصی DrawerLayout تلگرام جایگزین نشده است.
- تب‌های CHATS/CONTACTS/CALLS/SAVED/SETTINGS و bottom navigation فعلی حفظ شده‌اند و از root host جدید استفاده می‌کنند؛ bottom bar هنوز انتقال منبعی مستقل از Telegram نشده است.
- این مرحله به معنی انتقال کامل `LaunchActivity` یا `ActionBarLayout` اصلی نیست؛ این کلاس‌ها به‌علت وابستگی‌های سنگین Telegram account/controller حذف‌شده‌اند و فقط نقش‌های قابل جداسازی آن‌ها اقتباس شده‌اند.
- Supabase Auth/Realtime/Storage، Pushy، AppLockGate، شناسهٔ برنامه و جریان ورود بدون پیامک دست‌نخورده باقی مانده‌اند.

#### Commitهای جدید

- `b5c03411038a78e6adf8776cbbb0749c65ac5f76` — TelegramNavigationStack.
- `ac98c9bb3f5c982481f4b7b7d5859e3e98f3d849` — TelegramActionBar.
- `2c5c0ed986b179c7fd706a739bb4c9a4fa3e73b5` — اصلاح ComposeView.setContent.
- `310539809fea50db8f22f8c84126c686aad1f034` — اتصال ActionBar و stack به HomeScreen.

#### تست و باقی‌مانده‌ها

- اولین اجرای CI برای root host شکست کامپایل داشت؛ خطا از import اشتباه `androidx.compose.ui.platform.setContent` بود و در commit `2c5c0ed986b179c7fd706a739bb4c9a4fa3e73b5` اصلاح شد.
- اجرای workflow روی commit `310539809fea50db8f22f8c84126c686aad1f034` با شناسهٔ `52733513498` در زمان ثبت این گزارش هنوز در حال اجرا بود؛ نتیجهٔ موفق اعلام نمی‌شود.
- تست دستگاه واقعی، gesture/back روی دستگاه، IME، rotation و بازگشت از process recreation هنوز انجام نشده است.
- انتقال Drawer gesture engine و bottom navigation به کد مستقل مشتق‌شده از Telegram، و تست دستگاه واقعی، قبل از اعلام تکمیل نهایی مرحله باید بررسی شوند.


### اصلاحات اعتبارسنجی پس از اتصال ناوبری

- اجرای CI روی commit `310539809fea50db8f22f8c84126c686aad1f034` با خطای کامپایل در `TelegramActionBar.kt` متوقف شد: import صریح `androidx.compose.foundation.layout.weight` باعث دسترسی به property داخلی شد.
- import حذف شد تا extension عمومی `RowScope.weight` از receiver خود Row resolve شود.
- commit اصلاح: `e76acb98a8be75c48dacef6eca73bae9bba34bc7`.
- workflow اعتبارسنجی این اصلاح: `52733870819`؛ هنگام ثبت این یادداشت هنوز در حال اجرا بود. بنابراین هیچ ادعای Build موفق یا APK تأییدشده ثبت نمی‌شود.
- **وضعیت مرحلهٔ ۱:** پیاده‌سازی اولیهٔ root host، action bar و navigation stack در کد انجام شده؛ Drawer و bottom tabs موجود حفظ شده‌اند، اما Drawer هنوز Material 3 است و انتقال منبعی کامل آن از Telegram انجام نشده. تست دستگاه واقعی و اعتبارسنجی نهایی نیز باقی است. مرحله تا عبور Build و تست‌های ناوبری، تکمیل‌شده محسوب نمی‌شود.


### انتقال رفتار Drawer تلگرام — تکمیل پیاده‌سازی پوسته

**Commitها:** `72f921309b620b3e3796fbae0d3447c278b0c559` و `a45eb441c7f8f58b13005406c5f82d68adc9f398`.

- کلاس جدید `TelegramDrawerLayout.kt` به‌عنوان adaptation از نقش `DrawerLayoutContainer.java` در revision ثابت‌شدهٔ Telegram Android اضافه شد.
- Drawer اکنون زیر محتوای اصلی قرار می‌گیرد؛ بازشدن از لبه، کشیدن برای باز/بسته‌شدن، scrim، بستن با لمس scrim و جابه‌جایی جهت‌دار برای RTL پیاده‌سازی شده است.
- `HomeScreen.kt` از `ModalNavigationDrawer/ModalDrawerSheet` به `TelegramDrawerLayout` منتقل شد. فهرست و عملیات موجود منو، پروفایل، ایجاد گروه/کانال، دعوت، بایگانی و تغییر تم حفظ شده‌اند.
- حالت باز/بسته همچنان از `DrawerState` متعلق به Compose استفاده می‌کند تا BackHandler و دکمهٔ منو با پیاده‌سازی جدید هماهنگ بمانند.
- Bottom navigation روژیناگرام حفظ شده است؛ Telegram Android در صفحهٔ اصلی خود الگوی bottom navigation متناظر با تب‌های اختصاصی روژیناگرام ندارد، بنابراین جایگزینی آن با یک کپی ساختگی از Telegram درست نیست. ظاهر و مقصدهای تب‌ها در این فاز حفظ می‌شوند و منطق آن‌ها از navigation stack روژیناگرام استفاده می‌کند.
- اجرای CI قبلی روی commit `560569ac739c8ef8828faa065c30c152da07666a` موفق شد؛ این نتیجه فقط action bar/navigation stack و کد قبل از Drawer جدید را پوشش می‌دهد. اجرای CI برای Drawer جدید باید جداگانه موفق شود.
- تست دستگاه واقعی، gesture روی سخت‌افزار RTL، چرخش صفحه و IME هنوز نیازمند بررسی است. تا پایان CI جدید و بررسی رفتاری، مرحلهٔ ۱ هنوز تکمیل‌شده اعلام نمی‌شود.
