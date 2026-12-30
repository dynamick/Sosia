package com.example.ml

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Face3DExportFormat(
    val extension: String,
    val mimeType: String,
) {
    STL(extension = "stl", mimeType = "application/octet-stream"),
    GLB(extension = "glb", mimeType = "model/gltf-binary"),
    OBJ(extension = "obj", mimeType = "text/plain"),
}

/**
 * Pure-Kotlin exporter that converts Sosia's on-device 3D facial mesh + portrait texture into
 * industry-standard 3D interchange files compatible with Blender, Unity, Unreal Engine, Cinema 4D,
 * Maya, Three.js, Sketchfab, Windows 3D Viewer, and macOS Quick Look:
 *
 * - **glTF 2.0 Binary (`.glb`)**: single self-contained binary file embedding 3D positions,
 *   smooth vertex normals, UVs, triangle indices, and the photorealistic JPEG portrait texture.
 * - **Wavefront (`.obj`)**: universal ASCII 3D mesh format with Y-up positions (`v`), standard
 *   bottom-left UVs (`vt`), smooth normals (`vn`), and counter-clockwise faces (`f`).
 */
object FaceMesh3DExporter {

    private const val GLB_MAGIC = 0x46546C67 // "glTF"
    private const val GLB_VERSION = 2
    private const val CHUNK_TYPE_JSON = 0x4E4F534A // "JSON"
    private const val CHUNK_TYPE_BIN = 0x004E4942 // "BIN\0"

    private const val COMPONENT_TYPE_UNSIGNED_SHORT = 5123
    private const val COMPONENT_TYPE_FLOAT = 5126
    private const val TARGET_ARRAY_BUFFER = 34962
    private const val TARGET_ELEMENT_ARRAY_BUFFER = 34963

