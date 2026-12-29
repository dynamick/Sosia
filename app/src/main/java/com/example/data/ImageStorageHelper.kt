package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

object ImageStorageHelper {
    private const val MAX_ANALYSIS_DIMENSION = 512
    private const val MAX_THUMBNAIL_DIMENSION = 480

    fun compressToJpegBytes(bitmap: Bitmap, quality: Int = 75): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return out.toByteArray()
    }

    fun encodePortraitBase64(bitmap: Bitmap, maxDim: Int = 320, quality: Int = 72): String? {
        return try {
            val scale = maxDim.toFloat() / max(bitmap.width, bitmap.height).toFloat()
            val resized = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * scale).toInt().coerceAtLeast(1),
                    (bitmap.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
            } else {
                bitmap
            }
            var encoded = Base64.encodeToString(compressToJpegBytes(resized, quality), Base64.NO_WRAP)
            if (encoded.length > 180_000) {
                encoded = Base64.encodeToString(compressToJpegBytes(resized, 50), Base64.NO_WRAP)
            }
            if (resized != bitmap) resized.recycle()
            encoded.takeIf { it.isNotEmpty() && it.length <= 200_000 }
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        }
    }

    fun decodePortraitBase64Bytes(base64: String?): ByteArray? {
        if (base64.isNullOrBlank()) return null
        return try {
            Base64.decode(base64, Base64.DEFAULT)
        } catch (_: Exception) {
            null
        }
    }

    fun createCameraCaptureUri(context: Context): Uri? {
        return runCatching {
            val capturesDir = File(context.cacheDir, "captures").apply { mkdirs() }
            val captureFile = File(capturesDir, "sosia_capture_${System.currentTimeMillis()}.jpg")
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                captureFile,
            )
        }.getOrNull()
    }

    fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int = MAX_ANALYSIS_DIMENSION): Bitmap? {
        return try {
            val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            }
            val origW = boundsOptions.outWidth
            val origH = boundsOptions.outHeight
            if (origW <= 0 || origH <= 0) return null

            var sampleSize = 1
            while (max(origW / sampleSize, origH / sampleSize) > maxDim * 2) {
                sampleSize *= 2
            }

            var decoded: Bitmap? = null
            var attempts = 0
            while (decoded == null && attempts < 3) {
                val decodeOptions = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                decoded = try {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, decodeOptions)
                    }
                } catch (_: OutOfMemoryError) {
                    sampleSize *= 2
                    null
                }
                attempts++
            }
            val source = decoded ?: return null

            val rotated = applyExifOrientation(context, uri, source)
            val scale = maxDim.toFloat() / max(rotated.width, rotated.height).toFloat()
            if (scale < 1f) {
                val targetW = (rotated.width * scale).toInt().coerceAtLeast(1)
                val targetH = (rotated.height * scale).toInt().coerceAtLeast(1)
                try {
                    val scaled = Bitmap.createScaledBitmap(rotated, targetW, targetH, true)
                    if (scaled != rotated) rotated.recycle()
                    scaled
                } catch (_: OutOfMemoryError) {
                    rotated
                }
            } else {
                rotated
            }
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        }
    }

    fun saveScanThumbnail(context: Context, bitmap: Bitmap): String? {
        return try {
            val scansDir = File(context.filesDir, "scans").apply { mkdirs() }
            val filename = "scan_${System.currentTimeMillis()}.jpg"
            val file = File(scansDir, filename)
            val scale = MAX_THUMBNAIL_DIMENSION.toFloat() / max(bitmap.width, bitmap.height).toFloat()
            val toSave = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * scale).toInt().coerceAtLeast(1),
                    (bitmap.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
            } else {
                bitmap
            }
            FileOutputStream(file).use { out ->
                toSave.compress(Bitmap.CompressFormat.JPEG, 82, out)
            }
            if (toSave != bitmap) toSave.recycle()
            filename
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        }
    }

    fun resolveScanFile(context: Context, filename: String?): File? {
        if (filename.isNullOrBlank()) return null
        val file = File(File(context.filesDir, "scans"), filename)
        return if (file.exists()) file else null
    }

    fun clearAllLocalScans(context: Context) {
        runCatching { File(context.filesDir, "scans").deleteRecursively() }
        runCatching { File(context.cacheDir, "captures").deleteRecursively() }
    }

    fun savePlayfulProfile(context: Context, scanFilename: String?, profile: PlayfulPortraitProfile?) {
        if (scanFilename.isNullOrBlank() || profile == null) return
        try {
            val scansDir = File(context.filesDir, "scans").apply { mkdirs() }
            val jsonFile = File(scansDir, "${scanFilename.removeSuffix(".jpg")}.json")
            val json = JSONObject().apply {
                put("estimatedAgeRange", profile.estimatedAgeRange)
                put("hairColor", profile.hairColor)
                put("eyeColor", profile.eyeColor)
                put("skinTone", profile.skinTone)
                put("beautyIndex", profile.beautyIndex)
                put("beautyVerdict", profile.beautyVerdict)
                put("distinctiveMarks", JSONArray(profile.distinctiveMarks))
                put("personalityHypothesis", profile.personalityHypothesis)
                put("lifestyleGuess", profile.lifestyleGuess)
                put("estimatedProfession", profile.estimatedProfession)
                put("professionRationale", profile.professionRationale)
            }
            jsonFile.writeText(json.toString())
        } catch (_: Exception) {
            // Non-fatal local cache write failure
        }
    }

    fun loadPlayfulProfile(context: Context, scanFilename: String?): PlayfulPortraitProfile? {
        if (scanFilename.isNullOrBlank()) return null
        return try {
            val jsonFile = File(File(context.filesDir, "scans"), "${scanFilename.removeSuffix(".jpg")}.json")
            if (!jsonFile.exists()) return null
            val json = JSONObject(jsonFile.readText())
            val marksArray = json.optJSONArray("distinctiveMarks")
            val marks = buildList {
                if (marksArray != null) {
                    for (i in 0 until marksArray.length()) {
                        val item = marksArray.optString(i).trim()
                        if (item.isNotEmpty()) add(item)
                    }
                }
            }
            PlayfulPortraitProfile(
                estimatedAgeRange = json.optString("estimatedAgeRange"),
                hairColor = json.optString("hairColor"),
                eyeColor = json.optString("eyeColor"),
                skinTone = json.optString("skinTone"),
                beautyIndex = json.optInt("beautyIndex", 84).coerceIn(50, 99),
                beautyVerdict = json.optString("beautyVerdict"),
                distinctiveMarks = marks,
                personalityHypothesis = json.optString("personalityHypothesis"),
                lifestyleGuess = json.optString("lifestyleGuess"),
                estimatedProfession = json.optString("estimatedProfession"),
                professionRationale = json.optString("professionRationale"),
            )
        } catch (_: Exception) {
            null
        }
    }

    fun saveFaceMesh3D(
        context: Context,
        scanFilename: String?,
        mesh: com.example.ml.FaceMesh3DData?,
    ) {
        if (scanFilename.isNullOrBlank() || mesh == null) return
        try {
            val scansDir = File(context.filesDir, "scans").apply { mkdirs() }
            val meshFile = File(scansDir, "${scanFilename.removeSuffix(".jpg")}.mesh3d")
            meshFile.writeBytes(mesh.toByteArray())
        } catch (_: Throwable) {
            // Non-fatal local cache write failure
        }
    }

    fun loadFaceMesh3D(
        context: Context,
        scanFilename: String?,
    ): com.example.ml.FaceMesh3DData? {
        if (scanFilename.isNullOrBlank()) return null
        return try {
            val meshFile = File(File(context.filesDir, "scans"), "${scanFilename.removeSuffix(".jpg")}.mesh3d")
            if (!meshFile.exists()) return null
            com.example.ml.FaceMesh3DData.fromByteArray(meshFile.readBytes())
        } catch (_: Throwable) {
            null
        }
    }

    fun decodeFileBitmapForTexture(file: File?, maxDim: Int = MAX_THUMBNAIL_DIMENSION): Bitmap? {
        if (file == null || !file.exists()) return null
        return try {
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
            val scale = maxDim.toFloat() / max(decoded.width, decoded.height).toFloat()
            if (scale < 1f) {
                val scaled = Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).toInt().coerceAtLeast(1),
                    (decoded.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
                if (scaled !== decoded) decoded.recycle()
                scaled
            } else {
                decoded
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun decodePortraitBase64Bitmap(base64: String?): Bitmap? {
        val bytes = decodePortraitBase64Bytes(base64) ?: return null
        return try {
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        } catch (_: Throwable) {
            null
        }
    }

    private fun applyExifOrientation(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }

        return try {
            val transformed = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (transformed != bitmap) bitmap.recycle()
            transformed
        } catch (_: OutOfMemoryError) {
            bitmap
        } catch (_: Exception) {
            bitmap
        }
    }
}
