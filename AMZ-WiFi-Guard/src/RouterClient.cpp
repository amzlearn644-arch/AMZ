#include "RouterClient.h"

RouterCapabilities RouterClient::inspect(const QString& gateway) {
    RouterCapabilities capabilities;
    if (gateway.isEmpty()) {
        capabilities.status = QStringLiteral("مودم پیدا نشد");
        capabilities.detail = QStringLiteral("ابتدا اتصال شبکه را بررسی کنید.");
        return capabilities;
    }

    capabilities.status = QStringLiteral("دروازه شبکه شناسایی شد");
    capabilities.detail = QStringLiteral(
        "آدرس مودم %1 است. نسخه firmware و رابط مدیریتی هنوز به‌صورت قابل‌اعتماد شناسایی نشده؛ "
        "بنابراین عملیات Kick و Blacklist غیرفعال می‌ماند تا از قطع اشتباهی دستگاه‌ها جلوگیری شود.")
        .arg(gateway);
    return capabilities;
}
