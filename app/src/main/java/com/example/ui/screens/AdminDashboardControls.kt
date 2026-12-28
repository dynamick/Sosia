package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import com.example.ui.icons.DeleteOutline
import com.example.ui.icons.Logout
import com.example.ui.icons.Palette
import com.example.ui.icons.Shield
import com.example.ui.icons.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ads.SosiaAdsManager
import com.example.data.AdminAccessConfig
import com.example.data.AppFeatureFlags
import com.example.data.ContentReportRecord
import com.example.data.ROOT_ADMIN_EMAIL
import com.example.ui.StreamState
import com.example.ui.theme.AmberTertiaryLight
import com.example.ui.theme.CobaltPrimaryLight
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.LandmarkTealLight
import com.example.ui.theme.MatchaLeafHighlight
import com.example.ui.theme.MatchaLightBackground
import com.example.ui.theme.MatchaOliveBrand
import com.example.ui.theme.MatchaSageAccent
import com.example.ui.theme.MatchaSecondaryLight
import com.example.ui.theme.MatchaTertiaryLight
import com.example.ui.theme.PlaywriteUsTradFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SosiaDesignSystem
import com.example.ui.theme.StudioLightBackground
import com.example.ui.theme.TinderDarkBackground
import com.example.ui.theme.TinderFlameEnd
import com.example.ui.theme.TinderFlameStart
import com.example.ui.theme.TinderGoldLight
import com.example.ui.theme.TinderSecondaryLight
import java.text.SimpleDateFormat
import java.util.Locale

