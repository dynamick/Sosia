package com.example.ml

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Print-ready 3D solid presets designed for zero-hassle slicing in Bambu Studio,
 * PrusaSlicer, UltiMaker Cura, Lychee, and Chitubox.
 */
enum class Face3DPrintPreset(val id: String) {
    /** Face-up sculpted flat-back medallion/plaque resting on Z = 0 (zero supports). */
    RELIEF_MEDALLION("medallion"),

    /** Self-standing classical arched monolith resting flat on Z = 0 (desk sculpture). */
    DESK_MONOLITH("monolith"),

    /** Contoured hollow-back solid face mask shell with uniform wall thickness. */
    SOLID_MASK("mask"),
}

/**
 * Physical print height target in millimeters.
 */
enum class Face3DPrintSize(val heightMm: Float, val id: String) {
    COMPACT(heightMm = 60f, id = "60mm"),
    STANDARD(heightMm = 100f, id = "100mm"),
    LARGE(heightMm = 150f, id = "150mm"),
}

/**
 * Summary metadata for a generated 3D print-ready solid (real-world dimensions in mm).
 */
data class Face3DPrintSummary(
    val widthMm: Int,
    val depthMm: Int,
    val heightMm: Int,
    val triangleCount: Int,
    val estimatedBytes: Int,
)

/**
 * Pure-Kotlin, zero-cloud-cost computational geometry engine that converts Sosia's open 3D face
 * surface (`FaceMesh3DData`) into a mathematically closed, 2-manifold, watertight binary `.STL`
 * solid in real millimeters resting flat on the slicer build plate (`Z = 0`, Z-up convention).
 */
object FaceMesh3DPrintExporter {

    private const val STL_HEADER_BYTES = 80
    private const val STL_TRIANGLE_BYTES = 50

    /**
     * Quick preview of final printed dimensions (mm) and file size for UI display.
     */
    fun estimateSummary(
        mesh: FaceMesh3DData,
        preset: Face3DPrintPreset,
        size: Face3DPrintSize,
    ): Face3DPrintSummary {
        val solid = buildSolidMesh(mesh, preset, size)
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY
        for (i in solid.xs.indices) {
            val x = solid.xs[i]
            val y = solid.ys[i]
            val z = solid.zs[i]
            if (x < minX) minX = x; if (x > maxX) maxX = x
            if (y < minY) minY = y; if (y > maxY) maxY = y
            if (z < minZ) minZ = z; if (z > maxZ) maxZ = z
        }
        val triCount = solid.indices.size / 3
        return Face3DPrintSummary(
            widthMm = (maxX - minX).coerceAtLeast(1f).roundToInt(),
            depthMm = (maxY - minY).coerceAtLeast(1f).roundToInt(),
            heightMm = (maxZ - minZ).coerceAtLeast(1f).roundToInt(),
            triangleCount = triCount,
            estimatedBytes = STL_HEADER_BYTES + 4 + triCount * STL_TRIANGLE_BYTES,
        )
    }

    /**
     * Encodes a closed, watertight, outward-oriented binary `.STL` byte array in millimeters.
     */
    fun encodeBinaryStl(
        mesh: FaceMesh3DData,
        preset: Face3DPrintPreset = Face3DPrintPreset.RELIEF_MEDALLION,
        size: Face3DPrintSize = Face3DPrintSize.STANDARD,
    ): ByteArray {
        val solid = buildSolidMesh(mesh, preset, size)
        val triCount = solid.indices.size / 3
        val totalBytes = STL_HEADER_BYTES + 4 + triCount * STL_TRIANGLE_BYTES
        val buffer = ByteBuffer.allocate(totalBytes).order(ByteOrder.LITTLE_ENDIAN)

        // 80-byte binary STL header (intentionally must NOT start with "solid ")
        val headerText = "Sosia 3D Print STL | ${preset.id} | ${size.id} | Watertight Solid (mm)"
        val headerRaw = headerText.toByteArray(Charsets.US_ASCII)
        val header = ByteArray(STL_HEADER_BYTES) { idx ->
            if (idx < headerRaw.size) headerRaw[idx] else 0x20.toByte()
        }
        buffer.put(header)
        buffer.putInt(triCount)

        val xs = solid.xs
        val ys = solid.ys
        val zs = solid.zs
        val indices = solid.indices
        var t = 0
        while (t + 2 < indices.size) {
            val i0 = indices[t]
            val i1 = indices[t + 1]
            val i2 = indices[t + 2]

            val ax = xs[i0]; val ay = ys[i0]; val az = zs[i0]
            val bx = xs[i1]; val by = ys[i1]; val bz = zs[i1]
            val cx = xs[i2]; val cy = ys[i2]; val cz = zs[i2]

            // Outward unit normal = normalize((B - A) x (C - A))
            val e1x = bx - ax; val e1y = by - ay; val e1z = bz - az
            val e2x = cx - ax; val e2y = cy - ay; val e2z = cz - az
            var nx = e1y * e2z - e1z * e2y
            var ny = e1z * e2x - e1x * e2z
            var nz = e1x * e2y - e1y * e2x
            val len = sqrt(nx * nx + ny * ny + nz * nz)
            if (len > 1e-8f) {
                nx /= len; ny /= len; nz /= len
            } else {
                nx = 0f; ny = 0f; nz = 1f
            }

            buffer.putFloat(nx)
            buffer.putFloat(ny)
            buffer.putFloat(nz)

            buffer.putFloat(ax); buffer.putFloat(ay); buffer.putFloat(az)
            buffer.putFloat(bx); buffer.putFloat(by); buffer.putFloat(bz)
            buffer.putFloat(cx); buffer.putFloat(cy); buffer.putFloat(cz)

            buffer.putShort(0) // attribute byte count
            t += 3
        }
        return buffer.array()
    }

