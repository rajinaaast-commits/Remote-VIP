package com.example.optimization

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class MemorySnapshot(
    val totalRamMb: Int,
    val availRamMb: Int,
    val usedRamMb: Int,
    val usedPercent: Int,
    val isLowMemory: Boolean,
    val appUsedHeapMb: Int,
    val appMaxHeapMb: Int,
    val appFreeHeapMb: Int,
    val appCacheBytes: Long
)

data class OptimizationResult(
    val beforeSnapshot: MemorySnapshot,
    val afterSnapshot: MemorySnapshot,
    val cacheClearedBytes: Long,
    val processesTrimmed: Int,
    val heapReclaimedMb: Int,
    val ramGainedMb: Int,
    val timestampMs: Long = System.currentTimeMillis()
) {
    fun toSummaryText(): String {
        val cacheLabel = TvMemoryCacheOptimizer.formatBytes(cacheClearedBytes)
        val ramLabel = if (ramGainedMb > 0) "+${ramGainedMb} MB RAM freed" else "${afterSnapshot.availRamMb} MB RAM free"
        return "Cleared $cacheLabel cache • $ramLabel • Trimmed $processesTrimmed background apps"
    }
}

/**
 * TV Performance, Cache & Memory Optimization Engine tailored for 1 GB RAM Android TVs.
 *
 * Strictly Google Play compliant (zero restricted system permissions):
 * - Measures and clears all app-owned internal, code, and external cache directories.
 * - Trims non-essential background processes via ActivityManager.killBackgroundProcesses.
 * - Reclaims idle JVM/Compose heap memory and handles ComponentCallbacks2 memory pressure.
 * - Opens Android TV native Storage Cached Data settings when user wants system-wide clearing.
 */
object TvMemoryCacheOptimizer {

    private const val TAG = "TvMemoryCacheOptimizer"

