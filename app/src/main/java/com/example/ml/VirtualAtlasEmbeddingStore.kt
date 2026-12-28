package com.example.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.example.data.VirtualAtlasCatalog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

private const val STORE_TAG = "VirtualAtlasEmbeddings"
private const val CACHE_FILE_NAME = "virtual_atlas_embeddings_v1.json"
private const val MAX_INDEX_DECODE_DIM = 320

/**
 * Persists on-device 192-D MobileFaceNet embeddings for all bundled Virtual Atlas portraits.
 *
 * On first launch after install, computes embeddings sequentially in the background at low RAM
 * (< 1 MB per decoded thumbnail, immediately recycled) using the exact same MediaPipe + LiteRT
 * pipeline as live user scans, then persists atomically to `noBackupFilesDir`. Subsequent launches
 * load all 113 embeddings from disk in a few milliseconds.
 */
object VirtualAtlasEmbeddingStore {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val indexingStarted = AtomicBoolean(false)

    private val _embeddings = MutableStateFlow<Map<String, List<Double>>>(emptyMap())
    val embeddings: StateFlow<Map<String, List<Double>>> = _embeddings.asStateFlow()

    fun ensureIndexed(context: Context) {
        if (!indexingStarted.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        scope.launch {
            try {
                val cached = loadFromDisk(appContext).toMutableMap()
                if (cached.isNotEmpty()) {
                    _embeddings.value = cached.toMap()
                }

                val profiles = VirtualAtlasCatalog.profiles
                val missing = profiles.filter { it.userId !in cached }
                if (missing.isEmpty()) return@launch

                var addedSinceLastEmit = 0
                var consecutiveFailures = 0
                for (profile in missing) {
                    val drawableRes = VirtualAtlasCatalog.resolveDrawableRes(profile.avatarUrl) ?: continue
                    val bitmap = decodeCompactDrawable(appContext, drawableRes) ?: continue
                    val result = try {
                        OnDeviceFaceEngine.analyzeBitmap(appContext, bitmap)
                    } finally {
                        if (!bitmap.isRecycled) bitmap.recycle()
                    }

                    if (result == null) {
                        // Native ML runtime unavailable (e.g. JVM unit test) — stop gracefully
                        consecutiveFailures++
                        if (consecutiveFailures >= 2) break
                        continue
                    }
                    consecutiveFailures = 0

                    if (result.faceDetected && result.faceEmbedding.size == FACE_EMBEDDING_DIM) {
                        cached[profile.userId] = result.faceEmbedding
                        addedSinceLastEmit++
                        if (addedSinceLastEmit >= 12) {
                            _embeddings.value = cached.toMap()
                            addedSinceLastEmit = 0
                        }
                    }
                }

                if (cached.isNotEmpty()) {
                    _embeddings.value = cached.toMap()
                    saveToDisk(appContext, cached)
                }
                OnDeviceFaceEngine.releaseIdleModels()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(STORE_TAG, "Background virtual atlas embedding indexing skipped", t)
            }
        }
    }

    private fun decodeCompactDrawable(context: Context, drawableRes: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(context.resources, drawableRes, bounds)
            val maxSide = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
            var sampleSize = 1
            while (maxSide / (sampleSize * 2) >= MAX_INDEX_DECODE_DIM) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeResource(context.resources, drawableRes, decodeOpts)
        }.getOrNull()
    }

    private fun loadFromDisk(context: Context): Map<String, List<Double>> {
        val file = File(context.noBackupFilesDir, CACHE_FILE_NAME)
        if (!file.isFile) return emptyMap()
        return runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val result = mutableMapOf<String, List<Double>>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val arr = root.optJSONArray(id) ?: continue
                if (arr.length() != FACE_EMBEDDING_DIM) continue
                val vec = List(FACE_EMBEDDING_DIM) { idx -> arr.optDouble(idx, 0.0) }
                if (vec.any { it != 0.0 }) {
                    result[id] = vec
                }
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun saveToDisk(context: Context, data: Map<String, List<Double>>) {
        runCatching {
            val root = JSONObject()
            data.forEach { (id, vec) ->
                if (vec.size == FACE_EMBEDDING_DIM) {
                    val arr = JSONArray()
                    vec.forEach { arr.put(it) }
                    root.put(id, arr)
                }
            }
            val target = File(context.noBackupFilesDir, CACHE_FILE_NAME)
            val tmp = File("${target.path}.tmp")
            tmp.writeText(root.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }.onFailure { err ->
            Log.w(STORE_TAG, "Failed to persist virtual atlas embedding cache", err)
        }
    }
}
