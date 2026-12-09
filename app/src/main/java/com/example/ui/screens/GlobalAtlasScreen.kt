package com.example.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.LocationOn
import com.example.ui.icons.AutoAwesome
import com.example.ui.icons.Block
import com.example.ui.icons.CameraAlt
import com.example.ui.icons.Chat
import com.example.ui.icons.Flag
import com.example.ui.icons.Public
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.FEATURE_METRIC_LABEL_RES
import com.example.data.GlobalSosiaMatch
import com.example.data.ImageStorageHelper
import com.example.data.LoyaltyTier
import com.example.data.ReportTargetType
import com.example.data.SosiaProfile
import com.example.ui.MatchInsightState
import com.example.ui.SosiaViewModel
import com.example.ui.StreamState
import com.example.ui.components.BlockUserConfirmDialog
import com.example.ui.components.LoyaltyRankBadge
import com.example.ui.components.ReportContentDialog
import com.example.ui.components.WorldAtlasMapCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalAtlasScreen(
    viewModel: SosiaViewModel,
    initialSelectedMatch: GlobalSosiaMatch?,
    onClearInitialSelectedMatch: () -> Unit,
    onNavigateToScan: () -> Unit,
    onOpenPublishDialog: () -> Unit,
    onOpenChatWithMatch: (GlobalSosiaMatch) -> Unit,
    onOpenChatWithProfile: (SosiaProfile) -> Unit,
) {
    val context = LocalContext.current
    val publicProfilesState by viewModel.publicProfilesState.collectAsStateWithLifecycle()
    val ownProfileState by viewModel.ownProfileState.collectAsStateWithLifecycle()
    val activeAnalysis by viewModel.activeAnalysis.collectAsStateWithLifecycle()
    val globalMatches by viewModel.globalMatches.collectAsStateWithLifecycle()
    val matchGenderFilter by viewModel.matchGenderFilter.collectAsStateWithLifecycle()
    val matchInsightState by viewModel.matchInsightState.collectAsStateWithLifecycle()
    val selectedPhotoUri by viewModel.selectedPhotoUri.collectAsStateWithLifecycle()
    val blockedUserIds by viewModel.blockedUserIds.collectAsStateWithLifecycle()
    val featureFlags by viewModel.featureFlags.collectAsStateWithLifecycle()
    val loyaltyStatus by viewModel.loyaltyStatus.collectAsStateWithLifecycle()
    val dailySosiaMatch by viewModel.dailySosiaMatch.collectAsStateWithLifecycle()

    var inspectedMatch by remember(initialSelectedMatch) { mutableStateOf(initialSelectedMatch) }
    var inspectedDirectoryProfile by remember { mutableStateOf<SosiaProfile?>(null) }
    var reportTargetProfile by remember { mutableStateOf<SosiaProfile?>(null) }
    var blockTargetProfile by remember { mutableStateOf<SosiaProfile?>(null) }

    val ownProfile = (ownProfileState as? StreamState.Success)?.data
    val publicProfiles = (publicProfilesState as? StreamState.Success)
        ?.data
        .orEmpty()
        .filterNot { it.userId in blockedUserIds }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 620.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.global_eyebrow),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    Text(
                        text = stringResource(R.string.global_title),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }

            if (!featureFlags.globalAtlasEnabled) {
                item {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.flag_disabled_atlas_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.flag_disabled_atlas_notice),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                item {
                    WorldAtlasMapCard(
                        ownProfile = ownProfile,
                        publicProfiles = publicProfiles,
                        rankedMatches = globalMatches,
                        selectedProfileId = inspectedMatch?.profile?.userId ?: inspectedDirectoryProfile?.userId,
                        onSelectProfile = { tapped ->
                            val matched = globalMatches.firstOrNull { it.profile.userId == tapped.userId }
                            if (matched != null) {
                                viewModel.clearMatchInsight()
                                inspectedMatch = matched
                            } else {
                                inspectedDirectoryProfile = tapped
                            }
                        },
                    )
                }

                when (val state = publicProfilesState) {
                StreamState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }

                is StreamState.Error -> {
                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }

                is StreamState.Success -> {
                    if (activeAnalysis == null) {
                        item {
                            Card(
                                shape = RoundedCornerShape(22.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.global_scan_prompt),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    Button(
                                        onClick = onNavigateToScan,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("atlas_go_scan_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CameraAlt,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(stringResource(R.string.global_scan_my_face))
                                    }
                                }
                            }
                        }
                    }

                    val otherProfiles = state.data.filter {
                        it.userId != viewModel.currentUserId && it.userId !in blockedUserIds
                    }
                    if (otherProfiles.isEmpty()) {
                        item {
                            EmptyGlobalAtlasCard(
                                hasActiveAnalysis = activeAnalysis != null,
                                hasPublishedOwn = ownProfile != null,
                                onScanClick = onNavigateToScan,
                                onPublishClick = onOpenPublishDialog,
                            )
                        }
                    } else if (activeAnalysis != null) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    text = stringResource(R.string.global_ranked_heading),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                MatchGenderFilterBar(
                                    selected = matchGenderFilter,
                                    onSelect = viewModel::setMatchGenderFilter,
                                )
                            }
                        }
                        if (globalMatches.isNotEmpty()) {
                            items(globalMatches, key = { it.profile.userId }) { match ->
                                GlobalMatchRowCard(
                                    match = match,
                                    showLoyaltyBadge = featureFlags.loyaltyEnabled,
                                    onClick = {
                                        viewModel.clearMatchInsight()
                                        inspectedMatch = match
                                    },
                                )
                            }
                        } else {
                            item {
                                Card(
                                    shape = RoundedCornerShape(20.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = stringResource(R.string.match_filter_empty),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(18.dp),
                                    )
                                }
                            }
                        }
                    } else {
                        item {
                            Text(
                                text = stringResource(R.string.global_indexed_heading, otherProfiles.size),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                        items(otherProfiles, key = { it.userId }) { profile ->
                            DirectoryProfileCard(
                                profile = profile,
                                showLoyaltyBadge = featureFlags.loyaltyEnabled,
                                onClick = { inspectedDirectoryProfile = profile },
                            )
                        }
                    }
                }
            }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    // Match Comparison Breakdown Bottom Sheet
    val currentMatch = inspectedMatch
    if (currentMatch != null) {
        val currentUserTier = loyaltyStatus.resolvedTier()
        val isDailySosia = dailySosiaMatch?.profile?.userId == currentMatch.profile.userId
        val autoUnlockAi = featureFlags.loyaltyEnabled && (
            currentUserTier.unlocksAllMatchesAutoInsight ||
                (currentUserTier.unlocksDailySosiaAutoInsight && isDailySosia)
            )
        LaunchedEffect(currentMatch.profile.userId, autoUnlockAi) {
            if (autoUnlockAi && matchInsightState is MatchInsightState.Idle) {
                viewModel.explainMatchWithAi(currentMatch)
            }
        }
        ModalBottomSheet(
            onDismissRequest = {
                viewModel.clearMatchInsight()
                inspectedMatch = null
                onClearInitialSelectedMatch()
            },
        ) {
            MatchDetailBottomSheetContent(
                match = currentMatch,
                ownPhotoUri = selectedPhotoUri,
                ownPortraitBase64 = ownProfile?.portraitBase64,
                ownAvatarUrl = ownProfile?.avatarUrl ?: viewModel.currentUserAvatarUrl,
                insightState = matchInsightState,
                loyaltyEnabled = featureFlags.loyaltyEnabled,
                autoInsightUnlocked = autoUnlockAi,
                currentUserTier = currentUserTier,
                onExplainWithAi = { viewModel.explainMatchWithAi(currentMatch) },
                onContactAndChat = {
                    viewModel.clearMatchInsight()
                    inspectedMatch = null
                    onClearInitialSelectedMatch()
                    onOpenChatWithMatch(currentMatch)
                },
                onReportProfile = {
                    reportTargetProfile = currentMatch.profile
                },
                onBlockUser = {
                    blockTargetProfile = currentMatch.profile
                },
            )
        }
    }

    // Directory Profile Info Bottom Sheet (when user has not scanned yet)
    val dirProfile = inspectedDirectoryProfile
    if (dirProfile != null) {
        ModalBottomSheet(onDismissRequest = { inspectedDirectoryProfile = null }) {
            DirectoryProfileSheetContent(
                profile = dirProfile,
                showLoyaltyBadge = featureFlags.loyaltyEnabled,
                canChat = featureFlags.lookalikeChatEnabled && dirProfile.userId != viewModel.currentUserId,
                onContactAndChat = {
                    inspectedDirectoryProfile = null
                    onOpenChatWithProfile(dirProfile)
                },
                onScanToCompare = {
                    inspectedDirectoryProfile = null
                    onNavigateToScan()
                },
                onReportProfile = {
                    reportTargetProfile = dirProfile
                },
                onBlockUser = {
                    blockTargetProfile = dirProfile
                },
            )
        }
    }

    val reporting = reportTargetProfile
    if (reporting != null) {
        ReportContentDialog(
            targetDisplayName = reporting.displayName,
            onDismiss = { reportTargetProfile = null },
            onSubmit = { reason, details ->
                viewModel.reportContent(
                    context = context,
                    reportedUserId = reporting.userId,
                    targetType = ReportTargetType.PROFILE,
                    reason = reason,
                    targetId = reporting.userId,
                    details = details,
                )
                reportTargetProfile = null
            },
        )
    }

    val blocking = blockTargetProfile
    if (blocking != null) {
        BlockUserConfirmDialog(
            targetDisplayName = blocking.displayName,
            onDismiss = { blockTargetProfile = null },
            onConfirm = {
                viewModel.blockUser(context, blocking.userId, blocking.displayName)
                blockTargetProfile = null
                inspectedMatch = null
                inspectedDirectoryProfile = null
                onClearInitialSelectedMatch()
            },
        )
    }
}

