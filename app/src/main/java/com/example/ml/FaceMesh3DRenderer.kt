package com.example.ml

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

const val FACE_3D_MAX_YAW_DEG = 46f
const val FACE_3D_MAX_PITCH_DEG = 26f

enum class Face3DMaterial(
    val id: String,
    val swatchArgb: Int,
    val usesPortraitTexture: Boolean,
) {
    PHOTO(id = "photo", swatchArgb = 0xFFE3B396.toInt(), usesPortraitTexture = true),
    MARBLE(id = "marble", swatchArgb = 0xFFECEAE4.toInt(), usesPortraitTexture = false),
    GOLD(id = "gold", swatchArgb = 0xFFE2B144.toInt(), usesPortraitTexture = false),
    HOLOGRAM(id = "hologram", swatchArgb = 0xFF2CE0C8.toInt(), usesPortraitTexture = false),
    CLAY(id = "clay", swatchArgb = 0xFFC97B5D.toInt(), usesPortraitTexture = false),
}

/**
 * Reusable zero-allocation scratch buffers and studio lighting vectors for 60fps interactive
 * rendering and offscreen 3D spin video / poster card rendering.
 */
class FaceMesh3DRenderScratch(mesh: FaceMesh3DData) {
    val vertexCount: Int = mesh.vertexCount
    val triCount: Int = mesh.triangleCount

    val screenXY = FloatArray(vertexCount * 2)
    val texUVPx = FloatArray(vertexCount * 2)
    val rotZ = FloatArray(vertexCount)
    val diffuseColors = IntArray(vertexCount)
    val specularColors = IntArray(vertexCount)
    val triDepth = FloatArray(triCount)
    val visibleTriIdx = IntArray(triCount)
    val sortedIndices = ShortArray(triCount * 3)
    val wireLines = FloatArray(triCount * 12)

    val solidPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        isDither = true
    }
    val specularPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        isDither = true
    }
    val wirePaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        style = AndroidPaint.Style.STROKE
        strokeWidth = 1.4f
    }
    val pedestalFillPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        style = AndroidPaint.Style.FILL
    }
    val pedestalRingPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        style = AndroidPaint.Style.STROKE
    }
    val glowPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        style = AndroidPaint.Style.FILL
    }
    val ovalRect = RectF()

    // Key light (warm soft top-right studio softbox)
    val keyX: Float
    val keyY: Float
    val keyZ: Float

    // Fill light (cool studio bounce from left)
    val fillX: Float
    val fillY: Float
    val fillZ: Float

    // Halfway vector between key light and viewer (0, 0, 1) for Blinn-Phong specular
    val halfX: Float
    val halfY: Float
    val halfZ: Float

    init {
        val kLen = sqrt(0.36f * 0.36f + (-0.34f) * (-0.34f) + 0.87f * 0.87f)
        keyX = 0.36f / kLen
        keyY = -0.34f / kLen
        keyZ = 0.87f / kLen

        val fLen = sqrt((-0.65f) * (-0.65f) + 0.18f * 0.18f + 0.74f * 0.74f)
        fillX = -0.65f / fLen
        fillY = 0.18f / fLen
        fillZ = 0.74f / fLen

        val hx = keyX
        val hy = keyY
        val hz = keyZ + 1f
        val hLen = sqrt(hx * hx + hy * hy + hz * hz)
        halfX = hx / hLen
        halfY = hy / hLen
        halfZ = hz / hLen
    }

    fun updateTextureUVs(mesh: FaceMesh3DData, bitmapWidth: Int, bitmapHeight: Int) {
        val bw = bitmapWidth.toFloat().coerceAtLeast(1f)
        val bh = bitmapHeight.toFloat().coerceAtLeast(1f)
        for (i in 0 until mesh.vertexCount) {
            texUVPx[i * 2] = (mesh.uvX[i] * bw).coerceIn(0f, bw)
            texUVPx[i * 2 + 1] = (mesh.uvY[i] * bh).coerceIn(0f, bh)
        }
    }

    /** Back-to-front painter's sort (ascending Z, since +Z points toward viewer). */
    fun sortVisibleTriangles(count: Int) {
        if (count <= 1) return
        quicksort(0, count - 1)
    }

    private fun quicksort(low: Int, high: Int) {
        var i = low
        var j = high
        val pivot = triDepth[visibleTriIdx[(low + high) ushr 1]]
        while (i <= j) {
            while (triDepth[visibleTriIdx[i]] < pivot) i++
            while (triDepth[visibleTriIdx[j]] > pivot) j--
            if (i <= j) {
                val tmp = visibleTriIdx[i]
                visibleTriIdx[i] = visibleTriIdx[j]
                visibleTriIdx[j] = tmp
                i++
                j--
            }
        }
        if (low < j) quicksort(low, j)
        if (i < high) quicksort(i, high)
    }
}