    internal data class ClosedSolid(
        val xs: FloatArray,
        val ys: FloatArray,
        val zs: FloatArray,
        val indices: IntArray,
    )

    internal fun buildSolidMesh(
        mesh: FaceMesh3DData,
        preset: Face3DPrintPreset,
        size: Face3DPrintSize,
    ): ClosedSolid {
        return when (preset) {
            Face3DPrintPreset.RELIEF_MEDALLION -> buildReliefMedallion(mesh, size)
            Face3DPrintPreset.SOLID_MASK -> buildSolidMask(mesh, size)
            Face3DPrintPreset.DESK_MONOLITH -> buildDeskMonolith(mesh, size)
        }
    }

    /**
     * Preset 1: Face-up sculpted flat-back medallion resting flat on Z = 0.
     * Prints cleanly without supports on any FDM or SLA printer.
     */
    private fun buildReliefMedallion(
        mesh: FaceMesh3DData,
        size: Face3DPrintSize,
    ): ClosedSolid {
        val (frontX, frontY, frontZ, frontTris) = extractNormalizedFrontSheet(mesh, size.heightMm)
        val n = frontX.size

        var minZ = Float.POSITIVE_INFINITY
        for (i in 0 until n) {
            if (frontZ[i] < minZ) minZ = frontZ[i]
        }
        // Solid backing thickness scaled proportionally to print size (3.0 mm .. 4.6 mm)
        val basePlateMm = (size.heightMm * 0.036f).coerceIn(3.0f, 4.8f)
        val reliefScale = 0.82f

        val topZ = FloatArray(n) { i ->
            basePlateMm + (frontZ[i] - minZ) * reliefScale
        }
        val bottomZ = FloatArray(n) { 0f }

        val closed = extrudeSheetToWatertightSolid(
            xs = frontX,
            ys = frontY,
            frontZ = topZ,
            backZ = bottomZ,
            frontTrisCcw = frontTris,
        )
        return centerOnBuildPlate(closed)
    }

    /**
     * Preset 2: Contoured hollow-back solid face mask shell with uniform wall thickness.
     * Uses axial -Z extrusion with gentle interior smoothing clamped strictly below the front
     * surface so front & back walls can never self-intersect.
     */
    private fun buildSolidMask(
        mesh: FaceMesh3DData,
        size: Face3DPrintSize,
    ): ClosedSolid {
        val (frontX, frontY, frontZ, frontTris) = extractNormalizedFrontSheet(mesh, size.heightMm)
        val n = frontX.size
        val wallMm = (size.heightMm * 0.040f).coerceIn(3.2f, 5.2f)

        // Build adjacency for light interior smoothing so the back cavity is clean for printing
        val neighbors = Array(n) { HashSet<Int>(8) }
        var t = 0
        while (t + 2 < frontTris.size) {
            val a = frontTris[t]; val b = frontTris[t + 1]; val c = frontTris[t + 2]
            neighbors[a].add(b); neighbors[a].add(c)
            neighbors[b].add(a); neighbors[b].add(c)
            neighbors[c].add(a); neighbors[c].add(b)
            t += 3
        }

        val backZ = FloatArray(n) { i -> frontZ[i] - wallMm }
        val smoothedBackZ = FloatArray(n)
        repeat(2) {
            for (i in 0 until n) {
                val adj = neighbors[i]
                if (adj.isEmpty()) {
                    smoothedBackZ[i] = backZ[i]
                } else {
                    var sum = 0f
                    for (nb in adj) sum += backZ[nb]
                    val avg = sum / adj.size.toFloat()
                    val blended = backZ[i] * 0.65f + avg * 0.35f
                    // Strictly maintain at least 75% of target wall thickness everywhere
                    smoothedBackZ[i] = min(blended, frontZ[i] - wallMm * 0.75f)
                }
            }
            System.arraycopy(smoothedBackZ, 0, backZ, 0, n)
        }

        val closed = extrudeSheetToWatertightSolid(
            xs = frontX,
            ys = frontY,
            frontZ = frontZ,
            backZ = backZ,
            frontTrisCcw = frontTris,
        )
        return centerOnBuildPlate(closed)
    }

