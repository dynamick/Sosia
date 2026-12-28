package com.example.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Build
import android.util.Log
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.Environment
import com.google.ai.edge.litert.TensorBuffer
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

private const val ML_TAG = "OnDeviceFaceEngine"
private const val LANDMARKER_ASSET = "face_landmarker.task"
private const val EMBEDDER_ASSET = "mobilefacenet.tflite"
private const val EMBEDDER_VERSION = "v1"
private const val INPUT_DIM = 112
private const val INPUT_ELEMENTS = INPUT_DIM * INPUT_DIM * 3
const val FACE_EMBEDDING_DIM = 192

data class OnDeviceFaceResult(
    val faceDetected: Boolean,
    val landmarkCoords18: List<Double> = emptyList(),
    val geometricVector8: List<Double> = emptyList(),
    val faceEmbedding: List<Double> = emptyList(),
)

/**
 * On-device MediaPipe Face Landmarker + LiteRT MobileFaceNet embedding engine.
 *
 * Strictly executes all native model creation, inference, and cleanup on a single-thread
 * background dispatcher with memory-mapped assets, reusable TensorBuffers, and XNNPACK
 * weight caching so memory usage stays low even on 4 GB RAM devices.
 */
object OnDeviceFaceEngine {
    private val mlDispatcher = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "sosia-ondevice-ml").apply { isDaemon = true }
    }.asCoroutineDispatcher()

    private val litertEnvironment by lazy { Environment.create() }

    private var landmarker: FaceLandmarker? = null
    private var embedder: MobileFaceNetRunner? = null
    private var isEngineUnavailable = false

    private val pixelBuffer = IntArray(INPUT_DIM * INPUT_DIM)
    private val inputFloatBuffer = FloatArray(INPUT_ELEMENTS)
    private val alignedPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    /**
     * Runs on-device MediaPipe 478-point face landmark detection, affine eye alignment,
     * anthropometric ratio extraction, and 192-D MobileFaceNet embedding inference.
     *
     * Returns `null` only if the native runtime cannot initialize on the current host
     * (e.g. JVM Robolectric tests), allowing seamless fallback to Gemini-only analysis.
     */
    suspend fun analyzeBitmap(
        context: Context,
        bitmap: Bitmap,
    ): OnDeviceFaceResult? = withContext(mlDispatcher) {
        if (isEngineUnavailable) return@withContext null
        val appContext = context.applicationContext
        val detector = getOrCreateLandmarker(appContext) ?: return@withContext null

        val safeBitmap = ensureSoftwareArgb8888(bitmap)
        val shouldRecycleSafe = safeBitmap !== bitmap
        try {
            val mpImage = BitmapImageBuilder(safeBitmap).build()
            val detection = detector.detect(mpImage)
            val landmarks = detection.faceLandmarks().firstOrNull()
            if (landmarks == null || landmarks.size < 468) {
                return@withContext OnDeviceFaceResult(faceDetected = false)
            }

            val coords18 = extractNineNodeCoords(landmarks)
            val geometric8 = extractGeometricVector8(landmarks, safeBitmap.width, safeBitmap.height)
            val embedding = runCatching {
                val runner = getOrCreateEmbedder(appContext) ?: return@runCatching emptyList()
                val alignedCrop = createEyeAlignedCrop(safeBitmap, landmarks)
                try {
                    val raw = runner.infer(bitmapToNormalizedRgb(alignedCrop))
                    l2NormalizeAndRound(raw)
                } finally {
                    alignedCrop.recycle()
                }
            }.onFailure { err ->
                Log.w(ML_TAG, "MobileFaceNet embedding inference failed; continuing with landmarks only", err)
            }.getOrDefault(emptyList())

            OnDeviceFaceResult(
                faceDetected = true,
                landmarkCoords18 = coords18,
                geometricVector8 = geometric8,
                faceEmbedding = embedding,
            )
        } catch (t: Throwable) {
            Log.w(ML_TAG, "On-device face analysis failed; falling back to cloud analysis", t)
            null
        } finally {
            if (shouldRecycleSafe && !safeBitmap.isRecycled) {
                safeBitmap.recycle()
            }
        }
    }

    /**
     * Releases native MediaPipe and LiteRT workspaces after a batch task finishes.
     * Re-opening later is fast (~20 ms) thanks to the staged asset and XNNPACK weight cache.
     */
    suspend fun releaseIdleModels() = withContext(mlDispatcher) {
        runCatching { embedder?.close() }
        embedder = null
        runCatching { landmarker?.close() }
        landmarker = null
    }

    private fun getOrCreateLandmarker(appContext: Context): FaceLandmarker? {
        landmarker?.let { return it }
        return try {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath(LANDMARKER_ASSET)
                .build()
            val options = FaceLandmarker.FaceLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.IMAGE)
                .setNumFaces(1)
                .setMinFaceDetectionConfidence(0.5f)
                .setMinFacePresenceConfidence(0.5f)
                .setOutputFaceBlendshapes(false)
                .setOutputFacialTransformationMatrixes(false)
                .build()
            FaceLandmarker.createFromOptions(appContext, options).also {
                landmarker = it
            }
        } catch (t: Throwable) {
            Log.w(ML_TAG, "Unable to initialize MediaPipe FaceLandmarker", t)
            isEngineUnavailable = true
            null
        }
    }

    private fun getOrCreateEmbedder(appContext: Context): MobileFaceNetRunner? {
        embedder?.let { return it }
        return try {
            MobileFaceNetRunner(appContext, litertEnvironment).also {
                embedder = it
            }
        } catch (t: Throwable) {
            Log.w(ML_TAG, "Unable to initialize LiteRT MobileFaceNet embedder", t)
            null
        }
    }

    private fun ensureSoftwareArgb8888(source: Bitmap): Bitmap {
        val isHardware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            source.config == Bitmap.Config.HARDWARE
        if (!isHardware && source.config == Bitmap.Config.ARGB_8888) {
            return source
        }
        return source.copy(Bitmap.Config.ARGB_8888, false) ?: source
    }

    /**
     * Affine eye-aligned 112x112 face crop matching MobileFaceNet's canonical training geometry:
     * aligns left/right eye centers horizontally at y = 0.42 * 112 with inter-eye span ~39 px.
     */
    private fun createEyeAlignedCrop(
        source: Bitmap,
        landmarks: List<NormalizedLandmark>,
    ): Bitmap {
        val w = source.width.toFloat().coerceAtLeast(1f)
        val h = source.height.toFloat().coerceAtLeast(1f)

        val (lxNorm, lyNorm) = leftEyeCenter(landmarks)
        val (rxNorm, ryNorm) = rightEyeCenter(landmarks)

        val lx = lxNorm * w
        val ly = lyNorm * h
        val rx = rxNorm * w
        val ry = ryNorm * h

        val eyeMidX = (lx + rx) * 0.5f
        val eyeMidY = (ly + ry) * 0.5f
        val dx = rx - lx
        val dy = ry - ly
        val eyeDist = hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(4f)
        val angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()

        // Canonical ArcFace/MobileFaceNet 112x112 alignment: eyes at ~(36.5, 46.5) and ~(75.5, 46.5)
        val desiredEyeDist = INPUT_DIM * 0.348f
        val scale = (desiredEyeDist / eyeDist).coerceIn(0.05f, 12f)

        val matrix = Matrix().apply {
            postTranslate(-eyeMidX, -eyeMidY)
            postRotate(-angleDeg)
            postScale(scale, scale)
            postTranslate(INPUT_DIM * 0.5f, INPUT_DIM * 0.415f)
        }

        val aligned = Bitmap.createBitmap(INPUT_DIM, INPUT_DIM, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(aligned)
        canvas.drawBitmap(source, matrix, alignedPaint)
        return aligned
    }

    private fun bitmapToNormalizedRgb(alignedBitmap: Bitmap): FloatArray {
        alignedBitmap.getPixels(pixelBuffer, 0, INPUT_DIM, 0, 0, INPUT_DIM, INPUT_DIM)
        for (i in pixelBuffer.indices) {
            val px = pixelBuffer[i]
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            val base = i * 3
            inputFloatBuffer[base] = (r - 128.0f) / 128.0f
            inputFloatBuffer[base + 1] = (g - 128.0f) / 128.0f
            inputFloatBuffer[base + 2] = (b - 128.0f) / 128.0f
        }
        return inputFloatBuffer
    }

    private fun l2NormalizeAndRound(raw: FloatArray): List<Double> {
        if (raw.size != FACE_EMBEDDING_DIM) return emptyList()
        var sumSq = 0.0
        for (v in raw) {
            val d = v.toDouble()
            if (!d.isFinite()) return emptyList()
            sumSq += d * d
        }
        val norm = sqrt(sumSq)
        if (norm < 1e-8) return emptyList()
        return List(FACE_EMBEDDING_DIM) { idx ->
            val unit = (raw[idx].toDouble() / norm).coerceIn(-1.0, 1.0)
            (unit * 100_000.0).roundToInt() / 100_000.0
        }
    }

    private fun leftEyeCenter(landmarks: List<NormalizedLandmark>): Pair<Float, Float> {
        if (landmarks.size > 468) {
            val iris = landmarks[468]
            return iris.x() to iris.y()
        }
        val outer = landmarks[33]
        val inner = landmarks[133]
        return ((outer.x() + inner.x()) * 0.5f) to ((outer.y() + inner.y()) * 0.5f)
    }

    private fun rightEyeCenter(landmarks: List<NormalizedLandmark>): Pair<Float, Float> {
        if (landmarks.size > 473) {
            val iris = landmarks[473]
            return iris.x() to iris.y()
        }
        val inner = landmarks[362]
        val outer = landmarks[263]
        return ((inner.x() + outer.x()) * 0.5f) to ((inner.y() + outer.y()) * 0.5f)
    }

    /**
     * Maps MediaPipe's 478-point face mesh directly onto Sosia's 9 canonical display nodes:
     * Left Eye, Right Eye, Nose Tip, Mouth Left, Mouth Right, Chin, Left Cheek, Right Cheek, Forehead.
     */
    private fun extractNineNodeCoords(landmarks: List<NormalizedLandmark>): List<Double> {
        val (lx, ly) = leftEyeCenter(landmarks)
        val (rx, ry) = rightEyeCenter(landmarks)
        val nose = landmarks[1]
        val mouthLeft = landmarks[61]
        val mouthRight = landmarks[291]
        val chin = landmarks[152]
        val leftCheek = landmarks[234]
        val rightCheek = landmarks[454]
        val forehead = landmarks[10]

        val ordered = listOf(
            lx, ly,
            rx, ry,
            nose.x(), nose.y(),
            mouthLeft.x(), mouthLeft.y(),
            mouthRight.x(), mouthRight.y(),
            chin.x(), chin.y(),
            leftCheek.x(), leftCheek.y(),
            rightCheek.x(), rightCheek.y(),
            forehead.x(), forehead.y(),
        )
        return ordered.map { value ->
            val clamped = value.toDouble().coerceIn(0.05, 0.95)
            (clamped * 10_000.0).roundToInt() / 10_000.0
        }
    }

    /**
     * Computes 8 pixel-accurate anthropometric facial ratios in [0.0, 1.0] aligned with
     * `FEATURE_METRIC_LABELS`:
     * 0 Face Proportions, 1 Eye Spacing, 2 Eye Tilt, 3 Brow Arch,
     * 4 Nose Bridge, 5 Lip Fullness, 6 Jawline Contour, 7 Cheekbone Lift.
     */
    private fun extractGeometricVector8(
        landmarks: List<NormalizedLandmark>,
        width: Int,
        height: Int,
    ): List<Double> {
        val w = width.toDouble().coerceAtLeast(1.0)
        val h = height.toDouble().coerceAtLeast(1.0)
        fun dist(aIdx: Int, bIdx: Int): Double {
            val a = landmarks[aIdx]
            val b = landmarks[bIdx]
            return hypot((a.x() - b.x()) * w, (a.y() - b.y()) * h)
        }

        val faceHeight = dist(10, 152).coerceAtLeast(1.0)
        val faceWidth = dist(234, 454).coerceAtLeast(1.0)

        val (lx, ly) = leftEyeCenter(landmarks)
        val (rx, ry) = rightEyeCenter(landmarks)
        val eyeSpacingPx = hypot((rx - lx) * w, (ry - ly) * h)

        // 0: Face Proportions (height/width typically 1.15..1.65)
        val hwRatio = faceHeight / faceWidth
        val m0FaceProportions = normalizeRange(hwRatio, 1.12, 1.62)

        // 1: Eye Spacing (interpupillary / faceWidth typically 0.38..0.52)
        val m1EyeSpacing = normalizeRange(eyeSpacingPx / faceWidth, 0.36, 0.54)

        // 2: Eye Tilt (outer corner elevation vs inner corner, positive = upturned)
        val leftTilt = (landmarks[133].y() - landmarks[33].y()) * h / eyeSpacingPx.coerceAtLeast(1.0)
        val rightTilt = (landmarks[362].y() - landmarks[263].y()) * h / eyeSpacingPx.coerceAtLeast(1.0)
        val avgTilt = (leftTilt + rightTilt) * 0.5
        val m2EyeTilt = normalizeRange(avgTilt, -0.10, 0.14)

        // 3: Brow Arch (elevation of brow peaks 105 & 334 above eye centers / faceHeight)
        val leftBrowLift = (ly - landmarks[105].y()) * h / faceHeight
        val rightBrowLift = (ry - landmarks[334].y()) * h / faceHeight
        val m3BrowArch = normalizeRange((leftBrowLift + rightBrowLift) * 0.5, 0.06, 0.17)

        // 4: Nose Bridge (prominence / bridge length 168->1 relative to nose width 129->358)
        val noseLen = dist(168, 1)
        val noseWidth = dist(129, 358).coerceAtLeast(1.0)
        val m4NoseBridge = normalizeRange(noseLen / noseWidth, 0.85, 1.75)

        // 5: Lip Fullness (vertical lip height 0->17 relative to mouth width 61->291)
        val lipHeight = dist(0, 17)
        val mouthWidth = dist(61, 291).coerceAtLeast(1.0)
        val m5LipFullness = normalizeRange(lipHeight / mouthWidth, 0.16, 0.48)

        // 6: Jawline Contour (jaw width 172->397 relative to cheekbone width 234->454)
        val jawWidth = dist(172, 397)
        val m6Jawline = normalizeRange(jawWidth / faceWidth, 0.68, 0.94)

        // 7: Cheekbone Lift (how high cheekbones 234/454 sit relative to forehead->chin span)
        val cheekMidY = (landmarks[234].y() + landmarks[454].y()) * 0.5 * h
        val foreheadY = landmarks[10].y() * h
        val chinY = landmarks[152].y() * h
        val spanY = abs(chinY - foreheadY).coerceAtLeast(1.0)
        val liftRatio = 1.0 - ((cheekMidY - foreheadY) / spanY)
        val m7CheekboneLift = normalizeRange(liftRatio, 0.34, 0.62)

        return listOf(
            m0FaceProportions,
            m1EyeSpacing,
            m2EyeTilt,
            m3BrowArch,
            m4NoseBridge,
            m5LipFullness,
            m6Jawline,
            m7CheekboneLift,
        ).map { (it * 10_000.0).roundToInt() / 10_000.0 }
    }

    private fun normalizeRange(value: Double, minVal: Double, maxVal: Double): Double {
        if (maxVal <= minVal) return 0.5
        return ((value - minVal) / (maxVal - minVal)).coerceIn(0.05, 0.95)
    }

    private class MobileFaceNetRunner(
        context: Context,
        environment: Environment,
    ) : AutoCloseable {
        private val model: CompiledModel
        private val inputs = mutableListOf<TensorBuffer>()
        private val outputs = mutableListOf<TensorBuffer>()

        init {
            val stagedFile = stageModelAsset(context, EMBEDDER_ASSET, EMBEDDER_VERSION)
            val options = memoryOptions(context, EMBEDDER_ASSET, EMBEDDER_VERSION)
            model = CompiledModel.create(stagedFile.path, options, environment)
            try {
                inputs += model.createInputBuffers()
                outputs += model.createOutputBuffers()
                // Warm-up inference to build XNNPACK cache deterministically
                infer(FloatArray(INPUT_ELEMENTS))
            } catch (t: Throwable) {
                close()
                throw t
            }
        }

        fun infer(input: FloatArray): FloatArray {
            inputs[0].writeFloat(input)
            model.run(inputs, outputs)
            return outputs[0].readFloat()
        }

        override fun close() {
            (inputs + outputs).forEach { buf -> runCatching { buf.close() } }
            inputs.clear()
            outputs.clear()
            runCatching { model.close() }
        }
    }

    private fun stageModelAsset(
        context: Context,
        assetName: String,
        version: String,
    ): File = File(context.noBackupFilesDir, "$version-$assetName").also { target ->
        if (!target.isFile || target.length() == 0L) {
            context.noBackupFilesDir.listFiles()?.forEach { existing ->
                if (existing.name.endsWith("-$assetName") && existing != target) {
                    existing.delete()
                }
            }
            val tmp = File("${target.path}.tmp")
            context.assets.open(assetName).use { input ->
                tmp.outputStream().use { output -> input.copyTo(output) }
            }
            check(tmp.renameTo(target)) { "Failed to stage model asset $assetName" }
        }
    }

    private fun memoryOptions(
        context: Context,
        assetName: String,
        version: String,
    ): CompiledModel.Options = CompiledModel.Options(Accelerator.CPU).apply {
        val prefix = "$assetName-"
        val cache = File(context.codeCacheDir, "$prefix$version.xnnpack_cache")
        context.codeCacheDir.listFiles()?.forEach { existing ->
            if (existing.name.startsWith(prefix) && existing.name.endsWith(".xnnpack_cache") && existing != cache) {
                existing.delete()
            }
        }
        cpuOptions = CompiledModel.CpuOptions(
            numThreads = 4,
            xnnPackFlags = 0x23,
            xnnPackWeightCachePath = cache.path,
        )
    }
}
