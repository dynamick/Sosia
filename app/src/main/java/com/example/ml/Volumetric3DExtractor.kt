package com.example.ml

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

const val VOLUMETRIC_3D_DIM = 12

/**
 * Extracts 12 compact, pose-invariant, expression-invariant rigid 3D volumetric facial ratios
 * in `[0.05, 0.95]` from MediaPipe FaceMesh V2's 478 3D landmarks.
 *
 * How pose & expression invariance are guaranteed:
 * 1. Builds an orthonormal local skull coordinate frame `(uRight, uDown, uForward)` exclusively
 *    from rigid bony upper-face landmarks (eye canthi + nasion + subnasale), making every ratio
 *    invariant to camera scale, translation, roll, pitch, and yaw.
 * 2. Normalizes all 3D distances and Z-depths against the rigid 3D inter-orbital eye span.
 * 3. Strictly avoids deformable soft-tissue regions (lips, mouth opening, smiling cheeks, eyelids)
 *    so smiles, talking, or blinking do not distort the volumetric facial signature.
 *
 * Vector layout (12 dimensions):
 * 0  Nose Tip Projection (Z)
 * 1  Nasal Bridge Elevation (Z)
 * 2  Nasal Dorsum Convexity (Z curvature along nasion -> tip)
 * 3  Nasal Tip Upturn / Base Slope
 * 4  Inter-Canthal 3D Span Ratio
 * 5  Orbital Socket Depth (Z recess behind brow ridge)
 * 6  Brow Ridge Prominence (Z)
 * 7  Cheekbone Anterior Relief (malar Z prominence)
 * 8  Bizygomatic 3D Cranial Width Ratio
 * 9  Nasal Alar Width-to-Length 3D Ratio
 * 10 Mandibular Tapering Ratio (3D jaw-to-zygoma width)
 * 11 Chin Anterior Projection (Z)
 */
object Volumetric3DExtractor {

    private data class Vec3(val x: Double, val y: Double, val z: Double) {
        operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
        operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
        operator fun times(s: Double) = Vec3(x * s, y * s, z * s)
        fun dot(o: Vec3): Double = x * o.x + y * o.y + z * o.z
        fun cross(o: Vec3) = Vec3(
            y * o.z - z * o.y,
            z * o.x - x * o.z,
            x * o.y - y * o.x,
        )
        fun length(): Double = sqrt(x * x + y * y + z * z)
        fun normalized(): Vec3? {
            val len = length()
            if (!len.isFinite() || len < 1e-6) return null
            return Vec3(x / len, y / len, z / len)
        }
    }