    /**
     * Preset 3: Self-standing arched museum monolith / desk bust sculpture.
     * Embeds the 3D face relief cleanly onto a strictly convex Renaissance-arch stele with a
     * flat rectangular bottom resting dead-flat on Z = 0, then rotates +90 deg around X so it
     * stands upright facing -Y with a deep weighted base and zero boolean intersections.
     */
    private fun buildDeskMonolith(
        mesh: FaceMesh3DData,
        size: Face3DPrintSize,
    ): ClosedSolid {
        // Compute face extents in Y-up coordinates
        val srcCount = mesh.vertexCount
        var fMinX = Float.POSITIVE_INFINITY
        var fMaxX = Float.NEGATIVE_INFINITY
        var fMinY = Float.POSITIVE_INFINITY
        var fMaxY = Float.NEGATIVE_INFINITY
        var fMinZ = Float.POSITIVE_INFINITY
        for (i in 0 until srcCount) {
            val x = mesh.posX[i]
            val y = -mesh.posY[i]
            val z = mesh.posZ[i]
            if (x < fMinX) fMinX = x; if (x > fMaxX) fMaxX = x
            if (y < fMinY) fMinY = y; if (y > fMaxY) fMaxY = y
            if (z < fMinZ) fMinZ = z
        }
        val rawW = (fMaxX - fMinX).coerceAtLeast(0.1f)
        val rawH = (fMaxY - fMinY).coerceAtLeast(0.1f)
        val midX = (fMinX + fMaxX) * 0.5f

        // Stele frame has generous margins around the face; total stele height = size.heightMm
        val marginX = rawW * 0.20f
        val marginBottom = rawH * 0.16f
        val marginTop = rawH * 0.16f
        val totalRawH = rawH + marginBottom + marginTop
        val scaleMm = size.heightMm / totalRawH

        val steleHalfW = (rawW * 0.5f + marginX) * scaleMm
        val faceBottomMm = marginBottom * scaleMm
        val steleTopMm = size.heightMm
        val archStartY = (marginBottom + rawH * 0.66f) * scaleMm
        val archRadiusY = (steleTopMm - archStartY).coerceAtLeast(8f)

        // Assemble vertex list: all face vertices + strictly convex outer stele perimeter
        val allX = ArrayList<Float>(srcCount + 24)
        val allY = ArrayList<Float>(srcCount + 24)
        val allFrontZ = ArrayList<Float>(srcCount + 24)

        val reliefLiftMm = (size.heightMm * 0.014f).coerceIn(1.2f, 2.2f)
        val reliefScale = 0.68f
        for (i in 0 until srcCount) {
            val xMm = (mesh.posX[i] - midX) * scaleMm
            val yMm = ((-mesh.posY[i]) - fMinY) * scaleMm + faceBottomMm
            val zMm = (mesh.posZ[i] - fMinZ) * scaleMm * reliefScale + reliefLiftMm
            allX.add(xMm)
            allY.add(yMm)
            allFrontZ.add(zMm)
        }

        // Strictly convex perimeter (ZERO collinear triples -> exact 2-manifold Delaunay hull):
        // 1) Bottom-left & Bottom-right corners form a single flat horizontal segment at y = 0
        allX.add(-steleHalfW); allY.add(0f); allFrontZ.add(0f)
        allX.add(steleHalfW); allY.add(0f); allFrontZ.add(0f)

        // 2) Subtle outward-bowed side walls (strictly convex, bow ~ 1.4% of half-width)
        val sideBow = steleHalfW * 0.028f
        val sideSteps = 4
        for (s in 1 until sideSteps) {
            val frac = s.toFloat() / sideSteps.toFloat()
            val y = frac * archStartY
            val bow = sin(frac * PI).toFloat() * sideBow
            allX.add(-(steleHalfW + bow)); allY.add(y); allFrontZ.add(0f)
            allX.add(+(steleHalfW + bow)); allY.add(y); allFrontZ.add(0f)
        }

        // 3) Smooth semi-elliptical museum arch over the top (11 angles from 0 to PI inclusive)
        val archSteps = 10
        for (k in 0..archSteps) {
            val theta = (PI * k / archSteps.toDouble()).toFloat()
            val x = cos(theta) * steleHalfW
            val y = archStartY + sin(theta) * archRadiusY
            allX.add(x)
            allY.add(y)
            allFrontZ.add(0f)
        }

        val totalVerts = allX.size
        val xsArr = FloatArray(totalVerts) { allX[it] }
        val ysArr = FloatArray(totalVerts) { allY[it] }
        val frontZArr = FloatArray(totalVerts) { allFrontZ[it] }

        // Exact convex-hull Bowyer-Watson triangulation (zero holes, zero pinch vertices)
        // Note: triangulate2DDelaunay takes arbitrary 2D coords; orient triangles CCW in Y-up
        val rawTris = FaceMesh3DBuilder.triangulate2DDelaunay(
            xs = xsArr,
            ys = ysArr,
            maxEdgeLength = Float.POSITIVE_INFINITY,
        )
        val ccwTris = orientTrianglesCcwYUp(xsArr, ysArr, rawTris)

        // Tapered monolith back plane: deeper at the bottom for rock-solid desk stability
        val baseDepthMm = (size.heightMm * 0.24f).coerceIn(15f, 36f)
        val topDepthMm = (size.heightMm * 0.10f).coerceIn(7f, 16f)
        val backZArr = FloatArray(totalVerts) { i ->
            val t = (ysArr[i] / size.heightMm).coerceIn(0f, 1f)
            -(baseDepthMm * (1f - t) + topDepthMm * t)
        }

        val uprightRaw = extrudeSheetToWatertightSolid(
            xs = xsArr,
            ys = ysArr,
            frontZ = frontZArr,
            backZ = backZArr,
            frontTrisCcw = ccwTris,
        )

        // Proper rigid +90° rotation around +X (det = +1, preserves outward orientation):
        // (x, y, z) -> (x, -z, y) so flat bottom (y = 0) rests dead-flat on build plate Z = 0,
        // and the sculpted face looks toward -Y (front of slicer build plate).
        val rotX = uprightRaw.xs
        val rotY = FloatArray(uprightRaw.zs.size) { i -> -uprightRaw.zs[i] }
        val rotZ = uprightRaw.ys
        return centerOnBuildPlate(
            ClosedSolid(
                xs = rotX,
                ys = rotY,
                zs = rotZ,
                indices = uprightRaw.indices,
            ),
        )
    }

