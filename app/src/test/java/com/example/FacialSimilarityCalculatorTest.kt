package com.example

import com.example.data.FacialAnalysisResult
import com.example.data.FacialSimilarityCalculator
import com.example.data.PlayfulPortraitProfile
import com.example.data.SosiaProfile
import com.example.data.VirtualAtlasCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FacialSimilarityCalculatorTest {

    @Test
    fun distributionAcross112VirtualProfilesIsRealisticAndNotInflated() {
        val mediterraneanMale = FacialAnalysisResult(
            faceDetected = true,
            faceShape = "Oval",
            eyeShape = "Almond",
            noseProfile = "Straight",
            jawlineType = "Defined",
            eyeColor = "Brown",
            hairColor = "Dark Brown",
            hairStyle = "Wavy",
            hairLength = "Short",
            featureVector = listOf(0.62, 0.50, 0.54, 0.42, 0.68, 0.50, 0.72, 0.58),
            landmarkCoords = List(18) { 0.5 },
        )

        val matches = FacialSimilarityCalculator.rankGlobalMatches(
            query = mediterraneanMale,
            candidates = VirtualAtlasCatalog.profiles,
            excludeUserId = "test_user",
        )

        assertEquals(112, matches.size)
        val scores = matches.map { it.similarityPercent }
        val topScore = scores.first()
        val medianScore = scores[scores.size / 2]
        val bottomScore = scores.last()
        val above95Count = scores.count { it >= 95 }

        // No 98-99% inflation across unrelated profiles; wide realistic spread
        assertTrue("Expected at most 1 profile >=95%, got $above95Count (top5=${scores.take(5)})", above95Count <= 1)
        assertTrue("Expected top score between 72 and 95, got $topScore", topScore in 72..95)
        assertTrue("Expected median score between 35 and 62, got $medianScore", medianScore in 35..62)
        assertTrue("Expected bottom score <= 40, got $bottomScore", bottomScore <= 40)
        assertTrue("Expected spread >= 40 pts, got ${topScore - bottomScore}", (topScore - bottomScore) >= 40)
    }

    @Test
    fun eyeColorAndHairTraitsSignificantlyAffectScore() {
        val baseCandidate = SosiaProfile(
            id = "cand_1",
            userId = "cand_1",
            displayName = "Test Match",
            faceShape = "Oval",
            eyeShape = "Almond",
            noseProfile = "Straight",
            jawlineType = "Defined",
            eyeColor = "Brown",
            hairColor = "Dark Brown",
            hairStyle = "Wavy",
            hairLength = "Short",
            featureVector = listOf(0.60, 0.52, 0.55, 0.45, 0.66, 0.52, 0.70, 0.60),
            landmarkCoords = List(18) { 0.5 },
        )

        val exactQuery = baseCandidate.toAnalysisResult()
        val exactScore = FacialSimilarityCalculator.scoreMatch(exactQuery, baseCandidate).similarityPercent

        val diffEyesQuery = exactQuery.copy(eyeColor = "Blue")
        val diffEyesScore = FacialSimilarityCalculator.scoreMatch(diffEyesQuery, baseCandidate).similarityPercent

        val diffHairQuery = exactQuery.copy(
            hairColor = "Blonde",
            hairStyle = "Straight",
            hairLength = "Long",
        )
        val diffHairScore = FacialSimilarityCalculator.scoreMatch(diffHairQuery, baseCandidate).similarityPercent

        val baldBlueEyesQuery = exactQuery.copy(
            eyeColor = "Blue",
            hairColor = "Bald",
            hairStyle = "Bald",
            hairLength = "Bald",
        )
        val baldBlueEyesScore = FacialSimilarityCalculator.scoreMatch(baldBlueEyesQuery, baseCandidate).similarityPercent

        assertTrue("Exact match should be very high (>=95), got $exactScore", exactScore >= 95)
        assertTrue("Different eye color should noticeably reduce score ($diffEyesScore vs $exactScore)", diffEyesScore <= exactScore - 8)
        assertTrue("Different hair color/style/length should drop score strongly ($diffHairScore vs $exactScore)", diffHairScore <= exactScore - 16)
        assertTrue("Completely different eyes & bald vs hair should drop >=30 pts ($baldBlueEyesScore vs $exactScore)", baldBlueEyesScore <= exactScore - 30)
    }

    @Test
    fun italianFallbackCanonicalizationWorksForLegacyScans() {
        assertEquals("Dark Brown", FacialSimilarityCalculator.canonicalizeEyeColor("Castano scuro"))
        assertEquals("Blue", FacialSimilarityCalculator.canonicalizeEyeColor("Azzurro ghiaccio"))
        assertEquals("Green", FacialSimilarityCalculator.canonicalizeEyeColor("Verde smeraldo"))
        assertEquals("Blonde", FacialSimilarityCalculator.canonicalizeHairColor("Biondo dorato"))
        assertEquals("Bald", FacialSimilarityCalculator.canonicalizeHairColor("Calvo"))
        assertEquals("Curly", FacialSimilarityCalculator.canonicalizeHairStyle("Ricci naturali"))
        assertEquals("Long", FacialSimilarityCalculator.canonicalizeHairLength("Capelli lunghi"))

        // Legacy query without canonical fields still pulls eye/hair color from playfulProfile
        val legacyQuery = FacialAnalysisResult(
            faceDetected = true,
            faceShape = "Ovale",
            eyeShape = "A mandorla",
            noseProfile = "Dritto",
            jawlineType = "Definita",
            featureVector = listOf(0.58, 0.56, 0.62, 0.68, 0.48, 0.64, 0.42, 0.70),
            playfulProfile = PlayfulPortraitProfile(
                eyeColor = "Castani caldi",
                hairColor = "Castano",
            ),
        )
        val giulia = VirtualAtlasCatalog.profiles.first { it.userId == "vp_mil_01" }
        val astrid = VirtualAtlasCatalog.profiles.first { it.userId == "vp_045" } // Blonde, Blue eyes
        val giuliaScore = FacialSimilarityCalculator.scoreMatch(legacyQuery, giulia).similarityPercent
        val astridScore = FacialSimilarityCalculator.scoreMatch(legacyQuery, astrid).similarityPercent

        assertTrue("Giulia ($giuliaScore) should score much higher than Astrid ($astridScore)", giuliaScore >= astridScore + 20)
    }

    @Test
    fun similarityTierThresholdsMatchSpecification() {
        assertEquals(com.example.data.SimilarityTier.HIGH, com.example.data.similarityTierFor(99))
        assertEquals(com.example.data.SimilarityTier.HIGH, com.example.data.similarityTierFor(91))
        assertEquals(com.example.data.SimilarityTier.MEDIUM, com.example.data.similarityTierFor(90))
        assertEquals(com.example.data.SimilarityTier.MEDIUM, com.example.data.similarityTierFor(82))
        assertEquals(com.example.data.SimilarityTier.MEDIUM, com.example.data.similarityTierFor(75))
        assertEquals(com.example.data.SimilarityTier.LOW, com.example.data.similarityTierFor(74))
        assertEquals(com.example.data.SimilarityTier.LOW, com.example.data.similarityTierFor(40))
    }

    @Test
    fun genderFilterSeparatesSameSexAndOppositeSexAcrossVirtualCatalog() {
        // Every virtual profile must have a valid canonical gender
        assertTrue(VirtualAtlasCatalog.profiles.all { it.gender == "Female" || it.gender == "Male" })

        val maleQuery = FacialAnalysisResult(
            faceDetected = true,
            faceShape = "Oval",
            eyeShape = "Almond",
            noseProfile = "Straight",
            jawlineType = "Defined",
            eyeColor = "Brown",
            hairColor = "Dark Brown",
            hairStyle = "Wavy",
            hairLength = "Short",
            gender = "Male",
            featureVector = listOf(0.62, 0.50, 0.54, 0.42, 0.68, 0.50, 0.72, 0.58),
            landmarkCoords = List(18) { 0.5 },
        )

        val sameSex = FacialSimilarityCalculator.rankGlobalMatches(
            query = maleQuery,
            candidates = VirtualAtlasCatalog.profiles,
            excludeUserId = "test_user",
            genderFilter = com.example.data.MatchGenderFilter.SAME_SEX,
        )
        val oppositeSex = FacialSimilarityCalculator.rankGlobalMatches(
            query = maleQuery,
            candidates = VirtualAtlasCatalog.profiles,
            excludeUserId = "test_user",
            genderFilter = com.example.data.MatchGenderFilter.OPPOSITE_SEX,
        )

        assertTrue(sameSex.isNotEmpty())
        assertTrue(oppositeSex.isNotEmpty())
        assertTrue(sameSex.all { it.profile.gender == "Male" })
        assertTrue(oppositeSex.all { it.profile.gender == "Female" })
        assertEquals(VirtualAtlasCatalog.profiles.size, sameSex.size + oppositeSex.size)

        // Legacy fallback from display name infers Male for "Michele Gobbi"
        assertEquals("Male", FacialSimilarityCalculator.inferGenderFromDisplayName("Michele Gobbi"))
        assertEquals("Female", FacialSimilarityCalculator.inferGenderFromDisplayName("Giulia Rossi"))
    }
}