/**
 * Shared 3D facial mesh software renderer powering both the live 60fps Jetpack Compose viewport
 * and the offscreen viral 3D Spin Video (`.MP4`) / Studio Poster Card (`.PNG`) exporter.
 */
object FaceMesh3DRenderer {

    fun createTexturePaint(bitmap: Bitmap): AndroidPaint {
        return AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG).apply {
            isDither = true
            shader = BitmapShader(
                bitmap,
                Shader.TileMode.CLAMP,
                Shader.TileMode.CLAMP,
            )
        }
    }

    fun drawFaceMesh(
        canvas: AndroidCanvas,
        centerX: Float,
        centerY: Float,
        viewportSize: Float,
        mesh: FaceMesh3DData,
        scratch: FaceMesh3DRenderScratch,
        texturePaint: AndroidPaint?,
        material: Face3DMaterial,
        yawDeg: Float,
        pitchDeg: Float,
        showWireframe: Boolean,
        accentColorArgb: Int,
        pedestalCenterY: Float? = null,
        wireframeAlphaOverride: Float? = null,
        density: Float = 2f,
    ) {
        if (mesh.vertexCount < 3 || mesh.triangleCount < 1 || viewportSize <= 1f) return
        val radius = viewportSize * 0.42f

        // Ambient studio rim spotlight tailored to the selected 3D material
        val glowColor = when (material) {
            Face3DMaterial.PHOTO -> accentColorArgb
            Face3DMaterial.MARBLE -> 0xFFDDE7F7.toInt()
            Face3DMaterial.GOLD -> 0xFFF2C14E.toInt()
            Face3DMaterial.HOLOGRAM -> 0xFF2CE0C8.toInt()
            Face3DMaterial.CLAY -> 0xFFE29372.toInt()
        }
        val glowAlpha = if (material == Face3DMaterial.HOLOGRAM) 78 else 46
        val glowCenterArgb = AndroidColor.argb(
            glowAlpha,
            AndroidColor.red(glowColor),
            AndroidColor.green(glowColor),
            AndroidColor.blue(glowColor),
        )
        val glowRadius = (radius * 1.42f).coerceAtLeast(1f)
        scratch.glowPaint.shader = RadialGradient(
            centerX,
            centerY,
            glowRadius,
            intArrayOf(glowCenterArgb, AndroidColor.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(centerX, centerY, glowRadius, scratch.glowPaint)

        // Optional spatial pedestal shadow & ring beneath the chin
        if (pedestalCenterY != null) {
            val shadowShiftX = (yawDeg / FACE_3D_MAX_YAW_DEG) * radius * 0.12f
            scratch.pedestalFillPaint.color = AndroidColor.argb(112, 0, 0, 0)
            scratch.ovalRect.set(
                centerX - radius * 0.62f + shadowShiftX,
                pedestalCenterY - radius * 0.11f,
                centerX + radius * 0.62f + shadowShiftX,
                pedestalCenterY + radius * 0.11f,
            )
            canvas.drawOval(scratch.ovalRect, scratch.pedestalFillPaint)

            scratch.pedestalRingPaint.strokeWidth = (1.2f * density).coerceAtLeast(1.2f)
            scratch.pedestalRingPaint.color = AndroidColor.argb(
                if (material == Face3DMaterial.HOLOGRAM) 96 else 52,
                AndroidColor.red(glowColor),
                AndroidColor.green(glowColor),
                AndroidColor.blue(glowColor),
            )
            scratch.ovalRect.set(
                centerX - radius * 0.74f,
                pedestalCenterY - radius * 0.15f,
                centerX + radius * 0.74f,
                pedestalCenterY + radius * 0.15f,
            )
            canvas.drawOval(scratch.ovalRect, scratch.pedestalRingPaint)
        }

        // Compute 3D rotation (Yaw around Y, Pitch around X)
        val yawRad = (yawDeg * PI / 180.0).toFloat()
        val pitchRad = (pitchDeg * PI / 180.0).toFloat()
        val cosY = cos(yawRad)
        val sinY = sin(yawRad)
        val cosP = cos(pitchRad)
        val sinP = sin(pitchRad)
        val cameraDist = 3.25f

        val vCount = mesh.vertexCount
        for (i in 0 until vCount) {
            val px = mesh.posX[i]
            val py = mesh.posY[i]
            val pz = mesh.posZ[i]

            val x1 = px * cosY + pz * sinY
            val z1 = -px * sinY + pz * cosY
            val y2 = py * cosP - z1 * sinP
            val z2 = py * sinP + z1 * cosP

            scratch.rotZ[i] = z2
            val persp = cameraDist / (cameraDist - z2).coerceAtLeast(1.1f)
            scratch.screenXY[i * 2] = centerX + x1 * radius * persp
            scratch.screenXY[i * 2 + 1] = centerY + y2 * radius * persp

            // Rotate smooth vertex normal for 3-point studio shading
            val nx0 = mesh.normalX[i]
            val ny0 = mesh.normalY[i]
            val nz0 = mesh.normalZ[i]
            val rnx = nx0 * cosY + nz0 * sinY
            val rnz1 = -nx0 * sinY + nz0 * cosY
            val rny = ny0 * cosP - rnz1 * sinP
            val rnz = ny0 * sinP + rnz1 * cosP

            val nDotKey = (rnx * scratch.keyX + rny * scratch.keyY + rnz * scratch.keyZ).coerceIn(0f, 1f)
            val nDotFill = (rnx * scratch.fillX + rny * scratch.fillY + rnz * scratch.fillZ).coerceIn(0f, 1f)
            val nDotHalf = (rnx * scratch.halfX + rny * scratch.halfY + rnz * scratch.halfZ).coerceIn(0f, 1f)
            val rim = (1f - rnz.coerceIn(0f, 1f)).pow(2.2f)

            when (material) {
                Face3DMaterial.PHOTO -> {
                    val rMod = (0.58f + 0.35f * nDotKey + 0.09f * nDotFill + 0.04f * rim).coerceIn(0.55f, 1.0f)
                    val gMod = (0.56f + 0.35f * nDotKey + 0.10f * nDotFill + 0.05f * rim).coerceIn(0.53f, 1.0f)
                    val bMod = (0.57f + 0.33f * nDotKey + 0.12f * nDotFill + 0.06f * rim).coerceIn(0.54f, 1.0f)
                    scratch.diffuseColors[i] = AndroidColor.argb(
                        255,
                        (rMod * 255f).roundToInt(),
                        (gMod * 255f).roundToInt(),
                        (bMod * 255f).roundToInt(),
                    )
                    val spec = nDotHalf.pow(18f)
                    val specAlpha = (spec * 42f + rim * 16f).roundToInt().coerceIn(0, 58)
                    scratch.specularColors[i] = AndroidColor.argb(specAlpha, 255, 248, 242)
                }

                Face3DMaterial.MARBLE -> {
                    // Classical Carrara marble: cool slate shadows -> luminous warm ivory sculpture
                    val shade = (0.34f + 0.56f * nDotKey + 0.16f * nDotFill + 0.14f * rim).coerceIn(0.28f, 1.0f)
                    val r = (shade * 246f + 8f * nDotKey).roundToInt().coerceIn(72, 252)
                    val g = (shade * 243f + 4f * nDotFill).roundToInt().coerceIn(76, 250)
                    val b = (shade * 240f + 16f * (1f - nDotKey)).roundToInt().coerceIn(88, 252)
                    scratch.diffuseColors[i] = AndroidColor.argb(255, r, g, b)

                    val spec = nDotHalf.pow(28f)
                    val specAlpha = (spec * 115f + rim * 36f).roundToInt().coerceIn(0, 145)
                    scratch.specularColors[i] = AndroidColor.argb(specAlpha, 255, 254, 250)
                }

                Face3DMaterial.GOLD -> {
                    // 24K brushed gold: rich bronze cavity -> satin gold -> champagne metallic gleam
                    val metal = (0.16f + 0.72f * nDotKey.pow(0.85f) + 0.20f * nDotFill + 0.22f * rim)
                        .coerceIn(0.14f, 1.0f)
                    val r = (48f + metal * 204f).roundToInt().coerceIn(45, 255)
                    val g = (30f + metal * 162f + nDotKey * 18f).roundToInt().coerceIn(28, 224)
                    val b = (8f + metal * 64f + rim * 42f).roundToInt().coerceIn(8, 138)
                    scratch.diffuseColors[i] = AndroidColor.argb(255, r, g, b)

                    val spec = nDotHalf.pow(22f)
                    val specAlpha = (spec * 175f + rim * 55f).roundToInt().coerceIn(0, 210)
                    scratch.specularColors[i] = AndroidColor.argb(specAlpha, 255, 245, 204)
                }

                Face3DMaterial.HOLOGRAM -> {
                    // Futuristic translucent cyan-indigo hologram with electric magenta/cyan Fresnel rim
                    val scanBand = (sin((py * 18f) + yawRad * 2.5f) * 0.5f + 0.5f) * 0.14f
                    val core = (0.18f + 0.42f * nDotKey + 0.28f * nDotFill + scanBand).coerceIn(0.12f, 0.92f)
                    val r = (14f + core * 36f + rim * 165f).roundToInt().coerceIn(10, 235)
                    val g = (34f + core * 145f + rim * 130f).roundToInt().coerceIn(28, 255)
                    val b = (78f + core * 165f + rim * 95f).roundToInt().coerceIn(68, 255)
                    val alpha = (182f + rim * 66f).roundToInt().coerceIn(175, 248)
                    scratch.diffuseColors[i] = AndroidColor.argb(alpha, r, g, b)

                    val spec = nDotHalf.pow(16f)
                    val specAlpha = (spec * 120f + rim * 115f).roundToInt().coerceIn(0, 215)
                    scratch.specularColors[i] = AndroidColor.argb(specAlpha, 120, 252, 240)
                }

                Face3DMaterial.CLAY -> {
                    // Sculptor's studio terracotta clay matcap: crisp anatomical volume readability
                    val shade = (0.28f + 0.62f * nDotKey + 0.14f * nDotFill + 0.10f * rim).coerceIn(0.24f, 1.0f)
                    val r = (62f + shade * 164f).roundToInt().coerceIn(60, 236)
                    val g = (38f + shade * 112f).roundToInt().coerceIn(36, 168)
                    val b = (30f + shade * 86f).roundToInt().coerceIn(28, 136)
                    scratch.diffuseColors[i] = AndroidColor.argb(255, r, g, b)

                    val spec = nDotHalf.pow(10f)
                    val specAlpha = (spec * 46f + rim * 24f).roundToInt().coerceIn(0, 68)
                    scratch.specularColors[i] = AndroidColor.argb(specAlpha, 255, 224, 206)
                }
            }
        }

        // Backface culling + Painter's depth sorting
        val tris = mesh.triangles
        val triCount = mesh.triangleCount
        var visibleCount = 0
        for (t in 0 until triCount) {
            val base = t * 3
            val a = tris[base].toInt()
            val b = tris[base + 1].toInt()
            val c = tris[base + 2].toInt()

            val ax = scratch.screenXY[a * 2]
            val ay = scratch.screenXY[a * 2 + 1]
            val bx = scratch.screenXY[b * 2]
            val by = scratch.screenXY[b * 2 + 1]
            val cx2 = scratch.screenXY[c * 2]
            val cy2 = scratch.screenXY[c * 2 + 1]

            val cross2d = (bx - ax) * (cy2 - ay) - (by - ay) * (cx2 - ax)
            if (cross2d < -0.5f) continue

            scratch.triDepth[t] = (scratch.rotZ[a] + scratch.rotZ[b] + scratch.rotZ[c]) * 0.3333f
            scratch.visibleTriIdx[visibleCount++] = t
        }

        if (visibleCount <= 0) return
        scratch.sortVisibleTriangles(visibleCount)

        var outIdx = 0
        for (k in 0 until visibleCount) {
            val base = scratch.visibleTriIdx[k] * 3
            scratch.sortedIndices[outIdx++] = tris[base]
            scratch.sortedIndices[outIdx++] = tris[base + 1]
            scratch.sortedIndices[outIdx++] = tris[base + 2]
        }

        runCatching {
            // Pass 1: Textured photo OR sculpted 3D studio material surface
            if (material.usesPortraitTexture && texturePaint != null) {
                canvas.drawVertices(
                    AndroidCanvas.VertexMode.TRIANGLES,
                    vCount * 2,
                    scratch.screenXY,
                    0,
                    scratch.texUVPx,
                    0,
                    scratch.diffuseColors,
                    0,
                    scratch.sortedIndices,
                    0,
                    outIdx,
                    texturePaint,
                )
            } else {
                canvas.drawVertices(
                    AndroidCanvas.VertexMode.TRIANGLES,
                    vCount * 2,
                    scratch.screenXY,
                    0,
                    null,
                    0,
                    scratch.diffuseColors,
                    0,
                    scratch.sortedIndices,
                    0,
                    outIdx,
                    scratch.solidPaint,
                )
            }

            // Pass 2: Blinn-Phong studio specular & Fresnel rim highlights
            canvas.drawVertices(
                AndroidCanvas.VertexMode.TRIANGLES,
                vCount * 2,
                scratch.screenXY,
                0,
                null,
                0,
                scratch.specularColors,
                0,
                scratch.sortedIndices,
                0,
                outIdx,
                scratch.specularPaint,
            )

            // Pass 3: Optional wireframe mesh (always subtly active for Hologram material)
            val effectiveWireAlpha = wireframeAlphaOverride ?: when {
                material == Face3DMaterial.HOLOGRAM -> if (showWireframe) 0.56f else 0.32f
                showWireframe -> 0.28f
                else -> 0f
            }
            if (effectiveWireAlpha > 0.01f) {
                val wireBaseColor = if (material == Face3DMaterial.HOLOGRAM) {
                    0xFF2CE0C8.toInt()
                } else {
                    accentColorArgb
                }
                scratch.wirePaint.strokeWidth = (0.75f * density).coerceIn(1.0f, 2.4f)
                scratch.wirePaint.color = AndroidColor.argb(
                    (effectiveWireAlpha.coerceIn(0f, 1f) * 255f).roundToInt(),
                    AndroidColor.red(wireBaseColor),
                    AndroidColor.green(wireBaseColor),
                    AndroidColor.blue(wireBaseColor),
                )
                var idx = 0
                var lineOffset = 0
                val lines = scratch.wireLines
                while (idx + 2 < outIdx && lineOffset + 12 <= lines.size) {
                    val ia = scratch.sortedIndices[idx].toInt() * 2
                    val ib = scratch.sortedIndices[idx + 1].toInt() * 2
                    val ic = scratch.sortedIndices[idx + 2].toInt() * 2
                    val x0 = scratch.screenXY[ia]
                    val y0 = scratch.screenXY[ia + 1]
                    val x1 = scratch.screenXY[ib]
                    val y1 = scratch.screenXY[ib + 1]
                    val x2 = scratch.screenXY[ic]
                    val y2 = scratch.screenXY[ic + 1]
                    lines[lineOffset++] = x0; lines[lineOffset++] = y0
                    lines[lineOffset++] = x1; lines[lineOffset++] = y1
                    lines[lineOffset++] = x1; lines[lineOffset++] = y1
                    lines[lineOffset++] = x2; lines[lineOffset++] = y2
                    lines[lineOffset++] = x2; lines[lineOffset++] = y2
                    lines[lineOffset++] = x0; lines[lineOffset++] = y0
                    idx += 3
                }
                if (lineOffset >= 4) {
                    canvas.drawLines(lines, 0, lineOffset, scratch.wirePaint)
                }
            }
        }
    }
}