    private data class NormalizedSheet(
        val xs: FloatArray,
        val ys: FloatArray,
        val zs: FloatArray,
        val frontTrisCcw: IntArray,
    )

    /**
     * Converts `FaceMesh3DData` to right-handed Y-up millimeter coordinates scaled to
     * `targetHeightMm`, verifying that the triangulated front sheet has a clean 2-manifold
     * boundary (automatically falling back to full convex-hull Delaunay if a concave pose
     * created a pinch vertex).
     */
    private fun extractNormalizedFrontSheet(
        mesh: FaceMesh3DData,
        targetHeightMm: Float,
    ): NormalizedSheet {
        val n = mesh.vertexCount
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        for (i in 0 until n) {
            val x = mesh.posX[i]
            val y = -mesh.posY[i]
            if (x < minX) minX = x; if (x > maxX) maxX = x
            if (y < minY) minY = y; if (y > maxY) maxY = y
        }
        val heightSpan = (maxY - minY).coerceAtLeast(0.1f)
        val scale = targetHeightMm / heightSpan
        val midX = (minX + maxX) * 0.5f
        val midY = (minY + maxY) * 0.5f

        val xs = FloatArray(n) { i -> (mesh.posX[i] - midX) * scale }
        val ys = FloatArray(n) { i -> ((-mesh.posY[i]) - midY) * scale }
        val zs = FloatArray(n) { i -> mesh.posZ[i] * scale }

        // Orient existing triangles CCW in Y-up
        val candidateTris = orientTrianglesCcwYUp(xs, ys, mesh.triangles)
        val validTris = if (isCleanManifoldSheet(n, candidateTris)) {
            candidateTris
        } else {
            val convexRaw = FaceMesh3DBuilder.triangulate2DDelaunay(
                xs = xs,
                ys = ys,
                maxEdgeLength = Float.POSITIVE_INFINITY,
            )
            orientTrianglesCcwYUp(xs, ys, convexRaw)
        }

        // Compact out any unreferenced vertices so indices are tight 0..usedCount-1
        val remap = IntArray(n) { -1 }
        var nextIdx = 0
        for (idx in validTris) {
            if (remap[idx] == -1) remap[idx] = nextIdx++
        }
        if (nextIdx == n) {
            return NormalizedSheet(xs, ys, zs, validTris)
        }
        val cXs = FloatArray(nextIdx)
        val cYs = FloatArray(nextIdx)
        val cZs = FloatArray(nextIdx)
        for (old in 0 until n) {
            val mapped = remap[old]
            if (mapped >= 0) {
                cXs[mapped] = xs[old]
                cYs[mapped] = ys[old]
                cZs[mapped] = zs[old]
            }
        }
        val cTris = IntArray(validTris.size) { i -> remap[validTris[i]] }
        return NormalizedSheet(cXs, cYs, cZs, cTris)
    }

