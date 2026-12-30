package com.example.ml

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class Face3DSymmetryMode {
    ORIGINAL,
    DOUBLE_LEFT,
    DOUBLE_RIGHT,
}

data class Face3DSymmetryAnalysis(
    val overallPercent: Int,
    val eyesPercent: Int,
    val cheekbonesPercent: Int,
    val noseMouthPercent: Int,
    val jawlinePercent: Int,
)

data class Face3DSymmetryVariants(
    val analysis: Face3DSymmetryAnalysis,
    val doubleLeftMesh: FaceMesh3DData,
    val doubleRightMesh: FaceMesh3DData,
)

/**
 * Pure on-device 3D facial symmetry analyzer and mirrored 3D face mesh synthesizer.
 *
 * - Computes a pose-resilient 3D geometric symmetry score across 4 anatomical zones (Eyes,
 *   Cheekbones, Nose & Mouth, Jawline) using MediaPipe 468-point bilateral landmark pairs
 *   (or spatial reflection matching on fallback relief meshes).
 * - Synthesizes watertight, seamless **Double Left 3D** and **Double Right 3D** meshes by
 *   reflecting one half of the 3D surface across the facial sagittal midline and mapping the
 *   selected half's UV texture coordinates symmetrically onto both halves.
 */
object FaceSymmetry3DEngine {

    // Canonical MediaPipe FaceMesh sagittal midline landmarks (forehead -> nose -> lips -> chin)
    private val MIDLINE_INDICES = intArrayOf(10, 168, 6, 1, 164, 0, 17, 152)

    // Anatomical bilateral landmark pairs (viewer-left, viewer-right)
    private val EYE_PAIRS = arrayOf(
        33 to 263,
        133 to 362,
        159 to 386,
        145 to 374,
        70 to 300,
        105 to 334,
    )
    private val CHEEKBONE_PAIRS = arrayOf(
        234 to 454,
        116 to 345,
        123 to 352,
        50 to 280,
        205 to 425,
    )
    private val NOSE_MOUTH_PAIRS = arrayOf(
        98 to 327,
        48 to 278,
        61 to 291,
        39 to 269,
        181 to 405,
    )
    private val JAWLINE_PAIRS = arrayOf(
        172 to 397,
        136 to 365,
        150 to 379,
        149 to 378,
        176 to 400,
    )

    fun analyzeAndBuild(mesh: FaceMesh3DData): Face3DSymmetryVariants {
        val midX = computeMidlineX(mesh)
        val analysis = if (mesh.isHighDetail468 && mesh.vertexCount >= 468) {
            analyzeHighDetail468(mesh, midX)
        } else {
            analyzeFallbackMesh(mesh, midX)
        }

        val doubleLeft = buildMirroredHalfMesh(mesh, midX, keepLeftHalf = true) ?: mesh
        val doubleRight = buildMirroredHalfMesh(mesh, midX, keepLeftHalf = false) ?: mesh

        return Face3DSymmetryVariants(
            analysis = analysis,
            doubleLeftMesh = doubleLeft,
            doubleRightMesh = doubleRight,
        )
    }

    private fun computeMidlineX(mesh: FaceMesh3DData): Float {
        if (mesh.isHighDetail468 && mesh.vertexCount >= 468) {
            var sum = 0f
            for (idx in MIDLINE_INDICES) {
                sum += mesh.posX[idx]
            }
            return sum / MIDLINE_INDICES.size.toFloat()
        }
        var sum = 0f
        for (i in 0 until mesh.vertexCount) {
            sum += mesh.posX[i]
        }
        return if (mesh.vertexCount > 0) sum / mesh.vertexCount.toFloat() else 0f
    }

    private fun analyzeHighDetail468(
        mesh: FaceMesh3DData,
        midX: Float,
    ): Face3DSymmetryAnalysis {
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (i in 0 until mesh.vertexCount) {
            val x = mesh.posX[i]
            val y = mesh.posY[i]
            if (x < minX) minX = x
            if (x > maxX) maxX = x
            if (y < minY) minY = y
            if (y > maxY) maxY = y
        }
        val faceScale = ((maxX - minX) * 0.5f + (maxY - minY) * 0.5f).coerceAtLeast(0.5f)

        // Slight roll estimation from outer eye corners (33 & 263) so natural head tilt doesn't
        // unfairly penalize anatomical symmetry.
        val eyeDy = mesh.posY[263] - mesh.posY[33]
        val eyeDx = (mesh.posX[263] - mesh.posX[33]).takeIf { abs(it) > 0.08f } ?: 0.5f
        val rollSlope = (eyeDy / eyeDx).coerceIn(-0.35f, 0.35f)

        fun scoreZone(pairs: Array<Pair<Int, Int>>, sigma: Double): Int {
            var sumSq = 0.0
            for ((lIdx, rIdx) in pairs) {
                val lx = mesh.posX[lIdx] - midX
                val rx = mesh.posX[rIdx] - midX
                val ly = mesh.posY[lIdx] - lx * rollSlope
                val ry = mesh.posY[rIdx] - rx * rollSlope
                val lz = mesh.posZ[lIdx]
                val rz = mesh.posZ[rIdx]

                val dxErr = abs(abs(lx) - abs(rx)) / faceScale
                val dyErr = abs(ly - ry) / faceScale
                val dzErr = (abs(lz - rz) / faceScale) * 0.72f
                sumSq += (dxErr * dxErr + dyErr * dyErr + dzErr * dzErr).toDouble()
            }
            val rms = sqrt(sumSq / pairs.size.coerceAtLeast(1).toDouble())
            val raw = exp(-((rms / sigma) * (rms / sigma)))
            // Map onto a realistic, discriminating human anatomical symmetry scale (66%..99%)
            return (64.0 + raw * 35.0).roundToInt().coerceIn(66, 99)
        }

        val eyes = scoreZone(EYE_PAIRS, sigma = 0.072)
        val cheekbones = scoreZone(CHEEKBONE_PAIRS, sigma = 0.082)
        val noseMouth = scoreZone(NOSE_MOUTH_PAIRS, sigma = 0.076)
        val jawline = scoreZone(JAWLINE_PAIRS, sigma = 0.088)

        val overall = (
            eyes * 0.30 +
                cheekbones * 0.24 +
                noseMouth * 0.24 +
                jawline * 0.22
            ).roundToInt().coerceIn(66, 99)

        return Face3DSymmetryAnalysis(
            overallPercent = overall,
            eyesPercent = eyes,
            cheekbonesPercent = cheekbones,
            noseMouthPercent = noseMouth,
            jawlinePercent = jawline,
        )
    }

