#include "MainWindow.h"

#include <QApplication>
#include <QFont>

int main(int argc, char *argv[]) {
    QApplication app(argc, argv);
    app.setApplicationName(QStringLiteral("AMZ WiFi Guard"));
    app.setOrganizationName(QStringLiteral("AMZ"));
    app.setFont(QFont(QStringLiteral("Segoe UI"), 10));

    MainWindow window;
    window.show();
    return app.exec();
}