    private val PROTECTED_PROCESS_KEYWORDS = listOf(
        "system",
        "com.android.systemui",
        "android.process.media",
        "inputmethod",
        "launcher",
        "leanback",
        "surfaceflinger"
    )

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 KB"
        val kb = bytes / 1024.0
        if (kb < 1024.0) {
            return String.format(Locale.US, "%.1f KB", kb)
        }
        val mb = kb / 1024.0
        if (mb < 1024.0) {
            return String.format(Locale.US, "%.2f MB", mb)
        }
        return String.format(Locale.US, "%.2f GB", mb / 1024.0)
    }

    fun calculateDirectorySizeBytes(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        var total = 0L
        val children = dir.listFiles() ?: return 0L
        for (child in children) {
            total += if (child.isDirectory) {
                calculateDirectorySizeBytes(child)
            } else {
                child.length()
            }
        }
        return total
    }

    fun clearDirectoryContents(dir: File?): Long {
        if (dir == null || !dir.exists() || !dir.isDirectory) return 0L
        var cleared = 0L
        val children = dir.listFiles() ?: return 0L
        for (child in children) {
            cleared += deleteRecursivelyCountingBytes(child)
        }
        return cleared
    }

    private fun deleteRecursivelyCountingBytes(file: File): Long {
        var bytes = 0L
        if (file.isDirectory) {
            file.listFiles()?.forEach { child ->
                bytes += deleteRecursivelyCountingBytes(child)
            }
            try {
                file.delete()
            } catch (_: Exception) {}
        } else {
            val size = file.length()
            try {
                if (file.delete()) {
                    bytes += size
                }
            } catch (_: Exception) {}
        }
        return bytes
    }

    fun measureTotalAppCacheBytes(context: Context): Long {
        val dirs = linkedSetOf<File?>()
        dirs.add(context.cacheDir)
        dirs.add(context.codeCacheDir)
        try {
            dirs.addAll(context.externalCacheDirs.filterNotNull())
        } catch (_: Exception) {}
        return dirs.sumOf { calculateDirectorySizeBytes(it) }
    }

    fun clearAllAppCaches(context: Context): Long {
        val dirs = linkedSetOf<File?>()
        dirs.add(context.cacheDir)
        dirs.add(context.codeCacheDir)
        try {
            dirs.addAll(context.externalCacheDirs.filterNotNull())
        } catch (_: Exception) {}

        var totalCleared = 0L
        for (dir in dirs) {
            totalCleared += clearDirectoryContents(dir)
        }
        Log.i(TAG, "Cleared app cache total: ${formatBytes(totalCleared)}")
        return totalCleared
    }

    fun captureSnapshotSync(context: Context): MemorySnapshot {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo()
        try {
            am?.getMemoryInfo(memoryInfo)
        } catch (e: Exception) {
            Log.w(TAG, "Error reading ActivityManager MemoryInfo", e)
        }

        val totalRamMb = (memoryInfo.totalMem / (1024 * 1024)).toInt()
        val availRamMb = (memoryInfo.availMem / (1024 * 1024)).toInt()
        val usedRamMb = (totalRamMb - availRamMb).coerceAtLeast(0)
        val usedPercent = if (totalRamMb > 0) ((usedRamMb.toFloat() / totalRamMb) * 100f).toInt() else 0

        val runtime = Runtime.getRuntime()
        val maxHeapMb = (runtime.maxMemory() / (1024 * 1024)).toInt()
        val totalHeapMb = (runtime.totalMemory() / (1024 * 1024)).toInt()
        val freeHeapMb = (runtime.freeMemory() / (1024 * 1024)).toInt()
        val usedHeapMb = (totalHeapMb - freeHeapMb).coerceAtLeast(0)

        val cacheBytes = measureTotalAppCacheBytes(context)

        return MemorySnapshot(
            totalRamMb = totalRamMb,
            availRamMb = availRamMb,
            usedRamMb = usedRamMb,
            usedPercent = usedPercent,
            isLowMemory = memoryInfo.lowMemory,
            appUsedHeapMb = usedHeapMb,
            appMaxHeapMb = maxHeapMb,
            appFreeHeapMb = freeHeapMb,
            appCacheBytes = cacheBytes
        )
    }

    suspend fun captureSnapshot(context: Context): MemorySnapshot = withContext(Dispatchers.IO) {
        captureSnapshotSync(context)
    }

    suspend fun optimizeTvPerformance(context: Context): OptimizationResult = withContext(Dispatchers.IO) {
        val before = captureSnapshotSync(context)

        // 1. Clear all app internal, code, and external cache files
        val clearedBytes = clearAllAppCaches(context)

        // 2. Trim dormant background processes safely to free TV RAM
        val trimmedCount = trimBackgroundProcesses(context)

        // 3. Reclaim unreferenced heap objects so GC pressure stays low on 1 GB RAM TVs
        trimLightweightMemory()

        val after = captureSnapshotSync(context)
        val heapReclaimed = (before.appUsedHeapMb - after.appUsedHeapMb).coerceAtLeast(0)
        val ramGained = (after.availRamMb - before.availRamMb).coerceAtLeast(0)

        OptimizationResult(
            beforeSnapshot = before,
            afterSnapshot = after,
            cacheClearedBytes = clearedBytes,
            processesTrimmed = trimmedCount,
            heapReclaimedMb = heapReclaimed,
            ramGainedMb = ramGained
        )
    }

    private fun trimBackgroundProcesses(context: Context): Int {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return 0
        var trimmed = 0
        try {
            val running = am.runningAppProcesses ?: emptyList()
            val candidatePackages = linkedSetOf<String>()
            for (proc in running) {
                val procName = proc.processName ?: continue
                if (procName == context.packageName) continue
                val lower = procName.lowercase(Locale.US)
                if (PROTECTED_PROCESS_KEYWORDS.any { lower.contains(it) }) continue
                proc.pkgList?.forEach { pkg ->
                    if (pkg != context.packageName) {
                        candidatePackages.add(pkg)
                    }
                }
            }
            for (pkg in candidatePackages) {
                try {
                    am.killBackgroundProcesses(pkg)
                    trimmed++
                } catch (_: Exception) {}
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error trimming background processes", e)
        }
        return trimmed
    }

    /**
     * Fast synchronous memory trim called on Android OS onTrimMemory callbacks.
     */
    fun trimLightweightMemory() {
        try {
            System.gc()
        } catch (_: Exception) {}
    }

    /**
     * Opens Android TV Storage Settings where Android OS exposes system-wide "Cached data" clearing.
     */
    fun openSystemStorageSettings(context: Context): Boolean {
        val intents = listOf(
            Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
            Intent(Settings.ACTION_MEMORY_CARD_SETTINGS),
            Intent(Settings.ACTION_APPLICATION_SETTINGS)
        )
        for (intent in intents) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return true
            } catch (_: Exception) {}
        }
        return false
    }
}
