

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


## مرحلهٔ ۲ — ورود، ثبت‌نام و پروفایل (در حال اجرا)

**مبنای کد:** شاخهٔ `experiment/tgport-7k29` و Telegram Android در revision ثابت‌شدهٔ `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`.

### Gate مرحلهٔ ۱

اجرای CI شمارهٔ `52734715453` روی commit `e413563b4412f80841069e1777a60747e37debba` موفق شد:
- `build-and-test`: success
- `backend-auth-validation`: success

این نتیجه تأیید می‌کند که سورس مشترک `android-messenger/app` از طریق sourceSet برنامهٔ آزمایشی TGPORT کامپایل، تست و APK آن assemble شده است. تست گوشی واقعی و gesture/IME/rotation همچنان خارج از CI و نیازمند تست دستگاه هستند. مرحلهٔ ۱ از نظر Build و تست‌های خودکار عبور کرده است؛ تست دستگاه به‌عنوان gate دستی ثبت می‌ماند.

### هدف و محدودیت‌های مرحلهٔ ۲

انتقال presentation مربوط به ورود، onboarding شماره، ثبت‌نام و ویرایش پروفایل از الگوهای رسمی Telegram Android؛ بدون انتقال هویت یا شبکهٔ تلگرام. ثبت‌نام روژیناگرام همچنان با نام کاربری، نام نمایشی، شمارهٔ موبایل و رمز عبور انجام می‌شود؛ **هیچ SMS/OTP یا تأیید پیامکی اضافه نشده است**. ورود با شماره تلفن و مسیر سازگاری نام کاربری حساب‌های قدیمی حفظ شده است.

### کدهای جدید و اتصال‌های انجام‌شده

- `android-messenger/app/src/main/java/com/amz/messenger/telegramport/TelegramAuthComponents.kt`
  - adaptation از ساختار صفحهٔ `LoginActivity.java`، `ProfileActivity.java` و ورودی‌های `EditTextBoldCursor.java`.
  - اجزای reusable: `TelegramAuthHeader`, `TelegramAuthSectionTitle`, `TelegramAuthTextField`, `TelegramAuthPrimaryButton`, `TelegramProfileIdentityHeader`.
- `MainActivity.kt`
  - Login و registration از اجزای reusable بالا استفاده می‌کنند.
  - فرم تکمیل شمارهٔ تلفن پس از ورود حساب‌های قدیمی نیز با همان ساختار یکپارچه شده و صریحاً اعلام می‌کند که کد پیامکی ارسال نمی‌شود.
  - کلیدهای زبان و تم در بالای صفحه، بازیابی/پشتیبانی و callbackهای فعلی حفظ شده‌اند.
- `HomeScreen.kt`
  - ویرایشگر پروفایل از هدر هویت، فیلدها و دکمهٔ اصلی Telegram-derived استفاده می‌کند.
  - انتخاب/حذف عکس اصلی، گالری حداکثر ۶ تصویر، نام نمایشی، bio، حریم خصوصی و ذخیره از مسیر قبلی باقی مانده‌اند.
- `TelegramAuthInputRules.kt`
  - قواعد مشترک نام کاربری، شمارهٔ ۱۱ رقمی و نرمال‌سازی ارقام فارسی/عربی.
  - `AuthRepository` نیز برای ورود، ثبت‌نام و ثبت شماره از همان نرمال‌سازی استفاده می‌کند تا UI و backend validation ناسازگار نشوند.
- `TelegramAuthInputRulesTest.kt`
  - تست ارقام فارسی/عربی، قالب شماره، نام کاربری، نام نمایشی و حداقل طول رمز.

### آنچه عمداً منتقل نشده است

- Telegram phone login، SMS/OTP، Telegram account/session، QR login، MTProto، TLRPC و Firebase.
- ورود و ثبت‌نام همچنان از Supabase Auth و Edge Function موجود استفاده می‌کند.
- پروفایل، عکس‌ها، گالری و تنظیمات حریم خصوصی همچنان با ChatRepository و Storage روژیناگرام ذخیره می‌شوند.
- تغییر نام کاربری/شمارهٔ حساب از این UI اضافه نشده؛ endpoint و قواعد یکتایی/مهاجرت امن آن باید جداگانه بررسی شود، پس این فیلدها فعلاً هویت حساب هستند و نباید با update مستقیم جدول تغییر کنند.

### Commitهای مرحلهٔ ۲ تا این نقطه

- `b0d568465011c514d265a8eb4ea0b29216f2ca4f` — auth/profile reusable components.
- `e0138107afc2c5ddb248c1026ca474c7e174ab9d` — login integration.
- `5d95ce48e101f42278aaf0906b947fd0532cb5f3` — profile editor integration.
- `5442d6081565fdbcef463868ed6119f2bfd6f840` — shared login/registration/onboarding fields.
- `2c438d8fad255b6b2b5687ef29228b4137b94fb8` — phone onboarding uses Telegram-derived presentation.
- `9a58a19179b8be264ac3ccf17cacf4282e03db88` — input rules.
- `d63c9b7c6e67a0c05d62cbabb5b3eec7a9e9070e` — validation tests.
- `01b5c017715a81a3c1085c48e3f65adeaacb391a` — UI uses shared validation.
- `f41495d8fef3c45ae52ce794d4405768b506f387` — repository normalizes Persian and Arabic digits.

### تست‌ها و گیت‌های باقی‌مانده

- CI کامل روی آخرین commitهای مرحلهٔ ۲ هنوز اجرا نشده است.
- باید تست‌های JUnit و `:rozhinagram-app:assembleDebug` سبز شوند.
- باید مسیر ثبت‌نام بدون SMS، ورود با شماره، ورود سازگار با username قدیمی، فرم تکمیل شماره، انتخاب عکس و ذخیرهٔ پروفایل روی دستگاه بررسی شود.
- بررسی امنیتی سمت Supabase برای یکتایی username/phone و مجوز تغییرات پروفایل همچنان الزامی است؛ در این مرحله هیچ schema یا Edge Function سمت سرور تغییر داده نشده است.


### تکمیل اطلاعات هویت حساب در ویرایشگر پروفایل

- در `MessengerProfileEditor` دو ردیف فقط‌خواندنی برای نام کاربری و شمارهٔ ثبت‌شده اضافه شد؛ این دو مقدار اکنون کنار هدر هویت پروفایل دیده می‌شوند.
- شماره تلفن عمداً از این صفحه قابل ویرایش نیست؛ تغییر username/phone بدون endpoint اتمیک و کنترل یکتایی سمت سرور می‌تواند هویت ورود را از حساب Supabase جدا کند.
- Commit: `3ce6a072dff49b0a6514da27f43acbcfc2f1e084`.


### وضعیت اعتبارسنجی مرحلهٔ ۲ پس از آخرین تغییرات

- کدهای auth/profile و تست‌های ورودی در سورس مشترک `android-messenger/app` قرار دارند و برنامهٔ TGPORT از همین سورس‌ها با Gradle sourceSet استفاده می‌کند.
- آخرین تغییرات کد تا commit `3ce6a072dff49b0a6514da27f43acbcfc2f1e084` شامل ردیف‌های فقط‌خواندنی هویت حساب است.
- workflow قبلی در اثر pushهای متوالی و سیاست `cancel-in-progress` لغو شد؛ این لغو به‌معنی موفقیت یا شکست کامپایل نیست. اجرای تازه باید روی commit مستندکنندهٔ فعلی تکمیل شود.
- تا دریافت نتیجهٔ سبز CI، مرحلهٔ ۲ «پیاده‌سازی اولیه انجام شده، اعتبارسنجی نهایی در انتظار» باقی می‌ماند.


### بستن نهایی مرحلهٔ ۲ — همسان‌سازی نرمال‌سازی شماره

- در `AuthRepository.setPhoneNumber` نرمال‌سازی اختصاصی فقط برای ارقام فارسی حذف شد و همان `TelegramAuthInputRules.normalizeDigits` مشترک برای ارقام فارسی و عربی به کار رفت؛ ورودی پیش از اعتبارسنجی trim می‌شود.
- اعتبارسنجی شماره در مسیر تکمیل حساب قدیمی اکنون دقیقاً از همان قاعدهٔ ۱۱ رقمی `09` استفاده می‌کند که فرم ثبت‌نام و تست‌های واحد استفاده می‌کنند.
- تغییر نام کاربری و شماره از فرم ویرایش پروفایل عمداً فعال نشده است: شماره در onboarding از مسیر محافظت‌شدهٔ Edge Function تنظیم می‌شود و تغییر هویت ورود از پروفایل، بدون قرارداد اتمیک سمت سرور و تضمین یکتایی، ریسک جداشدن شناسهٔ Auth از پروفایل دارد. این تصمیم یک محدودیت امنیتی آگاهانه است، نه قابلیت ناقص UI.
- فایل‌های هویت حساب در پروفایل فقط‌خواندنی هستند؛ نام نمایشی، bio، عکس اصلی، گالری و حریم خصوصی قابل ویرایش و ذخیره باقی می‌مانند.
- Commit اصلاح نهایی نرمال‌سازی: `71a6b6d54ea73f449882092e8018b7a56508bf11`.
- اجرای CI قبلی روی `be68836d2f0e899ca386a7160e754e31341a7738` با هر دو job موفق شد و APK آزمایشی نیز ساخته شد؛ artifact آن 29,368,336 بایت بود. اجرای تازه پس از اصلاح نرمال‌سازی و ثبت این یادداشت الزامی است و نتیجهٔ آن در ادامه ثبت خواهد شد.
- **محدودیت تست:** تست روی گوشی واقعی (ثبت‌نام/ورود واقعی، مجوزها، انتخاب عکس و ذخیرهٔ پروفایل) از محیط GitHub قابل اجرا نیست. تا وقتی دستگاه فیزیکی در دسترس این نشست نباشد، این مورد به‌عنوان تست دستیِ انجام‌نشده ثبت می‌ماند و ادعای device-tested نمی‌شود.
- **وضعیت مرحلهٔ ۲:** از نظر پیاده‌سازی و قراردادهای امنیتی موجود آمادهٔ عبور به مرحلهٔ ۳ است؛ تکمیل build-verified منوط به سبزشدن اجرای تازهٔ CI است. تست دستگاه واقعی جداگانه و شفاف ثبت می‌شود.


