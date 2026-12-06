#pragma once

#include <QMainWindow>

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
    void setStatus(const QString& text, bool good);
    QTableWidget* table_ = nullptr;
    QLabel* gatewayValue_ = nullptr;
    QLabel* countValue_ = nullptr;
    QLabel* statusLabel_ = nullptr;
    QLabel* noteLabel_ = nullptr;
    QPushButton* refreshButton_ = nullptr;
};
