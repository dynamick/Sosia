package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Refresh
import com.example.ui.icons.AutoAwesome
import com.example.ui.icons.CameraAlt
import com.example.ui.icons.GridOn
import com.example.ui.icons.People
import com.example.ui.icons.PhotoLibrary
import com.example.ui.icons.Public
import com.example.ui.icons.SwapHoriz
import com.example.ui.icons.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.FEATURE_METRIC_LABEL_RES
import com.example.data.FacialAnalysisResult
import com.example.data.GlobalSosiaMatch
import com.example.data.ImageStorageHelper
import com.example.data.LoyaltyTier
import com.example.data.MatchGenderFilter
import com.example.data.SimilarityTier
import com.example.ui.AnalysisUiState
import com.example.ui.SosiaViewModel
import com.example.ui.StreamState
import android.content.Context
import com.example.ads.RewardedAdState
import com.example.ads.SosiaAdsManager
import com.example.ads.findActivity
import com.example.ui.components.DailyLimitRewardedDialog
import com.example.ui.components.FaceMask3DCard
import com.example.ui.components.FacialLandmarkOverlay
import com.example.ui.components.FirstScanConsentDialog
import com.example.ui.components.LoyaltyRankBadge
import com.example.ui.components.PlayfulPortraitCard
import com.example.ui.components.RewardedExtraScanCard
import com.example.ui.components.ScanLoyaltyCompactBanner
import com.example.ui.theme.LocalSosiaDesignTokens
import kotlin.math.roundToInt

private enum class PendingScanAction { CAMERA, GALLERY }

