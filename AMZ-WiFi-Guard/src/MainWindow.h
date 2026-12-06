#pragma once

#include "NetworkScanner.h"
#include <QMainWindow>
#include <QFutureWatcher>

class QTableWidget;
class QLabel;
class QPushButton;

class MainWindow final : public QMainWindow {
    Q_OBJECT
public:
    explicit MainWindow(QWidget* parent = nullptr);

private slots:
    void refreshNetwork();

private:
    void renderSnapshot(const NetworkSnapshot& snapshot);
    void setStatus(const QString& text, bool good);
    QTableWidget* table_ = nullptr;
    QLabel* gatewayValue_ = nullptr;
    QLabel* countValue_ = nullptr;
    QLabel* routerValue_ = nullptr;
    QLabel* noteLabel_ = nullptr;
    QLabel* statusLabel_ = nullptr;
    QPushButton* refreshButton_ = nullptr;
    QFutureWatcher<NetworkSnapshot>* watcher_ = nullptr;
};
