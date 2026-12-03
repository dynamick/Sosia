package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.Locale

private const val AI_TAG = "SosiaAiRepository"
private const val PRIMARY_FAST_MODEL = "gemini-3.5-flash-lite"
private const val FALLBACK_MODEL = "gemini-3.8-flash"
private const val AI_TIMEOUT_MS = 60_000L

class SosiaAiRepository(
    private val onUsageRecorded: ((AiCallMetrics) -> Unit)? = null,
) {

    private data class FallbackResponse(
        val response: GenerateContentResponse,
        val modelName: String,
        val usedFallback: Boolean,
    )

    private fun extractTokens(
        response: GenerateContentResponse,
        promptChars: Int,
        imageCount: Int,
    ): Pair<Long, Long> {
        val meta = response.usageMetadata
        val inTokens = meta?.promptTokenCount?.toLong()?.takeIf { it > 0L }
            ?: ((promptChars / 4L) + (imageCount * 258L)).coerceAtLeast(100L)
        val outTokens = meta?.candidatesTokenCount?.toLong()?.takeIf { it > 0L }
            ?: ((response.text?.length ?: 0) / 4L).coerceAtLeast(32L)
        return inTokens to outTokens
    }

    private fun deviceLanguageName(): String =
        Locale.getDefault().getDisplayLanguage(Locale.ENGLISH).ifBlank { "English" }

    private val metricsSchema = Schema.obj(
        properties = mapOf(
            "faceShapeScore" to Schema.integer(description = "0 round to 50 oval to 100 angular"),
            "eyeSpacingRatio" to Schema.integer(description = "0 close-set to 50 balanced to 100 wide-set"),
            "eyeTiltScore" to Schema.integer(description = "0 downturned to 50 neutral to 100 upturned"),
            "browArchScore" to Schema.integer(description = "0 straight to 50 soft curve to 100 high arch"),
            "noseBridgeRatio" to Schema.integer(description = "0 short to 50 straight to 100 prominent"),
            "lipFullnessRatio" to Schema.integer(description = "0 slim to 50 balanced to 100 full"),
            "jawlineDefinition" to Schema.integer(description = "0 soft to 50 tapered to 100 strong"),
            "cheekboneProminence" to Schema.integer(description = "0 subtle to 50 moderate to 100 sculpted"),
        ),
    )

    private val landmarksSchema = Schema.obj(
        properties = mapOf(
            "leftEyeX" to Schema.integer(description = "0-100 percent X"),
            "leftEyeY" to Schema.integer(description = "0-100 percent Y"),
            "rightEyeX" to Schema.integer(description = "0-100 percent X"),
            "rightEyeY" to Schema.integer(description = "0-100 percent Y"),
            "noseTipX" to Schema.integer(description = "0-100 percent X"),
            "noseTipY" to Schema.integer(description = "0-100 percent Y"),
            "mouthLeftX" to Schema.integer(description = "0-100 percent X"),
            "mouthLeftY" to Schema.integer(description = "0-100 percent Y"),
            "mouthRightX" to Schema.integer(description = "0-100 percent X"),
            "mouthRightY" to Schema.integer(description = "0-100 percent Y"),
            "chinX" to Schema.integer(description = "0-100 percent X"),
            "chinY" to Schema.integer(description = "0-100 percent Y"),
            "leftCheekX" to Schema.integer(description = "0-100 percent X"),
            "leftCheekY" to Schema.integer(description = "0-100 percent Y"),
            "rightCheekX" to Schema.integer(description = "0-100 percent X"),
            "rightCheekY" to Schema.integer(description = "0-100 percent Y"),
            "foreheadX" to Schema.integer(description = "0-100 percent X"),
            "foreheadY" to Schema.integer(description = "0-100 percent Y"),
        ),
    )

    private val playfulProfileSchema = Schema.obj(
        properties = mapOf(
            "estimatedAgeRange" to Schema.string(description = "Estimated apparent age or narrow range, e.g. '26-30'"),
            "hairColor" to Schema.string(description = "Observed hair color and shade (2-3 words)"),
            "eyeColor" to Schema.string(description = "Observed eye color and nuance (2-3 words)"),
            "skinTone" to Schema.string(description = "Observed skin tone and undertone (2-3 words)"),
            "beautyIndex" to Schema.integer(description = "Playful photogenic harmony and charm index from 70 to 99"),
            "beautyVerdict" to Schema.string(description = "Short flattering 2-4 word charm headline"),
            "distinctiveMarks" to Schema.array(
                items = Schema.string(),
                description = "2 to 4 noticeable charming details (e.g., freckles, dimples, glasses, beard, bright gaze, smile lines)",
                maxItems = 4,
            ),
            "personalityHypothesis" to Schema.string(description = "1-2 lively playful sentences imagining their character and energy"),
            "lifestyleGuess" to Schema.string(description = "1-2 playful sentences guessing hobbies, routines, or weekend style"),
            "estimatedProfession" to Schema.string(description = "Likely current profession or work sector deduced from style, expression, grooming, clothing, and overall presence (3-7 words)"),
            "professionRationale" to Schema.string(description = "1-2 insightful, concise sentences explaining which visual cues (expression, attire, posture, style, context) suggest this profession or field"),
        ),
    )

    private val landmarkAnalysisSchema = Schema.obj(
        properties = mapOf(
            "faceDetected" to Schema.boolean(description = "True if a clear human face is visible"),
            "noFaceReason" to Schema.string(description = "Brief reason if faceDetected is false"),
            "archetypeTitle" to Schema.string(description = "2-4 word facial geometry archetype"),
            "landmarkSummary" to Schema.string(description = "1-2 short sentences about facial geometry"),
            "faceShape" to Schema.enumeration(
                values = FacialSimilarityCalculator.CANONICAL_FACE_SHAPES,
                description = "Canonical English face shape",
            ),
            "eyeShape" to Schema.enumeration(
                values = FacialSimilarityCalculator.CANONICAL_EYE_SHAPES,
                description = "Canonical English eye shape",
            ),
            "noseProfile" to Schema.enumeration(
                values = FacialSimilarityCalculator.CANONICAL_NOSE_PROFILES,
                description = "Canonical English nose profile",
            ),
            "jawlineType" to Schema.enumeration(
                values = FacialSimilarityCalculator.CANONICAL_JAWLINE_TYPES,
                description = "Canonical English jawline type",
            ),
            "eyeColor" to Schema.enumeration(
                values = FacialSimilarityCalculator.CANONICAL_EYE_COLORS,
                description = "Observed natural eye color category",
            ),
            "hairColor" to Schema.enumeration(
                values = FacialSimilarityCalculator.CANONICAL_HAIR_COLORS,
                description = "Observed dominant hair color category (use Bald if completely bald)",
            ),
            "hairStyle" to Schema.enumeration(
                values = FacialSimilarityCalculator.CANONICAL_HAIR_STYLES,
                description = "Observed hair texture/form (Straight, Wavy, Curly, Coily, Buzz, or Bald)",
            ),
            "hairLength" to Schema.enumeration(
                values = FacialSimilarityCalculator.CANONICAL_HAIR_LENGTHS,
                description = "Observed hair length (Bald, Short, Medium, or Long)",
            ),
            "gender" to Schema.enumeration(
                values = FacialSimilarityCalculator.CANONICAL_GENDERS,
                description = "Apparent biological sex/gender presentation of the face (Female or Male)",
            ),
            "distinctiveTraits" to Schema.array(
                items = Schema.string(),
                description = "3 short geometric trait tags (under 30 chars each)",
                maxItems = 5,
            ),
            "metrics" to metricsSchema,
            "landmarks" to landmarksSchema,
            "playfulProfile" to playfulProfileSchema,
        ),
        optionalProperties = listOf("noFaceReason", "playfulProfile"),
    )

    private val dualCompareSchema = Schema.obj(
        properties = mapOf(
            "bothFacesDetected" to Schema.boolean(description = "True if both images show a human face"),
            "similarityPercent" to Schema.integer(description = "Overall structural similarity 0 to 99"),
            "verdictTitle" to Schema.string(description = "Short lookalike match tier headline"),
            "explanation" to Schema.string(description = "2 concise sentences on geometry alignment"),
            "sharedLandmarks" to Schema.array(
                items = Schema.string(),
                description = "2 to 4 shared facial landmarks",
                maxItems = 4,
            ),
            "keyDifferences" to Schema.array(
                items = Schema.string(),
                description = "1 to 3 structural differences",
                maxItems = 3,
            ),
        ),
    )

    private val primaryAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_FAST_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = landmarkAnalysisSchema
                temperature = 0.45f
                maxOutputTokens = 2048
            },
        )
    }

    private val fallbackAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = landmarkAnalysisSchema
                temperature = 0.45f
                maxOutputTokens = 3072
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            },
        )
    }

    private val primaryDualCompareModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_FAST_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = dualCompareSchema
                temperature = 0.25f
                maxOutputTokens = 768
            },
        )
    }

    private val fallbackDualCompareModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = dualCompareSchema
                temperature = 0.25f
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            },
        )
    }

    private val narrativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_FAST_MODEL,
            generationConfig = generationConfig {
                temperature = 0.4f
                maxOutputTokens = 400
            },
        )
    }

    private suspend fun generateWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        requestContent: Content,
    ): FallbackResponse {
        return try {
            val response = withTimeout(AI_TIMEOUT_MS) {
                primary.generateContent(requestContent)
            }
            FallbackResponse(
                response = response,
                modelName = PRIMARY_FAST_MODEL,
                usedFallback = false,
            )
        } catch (e: TimeoutCancellationException) {
            Log.w(AI_TAG, "Primary model timed out, retrying with fallback model", e)
            val response = withTimeout(AI_TIMEOUT_MS) {
                fallback.generateContent(requestContent)
            }
            FallbackResponse(
                response = response,
                modelName = FALLBACK_MODEL,
                usedFallback = true,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(AI_TAG, "Primary model failed (${e.message}), retrying with fallback model")
            val response = withTimeout(AI_TIMEOUT_MS) {
                fallback.generateContent(requestContent)
            }
            FallbackResponse(
                response = response,
                modelName = FALLBACK_MODEL,
                usedFallback = true,
            )
        }
    }

    suspend fun analyzeFace(bitmap: Bitmap): FacialAnalysisResult = withContext(Dispatchers.IO) {
        val jpegBytes = ImageStorageHelper.compressToJpegBytes(bitmap, quality = 75)
        val language = deviceLanguageName()
        val prompt = """
            Analyze the primary human face in this portrait for a lookalike matching app.
            1. Extract objective, discriminating facial proportions in metrics using the full 10-90 range (avoid clustering everything around 50; clearly differentiate soft vs strong jawlines, wide vs close-set eyes, slim vs full lips, round vs oblong faces) and approximate 0-100 landmark coordinates (0=left/top, 100=right/bottom).
            2. Classify faceShape, eyeShape, noseProfile, jawlineType, eyeColor, hairColor, hairStyle (hair texture/form), hairLength, and gender strictly using the exact English enum values defined in the JSON schema (do NOT translate these 9 enum fields).
            3. Fill playfulProfile with lighthearted, thoughtful, warm, and flattering entertainment estimates: estimated apparent age range, observed hair/eye/skin colors, a photogenic charm beautyIndex (70-99) with short beautyVerdict, charming distinctiveMarks visible in the photo, an imaginative personalityHypothesis, lifestyleGuess, and an informed guess of their current profession or work field (estimatedProfession + professionRationale explaining the visual cues like attire, posture, expression, or style). Keep the tone joyful, respectful, and clearly playful.
            Write free-text user-facing fields (archetypeTitle, landmarkSummary, distinctiveTraits, and every field inside playfulProfile) in $language, keeping JSON keys and the 9 schema enum fields in English.
            Keep all strings concise. If no clear face is visible, set faceDetected=false and provide a brief noFaceReason in $language.
        """.trimIndent()

        val requestContent = content {
            inlineData(jpegBytes, "image/jpeg")
            text(prompt)
        }

        val startMs = System.currentTimeMillis()
        try {
            val wrapped = generateWithFallback(
                primary = primaryAnalysisModel,
                fallback = fallbackAnalysisModel,
                requestContent = requestContent,
            )
            val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            val (inTokens, outTokens) = extractTokens(wrapped.response, prompt.length, imageCount = 1)
            onUsageRecorded?.invoke(
                AiCallMetrics(
                    operation = "face_scan",
                    modelName = wrapped.modelName,
                    usedFallback = wrapped.usedFallback,
                    success = true,
                    latencyMs = elapsedMs,
                    inputTokens = inTokens,
                    outputTokens = outTokens,
                ),
            )
            Log.d(AI_TAG, "Face analysis completed in ${elapsedMs}ms (${jpegBytes.size} bytes)")
            val rawJson = wrapped.response.text
                ?: throw IllegalStateException("AI analysis returned an empty response.")
            parseFacialAnalysis(rawJson)
        } catch (e: TimeoutCancellationException) {
            val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            onUsageRecorded?.invoke(
                AiCallMetrics(
                    operation = "face_scan",
                    modelName = FALLBACK_MODEL,
                    usedFallback = true,
                    success = false,
                    latencyMs = elapsedMs,
                    inputTokens = ((prompt.length / 4L) + 258L),
                    outputTokens = 0L,
                ),
            )
            Log.e(AI_TAG, "Face analysis timed out (${jpegBytes.size} bytes)", e)
            throw IllegalStateException("Facial landmark analysis timed out. Please check your connection and try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            onUsageRecorded?.invoke(
                AiCallMetrics(
                    operation = "face_scan",
                    modelName = FALLBACK_MODEL,
                    usedFallback = true,
                    success = false,
                    latencyMs = elapsedMs,
                    inputTokens = ((prompt.length / 4L) + 258L),
                    outputTokens = 0L,
                ),
            )
            Log.e(AI_TAG, "Face analysis failed", e)
            throw e
        }
    }

    suspend fun compareTwoFaces(primary: Bitmap, candidate: Bitmap): DualComparisonResult = withContext(Dispatchers.IO) {
        val primaryBytes = ImageStorageHelper.compressToJpegBytes(primary, quality = 75)
        val candidateBytes = ImageStorageHelper.compressToJpegBytes(candidate, quality = 75)
        val language = deviceLanguageName()
        val prompt = """
            Compare Portrait A and Portrait B objectively for a lookalike check.
            Evaluate BOTH facial geometry (face shape, eye shape & spacing, brows, nose bridge, cheekbones, lips, jawline) AND key visual traits (eye color, hair color, hair texture/style, and hair length).
            Be realistic and strict with similarityPercent — do NOT inflate scores:
            - 15-45%: Clearly different people with few matching traits.
            - 46-65%: Some shared features or vibe, noticeable structural or eye/hair differences.
            - 66-82%: Credible resemblance across several structural and visual traits.
            - 83-92%: Striking lookalikes sharing geometry, eye color, and overall look.
            - 93-99%: Near-identical twin-level match (only if almost indistinguishable).
            Write all user-facing text values (verdictTitle, explanation, sharedLandmarks, keyDifferences) in $language, keeping JSON keys in English.
            Return concise JSON fields.
        """.trimIndent()

        val requestContent = content {
            text("Portrait A:")
            inlineData(primaryBytes, "image/jpeg")
            text("Portrait B:")
            inlineData(candidateBytes, "image/jpeg")
            text(prompt)
        }

        val startMs = System.currentTimeMillis()
        try {
            val wrapped = generateWithFallback(
                primary = primaryDualCompareModel,
                fallback = fallbackDualCompareModel,
                requestContent = requestContent,
            )
            val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            val (inTokens, outTokens) = extractTokens(wrapped.response, prompt.length, imageCount = 2)
            onUsageRecorded?.invoke(
                AiCallMetrics(
                    operation = "dual_compare",
                    modelName = wrapped.modelName,
                    usedFallback = wrapped.usedFallback,
                    success = true,
                    latencyMs = elapsedMs,
                    inputTokens = inTokens,
                    outputTokens = outTokens,
                ),
            )
            val rawJson = wrapped.response.text
                ?: throw IllegalStateException("Dual comparison returned an empty response.")
            parseDualComparison(rawJson)
        } catch (e: TimeoutCancellationException) {
            val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            onUsageRecorded?.invoke(
                AiCallMetrics(
                    operation = "dual_compare",
                    modelName = FALLBACK_MODEL,
                    usedFallback = true,
                    success = false,
                    latencyMs = elapsedMs,
                    inputTokens = ((prompt.length / 4L) + 516L),
                    outputTokens = 0L,
                ),
            )
            Log.e(AI_TAG, "Dual face comparison timed out", e)
            throw IllegalStateException("Comparison timed out after 60 seconds. Please try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            onUsageRecorded?.invoke(
                AiCallMetrics(
                    operation = "dual_compare",
                    modelName = FALLBACK_MODEL,
                    usedFallback = true,
                    success = false,
                    latencyMs = elapsedMs,
                    inputTokens = ((prompt.length / 4L) + 516L),
                    outputTokens = 0L,
                ),
            )
            Log.e(AI_TAG, "Dual face comparison failed", e)
            throw e
        }
    }

    fun streamGlobalMatchInsight(
        userScan: FacialAnalysisResult,
        match: GlobalSosiaMatch,
    ): Flow<String> = flow {
        val metricsSummary = match.metricComparisons.joinToString("; ") {
            "${it.label}: ${it.alignmentPercent}% aligned"
        }
        val language = deviceLanguageName()
        val userAppearance = listOfNotNull(
            userScan.eyeColor.takeIf { it.isNotBlank() }?.let { "$it eyes" },
            listOf(userScan.hairLength, userScan.hairStyle, userScan.hairColor)
                .filter { it.isNotBlank() }
                .takeIf { it.isNotEmpty() }
                ?.joinToString(" ")
                ?.let { "$it hair" },
        ).joinToString(", ")
        val matchAppearance = listOfNotNull(
            match.profile.eyeColor.takeIf { it.isNotBlank() }?.let { "$it eyes" },
            listOf(match.profile.hairLength, match.profile.hairStyle, match.profile.hairColor)
                .filter { it.isNotBlank() }
                .takeIf { it.isNotEmpty() }
                ?.joinToString(" ")
                ?.let { "$it hair" },
        ).joinToString(", ")

        val prompt = """
            You are an editorial facial geometry analyst for the Sosia lookalike app.
            Write a crisp, engaging 3-sentence insight in $language explaining why these two global profiles achieved a ${match.similarityPercent}% match (mentioning both shared traits and any notable differences in geometry, eyes, or hair).
            User profile: ${userScan.archetypeTitle} (${userScan.faceShape} face, ${userScan.eyeShape} eyes, ${userScan.noseProfile} nose, ${userScan.jawlineType} jawline${if (userAppearance.isNotBlank()) "; $userAppearance" else ""}). Traits: ${userScan.distinctiveTraits.joinToString(", ")}.
            Global match: ${match.profile.displayName} in ${match.profile.city}, ${match.profile.country} — ${match.profile.archetypeTitle} (${match.profile.faceShape} face, ${match.profile.eyeShape} eyes, ${match.profile.noseProfile} nose, ${match.profile.jawlineType} jawline${if (matchAppearance.isNotBlank()) "; $matchAppearance" else ""}).
            Metric alignment: $metricsSummary.
            Keep it warm, honest to the actual ${match.similarityPercent}% score, written naturally in $language, and plain text without markdown bullets.
        """.trimIndent()

        val accumulated = StringBuilder()
        val startMs = System.currentTimeMillis()
        var lastPromptTokens = 0L
        var lastOutputTokens = 0L
        try {
            withTimeout(AI_TIMEOUT_MS) {
                narrativeModel.generateContentStream(prompt).collect { chunk ->
                    chunk.usageMetadata?.let { meta ->
                        val pTokens = meta.promptTokenCount.toLong()
                        if (pTokens > 0L) lastPromptTokens = pTokens
                        val cTokens = meta.candidatesTokenCount?.toLong() ?: 0L
                        if (cTokens > 0L) lastOutputTokens = cTokens
                    }
                    val piece = chunk.text.orEmpty()
                    if (piece.isNotEmpty()) {
                        accumulated.append(piece)
                        emit(accumulated.toString())
                    }
                }
            }
            val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            onUsageRecorded?.invoke(
                AiCallMetrics(
                    operation = "match_insight",
                    modelName = PRIMARY_FAST_MODEL,
                    usedFallback = false,
                    success = true,
                    latencyMs = elapsedMs,
                    inputTokens = lastPromptTokens.takeIf { it > 0L } ?: (prompt.length / 4L).coerceAtLeast(60L),
                    outputTokens = lastOutputTokens.takeIf { it > 0L } ?: (accumulated.length / 4L).coerceAtLeast(24L),
                ),
            )
        } catch (e: TimeoutCancellationException) {
            val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            onUsageRecorded?.invoke(
                AiCallMetrics(
                    operation = "match_insight",
                    modelName = PRIMARY_FAST_MODEL,
                    usedFallback = false,
                    success = false,
                    latencyMs = elapsedMs,
                    inputTokens = (prompt.length / 4L).coerceAtLeast(60L),
                    outputTokens = 0L,
                ),
            )
            Log.e(AI_TAG, "Streaming match insight timed out", e)
            throw IllegalStateException("Match insight timed out. Please try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            onUsageRecorded?.invoke(
                AiCallMetrics(
                    operation = "match_insight",
                    modelName = PRIMARY_FAST_MODEL,
                    usedFallback = false,
                    success = false,
                    latencyMs = elapsedMs,
                    inputTokens = (prompt.length / 4L).coerceAtLeast(60L),
                    outputTokens = 0L,
                ),
            )
            Log.e(AI_TAG, "Streaming match insight failed", e)
            throw e
        }
    }

    private fun parseFacialAnalysis(rawJson: String): FacialAnalysisResult {
        val json = JSONObject(rawJson)
        val faceDetected = json.optBoolean("faceDetected", false)
        if (!faceDetected) {
            return FacialAnalysisResult(
                faceDetected = false,
                noFaceReason = json.optString("noFaceReason")
                    .ifBlank { "No clear face was detected. Try a well-lit, front-facing portrait." },
            )
        }

        val traitsArray = json.optJSONArray("distinctiveTraits")
        val traits = buildList {
            if (traitsArray != null) {
                for (i in 0 until traitsArray.length()) {
                    val value = traitsArray.optString(i).trim().take(58)
                    if (value.isNotEmpty() && size < 8) add(value)
                }
            }
        }.ifEmpty { listOf("Balanced proportions") }

        val metricsObj = json.optJSONObject("metrics")
        val metricKeys = listOf(
            "faceShapeScore",
            "eyeSpacingRatio",
            "eyeTiltScore",
            "browArchScore",
            "noseBridgeRatio",
            "lipFullnessRatio",
            "jawlineDefinition",
            "cheekboneProminence",
        )
        val vector = metricKeys.map { key ->
            val raw = metricsObj?.optDouble(key, 50.0) ?: 50.0
            val normalized = if (raw > 1.0) raw / 100.0 else raw
            if (normalized.isNaN()) 0.5 else normalized.coerceIn(0.0, 1.0)
        }

        val landmarksObj = json.optJSONObject("landmarks")
        val landmarkDefaults = listOf(
            "leftEyeX" to 39.0, "leftEyeY" to 37.0,
            "rightEyeX" to 61.0, "rightEyeY" to 37.0,
            "noseTipX" to 50.0, "noseTipY" to 52.0,
            "mouthLeftX" to 41.0, "mouthLeftY" to 68.0,
            "mouthRightX" to 59.0, "mouthRightY" to 68.0,
            "chinX" to 50.0, "chinY" to 84.0,
            "leftCheekX" to 29.0, "leftCheekY" to 52.0,
            "rightCheekX" to 71.0, "rightCheekY" to 52.0,
            "foreheadX" to 50.0, "foreheadY" to 23.0,
        )
        val coords = landmarkDefaults.map { (key, fallback) ->
            val raw = landmarksObj?.optDouble(key, fallback) ?: fallback
            val normalized = if (raw > 1.0) raw / 100.0 else raw
            if (normalized.isNaN()) fallback / 100.0 else normalized.coerceIn(0.0, 1.0)
        }

        val playfulObj = json.optJSONObject("playfulProfile")
        val playfulProfile = playfulObj?.let { p ->
            val marksArray = p.optJSONArray("distinctiveMarks")
            val marks = buildList {
                if (marksArray != null) {
                    for (i in 0 until marksArray.length()) {
                        val item = marksArray.optString(i).trim().take(60)
                        if (item.isNotEmpty() && size < 4) add(item)
                    }
                }
            }
            val hasContent = p.optString("estimatedAgeRange").isNotBlank() ||
                p.optString("personalityHypothesis").isNotBlank() ||
                p.optString("hairColor").isNotBlank()
            if (hasContent) {
                PlayfulPortraitProfile(
                    estimatedAgeRange = p.optString("estimatedAgeRange").trim().take(24),
                    hairColor = p.optString("hairColor").trim().take(48),
                    eyeColor = p.optString("eyeColor").trim().take(48),
                    skinTone = p.optString("skinTone").trim().take(48),
                    beautyIndex = p.optInt("beautyIndex", 86).coerceIn(70, 99),
                    beautyVerdict = p.optString("beautyVerdict").trim().take(64),
                    distinctiveMarks = marks,
                    personalityHypothesis = p.optString("personalityHypothesis").trim().take(340),
                    lifestyleGuess = p.optString("lifestyleGuess").trim().take(320),
                    estimatedProfession = p.optString("estimatedProfession").trim().take(100),
                    professionRationale = p.optString("professionRationale").trim().take(340),
                )
            } else {
                null
            }
        }

        val canonicalEyeColor = FacialSimilarityCalculator.canonicalizeEyeColor(
            json.optString("eyeColor").ifBlank { playfulProfile?.eyeColor.orEmpty() },
        ).take(32)
        val canonicalHairColor = FacialSimilarityCalculator.canonicalizeHairColor(
            json.optString("hairColor").ifBlank { playfulProfile?.hairColor.orEmpty() },
        ).take(32)
        val canonicalHairStyle = FacialSimilarityCalculator.canonicalizeHairStyle(
            raw = json.optString("hairStyle"),
            fallbackColor = canonicalHairColor,
        ).take(32)
        val canonicalHairLength = FacialSimilarityCalculator.canonicalizeHairLength(
            raw = json.optString("hairLength"),
            fallbackColor = canonicalHairColor,
            fallbackStyle = canonicalHairStyle,
        ).take(32)
        val canonicalGender = FacialSimilarityCalculator.canonicalizeGender(
            json.optString("gender"),
        ).take(16)

        return FacialAnalysisResult(
            faceDetected = true,
            archetypeTitle = json.optString("archetypeTitle", "Classic Symmetrical Profile")
                .trim().ifBlank { "Classic Symmetrical Profile" }.take(98),
            landmarkSummary = json.optString("landmarkSummary", "Distinctive balanced facial landmarks analyzed.")
                .trim().ifBlank { "Distinctive balanced facial landmarks analyzed." }.take(490),
            faceShape = FacialSimilarityCalculator.canonicalizeFaceShape(json.optString("faceShape", "Oval"))
                .ifBlank { "Oval" }.take(38),
            eyeShape = FacialSimilarityCalculator.canonicalizeEyeShape(json.optString("eyeShape", "Almond"))
                .ifBlank { "Almond" }.take(38),
            noseProfile = FacialSimilarityCalculator.canonicalizeNoseProfile(json.optString("noseProfile", "Straight"))
                .ifBlank { "Straight" }.take(38),
            jawlineType = FacialSimilarityCalculator.canonicalizeJawlineType(json.optString("jawlineType", "Tapered"))
                .ifBlank { "Tapered" }.take(38),
            eyeColor = canonicalEyeColor,
            hairColor = canonicalHairColor,
            hairStyle = canonicalHairStyle,
            hairLength = canonicalHairLength,
            gender = canonicalGender,
            distinctiveTraits = traits,
            featureVector = vector,
            landmarkCoords = coords,
            playfulProfile = playfulProfile,
        )
    }

    private fun parseDualComparison(rawJson: String): DualComparisonResult {
        val json = JSONObject(rawJson)
        val sharedArray = json.optJSONArray("sharedLandmarks")
        val shared = buildList {
            if (sharedArray != null) {
                for (i in 0 until sharedArray.length()) {
                    val s = sharedArray.optString(i).trim()
                    if (s.isNotEmpty()) add(s)
                }
            }
        }
        val diffArray = json.optJSONArray("keyDifferences")
        val diffs = buildList {
            if (diffArray != null) {
                for (i in 0 until diffArray.length()) {
                    val s = diffArray.optString(i).trim()
                    if (s.isNotEmpty()) add(s)
                }
            }
        }
        return DualComparisonResult(
            bothFacesDetected = json.optBoolean("bothFacesDetected", true),
            similarityPercent = json.optInt("similarityPercent", 0).coerceIn(0, 99),
            verdictTitle = json.optString("verdictTitle", "Facial Landmark Match")
                .ifBlank { "Facial Landmark Match" },
            explanation = json.optString("explanation", "Structural landmark comparison completed.")
                .ifBlank { "Structural landmark comparison completed." },
            sharedLandmarks = shared,
            keyDifferences = diffs,
        )
    }
}
