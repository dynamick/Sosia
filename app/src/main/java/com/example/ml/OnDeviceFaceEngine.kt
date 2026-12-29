package com.example.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Build
import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

private const val ML_TAG = "OnDeviceFaceEngine"
private const val ML_SAFETY_PREFS = "sosia_ml_safety_v3"
private const val DETECTOR_ASSET = "face_detector.tflite"
private const val LANDMARKER_ASSET = "face_landmarks_detector.tflite"
private const val EMBEDDER_ASSET = "mobilefacenet.tflite"

private const val DET_INPUT_DIM = 128
private const val DET_ANCHOR_COUNT = 896
private const val DET_SCORE_THRESHOLD = 0.50f

private const val LM_INPUT_DIM = 256
private const val LM_COUNT = 478
private const val LM_VALUES_COUNT = LM_COUNT * 3 // 1434
private const val LM_PRESENCE_THRESHOLD = 0.45f

private const val EMB_INPUT_DIM = 112
const val FACE_EMBEDDING_DIM = 192

data class OnDeviceFaceResult(
    val faceDetected: Boolean,
    val landmarkCoords18: List<Double> = emptyList(),
    val geometricVector8: List<Double> = emptyList(),
    val volumetric3dVector12: List<Double> = emptyList(),
    val faceEmbedding: List<Double> = emptyList(),
    val faceMesh3d: FaceMesh3DData? = null,
)

internal data class FacePoint(
    val x: Float,
    val y: Float,
)

internal data class BlazeFaceAnchor(
    val cx: Float,
    val cy: Float,
)

private data class FaceDetectionBox(
    val score: Float,
    val cxPx: Float,
    val cyPx: Float,
    val widthPx: Float,
    val heightPx: Float,
    val rightEyePx: FacePoint,
    val leftEyePx: FacePoint,
)

/**
 * Unified pure-CPU LiteRT (`org.tensorflow.lite.Interpreter`) on-device face pipeline:
 * 1. BlazeFace Short-Range (`face_detector.tflite`, 128x128) -> face box + eye keypoints
 * 2. MediaPipe FaceMesh V2 (`face_landmarks_detector.tflite`, 256x256) -> 478 3D landmarks
 * 3. MobileFaceNet (`mobilefacenet.tflite`, 112x112 eye-aligned) -> 192-D identity embedding
 *
 * Uses a single pure-CPU TFLite/LiteRT 1.4.2 native binary (`libtensorflowlite_jni.so`) with zero
 * EGL/OpenGL/Vulkan/OpenCL linkage, disables XNNPACK/NNAPI on Android emulators to prevent virtual
 * CPU/GPU native faults, confines all JNI calls to one daemon thread, and persists a synchronous
 * crash sentinel keyed by `BuildConfig.VERSION_CODE` for clean fallback to Gemini cloud analysis.
 */
