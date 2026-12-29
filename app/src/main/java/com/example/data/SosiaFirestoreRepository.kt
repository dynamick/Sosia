package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.ml.FACE_EMBEDDING_DIM
import com.example.ml.VOLUMETRIC_3D_DIM
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class SosiaFirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id),
        ),
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observePublicProfiles(): Flow<List<SosiaProfile>> = flow {
        val uid = requireUserId()
        val path = "sosia_profiles"
        emitAll(
            db.collection(path)
                .whereEqualTo("visibility", "public")
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SosiaProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    fun observeOwnProfile(userId: String): Flow<SosiaProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "sosia_profiles/$uid"
        emitAll(
            db.collection("sosia_profiles")
                .document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            SosiaProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                },
        )
    }

    fun observeScans(userId: String): Flow<List<FaceScan>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/scans"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("scans")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FaceScan::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    suspend fun fetchOwnProfileOnce(): SosiaProfile? {
        return try {
            val uid = requireUserId()
            val snap = db.collection("sosia_profiles").document(uid).get().await()
            if (snap.exists()) {
                snap.toObject(
                    SosiaProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun publishOrUpdateProfile(
        displayName: String,
        cityPreset: WorldCityPreset,
        analysis: FacialAnalysisResult,
        avatarUrl: String?,
        portraitBase64: String?,
        existingProfile: SosiaProfile?,
        isPublic: Boolean = true,
        loyaltyTier: LoyaltyTier? = null,
        loyaltyStreakDays: Int? = null,
    ): Result<Unit> {
        var docPath = "sosia_profiles/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim().take(60)
            require(cleanName.isNotEmpty()) { "Display name is required." }
            require(analysis.featureVector.size == 8) { "Facial feature vector is incomplete." }
            require(analysis.landmarkCoords.size == 18) { "Facial landmarks are incomplete." }

            val docRef = db.collection("sosia_profiles").document(uid)
            docPath = docRef.path

            val sanitizedTraits = analysis.distinctiveTraits
                .map { it.trim().take(60) }
                .filter { it.isNotEmpty() }
                .take(8)
                .ifEmpty { listOf("Balanced proportions") }
            val sanitizedVector = analysis.featureVector.map { it.coerceIn(0.0, 1.0) }
            val sanitizedCoords = analysis.landmarkCoords.map { it.coerceIn(0.0, 1.0) }
            val sanitizedVolumetric3d = analysis.volumetric3dVector
                .takeIf { it.size == VOLUMETRIC_3D_DIM && it.all(Double::isFinite) }
                ?.map { it.coerceIn(0.0, 1.0) }
            val sanitizedEmbedding = analysis.faceEmbedding
                .takeIf { it.size == FACE_EMBEDDING_DIM && it.all(Double::isFinite) }
                ?.map { it.coerceIn(-1.0, 1.0) }
            val cleanAvatar = avatarUrl?.trim()?.take(500)?.takeIf { it.isNotEmpty() }
            val cleanPortrait = portraitBase64?.trim()?.takeIf { it.isNotEmpty() && it.length <= 200_000 }

            val cleanEyeColor = analysis.eyeColor.trim().take(32).takeIf { it.isNotEmpty() }
            val cleanHairColor = analysis.hairColor.trim().take(32).takeIf { it.isNotEmpty() }
            val cleanHairStyle = analysis.hairStyle.trim().take(32).takeIf { it.isNotEmpty() }
            val cleanHairLength = analysis.hairLength.trim().take(32).takeIf { it.isNotEmpty() }
            val cleanGender = FacialSimilarityCalculator.canonicalizeGender(analysis.gender).takeIf { it.isNotEmpty() }

            val mutableFields: MutableMap<String, Any?> = mutableMapOf(
                "displayName" to cleanName,
                "city" to cityPreset.city.trim().take(80),
                "country" to cityPreset.country.trim().take(80),
                "latitude" to cityPreset.latitude.coerceIn(-90.0, 90.0),
                "longitude" to cityPreset.longitude.coerceIn(-180.0, 180.0),
                "visibility" to if (isPublic) "public" else "private",
                "archetypeTitle" to analysis.archetypeTitle.trim().ifBlank { "Classic Profile" }.take(100),
                "landmarkSummary" to analysis.landmarkSummary.trim().ifBlank { "Analyzed facial landmarks." }.take(500),
                "faceShape" to analysis.faceShape.trim().ifBlank { "Oval" }.take(40),
                "eyeShape" to analysis.eyeShape.trim().ifBlank { "Almond" }.take(40),
                "noseProfile" to analysis.noseProfile.trim().ifBlank { "Straight" }.take(40),
                "jawlineType" to analysis.jawlineType.trim().ifBlank { "Tapered" }.take(40),
                "eyeColor" to cleanEyeColor,
                "hairColor" to cleanHairColor,
                "hairStyle" to cleanHairStyle,
                "hairLength" to cleanHairLength,
                "gender" to cleanGender,
                "distinctiveTraits" to sanitizedTraits,
                "featureVector" to sanitizedVector,
                "landmarkCoords" to sanitizedCoords,
                "volumetric3dVector" to sanitizedVolumetric3d,
                "faceEmbedding" to sanitizedEmbedding,
                "avatarUrl" to cleanAvatar,
                "portraitBase64" to cleanPortrait,
                "loyaltyTier" to loyaltyTier?.wireValue,
                "loyaltyStreakDays" to loyaltyStreakDays?.coerceIn(0, 3650),
                "updatedAt" to FieldValue.serverTimestamp(),
            )

            val docAlreadyExists = existingProfile != null || docRef.get().await().exists()
            if (!docAlreadyExists) {
                mutableFields["userId"] = uid
                mutableFields["createdAt"] = FieldValue.serverTimestamp()
                val createPayload = mutableFields.filterValues { it != null }
                docRef.set(createPayload).await()
            } else {
                val updatePayload = mutableFields.filterValues { it != null }
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val op = if (existingProfile == null) OperationType.CREATE else OperationType.UPDATE
            handleFirestoreError(e, op, docPath)
            Result.failure(e)
        }
    }

    suspend fun setProfileVisibility(isPublic: Boolean): Result<Unit> {
        var docPath = "sosia_profiles/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("sosia_profiles").document(uid)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "visibility" to if (isPublic) "public" else "private",
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteOwnProfile(): Result<Unit> {
        var docPath = "sosia_profiles/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("sosia_profiles").document(uid)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveScan(
        analysis: FacialAnalysisResult,
        topMatchScore: Int,
        topMatchName: String?,
        localPhotoPath: String?,
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/scans"
        return try {
            val uid = requireUserId()
            require(analysis.featureVector.size == 8) { "Facial feature vector is incomplete." }
            require(analysis.landmarkCoords.size == 18) { "Facial landmarks are incomplete." }

            val docRef = db.collection("users").document(uid).collection("scans").document()
            docPath = docRef.path

            val sanitizedTraits = analysis.distinctiveTraits
                .map { it.trim().take(60) }
                .filter { it.isNotEmpty() }
                .take(8)
                .ifEmpty { listOf("Balanced proportions") }

            val sanitizedVolumetric3d = analysis.volumetric3dVector
                .takeIf { it.size == VOLUMETRIC_3D_DIM && it.all(Double::isFinite) }
                ?.map { it.coerceIn(0.0, 1.0) }

            val sanitizedEmbedding = analysis.faceEmbedding
                .takeIf { it.size == FACE_EMBEDDING_DIM && it.all(Double::isFinite) }
                ?.map { it.coerceIn(-1.0, 1.0) }

            val payload = mapOf(
                "userId" to uid,
                "archetypeTitle" to analysis.archetypeTitle.trim().ifBlank { "Classic Profile" }.take(100),
                "landmarkSummary" to analysis.landmarkSummary.trim().ifBlank { "Analyzed facial landmarks." }.take(500),
                "faceShape" to analysis.faceShape.trim().ifBlank { "Oval" }.take(40),
                "eyeShape" to analysis.eyeShape.trim().ifBlank { "Almond" }.take(40),
                "noseProfile" to analysis.noseProfile.trim().ifBlank { "Straight" }.take(40),
                "jawlineType" to analysis.jawlineType.trim().ifBlank { "Tapered" }.take(40),
                "eyeColor" to analysis.eyeColor.trim().take(32).takeIf { it.isNotEmpty() },
                "hairColor" to analysis.hairColor.trim().take(32).takeIf { it.isNotEmpty() },
                "hairStyle" to analysis.hairStyle.trim().take(32).takeIf { it.isNotEmpty() },
                "hairLength" to analysis.hairLength.trim().take(32).takeIf { it.isNotEmpty() },
                "gender" to FacialSimilarityCalculator.canonicalizeGender(analysis.gender).takeIf { it.isNotEmpty() },
                "distinctiveTraits" to sanitizedTraits,
                "featureVector" to analysis.featureVector.map { it.coerceIn(0.0, 1.0) },
                "landmarkCoords" to analysis.landmarkCoords.map { it.coerceIn(0.0, 1.0) },
                "volumetric3dVector" to sanitizedVolumetric3d,
                "faceEmbedding" to sanitizedEmbedding,
                "topMatchScore" to topMatchScore.coerceIn(0, 100).toLong(),
                "topMatchName" to topMatchName?.trim()?.take(80)?.takeIf { it.isNotEmpty() },
                "localPhotoPath" to localPhotoPath?.trim()?.take(200)?.takeIf { it.isNotEmpty() },
                "createdAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteScan(scanId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/scans/$scanId"
        return try {
            val uid = requireUserId()
            require(scanId.isNotBlank()) { "Scan ID cannot be blank." }
            val docRef = db.collection("users").document(uid).collection("scans").document(scanId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeUserChats(userId: String): Flow<List<SosiaChat>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "sosia_chats"
        emitAll(
            db.collection(path)
                .whereArrayContains("participants", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SosiaChat::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    fun observeChatMessages(chatId: String): Flow<List<SosiaChatMessage>> = flow {
        val uid = requireUserId()
        require(chatId.isNotBlank()) { "Chat ID cannot be blank." }
        val path = "sosia_chats/$chatId/messages"
        emitAll(
            db.collection("sosia_chats")
                .document(chatId)
                .collection("messages")
                .whereArrayContains("participants", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SosiaChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    suspend fun sendChatMessage(
        target: ActiveChatTarget,
        senderDisplayName: String,
        senderCity: String,
        text: String,
    ): Result<Unit> {
        var docPath = "sosia_chats/${target.chatId}"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim().take(1000)
            require(cleanText.isNotEmpty()) { "Message cannot be empty." }
            require(target.otherUserId.isNotBlank() && target.otherUserId != uid) {
                "Invalid chat recipient."
            }

            val participants = listOf(uid, target.otherUserId).sorted()
            val chatId = participants.joinToString("__")
            val chatRef = db.collection("sosia_chats").document(chatId)
            docPath = chatRef.path

            val cleanSenderName = senderDisplayName.trim().ifBlank { "Sosia" }.take(60)
            val cleanOtherName = target.otherDisplayName.trim().ifBlank { "Sosia" }.take(60)
            val cleanSenderCity = senderCity.trim().take(120)
            val cleanOtherCity = target.otherCity.trim().take(120)

            val participantNames = mapOf(
                uid to cleanSenderName,
                target.otherUserId to cleanOtherName,
            )
            val participantCities = mapOf(
                uid to cleanSenderCity,
                target.otherUserId to cleanOtherCity,
            )
            val preview = cleanText.take(500)
            val existingChatSnap = chatRef.get().await()

            if (!existingChatSnap.exists()) {
                val createPayload = mapOf(
                    "participants" to participants,
                    "participantNames" to participantNames,
                    "participantCities" to participantCities,
                    "similarityPercent" to target.similarityPercent.coerceIn(0, 100),
                    "lastMessageText" to preview,
                    "lastMessageSenderId" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                chatRef.set(createPayload).await()
            } else {
                val updatePayload = mutableMapOf<String, Any>(
                    "participantNames" to participantNames,
                    "participantCities" to participantCities,
                    "lastMessageText" to preview,
                    "lastMessageSenderId" to uid,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (target.similarityPercent > 0) {
                    updatePayload["similarityPercent"] = target.similarityPercent.coerceIn(0, 100)
                }
                chatRef.update(updatePayload).await()
            }

            val msgRef = chatRef.collection("messages").document()
            docPath = msgRef.path
            val messagePayload = mapOf(
                "chatId" to chatId,
                "senderId" to uid,
                "senderName" to cleanSenderName,
                "participants" to participants,
                "text" to cleanText,
                "createdAt" to FieldValue.serverTimestamp(),
            )
            msgRef.set(messagePayload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    fun observeBlockedUsers(userId: String): Flow<List<BlockedUser>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/blocked_users"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("blocked_users")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BlockedUser::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    suspend fun blockUser(
        blockedUserId: String,
        blockedDisplayName: String,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/blocked_users/$blockedUserId"
        return try {
            val uid = requireUserId()
            require(blockedUserId.isNotBlank() && blockedUserId != uid) {
                "Invalid user to block."
            }
            val docRef = db.collection("users")
                .document(uid)
                .collection("blocked_users")
                .document(blockedUserId)
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "blockedUserId" to blockedUserId,
                "blockedDisplayName" to blockedDisplayName.trim().ifBlank { "Sosia" }.take(60),
                "createdAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun unblockUser(blockedUserId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/blocked_users/$blockedUserId"
        return try {
            val uid = requireUserId()
            require(blockedUserId.isNotBlank()) { "Blocked user ID is blank." }
            val docRef = db.collection("users")
                .document(uid)
                .collection("blocked_users")
                .document(blockedUserId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun submitContentReport(
        reportedUserId: String,
        targetType: ReportTargetType,
        reason: ReportReason,
        targetId: String?,
        details: String?,
    ): Result<Unit> {
        var docPath = "content_reports"
        return try {
            val uid = requireUserId()
            require(reportedUserId.isNotBlank() && reportedUserId != uid) {
                "Invalid user to report."
            }
            val docRef = db.collection("content_reports").document()
            docPath = docRef.path
            val payload = mapOf(
                "reporterId" to uid,
                "reportedUserId" to reportedUserId.take(128),
                "targetType" to targetType.wireValue,
                "reason" to reason.wireValue,
                "targetId" to targetId?.trim()?.take(128)?.takeIf { it.isNotEmpty() },
                "details" to details?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "createdAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAllUserData(): Result<Unit> {
        var docPath = "sosia_profiles/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()

            // 1. Delete Global Atlas profile if it exists
            val profileRef = db.collection("sosia_profiles").document(uid)
            docPath = profileRef.path
            val profileSnap = profileRef.get().await()
            if (profileSnap.exists()) {
                profileRef.delete().await()
            }

            // 2. Delete all private scan history documents
            docPath = "users/$uid/scans"
            val scansSnap = db.collection("users").document(uid).collection("scans").get().await()
            for (doc in scansSnap.documents) {
                doc.reference.delete().await()
            }

            // 3. Delete all blocked_users entries
            docPath = "users/$uid/blocked_users"
            val blockedSnap = db.collection("users").document(uid).collection("blocked_users").get().await()
            for (doc in blockedSnap.documents) {
                doc.reference.delete().await()
            }

            // 4. Delete user telemetry document if it exists
            val telemetryRef = db.collection("user_telemetry").document(uid)
            docPath = telemetryRef.path
            val telemetrySnap = telemetryRef.get().await()
            if (telemetrySnap.exists()) {
                telemetryRef.delete().await()
            }

            // 5. Delete private loyalty status document if it exists
            val loyaltyRef = db.collection("users").document(uid).collection("loyalty").document("status")
            docPath = loyaltyRef.path
            val loyaltySnap = loyaltyRef.get().await()
            if (loyaltySnap.exists()) {
                loyaltyRef.delete().await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeLoyaltyStatus(userId: String): Flow<UserLoyaltyStatus> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/loyalty/status"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("loyalty")
                .document("status")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserLoyaltyStatus::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        ) ?: UserLoyaltyStatus(userId = uid)
                    } else {
                        UserLoyaltyStatus(userId = uid)
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    emit(UserLoyaltyStatus(userId = uid))
                },
        )
    }

    suspend fun saveLoyaltyStatus(status: UserLoyaltyStatus): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/loyalty/status"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users")
                .document(uid)
                .collection("loyalty")
                .document("status")
            docPath = docRef.path

            val safeTier = LoyaltyTier.fromWireValue(status.loyaltyTier).wireValue
            val safeRecent = status.recentCheckInDates
                .map { it.trim().take(10) }
                .filter { it.isNotEmpty() }
                .distinct()
                .sorted()
                .takeLast(7)

            val payload = mapOf(
                "userId" to uid,
                "currentStreak" to status.currentStreak.coerceIn(0, 3650),
                "longestStreak" to status.longestStreak.coerceIn(0, 3650),
                "totalCheckIns" to status.totalCheckIns.coerceIn(0, 10000),
                "lastCheckInDate" to status.lastCheckInDate.trim().take(10),
                "recentCheckInDates" to safeRecent,
                "loyaltyTier" to safeTier,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncPublicProfileLoyalty(
        tier: LoyaltyTier,
        streakDays: Int,
    ): Result<Unit> {
        var docPath = "sosia_profiles/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("sosia_profiles").document(uid)
            docPath = docRef.path
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "loyaltyTier" to tier.wireValue,
                        "loyaltyStreakDays" to streakDays.coerceIn(0, 3650),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }
}
