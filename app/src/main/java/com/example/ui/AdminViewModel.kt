package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AdminAccessConfig
import com.example.data.AdminDashboardSnapshot
import com.example.data.AdminFirestoreRepository
import com.example.data.AdminMetricsCalculator
import com.example.data.AppFeatureFlags
import com.example.data.ContentReportRecord
import com.example.data.ROOT_ADMIN_EMAIL
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale

private const val ADMIN_VM_TAG = "AdminViewModel"
private const val ADMIN_STOP_TIMEOUT_MS = 5000L

class AdminViewModel(
    private val adminRepo: AdminFirestoreRepository,
    val adminEmail: String,
) : ViewModel() {

    val dashboardState: StateFlow<StreamState<AdminDashboardSnapshot>> = combine(
        adminRepo.observeAllUserTelemetry(),
        adminRepo.observeAiUsageEvents(),
        adminRepo.observeAllProfilesForAdmin(),
    ) { users, events, profiles ->
        StreamState.Success(
            AdminMetricsCalculator.compute(
                users = users,
                events = events,
                profiles = profiles,
            ),
        ) as StreamState<AdminDashboardSnapshot>
    }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(ADMIN_VM_TAG, "Error loading admin telemetry", rootError)
            emit(StreamState.Error(rootError.message ?: "Admin analytics access denied or unavailable."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(ADMIN_STOP_TIMEOUT_MS),
            initialValue = StreamState.Loading,
        )

    val featureFlagsState: StateFlow<AppFeatureFlags> = adminRepo.observeFeatureFlags()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(ADMIN_STOP_TIMEOUT_MS),
            initialValue = AppFeatureFlags(),
        )

    val reportsState: StateFlow<StreamState<List<ContentReportRecord>>> = adminRepo.observeContentReports()
        .map<List<ContentReportRecord>, StreamState<List<ContentReportRecord>>> { StreamState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(ADMIN_VM_TAG, "Error loading moderation reports", rootError)
            emit(StreamState.Error(rootError.message ?: "Failed to load moderation reports."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(ADMIN_STOP_TIMEOUT_MS),
            initialValue = StreamState.Loading,
        )

    val adminAccessConfig: StateFlow<AdminAccessConfig> = adminRepo.observeAdminAccessConfig()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(ADMIN_STOP_TIMEOUT_MS),
            initialValue = AdminAccessConfig(),
        )

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _adminBanner = MutableStateFlow<String?>(null)
    val adminBanner: StateFlow<String?> = _adminBanner.asStateFlow()

    fun clearBanner() {
        _adminBanner.value = null
    }

    fun updateFlags(
        updated: AppFeatureFlags,
        successMessage: String,
        failureMessage: String,
    ) {
        if (_isSaving.value) return
        _isSaving.value = true
        viewModelScope.launch {
            val result = adminRepo.saveFeatureFlags(updated, adminEmail)
            _isSaving.value = false
            _adminBanner.value = result.fold(
                onSuccess = { successMessage },
                onFailure = { it.localizedMessage ?: failureMessage },
            )
        }
    }

    fun addCoAdminEmail(
        rawEmail: String,
        invalidMessage: String,
        successMessage: String,
        failureMessage: String,
    ) {
        val clean = rawEmail.trim().lowercase(Locale.US)
        if (clean.length !in 5..120 || !clean.contains("@") || !clean.contains(".") || clean == ROOT_ADMIN_EMAIL) {
            _adminBanner.value = invalidMessage
            return
        }
        val current = adminAccessConfig.value.emails
        if (current.any { it.equals(clean, ignoreCase = true) }) {
            _adminBanner.value = successMessage
            return
        }
        if (_isSaving.value) return
        _isSaving.value = true
        viewModelScope.launch {
            val result = adminRepo.saveAdminEmails(current + clean, adminEmail)
            _isSaving.value = false
            _adminBanner.value = result.fold(
                onSuccess = { successMessage },
                onFailure = { it.localizedMessage ?: failureMessage },
            )
        }
    }

    fun removeCoAdminEmail(
        emailToRemove: String,
        successMessage: String,
        failureMessage: String,
    ) {
        val current = adminAccessConfig.value.emails
        val remaining = current.filterNot { it.equals(emailToRemove, ignoreCase = true) }
        if (_isSaving.value) return
        _isSaving.value = true
        viewModelScope.launch {
            val result = adminRepo.saveAdminEmails(remaining, adminEmail)
            _isSaving.value = false
            _adminBanner.value = result.fold(
                onSuccess = { successMessage },
                onFailure = { it.localizedMessage ?: failureMessage },
            )
        }
    }

    fun resolveReport(
        reportId: String,
        successMessage: String,
        failureMessage: String,
    ) {
        viewModelScope.launch {
            val result = adminRepo.resolveContentReport(reportId)
            _adminBanner.value = result.fold(
                onSuccess = { successMessage },
                onFailure = { it.localizedMessage ?: failureMessage },
            )
        }
    }
}