@Composable
private fun EmptyGlobalAtlasCard(
    hasActiveAnalysis: Boolean,
    hasPublishedOwn: Boolean,
    onScanClick: () -> Unit,
    onPublishClick: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Public,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(32.dp),
            )
            Text(
                text = stringResource(R.string.global_empty_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.global_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!hasActiveAnalysis) {
                Button(
                    onClick = onScanClick,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Text(stringResource(R.string.global_scan_portrait))
                }
            } else if (!hasPublishedOwn) {
                Button(
                    onClick = onPublishClick,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Text(stringResource(R.string.scan_join_directory_cta))
                }
            }
        }
    }
}

@Composable
private fun DirectoryProfileCard(
    profile: SosiaProfile,
    showLoyaltyBadge: Boolean,
    onClick: () -> Unit,
) {
    val badgeTier = remember(profile.loyaltyTier) {
        LoyaltyTier.fromNullableWireValue(profile.loyaltyTier)
    }
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ProfileAvatarCircle(
                avatarUrl = profile.avatarUrl,
                portraitBase64 = profile.portraitBase64,
                displayName = profile.displayName,
                sizeDp = 50,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = profile.displayName,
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
                    text = "${profile.city}, ${profile.country}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = profile.archetypeTitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MatchDetailBottomSheetContent(
    match: GlobalSosiaMatch,
    ownPhotoUri: Uri?,
    ownPortraitBase64: String?,
    ownAvatarUrl: String?,
    insightState: MatchInsightState,
    loyaltyEnabled: Boolean,
    autoInsightUnlocked: Boolean,
    currentUserTier: LoyaltyTier,
    onExplainWithAi: () -> Unit,
    onContactAndChat: () -> Unit,
    onReportProfile: () -> Unit,
    onBlockUser: () -> Unit,
) {
    val matchBadgeTier = remember(match.profile.loyaltyTier) {
        LoyaltyTier.fromNullableWireValue(match.profile.loyaltyTier)
    }
    val ownModel: Any? = ownPhotoUri ?: remember(ownPortraitBase64, ownAvatarUrl) {
        com.example.data.VirtualAtlasCatalog.resolvePortraitModel(ownPortraitBase64, ownAvatarUrl)
    }
    val matchModel: Any? = remember(match.profile.portraitBase64, match.profile.avatarUrl) {
        com.example.data.VirtualAtlasCatalog.resolvePortraitModel(
            portraitBase64 = match.profile.portraitBase64,
            avatarUrl = match.profile.avatarUrl,
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Side-by-side portrait preview when match has a photo (or user has one)
        if (matchModel != null || ownModel != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PortraitComparisonTile(
                    model = ownModel,
                    label = stringResource(R.string.chat_your_photo),
                    modifier = Modifier.weight(1f),
                )
                PortraitComparisonTile(
                    model = matchModel,
                    label = match.profile.displayName,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ProfileAvatarCircle(
                avatarUrl = match.profile.avatarUrl,
                portraitBase64 = match.profile.portraitBase64,
                displayName = match.profile.displayName,
                sizeDp = 60,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = match.profile.displayName,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "${match.profile.city}, ${match.profile.country}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (loyaltyEnabled && matchBadgeTier != null) {
                    LoyaltyRankBadge(
                        tier = matchBadgeTier,
                        streakDays = match.profile.loyaltyStreakDays,
                        compact = false,
                    )
                }
            }
            SimilarityScoreBadge(
                similarityPercent = match.similarityPercent,
                tier = match.similarityTier,
                profileUserId = match.profile.userId,
                large = true,
            )
        }

        // Primary Contact & Chat CTA
        Button(
            onClick = onContactAndChat,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .minimumInteractiveComponentSize()
                .testTag("contact_match_chat_button"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Chat,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.chat_contact_button))
        }

        Text(
            text = match.profile.archetypeTitle,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            match.sharedTraits.forEach { trait ->
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(50),
                ) {
                    Text(
                        text = trait,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }

        // Streaming AI Insight Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (insightState) {
                    MatchInsightState.Idle -> {
                        Button(
                            onClick = onExplainWithAi,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("explain_match_ai_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.global_ai_insight_button))
                        }
                        if (loyaltyEnabled && !autoInsightUnlocked) {
                            Text(
                                text = stringResource(R.string.loyalty_ai_unlock_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    is MatchInsightState.Streaming -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                                Text(
                                    text = stringResource(R.string.global_ai_insight_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            if (autoInsightUnlocked) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(50),
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.loyalty_ai_unlocked_badge,
                                            stringResource(currentUserTier.labelRes),
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                        if (insightState.text.isNotBlank()) {
                            Text(
                                text = insightState.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    is MatchInsightState.Success -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.global_ai_insight_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (autoInsightUnlocked) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.testTag("loyalty_ai_unlocked_chip"),
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.loyalty_ai_unlocked_badge,
                                            stringResource(currentUserTier.labelRes),
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                        Text(
                            text = insightState.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    is MatchInsightState.Error -> {
                        Text(
                            text = insightState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Button(
                            onClick = onExplainWithAi,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(stringResource(R.string.global_ai_insight_retry))
                        }
                    }
                }
            }
        }

        // 8-Metric Alignment Breakdown
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.global_alignment_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
            match.metricComparisons.forEach { metric ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(
                                FEATURE_METRIC_LABEL_RES.getOrElse(metric.metricIndex) {
                                    R.string.metric_face_proportions
                                },
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(R.string.global_aligned_percent, metric.alignmentPercent),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { metric.alignmentPercent / 100f },
                        color = MaterialTheme.colorScheme.secondary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50)),
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextButton(
                onClick = onReportProfile,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("report_match_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.Flag,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.safety_report_action),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(
                onClick = onBlockUser,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("block_match_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.Block,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.safety_block_action),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun PortraitComparisonTile(
    model: Any?,
    label: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (model != null) {
            AsyncImage(
                model = model,
                contentDescription = label,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Default.Face,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(40.dp),
            )
        }
        Surface(
            color = Color(0xFF0E1118).copy(alpha = 0.72f),
            shape = RoundedCornerShape(50),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(8.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFF5F2EC),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun DirectoryProfileSheetContent(
    profile: SosiaProfile,
    showLoyaltyBadge: Boolean,
    canChat: Boolean,
    onContactAndChat: () -> Unit,
    onScanToCompare: () -> Unit,
    onReportProfile: () -> Unit,
    onBlockUser: () -> Unit,
) {
    val badgeTier = remember(profile.loyaltyTier) {
        LoyaltyTier.fromNullableWireValue(profile.loyaltyTier)
    }
    val photoModel: Any? = remember(profile.portraitBase64, profile.avatarUrl) {
        com.example.data.VirtualAtlasCatalog.resolvePortraitModel(
            portraitBase64 = profile.portraitBase64,
            avatarUrl = profile.avatarUrl,
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (photoModel != null) {
                AsyncImage(
                    model = photoModel,
                    contentDescription = profile.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
            } else {
                ProfileAvatarCircle(
                    avatarUrl = profile.avatarUrl,
                    portraitBase64 = profile.portraitBase64,
                    displayName = profile.displayName,
                    sizeDp = 64,
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = profile.displayName,
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    text = "${profile.city}, ${profile.country}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
                if (showLoyaltyBadge && badgeTier != null) {
                    LoyaltyRankBadge(
                        tier = badgeTier,
                        streakDays = profile.loyaltyStreakDays,
                        compact = false,
                    )
                }
                Text(
                    text = profile.archetypeTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = profile.landmarkSummary,
            style = MaterialTheme.typography.bodyMedium,
        )
        if (canChat) {
            Button(
                onClick = onContactAndChat,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("contact_directory_chat_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Chat,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.chat_contact_button))
            }
        }
        FilledTonalButton(
            onClick = onScanToCompare,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize(),
        ) {
            Text(stringResource(R.string.global_scan_to_score))
        }
        if (canChat) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(
                    onClick = onReportProfile,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        imageVector = Icons.Default.Flag,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.safety_report_action),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(
                    onClick = onBlockUser,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        imageVector = Icons.Default.Block,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.safety_block_action),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
    }
}
