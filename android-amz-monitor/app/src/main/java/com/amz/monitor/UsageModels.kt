package com.amz.monitor

data class AppTraffic(
    val uid: Int,
    val label: String,
    val packageName: String,
    val rxBytes: Long,
    val txBytes: Long,
    val isSystem: Boolean
) {
    val totalBytes: Long get() = rxBytes + txBytes
}

data class DailyTotal(val dateKey: String, val totalBytes: Long)

data class MonitorSnapshot(
    val hasUsageAccess: Boolean = false,
    val apps: List<AppTraffic> = emptyList(),
    val wifiBytes: Long = 0L,
    val mobileBytes: Long = 0L,
    val cpuPercent: Float? = null,
    val ramUsedBytes: Long = 0L,
    val ramTotalBytes: Long = 0L,
    val downloadBytesPerSecond: Long = 0L,
    val uploadBytesPerSecond: Long = 0L,
    val updatedAtMillis: Long = 0L,
    val errorMessage: String? = null,
    val history: List<DailyTotal> = emptyList()
) {
    val totalBytes: Long get() = wifiBytes + mobileBytes
}
