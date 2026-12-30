package com.example.ml

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

data class Studio3DShareConfig(
    val mesh: FaceMesh3DData,
    val textureBitmap: Bitmap?,
    val material: Face3DMaterial,
    val symmetryMode: Face3DSymmetryMode,
    val symmetryPercent: Int,
    val archetypeTitle: String?,
    val brandHeaderText: String,
    val modeBadgeText: String,
    val symmetryBadgeText: String,
    val footerTagline: String,
    val accentColorArgb: Int,
    val showWireframe: Boolean = false,
)

/**
 * Pure on-device viral media exporter for Sosia's 3D Face Studio:
 * - **Studio 3D Poster Card (`.PNG`, 1080x1350)**: crisp shareable portrait card for WhatsApp,
 *   Instagram, and profile avatars.
 * - **3D Spin Video (`.MP4`, 720x1280 @ 30fps, 4.0s)**: vertical Reels/TikTok/Stories turntable
 *   video with smooth 3D orbit, studio lighting, and a mid-spin holographic wireframe reveal,
 *   encoded locally using Android's built-in `MediaCodec` + `MediaMuxer` (zero cloud cost).
 */
object FaceMesh3DMediaExporter {

    private const val POSTER_WIDTH = 1080
    private const val POSTER_HEIGHT = 1350

    private const val VIDEO_WIDTH = 720
    private const val VIDEO_HEIGHT = 1280
    private const val VIDEO_FPS = 30
    private const val VIDEO_FRAME_COUNT = 120 // 4.0 seconds @ 30fps
    private const val VIDEO_BITRATE = 3_200_000
    private const val FRAME_DURATION_US = 1_000_000L / VIDEO_FPS

