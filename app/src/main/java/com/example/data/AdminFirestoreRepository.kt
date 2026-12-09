package com.example.data

import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale

class AdminFirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    /**
     * Real-time remote feature flags observed by every signed-in client.
     * Falls back cleanly to default AppFeatureFlags when the document has not been initialized yet.
     */
    fun observeFeatureFlags(): Flow<AppFeatureFlags> = flow {
        val uid = requireUserId()
        val path = "app_config/feature_flags"
        emitAll(
            db.collection("app_config")
                .document("feature_flags")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            AppFeatureFlags::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        ) ?: AppFeatureFlags()
                    } else {
                        AppFeatureFlags()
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
                    emit(AppFeatureFlags())
                },
        )
    }

    /**
     * Checks server-side whether the signed-in user has admin privileges (either permanent root admin
     * or listed in /admin_config/admins, which Firestore rules only allow admins to read).
     */
    suspend fun verifyAdminAccess(): Boolean {
        val user = auth.currentUser ?: return false
        val email = user.email?.trim()?.lowercase(Locale.US).orEmpty()
        if (email.isBlank()) return false
        if (email == ROOT_ADMIN_EMAIL) return true
        return try {
            val snap = db.collection("admin_config").document("admins").get().await()
            val config = snap.toObject(AdminAccessConfig::class.java)
            config?.emails?.any { it.trim().equals(email, ignoreCase = true) } == true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Records an authenticated user session in /user_telemetry/{uid}, creating the doc on first install
     * or incrementing sessionCount while preserving immutable firstSeenAt.
     */
    suspend fun recordUserSession(
        displayName: String,
        appVersion: String,
        locale: String,
    ): Result<Unit> {
        var docPath = "user_telemetry/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("user_telemetry").document(uid)
            docPath = docRef.path

            val cleanName = displayName.trim().ifBlank { "Sosia User" }.take(60)
            val cleanVersion = appVersion.trim().ifBlank { "1.0" }.take(30)
            val cleanLocale = locale.trim().ifBlank { "en" }.take(20)

            val snap = docRef.get().await()
            if (!snap.exists()) {
                val createPayload = mapOf(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "appVersion" to cleanVersion,
                    "locale" to cleanLocale,
                    "sessionCount" to 1L,
                    "totalAiScans" to 0L,
                    "totalDualCompares" to 0L,
                    "totalMatchInsights" to 0L,
                    "totalChatMessages" to 0L,
                    "estimatedInputTokens" to 0L,
                    "estimatedOutputTokens" to 0L,
                    "firstSeenAt" to FieldValue.serverTimestamp(),
                    "lastActiveAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(createPayload).await()
            } else {
                val updatePayload = mapOf(
                    "displayName" to cleanName,
                    "appVersion" to cleanVersion,
                    "locale" to cleanLocale,
                    "sessionCount" to FieldValue.increment(1L),
                    "lastActiveAt" to FieldValue.serverTimestamp(),
                )
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Appends an individual AI telemetry event and updates the calling user's cumulative counters.
     */
    suspend fun recordAiUsage(
        metrics: AiCallMetrics,
        displayName: String,
        appVersion: String,
        locale: String,
    ): Result<Unit> {
        var docPath = "ai_usage_events"
        return try {
            val uid = requireUserId()
            val eventRef = db.collection("ai_usage_events").document()
            docPath = eventRef.path

            val validOp = when (metrics.operation) {
                "face_scan", "dual_compare", "match_insight" -> metrics.operation
                else -> "face_scan"
            }
            val safeLatency = metrics.latencyMs.coerceIn(0L, 300_000L)
            val safeInTokens = metrics.inputTokens.coerceIn(0L, 500_000L)
            val safeOutTokens = metrics.outputTokens.coerceIn(0L, 500_000L)

            val eventPayload = mapOf(
                "userId" to uid,
                "operation" to validOp,
                "modelName" to metrics.modelName.trim().ifBlank { "gemini" }.take(80),
                "usedFallback" to metrics.usedFallback,
                "success" to metrics.success,
                "latencyMs" to safeLatency,
                "inputTokens" to safeInTokens,
                "outputTokens" to safeOutTokens,
                "createdAt" to FieldValue.serverTimestamp(),
            )
            eventRef.set(eventPayload).await()

            // Update user_telemetry counters cleanly
            val userRef = db.collection("user_telemetry").document(uid)
            docPath = userRef.path
            val snap = userRef.get().await()
            val scanInc = if (validOp == "face_scan") 1L else 0L
            val compareInc = if (validOp == "dual_compare") 1L else 0L
            val insightInc = if (validOp == "match_insight") 1L else 0L

            if (!snap.exists()) {
                userRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to displayName.trim().ifBlank { "Sosia User" }.take(60),
                        "appVersion" to appVersion.trim().ifBlank { "1.0" }.take(30),
                        "locale" to locale.trim().ifBlank { "en" }.take(20),
                        "sessionCount" to 1L,
                        "totalAiScans" to scanInc,
                        "totalDualCompares" to compareInc,
                        "totalMatchInsights" to insightInc,
                        "totalChatMessages" to 0L,
                        "estimatedInputTokens" to safeInTokens,
                        "estimatedOutputTokens" to safeOutTokens,
                        "firstSeenAt" to FieldValue.serverTimestamp(),
                        "lastActiveAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "estimatedInputTokens" to FieldValue.increment(safeInTokens),
                    "estimatedOutputTokens" to FieldValue.increment(safeOutTokens),
                    "lastActiveAt" to FieldValue.serverTimestamp(),
                )
                if (scanInc > 0L) updates["totalAiScans"] = FieldValue.increment(scanInc)
                if (compareInc > 0L) updates["totalDualCompares"] = FieldValue.increment(compareInc)
                if (insightInc > 0L) updates["totalMatchInsights"] = FieldValue.increment(insightInc)
                userRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordChatMessageSent(): Result<Unit> {
        var docPath = "user_telemetry/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("user_telemetry").document(uid)
            docPath = userRef.path
            val snap = userRef.get().await()
            if (snap.exists()) {
                userRef.update(
                    mapOf(
                        "totalChatMessages" to FieldValue.increment(1L),
                        "lastActiveAt" to FieldValue.serverTimestamp(),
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

    // ==================== ADMIN-ONLY QUERIES & MUTATIONS ====================

    fun observeAllUserTelemetry(): Flow<List<UserTelemetry>> = flow {
        val uid = requireUserId()
        val path = "user_telemetry"
        emitAll(
            db.collection(path)
                .limit(500)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        UserTelemetry::class.java,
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

    fun observeAiUsageEvents(): Flow<List<AiUsageEvent>> = flow {
        val uid = requireUserId()
        val path = "ai_usage_events"
        emitAll(
            db.collection(path)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(500)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AiUsageEvent::class.java,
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

    fun observeAllProfilesForAdmin(): Flow<List<SosiaProfile>> = flow {
        val uid = requireUserId()
        val path = "sosia_profiles"
        emitAll(
            db.collection(path)
                .limit(500)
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

    fun observeContentReports(): Flow<List<ContentReportRecord>> = flow {
        val uid = requireUserId()
        val path = "content_reports"
        emitAll(
            db.collection(path)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ContentReportRecord::class.java,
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

    fun observeAdminAccessConfig(): Flow<AdminAccessConfig> = flow {
        val uid = requireUserId()
        val path = "admin_config/admins"
        emitAll(
            db.collection("admin_config")
                .document("admins")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            AdminAccessConfig::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        ) ?: AdminAccessConfig()
                    } else {
                        AdminAccessConfig()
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
                    emit(AdminAccessConfig())
                },
        )
    }

    suspend fun saveFeatureFlags(
        flags: AppFeatureFlags,
        adminEmail: String,
    ): Result<Unit> {
        val path = "app_config/feature_flags"
        return try {
            requireUserId()
            val validTheme = when (flags.designSystemTheme.trim().lowercase(Locale.US)) {
                DESIGN_SYSTEM_TINDER -> DESIGN_SYSTEM_TINDER
                DESIGN_SYSTEM_MATCHA -> DESIGN_SYSTEM_MATCHA
                else -> DESIGN_SYSTEM_SOSIA_EDITORIAL
            }
            val payload = mapOf(
                "aiScanEnabled" to flags.aiScanEnabled,
                "dualCompareEnabled" to flags.dualCompareEnabled,
                "playfulEstimatesEnabled" to flags.playfulEstimatesEnabled,
                "globalAtlasEnabled" to flags.globalAtlasEnabled,
                "lookalikeChatEnabled" to flags.lookalikeChatEnabled,
                "autoPublishFirstScanEnabled" to flags.autoPublishFirstScanEnabled,
                "launchBoostVirtualProfilesEnabled" to flags.launchBoostVirtualProfilesEnabled,
                "bannerAdsEnabled" to flags.bannerAdsEnabled,
                "rewardedAdsEnabled" to flags.rewardedAdsEnabled,
                "loyaltyEnabled" to flags.loyaltyEnabled,
                "maintenanceMode" to flags.maintenanceMode,
                "dailyScanLimitPerUser" to flags.dailyScanLimitPerUser.coerceIn(0L, 1000L),
                "designSystemTheme" to validTheme,
                "updatedBy" to adminEmail.trim().ifBlank { "admin" }.take(120),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("app_config").document("feature_flags").set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveAdminEmails(
        emails: List<String>,
        adminEmail: String,
    ): Result<Unit> {
        val path = "admin_config/admins"
        return try {
            requireUserId()
            val normalized = emails
                .map { it.trim().lowercase(Locale.US) }
                .filter { it.length in 3..120 && it.contains("@") && it != ROOT_ADMIN_EMAIL }
                .distinct()
                .take(20)
            val payload = mapOf(
                "emails" to normalized,
                "updatedBy" to adminEmail.trim().ifBlank { "admin" }.take(120),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("admin_config").document("admins").set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun resolveContentReport(reportId: String): Result<Unit> {
        val path = "content_reports/$reportId"
        return try {
            requireUserId()
            require(reportId.isNotBlank()) { "Report ID is blank." }
            db.collection("content_reports").document(reportId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
