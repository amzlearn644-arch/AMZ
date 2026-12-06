# AMZ Internet Doctor

A Persian-language Windows desktop utility for diagnosing common Wi-Fi, adapter, IP, gateway, DNS, proxy, firewall, and HTTPS connectivity issues.

## Build
- Windows 10/11 x64
- Visual Studio 2022 C++ toolchain
- CMake 3.21+
- Qt 6.8 Widgets

```powershell
cmake -S . -B build -A x64
cmake --build build --config Release
```

## Current diagnostics
- Wi-Fi status, signal and channel (when Windows exposes WLAN information)
- WLAN driver version/date
- Physical adapter status
- Default gateway discovery and ping
- Internet IP reachability
- DNS resolution
- User proxy setting
- Windows Firewall state
- HTTPS reachability
- Basic IPv4 configuration presence

## Repairs
Each repair requires explicit confirmation and requests UAC elevation:
- Flush DNS cache
- Reset Winsock
- Reset TCP/IP
- Release and renew DHCP address

The app does not silently disable the firewall, install drivers, modify router settings, or claim to repair ISP outages. A diagnostic result is an indicator, not proof of the root cause. Wi-Fi signal/channel reporting may require Windows Location permission.