    fun suggestedFileName(
        format: Face3DExportFormat,
        printPreset: Face3DPrintPreset = Face3DPrintPreset.RELIEF_MEDALLION,
        printSize: Face3DPrintSize = Face3DPrintSize.STANDARD,
    ): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return if (format == Face3DExportFormat.STL) {
            "sosia_3dprint_${printPreset.id}_${printSize.id}_$stamp.stl"
        } else {
            "sosia_face_3d_$stamp.${format.extension}"
        }
    }

    /**
     * Encodes the 3D face mesh and optional portrait bitmap into a spec-compliant glTF 2.0 Binary
     * (`.glb`) byte array with right-handed Y-up coordinates facing +Z and embedded JPEG texture.
     */
    fun encodeGlb(
        mesh: FaceMesh3DData,
        textureBitmap: Bitmap?,
        material: Face3DMaterial = Face3DMaterial.PHOTO,
    ): ByteArray {
        val vCount = mesh.vertexCount
        val idxCount = mesh.triangles.size

        // 1. Encode vertex positions (VEC3 float32, convert Android Y-down -> glTF Y-up)
        val posBytes = ByteArray(vCount * 12)
        val posBuf = ByteBuffer.wrap(posBytes).order(ByteOrder.LITTLE_ENDIAN)
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY
        for (i in 0 until vCount) {
            val x = mesh.posX[i]
            val y = -mesh.posY[i] // Flip Y for right-handed Y-up glTF convention
            val z = mesh.posZ[i]
            if (x < minX) minX = x; if (x > maxX) maxX = x
            if (y < minY) minY = y; if (y > maxY) maxY = y
            if (z < minZ) minZ = z; if (z > maxZ) maxZ = z
            posBuf.putFloat(x)
            posBuf.putFloat(y)
            posBuf.putFloat(z)
        }

        // 2. Encode smooth unit vertex normals (VEC3 float32, Y flipped to match Y-up)
        val normBytes = ByteArray(vCount * 12)
        val normBuf = ByteBuffer.wrap(normBytes).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until vCount) {
            normBuf.putFloat(mesh.normalX[i])
            normBuf.putFloat(-mesh.normalY[i])
            normBuf.putFloat(mesh.normalZ[i])
        }

        // 3. Encode texture UVs (VEC2 float32; glTF top-left origin matches Android Bitmap UV)
        val uvBytes = ByteArray(vCount * 8)
        val uvBuf = ByteBuffer.wrap(uvBytes).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until vCount) {
            uvBuf.putFloat(mesh.uvX[i].coerceIn(0f, 1f))
            uvBuf.putFloat(mesh.uvY[i].coerceIn(0f, 1f))
        }

        // 4. Encode triangle indices (SCALAR uint16; swap b & c after Y-flip so front faces stay CCW)
        val rawIdxBytes = ByteArray(idxCount * 2)
        val idxBuf = ByteBuffer.wrap(rawIdxBytes).order(ByteOrder.LITTLE_ENDIAN)
        var t = 0
        while (t + 2 < idxCount) {
            val a = mesh.triangles[t]
            val b = mesh.triangles[t + 1]
            val c = mesh.triangles[t + 2]
            idxBuf.putShort(a)
            idxBuf.putShort(c)
            idxBuf.putShort(b)
            t += 3
        }

        // 5. Optionally encode portrait texture as embedded JPEG (for Photo material only)
        val jpegBytes: ByteArray? = if (material.usesPortraitTexture) {
            textureBitmap
                ?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }
                ?.let { bmp ->
                runCatching {
                    val isHardware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                        bmp.config == Bitmap.Config.HARDWARE
                    val source = if (isHardware) {
                        bmp.copy(Bitmap.Config.ARGB_8888, false)
                    } else {
                        bmp
                    }
                    try {
                        if (source == null || source.isRecycled) {
                            null
                        } else {
                            ByteArrayOutputStream().use { out ->
                                if (source.compress(Bitmap.CompressFormat.JPEG, 90, out)) {
                                    out.toByteArray().takeIf { it.isNotEmpty() }
                                } else {
                                    null
                                }
                            }
                        }
                    } finally {
                        if (isHardware && source != null && source !== bmp && !source.isRecycled) {
                            source.recycle()
                        }
                    }
                }.getOrNull()
            }
        } else {
            null
        }

        // Pack binary buffer with strict 4-byte alignment per bufferView
        val binStream = ByteArrayOutputStream(
            posBytes.size + normBytes.size + uvBytes.size + rawIdxBytes.size + (jpegBytes?.size ?: 0) + 32,
        )
        fun appendAligned(data: ByteArray): Pair<Int, Int> {
            while (binStream.size() % 4 != 0) binStream.write(0)
            val offset = binStream.size()
            binStream.write(data)
            return offset to data.size
        }

        val (posOffset, posLen) = appendAligned(posBytes)
        val (normOffset, normLen) = appendAligned(normBytes)
        val (uvOffset, uvLen) = appendAligned(uvBytes)
        val (idxOffset, idxLen) = appendAligned(rawIdxBytes)
        val imgOffsetLen: Pair<Int, Int>? = jpegBytes?.let { appendAligned(it) }
        while (binStream.size() % 4 != 0) binStream.write(0)
        val binChunkData = binStream.toByteArray()

        // Build glTF 2.0 JSON descriptor
        val bufferViews = JSONArray().apply {
            put(
                JSONObject()
                    .put("buffer", 0)
                    .put("byteOffset", posOffset)
                    .put("byteLength", posLen)
                    .put("target", TARGET_ARRAY_BUFFER),
            )
            put(
                JSONObject()
                    .put("buffer", 0)
                    .put("byteOffset", normOffset)
                    .put("byteLength", normLen)
                    .put("target", TARGET_ARRAY_BUFFER),
            )
            put(
                JSONObject()
                    .put("buffer", 0)
                    .put("byteOffset", uvOffset)
                    .put("byteLength", uvLen)
                    .put("target", TARGET_ARRAY_BUFFER),
            )
            put(
                JSONObject()
                    .put("buffer", 0)
                    .put("byteOffset", idxOffset)
                    .put("byteLength", idxLen)
                    .put("target", TARGET_ELEMENT_ARRAY_BUFFER),
            )
            if (imgOffsetLen != null) {
                put(
                    JSONObject()
                        .put("buffer", 0)
                        .put("byteOffset", imgOffsetLen.first)
                        .put("byteLength", imgOffsetLen.second),
                )
            }
        }

        val accessors = JSONArray().apply {
            // 0: POSITION (min & max required by glTF 2.0 spec)
            put(
                JSONObject()
                    .put("bufferView", 0)
                    .put("componentType", COMPONENT_TYPE_FLOAT)
                    .put("count", vCount)
                    .put("type", "VEC3")
                    .put("min", JSONArray().put(minX.toDouble()).put(minY.toDouble()).put(minZ.toDouble()))
                    .put("max", JSONArray().put(maxX.toDouble()).put(maxY.toDouble()).put(maxZ.toDouble())),
            )
            // 1: NORMAL
            put(
                JSONObject()
                    .put("bufferView", 1)
                    .put("componentType", COMPONENT_TYPE_FLOAT)
                    .put("count", vCount)
                    .put("type", "VEC3"),
            )
            // 2: TEXCOORD_0
            put(
                JSONObject()
                    .put("bufferView", 2)
                    .put("componentType", COMPONENT_TYPE_FLOAT)
                    .put("count", vCount)
                    .put("type", "VEC2"),
            )
            // 3: INDICES
            put(
                JSONObject()
                    .put("bufferView", 3)
                    .put("componentType", COMPONENT_TYPE_UNSIGNED_SHORT)
                    .put("count", idxCount)
                    .put("type", "SCALAR"),
            )
        }

        val pbr = when (material) {
            Face3DMaterial.PHOTO -> JSONObject()
                .put("metallicFactor", 0.0)
                .put("roughnessFactor", 0.72)
                .apply {
                    if (imgOffsetLen != null) {
                        put("baseColorTexture", JSONObject().put("index", 0))
                    } else {
                        put("baseColorFactor", JSONArray().put(0.88).put(0.76).put(0.68).put(1.0))
                    }
                }

            Face3DMaterial.MARBLE -> JSONObject()
                .put("metallicFactor", 0.05)
                .put("roughnessFactor", 0.32)
                .put("baseColorFactor", JSONArray().put(0.95).put(0.94).put(0.92).put(1.0))

            Face3DMaterial.GOLD -> JSONObject()
                .put("metallicFactor", 0.92)
                .put("roughnessFactor", 0.24)
                .put("baseColorFactor", JSONArray().put(0.92).put(0.72).put(0.24).put(1.0))

            Face3DMaterial.HOLOGRAM -> JSONObject()
                .put("metallicFactor", 0.35)
                .put("roughnessFactor", 0.18)
                .put("baseColorFactor", JSONArray().put(0.17).put(0.88).put(0.78).put(0.88))

            Face3DMaterial.CLAY -> JSONObject()
                .put("metallicFactor", 0.0)
                .put("roughnessFactor", 0.86)
                .put("baseColorFactor", JSONArray().put(0.79).put(0.49).put(0.37).put(1.0))
        }

        val gltfMaterial = JSONObject()
            .put("name", "SosiaFace_${material.id}")
            .put("doubleSided", true)
            .put("pbrMetallicRoughness", pbr)
            .apply {
                if (material == Face3DMaterial.HOLOGRAM) {
                    put("alphaMode", "BLEND")
                    put("emissiveFactor", JSONArray().put(0.08).put(0.45).put(0.42))
                }
            }

        val primitive = JSONObject()
            .put(
                "attributes",
                JSONObject()
                    .put("POSITION", 0)
                    .put("NORMAL", 1)
                    .put("TEXCOORD_0", 2),
            )
            .put("indices", 3)
            .put("material", 0)
            .put("mode", 4) // TRIANGLES

        val root = JSONObject()
            .put(
                "asset",
                JSONObject()
                    .put("version", "2.0")
                    .put("generator", "Sosia 3D Face Exporter"),
            )
            .put("scene", 0)
            .put("scenes", JSONArray().put(JSONObject().put("nodes", JSONArray().put(0))))
            .put("nodes", JSONArray().put(JSONObject().put("name", "SosiaFaceMask3D").put("mesh", 0)))
            .put(
                "meshes",
                JSONArray().put(
                    JSONObject()
                        .put("name", "SosiaFaceMask3D")
                        .put("primitives", JSONArray().put(primitive)),
                ),
            )
            .put("materials", JSONArray().put(gltfMaterial))
            .put("accessors", accessors)
            .put("bufferViews", bufferViews)
            .put("buffers", JSONArray().put(JSONObject().put("byteLength", binChunkData.size)))

        if (imgOffsetLen != null) {
            root.put(
                "samplers",
                JSONArray().put(
                    JSONObject()
                        .put("magFilter", 9729) // LINEAR
                        .put("minFilter", 9729) // LINEAR
                        .put("wrapS", 33071) // CLAMP_TO_EDGE
                        .put("wrapT", 33071), // CLAMP_TO_EDGE
                ),
            )
            root.put(
                "images",
                JSONArray().put(
                    JSONObject()
                        .put("bufferView", 4)
                        .put("mimeType", "image/jpeg"),
                ),
            )
            root.put(
                "textures",
                JSONArray().put(
                    JSONObject()
                        .put("sampler", 0)
                        .put("source", 0),
                ),
            )
        }

        val rawJsonBytes = root.toString().toByteArray(Charsets.UTF_8)
        val jsonPadLen = (4 - (rawJsonBytes.size % 4)) % 4
        val jsonChunkLen = rawJsonBytes.size + jsonPadLen
        val binChunkLen = binChunkData.size
        val totalLength = 12 + 8 + jsonChunkLen + 8 + binChunkLen

        val glb = ByteBuffer.allocate(totalLength).order(ByteOrder.LITTLE_ENDIAN)
        // 12-byte GLB header
        glb.putInt(GLB_MAGIC)
        glb.putInt(GLB_VERSION)
        glb.putInt(totalLength)
        // Chunk 0: JSON (padded with ASCII 0x20 space per glTF 2.0 spec)
        glb.putInt(jsonChunkLen)
        glb.putInt(CHUNK_TYPE_JSON)
        glb.put(rawJsonBytes)
        repeat(jsonPadLen) { glb.put(0x20.toByte()) }
        // Chunk 1: BIN
        glb.putInt(binChunkLen)
        glb.putInt(CHUNK_TYPE_BIN)
        glb.put(binChunkData)
        return glb.array()
    }

    /**
     * Encodes the 3D face mesh into a standard Wavefront `.obj` ASCII file (right-handed Y-up,
     * bottom-left OBJ UVs, smooth normals, and counter-clockwise front-facing triangles).
     */
    fun encodeObj(mesh: FaceMesh3DData): ByteArray {
        val sb = StringBuilder(mesh.vertexCount * 64 + mesh.triangleCount * 32)
        sb.append("# Sosia 3D Face Mesh Export\n")
        sb.append("# Vertices: ").append(mesh.vertexCount)
            .append(" | Triangles: ").append(mesh.triangleCount).append('\n')
        sb.append("o SosiaFaceMask3D\n")

        for (i in 0 until mesh.vertexCount) {
            sb.append(
                String.format(
                    Locale.US,
                    "v %.6f %.6f %.6f\n",
                    mesh.posX[i],
                    -mesh.posY[i],
                    mesh.posZ[i],
                ),
            )
        }
        for (i in 0 until mesh.vertexCount) {
            sb.append(
                String.format(
                    Locale.US,
                    "vt %.6f %.6f\n",
                    mesh.uvX[i].coerceIn(0f, 1f),
                    (1f - mesh.uvY[i]).coerceIn(0f, 1f),
                ),
            )
        }
        for (i in 0 until mesh.vertexCount) {
            sb.append(
                String.format(
                    Locale.US,
                    "vn %.6f %.6f %.6f\n",
                    mesh.normalX[i],
                    -mesh.normalY[i],
                    mesh.normalZ[i],
                ),
            )
        }

        var t = 0
        val tris = mesh.triangles
        while (t + 2 < tris.size) {
            val a = tris[t].toInt() + 1
            val b = tris[t + 1].toInt() + 1
            val c = tris[t + 2].toInt() + 1
            // Swap b & c after Y-flip so faces remain counter-clockwise facing +Z
            sb.append("f ")
                .append(a).append('/').append(a).append('/').append(a).append(' ')
                .append(c).append('/').append(c).append('/').append(c).append(' ')
                .append(b).append('/').append(b).append('/').append(b).append('\n')
            t += 3
        }
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    fun exportBytes(
        mesh: FaceMesh3DData,
        textureBitmap: Bitmap?,
        format: Face3DExportFormat,
        material: Face3DMaterial = Face3DMaterial.PHOTO,
        printPreset: Face3DPrintPreset = Face3DPrintPreset.RELIEF_MEDALLION,
        printSize: Face3DPrintSize = Face3DPrintSize.STANDARD,
    ): ByteArray = when (format) {
        Face3DExportFormat.STL -> FaceMesh3DPrintExporter.encodeBinaryStl(mesh, printPreset, printSize)
        Face3DExportFormat.GLB -> encodeGlb(mesh, textureBitmap, material)
        Face3DExportFormat.OBJ -> encodeObj(mesh)
    }

    fun writeBytesToUri(
        context: Context,
        uri: Uri,
        bytes: ByteArray,
    ): Result<Unit> = runCatching {
        val stream = context.contentResolver.openOutputStream(uri)
            ?: error("Unable to open output stream for selected destination")
        stream.use { out ->
            out.write(bytes)
            out.flush()
        }
    }

    fun createShareableIntent(
        context: Context,
        fileName: String,
        format: Face3DExportFormat,
        bytes: ByteArray,
        chooserTitle: String,
    ): Result<Intent> = runCatching {
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        // Clean up older temporary exports so cache stays small
        exportsDir.listFiles()?.forEach { existing ->
            if (existing.name != fileName) existing.delete()
        }
        val outFile = File(exportsDir, fileName)
        outFile.writeBytes(bytes)
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile,
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = format.mimeType
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_SUBJECT, fileName)
            clipData = ClipData.newRawUri(fileName, contentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        Intent.createChooser(shareIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
