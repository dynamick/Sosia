package com.example.data

import androidx.annotation.Keep
import androidx.annotation.StringRes
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

val FEATURE_METRIC_LABELS = listOf(
    "Face Proportions",
    "Eye Spacing",
    "Eye Tilt",
    "Brow Arch",
    "Nose Bridge",
    "Lip Fullness",
    "Jawline Contour",
    "Cheekbone Lift",
)

@StringRes
val FEATURE_METRIC_LABEL_RES = listOf(
    R.string.metric_face_proportions,
    R.string.metric_eye_spacing,
    R.string.metric_eye_tilt,
    R.string.metric_brow_arch,
    R.string.metric_nose_bridge,
    R.string.metric_lip_fullness,
    R.string.metric_jawline_contour,
    R.string.metric_cheekbone_lift,
)

val LANDMARK_NODE_LABELS = listOf(
    "Left Eye",
    "Right Eye",
    "Nose Tip",
    "Mouth Left",
    "Mouth Right",
    "Chin",
    "Left Cheek",
    "Right Cheek",
    "Forehead",
)

data class FacialLandmarkPoint(
    val label: String,
    val x: Float,
    val y: Float,
)

data class PlayfulPortraitProfile(
    val estimatedAgeRange: String = "",
    val hairColor: String = "",
    val eyeColor: String = "",
    val skinTone: String = "",
    val beautyIndex: Int = 84,
    val beautyVerdict: String = "",
    val distinctiveMarks: List<String> = emptyList(),
    val personalityHypothesis: String = "",
    val lifestyleGuess: String = "",
    val estimatedProfession: String = "",
    val professionRationale: String = "",
)

data class FacialAnalysisResult(
    val faceDetected: Boolean,
    val noFaceReason: String? = null,
    val archetypeTitle: String = "",
    val landmarkSummary: String = "",
    val faceShape: String = "",
    val eyeShape: String = "",
    val noseProfile: String = "",
    val jawlineType: String = "",
    val eyeColor: String = "",
    val hairColor: String = "",
    val hairStyle: String = "",
    val hairLength: String = "",
    val gender: String = "",
    val distinctiveTraits: List<String> = emptyList(),
    val featureVector: List<Double> = emptyList(),
    val landmarkCoords: List<Double> = emptyList(),
    val volumetric3dVector: List<Double> = emptyList(),
    val faceEmbedding: List<Double> = emptyList(),
    val playfulProfile: PlayfulPortraitProfile? = null,
) {
    fun landmarkPoints(): List<FacialLandmarkPoint> {
        if (landmarkCoords.size < 18) return emptyList()
        return LANDMARK_NODE_LABELS.mapIndexed { index, label ->
            FacialLandmarkPoint(
                label = label,
                x = landmarkCoords[index * 2].toFloat().coerceIn(0.05f, 0.95f),
                y = landmarkCoords[index * 2 + 1].toFloat().coerceIn(0.05f, 0.95f),
            )
        }
    }
}

data class DualComparisonResult(
    val bothFacesDetected: Boolean,
    val similarityPercent: Int,
    val verdictTitle: String,
    val explanation: String,
    val sharedLandmarks: List<String>,
    val keyDifferences: List<String>,
)

data class MetricComparison(
    val metricIndex: Int,
    val label: String,
    val userScore: Double,
    val matchScore: Double,
    val alignmentPercent: Int,
)

enum class SimilarityTier(@StringRes val labelRes: Int) {
    HIGH(R.string.match_tier_high),
    MEDIUM(R.string.match_tier_medium),
    LOW(R.string.match_tier_low),
}

fun similarityTierFor(percent: Int): SimilarityTier = when {
    percent > 90 -> SimilarityTier.HIGH
    percent >= 75 -> SimilarityTier.MEDIUM
    else -> SimilarityTier.LOW
}

enum class MatchGenderFilter {
    SAME_SEX,
    OPPOSITE_SEX,
}

data class GlobalSosiaMatch(
    val profile: SosiaProfile,
    val similarityPercent: Int,
    val sharedTraits: List<String>,
    val metricComparisons: List<MetricComparison>,
    val volumetric3dSimilarityPercent: Int? = null,
) {
    val similarityTier: SimilarityTier
        get() = similarityTierFor(similarityPercent)
}

data class WorldCityPreset(
    val city: String,
    val country: String,
    val latitude: Double,
    val longitude: Double,
) {
    val label: String get() = "$city, $country"
}

val WORLD_CITY_PRESETS = listOf(
    WorldCityPreset("Milan", "Italy", 45.4642, 9.1900),
    WorldCityPreset("Rome", "Italy", 41.9028, 12.4964),
    WorldCityPreset("London", "United Kingdom", 51.5074, -0.1278),
    WorldCityPreset("Paris", "France", 48.8566, 2.3522),
    WorldCityPreset("Madrid", "Spain", 40.4168, -3.7038),
    WorldCityPreset("Berlin", "Germany", 52.5200, 13.4050),
    WorldCityPreset("New York", "United States", 40.7128, -74.0060),
    WorldCityPreset("San Francisco", "United States", 37.7749, -122.4194),
    WorldCityPreset("Toronto", "Canada", 43.6532, -79.3832),
    WorldCityPreset("Sao Paulo", "Brazil", -23.5505, -46.6333),
    WorldCityPreset("Buenos Aires", "Argentina", -34.6037, -58.3816),
    WorldCityPreset("Mexico City", "Mexico", 19.4326, -99.1332),
    WorldCityPreset("Tokyo", "Japan", 35.6762, 139.6503),
    WorldCityPreset("Seoul", "South Korea", 37.5665, 126.9780),
    WorldCityPreset("Singapore", "Singapore", 1.3521, 103.8198),
    WorldCityPreset("Mumbai", "India", 19.0760, 72.8777),
    WorldCityPreset("Sydney", "Australia", -33.8688, 151.2093),
    WorldCityPreset("Cairo", "Egypt", 30.0444, 31.2357),
    WorldCityPreset("Lagos", "Nigeria", 6.5244, 3.3792),
    WorldCityPreset("Cape Town", "South Africa", -33.9249, 18.4241),
)

