#include <QApplication>
#include <QMainWindow>
#include <QWidget>
#include <QVBoxLayout>
#include <QHBoxLayout>
#include <QLabel>
#include <QPushButton>
#include <QTreeWidget>
#include <QHeaderView>
#include <QMessageBox>
#include <QProcess>
#include <QProgressBar>
#include <QDateTime>
#include <QRegularExpression>
#include <QTextEdit>
#include <QGroupBox>
#include <QFrame>
#include <QScrollArea>
#include <windows.h>
#include <shellapi.h>

struct CommandResult { QString output; int exitCode = -1; bool timedOut = false; };

static CommandResult runCommand(const QString &program, const QStringList &args, int timeoutMs = 12000) {
    QProcess p;
    p.setProcessChannelMode(QProcess::MergedChannels);
    p.start(program, args);
    if (!p.waitForStarted(3000)) return {p.errorString(), -1, false};
    if (!p.waitForFinished(timeoutMs)) {
        p.kill();
        p.waitForFinished(1000);
        return {QStringLiteral("زمان اجرای دستور تمام شد"), -1, true};
    }
    return {QString::fromLocal8Bit(p.readAll()), p.exitCode(), false};
}

static QString runCmd(const QString &command, int timeoutMs = 12000) {
    const auto r = runCommand("cmd.exe", {"/d", "/c", command}, timeoutMs);
    return r.output;
}

static bool elevatedCommand(const QString &command) {
    const std::wstring args = L"/d /c " + command.toStdWString();
    const auto result = reinterpret_cast<INT_PTR>(
        ShellExecuteW(nullptr, L"runas", L"cmd.exe", args.c_str(), nullptr, SW_SHOWNORMAL));
    return result > 32;
}

class MainWindow final : public QMainWindow {
    QTreeWidget *checks = nullptr;
    QLabel *summary = nullptr;
    QLabel *subtitle = nullptr;
    QProgressBar *progress = nullptr;
    QTextEdit *log = nullptr;
    int problems = 0, warnings = 0, passed = 0;

    void addResult(const QString &area, const QString &status, const QString &detail, const QString &fix = {}) {
        auto *item = new QTreeWidgetItem(checks);
        item->setText(0, area);
        item->setText(1, status);
        item->setText(2, detail);
        item->setText(3, fix);
        if (status == QStringLiteral("مشکل")) {
            item->setForeground(1, QColor("#ff7373")); ++problems;
        } else if (status == QStringLiteral("هشدار") || status == QStringLiteral("نامشخص")) {
            item->setForeground(1, QColor("#f5bd62")); ++warnings;
        } else {
            item->setForeground(1, QColor("#65d6a0")); ++passed;
        }
        log->append(QString("[%1] %2 — %3").arg(QDateTime::currentDateTime().toString("HH:mm:ss"), area, detail));
    }

    QString getGateway() {
        auto r = runCommand("powershell.exe", {"-NoProfile", "-Command",
            "(Get-NetRoute -DestinationPrefix '0.0.0.0/0' -ErrorAction SilentlyContinue | Sort-Object RouteMetric | Select-Object -First 1 -ExpandProperty NextHop)"});
        QString g = r.output.trimmed().split('\n').value(0).trimmed();
        if (g.contains(QRegularExpression(R"(^\d{1,3}(\.\d{1,3}){3}$)"))) return g;
        return {};
    }

    int successfulPings(const QString &host, int count = 4) {
        const QString out = runCmd(QString("ping -n %1 -w 1100 %2").arg(count).arg(host), count * 1800 + 3000);
        return out.count(QRegularExpression("TTL=", QRegularExpression::CaseInsensitiveOption));
    }

    void updateSummary() {
        summary->setText(QString("نتیجه بررسی:  %1 مشکل   •   %2 هشدار   •   %3 سالم")
                         .arg(problems).arg(warnings).arg(passed));
        summary->setStyleSheet("font-size:16px;font-weight:700;color:#e8edf7;padding:8px;");
        subtitle->setText(problems ? "چند مورد نیاز به رسیدگی دارد. جزئیات و راهکار هر مورد را در فهرست ببین."
                                  : (warnings ? "اتصال برقرار است؛ موارد هشدار را برای بهبود بررسی کن."
                                              : "در بررسی‌های انجام‌شده مشکل مهمی پیدا نشد."));
    }

