# AMZ Monitor

A native Android network-usage and device-status monitor built with Kotlin and Jetpack Compose.

## Features

- Per-app Wi-Fi and mobile data totals for the current local calendar day.
- A new daily counter window begins automatically at local midnight.
- Local daily snapshots are retained for up to 30 days.
- Device-wide download/upload speed, RAM usage, and CPU load when the device exposes the required counters.
- App list with search and user/system filters.
- Classic dark interface, English UI, and the credit **Made by Amin**.
- No account, backend, analytics, or external API.

## Important Android platform limits

The app requests the user's **Usage Access** special permission so it can query `NetworkStatsManager` for app-level network totals. Android collects network usage in discrete time buckets, and the API may take several seconds to query; therefore per-app totals are not guaranteed to update second-by-second.

On modern Android, an ordinary third-party app cannot read other apps' live CPU time or memory details. Android Q and later return process memory details only for the caller's own UID. Android also has no public API for per-app GPU utilization. AMZ Monitor does not fabricate these metrics: it shows device-wide CPU/RAM where available and displays unavailable per-app metrics as `—`.

## Permissions

- `PACKAGE_USAGE_STATS`: user must explicitly enable AMZ Monitor under Android Settings → Special app access → Usage access.
- `QUERY_ALL_PACKAGES`: used to name installed apps in the usage list. Distribution through Google Play may require a permitted use and policy declaration.

No runtime network permission is requested because the app does not connect to the internet.

## Build

Open this directory in Android Studio, or run:

```bash
gradle assembleDebug
```

APK output:

```
app/build/outputs/apk/debug/app-debug.apk
```

The repository workflow also builds and uploads a debug APK artifact on every push to this project folder.
