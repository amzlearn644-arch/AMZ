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
    bool discoveredByPing = false;
};

struct NetworkSnapshot {
    QVector<NetworkDevice> devices;
    QString gateway;
    QString localAddress;
    QString subnet;
    QString error;
    int pingResponders = 0;
};

class NetworkScanner {
public:
    // Reads the Windows neighbor table and performs a bounded ICMP sweep
    // of the first active IPv4 subnet (up to /22).
    static NetworkSnapshot scan();
};
