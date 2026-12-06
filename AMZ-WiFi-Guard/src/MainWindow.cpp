#include "MainWindow.h"
#include "NetworkScanner.h"
#include "RouterClient.h"

#include <QHeaderView>
#include <QLabel>
#include <QPushButton>
#include <QTableWidget>
#include <QVBoxLayout>
#include <QHBoxLayout>
#include <QFrame>
#include <QMessageBox>
#include <QDateTime>
#include <QApplication>

namespace {
QFrame* makeCard(const QString& title, QLabel*& value) {
    auto* frame = new QFrame;
    frame->setObjectName(QStringLiteral("infoCard"));
    auto* layout = new QVBoxLayout(frame);
    auto* heading = new QLabel(title);
    heading->setObjectName(QStringLiteral("cardHeading"));
    value = new QLabel(QStringLiteral("—"));
    value->setObjectName(QStringLiteral("cardValue"));
    layout->addWidget(heading);
    layout->addWidget(value);
    return frame;
}
}

MainWindow::MainWindow(QWidget* parent) : QMainWindow(parent) {
    setWindowTitle(QStringLiteral("AMZ WiFi Guard"));
    resize(1100, 720);
    setLayoutDirection(Qt::RightToLeft);

    auto* central = new QWidget;
    auto* root = new QVBoxLayout(central);
    root->setContentsMargins(28, 24, 28, 24);
    root->setSpacing(18);

    auto* top = new QHBoxLayout;
    auto* titleBox = new QVBoxLayout;
    auto* title = new QLabel(QStringLiteral("AMZ WiFi Guard"));
    title->setObjectName(QStringLiteral("appTitle"));
    auto* subtitle = new QLabel(QStringLiteral("نمایش و بررسی دستگاه‌های شبکه محلی"));
    subtitle->setObjectName(QStringLiteral("muted"));
    titleBox->addWidget(title);
    titleBox->addWidget(subtitle);
    top->addLayout(titleBox);
    top->addStretch();
    refreshButton_ = new QPushButton(QStringLiteral("⟳  اسکن مجدد"));
    refreshButton_->setObjectName(QStringLiteral("primaryButton"));
    refreshButton_->setMinimumHeight(42);
    top->addWidget(refreshButton_);
    root->addLayout(top);

    auto* cards = new QHBoxLayout;
    cards->setSpacing(14);
    cards->addWidget(makeCard(QStringLiteral("دروازه مودم"), gatewayValue_));
    cards->addWidget(makeCard(QStringLiteral("دستگاه‌های دیده‌شده"), countValue_));
    auto* routerValue = new QLabel(QStringLiteral("در انتظار بررسی"));
    routerValue->setObjectName(QStringLiteral("cardValue"));
    auto* routerCard = new QFrame;
    routerCard->setObjectName(QStringLiteral("infoCard"));
    auto* routerLayout = new QVBoxLayout(routerCard);
    auto* routerHeading = new QLabel(QStringLiteral("وضعیت مدیریت مودم"));
    routerHeading->setObjectName(QStringLiteral("cardHeading"));
    routerLayout->addWidget(routerHeading);
    routerLayout->addWidget(routerValue);
    cards->addWidget(routerCard);
    root->addLayout(cards);

    auto* sectionTitle = new QLabel(QStringLiteral("دستگاه‌های شناسایی‌شده"));
    sectionTitle->setObjectName(QStringLiteral("sectionTitle"));
    root->addWidget(sectionTitle);

    table_ = new QTableWidget(0, 5);
    table_->setHorizontalHeaderLabels({
        QStringLiteral("آدرس IP"), QStringLiteral("آدرس MAC"),
        QStringLiteral("وضعیت"), QStringLiteral("رابط شبکه"), QStringLiteral("نوع")
    });
    table_->setObjectName(QStringLiteral("deviceTable"));
    table_->setAlternatingRowColors(true);
    table_->setSelectionBehavior(QAbstractItemView::SelectRows);
    table_->setEditTriggers(QAbstractItemView::NoEditTriggers);
    table_->verticalHeader()->setVisible(false);
    table_->horizontalHeader()->setSectionResizeMode(QHeaderView::Stretch);
    table_->setMinimumHeight(330);
    root->addWidget(table_, 1);

    auto* actions = new QHBoxLayout;
    auto* kickButton = new QPushButton(QStringLiteral("قطع موقت دستگاه"));
    auto* blockButton = new QPushButton(QStringLiteral("افزودن به فهرست سیاه"));
    auto* unblockButton = new QPushButton(QStringLiteral("آزادسازی از فهرست سیاه"));
    for (auto* button : {kickButton, blockButton, unblockButton}) {
        button->setEnabled(false);
        button->setToolTip(QStringLiteral("پس از تأیید رابط مدیریتی مودم فعال می‌شود."));
        button->setMinimumHeight(40);
        actions->addWidget(button);
    }
    root->addLayout(actions);

    noteLabel_ = new QLabel(QStringLiteral(
        "توجه: این فهرست از جدول ARP/Neighbor ویندوز تهیه می‌شود و ممکن است همه دستگاه‌های متصل به Wi‑Fi را نشان ندهد."));
    noteLabel_->setObjectName(QStringLiteral("warningText"));
    noteLabel_->setWordWrap(true);
    root->addWidget(noteLabel_);

    statusLabel_ = new QLabel(QStringLiteral("آماده"));
    statusLabel_->setObjectName(QStringLiteral("statusBarText"));
    root->addWidget(statusLabel_);

    setCentralWidget(central);
    setStyleSheet(R"(
        QMainWindow, QWidget { background: #10141d; color: #e8edf7; font-family: "Segoe UI"; font-size: 10pt; }
        #appTitle { font-size: 23pt; font-weight: 700; color: #ffffff; }
        #muted, #cardHeading { color: #9aa8bd; }
        #sectionTitle { font-size: 14pt; font-weight: 650; margin-top: 6px; }
        #infoCard { background: #1a2230; border: 1px solid #29364a; border-radius: 12px; min-height: 92px; }
        #cardValue { font-size: 16pt; font-weight: 650; color: #75b8ff; }
        #primaryButton { background: #2678db; border: 0; border-radius: 8px; padding: 8px 18px; font-weight: 650; }
        #primaryButton:hover { background: #398ce9; }
        QPushButton:disabled { background: #252e3c; color: #657187; border: 1px solid #303b4d; }
        QPushButton { background: #202b3b; border: 1px solid #34445a; border-radius: 8px; padding: 8px 12px; }
        QPushButton:hover { background: #2a3a50; }
        #deviceTable { background: #171e2a; alternate-background-color: #1b2533; border: 1px solid #2a374a; border-radius: 8px; gridline-color: #283548; }
        QHeaderView::section { background: #222e40; color: #cbd7e8; border: 0; padding: 10px; font-weight: 650; }
        QTableWidget::item { padding: 7px; }
        #warningText { color: #f0c77a; background: #2a251b; border: 1px solid #51432b; border-radius: 8px; padding: 10px; }
        #statusBarText { color: #8998ad; }
    )");

    connect(refreshButton_, &QPushButton::clicked, this, &MainWindow::refreshNetwork);
    refreshNetwork();
}

void MainWindow::setStatus(const QString& text, bool good) {
    statusLabel_->setText(text);
    statusLabel_->setStyleSheet(good ? "color:#75d6a0;" : "color:#e7b86d;");
}

void MainWindow::refreshNetwork() {
    refreshButton_->setEnabled(false);
    refreshButton_->setText(QStringLiteral("در حال اسکن…"));
    qApp->processEvents();

    const NetworkSnapshot snapshot = NetworkScanner::scan();
    table_->setRowCount(0);
    for (const auto& device : snapshot.devices) {
        const int row = table_->rowCount();
        table_->insertRow(row);
        const QString type = device.isGateway ? QStringLiteral("مودم / Gateway")
            : device.isLocal ? QStringLiteral("این رایانه") : QStringLiteral("دستگاه شبکه");
        const QStringList values{device.ip, device.mac, device.state, device.interfaceName, type};
        for (int col = 0; col < values.size(); ++col)
            table_->setItem(row, col, new QTableWidgetItem(values.at(col)));
    }

    gatewayValue_->setText(snapshot.gateway.isEmpty() ? QStringLiteral("پیدا نشد") : snapshot.gateway);
    countValue_->setText(QString::number(snapshot.devices.size()));
    const auto router = RouterClient::inspect(snapshot.gateway);
    if (snapshot.error.isEmpty())
        setStatus(QStringLiteral("آخرین اسکن: %1").arg(QDateTime::currentDateTime().toString("HH:mm:ss")), true);
    else
        setStatus(snapshot.error, false);

    noteLabel_->setText(router.detail + QStringLiteral(
        "\n\nفهرست دستگاه‌ها فقط همسایه‌هایی را نشان می‌دهد که ویندوز در جدول شبکه خود می‌شناسد؛ برای فهرست کامل Wi‑Fi باید منبع معتبر خود مودم یا اسکن فعال شبکه در نسخه بعد اضافه شود."));
    refreshButton_->setEnabled(true);
    refreshButton_->setText(QStringLiteral("⟳  اسکن مجدد"));
}
