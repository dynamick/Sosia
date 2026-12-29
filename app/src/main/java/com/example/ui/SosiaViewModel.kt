package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.ActiveChatTarget
import com.example.data.AdminFirestoreRepository
import com.example.data.AiCallMetrics
import com.example.data.AppFeatureFlags
import com.example.data.BlockedUser
import com.example.data.DeviceLocationHelper
import com.example.data.DualComparisonResult
import com.example.data.FaceScan
import com.example.data.FacialAnalysisResult
import com.example.data.FacialSimilarityCalculator
import com.example.data.GlobalSosiaMatch
import com.example.data.ImageStorageHelper
import com.example.data.LoyaltyCalculator
import com.example.data.LoyaltyTier
import com.example.data.MatchGenderFilter
import com.example.data.ROOT_ADMIN_EMAIL
import com.example.data.ReportReason
import com.example.data.ReportTargetType
import com.example.data.SosiaAiRepository
import com.example.data.SosiaChat
import com.example.data.SosiaChatMessage
import com.example.data.SosiaFirestoreRepository
import com.example.data.SosiaProfile
import com.example.data.UserLoyaltyStatus
import com.example.data.VirtualAtlasCatalog
import com.example.data.WORLD_CITY_PRESETS
import com.example.data.WorldCityPreset
import com.example.data.buildSosiaChatId
import com.example.loyalty.LoyaltyReminderManager
import com.example.ml.FACE_EMBEDDING_DIM
import com.example.ml.FaceMesh3DBuilder
import com.example.ml.FaceMesh3DData
import com.example.ml.OnDeviceFaceEngine
import com.example.ml.VOLUMETRIC_3D_DIM
import com.example.ml.VirtualAtlasEmbeddingStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val VM_TAG = "SosiaViewModel"
private const val STOP_TIMEOUT_MS = 5000L

sealed interface StreamState<out T> {
    data object Loading : StreamState<Nothing>
    data class Success<T>(val data: T) : StreamState<T>
    data class Error(val message: String) : StreamState<Nothing>
}

sealed interface AnalysisUiState {
    data object Idle : AnalysisUiState
    data object Analyzing : AnalysisUiState
    data class NoFaceDetected(val reason: String) : AnalysisUiState
    data class Success(val result: FacialAnalysisResult) : AnalysisUiState
    data class Error(val message: String) : AnalysisUiState
}

sealed interface DualCompareUiState {
    data object Idle : DualCompareUiState
    data object Comparing : DualCompareUiState
    data class Success(val result: DualComparisonResult) : DualCompareUiState
    data class Error(val message: String) : DualCompareUiState
}

sealed interface MatchInsightState {
    data object Idle : MatchInsightState
    data class Streaming(val text: String) : MatchInsightState
    data class Success(val text: String) : MatchInsightState
    data class Error(val message: String) : MatchInsightState
}

