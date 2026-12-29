package com.example.data

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt

import com.example.ml.VOLUMETRIC_3D_DIM

/**
 * Calibrated multi-factor facial & appearance similarity engine.
 *
 * Combines:
 * 1. On-device MobileFaceNet 192-D identity embedding similarity (when available on both profiles).
 * 2. Rigid 3D volumetric facial ratios (12 pose- & expression-invariant skull/depth ratios from the
 *    478-point 3D face mesh: nose projection/convexity, orbital depth, malar relief, jaw taper, chin).
 * 3. Facial geometry vector similarity (weighted RMS Gaussian kernel + 0.5-centered cosine correlation)
 *    to avoid positive-orthant cosine inflation.
 * 4. Structural facial categories (face shape, eye shape, nose profile, jawline) with semantic adjacency.
 * 5. Eye color perceptual similarity & hair similarity across color, style, and length.
 * 6. A harmonic coherence factor so major discrepancies across axes realistically separate strong
 *    lookalikes from unrelated profiles.
 */
object FacialSimilarityCalculator {
    private val featureWeights = doubleArrayOf(1.35, 1.30, 1.15, 0.95, 1.25, 0.95, 1.35, 1.20)
    // Weights for the 12 rigid 3D volumetric ratios (prioritizing nose projection/bridge, orbital depth,
    // malar cheekbone relief, cranial width, and jaw taper).
    private val volumetric3dWeights = doubleArrayOf(
        1.35, // 0 Nose tip projection (Z)
        1.25, // 1 Nasal bridge elevation (Z)
        1.20, // 2 Nasal dorsum convexity
        1.00, // 3 Nasal tip slope
        1.10, // 4 Inter-canthal 3D span
        1.25, // 5 Orbital socket depth (Z)
        1.05, // 6 Brow ridge prominence (Z)
        1.30, // 7 Cheekbone anterior relief (Z)
        1.25, // 8 Bizygomatic 3D width ratio
        1.10, // 9 Nasal alar width-to-length ratio
        1.20, // 10 Mandibular tapering ratio (3D)
        1.15, // 11 Chin anterior projection (Z)
    )
    private const val RMS_SIGMA = 0.165
    private const val VOLUMETRIC_3D_RMS_SIGMA = 0.18
    private const val METRIC_BAR_SIGMA = 0.24
    private const val EMBEDDING_SIGMOID_SLOPE = 6.2
    private const val EMBEDDING_SIGMOID_MIDPOINT = 0.32

    /**
     * Blends pixel-accurate on-device MediaPipe anthropometric ratios (70%) with Gemini's
     * perceptual feature vector (30%) so both legacy profiles and modern scans stay aligned.
     */
    fun blendGeometricVectors(
        onDeviceVector8: List<Double>,
        cloudVector8: List<Double>,
    ): List<Double> {
        if (onDeviceVector8.size != 8) return cloudVector8
        if (cloudVector8.size != 8) return onDeviceVector8
        return List(8) { idx ->
            val a = onDeviceVector8[idx].coerceIn(0.05, 0.95)
            val b = cloudVector8[idx].coerceIn(0.05, 0.95)
            val blended = (a * 0.70) + (b * 0.30)
            (blended * 10_000.0).roundToInt() / 10_000.0
        }
    }