@Composable
fun ScanScreen(
    viewModel: SosiaViewModel,
    onOpenGlobalAtlas: () -> Unit,
    onOpenPublishDialog: () -> Unit,
    onSelectGlobalMatch: (GlobalSosiaMatch) -> Unit,
) {
    val context = LocalContext.current
    val selectedPhotoUri by viewModel.selectedPhotoUri.collectAsStateWithLifecycle()
    val activePhotoModel by viewModel.activePhotoModel.collectAsStateWithLifecycle()
    val selectedBitmap by viewModel.selectedBitmap.collectAsStateWithLifecycle()
    val activeFaceMesh3d by viewModel.activeFaceMesh3d.collectAsStateWithLifecycle()
    val analysisState by viewModel.analysisState.collectAsStateWithLifecycle()
    val showLandmarks by viewModel.showLandmarksOverlay.collectAsStateWithLifecycle()
    val globalMatches by viewModel.globalMatches.collectAsStateWithLifecycle()
    val matchGenderFilter by viewModel.matchGenderFilter.collectAsStateWithLifecycle()
    val publicProfilesState by viewModel.publicProfilesState.collectAsStateWithLifecycle()
    val ownProfileState by viewModel.ownProfileState.collectAsStateWithLifecycle()
    val scansState by viewModel.scansState.collectAsStateWithLifecycle()
    val featureFlags by viewModel.featureFlags.collectAsStateWithLifecycle()
    val loyaltyStatus by viewModel.loyaltyStatus.collectAsStateWithLifecycle()
    val dailySosiaMatch by viewModel.dailySosiaMatch.collectAsStateWithLifecycle()
    val isClaimingCheckIn by viewModel.isClaimingCheckIn.collectAsStateWithLifecycle()
    val remainingDailyScans by viewModel.remainingDailyScans.collectAsStateWithLifecycle()
    val bonusScansToday by viewModel.bonusScansToday.collectAsStateWithLifecycle()
    val showDailyLimitRewardDialog by viewModel.showDailyLimitRewardDialog.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val rewardedAdState by SosiaAdsManager.rewardedAdState.collectAsStateWithLifecycle()

    LaunchedEffect(scansState, ownProfileState) {
        viewModel.restoreLatestScanIfNeeded(context)
    }

    LaunchedEffect(featureFlags.dailyScanLimitPerUser, isAdmin) {
        viewModel.refreshDailyQuota(context)
    }

    val isRestoringSavedScan = analysisState is AnalysisUiState.Idle &&
        (scansState is StreamState.Loading || ownProfileState is StreamState.Loading)

    var pendingCameraUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraNotice by remember { mutableStateOf<String?>(null) }
    var pendingScanAction by remember { mutableStateOf<PendingScanAction?>(null) }
    var pendingBlockedScanAction by remember { mutableStateOf<PendingScanAction?>(null) }
    var showChangePhotoDialog by remember { mutableStateOf(false) }

    val consentPrefs = remember(context) {
        context.getSharedPreferences("sosia_consent_prefs", Context.MODE_PRIVATE)
    }
    val consentKey = remember(viewModel.currentUserId) { "first_scan_consent_${viewModel.currentUserId}" }
    var hasAcceptedConsent by remember(consentKey) {
        mutableStateOf(consentPrefs.getBoolean(consentKey, false))
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val uri = pendingCameraUriString?.let { Uri.parse(it) }
        if (success && uri != null) {
            cameraNotice = null
            viewModel.analyzeSelectedPhoto(context, uri)
        }
    }

    fun launchCameraCapture() {
        val uri = ImageStorageHelper.createCameraCaptureUri(context)
        if (uri == null) {
            cameraNotice = context.getString(R.string.camera_permission_denied)
            return
        }
        pendingCameraUriString = uri.toString()
        runCatching {
            takePictureLauncher.launch(uri)
        }.onFailure {
            cameraNotice = context.getString(R.string.camera_permission_denied)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            launchCameraCapture()
        } else {
            cameraNotice = context.getString(R.string.camera_permission_denied)
        }
    }

    val singlePhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            cameraNotice = null
            viewModel.analyzeSelectedPhoto(context, uri)
        }
    }

    fun executeCameraLaunch() {
        val hasCamera = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
        if (hasCamera) {
            launchCameraCapture()
        } else {
            runCatching {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }.onFailure {
                cameraNotice = context.getString(R.string.camera_permission_denied)
            }
        }
    }

    fun executeGalleryLaunch() {
        runCatching {
            singlePhotoPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        }.onFailure {
            cameraNotice = it.localizedMessage ?: "Unable to open photo picker on this device."
        }
    }

    fun startScanAction(action: PendingScanAction) {
        if (!featureFlags.aiScanEnabled) {
            viewModel.showTransientBanner(context.getString(R.string.flag_disabled_scan_notice))
            return
        }
        if (!viewModel.hasRemainingDailyScan(context)) {
            pendingBlockedScanAction = if (featureFlags.rewardedAdsEnabled) action else null
            viewModel.promptDailyLimitReached(context)
            return
        }
        val alreadyPublished = (ownProfileState as? StreamState.Success)?.data != null
        if (hasAcceptedConsent || alreadyPublished) {
            if (action == PendingScanAction.CAMERA) executeCameraLaunch() else executeGalleryLaunch()
        } else {
            pendingScanAction = action
        }
    }

    fun launchRewardedAd() {
        val activity = context.findActivity()
        if (activity == null) {
            viewModel.showTransientBanner(context.getString(R.string.ads_rewarded_unavailable_banner))
            return
        }
        SosiaAdsManager.showRewardedAd(
            activity = activity,
            onRewardEarned = {
                viewModel.grantRewardedBonusScan(context)
                val blockedAction = pendingBlockedScanAction
                pendingBlockedScanAction = null
                if (blockedAction != null) {
                    startScanAction(blockedAction)
                }
            },
            onUnavailable = {
                viewModel.showTransientBanner(context.getString(R.string.ads_rewarded_unavailable_banner))
            },
        )
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 620.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Header
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.scan_eyebrow),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    Text(
                        text = stringResource(R.string.scan_title),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }

            if (featureFlags.loyaltyEnabled) {
                item {
                    ScanLoyaltyCompactBanner(
                        status = loyaltyStatus,
                        dailySosia = if (featureFlags.globalAtlasEnabled) dailySosiaMatch else null,
                        isClaimingCheckIn = isClaimingCheckIn,
                        onClaimCheckIn = { viewModel.performDailyCheckIn(context) },
                        onOpenDailySosia = { match -> onSelectGlobalMatch(match) },
                    )
                }
            }

            // Portrait Studio Frame with Live Facial Landmark Mesh
            item {
                PortraitLandmarkStage(
                    photoModel = activePhotoModel,
                    analysisState = analysisState,
                    isRestoring = isRestoringSavedScan,
                    showLandmarks = showLandmarks,
                    onToggleLandmarks = viewModel::toggleLandmarksOverlay,
                    onChangePhoto = if (analysisState is AnalysisUiState.Success && featureFlags.aiScanEnabled) {
                        { showChangePhotoDialog = true }
                    } else {
                        null
                    },
                )
            }

            // Show upload form only when user has no completed analysis yet (and not loading saved scan)
            val showUploadForm = analysisState !is AnalysisUiState.Success &&
                analysisState !is AnalysisUiState.Analyzing &&
                !isRestoringSavedScan
            if (showUploadForm) {
                if (!featureFlags.aiScanEnabled) {
                    item {
                        StatusNoticeBanner(
                            message = stringResource(R.string.flag_disabled_scan_notice),
                            isError = false,
                        )
                    }
                } else {
                    item {
                        val ctaShape = RoundedCornerShape(LocalSosiaDesignTokens.current.ctaCornerRadius)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Button(
                                onClick = { startScanAction(PendingScanAction.CAMERA) },
                                shape = ctaShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("take_photo_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CameraAlt,
                                    contentDescription = stringResource(R.string.scan_take_photo),
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.scan_take_photo),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            FilledTonalButton(
                                onClick = { startScanAction(PendingScanAction.GALLERY) },
                                shape = ctaShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("upload_photo_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PhotoLibrary,
                                    contentDescription = stringResource(R.string.scan_upload_photo),
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.scan_upload_photo),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // Camera permission notice if denied
            if (cameraNotice != null) {
                item {
                    StatusNoticeBanner(
                        message = cameraNotice.orEmpty(),
                        isError = false,
                    )
                }
            }

            // Analysis Results / Error / No Face Detected
            when (val state = analysisState) {
                is AnalysisUiState.NoFaceDetected -> {
                    item {
                        StatusNoticeBanner(
                            message = state.reason,
                            isError = false,
                        )
                    }
                }

                is AnalysisUiState.Error -> {
                    item {
                        StatusNoticeBanner(
                            message = state.message,
                            isError = true,
                            onRetry = selectedPhotoUri?.let { uri ->
                                { viewModel.analyzeSelectedPhoto(context, uri) }
                            },
                        )
                    }
                }

                is AnalysisUiState.Success -> {
                    val mesh3d = activeFaceMesh3d
                    val textureBmp = selectedBitmap
                    if (mesh3d != null && textureBmp != null && !textureBmp.isRecycled) {
                        item {
                            FaceMask3DCard(
                                mesh = mesh3d,
                                textureBitmap = textureBmp,
                                archetypeTitle = state.result.archetypeTitle,
                                onExportNotice = viewModel::showTransientBanner,
                            )
                        }
                    }

                    item {
                        FacialSignatureCard(analysis = state.result)
                    }

                    val playful = state.result.playfulProfile
                    if (playful != null && featureFlags.playfulEstimatesEnabled) {
                        item {
                            PlayfulPortraitCard(profile = playful)
                        }
                    }

                    if (featureFlags.globalAtlasEnabled) {
                        item {
                            val hasOwnProfile = (ownProfileState as? StreamState.Success)?.data != null
                            JoinGlobalDirectoryBanner(
                                hasOwnProfile = hasOwnProfile,
                                onClick = onOpenPublishDialog,
                            )
                        }

                        item {
                            val hasOtherPublicProfiles = (publicProfilesState as? StreamState.Success)
                                ?.data
                                ?.any { it.userId != viewModel.currentUserId } == true
                            GlobalMatchesPreviewSection(
                                matches = globalMatches,
                                hasPublicProfiles = hasOtherPublicProfiles,
                                selectedGenderFilter = matchGenderFilter,
                                showLoyaltyBadge = featureFlags.loyaltyEnabled,
                                onSelectGenderFilter = viewModel::setMatchGenderFilter,
                                onSelectMatch = onSelectGlobalMatch,
                                onViewAll = onOpenGlobalAtlas,
                            )
                        }
                    }
                }

                AnalysisUiState.Idle, AnalysisUiState.Analyzing -> Unit
            }

            if (featureFlags.rewardedAdsEnabled && featureFlags.aiScanEnabled) {
                item {
                    RewardedExtraScanCard(
                        remainingScans = remainingDailyScans,
                        dailyLimit = featureFlags.dailyScanLimitPerUser,
                        bonusScansToday = bonusScansToday,
                        isAdLoading = rewardedAdState == RewardedAdState.Loading,
                        onWatchAd = ::launchRewardedAd,
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showChangePhotoDialog) {
        AlertDialog(
            onDismissRequest = { showChangePhotoDialog = false },
            title = { Text(text = stringResource(R.string.scan_change_photo_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            showChangePhotoDialog = false
                            startScanAction(PendingScanAction.CAMERA)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("change_photo_camera_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = stringResource(R.string.scan_take_photo))
                    }

                    FilledTonalButton(
                        onClick = {
                            showChangePhotoDialog = false
                            startScanAction(PendingScanAction.GALLERY)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("change_photo_gallery_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = stringResource(R.string.scan_upload_photo))
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    onClick = { showChangePhotoDialog = false },
                    modifier = Modifier.testTag("change_photo_cancel_button"),
                ) {
                    Text(text = stringResource(R.string.publish_cancel))
                }
            },
        )
    }

    val requestedAction = pendingScanAction
    if (requestedAction != null) {
        FirstScanConsentDialog(
            onContinueAndPublish = {
                consentPrefs.edit().putBoolean(consentKey, true).apply()
                hasAcceptedConsent = true
                viewModel.setAutoPublishEnabled(true)
                pendingScanAction = null
                if (requestedAction == PendingScanAction.CAMERA) executeCameraLaunch()
                else executeGalleryLaunch()
            },
            onScanPrivateOnly = {
                consentPrefs.edit().putBoolean(consentKey, true).apply()
                hasAcceptedConsent = true
                viewModel.setAutoPublishEnabled(false)
                pendingScanAction = null
                if (requestedAction == PendingScanAction.CAMERA) executeCameraLaunch()
                else executeGalleryLaunch()
            },
            onDismiss = { pendingScanAction = null },
        )
    }

    if (showDailyLimitRewardDialog) {
        DailyLimitRewardedDialog(
            dailyLimit = featureFlags.dailyScanLimitPerUser.toInt(),
            isAdLoading = rewardedAdState == RewardedAdState.Loading,
            onWatchAd = ::launchRewardedAd,
            onDismiss = {
                pendingBlockedScanAction = null
                viewModel.dismissDailyLimitRewardDialog()
            },
        )
    }
}

@Composable
private fun PortraitLandmarkStage(
    photoModel: Any?,
    analysisState: AnalysisUiState,
    isRestoring: Boolean,
    showLandmarks: Boolean,
    onToggleLandmarks: () -> Unit,
    onChangePhoto: (() -> Unit)? = null,
) {
    val tokens = LocalSosiaDesignTokens.current
    val isScanning = analysisState is AnalysisUiState.Analyzing
    val landmarks = (analysisState as? AnalysisUiState.Success)?.result?.landmarkPoints().orEmpty()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(4f / 4.4f)
            .clip(RoundedCornerShape(28.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(tokens.darkCardStart, tokens.darkCardEnd),
                ),
            ),
    ) {
        if (photoModel != null) {
            AsyncImage(
                model = photoModel,
                contentDescription = "Selected portrait for facial landmark analysis",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            // Subtle vignette for landmark contrast
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.22f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.45f),
                            ),
                        ),
                    ),
            )
            if (showLandmarks || isScanning) {
                FacialLandmarkOverlay(
                    landmarks = landmarks,
                    isScanning = isScanning,
                    accentPrimary = MaterialTheme.colorScheme.primary,
                    accentSecondary = MaterialTheme.colorScheme.secondary,
                )
            }
        } else if (isRestoring) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator(
                    color = tokens.canvasAccent,
                    strokeWidth = 3.dp,
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.scan_loading_saved),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.darkCardInkMuted,
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Surface(
                    color = tokens.canvasLandFill,
                    shape = CircleShape,
                    modifier = Modifier.size(72.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Face,
                            contentDescription = null,
                            tint = tokens.canvasAccent,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.scan_placeholder_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = tokens.darkCardInk,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.scan_placeholder_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.darkCardInkMuted,
                )
            }
        }

        // Top overlay pills
        if (landmarks.isNotEmpty()) {
            Surface(
                color = tokens.darkOverlaySurface.copy(alpha = 0.78f),
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(14.dp)
                    .minimumInteractiveComponentSize()
                    .clickable(onClick = onToggleLandmarks)
                    .testTag("toggle_landmarks_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.GridOn,
                        contentDescription = "Toggle landmark mesh",
                        tint = if (showLandmarks) tokens.canvasAccent else tokens.darkCardInkMuted,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(if (showLandmarks) R.string.scan_nodes_on else R.string.scan_mesh_off),
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.darkCardInk,
                    )
                }
            }
        }

        // Discreet bottom-end action to change photo when a saved analysis is shown
        if (onChangePhoto != null && !isScanning) {
            Surface(
                color = tokens.darkOverlaySurface.copy(alpha = 0.80f),
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(14.dp)
                    .minimumInteractiveComponentSize()
                    .clickable(onClick = onChangePhoto)
                    .testTag("change_photo_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = stringResource(R.string.scan_change_photo),
                        tint = tokens.canvasAccent,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.scan_change_photo),
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.darkCardInk,
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = isScanning,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp),
        ) {
            Surface(
                color = tokens.darkOverlaySurface.copy(alpha = 0.88f),
                shape = RoundedCornerShape(50),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = tokens.canvasAccent,
                        strokeWidth = 2.dp,
                    )
                    Text(
                        text = stringResource(R.string.scan_analyzing),
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.darkCardInk,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FacialSignatureCard(analysis: FacialAnalysisResult) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("facial_signature_card"),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.scan_ai_signature_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Text(
                text = analysis.archetypeTitle,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Text(
                text = analysis.landmarkSummary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Structural Landmark Chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val coreChips = listOf(
                    stringResource(R.string.scan_trait_face, analysis.faceShape),
                    stringResource(R.string.scan_trait_eyes, analysis.eyeShape),
                    stringResource(R.string.scan_trait_nose, analysis.noseProfile),
                    stringResource(R.string.scan_trait_jaw, analysis.jawlineType),
                ) + analysis.distinctiveTraits
                coreChips.distinct().forEach { chip ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(50),
                    ) {
                        Text(
                            text = chip,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            // 8 Biometric Geometry Ratios
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.scan_vector_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
                FEATURE_METRIC_LABEL_RES.forEachIndexed { idx, labelRes ->
                    val score = analysis.featureVector.getOrElse(idx) { 0.5 }.toFloat().coerceIn(0f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "${(score * 100f).roundToInt()}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { score },
                            color = if (idx % 2 == 0) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.secondary
                            },
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun JoinGlobalDirectoryBanner(
    hasOwnProfile: Boolean,
    onClick: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(
                    if (hasOwnProfile) R.string.scan_joined_directory_title
                    else R.string.scan_join_directory_title,
                ),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
                text = stringResource(
                    if (hasOwnProfile) R.string.scan_joined_directory_body
                    else R.string.scan_join_directory_body,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
            )
            Button(
                onClick = onClick,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("publish_signature_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.Public,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (hasOwnProfile) {
                        stringResource(R.string.scan_update_signature_cta)
                    } else {
                        stringResource(R.string.scan_join_directory_cta)
                    },
                )
            }
        }
    }
}

@Composable
private fun GlobalMatchesPreviewSection(
    matches: List<GlobalSosiaMatch>,
    hasPublicProfiles: Boolean,
    selectedGenderFilter: MatchGenderFilter,
    showLoyaltyBadge: Boolean,
    onSelectGenderFilter: (MatchGenderFilter) -> Unit,
    onSelectMatch: (GlobalSosiaMatch) -> Unit,
    onViewAll: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.scan_global_matches_count, matches.size),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            TextButton(
                onClick = onViewAll,
                modifier = Modifier.testTag("open_global_atlas_button"),
            ) {
                Text(stringResource(R.string.scan_open_atlas))
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = stringResource(R.string.scan_open_atlas),
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        MatchGenderFilterBar(
            selected = selectedGenderFilter,
            onSelect = onSelectGenderFilter,
        )

        if (matches.isEmpty()) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(
                        if (hasPublicProfiles) R.string.match_filter_empty
                        else R.string.scan_no_global_profiles,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(18.dp),
                )
            }
        } else {
            matches.take(3).forEach { match ->
                GlobalMatchRowCard(
                    match = match,
                    showLoyaltyBadge = showLoyaltyBadge,
                    onClick = { onSelectMatch(match) },
                )
            }
        }
    }
}

@Composable
fun MatchGenderFilterBar(
    selected: MatchGenderFilter,
    onSelect: (MatchGenderFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val isSameSex = selected == MatchGenderFilter.SAME_SEX
        FilterChip(
            selected = isSameSex,
            onClick = { onSelect(MatchGenderFilter.SAME_SEX) },
            label = {
                Text(
                    text = stringResource(R.string.match_filter_same_sex),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = if (isSameSex) Icons.Default.Check else Icons.Default.People,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            },
            shape = RoundedCornerShape(14.dp),
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
            modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("filter_same_sex_chip"),
        )

        val isOppositeSex = selected == MatchGenderFilter.OPPOSITE_SEX
        FilterChip(
            selected = isOppositeSex,
            onClick = { onSelect(MatchGenderFilter.OPPOSITE_SEX) },
            label = {
                Text(
                    text = stringResource(R.string.match_filter_opposite_sex),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = if (isOppositeSex) Icons.Default.Check else Icons.Default.SwapHoriz,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            },
            shape = RoundedCornerShape(14.dp),
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ),
            modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("filter_opposite_sex_chip"),
        )
    }
}

@Composable
fun SimilarityScoreBadge(
    similarityPercent: Int,
    tier: SimilarityTier,
    profileUserId: String,
    large: Boolean = false,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val (containerColor, contentColor) = when (tier) {
        SimilarityTier.HIGH -> if (isDark) {
            Color(0xFF103A2E) to Color(0xFF42E8AD)
        } else {
            Color(0xFFD6F5E8) to Color(0xFF0A6640)
        }

        SimilarityTier.MEDIUM -> if (isDark) {
            Color(0xFF3E2E10) to Color(0xFFFFC44D)
        } else {
            Color(0xFFFFF0CE) to Color(0xFF8A5200)
        }

        SimilarityTier.LOW -> {
            MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        }
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(if (large) 16.dp else 14.dp),
        modifier = Modifier.testTag("match_tier_badge_$profileUserId"),
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = if (large) 82.dp else 72.dp)
                .padding(
                    horizontal = if (large) 14.dp else 12.dp,
                    vertical = if (large) 8.dp else 6.dp,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "$similarityPercent%",
                style = if (large) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
                color = contentColor,
            )
            Text(
                text = stringResource(tier.labelRes),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun GlobalMatchRowCard(
    match: GlobalSosiaMatch,
    onClick: () -> Unit,
    showLoyaltyBadge: Boolean = true,
) {
    val badgeTier = remember(match.profile.loyaltyTier) {
        LoyaltyTier.fromNullableWireValue(match.profile.loyaltyTier)
    }
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("global_match_card_${match.profile.userId}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ProfileAvatarCircle(
                avatarUrl = match.profile.avatarUrl,
                portraitBase64 = match.profile.portraitBase64,
                displayName = match.profile.displayName,
                sizeDp = 52,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = match.profile.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (showLoyaltyBadge && badgeTier != null) {
                        LoyaltyRankBadge(tier = badgeTier, compact = true)
                    }
                }
                Text(
                    text = "${match.profile.city}, ${match.profile.country}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = match.sharedTraits.take(2).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            SimilarityScoreBadge(
                similarityPercent = match.similarityPercent,
                tier = match.similarityTier,
                profileUserId = match.profile.userId,
            )
        }
    }
}

@Composable
fun ProfileAvatarCircle(
    avatarUrl: String?,
    displayName: String,
    sizeDp: Int,
    portraitBase64: String? = null,
) {
    val initial = displayName.trim().firstOrNull()?.uppercase() ?: "S"
    val imageModel: Any? = remember(portraitBase64, avatarUrl) {
        com.example.data.VirtualAtlasCatalog.resolvePortraitModel(
            portraitBase64 = portraitBase64,
            avatarUrl = avatarUrl,
        )
    }

    if (imageModel != null) {
        AsyncImage(
            model = imageModel,
            contentDescription = "$displayName portrait",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        )
    } else {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = CircleShape,
            modifier = Modifier.size(sizeDp.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = initial,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}


@Composable
private fun StatusNoticeBanner(
    message: String,
    isError: Boolean,
    onRetry: (() -> Unit)? = null,
) {
    Surface(
        color = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Default.WarningAmber,
                contentDescription = null,
                tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (onRetry != null) {
                OutlinedButton(
                    onClick = onRetry,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = stringResource(R.string.scan_retry),
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.scan_retry))
                }
            }
        }
    }
}