class SosiaViewModel(
    private val firestoreRepo: SosiaFirestoreRepository,
    val adminRepo: AdminFirestoreRepository,
    val currentUserId: String,
    val currentUserName: String,
    val currentUserEmail: String?,
    val currentUserAvatarUrl: String?,
    private val appVersion: String = "1.0",
    private val localeTag: String = Locale.getDefault().toLanguageTag(),
) : ViewModel() {

    private val aiRepo: SosiaAiRepository = SosiaAiRepository(
        onUsageRecorded = { metrics -> recordAiTelemetryAsync(metrics) },
    )

    private val _isAdmin = MutableStateFlow(
        currentUserEmail?.trim()?.equals(ROOT_ADMIN_EMAIL, ignoreCase = true) == true,
    )
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    val featureFlags: StateFlow<AppFeatureFlags> = adminRepo.observeFeatureFlags()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = AppFeatureFlags(),
        )

    init {
        viewModelScope.launch {
            adminRepo.recordUserSession(
                displayName = currentUserName,
                appVersion = appVersion,
                locale = localeTag,
            )
            if (!_isAdmin.value) {
                _isAdmin.value = adminRepo.verifyAdminAccess()
            }
        }
    }

    private fun recordAiTelemetryAsync(metrics: AiCallMetrics) {
        viewModelScope.launch {
            adminRepo.recordAiUsage(
                metrics = metrics,
                displayName = currentUserName,
                appVersion = appVersion,
                locale = localeTag,
            )
        }
    }

    private val _remainingDailyScans = MutableStateFlow<Int?>(null)
    val remainingDailyScans: StateFlow<Int?> = _remainingDailyScans.asStateFlow()

    private val _bonusScansToday = MutableStateFlow(0)
    val bonusScansToday: StateFlow<Int> = _bonusScansToday.asStateFlow()

    private val _showDailyLimitRewardDialog = MutableStateFlow(false)
    val showDailyLimitRewardDialog: StateFlow<Boolean> = _showDailyLimitRewardDialog.asStateFlow()

    private var pendingQuotaPhotoUri: Uri? = null

    private fun todayQuotaDateKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun hasRemainingDailyScan(context: Context): Boolean {
        val limit = featureFlags.value.dailyScanLimitPerUser
        if (limit <= 0L || _isAdmin.value) return true
        val prefs = context.applicationContext.getSharedPreferences("sosia_quota_prefs", Context.MODE_PRIVATE)
        val today = todayQuotaDateKey()
        val used = prefs.getInt("scans_${currentUserId}_$today", 0)
        val bonus = prefs.getInt("bonus_scans_${currentUserId}_$today", 0)
        return used < limit.toInt() + bonus
    }

    fun promptDailyLimitReached(context: Context) {
        val appContext = context.applicationContext
        val flags = featureFlags.value
        refreshDailyQuota(appContext)
        if (flags.rewardedAdsEnabled) {
            _showDailyLimitRewardDialog.value = true
        } else {
            val dailyLimit = flags.dailyScanLimitPerUser.toInt()
            _statusBanner.value = if (dailyLimit == 1) {
                appContext.getString(R.string.flag_daily_limit_reached_single)
            } else {
                appContext.getString(R.string.flag_daily_limit_reached, dailyLimit)
            }
        }
    }

    fun refreshDailyQuota(context: Context) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences("sosia_quota_prefs", Context.MODE_PRIVATE)
        val today = todayQuotaDateKey()
        val used = prefs.getInt("scans_${currentUserId}_$today", 0)
        val bonus = prefs.getInt("bonus_scans_${currentUserId}_$today", 0)
        _bonusScansToday.value = bonus

        val limit = featureFlags.value.dailyScanLimitPerUser
        _remainingDailyScans.value = if (limit <= 0L || _isAdmin.value) {
            null
        } else {
            (limit.toInt() + bonus - used).coerceAtLeast(0)
        }
    }

    fun grantRewardedBonusScan(context: Context) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences("sosia_quota_prefs", Context.MODE_PRIVATE)
        val today = todayQuotaDateKey()
        val bonusKey = "bonus_scans_${currentUserId}_$today"
        val currentBonus = prefs.getInt(bonusKey, 0)
        prefs.edit().putInt(bonusKey, currentBonus + 1).apply()
        refreshDailyQuota(appContext)
        _showDailyLimitRewardDialog.value = false
        _statusBanner.value = appContext.getString(R.string.ads_rewarded_earned_banner)
        val pendingUri = pendingQuotaPhotoUri
        pendingQuotaPhotoUri = null
        if (pendingUri != null) {
            analyzeSelectedPhoto(appContext, pendingUri)
        }
    }

    fun dismissDailyLimitRewardDialog() {
        pendingQuotaPhotoUri = null
        _showDailyLimitRewardDialog.value = false
    }

    fun showTransientBanner(message: String) {
        _statusBanner.value = message
    }

    private fun checkAndConsumeDailyScanQuota(context: Context): Boolean {
        val limit = featureFlags.value.dailyScanLimitPerUser
        if (limit <= 0L || _isAdmin.value) {
            refreshDailyQuota(context)
            return true
        }
        val prefs = context.getSharedPreferences("sosia_quota_prefs", Context.MODE_PRIVATE)
        val today = todayQuotaDateKey()
        val usedKey = "scans_${currentUserId}_$today"
        val bonusKey = "bonus_scans_${currentUserId}_$today"
        val used = prefs.getInt(usedKey, 0)
        val bonus = prefs.getInt(bonusKey, 0)
        if (used >= limit.toInt() + bonus) {
            refreshDailyQuota(context)
            return false
        }
        prefs.edit().putInt(usedKey, used + 1).apply()
        refreshDailyQuota(context)
        return true
    }

    private fun refundDailyScanQuota(context: Context) {
        val limit = featureFlags.value.dailyScanLimitPerUser
        if (limit <= 0L || _isAdmin.value) return
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences("sosia_quota_prefs", Context.MODE_PRIVATE)
        val today = todayQuotaDateKey()
        val usedKey = "scans_${currentUserId}_$today"
        val used = prefs.getInt(usedKey, 0)
        if (used > 0) {
            prefs.edit().putInt(usedKey, used - 1).apply()
            refreshDailyQuota(appContext)
        }
    }

    private val rawPublicProfilesState: StateFlow<StreamState<List<SosiaProfile>>> =
        firestoreRepo.observePublicProfiles()
            .map<List<SosiaProfile>, StreamState<List<SosiaProfile>>> { StreamState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(VM_TAG, "Error observing global profiles", rootError)
                emit(StreamState.Error(rootError.message ?: "Failed to load global profiles"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = StreamState.Loading,
            )

    val publicProfilesState: StateFlow<StreamState<List<SosiaProfile>>> = combine(
        rawPublicProfilesState,
        featureFlags,
        VirtualAtlasEmbeddingStore.embeddings,
        VirtualAtlasEmbeddingStore.volumetric3dVectors,
    ) { realState, flags, virtualEmbeddings, virtualVolumetric3d ->
        when (realState) {
            is StreamState.Success -> {
                if (flags.launchBoostVirtualProfilesEnabled) {
                    val realIds = realState.data.map { it.userId }.toSet()
                    val virtualProfiles = VirtualAtlasCatalog.profiles
                        .filterNot { it.userId in realIds }
                        .map { vp ->
                            val validEmb = virtualEmbeddings[vp.userId]?.takeIf { it.size == FACE_EMBEDDING_DIM }
                            val validVol = virtualVolumetric3d[vp.userId]?.takeIf { it.size == VOLUMETRIC_3D_DIM }
                            if (validEmb != null || validVol != null) {
                                vp.copy(
                                    faceEmbedding = validEmb ?: vp.faceEmbedding,
                                    volumetric3dVector = validVol ?: vp.volumetric3dVector,
                                )
                            } else {
                                vp
                            }
                        }
                    StreamState.Success(realState.data + virtualProfiles)
                } else {
                    realState
                }
            }
            else -> realState
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = StreamState.Loading,
    )

    val ownProfileState: StateFlow<StreamState<SosiaProfile?>> =
        firestoreRepo.observeOwnProfile(currentUserId)
            .map<SosiaProfile?, StreamState<SosiaProfile?>> { StreamState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(VM_TAG, "Error observing own profile", rootError)
                emit(StreamState.Error(rootError.message ?: "Failed to load your profile"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = StreamState.Loading,
            )

    val scansState: StateFlow<StreamState<List<FaceScan>>> =
        firestoreRepo.observeScans(currentUserId)
            .map<List<FaceScan>, StreamState<List<FaceScan>>> { StreamState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(VM_TAG, "Error observing scans", rootError)
                emit(StreamState.Error(rootError.message ?: "Failed to load scan history"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = StreamState.Loading,
            )

    val userChatsState: StateFlow<StreamState<List<SosiaChat>>> = combine(
        firestoreRepo.observeUserChats(currentUserId)
            .map<List<SosiaChat>, StreamState<List<SosiaChat>>> { StreamState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(VM_TAG, "Error observing user chats", rootError)
                emit(StreamState.Error(rootError.message ?: "Failed to load chats"))
            },
        featureFlags,
    ) { chatsStream, flags ->
        when (chatsStream) {
            is StreamState.Success -> {
                if (flags.launchBoostVirtualProfilesEnabled) {
                    chatsStream
                } else {
                    val active = _activeChatTarget.value
                    if (active != null && VirtualAtlasCatalog.isVirtualProfileId(active.otherUserId)) {
                        _activeChatTarget.value = null
                    }
                    StreamState.Success(
                        chatsStream.data.filterNot { chat ->
                            VirtualAtlasCatalog.isVirtualProfileId(chat.otherUserId(currentUserId))
                        },
                    )
                }
            }
            else -> chatsStream
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = StreamState.Loading,
    )

    private val _activeChatTarget = MutableStateFlow<ActiveChatTarget?>(null)
    val activeChatTarget: StateFlow<ActiveChatTarget?> = _activeChatTarget.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeChatMessagesState: StateFlow<StreamState<List<SosiaChatMessage>>> =
        _activeChatTarget
            .flatMapLatest { target ->
                if (target == null) {
                    flowOf(StreamState.Success(emptyList()))
                } else {
                    firestoreRepo.observeChatMessages(target.chatId)
                        .map<List<SosiaChatMessage>, StreamState<List<SosiaChatMessage>>> {
                            StreamState.Success(it)
                        }
                        .catch { error ->
                            val firestoreError = generateSequence(error) { it.cause }
                                .filterIsInstance<FirebaseFirestoreException>()
                                .firstOrNull()
                            if (firestoreError == null && error is CancellationException) throw error
                            val rootError = firestoreError ?: error
                            Log.w(VM_TAG, "Error observing chat messages", rootError)
                            emit(StreamState.Error(rootError.message ?: "Failed to load messages"))
                        }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = StreamState.Loading,
            )

    val blockedUsersState: StateFlow<StreamState<List<BlockedUser>>> =
        firestoreRepo.observeBlockedUsers(currentUserId)
            .map<List<BlockedUser>, StreamState<List<BlockedUser>>> { StreamState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(VM_TAG, "Error observing blocked users", rootError)
                emit(StreamState.Error(rootError.message ?: "Failed to load blocked users"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = StreamState.Success(emptyList()),
            )

    val blockedUserIds: StateFlow<Set<String>> = blockedUsersState
        .map { state ->
            (state as? StreamState.Success)
                ?.data
                ?.map { it.blockedUserId }
                ?.toSet()
                .orEmpty()
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptySet(),
        )

    private val _isSendingMessage = MutableStateFlow(false)
    val isSendingMessage: StateFlow<Boolean> = _isSendingMessage.asStateFlow()

    private val _isDeletingAccount = MutableStateFlow(false)
    val isDeletingAccount: StateFlow<Boolean> = _isDeletingAccount.asStateFlow()

    private val _selectedPhotoUri = MutableStateFlow<Uri?>(null)
    val selectedPhotoUri: StateFlow<Uri?> = _selectedPhotoUri.asStateFlow()

    private val _restoredPhotoModel = MutableStateFlow<Any?>(null)
    val activePhotoModel: StateFlow<Any?> = combine(
        selectedPhotoUri,
        _restoredPhotoModel,
    ) { uri, restored ->
        uri ?: restored
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = null,
    )

    private val _selectedBitmap = MutableStateFlow<Bitmap?>(null)
    val selectedBitmap: StateFlow<Bitmap?> = _selectedBitmap.asStateFlow()

    private val _activeFaceMesh3d = MutableStateFlow<FaceMesh3DData?>(null)
    val activeFaceMesh3d: StateFlow<FaceMesh3DData?> = _activeFaceMesh3d.asStateFlow()

    private val _analysisState = MutableStateFlow<AnalysisUiState>(AnalysisUiState.Idle)
    val analysisState: StateFlow<AnalysisUiState> = _analysisState.asStateFlow()

    private val _showLandmarksOverlay = MutableStateFlow(true)
    val showLandmarksOverlay: StateFlow<Boolean> = _showLandmarksOverlay.asStateFlow()

    // Dual-face direct comparison state
    private val _comparePhotoAUri = MutableStateFlow<Uri?>(null)
    val comparePhotoAUri: StateFlow<Uri?> = _comparePhotoAUri.asStateFlow()

    private val _comparePhotoBUri = MutableStateFlow<Uri?>(null)
    val comparePhotoBUri: StateFlow<Uri?> = _comparePhotoBUri.asStateFlow()

    private val _dualCompareState = MutableStateFlow<DualCompareUiState>(DualCompareUiState.Idle)
    val dualCompareState: StateFlow<DualCompareUiState> = _dualCompareState.asStateFlow()

    // Global match AI streaming deep-dive state
    private val _matchInsightState = MutableStateFlow<MatchInsightState>(MatchInsightState.Idle)
    val matchInsightState: StateFlow<MatchInsightState> = _matchInsightState.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _isPublishingProfile = MutableStateFlow(false)
    val isPublishingProfile: StateFlow<Boolean> = _isPublishingProfile.asStateFlow()

    private var insightJob: Job? = null
    private var restoreJob: Job? = null
    private var autoPublishSuppressed: Boolean = false

    /**
     * Effective active facial analysis: either the current scan result, the user's published profile,
     * or their most recent saved scan.
     */
    val activeAnalysis: StateFlow<FacialAnalysisResult?> = combine(
        analysisState,
        ownProfileState,
        scansState,
    ) { current, ownProfile, scans ->
        when {
            current is AnalysisUiState.Success -> current.result
            ownProfile is StreamState.Success && ownProfile.data != null -> ownProfile.data.toAnalysisResult()
            scans is StreamState.Success && scans.data.isNotEmpty() -> scans.data.first().toAnalysisResult()
            else -> null
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = null,
    )

    private val _matchGenderFilter = MutableStateFlow(MatchGenderFilter.SAME_SEX)
    val matchGenderFilter: StateFlow<MatchGenderFilter> = _matchGenderFilter.asStateFlow()

    val globalMatches: StateFlow<List<GlobalSosiaMatch>> = combine(
        activeAnalysis,
        publicProfilesState,
        blockedUserIds,
        matchGenderFilter,
        ownProfileState,
    ) { analysis, profilesState, blockedIds, genderFilter, ownProfileStream ->
        val profiles = (profilesState as? StreamState.Success)
            ?.data
            .orEmpty()
            .filterNot { it.userId in blockedIds }
        if (analysis == null) {
            emptyList()
        } else {
            val ownGender = (ownProfileStream as? StreamState.Success)?.data?.gender.orEmpty()
            val fallbackGender = ownGender.ifBlank {
                FacialSimilarityCalculator.inferGenderFromDisplayName(currentUserName)
            }
            runCatching {
                FacialSimilarityCalculator.rankGlobalMatches(
                    query = analysis,
                    candidates = profiles,
                    excludeUserId = currentUserId,
                    genderFilter = genderFilter,
                    fallbackUserGender = fallbackGender,
                )
            }.getOrElse { emptyList() }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = emptyList(),
    )

    val loyaltyStatus: StateFlow<UserLoyaltyStatus> =
        firestoreRepo.observeLoyaltyStatus(currentUserId)
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(VM_TAG, "Error observing loyalty status", firestoreError ?: error)
                emit(UserLoyaltyStatus(userId = currentUserId))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UserLoyaltyStatus(userId = currentUserId),
            )

    private val _isClaimingCheckIn = MutableStateFlow(false)
    val isClaimingCheckIn: StateFlow<Boolean> = _isClaimingCheckIn.asStateFlow()

    private val _pendingAtlasMatchUserId = MutableStateFlow<String?>(null)
    val pendingAtlasMatchUserId: StateFlow<String?> = _pendingAtlasMatchUserId.asStateFlow()

    val dailySosiaMatch: StateFlow<GlobalSosiaMatch?> = combine(
        globalMatches,
        loyaltyStatus,
    ) { matches, _ ->
        LoyaltyCalculator.selectDailySosiaMatch(
            userId = currentUserId,
            todayIso = LoyaltyCalculator.todayIsoDate(),
            rankedMatches = matches,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = null,
    )

    fun requestOpenMatchInAtlas(userId: String) {
        _pendingAtlasMatchUserId.value = userId
    }

    fun consumePendingAtlasMatchUserId() {
        _pendingAtlasMatchUserId.value = null
    }

    fun shouldAutoUnlockInsight(match: GlobalSosiaMatch): Boolean {
        if (!featureFlags.value.loyaltyEnabled) return false
        val tier = loyaltyStatus.value.resolvedTier()
        if (tier.unlocksAllMatchesAutoInsight) return true
        val dailyId = dailySosiaMatch.value?.profile?.userId
        return tier.unlocksDailySosiaAutoInsight && dailyId != null && dailyId == match.profile.userId
    }

    fun performDailyCheckIn(context: Context) {
        if (!featureFlags.value.loyaltyEnabled || _isClaimingCheckIn.value) return
        val appContext = context.applicationContext
        val current = loyaltyStatus.value
        val todayIso = LoyaltyCalculator.todayIsoDate()
        val outcome = LoyaltyCalculator.applyCheckIn(
            current = current,
            userId = currentUserId,
            todayIso = todayIso,
        )
        if (outcome.alreadyCheckedInToday) {
            LoyaltyReminderManager.recordLocalCheckIn(
                appContext,
                outcome.updatedStatus.lastCheckInDate,
                outcome.updatedStatus.currentStreak,
            )
            return
        }

        _isClaimingCheckIn.value = true
        viewModelScope.launch {
            val saveResult = firestoreRepo.saveLoyaltyStatus(outcome.updatedStatus)
            _isClaimingCheckIn.value = false
            if (saveResult.isSuccess) {
                val tier = outcome.updatedStatus.resolvedTier()
                LoyaltyReminderManager.recordLocalCheckIn(
                    appContext,
                    outcome.updatedStatus.lastCheckInDate,
                    outcome.updatedStatus.currentStreak,
                )
                firestoreRepo.syncPublicProfileLoyalty(
                    tier = tier,
                    streakDays = outcome.updatedStatus.currentStreak,
                )
                _statusBanner.value = if (outcome.rankedUpTo != null) {
                    appContext.getString(
                        R.string.loyalty_rank_up_banner,
                        appContext.getString(outcome.rankedUpTo.labelRes),
                    )
                } else {
                    appContext.getString(
                        R.string.loyalty_checkin_success_banner,
                        outcome.updatedStatus.currentStreak,
                    )
                }
            } else {
                _statusBanner.value = saveResult.exceptionOrNull()?.localizedMessage
                    ?: appContext.getString(R.string.loyalty_checkin_failed_banner)
            }
        }
    }

    fun setMatchGenderFilter(filter: MatchGenderFilter) {
        _matchGenderFilter.value = filter
    }

    fun setAutoPublishEnabled(enabled: Boolean) {
        autoPublishSuppressed = !enabled
    }

    fun toggleLandmarksOverlay() {
        _showLandmarksOverlay.value = !_showLandmarksOverlay.value
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun clearMatchInsight() {
        insightJob?.cancel()
        _matchInsightState.value = MatchInsightState.Idle
    }

    fun analyzeSelectedPhoto(context: Context, uri: Uri) {
        val appContext = context.applicationContext
        val flags = featureFlags.value
        if (!flags.aiScanEnabled) {
            _statusBanner.value = appContext.getString(R.string.flag_disabled_scan_notice)
            return
        }
        if (!checkAndConsumeDailyScanQuota(appContext)) {
            if (flags.rewardedAdsEnabled) {
                pendingQuotaPhotoUri = uri
            }
            promptDailyLimitReached(appContext)
            return
        }
        restoreJob?.cancel()
        _selectedPhotoUri.value = uri
        _restoredPhotoModel.value = uri
        _activeFaceMesh3d.value = null
        _analysisState.value = AnalysisUiState.Analyzing
        viewModelScope.launch {
            try {
                val bitmap = withContext(Dispatchers.IO) {
                    ImageStorageHelper.decodeScaledBitmap(appContext, uri)
                }
                if (bitmap == null) {
                    refundDailyScanQuota(appContext)
                    _analysisState.value = AnalysisUiState.Error("Unable to read the selected image.")
                    return@launch
                }
                _selectedBitmap.value = bitmap

                // Step 1: On-device MediaPipe 478-landmark 3D detection + MobileFaceNet 192-D embedding.
                // Rejects photos without a clear face BEFORE invoking Gemini (zero API & quota waste).
                val onDevice = OnDeviceFaceEngine.analyzeBitmap(appContext, bitmap)
                if (onDevice != null && !onDevice.faceDetected) {
                    refundDailyScanQuota(appContext)
                    _analysisState.value = AnalysisUiState.NoFaceDetected(
                        "No clear human face detected. Try a front-facing, well-lit portrait.",
                    )
                    return@launch
                }

                // Step 2: Cloud Gemini editorial & appearance analysis (archetype, eye/hair, traits).
                val cloudAnalysis = aiRepo.analyzeFace(bitmap)
                if (!cloudAnalysis.faceDetected) {
                    _analysisState.value = AnalysisUiState.NoFaceDetected(
                        cloudAnalysis.noFaceReason
                            ?: "No clear human face detected. Try a front-facing, well-lit portrait.",
                    )
                    return@launch
                }

                // Step 3: Fuse pixel-accurate on-device landmarks, anthropometric geometry, and 192-D embedding.
                val hasValidOnDeviceEmbedding =
                    onDevice != null && onDevice.faceDetected && onDevice.faceEmbedding.size == FACE_EMBEDDING_DIM
                val analysis = if (onDevice != null && onDevice.faceDetected) {
                    cloudAnalysis.copy(
                        landmarkCoords = onDevice.landmarkCoords18.takeIf { it.size == 18 }
                            ?: cloudAnalysis.landmarkCoords,
                        featureVector = FacialSimilarityCalculator.blendGeometricVectors(
                            onDeviceVector8 = onDevice.geometricVector8,
                            cloudVector8 = cloudAnalysis.featureVector,
                        ),
                        volumetric3dVector = onDevice.volumetric3dVector12.takeIf { it.size == VOLUMETRIC_3D_DIM }
                            ?: cloudAnalysis.volumetric3dVector,
                        faceEmbedding = onDevice.faceEmbedding.takeIf { it.size == FACE_EMBEDDING_DIM }
                            ?: cloudAnalysis.faceEmbedding,
                    )
                } else {
                    cloudAnalysis
                }

                val faceMesh3d = onDevice?.faceMesh3d
                    ?: runCatching {
                        FaceMesh3DBuilder.buildFallbackFromNineLandmarks(analysis.landmarkCoords)
                    }.getOrNull()
                _activeFaceMesh3d.value = faceMesh3d
                _analysisState.value = AnalysisUiState.Success(analysis)

                val savedFile = withContext(Dispatchers.IO) {
                    val filename = ImageStorageHelper.saveScanThumbnail(appContext, bitmap)
                    ImageStorageHelper.savePlayfulProfile(appContext, filename, analysis.playfulProfile)
                    ImageStorageHelper.saveFaceMesh3D(appContext, filename, faceMesh3d)
                    filename
                }
                val candidates = (publicProfilesState.value as? StreamState.Success)?.data.orEmpty()
                val topMatch = FacialSimilarityCalculator
                    .rankGlobalMatches(
                        query = analysis,
                        candidates = candidates,
                        excludeUserId = currentUserId,
                        genderFilter = MatchGenderFilter.SAME_SEX,
                        fallbackUserGender = FacialSimilarityCalculator.inferGenderFromDisplayName(currentUserName),
                    )
                    .firstOrNull()

                val saveResult = firestoreRepo.saveScan(
                    analysis = analysis,
                    topMatchScore = topMatch?.similarityPercent ?: 0,
                    topMatchName = topMatch?.profile?.displayName,
                    localPhotoPath = savedFile,
                )

                // Automatically publish to the Global Atlas on the first scan (when no profile exists yet)
                val existingOwnProfile = when (val ownState = ownProfileState.value) {
                    is StreamState.Success -> ownState.data
                    else -> firestoreRepo.fetchOwnProfileOnce()
                }
                val canAutoPublish = flags.autoPublishFirstScanEnabled && flags.globalAtlasEnabled
                if (existingOwnProfile == null && !autoPublishSuppressed && canAutoPublish) {
                    val cityPreset = if (DeviceLocationHelper.hasCoarseLocationPermission(appContext)) {
                        DeviceLocationHelper.detectCurrentCity(appContext)
                            ?: DeviceLocationHelper.fallbackCityForLocale()
                    } else {
                        DeviceLocationHelper.fallbackCityForLocale()
                    }
                    val portraitBase64 = withContext(Dispatchers.IO) {
                        ImageStorageHelper.encodePortraitBase64(bitmap)
                    }
                    val currentLoyalty = loyaltyStatus.value
                    val publishResult = firestoreRepo.publishOrUpdateProfile(
                        displayName = currentUserName.ifBlank { "Sosia Explorer" },
                        cityPreset = cityPreset,
                        analysis = analysis,
                        avatarUrl = currentUserAvatarUrl,
                        portraitBase64 = portraitBase64,
                        existingProfile = null,
                        isPublic = true,
                        loyaltyTier = currentLoyalty.takeIf { it.totalCheckIns > 0 }?.resolvedTier(),
                        loyaltyStreakDays = currentLoyalty.takeIf { it.totalCheckIns > 0 }?.currentStreak,
                    )
                    if (publishResult.isSuccess) {
                        _statusBanner.value = appContext.getString(
                            R.string.scan_auto_published_banner,
                            cityPreset.label,
                        )
                    } else if (saveResult.isFailure) {
                        _statusBanner.value = "Analysis ready, but could not sync scan to history."
                    }
                } else if (saveResult.isFailure) {
                    _statusBanner.value = "Analysis ready, but could not sync scan to history."
                }

                if (hasValidOnDeviceEmbedding) {
                    VirtualAtlasEmbeddingStore.ensureIndexed(appContext)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: OutOfMemoryError) {
                refundDailyScanQuota(appContext)
                Log.e(VM_TAG, "Photo analysis ran out of memory", e)
                _analysisState.value = AnalysisUiState.Error(
                    "Image is too large for available memory. Please try another photo.",
                )
            } catch (t: Throwable) {
                refundDailyScanQuota(appContext)
                Log.e(VM_TAG, "Photo analysis failed", t)
                _analysisState.value = AnalysisUiState.Error(
                    t.localizedMessage ?: "AI facial landmark analysis failed. Please try again.",
                )
            }
        }
    }

    fun restoreLatestScanIfNeeded(context: Context) {
        val appContext = context.applicationContext
        VirtualAtlasEmbeddingStore.loadCachedOnly(appContext)
        val scansStream = scansState.value
        val ownProfileStream = ownProfileState.value
        val ownProfile = (ownProfileStream as? StreamState.Success)?.data

        // If analysis was already restored from a scan whose local photo was missing (e.g. new device),
        // hydrate the portrait from the published cloud profile once it finishes loading.
        if (_analysisState.value is AnalysisUiState.Success) {
            if (_selectedPhotoUri.value == null && _restoredPhotoModel.value == null && ownProfile != null) {
                _restoredPhotoModel.value = VirtualAtlasCatalog.resolvePortraitModel(
                    portraitBase64 = ownProfile.portraitBase64,
                    avatarUrl = ownProfile.avatarUrl,
                )
            }
            if (_selectedBitmap.value == null && ownProfile?.portraitBase64 != null) {
                val base64 = ownProfile.portraitBase64
                val restoredResult = (_analysisState.value as? AnalysisUiState.Success)?.result
                viewModelScope.launch {
                    val bmp = withContext(Dispatchers.IO) {
                        ImageStorageHelper.decodePortraitBase64Bitmap(base64)
                    }
                    if (bmp != null && _selectedBitmap.value == null) {
                        _selectedBitmap.value = bmp
                        if (_activeFaceMesh3d.value == null && restoredResult != null) {
                            _activeFaceMesh3d.value = runCatching {
                                FaceMesh3DBuilder.buildFallbackFromNineLandmarks(restoredResult.landmarkCoords)
                            }.getOrNull()
                        }
                    }
                }
            }
            return
        }

        if (_analysisState.value !is AnalysisUiState.Idle) return

        val latestScan = (scansStream as? StreamState.Success)?.data?.firstOrNull()
        if (latestScan != null) {
            if (restoreJob?.isActive == true) return
            restoreJob = viewModelScope.launch {
                val currentOwnProfile = (ownProfileState.value as? StreamState.Success)?.data ?: ownProfile
                val (localFile, cachedPlayful, cachedMesh, textureBitmap) = withContext(Dispatchers.IO) {
                    val file = ImageStorageHelper.resolveScanFile(appContext, latestScan.localPhotoPath)
                    val playful = ImageStorageHelper.loadPlayfulProfile(appContext, latestScan.localPhotoPath)
                    val mesh = ImageStorageHelper.loadFaceMesh3D(appContext, latestScan.localPhotoPath)
                    val bmp = ImageStorageHelper.decodeFileBitmapForTexture(file)
                        ?: ImageStorageHelper.decodePortraitBase64Bitmap(currentOwnProfile?.portraitBase64)
                    RestorePayload(file, playful, mesh, bmp)
                }
                if (_analysisState.value !is AnalysisUiState.Idle) return@launch
                val resolvedOwnProfile = (ownProfileState.value as? StreamState.Success)?.data ?: currentOwnProfile
                val localUri = localFile?.let { Uri.fromFile(it) }
                _selectedPhotoUri.value = localUri
                _restoredPhotoModel.value = localUri
                    ?: resolvedOwnProfile?.let {
                        VirtualAtlasCatalog.resolvePortraitModel(
                            portraitBase64 = it.portraitBase64,
                            avatarUrl = it.avatarUrl,
                        )
                    }
                val restored = latestScan.toAnalysisResult().copy(playfulProfile = cachedPlayful)
                _selectedBitmap.value = textureBitmap
                _activeFaceMesh3d.value = cachedMesh
                    ?: runCatching {
                        FaceMesh3DBuilder.buildFallbackFromNineLandmarks(restored.landmarkCoords)
                    }.getOrNull()
                _analysisState.value = AnalysisUiState.Success(restored)
            }
            return
        }

        if (scansStream !is StreamState.Loading && ownProfile != null && ownProfile.featureVector.size == 8) {
            _restoredPhotoModel.value = VirtualAtlasCatalog.resolvePortraitModel(
                portraitBase64 = ownProfile.portraitBase64,
                avatarUrl = ownProfile.avatarUrl,
            )
            val restored = ownProfile.toAnalysisResult()
            _activeFaceMesh3d.value = runCatching {
                FaceMesh3DBuilder.buildFallbackFromNineLandmarks(restored.landmarkCoords)
            }.getOrNull()
            if (ownProfile.portraitBase64 != null) {
                val base64 = ownProfile.portraitBase64
                viewModelScope.launch {
                    val bmp = withContext(Dispatchers.IO) {
                        ImageStorageHelper.decodePortraitBase64Bitmap(base64)
                    }
                    if (bmp != null) _selectedBitmap.value = bmp
                }
            }
            _analysisState.value = AnalysisUiState.Success(restored)
        }
    }

    private data class RestorePayload(
        val file: java.io.File?,
        val playful: com.example.data.PlayfulPortraitProfile?,
        val mesh: FaceMesh3DData?,
        val textureBitmap: Bitmap?,
    )

    fun loadHistoricalScan(context: Context, scan: FaceScan) {
        restoreJob?.cancel()
        val appContext = context.applicationContext
        val ownProfile = (ownProfileState.value as? StreamState.Success)?.data
        val restoredBase = scan.toAnalysisResult()
        _analysisState.value = AnalysisUiState.Success(restoredBase)
        restoreJob = viewModelScope.launch {
            val payload = withContext(Dispatchers.IO) {
                val file = ImageStorageHelper.resolveScanFile(appContext, scan.localPhotoPath)
                val playful = ImageStorageHelper.loadPlayfulProfile(appContext, scan.localPhotoPath)
                val mesh = ImageStorageHelper.loadFaceMesh3D(appContext, scan.localPhotoPath)
                val bmp = ImageStorageHelper.decodeFileBitmapForTexture(file)
                    ?: ImageStorageHelper.decodePortraitBase64Bitmap(ownProfile?.portraitBase64)
                RestorePayload(file, playful, mesh, bmp)
            }
            val localUri = payload.file?.let { Uri.fromFile(it) }
            _selectedPhotoUri.value = localUri
            _restoredPhotoModel.value = localUri
                ?: ownProfile?.let {
                    VirtualAtlasCatalog.resolvePortraitModel(
                        portraitBase64 = it.portraitBase64,
                        avatarUrl = it.avatarUrl,
                    )
                }
            _selectedBitmap.value = payload.textureBitmap
            _activeFaceMesh3d.value = payload.mesh
                ?: runCatching {
                    FaceMesh3DBuilder.buildFallbackFromNineLandmarks(restoredBase.landmarkCoords)
                }.getOrNull()
            _analysisState.value = AnalysisUiState.Success(
                restoredBase.copy(playfulProfile = payload.playful),
            )
        }
    }

    fun setComparePhotoA(uri: Uri) {
        _comparePhotoAUri.value = uri
        _dualCompareState.value = DualCompareUiState.Idle
    }

    fun setComparePhotoB(uri: Uri) {
        _comparePhotoBUri.value = uri
        _dualCompareState.value = DualCompareUiState.Idle
    }

    fun runDualComparison(context: Context) {
        val appContext = context.applicationContext
        if (!featureFlags.value.dualCompareEnabled) {
            _statusBanner.value = appContext.getString(R.string.flag_disabled_compare_notice)
            return
        }
        val uriA = _comparePhotoAUri.value
        val uriB = _comparePhotoBUri.value
        if (uriA == null || uriB == null) {
            _dualCompareState.value = DualCompareUiState.Error("Select both Portrait A and Portrait B first.")
            return
        }
        _dualCompareState.value = DualCompareUiState.Comparing
        viewModelScope.launch {
            try {
                val (bmpA, bmpB) = withContext(Dispatchers.IO) {
                    ImageStorageHelper.decodeScaledBitmap(appContext, uriA) to
                        ImageStorageHelper.decodeScaledBitmap(appContext, uriB)
                }
                if (bmpA == null || bmpB == null) {
                    _dualCompareState.value = DualCompareUiState.Error("Could not decode one of the selected photos.")
                    return@launch
                }
                val onDeviceA = OnDeviceFaceEngine.analyzeBitmap(appContext, bmpA)
                val onDeviceB = OnDeviceFaceEngine.analyzeBitmap(appContext, bmpB)
                if ((onDeviceA != null && !onDeviceA.faceDetected) ||
                    (onDeviceB != null && !onDeviceB.faceDetected)
                ) {
                    _dualCompareState.value = DualCompareUiState.Success(
                        DualComparisonResult(
                            bothFacesDetected = false,
                            similarityPercent = 0,
                            verdictTitle = "Face Not Detected",
                            explanation = "Please make sure both photos show a clear, front-facing human face.",
                            sharedLandmarks = emptyList(),
                            keyDifferences = emptyList(),
                        ),
                    )
                    return@launch
                }

                val cloudResult = aiRepo.compareTwoFaces(bmpA, bmpB)
                val embeddingScore = if (onDeviceA != null && onDeviceB != null) {
                    FacialSimilarityCalculator.calibratedEmbeddingScore(
                        onDeviceA.faceEmbedding,
                        onDeviceB.faceEmbedding,
                    )
                } else {
                    null
                }
                val volumetric3dScore = if (onDeviceA != null && onDeviceB != null) {
                    FacialSimilarityCalculator.calibratedVolumetric3dScore(
                        onDeviceA.volumetric3dVector12,
                        onDeviceB.volumetric3dVector12,
                    )
                } else {
                    null
                }
                val finalResult = if (cloudResult.bothFacesDetected && embeddingScore != null) {
                    val calibratedPercent = if (volumetric3dScore != null) {
                        (
                            (embeddingScore * 100.0 * 0.55) +
                                (volumetric3dScore * 100.0 * 0.15) +
                                (cloudResult.similarityPercent * 0.30)
                            ).roundToInt().coerceIn(8, 99)
                    } else {
                        (
                            (embeddingScore * 100.0 * 0.65) +
                                (cloudResult.similarityPercent * 0.35)
                            ).roundToInt().coerceIn(8, 99)
                    }
                    cloudResult.copy(similarityPercent = calibratedPercent)
                } else if (cloudResult.bothFacesDetected && volumetric3dScore != null) {
                    val calibratedPercent = (
                        (volumetric3dScore * 100.0 * 0.30) +
                            (cloudResult.similarityPercent * 0.70)
                        ).roundToInt().coerceIn(8, 99)
                    cloudResult.copy(similarityPercent = calibratedPercent)
                } else {
                    cloudResult
                }
                _dualCompareState.value = DualCompareUiState.Success(finalResult)
            } catch (e: CancellationException) {
                throw e
            } catch (e: OutOfMemoryError) {
                Log.e(VM_TAG, "Dual face comparison ran out of memory", e)
                _dualCompareState.value = DualCompareUiState.Error(
                    "Selected photos are too large for available memory. Please try smaller images.",
                )
            } catch (e: Exception) {
                Log.e(VM_TAG, "Dual face comparison failed", e)
                _dualCompareState.value = DualCompareUiState.Error(
                    e.localizedMessage ?: "Failed to compare portraits. Please try again.",
                )
            }
        }
    }

    fun explainMatchWithAi(match: GlobalSosiaMatch) {
        val scan = activeAnalysis.value ?: return
        insightJob?.cancel()
        insightJob = viewModelScope.launch {
            _matchInsightState.value = MatchInsightState.Streaming("")
            try {
                var finalText = ""
                aiRepo.streamGlobalMatchInsight(scan, match).collect { partial ->
                    finalText = partial
                    _matchInsightState.value = MatchInsightState.Streaming(partial)
                }
                if (finalText.isNotBlank()) {
                    _matchInsightState.value = MatchInsightState.Success(finalText)
                } else {
                    _matchInsightState.value = MatchInsightState.Error("No insight returned.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(VM_TAG, "Match insight streaming failed", e)
                _matchInsightState.value = MatchInsightState.Error(
                    e.localizedMessage ?: "Unable to generate AI match insight.",
                )
            }
        }
    }

    fun publishOwnProfile(
        context: Context,
        displayName: String,
        cityPreset: WorldCityPreset = WORLD_CITY_PRESETS.first(),
        isPublic: Boolean = true,
    ) {
        val analysis = activeAnalysis.value
        if (analysis == null) {
            _statusBanner.value = "Scan a portrait first to extract your facial landmarks."
            return
        }
        autoPublishSuppressed = false
        val appContext = context.applicationContext
        val existing = (ownProfileState.value as? StreamState.Success)?.data
        _isPublishingProfile.value = true
        viewModelScope.launch {
            val portraitBase64 = withContext(Dispatchers.IO) {
                try {
                    val currentBitmap = _selectedBitmap.value
                        ?: _selectedPhotoUri.value?.let { uri ->
                            ImageStorageHelper.decodeScaledBitmap(appContext, uri, maxDim = 320)
                        }
                    if (currentBitmap != null) {
                        ImageStorageHelper.encodePortraitBase64(currentBitmap)
                    } else {
                        existing?.portraitBase64
                    }
                } catch (_: OutOfMemoryError) {
                    existing?.portraitBase64
                } catch (_: Exception) {
                    existing?.portraitBase64
                }
            }

            val currentLoyalty = loyaltyStatus.value
            val result = firestoreRepo.publishOrUpdateProfile(
                displayName = displayName.ifBlank { currentUserName },
                cityPreset = cityPreset,
                analysis = analysis,
                avatarUrl = currentUserAvatarUrl,
                portraitBase64 = portraitBase64,
                existingProfile = existing,
                isPublic = isPublic,
                loyaltyTier = currentLoyalty.takeIf { it.totalCheckIns > 0 }?.resolvedTier(),
                loyaltyStreakDays = currentLoyalty.takeIf { it.totalCheckIns > 0 }?.currentStreak,
            )
            _isPublishingProfile.value = false
            _statusBanner.value = result.fold(
                onSuccess = {
                    if (existing == null) "Published to the Global Sosia Atlas."
                    else "Updated your Global Sosia signature."
                },
                onFailure = { it.localizedMessage ?: "Could not publish your profile." },
            )
        }
    }

    fun openChatWithMatch(match: GlobalSosiaMatch) {
        openChatWithProfile(match.profile, match.similarityPercent)
    }

    fun openChatWithProfile(profile: SosiaProfile, similarityPercent: Int = 0) {
        if (!featureFlags.value.lookalikeChatEnabled) return
        if (profile.userId.isBlank() || profile.userId == currentUserId) return
        val computedScore = if (similarityPercent > 0) {
            similarityPercent
        } else {
            globalMatches.value.firstOrNull { it.profile.userId == profile.userId }?.similarityPercent ?: 0
        }
        _activeChatTarget.value = ActiveChatTarget(
            chatId = buildSosiaChatId(currentUserId, profile.userId),
            otherUserId = profile.userId,
            otherDisplayName = profile.displayName,
            otherCity = "${profile.city}, ${profile.country}",
            otherPortraitBase64 = profile.portraitBase64,
            otherAvatarUrl = profile.avatarUrl,
            similarityPercent = computedScore,
        )
    }

    fun openExistingChat(chat: SosiaChat) {
        val otherUid = chat.otherUserId(currentUserId)
        if (otherUid.isBlank()) return
        val publicProfile = (publicProfilesState.value as? StreamState.Success)
            ?.data
            ?.firstOrNull { it.userId == otherUid }
        val liveScore = globalMatches.value
            .firstOrNull { it.profile.userId == otherUid }
            ?.similarityPercent
            ?: chat.similarityPercent
        _activeChatTarget.value = ActiveChatTarget(
            chatId = chat.id.ifBlank { buildSosiaChatId(currentUserId, otherUid) },
            otherUserId = otherUid,
            otherDisplayName = publicProfile?.displayName ?: chat.otherDisplayName(currentUserId),
            otherCity = publicProfile?.let { "${it.city}, ${it.country}" }
                ?: chat.otherCity(currentUserId),
            otherPortraitBase64 = publicProfile?.portraitBase64,
            otherAvatarUrl = publicProfile?.avatarUrl,
            similarityPercent = liveScore,
        )
    }

    fun closeActiveChat() {
        _activeChatTarget.value = null
    }

    fun sendChatMessage(text: String) {
        val target = _activeChatTarget.value ?: return
        if (text.isBlank() || _isSendingMessage.value) return
        val ownProfile = (ownProfileState.value as? StreamState.Success)?.data
        val senderName = ownProfile?.displayName?.takeIf { it.isNotBlank() } ?: currentUserName
        val senderCity = ownProfile?.let { "${it.city}, ${it.country}" }.orEmpty()

        _isSendingMessage.value = true
        viewModelScope.launch {
            val result = firestoreRepo.sendChatMessage(
                target = target,
                senderDisplayName = senderName,
                senderCity = senderCity,
                text = text,
            )
            _isSendingMessage.value = false
            if (result.isSuccess) {
                adminRepo.recordChatMessageSent()
            } else {
                _statusBanner.value = result.exceptionOrNull()?.localizedMessage
                    ?: "Failed to send message."
            }
        }
    }

    fun setProfileVisibility(isPublic: Boolean) {
        viewModelScope.launch {
            val result = firestoreRepo.setProfileVisibility(isPublic)
            if (result.isFailure) {
                _statusBanner.value = result.exceptionOrNull()?.localizedMessage
                    ?: "Failed to update visibility."
            }
        }
    }

    fun removeOwnProfile() {
        autoPublishSuppressed = true
        viewModelScope.launch {
            val result = firestoreRepo.deleteOwnProfile()
            _statusBanner.value = result.fold(
                onSuccess = { "Removed from the Global Directory." },
                onFailure = { it.localizedMessage ?: "Failed to remove profile." },
            )
        }
    }

    fun deleteScan(scanId: String) {
        viewModelScope.launch {
            val result = firestoreRepo.deleteScan(scanId)
            if (result.isFailure) {
                _statusBanner.value = result.exceptionOrNull()?.localizedMessage
                    ?: "Failed to delete scan."
            }
        }
    }

    fun blockUser(context: Context, targetUserId: String, displayName: String) {
        if (targetUserId.isBlank() || targetUserId == currentUserId) return
        val appContext = context.applicationContext
        viewModelScope.launch {
            val result = firestoreRepo.blockUser(targetUserId, displayName)
            if (result.isSuccess) {
                if (_activeChatTarget.value?.otherUserId == targetUserId) {
                    _activeChatTarget.value = null
                }
                _statusBanner.value = appContext.getString(R.string.safety_user_blocked, displayName)
            } else {
                _statusBanner.value = result.exceptionOrNull()?.localizedMessage
                    ?: appContext.getString(R.string.safety_action_failed)
            }
        }
    }

    fun unblockUser(context: Context, targetUserId: String) {
        if (targetUserId.isBlank()) return
        val appContext = context.applicationContext
        viewModelScope.launch {
            val result = firestoreRepo.unblockUser(targetUserId)
            if (result.isSuccess) {
                _statusBanner.value = appContext.getString(R.string.safety_user_unblocked)
            } else {
                _statusBanner.value = result.exceptionOrNull()?.localizedMessage
                    ?: appContext.getString(R.string.safety_action_failed)
            }
        }
    }

    fun reportContent(
        context: Context,
        reportedUserId: String,
        targetType: ReportTargetType,
        reason: ReportReason,
        targetId: String?,
        details: String?,
    ) {
        if (reportedUserId.isBlank() || reportedUserId == currentUserId) return
        val appContext = context.applicationContext
        viewModelScope.launch {
            val result = firestoreRepo.submitContentReport(
                reportedUserId = reportedUserId,
                targetType = targetType,
                reason = reason,
                targetId = targetId,
                details = details,
            )
            _statusBanner.value = if (result.isSuccess) {
                appContext.getString(R.string.safety_report_submitted)
            } else {
                result.exceptionOrNull()?.localizedMessage
                    ?: appContext.getString(R.string.safety_action_failed)
            }
        }
    }

    fun deleteAccountAndData(
        context: Context,
        onCompleted: () -> Unit,
    ) {
        if (_isDeletingAccount.value) return
        val appContext = context.applicationContext
        _isDeletingAccount.value = true
        viewModelScope.launch {
            try {
                // 1. Delete all user Firestore records (public profile, scans, blocklist)
                val dataResult = firestoreRepo.deleteAllUserData()
                if (dataResult.isFailure) {
                    _isDeletingAccount.value = false
                    _statusBanner.value = dataResult.exceptionOrNull()?.localizedMessage
                        ?: appContext.getString(R.string.safety_delete_failed)
                    return@launch
                }

                // 2. Wipe local thumbnails, captures, reminders & playful cache
                LoyaltyReminderManager.setReminderEnabled(appContext, false)
                withContext(Dispatchers.IO) {
                    ImageStorageHelper.clearAllLocalScans(appContext)
                }
                restoreJob?.cancel()
                _analysisState.value = AnalysisUiState.Idle
                _selectedPhotoUri.value = null
                _restoredPhotoModel.value = null
                _selectedBitmap.value = null

                // 3. Delete Firebase Auth account
                try {
                    Firebase.auth.currentUser?.delete()?.await()
                    _isDeletingAccount.value = false
                    onCompleted()
                } catch (_: FirebaseAuthRecentLoginRequiredException) {
                    _isDeletingAccount.value = false
                    _statusBanner.value = appContext.getString(R.string.safety_delete_reauth_required)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _isDeletingAccount.value = false
                    _statusBanner.value = e.localizedMessage
                        ?: appContext.getString(R.string.safety_delete_failed)
                }
            } catch (e: CancellationException) {
                _isDeletingAccount.value = false
                throw e
            }
        }
    }
}