    fun renderStudioPosterBitmap(
        config: Studio3DShareConfig,
        yawDeg: Float = 18f,
        pitchDeg: Float = -4f,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(POSTER_WIDTH, POSTER_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val scratch = FaceMesh3DRenderScratch(config.mesh)
        val texturePaint = prepareTexture(config, scratch)
        drawStudioFrame(
            canvas = canvas,
            width = POSTER_WIDTH.toFloat(),
            height = POSTER_HEIGHT.toFloat(),
            config = config,
            scratch = scratch,
            texturePaint = texturePaint,
            yawDeg = yawDeg,
            pitchDeg = pitchDeg,
            wireframeAlphaOverride = null,
            density = 3f,
        )
        return bitmap
    }

    fun createPosterShareIntent(
        context: Context,
        config: Studio3DShareConfig,
        yawDeg: Float,
        pitchDeg: Float,
        chooserTitle: String,
    ): Result<Intent> = runCatching {
        val poster = renderStudioPosterBitmap(config, yawDeg, pitchDeg)
        try {
            val file = prepareExportFile(context, prefix = "sosia_3d_card", extension = "png")
            FileOutputStream(file).use { out ->
                check(poster.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    "Unable to encode 3D studio card PNG."
                }
                out.flush()
            }
            buildShareChooserIntent(
                context = context,
                file = file,
                mimeType = "image/png",
                chooserTitle = chooserTitle,
            )
        } finally {
            if (!poster.isRecycled) poster.recycle()
        }
    }

    fun createSpinVideoShareIntent(
        context: Context,
        config: Studio3DShareConfig,
        chooserTitle: String,
        onProgress: ((Float) -> Unit)? = null,
    ): Result<Intent> = runCatching {
        val outFile = prepareExportFile(context, prefix = "sosia_3d_spin", extension = "mp4")
        encodeSpinVideoMp4(outFile, config, onProgress)
        check(outFile.isFile && outFile.length() > 4_096L) {
            "Encoded 3D spin video was empty."
        }
        buildShareChooserIntent(
            context = context,
            file = outFile,
            mimeType = "video/mp4",
            chooserTitle = chooserTitle,
        )
    }

    private fun encodeSpinVideoMp4(
        outFile: File,
        config: Studio3DShareConfig,
        onProgress: ((Float) -> Unit)?,
    ) {
        val scratch = FaceMesh3DRenderScratch(config.mesh)
        val texturePaint = prepareTexture(config, scratch)

        val format = MediaFormat.createVideoFormat(
            MediaFormat.MIMETYPE_VIDEO_AVC,
            VIDEO_WIDTH,
            VIDEO_HEIGHT,
        ).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, VIDEO_BITRATE)
            setInteger(MediaFormat.KEY_FRAME_RATE, VIDEO_FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        var muxer: MediaMuxer? = null
        var inputSurface: android.view.Surface? = null
        var muxerStarted = false
        var videoTrackIndex = -1
        var encodedFrameIndex = 0L
        val bufferInfo = MediaCodec.BufferInfo()

        fun drainEncoder(endOfStream: Boolean) {
            if (endOfStream) {
                encoder.signalEndOfInputStream()
            }
            val timeoutUs = if (endOfStream) 25_000L else 6_000L
            var eosRetries = 0
            while (true) {
                val outIndex = encoder.dequeueOutputBuffer(bufferInfo, timeoutUs)
                when {
                    outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (!endOfStream) break
                        eosRetries++
                        if (eosRetries > 40) break
                    }

                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            val activeMuxer = muxer ?: MediaMuxer(
                                outFile.absolutePath,
                                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4,
                            ).also { muxer = it }
                            videoTrackIndex = activeMuxer.addTrack(encoder.outputFormat)
                            activeMuxer.start()
                            muxerStarted = true
                        }
                    }

                    outIndex >= 0 -> {
                        val encodedData = encoder.getOutputBuffer(outIndex)
                        if (encodedData != null) {
                            val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                            if (!isConfig && bufferInfo.size > 0 && muxerStarted && videoTrackIndex >= 0) {
                                encodedData.position(bufferInfo.offset)
                                encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                // Enforce deterministic 30fps presentation timing independent of CPU draw speed
                                bufferInfo.presentationTimeUs = encodedFrameIndex * FRAME_DURATION_US
                                encodedFrameIndex++
                                muxer?.writeSampleData(videoTrackIndex, encodedData, bufferInfo)
                            }
                        }
                        encoder.releaseOutputBuffer(outIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            break
                        }
                    }
                }
            }
        }

        try {
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = encoder.createInputSurface()
            encoder.start()

            for (frame in 0 until VIDEO_FRAME_COUNT) {
                val t = frame.toFloat() / VIDEO_FRAME_COUNT.toFloat()
                val angle = (t * 2.0 * PI).toFloat()
                // Smooth cinematic studio turntable orbit (-34 deg -> +34 deg -> 0 deg)
                val yaw = -34f * sin(angle)
                val pitch = -3.5f + 5.5f * sin(angle + 0.55f)

                // Mid-spin holographic wireframe pulse sweep (35%..65% of clip)
                val wirePulse = if (t in 0.35f..0.65f) {
                    val localT = (t - 0.35f) / 0.30f
                    val bell = sin(localT * PI).toFloat().coerceIn(0f, 1f)
                    when {
                        config.material == Face3DMaterial.HOLOGRAM -> 0.34f + bell * 0.32f
                        config.showWireframe -> 0.28f + bell * 0.24f
                        else -> bell * 0.38f
                    }
                } else {
                    null
                }

                val surface = inputSurface
                val canvas = surface.lockCanvas(null)
                try {
                    drawStudioFrame(
                        canvas = canvas,
                        width = VIDEO_WIDTH.toFloat(),
                        height = VIDEO_HEIGHT.toFloat(),
                        config = config,
                        scratch = scratch,
                        texturePaint = texturePaint,
                        yawDeg = yaw,
                        pitchDeg = pitch,
                        wireframeAlphaOverride = wirePulse,
                        density = 2f,
                    )
                } finally {
                    surface.unlockCanvasAndPost(canvas)
                }

                drainEncoder(endOfStream = false)
                if (frame % 4 == 0 || frame == VIDEO_FRAME_COUNT - 1) {
                    onProgress?.invoke((frame + 1).toFloat() / VIDEO_FRAME_COUNT.toFloat())
                }
            }

            drainEncoder(endOfStream = true)
        } finally {
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            runCatching { inputSurface?.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
        }
    }

    private fun prepareTexture(
        config: Studio3DShareConfig,
        scratch: FaceMesh3DRenderScratch,
    ): Paint? {
        val bmp = config.textureBitmap?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }
        if (bmp != null) {
            scratch.updateTextureUVs(config.mesh, bmp.width, bmp.height)
            if (config.material.usesPortraitTexture) {
                return FaceMesh3DRenderer.createTexturePaint(bmp)
            }
        }
        return null
    }

    private fun drawStudioFrame(
        canvas: Canvas,
        width: Float,
        height: Float,
        config: Studio3DShareConfig,
        scratch: FaceMesh3DRenderScratch,
        texturePaint: Paint?,
        yawDeg: Float,
        pitchDeg: Float,
        wireframeAlphaOverride: Float?,
        density: Float,
    ) {
        val accent = when (config.material) {
            Face3DMaterial.MARBLE -> 0xFFDDE7F7.toInt()
            Face3DMaterial.GOLD -> 0xFFE2B144.toInt()
            Face3DMaterial.HOLOGRAM -> 0xFF2CE0C8.toInt()
            Face3DMaterial.CLAY -> 0xFFE08B67.toInt()
            Face3DMaterial.PHOTO -> config.accentColorArgb
        }

        // 1. Deep dark luxury studio backdrop
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                0f,
                height,
                intArrayOf(0xFF131926.toInt(), 0xFF0A0E17.toInt(), 0xFF06080E.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, width, height, bgPaint)

        // Subtle framing border inside card
        val inset = width * 0.042f
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.4f * density
            color = Color.argb(46, Color.red(accent), Color.green(accent), Color.blue(accent))
        }
        val frameRect = RectF(inset, inset, width - inset, height - inset)
        canvas.drawRoundRect(frameRect, 24f * density, 24f * density, framePaint)

        // 2. Top editorial header pill
        val topY = height * 0.092f
        drawPillText(
            canvas = canvas,
            centerX = width * 0.5f,
            centerY = topY,
            text = config.brandHeaderText.uppercase(Locale.getDefault()),
            textSizePx = width * 0.030f,
            textColor = accent,
            bgColor = Color.argb(42, Color.red(accent), Color.green(accent), Color.blue(accent)),
            borderColor = Color.argb(110, Color.red(accent), Color.green(accent), Color.blue(accent)),
            bold = true,
            density = density,
        )

        // Secondary mode pill (Material / Symmetry mode)
        drawPillText(
            canvas = canvas,
            centerX = width * 0.5f,
            centerY = topY + height * 0.052f,
            text = config.modeBadgeText,
            textSizePx = width * 0.029f,
            textColor = 0xFFEAF0FA.toInt(),
            bgColor = Color.argb(120, 18, 24, 38),
            borderColor = Color.argb(64, 255, 255, 255),
            bold = false,
            density = density,
        )

        // 3. Center 3D Face Mask (shared renderer -> pixel-identical to live viewport)
        val meshViewportSize = width * 0.88f
        val meshCenterY = height * 0.485f
        val pedestalY = height * 0.745f
        FaceMesh3DRenderer.drawFaceMesh(
            canvas = canvas,
            centerX = width * 0.5f,
            centerY = meshCenterY,
            viewportSize = meshViewportSize,
            mesh = config.mesh,
            scratch = scratch,
            texturePaint = texturePaint,
            material = config.material,
            yawDeg = yawDeg,
            pitchDeg = pitchDeg,
            showWireframe = config.showWireframe,
            accentColorArgb = accent,
            pedestalCenterY = pedestalY,
            wireframeAlphaOverride = wireframeAlphaOverride,
            density = density,
        )

        // 4. Bottom editorial identity block (Archetype + Symmetry score + Sosia branding)
        val titleText = config.archetypeTitle?.trim()?.takeIf { it.isNotEmpty() }
        var cursorY = height * 0.822f
        if (titleText != null) {
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFF4F7FC.toInt()
                textSize = width * 0.056f
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(titleText.take(32), width * 0.5f, cursorY, titlePaint)
            cursorY += height * 0.048f
        }

        drawPillText(
            canvas = canvas,
            centerX = width * 0.5f,
            centerY = cursorY,
            text = config.symmetryBadgeText,
            textSizePx = width * 0.032f,
            textColor = 0xFFF5F8FF.toInt(),
            bgColor = Color.argb(56, Color.red(accent), Color.green(accent), Color.blue(accent)),
            borderColor = Color.argb(140, Color.red(accent), Color.green(accent), Color.blue(accent)),
            bold = true,
            density = density,
        )

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF94A3B8.toInt()
            textSize = width * 0.026f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.08f
        }
        canvas.drawText(
            config.footerTagline.uppercase(Locale.getDefault()),
            width * 0.5f,
            height * 0.935f,
            footerPaint,
        )
    }

    private fun drawPillText(
        canvas: Canvas,
        centerX: Float,
        centerY: Float,
        text: String,
        textSizePx: Float,
        textColor: Int,
        bgColor: Int,
        borderColor: Int,
        bold: Boolean,
        density: Float,
    ) {
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = textSizePx
            typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        val textWidth = textPaint.measureText(text)
        val padH = textSizePx * 0.95f
        val padV = textSizePx * 0.52f
        val halfW = textWidth * 0.5f + padH
        val halfH = textSizePx * 0.5f + padV
        val rect = RectF(centerX - halfW, centerY - halfH, centerX + halfW, centerY + halfH)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = bgColor
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.1f * density
            color = borderColor
        }
        canvas.drawRoundRect(rect, halfH, halfH, bgPaint)
        canvas.drawRoundRect(rect, halfH, halfH, borderPaint)

        val fm = textPaint.fontMetrics
        val baseline = centerY - (fm.ascent + fm.descent) * 0.5f
        canvas.drawText(text, centerX, baseline, textPaint)
    }

    private fun prepareExportFile(
        context: Context,
        prefix: String,
        extension: String,
    ): File {
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "${prefix}_$stamp.$extension"
        exportsDir.listFiles()?.forEach { existing ->
            if (existing.name != fileName) existing.delete()
        }
        return File(exportsDir, fileName)
    }

    private fun buildShareChooserIntent(
        context: Context,
        file: File,
        mimeType: String,
        chooserTitle: String,
    ): Intent {
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            clipData = ClipData.newRawUri(file.name, contentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(shareIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