object OnDeviceFaceEngine {
    private val mlDispatcher = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "sosia-ondevice-ml").apply { isDaemon = true }
    }.asCoroutineDispatcher()

    private var detectorInterpreter: Interpreter? = null
    private var landmarkerInterpreter: Interpreter? = null
    private var embedderInterpreter: Interpreter? = null

    private var isPipelineUnavailable = false
    private var isEmbedderUnavailable = false

    private val alignedPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    // Reusable buffers confined strictly to `mlDispatcher`
    private val detBitmap: Bitmap by lazy {
        Bitmap.createBitmap(DET_INPUT_DIM, DET_INPUT_DIM, Bitmap.Config.ARGB_8888)
    }
    private val detPixels = IntArray(DET_INPUT_DIM * DET_INPUT_DIM)
    private val detInputBuffer: ByteBuffer by lazy {
        ByteBuffer.allocateDirect(DET_INPUT_DIM * DET_INPUT_DIM * 3 * 4).order(ByteOrder.nativeOrder())
    }
    private val detRegressorsOut = Array(1) { Array(DET_ANCHOR_COUNT) { FloatArray(16) } }
    private val detScoresOut = Array(1) { Array(DET_ANCHOR_COUNT) { FloatArray(1) } }

    private val lmBitmap: Bitmap by lazy {
        Bitmap.createBitmap(LM_INPUT_DIM, LM_INPUT_DIM, Bitmap.Config.ARGB_8888)
    }
    private val lmPixels = IntArray(LM_INPUT_DIM * LM_INPUT_DIM)
    private val lmInputBuffer: ByteBuffer by lazy {
        ByteBuffer.allocateDirect(LM_INPUT_DIM * LM_INPUT_DIM * 3 * 4).order(ByteOrder.nativeOrder())
    }
    private val lmCoordsRawBuffer: ByteBuffer by lazy {
        ByteBuffer.allocateDirect(LM_VALUES_COUNT * 4).order(ByteOrder.nativeOrder())
    }
    private val lmPresenceRawBuffer: ByteBuffer by lazy {
        ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder())
    }
    private val lmExtraRawBuffer: ByteBuffer by lazy {
        ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder())
    }

    private val embBitmap: Bitmap by lazy {
        Bitmap.createBitmap(EMB_INPUT_DIM, EMB_INPUT_DIM, Bitmap.Config.ARGB_8888)
    }
    private val embPixels = IntArray(EMB_INPUT_DIM * EMB_INPUT_DIM)
    private val embInputBuffer: ByteBuffer by lazy {
        ByteBuffer.allocateDirect(EMB_INPUT_DIM * EMB_INPUT_DIM * 3 * 4).order(ByteOrder.nativeOrder())
    }
    private val embOutput = Array(1) { FloatArray(FACE_EMBEDDING_DIM) }

    internal val blazeFaceAnchors: List<BlazeFaceAnchor> by lazy { generateBlazeFaceShortRangeAnchors() }

    /**
     * Runs on-device face detection, 478-point landmark localization, anthropometric geometry
     * calculation, and 192-D MobileFaceNet embedding inference.
     *
     * Returns `null` if the native runtime cannot initialize or is disabled on this device,
     * allowing seamless fallback to Gemini cloud analysis.
     */
    suspend fun analyzeBitmap(
        context: Context,
        bitmap: Bitmap,
    ): OnDeviceFaceResult? = withContext(mlDispatcher) {
        if (isPipelineUnavailable) return@withContext null
        if (bitmap.isRecycled || bitmap.width < 16 || bitmap.height < 16) return@withContext null

        val appContext = context.applicationContext
        if (isComponentDisabledBySentinel(appContext, "face_mesh")) {
            isPipelineUnavailable = true
            return@withContext null
        }

        var safeBitmap: Bitmap? = null
        var shouldRecycleSafe = false
        try {
            val resolvedBitmap = ensureSoftwareArgb8888(bitmap)
            safeBitmap = resolvedBitmap
            shouldRecycleSafe = resolvedBitmap !== bitmap

            val meshVerified = isComponentVerified(appContext, "face_mesh")
            if (!meshVerified) markProbeStarted(appContext, "face_mesh")

            val detector = getOrCreateDetector(appContext)
            val landmarker = getOrCreateLandmarker(appContext)
            if (detector == null || landmarker == null) {
                if (!meshVerified) clearProbePending(appContext, "face_mesh")
                isPipelineUnavailable = true
                return@withContext null
            }

            // Stage 1: BlazeFace Short-Range face detection
            val faceBox = detectPrimaryFace(detector, resolvedBitmap)
            if (faceBox == null) {
                if (!meshVerified) markProbeVerified(appContext, "face_mesh")
                return@withContext OnDeviceFaceResult(faceDetected = false)
            }

            // Stage 2: MediaPipe FaceMesh V2 478-point 3D landmarks
            val landmarks3d = detectFaceLandmarks478(landmarker, resolvedBitmap, faceBox)
            if (!meshVerified) markProbeVerified(appContext, "face_mesh")

            if (landmarks3d == null || landmarks3d.size < 468) {
                return@withContext OnDeviceFaceResult(faceDetected = false)
            }

            val landmarks2d = landmarks3d.map { FacePoint(it.uvX, it.uvY) }
            val coords18 = extractNineNodeCoords(landmarks2d)
            val geometric8 = extractGeometricVector8(landmarks2d, resolvedBitmap.width, resolvedBitmap.height)
            val volumetric3d12 = runCatching {
                Volumetric3DExtractor.extractRigidRatios12(landmarks3d)
            }.getOrDefault(emptyList())
            val faceMesh3d = runCatching {
                FaceMesh3DBuilder.buildFromFaceMesh478(landmarks3d)
            }.getOrNull()

            // Stage 3: MobileFaceNet 192-D identity embedding
            val embedding = computeEmbeddingSafely(appContext, resolvedBitmap, landmarks2d)

            OnDeviceFaceResult(
                faceDetected = true,
                landmarkCoords18 = coords18,
                geometricVector8 = geometric8,
                volumetric3dVector12 = volumetric3d12,
                faceEmbedding = embedding,
                faceMesh3d = faceMesh3d,
            )
        } catch (t: Throwable) {
            Log.w(ML_TAG, "On-device face analysis failed; falling back to cloud analysis", t)
            null
        } finally {
            val toRecycle = safeBitmap
            if (shouldRecycleSafe && toRecycle != null && !toRecycle.isRecycled) {
                toRecycle.recycle()
            }
        }
    }

    /**
     * Releases native LiteRT interpreters after a background batch task finishes.
     */
    suspend fun releaseIdleModels() = withContext(mlDispatcher) {
        runCatching { embedderInterpreter?.close() }
        embedderInterpreter = null
        runCatching { landmarkerInterpreter?.close() }
        landmarkerInterpreter = null
        runCatching { detectorInterpreter?.close() }
        detectorInterpreter = null
    }

    // --- Stage 1: BlazeFace Short-Range (128x128) ---

    private fun detectPrimaryFace(
        interpreter: Interpreter,
        source: Bitmap,
    ): FaceDetectionBox? {
        val srcW = source.width.toFloat().coerceAtLeast(1f)
        val srcH = source.height.toFloat().coerceAtLeast(1f)
        val scale = DET_INPUT_DIM.toFloat() / max(srcW, srcH)
        val padX = (DET_INPUT_DIM - srcW * scale) * 0.5f
        val padY = (DET_INPUT_DIM - srcH * scale) * 0.5f

        val canvas = Canvas(detBitmap)
        canvas.drawColor(Color.BLACK)
        val letterboxMatrix = Matrix().apply {
            postScale(scale, scale)
            postTranslate(padX, padY)
        }
        canvas.drawBitmap(source, letterboxMatrix, alignedPaint)

        detBitmap.getPixels(detPixels, 0, DET_INPUT_DIM, 0, 0, DET_INPUT_DIM, DET_INPUT_DIM)
        detInputBuffer.rewind()
        for (px in detPixels) {
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            detInputBuffer.putFloat((r - 127.5f) / 127.5f)
            detInputBuffer.putFloat((g - 127.5f) / 127.5f)
            detInputBuffer.putFloat((b - 127.5f) / 127.5f)
        }
        detInputBuffer.rewind()

        val outputs = mutableMapOf<Int, Any>()
        var regIdx = -1
        var clsIdx = -1
        for (i in 0 until interpreter.outputTensorCount) {
            val shape = interpreter.getOutputTensor(i).shape()
            val lastDim = shape.lastOrNull() ?: 0
            when (lastDim) {
                16 -> {
                    regIdx = i
                    outputs[i] = detRegressorsOut
                }
                1 -> {
                    clsIdx = i
                    outputs[i] = detScoresOut
                }
            }
        }
        if (regIdx == -1 || clsIdx == -1) return null

        interpreter.runForMultipleInputsOutputs(arrayOf(detInputBuffer), outputs)

        val scores = detScoresOut[0]
        val regs = detRegressorsOut[0]
        var bestIdx = -1
        var bestScore = DET_SCORE_THRESHOLD
        for (i in 0 until DET_ANCHOR_COUNT) {
            val score = sigmoid(scores[i][0])
            if (score > bestScore) {
                bestScore = score
                bestIdx = i
            }
        }
        if (bestIdx < 0) return null

        val anchor = blazeFaceAnchors[bestIdx]
        val r = regs[bestIdx]
        val cxNorm = (r[0] / DET_INPUT_DIM.toFloat()) + anchor.cx
        val cyNorm = (r[1] / DET_INPUT_DIM.toFloat()) + anchor.cy
        val wNorm = r[2] / DET_INPUT_DIM.toFloat()
        val hNorm = r[3] / DET_INPUT_DIM.toFloat()
        val kp0XNorm = (r[4] / DET_INPUT_DIM.toFloat()) + anchor.cx // Right eye (viewer's left)
        val kp0YNorm = (r[5] / DET_INPUT_DIM.toFloat()) + anchor.cy
        val kp1XNorm = (r[6] / DET_INPUT_DIM.toFloat()) + anchor.cx // Left eye (viewer's right)
        val kp1YNorm = (r[7] / DET_INPUT_DIM.toFloat()) + anchor.cy

        fun toSrcX(normX: Float): Float = (normX * DET_INPUT_DIM - padX) / scale
        fun toSrcY(normY: Float): Float = (normY * DET_INPUT_DIM - padY) / scale

        return FaceDetectionBox(
            score = bestScore,
            cxPx = toSrcX(cxNorm),
            cyPx = toSrcY(cyNorm),
            widthPx = (wNorm * DET_INPUT_DIM / scale).coerceAtLeast(16f),
            heightPx = (hNorm * DET_INPUT_DIM / scale).coerceAtLeast(16f),
            rightEyePx = FacePoint(toSrcX(kp0XNorm), toSrcY(kp0YNorm)),
            leftEyePx = FacePoint(toSrcX(kp1XNorm), toSrcY(kp1YNorm)),
        )
    }

    // --- Stage 2: MediaPipe FaceMesh V2 (256x256 -> 478 Landmarks) ---

    private fun detectFaceLandmarks478(
        interpreter: Interpreter,
        source: Bitmap,
        box: FaceDetectionBox,
    ): List<RawFaceLandmark3D>? {
        val roiSize = (max(box.widthPx, box.heightPx) * 1.5f).coerceAtLeast(24f)
        val dx = box.leftEyePx.x - box.rightEyePx.x
        val dy = box.leftEyePx.y - box.rightEyePx.y
        val angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()

        val srcToRoi = buildRoiMatrix(
            cx = box.cxPx,
            cy = box.cyPx,
            roiSize = roiSize,
            angleDeg = angleDeg,
            targetDim = LM_INPUT_DIM.toFloat(),
        )
        val roiToSrc = Matrix()
        if (!srcToRoi.invert(roiToSrc)) return null

        val canvas = Canvas(lmBitmap)
        canvas.drawColor(Color.BLACK)
        canvas.drawBitmap(source, srcToRoi, alignedPaint)

        lmBitmap.getPixels(lmPixels, 0, LM_INPUT_DIM, 0, 0, LM_INPUT_DIM, LM_INPUT_DIM)
        lmInputBuffer.rewind()
        for (px in lmPixels) {
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            lmInputBuffer.putFloat(r / 255.0f)
            lmInputBuffer.putFloat(g / 255.0f)
            lmInputBuffer.putFloat(b / 255.0f)
        }
        lmInputBuffer.rewind()

        lmCoordsRawBuffer.clear()
        lmPresenceRawBuffer.clear()
        lmExtraRawBuffer.clear()

        val outputs = mutableMapOf<Int, Any>()
        var coordsIdx = -1
        var presenceIdx = -1
        for (i in 0 until interpreter.outputTensorCount) {
            val tensor = interpreter.getOutputTensor(i)
            val elems = tensor.numElements()
            val name = tensor.name()
            when {
                elems == LM_VALUES_COUNT -> {
                    coordsIdx = i
                    outputs[i] = lmCoordsRawBuffer
                }
                elems == 1 && (name == "Identity_1" || presenceIdx == -1 && tensor.shape().size == 4) -> {
                    presenceIdx = i
                    outputs[i] = lmPresenceRawBuffer
                }
                elems == 1 -> {
                    outputs[i] = lmExtraRawBuffer
                }
                else -> {
                    outputs[i] = ByteBuffer.allocateDirect(elems * 4).order(ByteOrder.nativeOrder())
                }
            }
        }
        if (coordsIdx == -1) return null

        interpreter.runForMultipleInputsOutputs(arrayOf(lmInputBuffer), outputs)

        if (presenceIdx != -1) {
            lmPresenceRawBuffer.rewind()
            val presenceLogit = lmPresenceRawBuffer.float
            if (presenceLogit.isFinite() && sigmoid(presenceLogit) < LM_PRESENCE_THRESHOLD) {
                return null
            }
        }

        lmCoordsRawBuffer.rewind()
        val mapped = FloatArray(LM_COUNT * 2)
        val roiXArr = FloatArray(LM_COUNT)
        val roiYArr = FloatArray(LM_COUNT)
        val roiZArr = FloatArray(LM_COUNT)
        for (i in 0 until LM_COUNT) {
            val xRoi = lmCoordsRawBuffer.float
            val yRoi = lmCoordsRawBuffer.float
            val zRoi = lmCoordsRawBuffer.float
            roiXArr[i] = xRoi
            roiYArr[i] = yRoi
            roiZArr[i] = zRoi
            mapped[i * 2] = xRoi
            mapped[i * 2 + 1] = yRoi
        }
        roiToSrc.mapPoints(mapped)

        val w = source.width.toFloat().coerceAtLeast(1f)
        val h = source.height.toFloat().coerceAtLeast(1f)
        return List(LM_COUNT) { i ->
            val nx = (mapped[i * 2] / w).coerceIn(0f, 1f)
            val ny = (mapped[i * 2 + 1] / h).coerceIn(0f, 1f)
            RawFaceLandmark3D(
                uvX = nx,
                uvY = ny,
                roiX = roiXArr[i],
                roiY = roiYArr[i],
                roiZ = roiZArr[i],
            )
        }
    }

    // --- Stage 3: MobileFaceNet (112x112 -> 192-D Embedding) ---

    private fun computeEmbeddingSafely(
        appContext: Context,
        safeBitmap: Bitmap,
        landmarks: List<FacePoint>,
    ): List<Double> {
        if (isEmbedderUnavailable) return emptyList()
        if (isComponentDisabledBySentinel(appContext, "embedder")) {
            isEmbedderUnavailable = true
            return emptyList()
        }

        val embVerified = isComponentVerified(appContext, "embedder")
        if (!embVerified) markProbeStarted(appContext, "embedder")

        return try {
            val interpreter = getOrCreateEmbedder(appContext) ?: run {
                if (!embVerified) clearProbePending(appContext, "embedder")
                return emptyList()
            }
            renderEyeAlignedCrop(safeBitmap, landmarks, embBitmap)
            embBitmap.getPixels(embPixels, 0, EMB_INPUT_DIM, 0, 0, EMB_INPUT_DIM, EMB_INPUT_DIM)
            embInputBuffer.rewind()
            for (px in embPixels) {
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                embInputBuffer.putFloat((r - 128.0f) / 128.0f)
                embInputBuffer.putFloat((g - 128.0f) / 128.0f)
                embInputBuffer.putFloat((b - 128.0f) / 128.0f)
            }
            embInputBuffer.rewind()

            interpreter.run(embInputBuffer, embOutput)
            if (!embVerified) markProbeVerified(appContext, "embedder")
            l2NormalizeAndRound(embOutput[0])
        } catch (t: Throwable) {
            if (!embVerified) clearProbePending(appContext, "embedder")
            isEmbedderUnavailable = true
            Log.w(ML_TAG, "MobileFaceNet embedding inference failed; continuing with landmarks only", t)
            emptyList()
        }
    }

    // --- Interpreter Initialization & Emulator-Safe Options ---

    private fun getOrCreateDetector(appContext: Context): Interpreter? {
        detectorInterpreter?.let { return it }
        return createInterpreterFromAsset(appContext, DETECTOR_ASSET)?.also {
            detectorInterpreter = it
        }
    }

    private fun getOrCreateLandmarker(appContext: Context): Interpreter? {
        landmarkerInterpreter?.let { return it }
        return createInterpreterFromAsset(appContext, LANDMARKER_ASSET)?.also {
            landmarkerInterpreter = it
        }
    }

    private fun getOrCreateEmbedder(appContext: Context): Interpreter? {
        embedderInterpreter?.let { return it }
        return createInterpreterFromAsset(appContext, EMBEDDER_ASSET)?.also {
            embedderInterpreter = it
        }
    }

    private fun createInterpreterFromAsset(
        appContext: Context,
        assetName: String,
    ): Interpreter? {
        return try {
            val modelBuffer = loadAssetModelBuffer(appContext, assetName)
            val options = Interpreter.Options().apply {
                setNumThreads(2)
                setUseNNAPI(false)
                if (isEmulatorHost()) {
                    setUseXNNPACK(false)
                }
            }
            Interpreter(modelBuffer, options)
        } catch (t: Throwable) {
            Log.w(ML_TAG, "Unable to initialize LiteRT interpreter for $assetName", t)
            null
        }
    }

    private fun loadAssetModelBuffer(context: Context, assetName: String): ByteBuffer {
        return try {
            context.assets.openFd(assetName).use { afd ->
                FileInputStream(afd.fileDescriptor).use { fis ->
                    val mapped: MappedByteBuffer = fis.channel.map(
                        FileChannel.MapMode.READ_ONLY,
                        afd.startOffset,
                        afd.declaredLength,
                    )
                    mapped
                }
            }
        } catch (_: Throwable) {
            val bytes = context.assets.open(assetName).use { it.readBytes() }
            ByteBuffer.allocateDirect(bytes.size)
                .order(ByteOrder.nativeOrder())
                .apply {
                    put(bytes)
                    rewind()
                }
        }
    }

    private fun isEmulatorHost(): Boolean {
        val fingerprint = Build.FINGERPRINT.orEmpty().lowercase()
        val model = Build.MODEL.orEmpty().lowercase()
        val hardware = Build.HARDWARE.orEmpty().lowercase()
        val product = Build.PRODUCT.orEmpty().lowercase()
        val brand = Build.BRAND.orEmpty().lowercase()
        return fingerprint.startsWith("generic") ||
            fingerprint.contains("emulator") ||
            fingerprint.contains("vbox") ||
            model.contains("emulator") ||
            model.contains("sdk_gphone") ||
            model.contains("android sdk built for") ||
            hardware.contains("goldfish") ||
            hardware.contains("ranchu") ||
            hardware.contains("cutf") ||
            product.contains("sdk_gphone") ||
            product.contains("emulator") ||
            (brand.startsWith("generic") && Build.DEVICE.orEmpty().lowercase().startsWith("generic"))
    }

    // --- Native Crash Sentinel (Circuit Breaker) ---

    private fun safetyPrefs(context: Context) =
        context.getSharedPreferences(ML_SAFETY_PREFS, Context.MODE_PRIVATE)

    private fun isComponentVerified(context: Context, key: String): Boolean =
        safetyPrefs(context).getBoolean("${key}_ok_${BuildConfig.VERSION_CODE}", false)

    private fun isComponentDisabledBySentinel(context: Context, key: String): Boolean {
        val prefs = safetyPrefs(context)
        val ok = prefs.getBoolean("${key}_ok_${BuildConfig.VERSION_CODE}", false)
        val pending = prefs.getBoolean("${key}_pending_${BuildConfig.VERSION_CODE}", false)
        return pending && !ok
    }

    private fun markProbeStarted(context: Context, key: String) {
        safetyPrefs(context).edit()
            .putBoolean("${key}_pending_${BuildConfig.VERSION_CODE}", true)
            .commit()
    }

    private fun clearProbePending(context: Context, key: String) {
        safetyPrefs(context).edit()
            .putBoolean("${key}_pending_${BuildConfig.VERSION_CODE}", false)
            .commit()
    }

    private fun markProbeVerified(context: Context, key: String) {
        safetyPrefs(context).edit()
            .putBoolean("${key}_pending_${BuildConfig.VERSION_CODE}", false)
            .putBoolean("${key}_ok_${BuildConfig.VERSION_CODE}", true)
            .commit()
    }

    // --- Geometry, Anchors, Alignment & Anthropometric Feature Extraction ---

    internal fun generateBlazeFaceShortRangeAnchors(): List<BlazeFaceAnchor> {
        val anchors = ArrayList<BlazeFaceAnchor>(DET_ANCHOR_COUNT)
        // MediaPipe Short-Range BlazeFace: strides [8, 16, 16, 16] on 128x128
        // Stride 8 -> 16x16 grid with 2 anchors/cell (512)
        // Stride 16 (3 layers merged) -> 8x8 grid with 6 anchors/cell (384)
        val specs = listOf(16 to 2, 8 to 6)
        for ((gridSize, perCell) in specs) {
            for (y in 0 until gridSize) {
                val cy = (y + 0.5f) / gridSize.toFloat()
                for (x in 0 until gridSize) {
                    val cx = (x + 0.5f) / gridSize.toFloat()
                    repeat(perCell) {
                        anchors.add(BlazeFaceAnchor(cx, cy))
                    }
                }
            }
        }
        return anchors
    }

    internal fun buildRoiMatrix(
        cx: Float,
        cy: Float,
        roiSize: Float,
        angleDeg: Float,
        targetDim: Float,
    ): Matrix {
        val scale = targetDim / roiSize.coerceAtLeast(1f)
        return Matrix().apply {
            postTranslate(-cx, -cy)
            postRotate(-angleDeg)
            postScale(scale, scale)
            postTranslate(targetDim * 0.5f, targetDim * 0.5f)
        }
    }

    private fun sigmoid(x: Float): Float {
        val clamped = x.coerceIn(-40f, 40f)
        return (1.0 / (1.0 + exp(-clamped.toDouble()))).toFloat()
    }

    private fun ensureSoftwareArgb8888(source: Bitmap): Bitmap {
        val isHardware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            source.config == Bitmap.Config.HARDWARE
        if (!isHardware && source.config == Bitmap.Config.ARGB_8888) {
            return source
        }
        return source.copy(Bitmap.Config.ARGB_8888, false) ?: source
    }

    private fun renderEyeAlignedCrop(
        source: Bitmap,
        landmarks: List<FacePoint>,
        targetBitmap: Bitmap,
    ) {
        val w = source.width.toFloat().coerceAtLeast(1f)
        val h = source.height.toFloat().coerceAtLeast(1f)

        val leftEye = leftEyeCenter(landmarks)
        val rightEye = rightEyeCenter(landmarks)

        val lx = leftEye.x * w
        val ly = leftEye.y * h
        val rx = rightEye.x * w
        val ry = rightEye.y * h

        val eyeMidX = (lx + rx) * 0.5f
        val eyeMidY = (ly + ry) * 0.5f
        val dx = rx - lx
        val dy = ry - ly
        val eyeDist = hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(4f)
        val angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()

        // Canonical ArcFace/MobileFaceNet 112x112 alignment
        val desiredEyeDist = EMB_INPUT_DIM * 0.348f
        val scale = (desiredEyeDist / eyeDist).coerceIn(0.05f, 12f)

        val matrix = Matrix().apply {
            postTranslate(-eyeMidX, -eyeMidY)
            postRotate(-angleDeg)
            postScale(scale, scale)
            postTranslate(EMB_INPUT_DIM * 0.5f, EMB_INPUT_DIM * 0.415f)
        }

        val canvas = Canvas(targetBitmap)
        canvas.drawColor(Color.BLACK)
        canvas.drawBitmap(source, matrix, alignedPaint)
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

    private fun leftEyeCenter(landmarks: List<FacePoint>): FacePoint {
        if (landmarks.size > 468) return landmarks[468]
        val outer = landmarks[33]
        val inner = landmarks[133]
        return FacePoint((outer.x + inner.x) * 0.5f, (outer.y + inner.y) * 0.5f)
    }

    private fun rightEyeCenter(landmarks: List<FacePoint>): FacePoint {
        if (landmarks.size > 473) return landmarks[473]
        val inner = landmarks[362]
        val outer = landmarks[263]
        return FacePoint((inner.x + outer.x) * 0.5f, (inner.y + outer.y) * 0.5f)
    }

    /**
     * Maps FaceMesh V2's 478-point face mesh directly onto Sosia's 9 canonical display nodes:
     * Left Eye, Right Eye, Nose Tip, Mouth Left, Mouth Right, Chin, Left Cheek, Right Cheek, Forehead.
     */
    private fun extractNineNodeCoords(landmarks: List<FacePoint>): List<Double> {
        val leftEye = leftEyeCenter(landmarks)
        val rightEye = rightEyeCenter(landmarks)
        val nose = landmarks[1]
        val mouthLeft = landmarks[61]
        val mouthRight = landmarks[291]
        val chin = landmarks[152]
        val leftCheek = landmarks[234]
        val rightCheek = landmarks[454]
        val forehead = landmarks[10]

        val ordered = listOf(
            leftEye.x, leftEye.y,
            rightEye.x, rightEye.y,
            nose.x, nose.y,
            mouthLeft.x, mouthLeft.y,
            mouthRight.x, mouthRight.y,
            chin.x, chin.y,
            leftCheek.x, leftCheek.y,
            rightCheek.x, rightCheek.y,
            forehead.x, forehead.y,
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
        landmarks: List<FacePoint>,
        width: Int,
        height: Int,
    ): List<Double> {
        val w = width.toDouble().coerceAtLeast(1.0)
        val h = height.toDouble().coerceAtLeast(1.0)
        fun dist(aIdx: Int, bIdx: Int): Double {
            val a = landmarks[aIdx]
            val b = landmarks[bIdx]
            return hypot((a.x - b.x) * w, (a.y - b.y) * h)
        }

        val faceHeight = dist(10, 152).coerceAtLeast(1.0)
        val faceWidth = dist(234, 454).coerceAtLeast(1.0)

        val leftEye = leftEyeCenter(landmarks)
        val rightEye = rightEyeCenter(landmarks)
        val eyeSpacingPx = hypot((rightEye.x - leftEye.x) * w, (rightEye.y - leftEye.y) * h)

        val hwRatio = faceHeight / faceWidth
        val m0FaceProportions = normalizeRange(hwRatio, 1.12, 1.62)

        val m1EyeSpacing = normalizeRange(eyeSpacingPx / faceWidth, 0.36, 0.54)

        val leftTilt = (landmarks[133].y - landmarks[33].y) * h / eyeSpacingPx.coerceAtLeast(1.0)
        val rightTilt = (landmarks[362].y - landmarks[263].y) * h / eyeSpacingPx.coerceAtLeast(1.0)
        val m2EyeTilt = normalizeRange((leftTilt + rightTilt) * 0.5, -0.10, 0.14)

        val leftBrowLift = (leftEye.y - landmarks[105].y) * h / faceHeight
        val rightBrowLift = (rightEye.y - landmarks[334].y) * h / faceHeight
        val m3BrowArch = normalizeRange((leftBrowLift + rightBrowLift) * 0.5, 0.06, 0.17)

        val noseLen = dist(168, 1)
        val noseWidth = dist(129, 358).coerceAtLeast(1.0)
        val m4NoseBridge = normalizeRange(noseLen / noseWidth, 0.85, 1.75)

        val lipHeight = dist(0, 17)
        val mouthWidth = dist(61, 291).coerceAtLeast(1.0)
        val m5LipFullness = normalizeRange(lipHeight / mouthWidth, 0.16, 0.48)

        val jawWidth = dist(172, 397)
        val m6Jawline = normalizeRange(jawWidth / faceWidth, 0.68, 0.94)

        val cheekMidY = (landmarks[234].y + landmarks[454].y) * 0.5 * h
        val foreheadY = landmarks[10].y * h
        val chinY = landmarks[152].y * h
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
}