private val DAILY_QUOTA_PRESETS = listOf(0L, 1L, 3L, 5L, 10L, 20L, 50L)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AdminFeatureFlagsSection(
    flags: AppFeatureFlags,
    isSaving: Boolean,
    onSaveFlags: (AppFeatureFlags) -> Unit,
) {
    val dateFormat = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            DesignSystemThemePickerCard(
                activeDesignSystem = SosiaDesignSystem.fromWireValue(flags.designSystemTheme),
                isSaving = isSaving,
                onSelectDesignSystem = { selectedTheme ->
                    if (flags.designSystemTheme != selectedTheme.wireValue) {
                        onSaveFlags(flags.copy(designSystemTheme = selectedTheme.wireValue))
                    }
                },
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.admin_flags_header),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.admin_flags_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (flags.updatedBy.isNotBlank()) {
                        val tsText = flags.updatedAt?.toDate()?.let { dateFormat.format(it) }.orEmpty()
                        Text(
                            text = stringResource(R.string.admin_flags_last_updated, flags.updatedBy, tsText),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    FeatureFlagRow(
                        title = stringResource(R.string.admin_flag_ai_scan),
                        description = stringResource(R.string.admin_flag_ai_scan_desc),
                        checked = flags.aiScanEnabled,
                        enabled = !isSaving,
                        tag = "flag_switch_ai_scan",
                        onCheckedChange = { onSaveFlags(flags.copy(aiScanEnabled = it)) },
                    )
                    FeatureFlagRow(
                        title = stringResource(R.string.admin_flag_dual_compare),
                        description = stringResource(R.string.admin_flag_dual_compare_desc),
                        checked = flags.dualCompareEnabled,
                        enabled = !isSaving,
                        tag = "flag_switch_dual_compare",
                        onCheckedChange = { onSaveFlags(flags.copy(dualCompareEnabled = it)) },
                    )
                    FeatureFlagRow(
                        title = stringResource(R.string.admin_flag_playful_estimates),
                        description = stringResource(R.string.admin_flag_playful_estimates_desc),
                        checked = flags.playfulEstimatesEnabled,
                        enabled = !isSaving,
                        tag = "flag_switch_playful",
                        onCheckedChange = { onSaveFlags(flags.copy(playfulEstimatesEnabled = it)) },
                    )
                    FeatureFlagRow(
                        title = stringResource(R.string.admin_flag_global_atlas),
                        description = stringResource(R.string.admin_flag_global_atlas_desc),
                        checked = flags.globalAtlasEnabled,
                        enabled = !isSaving,
                        tag = "flag_switch_global_atlas",
                        onCheckedChange = { onSaveFlags(flags.copy(globalAtlasEnabled = it)) },
                    )
                    FeatureFlagRow(
                        title = stringResource(R.string.admin_flag_lookalike_chat),
                        description = stringResource(R.string.admin_flag_lookalike_chat_desc),
                        checked = flags.lookalikeChatEnabled,
                        enabled = !isSaving,
                        tag = "flag_switch_chat",
                        onCheckedChange = { onSaveFlags(flags.copy(lookalikeChatEnabled = it)) },
                    )
                    FeatureFlagRow(
                        title = stringResource(R.string.admin_flag_auto_publish),
                        description = stringResource(R.string.admin_flag_auto_publish_desc),
                        checked = flags.autoPublishFirstScanEnabled,
                        enabled = !isSaving,
                        tag = "flag_switch_auto_publish",
                        onCheckedChange = { onSaveFlags(flags.copy(autoPublishFirstScanEnabled = it)) },
                    )
                    FeatureFlagRow(
                        title = stringResource(R.string.admin_flag_launch_boost),
                        description = stringResource(
                            R.string.admin_flag_launch_boost_desc,
                            com.example.data.VirtualAtlasCatalog.profiles.size,
                        ),
                        checked = flags.launchBoostVirtualProfilesEnabled,
                        enabled = !isSaving,
                        tag = "flag_switch_launch_boost",
                        onCheckedChange = {
                            onSaveFlags(flags.copy(launchBoostVirtualProfilesEnabled = it))
                        },
                    )
                    FeatureFlagRow(
                        title = stringResource(R.string.admin_flag_loyalty),
                        description = stringResource(R.string.admin_flag_loyalty_desc),
                        checked = flags.loyaltyEnabled,
                        enabled = !isSaving,
                        tag = "flag_switch_loyalty",
                        onCheckedChange = { onSaveFlags(flags.copy(loyaltyEnabled = it)) },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    FeatureFlagRow(
                        title = stringResource(R.string.admin_flag_banner_ads),
                        description = stringResource(R.string.admin_flag_banner_ads_desc),
                        checked = flags.bannerAdsEnabled,
                        enabled = !isSaving,
                        tag = "flag_switch_banner_ads",
                        onCheckedChange = { onSaveFlags(flags.copy(bannerAdsEnabled = it)) },
                    )
                    FeatureFlagRow(
                        title = stringResource(R.string.admin_flag_rewarded_ads),
                        description = stringResource(R.string.admin_flag_rewarded_ads_desc),
                        checked = flags.rewardedAdsEnabled,
                        enabled = !isSaving,
                        tag = "flag_switch_rewarded_ads",
                        onCheckedChange = { onSaveFlags(flags.copy(rewardedAdsEnabled = it)) },
                    )
                    val isTestAds = SosiaAdsManager.isUsingTestAdUnits(LocalContext.current)
                    Surface(
                        color = if (isTestAds) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(
                                if (isTestAds) R.string.admin_admob_test_mode_note
                                else R.string.admin_admob_prod_mode_note,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isTestAds) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }

        // Daily Scan Quota Selector
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.admin_quota_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.admin_quota_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        DAILY_QUOTA_PRESETS.forEach { preset ->
                            FilterChip(
                                selected = flags.dailyScanLimitPerUser == preset,
                                enabled = !isSaving,
                                onClick = { onSaveFlags(flags.copy(dailyScanLimitPerUser = preset)) },
                                label = {
                                    Text(
                                        if (preset == 0L) stringResource(R.string.admin_quota_unlimited)
                                        else stringResource(R.string.admin_quota_per_day, preset.toInt()),
                                    )
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("quota_chip_$preset"),
                            )
                        }
                    }
                }
            }
        }

        // Maintenance Mode Emergency Switch
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (flags.maintenanceMode) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.WarningAmber,
                        contentDescription = null,
                        tint = if (flags.maintenanceMode) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.admin_flag_maintenance),
                            style = MaterialTheme.typography.titleSmall,
                            color = if (flags.maintenanceMode) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                        Text(
                            text = stringResource(R.string.admin_flag_maintenance_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (flags.maintenanceMode) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    Switch(
                        checked = flags.maintenanceMode,
                        enabled = !isSaving,
                        onCheckedChange = { onSaveFlags(flags.copy(maintenanceMode = it)) },
                        modifier = Modifier.testTag("flag_switch_maintenance"),
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun DesignSystemThemePickerCard(
    activeDesignSystem: SosiaDesignSystem,
    isSaving: Boolean,
    onSelectDesignSystem: (SosiaDesignSystem) -> Unit,
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Palette,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(R.string.admin_theme_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = stringResource(R.string.admin_theme_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DesignSystemOptionTile(
                    title = stringResource(R.string.admin_theme_editorial_name),
                    description = stringResource(R.string.admin_theme_editorial_desc),
                    selected = activeDesignSystem == SosiaDesignSystem.SOSIA_EDITORIAL,
                    enabled = !isSaving,
                    bannerBrush = Brush.linearGradient(
                        colors = listOf(CobaltPrimaryLight, LandmarkTealLight),
                    ),
                    swatches = listOf(
                        StudioLightBackground,
                        CobaltPrimaryLight,
                        LandmarkTealLight,
                        AmberTertiaryLight,
                    ),
                    previewShape = RoundedCornerShape(14.dp),
                    specimenFontFamily = FrauncesFontFamily,
                    tag = "theme_card_sosia_editorial",
                    onClick = { onSelectDesignSystem(SosiaDesignSystem.SOSIA_EDITORIAL) },
                )

                DesignSystemOptionTile(
                    title = stringResource(R.string.admin_theme_tinder_name),
                    description = stringResource(R.string.admin_theme_tinder_desc),
                    selected = activeDesignSystem == SosiaDesignSystem.TINDER,
                    enabled = !isSaving,
                    bannerBrush = Brush.linearGradient(
                        colors = listOf(TinderFlameStart, TinderFlameEnd),
                    ),
                    swatches = listOf(
                        TinderDarkBackground,
                        TinderFlameStart,
                        TinderSecondaryLight,
                        TinderGoldLight,
                    ),
                    previewShape = RoundedCornerShape(22.dp),
                    specimenFontFamily = PlusJakartaSansFontFamily,
                    tag = "theme_card_tinder",
                    onClick = { onSelectDesignSystem(SosiaDesignSystem.TINDER) },
                )

                DesignSystemOptionTile(
                    title = stringResource(R.string.admin_theme_matcha_name),
                    description = stringResource(R.string.admin_theme_matcha_desc),
                    selected = activeDesignSystem == SosiaDesignSystem.MATCHA,
                    enabled = !isSaving,
                    bannerBrush = Brush.linearGradient(
                        colors = listOf(MatchaOliveBrand, MatchaSecondaryLight),
                    ),
                    swatches = listOf(
                        MatchaLightBackground,
                        MatchaOliveBrand,
                        MatchaSageAccent,
                        MatchaLeafHighlight,
                        MatchaTertiaryLight,
                    ),
                    previewShape = RoundedCornerShape(10.dp),
                    specimenFontFamily = PlaywriteUsTradFontFamily,
                    tag = "theme_card_matcha",
                    onClick = { onSelectDesignSystem(SosiaDesignSystem.MATCHA) },
                )
            }
        }
    }
}

@Composable
private fun DesignSystemOptionTile(
    title: String,
    description: String,
    selected: Boolean,
    enabled: Boolean,
    bannerBrush: Brush,
    swatches: List<Color>,
    previewShape: RoundedCornerShape,
    specimenFontFamily: FontFamily,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .minimumInteractiveComponentSize()
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Visual specimen square previewing each theme's accent gradient, radius, and heading typeface
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(previewShape)
                    .background(bannerBrush),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Aa",
                    fontFamily = specimenFontFamily,
                    fontWeight = if (specimenFontFamily == PlaywriteUsTradFontFamily) {
                        FontWeight.Normal
                    } else {
                        FontWeight.Bold
                    },
                    fontSize = if (specimenFontFamily == PlaywriteUsTradFontFamily) 17.sp else 19.sp,
                    color = Color.White,
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (selected) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.admin_theme_active_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }

                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 2.dp),
                ) {
                    swatches.forEach { swatchColor ->
                        Box(
                            modifier = Modifier
                                .size(13.dp)
                                .clip(CircleShape)
                                .background(swatchColor),
                        )
                    }
                }
            }

            if (selected) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = stringResource(R.string.admin_theme_active_badge),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun FeatureFlagRow(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag),
        )
    }
}

