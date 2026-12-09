package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Face
import com.example.ui.icons.AdminPanelSettings
import com.example.ui.icons.Block
import com.example.ui.icons.DeleteForever
import com.example.ui.icons.DeleteOutline
import com.example.ui.icons.Logout
import com.example.ui.icons.PrivacyTip
import com.example.ui.icons.Public
import com.example.ui.icons.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.ads.SosiaAdsManager
import com.example.ads.findActivity
import com.example.data.BlockedUser
import com.example.data.FaceScan
import com.example.data.ImageStorageHelper
import com.example.data.SosiaProfile
import com.example.ui.SosiaViewModel
import com.example.ui.StreamState
import com.example.ui.components.DeleteAccountConfirmDialog
import com.example.ui.components.PrivacyAndSafetyDialog
import com.example.ui.components.ProfileLoyaltyPassportCard
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun HistoryScreen(
    viewModel: SosiaViewModel,
    onOpenScanTab: () -> Unit,
    onOpenPublishDialog: () -> Unit,
    onOpenAdminPanel: () -> Unit,
    onSignOutClick: () -> Unit,
) {
    val context = LocalContext.current
    val ownProfileState by viewModel.ownProfileState.collectAsStateWithLifecycle()
    val scansState by viewModel.scansState.collectAsStateWithLifecycle()
    val activeAnalysis by viewModel.activeAnalysis.collectAsStateWithLifecycle()
    val blockedUsersState by viewModel.blockedUsersState.collectAsStateWithLifecycle()
    val isDeletingAccount by viewModel.isDeletingAccount.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val featureFlags by viewModel.featureFlags.collectAsStateWithLifecycle()
    val loyaltyStatus by viewModel.loyaltyStatus.collectAsStateWithLifecycle()
    val isClaimingCheckIn by viewModel.isClaimingCheckIn.collectAsStateWithLifecycle()
    val privacyOptionsRequired by SosiaAdsManager.privacyOptionsRequired.collectAsStateWithLifecycle()

    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }

    val blockedUsers = (blockedUsersState as? StreamState.Success)?.data.orEmpty()
    val dateFormat = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.history_eyebrow),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        Text(
                            text = stringResource(R.string.history_title),
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    OutlinedButton(
                        onClick = onSignOutClick,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("sign_out_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = "Sign out",
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.history_sign_out))
                    }
                }
            }

            if (isAdmin) {
                item {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenAdminPanel)
                            .testTag("open_admin_panel_card"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primary,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.size(44.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.AdminPanelSettings,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.admin_panel_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Text(
                                    text = stringResource(R.string.admin_panel_entry_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = stringResource(R.string.admin_panel_title),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }

            if (featureFlags.loyaltyEnabled) {
                item {
                    ProfileLoyaltyPassportCard(
                        status = loyaltyStatus,
                        isClaimingCheckIn = isClaimingCheckIn,
                        onClaimCheckIn = { viewModel.performDailyCheckIn(context) },
                    )
                }
            }

            // Global Directory Profile Card
            item {
                when (val state = ownProfileState) {
                    StreamState.Loading -> {
                        Card(
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp))
                            }
                        }
                    }

                    is StreamState.Error -> {
                        Card(
                            shape = RoundedCornerShape(22.dp),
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

                    is StreamState.Success -> {
                        OwnGlobalProfileCard(
                            profile = state.data,
                            userName = viewModel.currentUserName,
                            userAvatarUrl = viewModel.currentUserAvatarUrl,
                            canPublishNow = activeAnalysis != null,
                            onToggleVisibility = viewModel::setProfileVisibility,
                            onEditOrPublish = onOpenPublishDialog,
                            onDeleteProfile = viewModel::removeOwnProfile,
                            onGoScan = onOpenScanTab,
                        )
                    }
                }
            }

            // Saved Scans Header
            item {
                Text(
                    text = stringResource(R.string.history_saved_scans),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            when (val state = scansState) {
                StreamState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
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
                    if (state.data.isEmpty()) {
                        item {
                            Card(
                                shape = RoundedCornerShape(22.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.history_empty_scans),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Button(
                                        onClick = onOpenScanTab,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                    ) {
                                        Text(stringResource(R.string.history_start_first_scan))
                                    }
                                }
                            }
                        }
                    } else {
                        items(state.data, key = { it.id }) { scan ->
                            SavedScanCard(
                                scan = scan,
                                formattedDate = dateFormat.format((scan.createdAt ?: Timestamp.now()).toDate()),
                                onOpen = {
                                    viewModel.loadHistoricalScan(context, scan)
                                    onOpenScanTab()
                                },
                                onDelete = { viewModel.deleteScan(scan.id) },
                            )
                        }
                    }
                }
            }

            item {
                PrivacyAndAccountCard(
                    blockedUsers = blockedUsers,
                    showAdPrivacyOptions = privacyOptionsRequired,
                    onOpenPrivacyPolicy = { showPrivacyDialog = true },
                    onManageAdConsent = {
                        val activity = context.findActivity()
                        if (activity != null) {
                            SosiaAdsManager.showPrivacyOptionsForm(activity) { errorMessage ->
                                val msg = errorMessage
                                    ?: context.getString(R.string.ads_privacy_updated_banner)
                                viewModel.showTransientBanner(msg)
                            }
                        }
                    },
                    onUnblockUser = { blocked -> viewModel.unblockUser(context, blocked.blockedUserId) },
                    onDeleteAccountClick = { showDeleteAccountDialog = true },
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showPrivacyDialog) {
        PrivacyAndSafetyDialog(onDismiss = { showPrivacyDialog = false })
    }

    if (showDeleteAccountDialog) {
        DeleteAccountConfirmDialog(
            isDeleting = isDeletingAccount,
            onDismiss = { showDeleteAccountDialog = false },
            onConfirm = {
                viewModel.deleteAccountAndData(
                    context = context,
                    onCompleted = {
                        showDeleteAccountDialog = false
                        onSignOutClick()
                    },
                )
            },
        )
    }
}

@Composable
private fun PrivacyAndAccountCard(
    blockedUsers: List<BlockedUser>,
    showAdPrivacyOptions: Boolean,
    onOpenPrivacyPolicy: () -> Unit,
    onManageAdConsent: () -> Unit,
    onUnblockUser: (BlockedUser) -> Unit,
    onDeleteAccountClick: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("privacy_and_account_card"),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.safety_section_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            OutlinedButton(
                onClick = onOpenPrivacyPolicy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("profile_privacy_policy_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.PrivacyTip,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.policy_open_button))
            }

            if (showAdPrivacyOptions) {
                OutlinedButton(
                    onClick = onManageAdConsent,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("manage_ad_consent_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.ads_privacy_options_button))
                }
            }

            if (blockedUsers.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = stringResource(R.string.safety_blocked_users_heading, blockedUsers.size),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                )
                blockedUsers.forEach { blocked ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Block,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = blocked.blockedDisplayName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        TextButton(
                            onClick = { onUnblockUser(blocked) },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Text(stringResource(R.string.safety_unblock_action))
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            TextButton(
                onClick = onDeleteAccountClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("delete_account_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteForever,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.safety_delete_account_button),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun OwnGlobalProfileCard(
    profile: SosiaProfile?,
    userName: String,
    userAvatarUrl: String?,
    canPublishNow: Boolean,
    onToggleVisibility: (Boolean) -> Unit,
    onEditOrPublish: () -> Unit,
    onDeleteProfile: () -> Unit,
    onGoScan: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("own_global_profile_card"),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ProfileAvatarCircle(
                    avatarUrl = profile?.avatarUrl ?: userAvatarUrl,
                    portraitBase64 = profile?.portraitBase64,
                    displayName = profile?.displayName ?: userName,
                    sizeDp = 54,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile?.displayName ?: userName,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (profile != null) {
                            "${profile.city}, ${profile.country} · ${profile.archetypeTitle}"
                        } else {
                            stringResource(R.string.history_not_published)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (profile != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.history_discoverable_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(
                                if (profile.isPubliclyVisible()) {
                                    R.string.history_discoverable_on
                                } else {
                                    R.string.history_discoverable_off
                                },
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = profile.isPubliclyVisible(),
                        onCheckedChange = onToggleVisibility,
                        modifier = Modifier.testTag("visibility_toggle_switch"),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onEditOrPublish,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.history_edit_profile))
                    }
                    TextButton(
                        onClick = onDeleteProfile,
                        modifier = Modifier.testTag("remove_global_profile_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.history_remove),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            } else {
                Button(
                    onClick = if (canPublishNow) onEditOrPublish else onGoScan,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        imageVector = Icons.Default.Public,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        stringResource(
                            if (canPublishNow) R.string.scan_join_directory_cta
                            else R.string.history_scan_to_join,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedScanCard(
    scan: FaceScan,
    formattedDate: String,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val localFile = remember(scan.localPhotoPath) {
        ImageStorageHelper.resolveScanFile(context, scan.localPhotoPath)
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .testTag("saved_scan_card_${scan.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (localFile != null) {
                AsyncImage(
                    model = localFile,
                    contentDescription = "Saved scan thumbnail",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.size(58.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Face,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = scan.archetypeTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${scan.faceShape} · ${scan.eyeShape} · $formattedDate",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (scan.topMatchScore > 0L) {
                    Text(
                        text = stringResource(
                            R.string.history_top_match,
                            scan.topMatchScore.toInt(),
                            scan.topMatchName.orEmpty(),
                        ).trim(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("delete_scan_button_${scan.id}"),
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete scan",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
