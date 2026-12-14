package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache

/**
 * Configures Coil with a memory-conscious image cache (RGB_565 + bounded heap share)
 * to prevent OutOfMemoryError and GPU texture pressure on 4 GB RAM Android devices
 * when displaying hero artwork and scrolling Global Atlas portraits.
 */
class SosiaApplication : Application(), ImageLoaderFactory {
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
}
