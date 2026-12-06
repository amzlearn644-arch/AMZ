#include "NetworkScanner.h"

#include <winsock2.h>
#include <ws2tcpip.h>
#include <windows.h>
#include <iphlpapi.h>
#include <icmpapi.h>
#include <netioapi.h>

#include <QSet>
#include <QStringList>

#include <algorithm>
#include <atomic>
#include <memory>
#include <mutex>
#include <thread>
#include <vector>

namespace {
QString ipv4ToString(ULONG address) {
    IN_ADDR in{};
    in.S_un.S_addr = address;
    wchar_t buffer[INET_ADDRSTRLEN]{};
    if (InetNtopW(AF_INET, &in, buffer, INET_ADDRSTRLEN) == nullptr)
        return {};
    return QString::fromWCharArray(buffer);
}

QString macToString(const UCHAR* bytes, ULONG length) {
    if (!bytes || length == 0) return QStringLiteral("نامشخص");
    QStringList parts;
    for (ULONG i = 0; i < length; ++i)
        parts << QStringLiteral("%1").arg(bytes[i], 2, 16, QLatin1Char('0'));
    return parts.join(QLatin1Char(':')).toUpper();
}

QString neighborState(NL_NEIGHBOR_STATE state) {
    switch (state) {
    case NlnsReachable: return QStringLiteral("فعال");
    case NlnsStale: return QStringLiteral("اخیراً دیده‌شده");
    case NlnsDelay: return QStringLiteral("در انتظار");
    case NlnsProbe: return QStringLiteral("در حال بررسی");
    case NlnsIncomplete: return QStringLiteral("ناقص");
    case NlnsPermanent: return QStringLiteral("ثابت");
    case NlnsUnreachable: return QStringLiteral("غیرقابل‌دسترسی");
    default: return QStringLiteral("نامشخص");
    }
}

struct SubnetInfo {
    quint32 network = 0;
    quint32 broadcast = 0;
    ULONG prefix = 0;
    bool valid = false;
};

SubnetInfo subnetFrom(const IN_ADDR& address, ULONG prefix) {
    SubnetInfo result;
    if (prefix < 1 || prefix > 30 || prefix < 22) return result;
    const quint32 host = ntohl(address.S_un.S_addr);
    const quint32 mask = 0xFFFFFFFFu << (32 - prefix);
    result.network = host & mask;
    result.broadcast = result.network | ~mask;
    result.prefix = prefix;
    result.valid = true;
    return result;
}

void activeIcmpSweep(const SubnetInfo& subnet, const QSet<QString>& known,
                     QVector<NetworkDevice>& discovered) {
    if (!subnet.valid) return;
    const quint32 total = subnet.broadcast - subnet.network - 1;
    if (total == 0 || total > 1022) return;

    std::vector<quint32> targets;
    targets.reserve(total);
    for (quint32 host = subnet.network + 1; host < subnet.broadcast; ++host) {
        const QString ip = QStringLiteral("%1.%2.%3.%4")
            .arg((host >> 24) & 255).arg((host >> 16) & 255)
            .arg((host >> 8) & 255).arg(host & 255);
        if (!known.contains(ip)) targets.push_back(host);
    }
    if (targets.empty()) return;

    std::atomic_size_t next{0};
    std::mutex resultMutex;
    const unsigned int workers = std::min<unsigned int>(
        32, std::max<unsigned int>(4, std::thread::hardware_concurrency()));
    std::vector<NetworkDevice> hits;
    std::vector<std::thread> pool;
    pool.reserve(workers);

    for (unsigned int worker = 0; worker < workers; ++worker) {
        pool.emplace_back([&]() {
            HANDLE icmp = IcmpCreateFile();
            if (icmp == INVALID_HANDLE_VALUE) return;

            while (true) {
                const size_t index = next.fetch_add(1);
                if (index >= targets.size()) break;

                IN_ADDR destination{};
                destination.S_un.S_addr = htonl(targets[index]);
                char payload[16] = "AMZ-WiFi-Guard";
                char replyBuffer[sizeof(ICMP_ECHO_REPLY) + sizeof(payload) + 16]{};
                const DWORD count = IcmpSendEcho(
                    icmp, destination.S_un.S_addr, payload,
                    static_cast<WORD>(sizeof(payload)), nullptr,
                    replyBuffer, sizeof(replyBuffer), 350);

                if (count > 0) {
                    auto* reply = reinterpret_cast<PICMP_ECHO_REPLY>(replyBuffer);
                    if (reply->Status == IP_SUCCESS) {
                        NetworkDevice device;
                        device.ip = ipv4ToString(reply->Address);
                        UCHAR physicalAddress[8]{};
                        ULONG physicalAddressLength = 6;
                        if (SendARP(destination.S_un.S_addr, 0,
                                    reinterpret_cast<PULONG>(physicalAddress),
                                    &physicalAddressLength) == NO_ERROR) {
                            device.mac = macToString(physicalAddress, physicalAddressLength);
                        } else {
                            device.mac = QStringLiteral("در دسترس نیست");
                        }
                        device.state = QStringLiteral("پاسخ‌گو به Ping");
                        device.interfaceName = QStringLiteral("اسکن فعال IPv4");
                        device.discoveredByPing = true;
                        std::lock_guard<std::mutex> lock(resultMutex);
                        hits.push_back(device);
                    }
                }
            }
            IcmpCloseHandle(icmp);
        });
    }
    for (auto& thread : pool) thread.join();
    discovered = QVector<NetworkDevice>(hits.begin(), hits.end());
}
}

