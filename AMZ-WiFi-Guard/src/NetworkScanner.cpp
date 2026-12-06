#include "NetworkScanner.h"

#include <winsock2.h>
#include <ws2tcpip.h>
#include <iphlpapi.h>
#include <netioapi.h>
#include <ipifcons.h>

#include <QSet>
#include <QHostAddress>
#include <QStringList>

#include <memory>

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
    case NlnReachable: return QStringLiteral("فعال");
    case NlnStale: return QStringLiteral("اخیراً دیده‌شده");
    case NlnDelay: return QStringLiteral("در انتظار");
    case NlnProbe: return QStringLiteral("در حال بررسی");
    case NlnIncomplete: return QStringLiteral("ناقص");
    case NlnPermanent: return QStringLiteral("ثابت");
    case NlnUnreachable: return QStringLiteral("غیرفعال");
    default: return QStringLiteral("نامشخص");
    }
}
}

NetworkSnapshot NetworkScanner::scan() {
    NetworkSnapshot result;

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
            const QString adapterName = QString::fromWCharArray(adapter->FriendlyName ? adapter->FriendlyName : L"");
            for (auto* unicast = adapter->FirstUnicastAddress; unicast; unicast = unicast->Next) {
                if (!unicast->Address.lpSockaddr || unicast->Address.lpSockaddr->sa_family != AF_INET) continue;
                auto* address = reinterpret_cast<sockaddr_in*>(unicast->Address.lpSockaddr);
                const QString ip = QString::fromLatin1(inet_ntoa(address->sin_addr));
                if (!ip.isEmpty() && !ip.startsWith(QStringLiteral("169.254."))) {
                    localAddresses.insert(ip);
                    if (result.localAddress.isEmpty()) result.localAddress = ip;
                    if (result.subnet.isEmpty()) {
                        const ULONG mask = unicast->OnLinkPrefixLength >= 1 && unicast->OnLinkPrefixLength <= 30
                            ? (0xFFFFFFFFu << (32 - unicast->OnLinkPrefixLength)) : 0xFFFFFF00u;
                        const quint32 host = ntohl(address->sin_addr.s_addr);
                        const quint32 network = host & mask;
                        result.subnet = QStringLiteral("%1.%2.%3.%4/%5")
                            .arg((network >> 24) & 255).arg((network >> 16) & 255)
                            .arg((network >> 8) & 255).arg(network & 255)
                            .arg(unicast->OnLinkPrefixLength);
                    }
                }
            }
            for (auto* gateway = adapter->FirstGatewayAddress; gateway; gateway = gateway->Next) {
                if (!gateway->Address.lpSockaddr || gateway->Address.lpSockaddr->sa_family != AF_INET) continue;
                auto* address = reinterpret_cast<sockaddr_in*>(gateway->Address.lpSockaddr);
                const QString ip = QString::fromLatin1(inet_ntoa(address->sin_addr));
                if (!ip.isEmpty()) {
                    gateways.insert(ip);
                    if (result.gateway.isEmpty()) result.gateway = ip;
                }
            }
            Q_UNUSED(adapterName);
        }
    }

    PMIB_IPNET_TABLE2 table = nullptr;
    const NETIO_STATUS status = GetIpNetTable2(AF_INET, &table);
    if (status != NO_ERROR || !table) {
        result.error = QStringLiteral("خواندن جدول همسایه‌های شبکه ویندوز ناموفق بود (کد %1).").arg(status);
        return result;
    }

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

    if (result.gateway.isEmpty())
        result.error = QStringLiteral("دروازه پیش‌فرض پیدا نشد؛ اتصال شبکه را بررسی کنید.");
    return result;
}