### نتیجهٔ نهایی Gate مرحلهٔ ۲

- اجرای نهایی GitHub Actions روی commit `2e291867005262f33a8c8062c5c3a2bf88b079b8` با موفقیت کامل شد: `build-and-test = success` و `backend-auth-validation = success`.
- Workflow: https://github.com/amzlearn644-arch/AMZ/actions/runs/52737092808
- Artifact ساخته‌شده: `Rozhinagram-TGPORT-debug`، حجم 29,368,302 بایت، SHA-256 `71d9fbef2e6b121143aabdf064b2110d68214db58649e80063dae2360b962436`؛ artifact تا ۱۴ روز پس از ساخت در GitHub Actions نگهداری می‌شود.
- **وضعیت مرحلهٔ ۲: تکمیل‌شده از نظر پیاده‌سازی، تست‌های خودکار و ساخت APK آزمایشی.**
- تست واقعی روی گوشی فیزیکی هنوز انجام نشده و به‌عنوان تست دستی باقی می‌ماند؛ این محدودیت مانع شروع مرحلهٔ ۳ در شاخهٔ آزمایشی نیست، اما پیش از انتشار عمومی باید انجام شود.


## مرحلهٔ ۳ — مخاطبین، فهرست افراد و جستجو (اولین بخش اجرایی)

**وضعیت: اولین vertical slice پیاده‌سازی شده؛ اعتبارسنجی CI در انتظار است.**

### ممیزی سورس Telegram Android

در revision ثابت `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7` این منابع بررسی شدند:

- `ContactsActivity.java` — ساختار صفحه، حالت جستجو و تغییر بین فهرست عادی و نتایج.
- `Adapters/ContactsAdapter.java` — ساختار ردیف‌ها و داده‌های مخاطب.
- `Cells/UserCell.java` — چیدمان مشترک آواتار، نام، وضعیت/شناسه و action هر شخص.

این کلاس‌ها به ContactsController، TLRPC، MessagesController، Theme و account state تلگرام وابستگی دارند؛ بنابراین انتقال مستقیم آن‌ها بدون controllerهای تلگرام، برنامهٔ Supabase را خراب می‌کرد. به‌جای آن، لایهٔ presentation قابل جداسازی اقتباس شد و repository فعلی روژیناگرام حفظ شد.

### پیاده‌سازی اولین vertical slice

- `TelegramPeopleComponents.kt`: فیلد جستجوی یکپارچه و ردیف مخاطب با آواتار، نام، نام کاربری، رعایت visibility عکس و action شروع گفتگو؛ در حالت ساخت گروه، محتوای انتخاب عضو نیز قابل تزریق است.
- `TelegramPeopleSearchRules.kt`: حذف @ ابتدایی، trim/collapse فاصله‌ها و حداقل طول سه حرف.
- `TelegramPeopleSearchRulesTest.kt`: تست نرمال‌سازی query و حداقل طول.
- `HomeScreen.kt`: تب مخاطبین و صفحه پیام/گروه جدید از اجزای مشترک استفاده می‌کنند؛ جستجو debounce شده و حالت‌های idle، loading، empty و results جدا هستند. انتخاب کاربر همچنان از `ChatRepository.searchUsers` و callbackهای فعلی شروع گفتگو/ساخت گروه را انجام می‌دهد.
- `ContactsSyncDialog.kt`: نتایج همگام‌سازی دفترچه تلفن نیز از همان ردیف مخاطب استفاده می‌کنند؛ مجوز READ_CONTACTS و Edge Function فعلی حفظ شده‌اند.

### مرزهای حفظ‌شده و کارهای باقی‌مانده

- Supabase و privacy-aware `search_profiles_normalized`/`ChatRepository.searchUsers` منبع داده باقی مانده‌اند؛ هیچ Telegram account، TLRPC، ContactsController یا MTProto وارد مسیر محصول نشده است.
- عکس پروفایل فقط طبق visibility فعلی و وجود گفتگوی مستقیم نمایش داده می‌شود.
- همگام‌سازی دفترچه تلفن همچنان opt-in است؛ شماره‌ها در جدول مخاطبین ذخیره نمی‌شوند و فقط حساب‌های منطبق برگردانده می‌شوند.
- فهرست مخاطبین محلی، بخش‌بندی الفبایی/sticky headers، مدیریت/حذف مخاطب و سناریوهای privacy چندحسابی هنوز در vertical slice بعدی بررسی می‌شوند.
- Attribution و GPL در `THIRD_PARTY_NOTICES.md` و mapping در `PORTING_MATRIX.md` ثبت شد.
- تست‌های JUnit و assembleDebug برای این مرحله هنوز باید در CI سبز شوند؛ تست دستگاه واقعی نیز جداگانه انجام می‌شود.


### Gate CI اولین بخش مرحلهٔ ۳

- اجرای GitHub Actions روی commit `56a85155064534ac4391552f99ea853d026e4e99` موفق شد: `build-and-test = success` و `backend-auth-validation = success`.
- Workflow: https://github.com/amzlearn644-arch/AMZ/actions/runs/52737908530
- APK آزمایشی جدید با نام `Rozhinagram-TGPORT-debug` ساخته شد؛ حجم artifact برابر 29,369,527 بایت است.
- اولین vertical slice مرحلهٔ ۳ اکنون **build-verified** است؛ تست دستی جستجوی چندحسابی، privacy، شروع گفتگو و انتخاب اعضای گروه روی دستگاه واقعی هنوز باقی است.


### تکمیل بخش فهرست و مدیریت مخاطبین — مرحلهٔ ۳

- تب مخاطبین اکنون فقط صفحهٔ جستجوی خالی نیست: فهرست کاربران دارای گفتگوی مستقیم فعال را از Supabase بارگذاری می‌کند و با نام نمایشی/نام کاربری مرتب و بر اساس حرف اول در sticky sectionها گروه‌بندی می‌کند.
- `ChatRepository.getProfilesByIds` پروفایل‌های مرتبط با گفتگوهای مستقیم را batch-load می‌کند. سیاست RLS موجود همچنان کنترل‌کنندهٔ دسترسی است؛ این مسیر امکان کشف پروفایل‌های دلخواه یا دور زدن `is_searchable` را اضافه نمی‌کند.
- `TelegramPeopleSectionHeader` الگوی سرستون بخش‌ها را در Compose پیاده می‌کند؛ جستجو و فهرست عادی از همان `TelegramPersonRow` استفاده می‌کنند.
- برای گفتگوهای مستقیم، دکمهٔ حذف با تأیید نمایش داده می‌شود. عملیات از RPC موجود `delete_direct_chat_for_me` استفاده می‌کند و فقط گفتگو را از فهرست همین حساب حذف می‌کند؛ پیام‌ها برای طرف مقابل حذف نمی‌شوند. حذف دوطرفه عمداً در این صفحه ارائه نشده تا اشتباه خطرناک رخ ندهد.
- خطاهای بارگذاری و جستجو دیگر به‌اشتباه به حالت «هیچ کاربری پیدا نشد» تبدیل نمی‌شوند؛ حالت‌های loading، empty، error و results جدا هستند و cancellation درخواست قبلی رعایت می‌شود.
- تست‌های واحد برای @ prefix، فاصله‌ها، حداقل طول، کلید بخش‌بندی فارسی/لاتین و sort key افزوده شدند.
- مخاطبین دفترچه تلفن همچنان با اجازهٔ صریح کاربر و Edge Function فعلی match می‌شوند؛ شماره‌های دفترچه تلفن روی سرور ذخیره نمی‌شوند. حساب‌های match‌شده پس از شروع گفتگوی مستقیم در فهرست مخاطبین قرار می‌گیرند.
- فایل‌های تغییریافته: `ChatRepository.kt`, `HomeScreen.kt`, `TelegramPeopleComponents.kt`, `TelegramPeopleSearchRules.kt`, `TelegramPeopleSearchRulesTest.kt`.
- **محدودیت شفاف محصول:** این فهرست از گفتگوهای مستقیم فعال ساخته می‌شود، نه از یک دفترچهٔ آدرس ابری مستقل. حذف از این صفحه همان حذف گفتگو از حساب فعلی است. واردکردن مخاطب تلفن و نگهداری جداگانهٔ دفترچهٔ آدرس بدون ذخیرهٔ امن/اختیاری دادهٔ شخصی، در این مرحله فعال نشده است.
- **گیت خودکار مرحلهٔ ۳ سبز شد:** در اجرای 52740228207 هر دو job یعنی build-and-test و backend-auth-validation موفق شدند. APK آزمایشی Rozhinagram-TGPORT-debug با حجم 29,380,684 بایت تولید شد. تست دستی دو حساب روی دستگاه واقعی هنوز جداگانه باقی است.