NetworkSnapshot NetworkScanner::scan() {
    NetworkSnapshot result;
    SubnetInfo activeSubnet;

    ULONG adapterSize = 16 * 1024;
    auto adapterBuffer = std::make_unique<BYTE[]>(adapterSize);
    auto* adapters = reinterpret_cast<IP_ADAPTER_ADDRESSES*>(adapterBuffer.get());

    ULONG adapterStatus = GetAdaptersAddresses(
        AF_INET,
        GAA_FLAG_INCLUDE_GATEWAYS | GAA_FLAG_SKIP_ANYCAST | GAA_FLAG_SKIP_MULTICAST | GAA_FLAG_SKIP_DNS_SERVER,
        nullptr, adapters, &adapterSize);

    if (adapterStatus == ERROR_BUFFER_OVERFLOW) {
        adapterBuffer = std::make_unique<BYTE[]>(adapterSize);
        adapters = reinterpret_cast<IP_ADAPTER_ADDRESSES*>(adapterBuffer.get());
        adapterStatus = GetAdaptersAddresses(
            AF_INET,
            GAA_FLAG_INCLUDE_GATEWAYS | GAA_FLAG_SKIP_ANYCAST | GAA_FLAG_SKIP_MULTICAST | GAA_FLAG_SKIP_DNS_SERVER,
            nullptr, adapters, &adapterSize);
    }

    QSet<QString> gateways;
    QSet<QString> localAddresses;
    if (adapterStatus == NO_ERROR) {
        for (auto* adapter = adapters; adapter; adapter = adapter->Next) {
            if (adapter->OperStatus != IfOperStatusUp) continue;
            for (auto* unicast = adapter->FirstUnicastAddress; unicast; unicast = unicast->Next) {
                if (!unicast->Address.lpSockaddr || unicast->Address.lpSockaddr->sa_family != AF_INET) continue;
                auto* address = reinterpret_cast<sockaddr_in*>(unicast->Address.lpSockaddr);
                const QString ip = ipv4ToString(address->sin_addr.s_addr);
                if (!ip.isEmpty() && !ip.startsWith(QStringLiteral("169.254."))) {
                    localAddresses.insert(ip);
                    if (result.localAddress.isEmpty()) {
                        result.localAddress = ip;
                        activeSubnet = subnetFrom(address->sin_addr, unicast->OnLinkPrefixLength);
                        if (activeSubnet.valid) {
                            result.subnet = QStringLiteral("%1.%2.%3.%4/%5")
                                .arg((activeSubnet.network >> 24) & 255)
                                .arg((activeSubnet.network >> 16) & 255)
                                .arg((activeSubnet.network >> 8) & 255)
                                .arg(activeSubnet.network & 255)
                                .arg(activeSubnet.prefix);
                        }
                    }
                }
            }
            for (auto* gateway = adapter->FirstGatewayAddress; gateway; gateway = gateway->Next) {
                if (!gateway->Address.lpSockaddr || gateway->Address.lpSockaddr->sa_family != AF_INET) continue;
                auto* address = reinterpret_cast<sockaddr_in*>(gateway->Address.lpSockaddr);
                const QString ip = ipv4ToString(address->sin_addr.s_addr);
                if (!ip.isEmpty()) {
                    gateways.insert(ip);
                    if (result.gateway.isEmpty()) result.gateway = ip;
                }
            }
        }
    }

    PMIB_IPNET_TABLE2 table = nullptr;
    const NETIO_STATUS status = GetIpNetTable2(AF_INET, &table);
    if (status == NO_ERROR && table) {
        for (ULONG i = 0; i < table->NumEntries; ++i) {
            const MIB_IPNET_ROW2& row = table->Table[i];
            if (row.Address.si_family != AF_INET) continue;
            const QString ip = ipv4ToString(row.Address.Ipv4.sin_addr.S_un.S_addr);
            if (ip.isEmpty() || ip == QStringLiteral("0.0.0.0") || ip.startsWith(QStringLiteral("224."))) continue;

            NetworkDevice device;
            device.ip = ip;
            device.mac = macToString(row.PhysicalAddress, row.PhysicalAddressLength);
            device.state = neighborState(row.State);
            device.isGateway = gateways.contains(ip);
            device.isLocal = localAddresses.contains(ip);
            device.interfaceName = QStringLiteral("Interface %1").arg(row.InterfaceIndex);
            result.devices.push_back(device);
        }
        FreeMibTable(table);
    } else {
        result.error = QStringLiteral("خواندن جدول Neighbor ویندوز ناموفق بود (کد %1).").arg(status);
    }

    QSet<QString> known;
    for (const auto& device : result.devices) known.insert(device.ip);
    for (const auto& ip : localAddresses) known.insert(ip);
    for (const auto& ip : gateways) known.insert(ip);

    QVector<NetworkDevice> pingDevices;
    activeIcmpSweep(activeSubnet, known, pingDevices);
    result.pingResponders = pingDevices.size();
    for (auto& device : pingDevices) result.devices.push_back(device);

    if (result.gateway.isEmpty() && result.error.isEmpty())
        result.error = QStringLiteral("دروازه پیش‌فرض پیدا نشد؛ اتصال شبکه را بررسی کنید.");
    return result;
}