@Composable
internal fun AdminModerationAndAccessSection(
    reportsState: StreamState<List<ContentReportRecord>>,
    adminConfig: AdminAccessConfig,
    isSaving: Boolean,
    onResolveReport: (String) -> Unit,
    onAddCoAdmin: (String) -> Unit,
    onRemoveCoAdmin: (String) -> Unit,
) {
    var newAdminEmail by remember { mutableStateOf("") }
    val dateFormat = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Authorized Administrators Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(R.string.admin_access_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Text(
                        text = stringResource(R.string.admin_access_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = ROOT_ADMIN_EMAIL,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                text = stringResource(R.string.admin_root_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }

                    adminConfig.emails.forEach { coAdmin ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = coAdmin,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = { onRemoveCoAdmin(coAdmin) },
                                enabled = !isSaving,
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = stringResource(R.string.history_remove),
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = newAdminEmail,
                            onValueChange = { newAdminEmail = it },
                            label = { Text(stringResource(R.string.admin_add_email_label)) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_add_email_input"),
                        )
                        Button(
                            onClick = {
                                onAddCoAdmin(newAdminEmail)
                                newAdminEmail = ""
                            },
                            enabled = !isSaving && newAdminEmail.isNotBlank(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("admin_add_email_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = stringResource(R.string.admin_add_button),
                            )
                        }
                    }
                }
            }
        }

        // UGC Moderation Reports Queue
        item {
            Text(
                text = stringResource(R.string.admin_reports_queue_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        when (reportsState) {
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
                item { AdminErrorCard(message = reportsState.message) }
            }

            is StreamState.Success -> {
                if (reportsState.data.isEmpty()) {
                    item {
                        EmptyAdminCard(text = stringResource(R.string.admin_reports_empty))
                    }
                } else {
                    items(reportsState.data, key = { it.id }) { report ->
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "${report.targetType.uppercase(Locale.US)} · ${report.reason}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                    Text(
                                        text = report.createdAt?.toDate()?.let { dateFormat.format(it) } ?: "—",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = "Reported UID: ${report.reportedUserId}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (!report.details.isNullOrBlank()) {
                                    Text(
                                        text = report.details,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    TextButton(
                                        onClick = { onResolveReport(report.id) },
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.admin_report_resolve_action))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
fun MaintenanceModeScreen(
    onSignOutClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier
                .widthIn(max = 440.dp)
                .fillMaxWidth()
                .testTag("maintenance_mode_screen"),
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.size(64.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Build,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.maintenance_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.maintenance_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onSignOutClick,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.history_sign_out))
                }
            }
        }
    }
}