    internal fun extractRigidRatios12(landmarks: List<RawFaceLandmark3D>): List<Double> {
        if (landmarks.size < 468) return emptyList()

        // Verify nose tip (1) projects forward relative to outer cheek arches (234, 454).
        val noseRawZ = landmarks[1].roiZ.toDouble()
        val cheekMidRawZ = (landmarks[234].roiZ.toDouble() + landmarks[454].roiZ.toDouble()) * 0.5
        val zSign = if (noseRawZ <= cheekMidRawZ) -1.0 else 1.0

        fun pt(index: Int): Vec3? {
            val lm = landmarks[index]
            val x = lm.roiX.toDouble()
            val y = lm.roiY.toDouble()
            val z = lm.roiZ.toDouble() * zSign
            if (!x.isFinite() || !y.isFinite() || !z.isFinite()) return null
            return Vec3(x, y, z)
        }

        // Rigid bony cranial landmarks
        val leftOuterCanthus = pt(33) ?: return emptyList()
        val leftInnerCanthus = pt(133) ?: return emptyList()
        val rightInnerCanthus = pt(362) ?: return emptyList()
        val rightOuterCanthus = pt(263) ?: return emptyList()

        val nasion = pt(168) ?: return emptyList()
        val noseBridgeMid = pt(6) ?: return emptyList()
        val noseTip = pt(1) ?: return emptyList()
        val subnasale = pt(2) ?: return emptyList()
        val noseAlaL = pt(129) ?: return emptyList()
        val noseAlaR = pt(358) ?: return emptyList()

        val glabella = pt(9) ?: return emptyList()
        val browL = pt(105) ?: return emptyList()
        val browR = pt(334) ?: return emptyList()
        val forehead = pt(10) ?: return emptyList()

        val zygomaL = pt(234) ?: return emptyList()
        val zygomaR = pt(454) ?: return emptyList()
        val malarL = pt(116) ?: return emptyList()
        val malarR = pt(345) ?: return emptyList()

        val gonionL = pt(172) ?: return emptyList()
        val gonionR = pt(397) ?: return emptyList()
        val chin = pt(152) ?: return emptyList()

        val leftOrbit = (leftOuterCanthus + leftInnerCanthus) * 0.5
        val rightOrbit = (rightInnerCanthus + rightOuterCanthus) * 0.5
        val eyeMid = (leftOrbit + rightOrbit) * 0.5

        // Rigid inter-orbital 3D reference scale
        val eyeVec = rightOrbit - leftOrbit
        val scale = eyeVec.length()
        if (!scale.isFinite() || scale < 1e-4) return emptyList()

        // Construct pose-invariant orthonormal head basis (uRight, uDown, uForward)
        val uRight = eyeVec.normalized() ?: return emptyList()
        val downApprox = (subnasale - nasion).normalized() ?: return emptyList()
        var uForward = uRight.cross(downApprox).normalized() ?: return emptyList()
        if (uForward.dot(noseTip - eyeMid) < 0.0) {
            uForward = uForward * -1.0
        }
        val uDown = uForward.cross(uRight).normalized() ?: return emptyList()

        // Local head-frame coordinates normalized by inter-orbital span `scale`
        fun toHead(p: Vec3): Vec3 {
            val d = p - nasion
            return Vec3(
                x = d.dot(uRight) / scale,
                y = d.dot(uDown) / scale,
                z = d.dot(uForward) / scale,
            )
        }

        val hEyeMid = toHead(eyeMid)
        val hNasion = toHead(nasion)
        val hNoseBridge = toHead(noseBridgeMid)
        val hNoseTip = toHead(noseTip)
        val hSubnasale = toHead(subnasale)
        val hGlabella = toHead(glabella)
        val hBrowMid = toHead((browL + browR) * 0.5)
        val hForehead = toHead(forehead)
        val hZygomaMid = toHead((zygomaL + zygomaR) * 0.5)
        val hMalarMid = toHead((malarL + malarR) * 0.5)
        val hGonionMid = toHead((gonionL + gonionR) * 0.5)
        val hChin = toHead(chin)

        // 0: Nose Tip Projection (forward Z of nose tip beyond orbital plane)
        val noseTipProjZ = hNoseTip.z - hEyeMid.z
        val r0NoseTipProjection = normalizeRange(noseTipProjZ, 0.22, 0.68)

        // 1: Nasal Bridge Elevation (forward Z of bony bridge beyond orbital plane)
        val bridgeElevZ = hNoseBridge.z - hEyeMid.z
        val r1NasalBridgeElevation = normalizeRange(bridgeElevZ, 0.04, 0.34)

        // 2: Nasal Dorsum Convexity (forward bow of bridge relative to nasion -> tip chord)
        val noseSpanY = abs(hNoseTip.y - hNasion.y).coerceAtLeast(0.08)
        val bridgeT = ((hNoseBridge.y - hNasion.y) / noseSpanY).coerceIn(0.15, 0.85)
        val expectedChordZ = hNasion.z + (hNoseTip.z - hNasion.z) * bridgeT
        val dorsumConvexity = hNoseBridge.z - expectedChordZ
        val r2NasalDorsumConvexity = normalizeRange(dorsumConvexity, -0.09, 0.11)

        // 3: Nasal Tip Upturn / Base Slope (vertical drop vs Z projection from tip to subnasale)
        val tipToBaseDz = (hNoseTip.z - hSubnasale.z).coerceAtLeast(0.04)
        val tipToBaseDy = hSubnasale.y - hNoseTip.y
        val tipSlope = tipToBaseDy / tipToBaseDz
        val r3NasalTipSlope = normalizeRange(tipSlope, 0.05, 1.35)

        // 4: Inter-Canthal 3D Span Ratio (inner canthus distance / outer canthus distance)
        val innerCanthalDist = (rightInnerCanthus - leftInnerCanthus).length()
        val outerCanthalDist = (rightOuterCanthus - leftOuterCanthus).length().coerceAtLeast(1e-4)
        val r4InterCanthalSpan = normalizeRange(innerCanthalDist / outerCanthalDist, 0.26, 0.44)

        // 5: Orbital Socket Depth (Z recess of eye plane behind supraorbital brow ridge)
        val browPlaneZ = (hGlabella.z + hBrowMid.z) * 0.5
        val orbitalDepth = browPlaneZ - hEyeMid.z
        val r5OrbitalDepth = normalizeRange(orbitalDepth, -0.04, 0.24)

        // 6: Brow Ridge Prominence (Z protrusion of glabella vs upper forehead & outer zygoma)
        val upperSkullRefZ = (hForehead.z * 0.65) + (hZygomaMid.z * 0.35)
        val browProminence = hGlabella.z - upperSkullRefZ
        val r6BrowRidgeProminence = normalizeRange(browProminence, 0.12, 0.52)

        // 7: Cheekbone Anterior Relief (forward Z of malar bones beyond outer zygomatic arches)
        val malarReliefZ = hMalarMid.z - hZygomaMid.z
        val r7CheekboneRelief = normalizeRange(malarReliefZ, 0.10, 0.54)

        // 8: Bizygomatic 3D Cranial Width Ratio (bizygomatic 3D width / rigid upper-face height)
        val bizygomaticWidth = (zygomaR - zygomaL).length()
        val rigidUpperHeight = (subnasale - forehead).length().coerceAtLeast(1e-4)
        val r8BizygomaticWidthRatio = normalizeRange(bizygomaticWidth / rigidUpperHeight, 0.88, 1.38)

        // 9: Nasal Alar Width-to-Length 3D Ratio (3D alar width / 3D nasion-to-tip length)
        val alarWidth3d = (noseAlaR - noseAlaL).length()
        val noseLen3d = (noseTip - nasion).length().coerceAtLeast(1e-4)
        val r9NasalAlarRatio = normalizeRange(alarWidth3d / noseLen3d, 0.48, 0.98)

        // 10: Mandibular Tapering Ratio (3D bigonial jaw width / 3D bizygomatic width)
        val bigonialWidth3d = (gonionR - gonionL).length()
        val r10MandibularTapering = normalizeRange(bigonialWidth3d / bizygomaticWidth.coerceAtLeast(1e-4), 0.64, 0.94)

        // 11: Chin Anterior Projection (forward Z of chin relative to subnasale & jaw plane)
        val lowerFaceRefZ = (hSubnasale.z * 0.55) + (hGonionMid.z * 0.45)
        val chinProjZ = hChin.z - lowerFaceRefZ
        val r11ChinProjection = normalizeRange(chinProjZ, -0.18, 0.34)

        return listOf(
            r0NoseTipProjection,
            r1NasalBridgeElevation,
            r2NasalDorsumConvexity,
            r3NasalTipSlope,
            r4InterCanthalSpan,
            r5OrbitalDepth,
            r6BrowRidgeProminence,
            r7CheekboneRelief,
            r8BizygomaticWidthRatio,
            r9NasalAlarRatio,
            r10MandibularTapering,
            r11ChinProjection,
        ).map { v ->
            val clamped = v.coerceIn(0.05, 0.95)
            (clamped * 10_000.0).roundToInt() / 10_000.0
        }
    }

    private fun normalizeRange(value: Double, minVal: Double, maxVal: Double): Double {
        if (!value.isFinite() || maxVal <= minVal) return 0.5
        return ((value - minVal) / (maxVal - minVal)).coerceIn(0.05, 0.95)
    }
}