---

## مرحلهٔ ۴ — محیط یکپارچهٔ چت

**وضعیت: پیاده‌سازی و گیت CI تکمیل شد؛ تست نهایی دو حساب روی دستگاه واقعی هنوز تأیید نشده است.**

### کارهای انجام‌شده
- `TelegramChatRecyclerHost.kt` اکنون فهرست اصلی پیام‌ها در `MessengerChatScreen` است؛ لیست بومی RecyclerView و ListAdapter با الگوی timeline تلگرام.
- هر ردیف RecyclerView، نمایشگر کامل فعلی `MessengerMessageBubble` را داخل ComposeView اجرا می‌کند. به این ترتیب رسانه، نظرسنجی، واکنش، پاسخ، انتخاب چندگانه، حذف پودری، نام/آواتار فرستنده و سایر قابلیت‌های قبلی حذف یا ساده‌سازی نشده‌اند.
- جریان پیام‌های واقعی از state فعلی ChatScreen که از کش رمزگذاری‌شده و Supabase Realtime تغذیه می‌شود، با MutableStateFlow به `RozhinagramTelegramChatGateway` می‌رسد و سپس به مدل‌های presentation تلگرامی تبدیل می‌شود.
- ارسال متن با حفظ شناسهٔ idempotency، TTL، پیام بی‌صدا و topic؛ ویرایش، حذف برای خود/همه، واکنش، رسید خواندن و وضعیت تایپ از مسیر gateway انجام می‌شوند.
- بارگذاری تاریخچه هنگام رسیدن به ابتدای فهرست، حفظ offset پس از prepend، رفتن به آخرین پیام، پرش به پیام جست‌وجوشده و اسکرول هنگام بازشدن صفحه‌کلید به RecyclerView منتقل شدند.
- composer، پنل ایموجی، ضبط ویس و نمایشگر رسانهٔ فعلی حفظ شدند؛ انتقال اختصاصی کنترل‌های رسانه در مرحلهٔ ۵ انجام می‌شود.
- Supabase و Pushy منبع/سرویس فعلی باقی ماندند. هیچ Telegram session، MTProto، TLRPC، Telegram CDN یا Firebase اضافه نشد.