    void runDiagnostics() {
        checks->clear(); log->clear(); problems = warnings = passed = 0;
        progress->setRange(0, 0);
        subtitle->setText("در حال بررسی شبکه، لطفاً چند لحظه صبر کن...");
        QApplication::processEvents();

        const QString wifi = runCmd("netsh wlan show interfaces", 8000);
        if (wifi.contains("SSID", Qt::CaseInsensitive) && !wifi.contains("There is no wireless interface", Qt::CaseInsensitive)) {
            const auto sig = QRegularExpression(R"(Signal\s*:\s*(\d+)%?)", QRegularExpression::CaseInsensitiveOption).match(wifi);
            const auto channel = QRegularExpression(R"(Channel\s*:\s*(\d+))", QRegularExpression::CaseInsensitiveOption).match(wifi);
            const auto rx = QRegularExpression(R"(Receive rate \(Mbps\)\s*:\s*([\d.]+))", QRegularExpression::CaseInsensitiveOption).match(wifi);
            QString d = "رابط وای‌فای شناسایی شد";
            if (sig.hasMatch()) {
                const int s = sig.captured(1).toInt();
                d += QString("؛ قدرت سیگنال %1٪").arg(s);
                addResult("قدرت سیگنال Wi-Fi", s < 40 ? "هشدار" : "سالم", d, s < 40 ? "مودم را نزدیک‌تر کن یا آنتن/جای دانگل را تغییر بده." : "");
            } else addResult("قدرت سیگنال Wi-Fi", "نامشخص", "ویندوز قدرت سیگنال را گزارش نکرد؛ مجوز Location را بررسی کن.");
            if (channel.hasMatch()) addResult("کانال وای‌فای", "سالم", QString("کانال %1").arg(channel.captured(1)), "در باند 2.4GHz کانال‌های 1، 6 یا 11 معمولاً انتخاب‌های مناسبی هستند.");
            if (rx.hasMatch()) {
                const double rate = rx.captured(1).toDouble();
                addResult("سرعت لینک Wi-Fi", rate < 24 ? "هشدار" : "سالم",
                          QString("سرعت لینک دریافت: %1 Mbps؛ این عدد سرعت واقعی دانلود نیست.").arg(rate));
            }
        } else {
            addResult("اطلاعات Wi-Fi", "نامشخص",
                      "اطلاعات وای‌فای در دسترس نیست؛ در ویندوز 11 مجوز Location و اجرای برنامه با دسترسی لازم را بررسی کن.",
                      "Settings > Privacy & security > Location");
        }
        QApplication::processEvents();

        const QString drivers = runCmd("netsh wlan show drivers", 8000);
        if (!drivers.isEmpty() && drivers.contains("Driver", Qt::CaseInsensitive)) {
            const auto date = QRegularExpression(R"(Driver\s+:\s*(.+))", QRegularExpression::CaseInsensitiveOption).match(drivers);
            const auto version = QRegularExpression(R"(Version\s+:\s*(.+))", QRegularExpression::CaseInsensitiveOption).match(drivers);
            const auto year = QRegularExpression(R"(Date\s+:\s*([0-9/.-]+))", QRegularExpression::CaseInsensitiveOption).match(drivers);
            QString detail = date.hasMatch() ? date.captured(1).trimmed() : "درایور شناسایی شد";
            if (version.hasMatch()) detail += "؛ نسخه " + version.captured(1).trimmed();
            bool old = false;
            if (year.hasMatch()) {
                detail += "؛ تاریخ " + year.captured(1).trimmed();
                const auto y = QRegularExpression(R"((19|20)\d{2})").match(year.captured(1));
                old = y.hasMatch() && y.captured(0).toInt() < 2018;
            }
            addResult("درایور Wi-Fi", old ? "هشدار" : "سالم", detail,
                      old ? "نسخه جدید درایور را فقط از سازنده دانگل/چیپ‌ست یا سازنده PC دریافت کن." : "");
        } else addResult("درایور Wi-Fi", "نامشخص", "اطلاعات درایور قابل خواندن نبود.");

        const QString adapters = runCmd("powershell -NoProfile -Command \"Get-NetAdapter -Physical | Select-Object -ExpandProperty Status\"");
        if (adapters.contains("Up", Qt::CaseInsensitive))
            addResult("وضعیت کارت شبکه", "سالم", "حداقل یک کارت شبکه فیزیکی فعال است.");
        else
            addResult("وضعیت کارت شبکه", "هشدار", "کارت شبکه فعال در خروجی PowerShell پیدا نشد؛ اتصال و درایور را بررسی کن.");

        const QString gateway = getGateway();
        if (gateway.isEmpty()) {
            addResult("Gateway / مودم", "مشکل", "دروازه پیش‌فرض پیدا نشد؛ اتصال Wi-Fi، کابل و DHCP را بررسی کن.",
                      "پس از اطمینان از اتصال، Renew IP را اجرا کن.");
        } else {
            const int ok = successfulPings(gateway, 3);
            addResult("ارتباط با مودم", ok == 3 ? "سالم" : (ok == 0 ? "مشکل" : "هشدار"),
                      QString("Gateway: %1؛ پاسخ Ping: %2 از 3").arg(gateway).arg(ok),
                      ok < 3 ? "به مودم نزدیک شو، کابل/وای‌فای را بررسی و مودم را یک‌بار راه‌اندازی مجدد کن." : "");
        }
        QApplication::processEvents();

        const int internet = successfulPings("1.1.1.1", 4);
        addResult("دسترسی به اینترنت با IP", internet == 4 ? "سالم" : (internet == 0 ? "مشکل" : "هشدار"),
                  QString("پاسخ از 1.1.1.1: %1 از 4").arg(internet),
                  internet < 4 ? "اگر مودم پاسخ می‌دهد ولی این تست نه، احتمال اختلال ISP یا مسیر اینترنت وجود دارد." : "");

        const QString dns = runCmd("nslookup example.com", 10000);
        const bool dnsOk = dns.contains("Address:", Qt::CaseInsensitive) &&
                           !dns.contains("Non-existent domain", Qt::CaseInsensitive) &&
                           !dns.contains("timed out", Qt::CaseInsensitive);
        addResult("عملکرد DNS", dnsOk ? "سالم" : "مشکل",
                  dnsOk ? "نام دامنه example.com با موفقیت به IP تبدیل شد." : "پاسخ DNS معتبر دریافت نشد.",
                  dnsOk ? "" : "ابتدا Flush DNS را امتحان کن؛ سپس در صورت تداوم مشکل DNS را تغییر بده.");

        const auto proxy = runCommand("reg.exe", {"query", "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Internet Settings", "/v", "ProxyEnable"});
        const bool proxyOn = proxy.output.contains("0x1", Qt::CaseInsensitive);
        addResult("تنظیم Proxy ویندوز", proxyOn ? "هشدار" : "سالم",
                  proxyOn ? "Proxy دستی فعال است؛ اگر آن را عمداً تنظیم نکرده‌ای ممکن است اتصال را مختل کند." : "Proxy دستی در پروفایل کاربر فعال نیست.",
                  proxyOn ? "Settings > Network & Internet > Proxy؛ فقط در صورت ناشناس بودن تنظیم، خاموشش کن." : "");

        const QString firewall = runCmd("netsh advfirewall show allprofiles state");
        const bool firewallOff = firewall.contains("State", Qt::CaseInsensitive) &&
                                 firewall.contains("OFF", Qt::CaseInsensitive);
        addResult("وضعیت فایروال", firewallOff ? "هشدار" : "سالم",
                  firewallOff ? "حداقل یک پروفایل فایروال خاموش گزارش شده است." : "فایروال ویندوز خاموش تشخیص داده نشد.",
                  firewallOff ? "فایروال را بی‌دلیل خاموش نکن؛ تنظیمات امنیتی ویندوز را بررسی کن." : "");

        const auto http = runCommand("curl.exe", {"-I", "-L", "--max-time", "10", "https://www.microsoft.com"}, 13000);
        addResult("دسترسی HTTPS", http.exitCode == 0 ? "سالم" : "هشدار",
                  http.exitCode == 0 ? "ارتباط HTTPS با یک وب‌سایت آزمایشی برقرار شد." : "ارتباط HTTPS برقرار نشد یا curl در دسترس نیست.",
                  http.exitCode == 0 ? "" : "Proxy، DNS، ساعت ویندوز و محدودیت‌های شبکه را بررسی کن.");

        const QString ip = runCmd("ipconfig");
        addResult("پیکربندی IP", ip.contains("IPv4", Qt::CaseInsensitive) ? "سالم" : "هشدار",
                  ip.contains("IPv4", Qt::CaseInsensitive) ? "اطلاعات IPv4 وجود دارد؛ جزئیات کامل در گزارش سیستم قابل مشاهده است." : "اطلاعات IPv4 پیدا نشد.",
                  "در صورت نداشتن IP معتبر، Renew IP را اجرا کن.");

        progress->setRange(0, 100); progress->setValue(100);
        updateSummary();
        log->append("\nبررسی تمام شد. زمان: " + QDateTime::currentDateTime().toString("yyyy-MM-dd HH:mm:ss"));
    }