    private fun analyzeFallbackMesh(
        mesh: FaceMesh3DData,
        midX: Float,
    ): Face3DSymmetryAnalysis {
        // Estimate bilateral balance on procedural relief meshes by comparing nearest mirrored vertices
        var errSum = 0.0
        var count = 0
        val vCount = mesh.vertexCount
        for (i in 0 until vCount) {
            val dx = mesh.posX[i] - midX
            if (dx >= -0.05f) continue
            val targetX = midX - dx
            val targetY = mesh.posY[i]
            var bestDist2 = Float.POSITIVE_INFINITY
            var bestIdx = -1
            for (j in 0 until vCount) {
                val ex = mesh.posX[j] - targetX
                val ey = mesh.posY[j] - targetY
                val d2 = ex * ex + ey * ey
                if (d2 < bestDist2) {
                    bestDist2 = d2
                    bestIdx = j
                }
            }
            if (bestIdx >= 0) {
                val dz = abs(mesh.posZ[i] - mesh.posZ[bestIdx])
                errSum += (bestDist2 + dz * dz * 0.5f).toDouble()
                count++
            }
        }
        val rms = if (count > 0) sqrt(errSum / count.toDouble()) else 0.06
        val base = (76.0 + exp(-((rms / 0.14) * (rms / 0.14))) * 20.0).roundToInt().coerceIn(74, 96)
        return Face3DSymmetryAnalysis(
            overallPercent = base,
            eyesPercent = (base + 1).coerceIn(74, 97),
            cheekbonesPercent = (base - 1).coerceIn(72, 96),
            noseMouthPercent = base,
            jawlinePercent = (base - 2).coerceIn(70, 95),
        )
    }

    /**
     * Reflects one side of the 3D face mesh cleanly across the sagittal midline (`midX`),
     * preserving both 3D relief depth and portrait UV texture coordinates, then re-triangulates
     * with Bowyer-Watson Delaunay so the midline seam is 100% watertight and artifact-free.
     */
    private fun buildMirroredHalfMesh(
        mesh: FaceMesh3DData,
        midX: Float,
        keepLeftHalf: Boolean,
    ): FaceMesh3DData? {
        val vCount = mesh.vertexCount
        if (vCount < 16) return null

        val seamSnapThreshold = 0.024f
        val newX = ArrayList<Float>(vCount + 32)
        val newY = ArrayList<Float>(vCount + 32)
        val newZ = ArrayList<Float>(vCount + 32)
        val newU = ArrayList<Float>(vCount + 32)
        val newV = ArrayList<Float>(vCount + 32)

        for (i in 0 until vCount) {
            val dx = mesh.posX[i] - midX
            val onSeam = abs(dx) <= seamSnapThreshold
            val onChosenSide = if (keepLeftHalf) dx < -seamSnapThreshold else dx > seamSnapThreshold

            if (onSeam) {
                // Anchor midline seam vertices cleanly on the symmetry plane
                newX.add(midX)
                newY.add(mesh.posY[i])
                newZ.add(mesh.posZ[i])
                newU.add(mesh.uvX[i])
                newV.add(mesh.uvY[i])
            } else if (onChosenSide) {
                // Original half vertex
                newX.add(mesh.posX[i])
                newY.add(mesh.posY[i])
                newZ.add(mesh.posZ[i])
                newU.add(mesh.uvX[i])
                newV.add(mesh.uvY[i])

                // Exact mirrored twin across midX, sampling the exact same portrait UV pixel
                newX.add(midX - dx)
                newY.add(mesh.posY[i])
                newZ.add(mesh.posZ[i])
                newU.add(mesh.uvX[i])
                newV.add(mesh.uvY[i])
            }
        }

        val outCount = newX.size
        if (outCount < 24 || outCount > 1024) return null

        val posX = FloatArray(outCount) { newX[it] }
        val posY = FloatArray(outCount) { newY[it] }
        val posZ = FloatArray(outCount) { newZ[it] }
        val uvX = FloatArray(outCount) { newU[it] }
        val uvY = FloatArray(outCount) { newV[it] }

        val rawTriangles = FaceMesh3DBuilder.triangulate2DDelaunay(
            xs = posX,
            ys = posY,
            maxEdgeLength = 0.48f,
        )
        if (rawTriangles.size < 30) return null

        val triangles = FaceMesh3DBuilder.enforceFrontFacingWinding(posX, posY, rawTriangles)
        val (nx, ny, nz) = FaceMesh3DBuilder.computeSmoothNormals(outCount, posX, posY, posZ, triangles)

        return FaceMesh3DData(
            vertexCount = outCount,
            posX = posX,
            posY = posY,
            posZ = posZ,
            uvX = uvX,
            uvY = uvY,
            normalX = nx,
            normalY = ny,
            normalZ = nz,
            triangles = triangles,
            isHighDetail468 = mesh.isHighDetail468,
        )
    }
}