    /**
     * Ensures every triangle `(a, b, c)` is non-degenerate and wound counter-clockwise in
     * right-handed `(x, y)` space so `(B - A) x (C - A)` points strictly toward `+Z`.
     */
    private fun orientTrianglesCcwYUp(
        xs: FloatArray,
        ys: FloatArray,
        rawTriangles: ShortArray,
    ): IntArray {
        val out = ArrayList<Int>(rawTriangles.size)
        var t = 0
        while (t + 2 < rawTriangles.size) {
            val a = rawTriangles[t].toInt() and 0xFFFF
            val b = rawTriangles[t + 1].toInt() and 0xFFFF
            val c = rawTriangles[t + 2].toInt() and 0xFFFF
            if (a != b && b != c && c != a && a < xs.size && b < xs.size && c < xs.size) {
                val cross = (xs[b] - xs[a]) * (ys[c] - ys[a]) -
                    (ys[b] - ys[a]) * (xs[c] - xs[a])
                if (abs(cross) > 1e-6f) {
                    if (cross > 0f) {
                        out.add(a); out.add(b); out.add(c)
                    } else {
                        out.add(a); out.add(c); out.add(b)
                    }
                }
            }
            t += 3
        }
        return IntArray(out.size) { out[it] }
    }

    /**
     * Checks whether a triangulated sheet is strictly 2-manifold with simple boundary loops:
     * - No directed edge appears more than once
     * - Every boundary vertex has exactly 1 incoming and 1 outgoing boundary edge (no pinch vertices)
     */
    private fun isCleanManifoldSheet(vertexCount: Int, trisCcw: IntArray): Boolean {
        if (trisCcw.size < 3) return false
        val directedEdges = HashSet<Long>(trisCcw.size)
        var t = 0
        while (t + 2 < trisCcw.size) {
            val a = trisCcw[t]; val b = trisCcw[t + 1]; val c = trisCcw[t + 2]
            if (!directedEdges.add(edgeKey(a, b))) return false
            if (!directedEdges.add(edgeKey(b, c))) return false
            if (!directedEdges.add(edgeKey(c, a))) return false
            t += 3
        }
        val outDeg = IntArray(vertexCount)
        val inDeg = IntArray(vertexCount)
        for (edge in directedEdges) {
            val u = (edge ushr 32).toInt()
            val v = (edge and 0xFFFFFFFFL).toInt()
            if (!directedEdges.contains(edgeKey(v, u))) {
                outDeg[u]++
                inDeg[v]++
                if (outDeg[u] > 1 || inDeg[v] > 1) return false
            }
        }
        for (i in 0 until vertexCount) {
            if (outDeg[i] != inDeg[i]) return false
        }
        return true
    }

