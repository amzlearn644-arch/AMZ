#pragma once

#include <QString>
#include <QVector>

struct NetworkDevice {
    QString ip;
    QString mac;
    QString state;
    QString interfaceName;
    bool isGateway = false;
    bool isLocal = false;
};

struct NetworkSnapshot {
    QVector<NetworkDevice> devices;
    QString gateway;
    QString localAddress;
    QString subnet;
    QString error;
};

class NetworkScanner {
public:
    static NetworkSnapshot scan();
};
