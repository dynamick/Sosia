package com.example.ml

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.example.data.VirtualAtlasCatalog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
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
private const val VOLUMETRIC_CACHE_FILE_NAME = "virtual_atlas_volumetric3d_v1.json"
private const val MAX_INDEX_DECODE_DIM = 256
private const val STARTUP_SETTLE_DELAY_MS = 4_000L
private const val INTER_PORTRAIT_YIELD_MS = 45L

/**
 * Persists on-device 192-D MobileFaceNet embeddings and 12-D rigid 3D volumetric facial vectors
 * for bundled Virtual Atlas portraits.
 *
 * - `loadCachedOnly(context)` reads any already-persisted cache from disk with zero native ML calls.
 * - `ensureIndexed(context)` defers background indexing until after app startup settles, skips bulk
 *   indexing on low-RAM devices, paces inference gently so UI/AdMob/Coil memory stays calm, and
 *   saves incremental checkpoints to disk.
 */
object VirtualAtlasEmbeddingStore {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cacheLoaded = AtomicBoolean(false)
    private val indexingStarted = AtomicBoolean(false)

    private val _embeddings = MutableStateFlow<Map<String, List<Double>>>(emptyMap())
    val embeddings: StateFlow<Map<String, List<Double>>> = _embeddings.asStateFlow()

    private val _volumetric3dVectors = MutableStateFlow<Map<String, List<Double>>>(emptyMap())
    val volumetric3dVectors: StateFlow<Map<String, List<Double>>> = _volumetric3dVectors.asStateFlow()

    /**
     * Loads any previously computed embeddings and 3D volumetric vectors from local disk without
     * invoking native ML runtimes.
     */
    fun loadCachedOnly(context: Context) {
        if (!cacheLoaded.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        scope.launch {
            val cached = loadFromDisk(appContext, CACHE_FILE_NAME, FACE_EMBEDDING_DIM)
            if (cached.isNotEmpty()) {
                _embeddings.value = cached
            }
            val cachedVol = loadFromDisk(appContext, VOLUMETRIC_CACHE_FILE_NAME, VOLUMETRIC_3D_DIM)
            if (cachedVol.isNotEmpty()) {
                _volumetric3dVectors.value = cachedVol
            }
        }
    }

    fun ensureIndexed(context: Context) {
        loadCachedOnly(context)
        if (!indexingStarted.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        scope.launch {
            try {
                // Allow MainActivity, Compose, Coil, Firebase, and AdMob to finish cold-start work first.
                delay(STARTUP_SETTLE_DELAY_MS)

                val activityManager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                if (activityManager?.isLowRamDevice == true) {
                    Log.i(STORE_TAG, "Skipping bulk Virtual Atlas indexing on low-RAM device.")
                    return@launch
                }

                val cached = loadFromDisk(appContext, CACHE_FILE_NAME, FACE_EMBEDDING_DIM).toMutableMap()
                if (cached.isNotEmpty()) {
                    _embeddings.value = cached.toMap()
                }
                val cachedVol = loadFromDisk(appContext, VOLUMETRIC_CACHE_FILE_NAME, VOLUMETRIC_3D_DIM).toMutableMap()
                if (cachedVol.isNotEmpty()) {
                    _volumetric3dVectors.value = cachedVol.toMap()
                }

                val profiles = VirtualAtlasCatalog.profiles
                val missing = profiles.filter { it.userId !in cached || it.userId !in cachedVol }
                if (missing.isEmpty()) return@launch

                var addedSinceLastSave = 0
                var consecutiveFailures = 0
                var embedderUnavailable = false
                for (profile in missing) {
                    if (embedderUnavailable && profile.userId in cachedVol) continue
                    val drawableRes = VirtualAtlasCatalog.resolveDrawableRes(profile.avatarUrl) ?: continue
                    val bitmap = decodeCompactDrawable(appContext, drawableRes) ?: continue
                    val result = try {
                        OnDeviceFaceEngine.analyzeBitmap(appContext, bitmap)
                    } finally {
                        if (!bitmap.isRecycled) bitmap.recycle()
                    }

                    if (result == null) {
                        consecutiveFailures++
                        if (consecutiveFailures >= 2) break
                        continue
                    }
                    consecutiveFailures = 0

                    var updated = false
                    if (result.faceDetected && result.volumetric3dVector12.size == VOLUMETRIC_3D_DIM) {
                        cachedVol[profile.userId] = result.volumetric3dVector12
                        updated = true
                    }
                    if (result.faceDetected && result.faceEmbedding.size == FACE_EMBEDDING_DIM) {
                        cached[profile.userId] = result.faceEmbedding
                        updated = true
                    } else if (result.faceDetected && result.faceEmbedding.isEmpty()) {
                        embedderUnavailable = true
                        if (cachedVol.size >= profiles.size) break
                    }

                    if (updated) {
                        addedSinceLastSave++
                        if (addedSinceLastSave >= 15) {
                            _embeddings.value = cached.toMap()
                            _volumetric3dVectors.value = cachedVol.toMap()
                            saveToDisk(appContext, CACHE_FILE_NAME, FACE_EMBEDDING_DIM, cached)
                            saveToDisk(appContext, VOLUMETRIC_CACHE_FILE_NAME, VOLUMETRIC_3D_DIM, cachedVol)
                            addedSinceLastSave = 0
                        }
                    }

                    delay(INTER_PORTRAIT_YIELD_MS)
                }

                if (cached.isNotEmpty()) {
                    _embeddings.value = cached.toMap()
                    saveToDisk(appContext, CACHE_FILE_NAME, FACE_EMBEDDING_DIM, cached)
                }
                if (cachedVol.isNotEmpty()) {
                    _volumetric3dVectors.value = cachedVol.toMap()
                    saveToDisk(appContext, VOLUMETRIC_CACHE_FILE_NAME, VOLUMETRIC_3D_DIM, cachedVol)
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

    private fun loadFromDisk(
        context: Context,
        fileName: String,
        expectedDim: Int,
    ): Map<String, List<Double>> {
        val file = File(context.noBackupFilesDir, fileName)
        if (!file.isFile) return emptyMap()
        return runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val result = mutableMapOf<String, List<Double>>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val arr = root.optJSONArray(id) ?: continue
                if (arr.length() != expectedDim) continue
                val vec = List(expectedDim) { idx -> arr.optDouble(idx, 0.0) }
                if (vec.any { it != 0.0 } && vec.all(Double::isFinite)) {
                    result[id] = vec
                }
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun saveToDisk(
        context: Context,
        fileName: String,
        expectedDim: Int,
        data: Map<String, List<Double>>,
    ) {
        runCatching {
            val root = JSONObject()
            data.forEach { (id, vec) ->
                if (vec.size == expectedDim) {
                    val arr = JSONArray()
                    vec.forEach { arr.put(it) }
                    root.put(id, arr)
                }
            }
            val target = File(context.noBackupFilesDir, fileName)
            val tmp = File("${target.path}.tmp")
            tmp.writeText(root.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }.onFailure { err ->
            Log.w(STORE_TAG, "Failed to persist virtual atlas vector cache ($fileName)", err)
        }
    }
}