    /**
     * Extrudes a clean CCW triangulated front sheet `(xs, ys, frontZ)` against a matching back
     * sheet `(xs, ys, backZ)` and stitches all boundary edges into a 100% closed, watertight,
     * outward-oriented 2-manifold solid.
     */
    private fun extrudeSheetToWatertightSolid(
        xs: FloatArray,
        ys: FloatArray,
        frontZ: FloatArray,
        backZ: FloatArray,
        frontTrisCcw: IntArray,
    ): ClosedSolid {
        val n = xs.size
        val outXs = FloatArray(n * 2)
        val outYs = FloatArray(n * 2)
        val outZs = FloatArray(n * 2)
        for (i in 0 until n) {
            outXs[i] = xs[i]
            outYs[i] = ys[i]
            outZs[i] = frontZ[i]

            outXs[i + n] = xs[i]
            outYs[i + n] = ys[i]
            outZs[i + n] = backZ[i]
        }

        // Collect all directed edges of the front sheet to find unpaired boundary edges
        val directedEdges = HashSet<Long>(frontTrisCcw.size)
        var t = 0
        while (t + 2 < frontTrisCcw.size) {
            val a = frontTrisCcw[t]
            val b = frontTrisCcw[t + 1]
            val c = frontTrisCcw[t + 2]
            directedEdges.add(edgeKey(a, b))
            directedEdges.add(edgeKey(b, c))
            directedEdges.add(edgeKey(c, a))
            t += 3
        }

        val boundaryEdges = ArrayList<Long>()
        for (edge in directedEdges) {
            val u = (edge ushr 32).toInt()
            val v = (edge and 0xFFFFFFFFL).toInt()
            if (!directedEdges.contains(edgeKey(v, u))) {
                boundaryEdges.add(edge)
            }
        }

        val totalIndices = frontTrisCcw.size * 2 + boundaryEdges.size * 6
        val indices = IntArray(totalIndices)
        var cursor = 0

        // 1. Front surface (CCW -> outward +Z)
        System.arraycopy(frontTrisCcw, 0, indices, cursor, frontTrisCcw.size)
        cursor += frontTrisCcw.size

        // 2. Back surface (reversed winding -> outward -Z)
        t = 0
        while (t + 2 < frontTrisCcw.size) {
            val a = frontTrisCcw[t] + n
            val b = frontTrisCcw[t + 1] + n
            val c = frontTrisCcw[t + 2] + n
            indices[cursor++] = a
            indices[cursor++] = c
            indices[cursor++] = b
            t += 3
        }

        // 3. Perimeter side walls: each boundary edge (u -> v) gets 2 outward triangles
        //    (v, u, u + n) and (v, u + n, v + n), cancelling every single open edge exactly
        for (edge in boundaryEdges) {
            val u = (edge ushr 32).toInt()
            val v = (edge and 0xFFFFFFFFL).toInt()
            val uBack = u + n
            val vBack = v + n

            indices[cursor++] = v
            indices[cursor++] = u
            indices[cursor++] = uBack

            indices[cursor++] = v
            indices[cursor++] = uBack
            indices[cursor++] = vBack
        }

        return ClosedSolid(
            xs = outXs,
            ys = outYs,
            zs = outZs,
            indices = indices,
        )
    }

    /**
     * Centers the solid in (X, Y) around the slicer build-plate origin (0, 0) and translates Z
     * so its lowest point rests cleanly on the build plate at Z = 0.0 mm.
     */
    private fun centerOnBuildPlate(solid: ClosedSolid): ClosedSolid {
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        for (i in solid.xs.indices) {
            if (solid.xs[i] < minX) minX = solid.xs[i]
            if (solid.xs[i] > maxX) maxX = solid.xs[i]
            if (solid.ys[i] < minY) minY = solid.ys[i]
            if (solid.ys[i] > maxY) maxY = solid.ys[i]
            if (solid.zs[i] < minZ) minZ = solid.zs[i]
        }
        val cx = (minX + maxX) * 0.5f
        val cy = (minY + maxY) * 0.5f
        val zShift = minZ
        val n = solid.xs.size
        val shiftedX = FloatArray(n) { solid.xs[it] - cx }
        val shiftedY = FloatArray(n) { solid.ys[it] - cy }
        val shiftedZ = FloatArray(n) { max(0f, solid.zs[it] - zShift) }
        return ClosedSolid(
            xs = shiftedX,
            ys = shiftedY,
            zs = shiftedZ,
            indices = solid.indices,
        )
    }

    private fun edgeKey(u: Int, v: Int): Long =
        (u.toLong() shl 32) or (v.toLong() and 0xFFFFFFFFL)
}
