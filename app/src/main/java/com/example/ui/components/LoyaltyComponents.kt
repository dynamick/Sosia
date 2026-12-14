package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import com.example.ui.icons.AutoAwesome
import com.example.ui.icons.Explore
import com.example.ui.icons.LocalFireDepartment
import com.example.ui.icons.NotificationsActive
import com.example.ui.icons.Public
import com.example.ui.icons.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.GlobalSosiaMatch
import com.example.data.LoyaltyCalculator
import com.example.data.LoyaltyTier
import com.example.data.UserLoyaltyStatus
import com.example.loyalty.LoyaltyReminderManager
import com.example.ui.screens.ProfileAvatarCircle
import com.example.ui.theme.LocalSosiaDesignTokens

fun loyaltyTierIcon(tier: LoyaltyTier): ImageVector = when (tier) {
    LoyaltyTier.EXPLORER -> Icons.Default.Explore
    LoyaltyTier.SEEKER -> Icons.Default.AutoAwesome
    LoyaltyTier.GLOBETROTTER -> Icons.Default.Public
    LoyaltyTier.LEGEND -> Icons.Default.WorkspacePremium
}

@Composable
fun LoyaltyRankBadge(
    tier: LoyaltyTier,
    streakDays: Int = 0,
    compact: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val (containerColor, contentColor) = when (tier) {
        LoyaltyTier.EXPLORER -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        LoyaltyTier.SEEKER -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        LoyaltyTier.GLOBETROTTER -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        LoyaltyTier.LEGEND -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
    }
    val tierLabel = stringResource(tier.labelRes)
    val badgeText = if (!compact && streakDays > 0) {
        stringResource(R.string.loyalty_badge_with_streak, tierLabel, streakDays)
    } else {
        tierLabel
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(50),
        modifier = modifier.semantics {
            contentDescription = badgeText
        },
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 8.dp else 10.dp,
                vertical = if (compact) 3.dp else 5.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = loyaltyTierIcon(tier),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(if (compact) 12.dp else 14.dp),
            )
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun ScanLoyaltyCompactBanner(
    status: UserLoyaltyStatus,
    dailySosia: GlobalSosiaMatch?,
    isClaimingCheckIn: Boolean,
    onClaimCheckIn: () -> Unit,
    onOpenDailySosia: (GlobalSosiaMatch) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalSosiaDesignTokens.current
    val todayIso = remember { LoyaltyCalculator.todayIsoDate() }
    val checkedInToday = status.isCheckedInToday(todayIso)
    val activeStreak = status.activeStreak(todayIso)
    val tier = status.resolvedTier()
    val ctaShape = RoundedCornerShape(tokens.ctaCornerRadius)

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("scan_loyalty_banner"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    color = if (activeStreak > 0) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    shape = CircleShape,
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.LocalFireDepartment,
                            contentDescription = stringResource(R.string.loyalty_streak_cd),
                            tint = if (activeStreak > 0) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = if (activeStreak > 0) {
                                stringResource(R.string.loyalty_streak_days_short, activeStreak)
                            } else {
                                stringResource(R.string.loyalty_start_streak_title)
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        LoyaltyRankBadge(tier = tier, compact = true)
                    }
                    val nextTier = tier.nextTier()
                    val subtitle = if (!checkedInToday) {
                        stringResource(R.string.loyalty_banner_checkin_prompt)
                    } else if (nextTier != null) {
                        val remaining = LoyaltyCalculator.daysRemainingForNextTier(status)
                        stringResource(
                            R.string.loyalty_banner_next_tier_hint,
                            remaining.coerceAtLeast(1),
                            stringResource(nextTier.labelRes),
                        )
                    } else {
                        stringResource(R.string.loyalty_banner_max_tier_hint)
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (!checkedInToday) {
                    Button(
                        onClick = onClaimCheckIn,
                        enabled = !isClaimingCheckIn,
                        shape = ctaShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Transparent,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .background(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(tokens.ctaGradientStart, tokens.ctaGradientEnd),
                                ),
                                shape = ctaShape,
                            )
                            .testTag("loyalty_scan_checkin_button"),
                    ) {
                        if (isClaimingCheckIn) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.loyalty_checkin_cta_short),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                            )
                        }
                    }
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.testTag("loyalty_scan_checked_in_pill"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = stringResource(R.string.loyalty_checked_in_today),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = stringResource(R.string.loyalty_checked_in_today),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }
            }

            if (dailySosia != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable { onOpenDailySosia(dailySosia) }
                        .testTag("loyalty_daily_sosia_card"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ProfileAvatarCircle(
                            avatarUrl = dailySosia.profile.avatarUrl,
                            portraitBase64 = dailySosia.profile.portraitBase64,
                            displayName = dailySosia.profile.displayName,
                            sizeDp = 38,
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
                                    text = stringResource(R.string.loyalty_daily_sosia_eyebrow),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                if (tier.unlocksDailySosiaAutoInsight) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(50),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.AutoAwesome,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(10.dp),
                                            )
                                            Text(
                                                text = stringResource(R.string.loyalty_ai_auto_pill),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            )
                                        }
                                    }
                                }
                            }
                            Text(
                                text = stringResource(
                                    R.string.loyalty_daily_sosia_summary,
                                    dailySosia.profile.displayName,
                                    dailySosia.profile.city,
                                    dailySosia.similarityPercent,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = stringResource(R.string.loyalty_daily_sosia_open_cd),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileLoyaltyPassportCard(
    status: UserLoyaltyStatus,
    isClaimingCheckIn: Boolean,
    onClaimCheckIn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val tokens = LocalSosiaDesignTokens.current
    val todayIso = remember { LoyaltyCalculator.todayIsoDate() }
    val checkedInToday = status.isCheckedInToday(todayIso)
    val activeStreak = status.activeStreak(todayIso)
    val tier = status.resolvedTier()
    val nextTier = tier.nextTier()
    val progress = remember(status) { LoyaltyCalculator.progressFractionToNextTier(status) }
    val sevenDaySlots = remember(status) { LoyaltyCalculator.buildLastSevenDaysSlots(status) }
    val ctaShape = RoundedCornerShape(tokens.ctaCornerRadius)

    var reminderEnabled by remember(context) {
        mutableStateOf(LoyaltyReminderManager.isReminderEnabled(context))
    }
    var permissionDeniedNotice by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            permissionDeniedNotice = false
            reminderEnabled = true
            LoyaltyReminderManager.setReminderEnabled(context, true)
        } else {
            permissionDeniedNotice = true
            reminderEnabled = false
            LoyaltyReminderManager.setReminderEnabled(context, false)
        }
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = modifier
            .fillMaxWidth()
            .testTag("profile_loyalty_passport_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header + Check-In CTA
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.loyalty_passport_eyebrow),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(tier.labelRes),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        LoyaltyRankBadge(tier = tier, compact = true)
                    }
                }
                if (!checkedInToday) {
                    Button(
                        onClick = onClaimCheckIn,
                        enabled = !isClaimingCheckIn,
                        shape = ctaShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Transparent,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .background(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(tokens.ctaGradientStart, tokens.ctaGradientEnd),
                                ),
                                shape = ctaShape,
                            )
                            .testTag("loyalty_profile_checkin_button"),
                    ) {
                        if (isClaimingCheckIn) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.loyalty_checkin_cta_short),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }

            // 3-Column Metrics Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LoyaltyMetricTile(
                    value = activeStreak.toString(),
                    label = stringResource(R.string.loyalty_metric_current_streak),
                    highlighted = activeStreak > 0,
                    modifier = Modifier.weight(1f),
                )
                LoyaltyMetricTile(
                    value = status.longestStreak.toString(),
                    label = stringResource(R.string.loyalty_metric_best_streak),
                    highlighted = false,
                    modifier = Modifier.weight(1f),
                )
                LoyaltyMetricTile(
                    value = status.totalCheckIns.toString(),
                    label = stringResource(R.string.loyalty_metric_total_days),
                    highlighted = false,
                    modifier = Modifier.weight(1f),
                )
            }

            // 7-Day Visual Check-In Strip
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.loyalty_last_7_days_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    sevenDaySlots.forEach { slot ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Surface(
                                color = when {
                                    slot.checkedIn -> MaterialTheme.colorScheme.primary
                                    slot.isToday -> MaterialTheme.colorScheme.primaryContainer
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                },
                                shape = CircleShape,
                                border = if (slot.isToday && !slot.checkedIn) {
                                    BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                } else {
                                    null
                                },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (slot.checkedIn) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = slot.dayShortLabel,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    } else {
                                        Text(
                                            text = slot.dayShortLabel.take(1),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (slot.isToday) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        )
                                    }
                                }
                            }
                            Text(
                                text = slot.dayShortLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (slot.isToday) FontWeight.Bold else FontWeight.Normal,
                                color = if (slot.isToday) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }
            }

            // Tier Progression Bar
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (nextTier != null) {
                            stringResource(
                                R.string.loyalty_next_tier_progress_label,
                                stringResource(nextTier.labelRes),
                            )
                        } else {
                            stringResource(R.string.loyalty_max_tier_reached_label)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${(progress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                LinearProgressIndicator(
                    progress = { progress },
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(50)),
                )
            }

            // Rewards Ladder
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.loyalty_rewards_ladder_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
                LoyaltyTier.entries.forEach { entry ->
                    val unlocked = tier.ordinal >= entry.ordinal
                    Surface(
                        color = if (unlocked) {
                            MaterialTheme.colorScheme.surface
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = if (unlocked) Icons.Default.CheckCircle else Icons.Default.Lock,
                                contentDescription = null,
                                tint = if (unlocked) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(18.dp),
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = stringResource(entry.labelRes),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(entry.perkSummaryRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Opt-in Local Daily Reminder Toggle
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.loyalty_reminder_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.loyalty_reminder_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = reminderEnabled,
                        onCheckedChange = { wantEnabled ->
                            if (!wantEnabled) {
                                permissionDeniedNotice = false
                                reminderEnabled = false
                                LoyaltyReminderManager.setReminderEnabled(context, false)
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS,
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    permissionDeniedNotice = false
                                    reminderEnabled = true
                                    LoyaltyReminderManager.setReminderEnabled(context, true)
                                } else {
                                    runCatching {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }.onFailure {
                                        permissionDeniedNotice = true
                                        reminderEnabled = false
                                    }
                                }
                            } else {
                                permissionDeniedNotice = false
                                reminderEnabled = true
                                LoyaltyReminderManager.setReminderEnabled(context, true)
                            }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("loyalty_reminder_switch"),
                    )
                }
                if (permissionDeniedNotice) {
                    Text(
                        text = stringResource(R.string.loyalty_reminder_permission_denied),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun LoyaltyMetricTile(
    value: String,
    label: String,
    highlighted: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        shape = MaterialTheme.shapes.medium,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = if (highlighted) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlighted) {
                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