### گیت CI مرحلهٔ ۴
- اجرای نهایی: [52745126619](https://github.com/amzlearn644-arch/AMZ/actions/runs/52745126619)
- `build-and-test = success` و `backend-auth-validation = success`.
- APK آزمایشی: 29,420,018 بایت؛ SHA-256: `59ebf9e35b6c7feee611b58f8c118da321871940ae739411449fc6234c1b1ef4`.
- تست دستی gesture، IME، rotation، RTL و دو حساب روی دو دستگاه واقعی هنوز انجام نشده؛ بنابراین وضعیت دستگاه را تأییدشده اعلام نمی‌کنیم.

---

## مرحلهٔ ۵ — رسانه، فایل، ویدئو و پیام صوتی

**وضعیت: شروع شده؛ اولین لایهٔ media gateway و مدل‌های انتقال به کد اصلی وصل شده‌اند.**

### اولین بخش پیاده‌سازی‌شده
- `TelegramMediaPortContract.kt`: قرارداد media مستقل از Telegram transport.
- `TelegramMediaPortMapper.kt`: نگاشت MIME به عکس/ویدئو/GIF/voice/audio/document، وضعیت صف انتقال و waveform محدودشده به ۶۴ نمونهٔ ۵ بیتی.
- `RozhinagramTelegramMediaGateway.kt`: اتصال کنترل‌های media به `AttachmentTransferStore`، WorkManager، `AttachmentUploadWorker` و `MessengerAudioPlayback`.
- ارسال عکس، ویدئو، فایل و voice در ChatScreen از media gateway عبور می‌کند. انتقال‌های در حال انجام نیز از همین gateway به مدل presentation تبدیل می‌شوند.
- صفحهٔ مدیریت انتقال‌ها برای refresh، مکث، ادامه، لغو و تلاش مجدد از media gateway استفاده می‌کند.
- تست‌های واحد برای MIME، وضعیت انتقال، waveform و تبدیل رکوردهای واقعی AttachmentTransfer افزوده شدند.

### مرزهای فنی
- فایل‌ها از مسیر فعلی WorkManager و `ChatRepository.uploadAttachment` به Supabase Storage می‌روند؛ مجوز و مالکیت همان کنترل‌های فعلی Supabase را حفظ می‌کنند.
- پخش voice از هماهنگ‌کنندهٔ مشترک Media3 استفاده می‌کند تا چند پیام صوتی player مستقل نسازند.
- کدهای Telegram `PhotoViewer.java`، `ChatAttachAlert.java`، `ChatAttachAlertPhotoLayout.java`، `MediaController.java` و `ChatMessageCell.java` در revision پین‌شده بررسی شده‌اند؛ فقط الگوهای UI/interaction اقتباس می‌شوند، نه FileLoader، CDN یا رمزنگاری رسانهٔ تلگرام.


## مرحلهٔ ۵ — رسانه، فایل، تصویر، ویدئو و ویس

**وضعیت: پیاده‌سازی کد تکمیل و گیت خودکار سبز؛ تست دستی دستگاه واقعی همچنان باقی است.**

### انتقال و اتصال‌های انجام‌شده
- درگاه رسانه: TelegramMediaPortContract.kt، TelegramMediaPortMapper.kt و RozhinagramTelegramMediaGateway.kt.
- پنل پیوست با الگوی ChatAttachAlert.java و ChatAttachAlertPhotoLayout.java: TelegramAttachmentSheet.kt. گزینه‌های عکس، ویدئو، فایل، صوت، چند فایل/رسانه، نظرسنجی، استیکر، پیام زمان‌دار، زمان‌بندی و ارسال بی‌صدا به callbackهای موجود روژیناگرام متصل‌اند.
- انتخاب رسانه از Android Photo Picker و فایل از SAF انجام می‌شود؛ مجوز گستردهٔ حافظه اضافه نشده و URIهای انتخاب‌شده برای صف WorkManager مجوز خواندن پایدار می‌گیرند.
- MessengerMediaViewer.kt: نمایش تمام‌صفحه، pinch zoom/pan، جابه‌جایی swipe بین رسانه‌های گفتگو، caption، share و download.
- ویدئو با Media3، lifecycle-aware pause/resume، حفظ pause دستی، audio focus و Picture-in-Picture اجرا می‌شود.
- MessengerMediaCache.kt: کش دیسکی مشترک Media3؛ کلید/منبع کش بر اساس URL امضاشدهٔ رسانه scope می‌شود تا رسانهٔ کاربران مختلف با هم اشتباه نشود.
- ویس: ضبط موجود VoiceRecorder.kt با waveform ۶۴ نمونه‌ای، پخش مشترک Media3، seek و کنترل‌های play/pause از gateway.
- آپلود: AttachmentTransferStore و WorkManager/AttachmentUploadWorker از مسیر Supabase Storage حفظ شده‌اند؛ فهرست انتقال‌ها progress، pause، resume، cancel و retry دارد.
- دانلود: DownloadHistoryStore با DownloadManager، وضعیت/پیشرفت، لغو و retry تا زمانی که URL امضاشده معتبر باشد.
- تست‌های mapper رسانه و waveform و قواعد نقش‌های مرحلهٔ ۶ به مجموعهٔ تست خودکار افزوده شده‌اند.

### upstream و مجوز
- Telegram Android revision ثابت: 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7.
- منابع بررسی‌شده: PhotoViewer.java، ChatAttachAlert.java، ChatAttachAlertPhotoLayout.java، MediaController.java و ChatMessageCell.java.
- به‌علت اتصال شدید این کلاس‌ها به FileLoader، TLRPC، account/session و image pipeline تلگرام، لایهٔ تعامل/نمایش به‌صورت adaptation منسجم منتقل شده و سرویس‌های رسانه از gateway روژیناگرام استفاده می‌کنند. FileLoader، CDN و MTProto وارد برنامه نشده‌اند.
- انتساب و الزامات GPL-2.0-or-later در THIRD_PARTY_NOTICES.md ثبت شده‌اند.

### گیت نهایی CI مرحلهٔ ۵
- اجرا: https://github.com/amzlearn644-arch/AMZ/actions/runs/52753895187
- commit: a023dcc27ac9b23cc81361009787f0188ba702de
- build-and-test: success؛ backend-auth-validation: success.
- artifact: https://github.com/amzlearn644-arch/AMZ/actions/runs/52753895187/artifacts/18241214640
- اندازهٔ artifact: 29,450,118 بایت؛ SHA-256 فایل artifact: 2f6207ffa1d78a6541f48f9b1b6d3c877176f389457ad69afe5ffd88d586d5f1.
- این گیت کامپایل، unit test و assemble را تأیید می‌کند؛ انتقال واقعی فایل‌های بزرگ، بازیابی process-death، کیفیت پخش روی دستگاه و تست دو دستگاه هنوز به‌صورت دستی تأیید نشده‌اند.

---

## مرحلهٔ ۶ — گروه‌ها و کانال‌ها

<badge color="success">پیاده‌سازی و CI تکمیل شد</badge>

**وضعیت: مرحلهٔ ۶ از نظر پیاده‌سازی کد و گیت خودکار تکمیل است؛ تست دستی روی دستگاه‌های واقعی و حساب‌های مستقل پیش از انتشار باقی مانده است.**

### قابلیت‌های تکمیل‌شده
- **اعضا و نقش‌ها:** ردیف مشترک اعضا و نشان نقش‌ها با اقتباس از الگوی Telegram Android `ManageChatUserCell`؛ فهرست اعضا از یک درخواست گروهی پروفایل استفاده می‌کند و از N+1 جلوگیری می‌شود.
- **مدیریت گروه:** حذف عضو، ارتقا/تنزل مدیر، واگذاری مالکیت و تنظیم مجوزهای granular مدیر شامل مدیریت اعضا، موضوعات، دعوت‌ها، اطلاعات، پیام‌ها و حذف گروه.
- **سلسله‌مراتب امن:** مالک می‌تواند مدیران را مدیریت کند؛ مدیر دارای مجوز نمی‌تواند مدیر دیگر را حذف یا مدیریت کند؛ مالک قابل حذف/تنزل نیست. این محدودیت‌ها در RPC سمت سرور هم اعمال می‌شوند.
- **دعوت و درخواست عضویت:** ساخت لینک دعوت با انقضا و سقف استفاده، پیوستن از طریق لینک، تأیید/رد درخواست عضویت و کنترل مجوزهای لازم برای این عملیات.
- **پیش‌نمایش پیش از عضویت:** کانال یا گروه عمومی قبل از عضویت قابل مشاهده است؛ کلیک روی نتیجهٔ جستجو عضویت خودکار انجام نمی‌دهد و کاربر باید دکمهٔ عضویت را خودش انتخاب کند.
- **عمومی/خصوصی:** جستجوی عمومی فقط از RPCهای جستجوی عمومی گروه و کانال استفاده می‌کند؛ گروه خصوصی در جستجو نمایش داده نمی‌شود و دسترسی آن از مسیر دعوت کنترل می‌شود.
- **ارسال کانال:** رابط کاربری ارسال را برای مشترکان می‌بندد و RLS درج پیام نیز آن را در سمت سرور رد می‌کند. در schema فعلی کانال مدیر مستقل ندارد و فقط مالک کانال ناشر است؛ نقش‌های admin قدیمی کانال در migration به subscriber تبدیل شده‌اند. این محدودیت عمدی و هماهنگ با backend فعلی است.
- **قواعد قابل‌آزمون:** `TelegramConversationRules.kt` اکنون قواعد برچسب نقش، مجوز نمایش عملیات اعضا، مجاز بودن ارسال، قابلیت جستجوی عمومی و مدیریت دعوت/درخواست عضویت را پوشش می‌دهد؛ تست‌ها در `TelegramConversationRulesTest.kt` توسعه یافته‌اند.

### upstream و مرزبندی backend
- Telegram Android revision ثابت: `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`.
- منابع UI بررسی‌شده: `ChatUsersActivity.java` و `Cells/ManageChatUserCell.java`.
- اجزای نمایش اعضا و affordanceهای مدیریت با حفظ ساختار Kotlin/Compose اقتباس شده‌اند؛ BaseFragment، MessagesController، TLRPC، Telegram account/session و MTProto وارد پروژه نشده‌اند.
- Supabase RPC/RLS مرجع نهایی مجوزهاست. قواعد سمت کلاینت فقط برای نمایش/مخفی‌کردن کنترل‌ها هستند و جایگزین کنترل سمت سرور نیستند.
- هیچ migration یا تغییر schema در این مرحله اعمال نشد؛ قابلیت‌های backend از migrationهای موجود استفاده می‌کنند.

### گیت نهایی CI مرحلهٔ ۶
- اجرا: [52755258524](https://github.com/amzlearn644-arch/AMZ/actions/runs/52755258524)
- commit کد: `4bf487a389d3a67e3436b776851561c23c7c19cd`
- `build-and-test = success` و `backend-auth-validation = success`.
- APK آزمایشی: [Rozhinagram-TGPORT-debug](https://github.com/amzlearn644-arch/AMZ/actions/runs/52755258524/artifacts/18243675391)
- اندازه artifact: 29,449,983 بایت؛ SHA-256: `5925f8e29b493bb0db61076c38040d8895eb5ab5a52ad2037a2ad2617574796e`.

### تست‌های دستی باقی‌مانده پیش از انتشار
- دو حساب واقعی: مالک، مدیر با مجوزهای متفاوت و عضو عادی.
- تأیید اینکه مدیر فاقد مجوز نتواند عملیات را از UI یا RPC انجام دهد.
- لینک دعوت منقضی/سقف‌دار، درخواست عضویت و تأیید/رد توسط مدیر.
- جستجوی عمومی و عدم نمایش گروه خصوصی؛ پیش‌نمایش کانال بدون عضویت ناخواسته.
- جلوگیری از ارسال مشترک کانال و امکان ارسال مالک.
- تست RTL، دسترس‌پذیری، چرخش صفحه و بازیابی پس از خروج/ورود مجدد.

مرحلهٔ ۶ از نظر کد و CI تکمیل است؛ تا پایان تست‌های دستی، آن را «آمادهٔ انتشار نهایی» تلقی نکن.


---

## مرحلهٔ ۷ — تنظیمات، ظاهر و حریم خصوصی

**وضعیت: شروع شده؛ اولین برش ظاهر سراسری پیاده‌سازی شده و گیت خودکار آن سبز است.**

### اولین برش پیاده‌سازی
- صفحهٔ مستقل «ظاهر برنامه» در `MessengerAppearancePage.kt` اضافه و از صفحهٔ تنظیمات قابل دسترسی شد.
- انتخاب حالت روشن/تاریک و رنگ اصلی برنامه از یک صفحه انجام می‌شود؛ رنگ انتخابی از `MessengerChatStyleState` به MaterialTheme منتقل می‌شود و رنگ آیکون‌ها، دکمه‌ها و اجزای مشترک را یکپارچه می‌کند.
- پیش‌نمایش زندهٔ رابط اضافه شد؛ انتخاب‌ها در SharedPreferences دستگاه ذخیره می‌شوند و تنظیمات حساب یا Supabase را تغییر نمی‌دهند.
- `TelegramAppearanceRules.kt` محدودهٔ ایمن شاخص رنگ را کنترل می‌کند و تست واحد برای ورودی خارج از محدوده و palette خالی دارد.
- الگوی انتخاب تم، پالت رنگ و پیش‌نمایش از Telegram Android `ThemeActivity.java` در revision ثابت `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7` بررسی و به Compose اقتباس شد. سلول‌ها و فاصله‌گذاری تنظیمات از `TelegramSettingsComponents.kt` موجود استفاده می‌کنند.
- صفحهٔ تنظیمات فعلی، صفحهٔ حریم خصوصی Supabase، قفل برنامه، دستگاه‌ها، اعلان‌ها و صفحهٔ ظاهر چت حفظ شده‌اند؛ این مرحله هنوز آن‌ها را بازبینی و تکمیل می‌کند، نه اینکه آن‌ها را بازنویسی یا حذف کند.

### گیت CI اولین برش مرحلهٔ ۷
- اجرا: [52757020391](https://github.com/amzlearn644-arch/AMZ/actions/runs/52757020391)
- commit تأییدشده: `dfb35e33075ca3638169016308d9b93117867b26`
- `build-and-test = success` و `backend-auth-validation = success`.
- APK آزمایشی: [Rozhinagram-TGPORT-debug](https://github.com/amzlearn644-arch/AMZ/actions/runs/52757020391/artifacts/18243648120)
- اندازه artifact: 29,466,356 بایت؛ SHA-256: `173ce3113d7110a693e24cb453fa64b60b11a1c1abcdbb19e9b3c841e810cfd1`.

### ادامهٔ کار مرحلهٔ ۷
- تکمیل یکپارچگی تم سراسری و رنگ آیکون‌ها، و بررسی ماندگاری بعد از بستن/بازکردن برنامه.
- بازبینی گزینه‌های حریم خصوصی و تطبیق دقیق کنترل‌های UI با RPC/RLS واقعی؛ هیچ گزینهٔ امنیتی صرفاً نمایشی اضافه نشود.
- بررسی نشست‌ها و دستگاه‌های فعال، قفل برنامه، اعلان‌ها و داده/حافظه از منظر رفتار امن و تجربهٔ تلگرام.
- اقتباس بیشتر از اجزای آمادهٔ `SettingsActivity.java`، `ThemeActivity.java` و `PrivacySettingsActivity.java` فقط در جاهایی که از مدل حساب و Theme تلگرام جداشدنی باشند.
- تست‌های واحد برای قواعد حریم خصوصی، تم، رنگ و بازیابی تنظیمات؛ سپس CI و تست دستگاهی RTL، تغییر زبان بدون تغییر جهت چیدمان، چرخش و راه‌اندازی مجدد.

مرحلهٔ ۷ هنوز کامل نیست. این گیت فقط اولین برش ظاهر برنامه را کامپایل و تست کرده است؛ تست دستی و تکمیل حریم خصوصی/تنظیمات باقی مانده‌اند.


### ادامهٔ کار مرحلهٔ ۷ — حریم خصوصی و بازیابی ظاهر (برش دوم)

- `TelegramPrivacyRules.kt` و `TelegramPrivacyRulesTest.kt` اضافه شدند. تست‌ها مقادیر مجاز visibility، تعریف مخاطب در محصول، نمایش اطلاعات خصوصی، انتشار typing، رسید خواندن و استثنای پروفایل‌های دارای گفتگوی مشترک در جستجو را پوشش می‌دهند.
- `ChatRepository.updatePrivacySettings` اعتبارسنجی مشترک و قابل‌آزمون را به‌کار می‌برد؛ UI نیز مقادیر قدیمی/نامعتبر را قبل از نمایش normalize می‌کند.
- ذخیرهٔ حریم خصوصی اکنون CancellationException را دوباره پرتاب می‌کند و در مسیرهای موفق/ناموفق busy را در finally آزاد می‌کند.
- در `AMZMessengerTheme` یک race اصلاح شد: مقادیر accent، wallpaper و اندازهٔ فونت ابتدا از SharedPreferences بازیابی می‌شوند و فقط پس از پایان بازیابی اجازهٔ persist دارند؛ بنابراین SideEffect نخست نمی‌تواند مقادیر ذخیره‌شده را با defaultها جایگزین کند.
- ممیزی SQL انجام شد: `get_profile_view` آخرین بازدید را طبق visibility فیلتر می‌کند؛ bucket عکس خصوصی است و Storage policy آن را طبق visibility محدود می‌کند؛ `mark_conversation_read` رسیدها را فقط در صورت فعال بودن می‌سازد؛ سیاست Realtime وضعیت تایپ را با visibility محدود می‌کند؛ RLS جستجوی پروفایل، حساب غیرقابل‌جستجو را از کشف عمومی پنهان می‌کند اما خود کاربر و اعضای گفتگوی مشترک را نگه می‌دارد.
- «مخاطبین» در UI و تست‌ها به‌طور صریح یعنی کاربران دارای گفتگوی مستقیم مشترک؛ این معادل دسترسی به کل دفترچه تلفن دستگاه نیست.

### گیت CI برش دوم مرحلهٔ ۷
- اجرا: [52758619551](https://github.com/amzlearn644-arch/AMZ/actions/runs/52758619551)
- commit: `73ad36538e753fa4c9ccb625d81c390f87e4b294`
- `build-and-test = success` و `backend-auth-validation = success`.
- APK آزمایشی: [Rozhinagram-TGPORT-debug](https://github.com/amzlearn644-arch/AMZ/actions/runs/52758619551/artifacts/18244188606)
- اندازه artifact: 29,467,478 بایت؛ SHA-256: `b00e8493835e18889e2c3d33b59f0e10f9069fe7013c25000993fbeef59ea8a5`.

### موارد باقی‌ماندهٔ مرحلهٔ ۷
- تست دستگاهی واقعی برای ماندگاری تم/رنگ پس از force-stop و راه‌اندازی مجدد.
- بررسی همهٔ سطوح UI برای رنگ آیکون‌ها، کنترل‌های سیستم و حالت روشن/تاریک.
- تست چندحسابی واقعی برای آخرین بازدید، عکس خصوصی، typing، read receipts و جستجو.
- بازبینی دستگاه‌های فعال، قفل برنامه و اعلان‌ها در کنار تنظیمات حریم خصوصی.
- تکمیل تست‌های RTL/چرخش و عدم تغییر جهت چیدمان هنگام تغییر زبان.

مرحلهٔ ۷ همچنان در حال انجام است؛ این برش دوم در CI سبز است اما پذیرش دستگاهی هنوز انجام نشده است.


### ادامهٔ کار مرحلهٔ ۷ — قفل برنامه و ارقام فارسی/عربی

- `AppLockPinRules.kt` و تست‌های آن اضافه شدند تا رقم‌های فارسی و عربی هنگام ساخت/ورود PIN به ارقام ASCII یکسان‌سازی شوند.
- `AppLockStore` اکنون هنگام ذخیره و تأیید PIN از همین normalization استفاده می‌کند؛ بنابراین رمز ساخته‌شده با صفحه‌کلید فارسی با صفحه‌کلید انگلیسی نیز قابل ورود است.
- صفحهٔ قفل و صفحهٔ تنظیم قفل هر دو ورودی را پیش از اعتبارسنجی normalize می‌کنند. طول PIN همچنان ۶ تا ۱۲ رقم است؛ ذخیره‌سازی همچنان salted PBKDF2-HMAC-SHA256 با ۱۸۰٬۰۰۰ iteration و مقایسهٔ constant-time باقی مانده است.
- تست‌های واحد شامل ارقام فارسی، عربی، ورودی ترکیبی، حذف جداکننده‌ها و حدود طول PIN هستند.

### گیت CI قفل برنامه
- اجرا: [52759541122](https://github.com/amzlearn644-arch/AMZ/actions/runs/52759541122)
- commit: `45d669cfe996e4c6ee317d7af9bea556a0165eef`
- `build-and-test = success` و `backend-auth-validation = success`.
- APK آزمایشی: [Rozhinagram-TGPORT-debug](https://github.com/amzlearn644-arch/AMZ/actions/runs/52759541122/artifacts/18245410821)
- اندازه artifact: 29,467,782 بایت؛ SHA-256: `7e7b64b91cc15e843a216827efbe463e5588ed25d7badd57c807c32415632f1f`.

### تست‌های دستی باقی‌مانده
- ورود/تغییر/غیرفعال‌سازی PIN با صفحه‌کلید فارسی، عربی و انگلیسی روی دستگاه.
- قفل‌شدن بعد از رفتن برنامه به پس‌زمینه و بازگشت، و بازشدن با PIN و biometric.
- تست واقعی دو حساب برای حریم خصوصی و بررسی ظاهر در روشن/تاریک پس از force-stop.
- بررسی لغو نشست دستگاه دیگر و تأیید خروج آن در مهلت اعلام‌شده.

مرحلهٔ ۷ هنوز باز است؛ CI سبز، جایگزین تست دستگاهی و پذیرش امنیتی نیست.


## تصمیم اصلاح‌شدهٔ محصول — وفاداری بصری Telegram (۳۰ دسامبر ۲۰۲۶)

درخواست مالک پروژه روشن شد: هدف فقط «رابط الهام‌گرفته از تلگرام» نیست. هدف، کلون تجربه و رابط کاربری Telegram Android با برند Rozhinagram و Backend مستقل Supabase است. ظاهر فعلی هنوز به این معیار نرسیده و نباید به‌عنوان Telegram clone نهایی توصیف شود.

### معیار جدید پذیرش رابط
- نوار بالا، فهرست گفتگوها، drawer، تب‌ها، پروفایل، تنظیمات، صفحه گفتگو، composer، منوهای پیوست، انتخاب رسانه، انتخاب پیام، انیمیشن‌ها و رفتار پیمایش باید تا حد امکان از ساختار/کد واقعی Telegram Android در revision پین‌شده منتقل شوند.
- اولویت با انتقال خوشه‌های منسجم Java/View/RecyclerView از upstream است؛ فقط لایه‌های اتصال داده، حساب، ناوبری و ذخیره‌سازی که به Telegram account/MTProto وابسته‌اند با adapterهای Rozhinagram جایگزین می‌شوند.
- Compose-only بازسازی‌شده فقط وقتی پذیرفته است که انتقال مستقیم آن کلاس به‌علت وابستگی‌های عمیق یا ناسازگاری معماری توجیه فنی مستند داشته باشد؛ در آن حالت باید component contract، اندازه‌گیری بصری و منبع upstream دقیق ثبت شود.
- حفظ برند Rozhinagram، Supabase Auth/Postgres/Realtime/Storage، Pushy، ثبت‌نام بدون SMS، Persian RTL و اصلاحات قبلی الزامی است.
- کلاس‌ها و منابع مشتق‌شده از Telegram باید همراه copyright header، GPL-2.0-or-later، منبع/commit پین‌شده و متناظر source/license در توزیع منتشر شوند.
- «ظاهر هنوز شبیه Rozhinagram است» یک regression/acceptance issue باز است؛ مراحل بعدی باید به‌جای بستن صرفاً بر اساس CI، معیار بصری و رفتاری Telegram parity هم داشته باشند.

### وضعیت نهایی مرحلهٔ ۷
- از نظر پیاده‌سازی کد و CI، مرحلهٔ ۷ بسته شد؛ این به معنی پذیرش دستگاهی نیست.
- اجرای CI نهایی: [52760219895](https://github.com/amzlearn644-arch/AMZ/actions/runs/52760219895) — build-and-test و backend-auth-validation موفق.
- آخرین APK با اصلاحات آیکون اعلان/لغو Coroutine در گیت مرحلهٔ ۸: [52761551874](https://github.com/amzlearn644-arch/AMZ/actions/runs/52761551874) — هر دو job موفق؛ artifact [Rozhinagram-TGPORT-debug](https://github.com/amzlearn644-arch/AMZ/actions/runs/52761551874/artifacts/18245877206)، 29,469,099 بایت، SHA-256 `537f5ee38ad42acda02482045e8c8d282df1bf26fa17700d25a27dfc7da2b325`.
- تست دستی گوشی برای biometric، force-stop/restart، دو حساب و لغو نشست‌ها هنوز توسط کاربر/دستگاه واقعی لازم است؛ ادعای تست فیزیکی نشده است.

## مرحلهٔ ۸ — اعلان‌ها و اجرای پس‌زمینه با Pushy (شروع)

### برش اول
- آیکون اختصاصی تک‌رنگ اعلان Rozhinagram اضافه شد و PushReceiver از آیکون foreground عمومی به آن منتقل شد.
- NotificationActionReceiver اکنون CancellationException را دوباره پرتاب می‌کند؛ لغو عملیات دیگر به‌اشتباه به‌عنوان خطای عادی بلعیده نمی‌شود.
- بررسی منبع Telegram Android انجام شد: `NotificationsController.java` و `NotificationsSettingsActivity.java` در revision پین‌شده. الگوهای گروه‌بندی اعلان، کانال‌ها، visibility خصوصی، پاسخ سریع و تنظیمات بررسی می‌شوند؛ Telegram account/MTProto notification backend وارد نمی‌شود.
- Pushy، Edge Function `notify-message`، WorkManager، device registration، mute/block/preferences و suppress کردن اعلان فقط در گفتگوی باز حفظ می‌شوند.

### گیت CI برش اول مرحلهٔ ۸
- اجرا: [52761551874](https://github.com/amzlearn644-arch/AMZ/actions/runs/52761551874) — هر دو job موفق.
- artifact: `Rozhinagram-TGPORT-debug`, 29,469,099 bytes.
- SHA-256: `537f5ee38ad42acda02482045e8c8d282df1bf26fa17700d25a27dfc7da2b325`.

### ادامهٔ مرحلهٔ ۸
- audit ثبت/به‌روزرسانی token، reinstall، logout/revoke و Pushy boot/restart.
- بررسی notification channels و grouping per conversation، unread count و Android 13+ permission behavior.
- بررسی cold-start action reply و mark-as-read با Supabase session restoration.
- تست چند دستگاه/چند حساب، foreground chat suppression، app background و force-stop؛ تحویل push در force-stop وابسته به رفتار Android/Pushy/OEM است و باید روی دستگاه واقعی تأیید شود.


## شروع انتقال جدی‌تر رابط اصلی Telegram — برش اول Dialogs shell

در پاسخ به تأکید مالک پروژه، معیار ظاهری از این تاریخ به بعد «حفظ ظاهر فعلی Rozhinagram» نیست؛ معیار، بیشترین وفاداری ممکن به Telegram Android است. می‌توان بخش‌های فعلی Compose را در صورت نیاز حذف و با خوشه‌های واقعی Android View/RecyclerView تلگرام جایگزین کرد. تنها هویت محصول و مرزهای backend/حساب مستقل حفظ می‌شوند.

### تغییر پیاده‌شده در صفحهٔ اصلی
- نوار بالای صفحه از عنوان/آواتار حساب به عنوان ثابت Rozhinagram با ساختار ActionBar تلگرام تغییر کرد.
- نوار ناوبری پایین و FAB اختصاصی حذف شدند؛ دسترسی به بخش‌های مخاطبین، تماس‌ها، پیام‌های ذخیره‌شده و تنظیمات از Drawer انجام می‌شود.
- دکمهٔ جستجو و ساخت پیام جدید در ActionBar قرار گرفتند؛ شروع چت جدید با affordance قلم/compose شبیه Telegram انجام می‌شود.
- قابلیت‌های گروه جدید، کانال جدید، بایگانی، انتخاب چند گفتگو، mute و حذف گروهی حفظ شدند.
- وضعیت اتصال دیگر در عنوان ActionBar نمایش داده نمی‌شود؛ این نوار به‌عنوان عنوان محصول رفتار می‌کند.
- Drawer، stories rail و folder tabs فعلاً باقی مانده‌اند؛ ادامهٔ کار باید اندازه‌گیری بصری و رفتاری بیشتری روی DialogsActivity/ActionBar/DialogsAdapter/DialogCell انجام دهد.

### بررسی مستقیم upstream
- `DialogsActivity.java` در commit پین‌شده: 757,869 بایت؛ وابستگی مستقیم به Telegram controllers، TLRPC، fragments، account/session، NotificationCenter و مجموعهٔ بزرگی از UI components دارد.
- `DialogCell.java` در commit پین‌شده: حدود 342 KB؛ وابستگی‌های زیادی به MessageObject, ImageReceiver, Theme, Stories, Reactions, TLRPC و controllerهای تلگرام دارد.
- `DialogsAdapter.java` نیز به MessagesController, TLRPC, UserConfig و Telegram-specific cell types وابسته است.
- به همین دلیل انتقال کور این سه فایل بدون وابستگی‌هایشان وارد کردن backend و حساب تلگرام را به‌دنبال دارد. در این برش، ساختار shell و affordances از DialogsActivity/ActionBar اقتباس شدند؛ انتقال واقعی DialogCell/Adapter به‌صورت خوشه‌ای و با adapter دادهٔ Supabase، کار بعدی است. این محدودیت مستند است و ادعای کپی کامل کلاس‌ها نمی‌شود.

### گیت این برش
- تغییرات: `HomeScreen.kt` — عنوان ActionBar، حذف bottom navigation/FAB، drawer-first navigation و compose action.
- این تغییر نیازمند اجرای CI تازه است؛ تا پایان build/test نباید APK جدید یا موفقیت تست اعلام شود.


## اجرای برش اول انتقال عمیق رابط فهرست گفتگوها (۳۰ دسامبر ۲۰۲۶)

درخواست مالک پروژه به‌روزرسانی شد: شباهت حداکثری به Telegram Android از حفظ ظاهر فعلی Rozhinagram مهم‌تر است. رابط فعلی قابل جایگزینی است؛ برند Rozhinagram و backend مستقل Supabase/Pushy حفظ می‌شود.

### بررسی upstream
- فایل‌های رسمی در revision پین‌شده بررسی شدند:
  - `TMessagesProj/src/main/java/org/telegram/ui/DialogsActivity.java`
  - `TMessagesProj/src/main/java/org/telegram/ui/Cells/DialogCell.java`
  - `TMessagesProj/src/main/java/org/telegram/ui/Adapters/DialogsAdapter.java`
- `DialogCell.java` یک Android View بزرگ است و به `MessagesController`, `TLRPC`, `ImageReceiver`, `Theme`, `NotificationCenter`, `StoriesController` و تعداد زیادی helper وابسته است. انتقال خام آن به اپ فعلی Compose/Supabase بدون آوردن کل زیرساخت Telegram قابل build یا استفاده نیست و آوردن آن زیرساخت، backend و session stack اشتباه را وارد می‌کند.
- بنابراین اولین برش، انتقال ساختار و metricهای ردیف استاندارد گفتگو به adapter presentation فعلی است؛ کار بعدی باید به انتقال واقعی خوشهٔ Java/View و ساخت adapter داده‌ای برسد، نه صرفاً بازنویسی Compose.

### تغییر اجراشده
- فایل `android-messenger/app/src/main/java/com/amz/messenger/TelegramDialogCell.kt` در commit `0a05eda274080adc7409a848ac34922e5d838363` اصلاح شد.
- ارتفاع استاندارد ردیف به 70dp (مطابق `DialogCell.heightDefault` upstream)، آواتار به 55dp، شروع ناحیهٔ متن به 72dp، فاصله‌ها و اندازهٔ متن نزدیک‌تر به چیدمان تلگرام تنظیم شد.
- آیکون نوع گفتگو از کنار نام حذف شد تا ردیف شبیه فهرست گفتگوهای Telegram باشد؛ وضعیت بی‌صدا، تأیید حساب، انتخاب، شمارندهٔ خوانده‌نشده و وضعیت ارسال باقی ماندند.
- این تغییر یک adaptation اندازه/چیدمان است؛ ادعای کپی کامل `DialogCell.java` یا برابری بصری کامل نمی‌شود.

### گیت بعدی
- انتقال فهرست گفتگو به RecyclerView/ViewHolder بومی و adapter مستقل از Compose، با mapper از `ConversationItem`.
- بازسازی toolbar، search، archive, pinned rows و swipe actions با رفتار upstream.
- مقایسهٔ تصویری روی دستگاه با Telegram Android؛ CI به‌تنهایی معیار پذیرش بصری نیست.
- تا قبل از build/test و تست دستگاهی، این برش «در حال توسعه» باقی می‌ماند.


## تصمیم معماری قطعی — کلاینت Telegram با Backend مستقل Supabase

درخواست نهایی مالک پروژه:
- از سورس و رابط رسمی Telegram Android تا حد امکان مستقیم استفاده شود؛ هدف، بیشترین شباهت ممکن به خود Telegram Android است و حفظ UI فعلی Rozhinagram اولویت ندارد.
- **Supabase فعلی باید حفظ شود.** کاربران، حساب‌ها، پیام‌ها، گروه‌ها، کانال‌ها و رسانه‌ها نباید به سرورهای تلگرام منتقل شوند و کاربران نباید برای کار با Rozhinagram به حساب تلگرام یا MTProto وابسته باشند.
- Pushy حفظ می‌شود.
- هویت برنامه Rozhinagram باقی می‌ماند.
- ورود مستقل موجود (شماره + نام کاربری/شناسه + رمز عبور، بدون SMS/OTP) حفظ می‌شود.
- سرور رسمی Telegram، Telegram API ID/Hash، Telegram account login و Telegram MTProto در runtime این محصول استفاده نمی‌شوند.

### پیامد فنی
Telegram Android یک کلاینت یکپارچه و وابسته به MTProto/TLRPC/Controllers/SQLite و سرویس‌های خودش است؛ نمی‌توان صرفاً endpointها را عوض کرد و انتظار داشت کلاینت بدون adapter و تغییر معماری با Supabase کار کند. باید:
1. لایهٔ presentation و widgetهای واقعی تلگرام تا حد امکان حفظ/منتقل شوند.
2. مرزهای داده و حساب تلگرام شناسایی و با repository/adapterهای Supabase جایگزین شوند.
3. قراردادهای realtime، پیام، media, group/channel, profile, search, privacy و push برای Rozhinagram پیاده‌سازی شوند.
4. از وارد کردن TLRPC/MTProto یا session تلگرام به runtime جلوگیری شود.
5. رفتارها و نماها با Telegram Android مرجع، از نظر بصری و تعاملی مقایسه شوند.
6. هر تغییر schema/backend فقط با حفظ داده‌های فعلی و مهاجرت سازگار انجام شود.

### معیار پذیرش
- حفظ حساب‌ها و داده‌های Supabase فعلی و عدم وابستگی به Telegram account.
- استفادهٔ واقعی از کلاس‌ها و اجزای upstream در هرجا که وابستگی‌ها قابل جداسازی‌اند؛ adaptation دستی فقط با توجیه فنی مستند.
- برابری بصری/رفتاری نزدیک به Telegram Android، نه صرفاً رنگ/چیدمان الهام‌گرفته.
- build/test، تست Supabase و Pushy و تست دستگاهی برای هر خوشهٔ انتقال.
- GPL-2.0-or-later، attribution و انتشار source متناظر برای کدهای مشتق‌شده.

## انتقال مستقیم اولین اجزای کد رسمی تلگرام به Runtime — ۱ ژانویهٔ ۲۰۲۷

این برش برخلاف اقتباس‌های قبلی فقط بازسازی ظاهری نیست؛ دو کلاس واقعی از upstream به سورس اپ وارد شده و در رابط فعلی استفاده می‌شوند.

### فایل‌های منتقل‌شده از upstream
منبع: `TelegramMessenger/Telegram-Android`، revision پین‌شده `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`:
- `TMessagesProj/src/main/java/org/telegram/ui/Components/ButtonBounce.java` → `android-messenger/app/src/main/java/org/telegram/ui/Components/ButtonBounce.java`
- `TMessagesProj/src/main/java/org/telegram/ui/Components/CubicBezierInterpolator.java` → `android-messenger/app/src/main/java/org/telegram/ui/Components/CubicBezierInterpolator.java`

کدها با package اصلی upstream و header انتساب/مجوز وارد شده‌اند. این دو کلاس به MTProto یا Telegram account وابسته نیستند.

### اتصال به رابط Rozhinagram
- `TelegramBounceIconButton.kt` یک Android View واقعی را داخل Compose میزبانی می‌کند.
- View مستقیماً از upstream `ButtonBounce` و `CubicBezierInterpolator` برای scale/press/release استفاده می‌کند.
- دکمه‌های منو، جستجو و ساخت پیام جدید در ActionBar صفحهٔ گفتگوها از این View استفاده می‌کنند.
- بردارهای منو، جستجو، compose و close در منابع اندروید اضافه شدند.
- حساب، فهرست گفتگو، جستجو و عملیات همچنان به repositoryهای فعلی Supabase متصل‌اند؛ هیچ مسیر MTProto اضافه نشده است.

### وضعیت این برش
- سورس upstream به‌صورت مستقیم در مسیر Runtime اپ وارد شده است.
- تغییر HomeScreen و منابع آیکون ثبت شده است.
- گیت build/unit-test این تغییر هنوز باید در CI جدید تأیید شود؛ تا قبل از نتیجهٔ موفق، این برش build-verified محسوب نمی‌شود.
- این یک خوشهٔ کوچک و کم‌وابستگی است، نه انتقال کامل ActionBar یا DialogCell. مرحلهٔ بعد انتقال یک خوشهٔ بزرگ‌تر Android View/RecyclerView از Telegram با adapter داده‌ای Supabase است.
### CI gate — direct-source ActionBar slice
- Workflow run: [53190678812](https://github.com/amzlearn644-arch/AMZ/actions/runs/53190678812) — `build-and-test` and `backend-auth-validation` both succeeded.
- Debug artifact: `Rozhinagram-TGPORT-debug`, 29,472,204 bytes.
- SHA-256: `1cffe596a84e10fe5a21b85d6275ef31c0a8045a451864c7d58cb88a41ab7665`.
- The first run exposed a missing Kotlin import; the import was fixed and the final run above passed. Device-level interaction and screenshot comparison remain outstanding.
## Dialogs list — native RecyclerView pipeline — 2027-01-01

### Scope implemented
- Replaced the main Chats tab's Compose `LazyColumn` with a native AndroidX `RecyclerView` host.
- Added `TelegramDialogsRecycler.kt`: `ListAdapter`, `DiffUtil.ItemCallback`, stable entry keys, ComposeView-backed view holders and parent-composition ownership.
- Added a Supabase-to-dialog-list boundary using `TelegramDialogsEntry.Conversation(ConversationItem)`. The adapter never accepts Telegram TLObjects or controller objects.
- Kept folders, stories rail, loading/empty states, conversation preview, unread badges, selected-chat state, long-press selection and existing click actions in the same list.
- Added `TelegramRecyclerItemsEnterAnimator.kt`, a focused adaptation of upstream Telegram `RecyclerItemsEnterAnimator.java`; its alpha/stagger behavior uses the already imported upstream `CubicBezierInterpolator`.
- Added unit tests for DiffUtil identity/content behavior and fixed header-row keys.

### Upstream source and limits
- Reference: `DialogsActivity.java`, `DialogsAdapter.java`, `RecyclerItemsEnterAnimator.java` at pinned revision `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`.
- Full upstream `DialogsAdapter` and `DialogCell` are tightly coupled to `MessagesController`, `TLRPC`, Telegram account state and Telegram-specific view classes; they were not copied blindly. The new RecyclerView/DiffUtil pipeline reproduces the reusable list boundary while retaining the existing `ConversationItem`/Supabase data contract.
- `TelegramDialogCell.kt` remains the current row renderer in this slice; the next target is a larger native dialog-cell rendering cluster.

### Verification
- Automated build/unit tests are pending the CI run for the current implementation commit.
- Physical device scroll, selection, TalkBack and RTL verification remain outstanding.
## Native dialog-cell rendering — 2027-01-01

### Implemented
- Added `TelegramDialogCellView.kt`, a native Android `LinearLayout` row used directly by the RecyclerView adapter for conversation entries; folder/story/loading/empty entries remain ComposeView rows.
- Migrated avatar, title, verified/muted indicators, preview, delivery ticks, timestamp, unread counter, selection state, click and long-press handling to native Android Views.
- Avatar image loading uses the app's existing Coil 3 singleton loader and existing Supabase signed avatar URL; no second cache or media backend was introduced.
- Added delivery-status listeners to `MessageStatusStore` so native rows update SENT/DELIVERED/READ ticks without waiting for a full list refresh.
- Selection and theme changes explicitly rebind visible native rows; conversation data changes still flow through ListAdapter/DiffUtil.
- Cell spacing follows the upstream Telegram DialogCell information hierarchy and common metrics (avatar inset, 70dp row, message column offset).

### Upstream boundary
- Reviewed upstream `DialogCell.java` at pinned revision `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`.
- The complete upstream class is very large and coupled to Telegram `MessagesController`, `TLRPC`, `ImageReceiver`, `Theme`, stories, reactions, and Telegram account/session state. Copying it into this Supabase app would introduce a second incompatible messaging runtime, so it was not imported.
- The new native cell is a Rozhinagram implementation following the reusable visual hierarchy and layout metrics; it is not represented as an unmodified Telegram source import. Existing direct upstream imports (`ButtonBounce`, `CubicBezierInterpolator`) remain in active runtime use.

### Verification
- CI for this native-cell slice is pending. Device comparison and accessibility checks are still required.

## ادامهٔ جایگزینی گستردهٔ رابط با اجزای واقعی Telegram Android — ۲ ژانویهٔ ۲۰۲۷

این برش بعد از تصمیم مالک پروژه برای اولویت‌دادن به تجربهٔ خود Telegram Android انجام شد. هدف، حذف تدریجی UI قبلی است؛ نه تغییر backend یا انتقال حساب‌ها به تلگرام.

### تغییرهای انجام‌شده در این خوشه
- صفحهٔ تنظیمات اصلی از RecyclerView و کلاس upstream واقعی `TextDetailSettingsCell` استفاده می‌کند؛ جست‌وجوی تنظیمات، گروه‌بندی حساب/چت/حریم خصوصی/اعلان/داده/ظاهر و callbackهای مستقل باقی مانده‌اند.
- نوار بالای صفحات فرعی با Android View و الگوی ActionBar تلگرام پیاده‌سازی شده است.
- صفحهٔ پروفایل خود کاربر و پروفایل مخاطب به ساختار Native Android View منتقل شده‌اند؛ گالری عکس و کنترل‌های ویرایش از repository فعلی استفاده می‌کنند.
- صفحهٔ حریم خصوصی با کنترل‌های Native Android View و ذخیره‌سازی فعلی Supabase جایگزین شده است.
- نوار ابزار گفتگو Native Android View است و از `ButtonBounce` رسمی تلگرام برای بازخورد لمس استفاده می‌کند.
- ورودی متن گفتگو یک Android `EditText` مستقل با ابعاد، چندخطی‌شدن، RTL و رفتار selection نزدیک به الگوی تلگرام است؛ تلاش برای اتصال مستقیم `EditTextBoldCursor` به‌دلیل وابستگی آن به `EditTextEffects` و کلاس‌های blur/theme خارج از ماژول فعلی بود و پس از شکست CI برگشت داده شد.
- پنل ایموجی/استیکر/GIF دارای تب‌های مستقل و تاریخچهٔ ایموجی است. ارسال استیکرهای فعلی از مسیر پیام Supabase و انتخاب GIF از مسیر فایل/آپلود موجود استفاده می‌کند.

### مرزهایی که هنوز تکمیل نشده‌اند
- پنل استیکر فعلی مجموعه‌ای از استیکرهای Unicode/emoji است، نه فروشگاه یا موتور کامل استیکر تلگرام با پک‌های متحرک، نصب پک، استیکرهای ویدیویی و custom emoji.
- GIF از فایل انتخاب‌شده در دستگاه ارسال می‌شود؛ جست‌وجوی GIF آنلاین تلگرام قابل انتقال مستقیم نیست چون `EmojiView` رسمی به `BaseFragment`, `TLRPC`, `MediaDataController`, `NotificationCenter` و نتایج Bot API/MTProto وابسته است.
- Timeline از RecyclerView و adapter مدل مستقل Rozhinagram استفاده می‌کند، اما renderer کامل `ChatMessageCell` تلگرام هنوز منتقل نشده؛ آن کلاس به `MessageObject`, `TLRPC`, `MessagesController`, `Theme` و سرویس‌های رسانه/حساب تلگرام وابستگی عمیق دارد.
- تماس تلگرامی، Bot API، inline bots، مدیریت کامل پک استیکر و بعضی تنظیمات اختصاصی تلگرام در این backend پیاده‌سازی نشده‌اند.
- تغییر شماره/نام کاربری همچنان باید از مسیر امن و اتمیک backend انجام شود؛ این UI نباید مستقیماً هویت را در دیتابیس تغییر دهد.

### منبع upstream و مجوز
- Telegram Android revision: `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`.
- اجزای مستقیم فعال در runtime شامل `TextDetailSettingsCell`, `ButtonBounce` و `CubicBezierInterpolator` هستند. `EditTextBoldCursor` فقط بررسی شد و وارد runtime نشده است.
- منبع `EditTextBoldCursor.java`: `TMessagesProj/src/main/java/org/telegram/ui/Components/EditTextBoldCursor.java`.
- فایل اتصال Rozhinagram: `android-messenger/app/src/main/java/com/amz/messenger/telegramport/TelegramNativeMessageInput.kt`.
- انتساب و مجوز GPL-2.0-or-later در `THIRD_PARTY_NOTICES.md` ثبت شده است.

### گیت CI
- آخرین گیت کامل موفق: [workflow 53202245766](https://github.com/amzlearn644-arch/AMZ/actions/runs/53202245766) روی commit `3ec8609109a494ca02f865a286fc05ed363a40e2`.
- هر دو job یعنی `build-and-test` و `backend-auth-validation` موفق شدند.
- Artifact آزمایشی: `Rozhinagram-TGPORT-debug`, حجم 29,538,921 بایت؛ SHA-256: `c522131fccd07a52edf24a56580b24aaca2b258373c52668212aa986b29eeee5`؛ [دانلود از GitHub Actions](https://github.com/amzlearn644-arch/AMZ/actions/runs/53202245766/artifacts/18427256096).
- مرحلهٔ Release signing اجرا شد اما به‌دلیل ثبت‌نشدن چهار Secret لازم، ساخت Release امضاشده عمداً Skip شد. این Artifact فقط Debug است.
- تلاش برای ادغام مستقیم `EditTextBoldCursor` در commit `79d2810` با خطای نبودن کلاس/زنجیرهٔ وابستگی در app module شکست خورد؛ تغییر در commit `e8f1cb08d42be59e3e84096856ada78d647f44a9` برگشت داده شد. این مورد به‌عنوان جزء منتقل‌شده گزارش نمی‌شود.
- تست روی دستگاه واقعی، مقایسهٔ screenshot با Telegram و تست چندحسابی هنوز انجام نشده است.

### وضعیت کلی
این خوشه از نظر CI خودکار موفق است، اما مهاجرت کامل کلاینت تکمیل نشده است. مرحلهٔ بعدی باید روی یکپارچگی timeline/message renderer، رفتار context menu و جزئیات composer متمرکز باشد، بدون واردکردن MTProto یا تغییر سرور Supabase.

## پایدارسازی امضای نسخه‌های انتشار — ۲ ژانویهٔ ۲۰۲۷

درخواست مالک پروژه برای داشتن یک کلید ثابت انتشار ثبت و زیرساخت آن آماده شد:
- `android-messenger/app/build.gradle.kts` مقادیر امضا را از Gradle properties یا متغیرهای محیطی می‌خواند.
- workflow آزمایشی، در صورت وجود چهار Secret امضا، علاوه بر APK آزمایشی یک APK از نوع Release نیز می‌سازد و با نام `Rozhinagram-TGPORT-release-signed` آپلود می‌کند.
- فایل‌های keystore و key container در `.gitignore` قرار گرفتند؛ کلید خصوصی نباید وارد Git شود.
- نام Secretهای لازم: `ROZHINAGRAM_KEYSTORE_BASE64`, `ROZHINAGRAM_STORE_PASSWORD`, `ROZHINAGRAM_KEY_ALIAS`, `ROZHINAGRAM_KEY_PASSWORD`.
- تا وقتی مالک keystore را در GitHub Actions Secrets ثبت نکند، workflow فقط APK آزمایشی Debug می‌سازد؛ وجود signing config به‌تنهایی به معنی APK امضاشده نیست.

**نکتهٔ به‌روزرسانی:** امضای ثابت برای نصب نسخهٔ جدید روی نسخهٔ قبلی لازم است، اما به‌تنهایی حجم دانلود APK را کم نمی‌کند. نصب مستقیم APK معمولاً کل APK جدید را دریافت می‌کند؛ تحویل delta واقعی به زیرساخت توزیع مثل Android App Bundle/Google Play یا updater اختصاصی نیاز دارد. چون نسخه‌های CI فعلی Debug هستند و کلید انتشار قبلی در سوابق پروژه ثبت نشده، اولین Release با کلید ثابت جدید مبنای امضاهای بعدی خواهد بود و ممکن است برای جایگزینی نصب Debug قبلی، یک‌بار حذف/نصب مجدد لازم شود.

 
## انتقال دقیق‌تر حباب پیام از Telegram Android — ۲ ژانویهٔ ۲۰۲۷

به‌جای بازطراحی حدسی شکل حباب، مسیر رسم پیام متنی از تابع
`MessageDrawable.generatePath(...)` در نسخهٔ pin‌شدهٔ Telegram Android بررسی و
به Compose منتقل شد.

- فایل اجرایی: `android-messenger/app/src/main/java/com/amz/messenger/TelegramMessageBubbleShape.kt`
- مسیرهای ورودی و خروجی جدا هستند؛ گوشه‌های پیام اول/میانی/آخر گروه با شعاع‌های
  متفاوت ساخته می‌شوند.
- ابعاد هندسی برگرفته از upstream: حاشیهٔ ۲dp، شعاع اصلی ۱۷dp، شعاع اتصال ۶dp،
  شانهٔ دنباله ۸dp و قوس دنبالهٔ نامتقارن تلگرام.
- پیام‌های رسانه‌ای دنبالهٔ متن ندارند و گوشه‌های کامل خود را حفظ می‌کنند.
- منطق پیام، شناسه‌ها، واکنش‌ها، وضعیت ارسال/خواندن، انتخاب، ویرایش، حذف، فایل‌ها
  و بارگذاری تاریخچه همچنان از مدل و Supabase خود Rozhinagram استفاده می‌کنند.
- این انتقال فقط هندسهٔ مسیر است؛ Drawable کامل تلگرام با shaderهای wallpaper،
  blur، سایه‌های NinePatch، گرادیان متحرک و Theme.ResourcesProvider هنوز منتقل نشده.
- انتساب منبع و مجوز GPL در `THIRD_PARTY_NOTICES.md` و جدول تطبیق ثبت شده است.

این تغییر به‌تنهایی مهاجرت کامل ChatMessageCell نیست. پس از CI باید رندر بصری در
گوشی و مقایسهٔ screenshot با Telegram انجام شود؛ تست دستگاهی در این محیط در دسترس نیست.
