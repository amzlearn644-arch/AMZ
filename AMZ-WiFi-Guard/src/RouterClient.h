#pragma once

#include <QString>

struct RouterCapabilities {
    bool canListClients = false;
    bool canTemporaryKick = false;
    bool canManageBlacklist = false;
    QString status;
    QString detail;
};

// This adapter intentionally performs discovery only. No router credentials are
// collected and no configuration request is sent until a firmware-specific API
// has been identified and validated.
class RouterClient {
public:
    static RouterCapabilities inspect(const QString& gateway);
};