    /**
     * Computes L2-normalized cosine similarity in [-1.0, 1.0] between two on-device face embeddings,
     * returning `null` if either profile is a legacy profile without a valid embedding.
     */
    fun cosineSimilarity(
        embeddingA: List<Double>,
        embeddingB: List<Double>,
    ): Double? {
        if (embeddingA.size < 64 || embeddingA.size != embeddingB.size) return null
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in embeddingA.indices) {
            val a = embeddingA[i]
            val b = embeddingB[i]
            if (!a.isFinite() || !b.isFinite()) return null
            dot += a * b
            normA += a * a
            normB += b * b
        }
        val denom = sqrt(normA) * sqrt(normB)
        if (denom < 1e-8) return null
        return (dot / denom).coerceIn(-1.0, 1.0)
    }

    /**
     * Maps raw MobileFaceNet cosine similarity into a human-intuitive [0.05, 0.99] lookalike score.
     */
    fun calibratedEmbeddingScore(
        embeddingA: List<Double>,
        embeddingB: List<Double>,
    ): Double? {
        val cos = cosineSimilarity(embeddingA, embeddingB) ?: return null
        val clamped = cos.coerceIn(-0.2, 1.0)
        val sigmoid = 1.0 / (1.0 + exp(-EMBEDDING_SIGMOID_SLOPE * (clamped - EMBEDDING_SIGMOID_MIDPOINT)))
        return sigmoid.coerceIn(0.05, 0.99)
    }

    /**
     * Computes a calibrated `[0.08, 0.99]` similarity score between two 12-D rigid 3D volumetric
     * facial signatures using a weighted Gaussian RMS kernel blended with 0.5-centered cosine
     * correlation. Returns `null` when either profile lacks a valid 12-D 3D signature (seamless
     * backwards compatibility with legacy profiles).
     */
    fun calibratedVolumetric3dScore(
        vecA: List<Double>,
        vecB: List<Double>,
    ): Double? {
        if (vecA.size != VOLUMETRIC_3D_DIM || vecB.size != VOLUMETRIC_3D_DIM) return null
        var weightedSqDiff = 0.0
        var weightSum = 0.0
        var centeredDot = 0.0
        var centeredMagA = 0.0
        var centeredMagB = 0.0

        for (i in 0 until VOLUMETRIC_3D_DIM) {
            val rawA = vecA[i]
            val rawB = vecB[i]
            if (!rawA.isFinite() || !rawB.isFinite()) return null
            val a = rawA.coerceIn(0.0, 1.0)
            val b = rawB.coerceIn(0.0, 1.0)
            val w = volumetric3dWeights[i]
            val diff = a - b
            weightedSqDiff += (diff * diff) * w
            weightSum += w

            val ca = a - 0.5
            val cb = b - 0.5
            centeredDot += w * ca * cb
            centeredMagA += w * ca * ca
            centeredMagB += w * cb * cb
        }

        val weightedRms = sqrt(weightedSqDiff / weightSum)
        val rbfScore = exp(-((weightedRms / VOLUMETRIC_3D_RMS_SIGMA) * (weightedRms / VOLUMETRIC_3D_RMS_SIGMA)))
            .coerceIn(0.0, 1.0)
        val centeredCosineUnit = if (centeredMagA > 0.0025 && centeredMagB > 0.0025) {
            val cos = (centeredDot / (sqrt(centeredMagA) * sqrt(centeredMagB))).coerceIn(-1.0, 1.0)
            (cos + 1.0) * 0.5
        } else {
            rbfScore
        }
        return ((rbfScore * 0.74) + (centeredCosineUnit * 0.26)).coerceIn(0.08, 0.99)
    }

    val CANONICAL_FACE_SHAPES = listOf("Oval", "Round", "Square", "Heart", "Diamond", "Oblong")
    val CANONICAL_EYE_SHAPES = listOf("Almond", "Round", "Hooded", "Deep-set", "Monolid", "Upturned", "Downturned")
    val CANONICAL_NOSE_PROFILES = listOf("Straight", "Classic", "Refined", "Delicate", "Balanced", "Button", "Aquiline", "Broad")
    val CANONICAL_JAWLINE_TYPES = listOf("Tapered", "Angular", "Soft", "Square", "Defined", "Sharp", "Balanced", "Sculpted")

    val CANONICAL_EYE_COLORS = listOf("Dark Brown", "Brown", "Hazel", "Amber", "Green", "Blue", "Grey")
    val CANONICAL_HAIR_COLORS = listOf("Black", "Dark Brown", "Brown", "Light Brown", "Blonde", "Auburn", "Red", "Grey", "White", "Bald")
    val CANONICAL_HAIR_STYLES = listOf("Straight", "Wavy", "Curly", "Coily", "Buzz", "Bald")
    val CANONICAL_HAIR_LENGTHS = listOf("Bald", "Short", "Medium", "Long")
    val CANONICAL_GENDERS = listOf("Female", "Male")

    fun rankGlobalMatches(
        query: FacialAnalysisResult,
        candidates: List<SosiaProfile>,
        excludeUserId: String,
        genderFilter: MatchGenderFilter? = null,
        fallbackUserGender: String = "",
    ): List<GlobalSosiaMatch> {
        if (query.featureVector.size != 8) return emptyList()
        val effectiveUserGender = canonicalizeGender(query.gender).ifBlank {
            canonicalizeGender(fallbackUserGender)
        }
        return candidates
            .filter { candidate ->
                candidate.userId != excludeUserId &&
                    candidate.featureVector.size == 8 &&
                    (genderFilter == null || matchesGenderFilter(effectiveUserGender, candidate.gender, genderFilter))
            }
            .map { candidate -> scoreMatch(query, candidate) }
            .sortedByDescending { it.similarityPercent }
    }

    fun matchesGenderFilter(
        userGender: String,
        candidateGender: String,
        filter: MatchGenderFilter,
    ): Boolean {
        val u = canonicalizeGender(userGender)
        val c = canonicalizeGender(candidateGender)
        if (u.isEmpty() || c.isEmpty()) return true
        return when (filter) {
            MatchGenderFilter.SAME_SEX -> u == c
            MatchGenderFilter.OPPOSITE_SEX -> u != c
        }
    }

    fun scoreMatch(query: FacialAnalysisResult, candidate: SosiaProfile): GlobalSosiaMatch {
        val v1 = query.featureVector
        val v2 = candidate.featureVector

        var weightedSqDiffSum = 0.0
        var totalWeight = 0.0
        var centeredDot = 0.0
        var centeredMag1 = 0.0
        var centeredMag2 = 0.0

        val comparisons = FEATURE_METRIC_LABELS.mapIndexed { idx, label ->
            val a = v1.getOrElse(idx) { 0.5 }.coerceIn(0.0, 1.0)
            val b = v2.getOrElse(idx) { 0.5 }.coerceIn(0.0, 1.0)
            val w = featureWeights[idx]
            val delta = abs(a - b)
            weightedSqDiffSum += (delta * delta) * w
            totalWeight += w

            val ca = a - 0.5
            val cb = b - 0.5
            centeredDot += w * ca * cb
            centeredMag1 += w * ca * ca
            centeredMag2 += w * cb * cb

            val barAlignment = (exp(-((delta / METRIC_BAR_SIGMA) * (delta / METRIC_BAR_SIGMA))) * 100.0)
                .roundToInt()
                .coerceIn(5, 100)
            MetricComparison(
                metricIndex = idx,
                label = label,
                userScore = a,
                matchScore = b,
                alignmentPercent = barAlignment,
            )
        }

        val weightedRms = sqrt(weightedSqDiffSum / totalWeight)
        val rbfScore = exp(-((weightedRms / RMS_SIGMA) * (weightedRms / RMS_SIGMA))).coerceIn(0.0, 1.0)
        val centeredCosineUnit = if (centeredMag1 > 0.0025 && centeredMag2 > 0.0025) {
            val cos = (centeredDot / (sqrt(centeredMag1) * sqrt(centeredMag2))).coerceIn(-1.0, 1.0)
            (cos + 1.0) * 0.5
        } else {
            rbfScore
        }
        val vectorScore = ((rbfScore * 0.72) + (centeredCosineUnit * 0.28)).coerceIn(0.0, 1.0)

        // Structural categories (face shape, eye shape, nose profile, jawline)
        val qFace = canonicalizeFaceShape(query.faceShape)
        val cFace = canonicalizeFaceShape(candidate.faceShape)
        val qEyeShape = canonicalizeEyeShape(query.eyeShape)
        val cEyeShape = canonicalizeEyeShape(candidate.eyeShape)
        val qNose = canonicalizeNoseProfile(query.noseProfile)
        val cNose = canonicalizeNoseProfile(candidate.noseProfile)
        val qJaw = canonicalizeJawlineType(query.jawlineType)
        val cJaw = canonicalizeJawlineType(candidate.jawlineType)

        val faceShapeSim = scoreFaceShape(qFace, cFace)
        val eyeShapeSim = scoreEyeShape(qEyeShape, cEyeShape)
        val noseSim = scoreNoseProfile(qNose, cNose)
        val jawSim = scoreJawlineType(qJaw, cJaw)

        val categoricalScore = (
            faceShapeSim * 0.32 +
                eyeShapeSim * 0.28 +
                noseSim * 0.18 +
                jawSim * 0.22
            ).coerceIn(0.0, 1.0)

        val baseStructureScore = (vectorScore * 0.65 + categoricalScore * 0.35).coerceIn(0.0, 1.0)
        val volumetric3dScore = calibratedVolumetric3dScore(
            query.volumetric3dVector,
            candidate.volumetric3dVector,
        )
        val structureScore = if (volumetric3dScore != null) {
            ((baseStructureScore * 0.62) + (volumetric3dScore * 0.38)).coerceIn(0.0, 1.0)
        } else {
            baseStructureScore
        }

        // Appearance traits (eye color + hair color, style/form, length)
        val qEyeColor = canonicalizeEyeColor(query.eyeColor.ifBlank { query.playfulProfile?.eyeColor.orEmpty() })
        val cEyeColor = canonicalizeEyeColor(candidate.eyeColor)

        val qHairColor = canonicalizeHairColor(query.hairColor.ifBlank { query.playfulProfile?.hairColor.orEmpty() })
        val cHairColor = canonicalizeHairColor(candidate.hairColor)

        val qHairStyle = canonicalizeHairStyle(
            raw = query.hairStyle,
            fallbackColor = qHairColor,
        )
        val cHairStyle = canonicalizeHairStyle(
            raw = candidate.hairStyle,
            fallbackColor = cHairColor,
        )

        val qHairLength = canonicalizeHairLength(
            raw = query.hairLength,
            fallbackColor = qHairColor,
            fallbackStyle = qHairStyle,
        )
        val cHairLength = canonicalizeHairLength(
            raw = candidate.hairLength,
            fallbackColor = cHairColor,
            fallbackStyle = cHairStyle,
        )

        var appearanceWeightedSum = 0.0
        var appearanceWeightTotal = 0.0

        val eyeColorSim = if (qEyeColor.isNotEmpty() && cEyeColor.isNotEmpty()) {
            scoreEyeColor(qEyeColor, cEyeColor).also {
                appearanceWeightedSum += it * 0.33
                appearanceWeightTotal += 0.33
            }
        } else {
            null
        }

        val hairColorSim = if (qHairColor.isNotEmpty() && cHairColor.isNotEmpty()) {
            scoreHairColor(qHairColor, cHairColor).also {
                appearanceWeightedSum += it * 0.31
                appearanceWeightTotal += 0.31
            }
        } else {
            null
        }

        val hairStyleSim = if (qHairStyle.isNotEmpty() && cHairStyle.isNotEmpty()) {
            scoreHairStyle(qHairStyle, cHairStyle).also {
                appearanceWeightedSum += it * 0.18
                appearanceWeightTotal += 0.18
            }
        } else {
            null
        }

        val hairLengthSim = if (qHairLength.isNotEmpty() && cHairLength.isNotEmpty()) {
            scoreHairLength(qHairLength, cHairLength).also {
                appearanceWeightedSum += it * 0.18
                appearanceWeightTotal += 0.18
            }
        } else {
            null
        }

        val legacyFinalRaw = if (appearanceWeightTotal > 0.0) {
            val appearanceScore = (appearanceWeightedSum / appearanceWeightTotal).coerceIn(0.0, 1.0)
            // Scale appearance influence smoothly by coverage (full 0.38 weight when eye+hair all present)
            val appearanceWeight = 0.38 * appearanceWeightTotal.coerceIn(0.0, 1.0)
            val structureWeight = 1.0 - appearanceWeight
            val linear = (structureScore * structureWeight) + (appearanceScore * appearanceWeight)
            // Harmonic coherence: penalize severe structure-vs-appearance contradictions
            val harmonic = sqrt((structureScore * appearanceScore).coerceIn(0.0, 1.0))
            val blended = (linear * 0.84) + (harmonic * 0.16)
            // Slight calibration curve so 97-99% requires extraordinary multi-axis alignment
            val calibrated = blended * 0.985
            if (appearanceWeightTotal < 0.75) {
                // Incomplete legacy profile cannot artificially beat verified full-trait matches
                calibrated.coerceAtMost(0.84)
            } else {
                calibrated
            }
        } else {
            // Pure geometry fallback for legacy profiles lacking appearance metadata
            (structureScore * 0.88).coerceAtMost(0.84)
        }

        val embeddingScore = calibratedEmbeddingScore(query.faceEmbedding, candidate.faceEmbedding)
        val finalRaw = if (embeddingScore != null) {
            val visualContext = if (appearanceWeightTotal > 0.0) {
                val appearanceScore = (appearanceWeightedSum / appearanceWeightTotal).coerceIn(0.0, 1.0)
                (structureScore * 0.45) + (appearanceScore * 0.55)
            } else {
                structureScore
            }
            if (volumetric3dScore != null) {
                val linearHybrid = (embeddingScore * 0.58) + (volumetric3dScore * 0.17) + (visualContext * 0.25)
                val structuralAnchor = (volumetric3dScore * 0.50) + (visualContext * 0.50)
                val harmonicHybrid = sqrt((embeddingScore * structuralAnchor).coerceIn(0.0, 1.0))
                ((linearHybrid * 0.86) + (harmonicHybrid * 0.14)).coerceIn(0.08, 0.99)
            } else {
                val linearHybrid = (embeddingScore * 0.68) + (visualContext * 0.32)
                val harmonicHybrid = sqrt((embeddingScore * visualContext).coerceIn(0.0, 1.0))
                ((linearHybrid * 0.86) + (harmonicHybrid * 0.14)).coerceIn(0.08, 0.99)
            }
        } else {
            // Seamless backward compatibility when either profile lacks an on-device embedding
            legacyFinalRaw
        }

        val percent = (finalRaw * 100.0).roundToInt().coerceIn(8, 99)
        val volumetric3dPercent = volumetric3dScore?.let { (it * 100.0).roundToInt().coerceIn(8, 99) }

        val sharedTraits = buildList {
            if (volumetric3dScore != null && volumetric3dScore >= 0.84) {
                add("3D facial depth")
            }
            if (eyeColorSim != null && eyeColorSim >= 0.95) {
                add("$cEyeColor eyes")
            }
            if (hairColorSim != null && hairColorSim >= 0.95) {
                add(if (cHairColor == "Bald") "Bald look" else "$cHairColor hair")
            }
            if (hairStyleSim != null && hairStyleSim >= 0.95 && cHairStyle != "Bald") {
                add("$cHairStyle hair")
            }
            if (hairLengthSim != null && hairLengthSim >= 0.95 && cHairLength != "Bald") {
                add("$cHairLength length")
            }
            if (qFace.isNotEmpty() && qFace == cFace) {
                add("$cFace face")
            }
            if (qEyeShape.isNotEmpty() && qEyeShape == cEyeShape) {
                add("$cEyeShape eyes")
            }
            if (qJaw.isNotEmpty() && qJaw == cJaw && size < 5) {
                add("$cJaw jawline")
            }
            if (qNose.isNotEmpty() && qNose == cNose && size < 5) {
                add("$cNose nose")
            }
            val normalizedQueryTraits = query.distinctiveTraits.map { it.lowercase() }.toSet()
            candidate.distinctiveTraits.forEach { trait ->
                if (trait.lowercase() in normalizedQueryTraits && size < 6) {
                    add(trait)
                }
            }
        }.distinct().take(5)

        return GlobalSosiaMatch(
            profile = candidate,
            similarityPercent = percent,
            sharedTraits = sharedTraits.ifEmpty {
                comparisons.sortedByDescending { it.alignmentPercent }.take(2).map { "Aligned ${it.label.lowercase()}" }
            },
            metricComparisons = comparisons,
            volumetric3dSimilarityPercent = volumetric3dPercent,
        )
    }

    // --- Canonicalizers (handle English + Italian/European free-text gracefully) ---

    fun canonicalizeFaceShape(raw: String): String {
        val t = raw.trim().lowercase()
        if (t.isEmpty()) return ""
        return when {
            "oblong" in t || "allung" in t || "rettang" in t || "long" in t -> "Oblong"
            "diamond" in t || "diamant" in t || "rombo" in t -> "Diamond"
            "heart" in t || "cuor" in t || "triang" in t -> "Heart"
            "square" in t || "quadr" in t || "squadr" in t -> "Square"
            "round" in t || "tond" in t || "rotond" in t -> "Round"
            "oval" in t -> "Oval"
            else -> raw.trim()
        }
    }

    fun canonicalizeEyeShape(raw: String): String {
        val t = raw.trim().lowercase()
        if (t.isEmpty()) return ""
        return when {
            "almond" in t || "mandorl" in t -> "Almond"
            "deep" in t || "incav" in t || "infoss" in t -> "Deep-set"
            "hood" in t || "incapp" in t || "palpebra cad" in t -> "Hooded"
            "monolid" in t || "oriental" in t || "epicant" in t -> "Monolid"
            "upturn" in t || "all'ins" in t || "sollev" in t -> "Upturned"
            "downturn" in t || "all'ingi" in t || "spiov" in t -> "Downturned"
            "round" in t || "tond" in t || "rotond" in t || "grand" in t -> "Round"
            else -> raw.trim()
        }
    }

    fun canonicalizeNoseProfile(raw: String): String {
        val t = raw.trim().lowercase()
        if (t.isEmpty()) return ""
        return when {
            "aquil" in t || "romano" in t || "hook" in t -> "Aquiline"
            "button" in t || "all'ins" in t || "piccol" in t -> "Button"
            "delicat" in t || "sottil" in t -> "Delicate"
            "refin" in t || "affin" in t || "fine" in t -> "Refined"
            "broad" in t || "larg" in t || "ampio" in t -> "Broad"
            "classic" in t -> "Classic"
            "balanc" in t || "equilibr" in t || "armon" in t -> "Balanced"
            "straight" in t || "dritt" in t || "regolar" in t -> "Straight"
            else -> raw.trim()
        }
    }

    fun canonicalizeJawlineType(raw: String): String {
        val t = raw.trim().lowercase()
        if (t.isEmpty()) return ""
        return when {
            "sharp" in t || "affil" in t || "marc" in t -> "Sharp"
            "sculpt" in t || "scolp" in t -> "Sculpted"
            "angular" in t || "angol" in t -> "Angular"
            "square" in t || "quadr" in t || "squadr" in t -> "Square"
            "defin" in t || "forte" in t || "strong" in t -> "Defined"
            "taper" in t || "affusol" in t || "sfilat" in t -> "Tapered"
            "soft" in t || "morbid" in t || "dolc" in t -> "Soft"
            "balanc" in t || "equilibr" in t -> "Balanced"
            else -> raw.trim()
        }
    }

    fun canonicalizeEyeColor(raw: String): String {
        val t = raw.trim().lowercase()
        if (t.isEmpty()) return ""
        return when {
            "dark brown" in t || "castano scur" in t || "marron" in t && "scur" in t || "neri" in t || "black" in t || "espresso" in t || "ebony" in t -> "Dark Brown"
            "hazel" in t || "nocciol" in t || "avellana" in t || "noisette" in t -> "Hazel"
            "amber" in t || "ambr" in t || "miele" in t || "honey" in t || "dorat" in t -> "Amber"
            "green" in t || "verd" in t || "smerald" in t || "emerald" in t || "oliv" in t -> "Green"
            "grey" in t || "gray" in t || "grig" in t || "silver" in t || "argent" in t -> "Grey"
            "blue" in t || "blu" in t || "azzurr" in t || "celest" in t || "ghiacc" in t || "ice" in t -> "Blue"
            "brown" in t || "castan" in t || "marron" in t || "cioccolat" in t || "caffe" in t || "caffè" in t -> "Brown"
            else -> ""
        }
    }

    fun canonicalizeHairColor(raw: String): String {
        val t = raw.trim().lowercase()
        if (t.isEmpty()) return ""
        return when {
            "bald" in t || "calv" in t || "rasat" in t && "zero" in t || "pelat" in t || "senza capell" in t -> "Bald"
            "white" in t || "bianc" in t || "canut" in t || "platinum" in t && "silver" in t -> "White"
            "grey" in t || "gray" in t || "grig" in t || "brizzol" in t || "sale e pepe" in t || "salt and pepper" in t || "silver" in t || "argent" in t -> "Grey"
            "auburn" in t || "ramat" in t || "mogano" in t || "tizian" in t || "castano ross" in t -> "Auburn"
            "red" in t || "ross" in t || "ginger" in t || "copper" in t || "rame" in t -> "Red"
            "blond" in t || "biond" in t || "dorat" in t || "platino" in t -> "Blonde"
            "light brown" in t || "castano chiar" in t || "miele" in t || "caramell" in t -> "Light Brown"
            "dark brown" in t || "castano scur" in t || "moro" in t || "mora" in t || "espresso" in t || "brunett" in t -> "Dark Brown"
            "black" in t || "ner" in t || "corvin" in t || "jet" in t || "ebano" in t -> "Black"
            "brown" in t || "castan" in t || "marron" in t || "nocciol" in t || "cioccolat" in t -> "Brown"
            else -> ""
        }
    }

    fun canonicalizeHairStyle(raw: String, fallbackColor: String = ""): String {
        val t = raw.trim().lowercase()
        if (t.isEmpty()) return if (fallbackColor == "Bald") "Bald" else ""
        return when {
            "bald" in t || "calv" in t || "pelat" in t -> "Bald"
            "buzz" in t || "rasat" in t || "shaved" in t || "crew" in t -> "Buzz"
            "coil" in t || "afro" in t || "kink" in t || "trecce" in t || "braid" in t || "dread" in t -> "Coily"
            "curl" in t || "ricc" in t || "boccol" in t -> "Curly"
            "wav" in t || "moss" in t || "ondul" in t -> "Wavy"
            "straight" in t || "lisc" in t || "sleek" in t || "spiky" in t -> "Straight"
            else -> ""
        }
    }

    fun canonicalizeHairLength(raw: String, fallbackColor: String = "", fallbackStyle: String = ""): String {
        val t = raw.trim().lowercase()
        if (t.isEmpty()) return if (fallbackColor == "Bald" || fallbackStyle == "Bald") "Bald" else ""
        return when {
            "bald" in t || "calv" in t || "none" in t -> "Bald"
            "short" in t || "cort" in t || "buzz" in t || "pixie" in t || "rasat" in t -> "Short"
            "medium" in t || "med" in t || "spall" in t || "shoulder" in t || "bob" in t || "caschett" in t -> "Medium"
            "long" in t || "lung" in t -> "Long"
            else -> ""
        }
    }

    fun canonicalizeGender(raw: String): String {
        val t = raw.trim().lowercase()
        if (t.isEmpty()) return ""
        return when {
            t == "f" || "female" in t || "woman" in t || "femmin" in t || "donna" in t || "mujer" in t || "femme" in t -> "Female"
            t == "m" || "male" in t || "man" in t || "masch" in t || "uomo" in t || "hombre" in t || "homme" in t -> "Male"
            else -> ""
        }
    }

    private val knownMaleFirstNames = setOf(
        "michele", "marco", "luca", "matteo", "alessandro", "andrea", "francesco", "lorenzo",
        "davide", "simone", "giuseppe", "antonio", "giovanni", "roberto", "stefano", "paolo",
        "federico", "daniele", "gabriele", "emanuele", "raffaele", "samuele", "nicola", "mattia",
        "giorgio", "filippo", "riccardo", "tommaso", "edoardo", "jacopo", "pietro", "alberto",
        "fabio", "claudio", "massimo", "maurizio", "enrico", "carlo", "luigi", "sergio",
        "salvatore", "vincenzo", "micheal", "michael", "david", "james", "john", "robert",
        "william", "thomas", "daniel", "paul", "mark", "chris", "christopher", "andrew",
        "kevin", "brian", "george", "edward", "lucas", "oliver", "liam", "noah", "ethan",
        "diego", "carlos", "miguel", "jose", "juan", "pablo", "mateo", "santiago", "martin",
        "pierre", "jean", "louis", "henri", "baptiste", "theo", "hans", "lukas", "jonas",
        "stefan", "henrik", "mikkel", "kenji", "hiroshi", "omar", "karim", "arjun", "rohan",
        "jack", "scott", "nathan", "marcus", "derrick", "bruno", "rafael", "jorge", "andres",
        "gabriel", "nikos", "kostas", "piotr", "mehmet", "jeroen", "callum",
    )

    private val knownFemaleFirstNames = setOf(
        "giulia", "elena", "sofia", "chiara", "sara", "laura", "francesca", "anna", "maria",
        "martina", "alice", "beatrice", "giorgia", "valentina", "federica", "silvia", "roberta",
        "paola", "monica", "claudia", "alessandra", "ilaria", "serena", "veronica", "camilla",
        "emma", "olivia", "ava", "isabella", "mia", "charlotte", "amelia", "harper", "evelyn",
        "abigail", "emily", "elizabeth", "claire", "rachel", "grace", "hannah", "chloe",
        "camille", "amelie", "marie", "lucie", "clara", "ines", "marta", "carmen", "paula",
        "lucia", "valeria", "camila", "mariana", "daniela", "beatriz", "larissa", "florencia",
        "rosa", "astrid", "freja", "sanna", "katrin", "zuzana", "siobhan", "niamh", "nadia",
        "priya", "ananya", "meera", "yasmine", "maya", "simone", "yuki", "linh", "aisyah",
        "siti", "thandi", "lin",
    )

    fun inferGenderFromDisplayName(displayName: String): String {
        val firstName = displayName
            .trim()
            .split(" ", ".", "_", "-")
            .firstOrNull { it.isNotBlank() }
            ?.lowercase()
            .orEmpty()
        if (firstName.length < 2) return ""
        if (firstName in knownMaleFirstNames) return "Male"
        if (firstName in knownFemaleFirstNames) return "Female"
        return when {
            firstName.endsWith("o") && firstName.length >= 4 -> "Male"
            firstName.endsWith("a") && firstName.length >= 4 -> "Female"
            else -> ""
        }
    }

    // --- Perceptual & Structural Similarity Matrices ---

    private fun pairKey(a: String, b: String): Pair<String, String> =
        if (a <= b) a to b else b to a

    private fun scoreFaceShape(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.45
        if (a == b) return 1.0
        val adjacent = setOf(
            pairKey("Oval", "Heart"),
            pairKey("Oval", "Oblong"),
            pairKey("Oval", "Diamond"),
            pairKey("Oval", "Round"),
            pairKey("Square", "Oblong"),
            pairKey("Square", "Diamond"),
            pairKey("Heart", "Diamond"),
            pairKey("Round", "Heart"),
        )
        return if (pairKey(a, b) in adjacent) 0.45 else 0.08
    }

    private fun scoreEyeShape(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.45
        if (a == b) return 1.0
        val adjacent = setOf(
            pairKey("Almond", "Upturned"),
            pairKey("Almond", "Monolid"),
            pairKey("Almond", "Round"),
            pairKey("Almond", "Deep-set"),
            pairKey("Deep-set", "Hooded"),
            pairKey("Downturned", "Hooded"),
            pairKey("Downturned", "Deep-set"),
            pairKey("Monolid", "Hooded"),
        )
        return if (pairKey(a, b) in adjacent) 0.45 else 0.08
    }

    private fun scoreNoseProfile(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.45
        if (a == b) return 1.0
        val adjacent = setOf(
            pairKey("Straight", "Classic"),
            pairKey("Straight", "Refined"),
            pairKey("Straight", "Balanced"),
            pairKey("Refined", "Delicate"),
            pairKey("Refined", "Balanced"),
            pairKey("Button", "Delicate"),
            pairKey("Classic", "Balanced"),
            pairKey("Classic", "Aquiline"),
            pairKey("Broad", "Balanced"),
        )
        return if (pairKey(a, b) in adjacent) 0.50 else 0.10
    }

    private fun scoreJawlineType(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.45
        if (a == b) return 1.0
        val adjacent = setOf(
            pairKey("Sharp", "Angular"),
            pairKey("Sharp", "Defined"),
            pairKey("Sharp", "Sculpted"),
            pairKey("Angular", "Defined"),
            pairKey("Angular", "Square"),
            pairKey("Defined", "Square"),
            pairKey("Defined", "Sculpted"),
            pairKey("Defined", "Balanced"),
            pairKey("Tapered", "Soft"),
            pairKey("Tapered", "Balanced"),
            pairKey("Soft", "Balanced"),
        )
        return if (pairKey(a, b) in adjacent) 0.50 else 0.08
    }

    private val eyeColorTable: Map<Pair<String, String>, Double> = mapOf(
        pairKey("Dark Brown", "Brown") to 0.78,
        pairKey("Dark Brown", "Hazel") to 0.38,
        pairKey("Dark Brown", "Amber") to 0.34,
        pairKey("Dark Brown", "Green") to 0.08,
        pairKey("Dark Brown", "Blue") to 0.04,
        pairKey("Dark Brown", "Grey") to 0.05,
        pairKey("Brown", "Hazel") to 0.60,
        pairKey("Brown", "Amber") to 0.55,
        pairKey("Brown", "Green") to 0.16,
        pairKey("Brown", "Blue") to 0.07,
        pairKey("Brown", "Grey") to 0.08,
        pairKey("Hazel", "Amber") to 0.72,
        pairKey("Hazel", "Green") to 0.62,
        pairKey("Hazel", "Blue") to 0.25,
        pairKey("Hazel", "Grey") to 0.30,
        pairKey("Amber", "Green") to 0.35,
        pairKey("Amber", "Blue") to 0.10,
        pairKey("Amber", "Grey") to 0.12,
        pairKey("Green", "Blue") to 0.50,
        pairKey("Green", "Grey") to 0.56,
        pairKey("Blue", "Grey") to 0.76,
    )

    private fun scoreEyeColor(a: String, b: String): Double {
        if (a == b) return 1.0
        return eyeColorTable[pairKey(a, b)] ?: 0.15
    }

    private val hairColorTable: Map<Pair<String, String>, Double> = mapOf(
        pairKey("Black", "Dark Brown") to 0.78,
        pairKey("Black", "Brown") to 0.42,
        pairKey("Black", "Light Brown") to 0.15,
        pairKey("Black", "Blonde") to 0.04,
        pairKey("Black", "Auburn") to 0.18,
        pairKey("Black", "Red") to 0.05,
        pairKey("Black", "Grey") to 0.22,
        pairKey("Black", "White") to 0.06,
        pairKey("Dark Brown", "Brown") to 0.76,
        pairKey("Dark Brown", "Light Brown") to 0.40,
        pairKey("Dark Brown", "Blonde") to 0.08,
        pairKey("Dark Brown", "Auburn") to 0.52,
        pairKey("Dark Brown", "Red") to 0.16,
        pairKey("Dark Brown", "Grey") to 0.24,
        pairKey("Dark Brown", "White") to 0.08,
        pairKey("Brown", "Light Brown") to 0.72,
        pairKey("Brown", "Blonde") to 0.22,
        pairKey("Brown", "Auburn") to 0.60,
        pairKey("Brown", "Red") to 0.28,
        pairKey("Brown", "Grey") to 0.22,
        pairKey("Brown", "White") to 0.08,
        pairKey("Light Brown", "Blonde") to 0.62,
        pairKey("Light Brown", "Auburn") to 0.46,
        pairKey("Light Brown", "Red") to 0.34,
        pairKey("Light Brown", "Grey") to 0.28,
        pairKey("Light Brown", "White") to 0.14,
        pairKey("Blonde", "Auburn") to 0.26,
        pairKey("Blonde", "Red") to 0.34,
        pairKey("Blonde", "Grey") to 0.32,
        pairKey("Blonde", "White") to 0.42,
        pairKey("Auburn", "Red") to 0.76,
        pairKey("Auburn", "Grey") to 0.12,
        pairKey("Auburn", "White") to 0.06,
        pairKey("Red", "Grey") to 0.10,
        pairKey("Red", "White") to 0.06,
        pairKey("Grey", "White") to 0.80,
    )

    private fun scoreHairColor(a: String, b: String): Double {
        if (a == b) return 1.0
        if (a == "Bald" || b == "Bald") return 0.02
        return hairColorTable[pairKey(a, b)] ?: 0.12
    }

    private val hairStyleTable: Map<Pair<String, String>, Double> = mapOf(
        pairKey("Straight", "Wavy") to 0.62,
        pairKey("Straight", "Curly") to 0.20,
        pairKey("Straight", "Coily") to 0.06,
        pairKey("Straight", "Buzz") to 0.30,
        pairKey("Wavy", "Curly") to 0.64,
        pairKey("Wavy", "Coily") to 0.24,
        pairKey("Wavy", "Buzz") to 0.26,
        pairKey("Curly", "Coily") to 0.68,
        pairKey("Curly", "Buzz") to 0.22,
        pairKey("Coily", "Buzz") to 0.32,
        pairKey("Buzz", "Bald") to 0.52,
    )

    private fun scoreHairStyle(a: String, b: String): Double {
        if (a == b) return 1.0
        if (a == "Bald" || b == "Bald") {
            return hairStyleTable[pairKey(a, b)] ?: 0.02
        }
        return hairStyleTable[pairKey(a, b)] ?: 0.15
    }

    private val hairLengthTable: Map<Pair<String, String>, Double> = mapOf(
        pairKey("Bald", "Short") to 0.28,
        pairKey("Bald", "Medium") to 0.05,
        pairKey("Bald", "Long") to 0.00,
        pairKey("Short", "Medium") to 0.50,
        pairKey("Short", "Long") to 0.12,
        pairKey("Medium", "Long") to 0.58,
    )

    private fun scoreHairLength(a: String, b: String): Double {
        if (a == b) return 1.0
        return hairLengthTable[pairKey(a, b)] ?: 0.15
    }
}
