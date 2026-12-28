package com.example

import com.example.data.FacialAnalysisResult
import com.example.data.FacialSimilarityCalculator
import com.example.data.SosiaProfile
import com.example.data.VirtualAtlasCatalog
import com.example.ml.FACE_EMBEDDING_DIM
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class FacialSimilarityHybridTest {

    private fun unitEmbedding(seed: Double): List<Double> {
        val raw = List(FACE_EMBEDDING_DIM) { idx -> sin((idx + 1) * seed) + cos((idx + 2) * seed * 0.5) }
        val norm = sqrt(raw.sumOf { it * it })
        return raw.map { it / norm }
    }

    private fun sampleAnalysis(embedding: List<Double> = emptyList()) = FacialAnalysisResult(
        faceDetected = true,
        archetypeTitle = "Classic Oval",
        landmarkSummary = "Balanced proportions",
        faceShape = "Oval",
        eyeShape = "Almond",
        noseProfile = "Straight",
        jawlineType = "Tapered",
        eyeColor = "Brown",
        hairColor = "Dark Brown",
        hairStyle = "Wavy",
        hairLength = "Medium",
        gender = "Female",
        distinctiveTraits = listOf("Almond eyes", "Balanced brow arch"),
        featureVector = listOf(0.55, 0.52, 0.58, 0.60, 0.50, 0.56, 0.48, 0.62),
        landmarkCoords = List(18) { 0.5 },
        faceEmbedding = embedding,
    )

    private fun sampleCandidate(
        id: String = "cand_1",
        embedding: List<Double> = emptyList(),
    ) = SosiaProfile(
        id = id,
        userId = id,
        displayName = "Sofia R.",
        city = "Milan",
        country = "Italy",
        visibility = "public",
        archetypeTitle = "Classic Oval",
        landmarkSummary = "Balanced proportions",
        faceShape = "Oval",
        eyeShape = "Almond",
        noseProfile = "Straight",
        jawlineType = "Tapered",
        eyeColor = "Brown",
        hairColor = "Dark Brown",
        hairStyle = "Wavy",
        hairLength = "Medium",
        gender = "Female",
        distinctiveTraits = listOf("Almond eyes", "Balanced brow arch"),
        featureVector = listOf(0.55, 0.52, 0.58, 0.60, 0.50, 0.56, 0.48, 0.62),
        landmarkCoords = List(18) { 0.5 },
        faceEmbedding = embedding,
    )

    @Test
    fun `identical 192-D embeddings score very high and beat dissimilar embeddings`() {
        val embA = unitEmbedding(1.37)
        val embB = embA.map { -it } // Opposite vector (cos = -1.0)

        val matchSame = FacialSimilarityCalculator.scoreMatch(
            query = sampleAnalysis(embedding = embA),
            candidate = sampleCandidate(id = "twin", embedding = embA),
        )
        val matchDifferent = FacialSimilarityCalculator.scoreMatch(
            query = sampleAnalysis(embedding = embA),
            candidate = sampleCandidate(id = "diff", embedding = embB),
        )

        assertTrue("Identical embedding should score >= 92%, got ${matchSame.similarityPercent}", matchSame.similarityPercent >= 92)
        assertTrue(
            "Opposite embedding should score <= 45% even with identical hair/eye labels, got ${matchDifferent.similarityPercent}",
            matchDifferent.similarityPercent <= 45,
        )
    }

    @Test
    fun `legacy profiles without faceEmbedding fall back seamlessly to legacy scoring`() {
        val emb = unitEmbedding(2.1)
        val queryWithEmbedding = sampleAnalysis(embedding = emb)
        val queryLegacy = sampleAnalysis(embedding = emptyList())
        val candidateLegacy = sampleCandidate(id = "legacy_user", embedding = emptyList())

        val scoreHybridVsLegacy = FacialSimilarityCalculator.scoreMatch(queryWithEmbedding, candidateLegacy)
        val scoreLegacyVsLegacy = FacialSimilarityCalculator.scoreMatch(queryLegacy, candidateLegacy)

        assertEquals(scoreLegacyVsLegacy.similarityPercent, scoreHybridVsLegacy.similarityPercent)
        assertNull(FacialSimilarityCalculator.cosineSimilarity(emb, emptyList()))
    }

    @Test
    fun `blendGeometricVectors weights on-device geometry 70 percent and cloud 30 percent`() {
        val onDevice = List(8) { 0.80 }
        val cloud = List(8) { 0.40 }
        val blended = FacialSimilarityCalculator.blendGeometricVectors(onDevice, cloud)

        assertEquals(8, blended.size)
        blended.forEach { value ->
            assertEquals(0.68, value, 0.001)
        }
    }

    @Test
    fun `all virtual atlas profiles have valid bundled portrait drawables`() {
        assertTrue(VirtualAtlasCatalog.profiles.size >= 100)
        VirtualAtlasCatalog.profiles.forEach { profile ->
            val drawableRes = VirtualAtlasCatalog.resolveDrawableRes(profile.avatarUrl)
            assertNotNull("Missing drawable for ${profile.userId}", drawableRes)
        }
    }
}