@Keep
@IgnoreExtraProperties
data class SosiaProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val city: String = "",
    val country: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val visibility: String = "public",
    val archetypeTitle: String = "",
    val landmarkSummary: String = "",
    val faceShape: String = "",
    val eyeShape: String = "",
    val noseProfile: String = "",
    val jawlineType: String = "",
    val eyeColor: String = "",
    val hairColor: String = "",
    val hairStyle: String = "",
    val hairLength: String = "",
    val gender: String = "",
    val distinctiveTraits: List<String> = emptyList(),
    val featureVector: List<Double> = emptyList(),
    val landmarkCoords: List<Double> = emptyList(),
    val volumetric3dVector: List<Double> = emptyList(),
    val faceEmbedding: List<Double> = emptyList(),
    val avatarUrl: String? = null,
    val portraitBase64: String? = null,
    val loyaltyTier: String? = null,
    val loyaltyStreakDays: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun isPubliclyVisible(): Boolean = visibility == "public"

    fun toAnalysisResult(): FacialAnalysisResult = FacialAnalysisResult(
        faceDetected = true,
        archetypeTitle = archetypeTitle,
        landmarkSummary = landmarkSummary,
        faceShape = faceShape,
        eyeShape = eyeShape,
        noseProfile = noseProfile,
        jawlineType = jawlineType,
        eyeColor = eyeColor,
        hairColor = hairColor,
        hairStyle = hairStyle,
        hairLength = hairLength,
        gender = gender,
        distinctiveTraits = distinctiveTraits,
        featureVector = featureVector,
        landmarkCoords = landmarkCoords,
        volumetric3dVector = volumetric3dVector,
        faceEmbedding = faceEmbedding,
    )
}

@Keep
@IgnoreExtraProperties
data class FaceScan(
    @DocumentId val id: String = "",
    val userId: String = "",
    val archetypeTitle: String = "",
    val landmarkSummary: String = "",
    val faceShape: String = "",
    val eyeShape: String = "",
    val noseProfile: String = "",
    val jawlineType: String = "",
    val eyeColor: String = "",
    val hairColor: String = "",
    val hairStyle: String = "",
    val hairLength: String = "",
    val gender: String = "",
    val distinctiveTraits: List<String> = emptyList(),
    val featureVector: List<Double> = emptyList(),
    val landmarkCoords: List<Double> = emptyList(),
    val volumetric3dVector: List<Double> = emptyList(),
    val faceEmbedding: List<Double> = emptyList(),
    val topMatchScore: Long = 0L,
    val topMatchName: String? = null,
    val localPhotoPath: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    fun toAnalysisResult(): FacialAnalysisResult = FacialAnalysisResult(
        faceDetected = true,
        archetypeTitle = archetypeTitle,
        landmarkSummary = landmarkSummary,
        faceShape = faceShape,
        eyeShape = eyeShape,
        noseProfile = noseProfile,
        jawlineType = jawlineType,
        eyeColor = eyeColor,
        hairColor = hairColor,
        hairStyle = hairStyle,
        hairLength = hairLength,
        gender = gender,
        distinctiveTraits = distinctiveTraits,
        featureVector = featureVector,
        landmarkCoords = landmarkCoords,
        volumetric3dVector = volumetric3dVector,
        faceEmbedding = faceEmbedding,
    )
}

fun buildSosiaChatId(uid1: String, uid2: String): String =
    listOf(uid1, uid2).sorted().joinToString("__")

@Keep
@IgnoreExtraProperties
data class SosiaChat(
    @DocumentId val id: String = "",
    val participants: List<String> = emptyList(),
    val participantNames: Map<String, String> = emptyMap(),
    val participantCities: Map<String, String> = emptyMap(),
    val similarityPercent: Int = 0,
    val lastMessageText: String = "",
    val lastMessageSenderId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun otherUserId(currentUserId: String): String =
        participants.firstOrNull { it != currentUserId }.orEmpty()

    fun otherDisplayName(currentUserId: String): String =
        participantNames[otherUserId(currentUserId)]?.takeIf { it.isNotBlank() } ?: "Sosia"

    fun otherCity(currentUserId: String): String =
        participantCities[otherUserId(currentUserId)].orEmpty()
}

@Keep
@IgnoreExtraProperties
data class SosiaChatMessage(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val participants: List<String> = emptyList(),
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

data class ActiveChatTarget(
    val chatId: String,
    val otherUserId: String,
    val otherDisplayName: String,
    val otherCity: String,
    val otherPortraitBase64: String?,
    val otherAvatarUrl: String?,
    val similarityPercent: Int,
)

@Keep
@IgnoreExtraProperties
data class BlockedUser(
    @DocumentId val id: String = "",
    val userId: String = "",
    val blockedUserId: String = "",
    val blockedDisplayName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

enum class ReportTargetType(val wireValue: String) {
    PROFILE("profile"),
    CHAT("chat"),
    MESSAGE("message"),
}

enum class ReportReason(
    val wireValue: String,
    @StringRes val labelRes: Int,
) {
    INAPPROPRIATE_PHOTO("inappropriate_photo", R.string.report_reason_photo),
    HARASSMENT("harassment", R.string.report_reason_harassment),
    SPAM("spam", R.string.report_reason_spam),
    IMPERSONATION("impersonation", R.string.report_reason_impersonation),
    OTHER("other", R.string.report_reason_other),
}