    void repair(const QString &label, const QString &command, const QString &warning) {
        if (QMessageBox::question(this, "تأیید تعمیر",
            label + "\n\n" + warning + "\n\nآیا ادامه می‌دهی؟",
            QMessageBox::Yes | QMessageBox::No, QMessageBox::No) != QMessageBox::Yes) return;
        if (elevatedCommand(command)) {
            QMessageBox::information(this, "درخواست تعمیر", "دستور با درخواست دسترسی Administrator اجرا شد. پس از پایان، دوباره عیب‌یابی را اجرا کن.");
        } else {
            QMessageBox::warning(this, "اجرا نشد", "اجرای دستور لغو شد یا درخواست دسترسی Administrator پذیرفته نشد.");
        }
    }

public:
    MainWindow() {
        setWindowTitle("AMZ Internet Doctor");
        resize(1120, 760);
        setLayoutDirection(Qt::RightToLeft);
        auto *root = new QWidget;
        auto *layout = new QVBoxLayout(root);
        layout->setContentsMargins(24, 20, 24, 20);
        layout->setSpacing(14);

        auto *header = new QHBoxLayout;
        auto *titles = new QVBoxLayout;
        auto *title = new QLabel("AMZ Internet Doctor");
        title->setStyleSheet("font-size:28px;font-weight:800;color:#f4f7ff;");
        subtitle = new QLabel("عیب‌یابی هوشمند اتصال اینترنت و شبکه ویندوز");
        subtitle->setStyleSheet("font-size:13px;color:#aab5c8;");
        titles->addWidget(title); titles->addWidget(subtitle);
        header->addLayout(titles); header->addStretch();
        auto *scan = new QPushButton("▶  شروع عیب‌یابی کامل");
        scan->setMinimumHeight(44);
        scan->setStyleSheet("QPushButton{background:#3978f6;color:white;border:0;border-radius:10px;padding:10px 18px;font-weight:700;} QPushButton:hover{background:#5590ff;}");
        connect(scan, &QPushButton::clicked, this, [this]{ runDiagnostics(); });
        header->addWidget(scan);
        layout->addLayout(header);

        auto *statusCard = new QFrame;
        statusCard->setObjectName("card");
        auto *statusLayout = new QVBoxLayout(statusCard);
        summary = new QLabel("هنوز عیب‌یابی اجرا نشده است");
        summary->setStyleSheet("font-size:16px;font-weight:700;color:#e8edf7;padding:8px;");
        statusLayout->addWidget(summary);
        progress = new QProgressBar; progress->setRange(0,100); progress->setValue(0); progress->setTextVisible(false); progress->setMaximumHeight(7);
        statusLayout->addWidget(progress);
        layout->addWidget(statusCard);

        auto *label = new QLabel("چک‌لیست سلامت شبکه");
        label->setStyleSheet("font-size:17px;font-weight:700;color:#edf2fb;");
        layout->addWidget(label);
        checks = new QTreeWidget;
        checks->setColumnCount(4);
        checks->setHeaderLabels({"آزمایش", "وضعیت", "نتیجه", "راهکار پیشنهادی"});
        checks->header()->setSectionResizeMode(0, QHeaderView::ResizeToContents);
        checks->header()->setSectionResizeMode(1, QHeaderView::ResizeToContents);
        checks->header()->setSectionResizeMode(2, QHeaderView::Stretch);
        checks->header()->setSectionResizeMode(3, QHeaderView::Stretch);
        checks->setAlternatingRowColors(true);
        checks->setRootIsDecorated(false);
        checks->setMinimumHeight(310);
        layout->addWidget(checks, 1);

        auto *repairLabel = new QLabel("ابزارهای تعمیر");
        repairLabel->setStyleSheet("font-size:17px;font-weight:700;color:#edf2fb;");
        layout->addWidget(repairLabel);
        auto *buttons = new QHBoxLayout;
        auto makeButton = [&](const QString &text, const QString &cmd, const QString &warning) {
            auto *b = new QPushButton(text); b->setMinimumHeight(40);
            connect(b, &QPushButton::clicked, this, [this,text,cmd,warning]{ repair(text,cmd,warning); });
            buttons->addWidget(b);
        };
        makeButton("پاک‌سازی DNS", "ipconfig /flushdns", "فقط کش DNS پاک می‌شود و اتصال قطع نخواهد شد.");
        makeButton("بازنشانی Winsock", "netsh winsock reset", "ممکن است برای تکمیل تعمیر به راه‌اندازی مجدد ویندوز نیاز باشد.");
        makeButton("بازنشانی TCP/IP", "netsh int ip reset", "تنظیمات شبکه TCP/IP بازنشانی می‌شود؛ ممکن است پس از آن Restart لازم باشد.");
        makeButton("تازه‌سازی IP", "ipconfig /release & ipconfig /renew", "اتصال شبکه برای چند لحظه قطع و دوباره دریافت IP انجام می‌شود.");
        layout->addLayout(buttons);

        log = new QTextEdit; log->setReadOnly(true); log->setMaximumHeight(95);
        log->setPlaceholderText("گزارش اجرای آزمایش‌ها اینجا نمایش داده می‌شود...");
        layout->addWidget(log);

        auto *foot = new QLabel("نکته: برنامه فایروال را خاموش نمی‌کند، درایور ناشناس نصب نمی‌کند و تنظیمات مودم/اپراتور را بدون دسترسی مستقیم تغییر نمی‌دهد.");
        foot->setStyleSheet("color:#8997ad;font-size:11px;");
        layout->addWidget(foot);
        setCentralWidget(root);
        setStyleSheet(R"(
            QMainWindow,QWidget{background:#101722;color:#e8edf7;font-family:"Segoe UI";font-size:12px;}
            QFrame#card{background:#192434;border:1px solid #29384d;border-radius:12px;}
            QTreeWidget{background:#172231;alternate-background-color:#1b293a;border:1px solid #2a3a50;border-radius:10px;outline:0;}
            QTreeWidget::item{padding:9px 5px;border-bottom:1px solid #263449;}
            QHeaderView::section{background:#223147;color:#cbd6e6;padding:10px;border:0;font-weight:700;}
            QPushButton{background:#24354b;color:#eaf1fb;border:1px solid #344a66;border-radius:9px;padding:8px 12px;}
            QPushButton:hover{background:#304966;}
            QTextEdit{background:#121d2b;border:1px solid #2a3a50;border-radius:8px;color:#9eb0c8;padding:8px;}
            QProgressBar{background:#263449;border:0;border-radius:3px;}
            QProgressBar::chunk{background:#3978f6;border-radius:3px;}
        )");
    }
};

int main(int argc, char *argv[]) {
    QApplication app(argc, argv);
    app.setApplicationName("AMZ Internet Doctor");
    MainWindow window;
    window.show();
    return app.exec();
}
