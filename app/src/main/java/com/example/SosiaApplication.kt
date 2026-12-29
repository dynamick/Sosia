package com.example

import android.app.ActivityManager
import android.app.Application
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache

private const val EXIT_LOG_TAG = "SosiaExitInfo"
private const val CRASH_LOG_TAG = "SosiaCrash"
private const val EXIT_PREFS_NAME = "sosia_exit_diagnostics"
private const val KEY_LAST_EXIT_TS = "last_reported_exit_ts"

/**
 * Configures Coil with a memory-conscious image cache (RGB_565 + bounded heap share)
 * to prevent OutOfMemoryError and GPU texture pressure on 4 GB RAM Android devices
 * when displaying hero artwork and scrolling Global Atlas portraits.
 */
class SosiaApplication : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        installCrashLogger()
        reportPreviousAbnormalExitIfAny()
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .allowRgb565(true)
            .crossfade(true)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.15)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("sosia_image_cache"))
                    .maxSizeBytes(32L * 1024L * 1024L)
                    .build()
            }
            .build()
    }

    private fun installCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                Log.e(CRASH_LOG_TAG, "Uncaught exception on thread ${thread.name}", throwable)
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun reportPreviousAbnormalExitIfAny() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        runCatching {
            val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return
            val lastExit = am.getHistoricalProcessExitReasons(packageName, 0, 1).firstOrNull() ?: return
            val isAbnormal = when (lastExit.reason) {
                ApplicationExitInfo.REASON_CRASH,
                ApplicationExitInfo.REASON_CRASH_NATIVE,
                ApplicationExitInfo.REASON_ANR,
                ApplicationExitInfo.REASON_LOW_MEMORY,
                -> true
                else -> false
            }
            if (!isAbnormal) return

            val prefs = getSharedPreferences(EXIT_PREFS_NAME, Context.MODE_PRIVATE)
            if (prefs.getLong(KEY_LAST_EXIT_TS, -1L) == lastExit.timestamp) return
            prefs.edit().putLong(KEY_LAST_EXIT_TS, lastExit.timestamp).apply()

            val traceSnippet = runCatching {
                lastExit.traceInputStream?.bufferedReader()?.use { reader ->
                    reader.lineSequence().take(18).joinToString(" | ")
                }
            }.getOrNull().orEmpty()

            Log.e(
                EXIT_LOG_TAG,
                "Previous abnormal exit: reason=${lastExit.reason}, status=${lastExit.status}, " +
                    "desc=${lastExit.description.orEmpty()}" +
                    if (traceSnippet.isNotBlank()) " trace=$traceSnippet" else "",
            )
        }
    }
}
