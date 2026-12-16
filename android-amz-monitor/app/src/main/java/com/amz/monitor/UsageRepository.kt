package com.amz.monitor

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.net.ConnectivityManager
import android.net.TrafficStats
import android.os.Process
import android.os.SystemClock
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import org.json.JSONArray
import org.json.JSONObject

class UsageRepository(private val context: Context) {
    private val preferences = context.getSharedPreferences("amz_monitor_usage", Context.MODE_PRIVATE)
    private var previousCpuTotal: Long? = null
    private var previousCpuIdle: Long? = null
    private var previousNetRx: Long? = null
    private var previousNetTx: Long? = null
    private var previousNetAt: Long? = null

    fun hasUsageAccess(): Boolean = try {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        ) == AppOpsManager.MODE_ALLOWED
    } catch (_: Exception) { false }

    fun loadSnapshot(): MonitorSnapshot {
        val device = readDeviceStats()
        if (!hasUsageAccess()) {
            return MonitorSnapshot(
                cpuPercent = device.cpuPercent,
                ramUsedBytes = device.ramUsedBytes,
                ramTotalBytes = device.ramTotalBytes,
                downloadBytesPerSecond = device.downloadBytesPerSecond,
                uploadBytesPerSecond = device.uploadBytesPerSecond,
                updatedAtMillis = System.currentTimeMillis(),
                history = readHistory()
            )
        }

        return try {
            val manager = context.getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager
            val now = System.currentTimeMillis()
            val start = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val wifi = queryUidSummary(manager, ConnectivityManager.TYPE_WIFI, start, now)
            val mobile = queryUidSummary(manager, ConnectivityManager.TYPE_MOBILE, start, now)
            val installed = loadInstalledApps()
            val uids = installed.keys + wifi.keys + mobile.keys

            val rows = uids.mapNotNull { uid ->
                val appInfos = installed[uid].orEmpty()
                val w = wifi[uid] ?: TrafficPair()
                val m = mobile[uid] ?: TrafficPair()
                val rx = w.rx + m.rx
                val tx = w.tx + m.tx
                if (appInfos.isEmpty() && rx + tx == 0L) return@mapNotNull null

                val names = appInfos.map { safeLabel(it) }.distinct()
                val label = when {
                    names.isEmpty() -> "System process ($uid)"
                    names.size == 1 -> names.first()
                    else -> "${names.first()} +${names.size - 1}"
                }
                AppTraffic(
                    uid = uid,
                    label = label,
                    packageName = appInfos.joinToString(", ") { it.packageName },
                    rxBytes = rx,
                    txBytes = tx,
                    isSystem = appInfos.any { (it.flags and ApplicationInfo.FLAG_SYSTEM) != 0 }
                )
            }.sortedByDescending { it.totalBytes }

            val wifiTotal = wifi.values.sumOf { it.rx + it.tx }
            val mobileTotal = mobile.values.sumOf { it.rx + it.tx }
            saveToday(rows)
            MonitorSnapshot(
                hasUsageAccess = true,
                apps = rows,
                wifiBytes = wifiTotal,
                mobileBytes = mobileTotal,
                cpuPercent = device.cpuPercent,
                ramUsedBytes = device.ramUsedBytes,
                ramTotalBytes = device.ramTotalBytes,
                downloadBytesPerSecond = device.downloadBytesPerSecond,
                uploadBytesPerSecond = device.uploadBytesPerSecond,
                updatedAtMillis = now,
                history = readHistory()
            )
        } catch (e: SecurityException) {
            MonitorSnapshot(
                hasUsageAccess = true,
                cpuPercent = device.cpuPercent,
                ramUsedBytes = device.ramUsedBytes,
                ramTotalBytes = device.ramTotalBytes,
                downloadBytesPerSecond = device.downloadBytesPerSecond,
                uploadBytesPerSecond = device.uploadBytesPerSecond,
                updatedAtMillis = System.currentTimeMillis(),
                errorMessage = "Android denied access to network usage. Recheck Usage Access in Settings.",
                history = readHistory()
            )
        } catch (e: Exception) {
            MonitorSnapshot(
                hasUsageAccess = true,
                cpuPercent = device.cpuPercent,
                ramUsedBytes = device.ramUsedBytes,
                ramTotalBytes = device.ramTotalBytes,
                downloadBytesPerSecond = device.downloadBytesPerSecond,
                uploadBytesPerSecond = device.uploadBytesPerSecond,
                updatedAtMillis = System.currentTimeMillis(),
                errorMessage = e.message ?: "Could not read network statistics on this device.",
                history = readHistory()
            )
        }
    }

    private data class TrafficPair(val rx: Long = 0L, val tx: Long = 0L)

    private fun queryUidSummary(
        manager: NetworkStatsManager,
        networkType: Int,
        start: Long,
        end: Long
    ): Map<Int, TrafficPair> {
        val totals = HashMap<Int, TrafficPair>()
        var stats: NetworkStats? = null
        try {
            stats = manager.querySummary(networkType, null, start, end) ?: return emptyMap()
            val bucket = NetworkStats.Bucket()
            while (stats.hasNextBucket()) {
                if (!stats.getNextBucket(bucket)) break
                val uid = bucket.uid
                if (uid < 0) continue
                val old = totals[uid] ?: TrafficPair()
                totals[uid] = TrafficPair(
                    rx = old.rx + bucket.rxBytes.coerceAtLeast(0L),
                    tx = old.tx + bucket.txBytes.coerceAtLeast(0L)
                )
            }
        } catch (_: Exception) {
            // A network type may be unavailable on some devices or SIM configurations.
        } finally {
            try { stats?.close() } catch (_: Exception) { }
        }
        return totals
    }

    private fun loadInstalledApps(): Map<Int, List<ApplicationInfo>> {
        return try {
            @Suppress("DEPRECATION")
            context.packageManager.getInstalledApplications(0).groupBy { it.uid }
        } catch (_: Exception) { emptyMap() }
    }

    private fun safeLabel(info: ApplicationInfo): String = try {
        context.packageManager.getApplicationLabel(info).toString().ifBlank { info.packageName }
    } catch (_: Exception) { info.packageName }

    private data class DeviceStats(
        val cpuPercent: Float?,
        val ramUsedBytes: Long,
        val ramTotalBytes: Long,
        val downloadBytesPerSecond: Long,
        val uploadBytesPerSecond: Long
    )

    private fun readDeviceStats(): DeviceStats {
        val cpu = readCpuPercent()
        val memory = ActivityManager.MemoryInfo()
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        activityManager.getMemoryInfo(memory)

        val now = SystemClock.elapsedRealtime()
        val rx = TrafficStats.getTotalRxBytes()
        val tx = TrafficStats.getTotalTxBytes()
        var rxRate = 0L
        var txRate = 0L
        val oldAt = previousNetAt
        if (oldAt != null && now > oldAt && rx >= 0L && tx >= 0L) {
            val seconds = (now - oldAt).toDouble() / 1000.0
            rxRate = (((rx - (previousNetRx ?: rx)).coerceAtLeast(0L)) / seconds).toLong()
            txRate = (((tx - (previousNetTx ?: tx)).coerceAtLeast(0L)) / seconds).toLong()
        }
        if (rx >= 0L && tx >= 0L) {
            previousNetRx = rx
            previousNetTx = tx
            previousNetAt = now
        }

        val total = memory.totalMem.coerceAtLeast(0L)
        val available = memory.availMem.coerceIn(0L, total)
        return DeviceStats(
            cpuPercent = cpu,
            ramUsedBytes = (total - available).coerceAtLeast(0L),
            ramTotalBytes = total,
            downloadBytesPerSecond = rxRate,
            uploadBytesPerSecond = txRate
        )
    }

    private fun readCpuPercent(): Float? {
        return try {
            val line = File("/proc/stat").bufferedReader().use { it.readLine() } ?: return null
            val parts = line.trim().split(Regex("\\s+"))
            if (parts.size < 5 || parts[0] != "cpu") return null
            val values = parts.drop(1).mapNotNull { it.toLongOrNull() }
            if (values.size < 4) return null
            val total = values.sum()
            val idle = values[3] + (values.getOrNull(4) ?: 0L)
            val oldTotal = previousCpuTotal
            val oldIdle = previousCpuIdle
            previousCpuTotal = total
            previousCpuIdle = idle
            if (oldTotal == null || oldIdle == null || total <= oldTotal) return null
            val totalDelta = total - oldTotal
            val idleDelta = idle - oldIdle
            (((totalDelta - idleDelta).toFloat() / totalDelta.toFloat()) * 100f).coerceIn(0f, 100f)
        } catch (_: Exception) { null }
    }

    private fun saveToday(rows: List<AppTraffic>) {
        val dateKey = LocalDate.now().format(DateTimeFormatter.ISO_DATE)
        val array = JSONArray()
        rows.forEach { app ->
            array.put(
                JSONObject()
                    .put("uid", app.uid)
                    .put("label", app.label)
                    .put("package", app.packageName)
                    .put("rx", app.rxBytes)
                    .put("tx", app.txBytes)
                    .put("system", app.isSystem)
            )
        }
        preferences.edit().putString("day_$dateKey", array.toString()).apply()

        val cutoff = LocalDate.now().minusDays(30)
        preferences.all.keys.filter { it.startsWith("day_") }.forEach { key ->
            val date = runCatching { LocalDate.parse(key.removePrefix("day_")) }.getOrNull()
            if (date != null && date.isBefore(cutoff)) preferences.edit().remove(key).apply()
        }
    }

    private fun readHistory(): List<DailyTotal> {
        return (0L..6L).mapNotNull { daysAgo ->
            val date = LocalDate.now().minusDays(daysAgo)
            val key = "day_${date.format(DateTimeFormatter.ISO_DATE)}"
            val stored = preferences.getString(key, null) ?: return@mapNotNull null
            val total = runCatching {
                val array = JSONArray(stored)
                var sum = 0L
                for (index in 0 until array.length()) {
                    val item = array.getJSONObject(index)
                    sum += item.optLong("rx") + item.optLong("tx")
                }
                sum
            }.getOrDefault(0L)
            DailyTotal(dateKey = date.toString(), totalBytes = total)
        }.sortedBy { it.dateKey }
    }
}
