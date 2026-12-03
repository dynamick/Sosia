package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.AdminDashboardSnapshot
import com.example.data.AiUsageEvent
import com.example.data.DailyTrafficPoint
import com.example.data.UserTelemetry
import com.example.ui.AdminViewModel
import com.example.ui.StreamState
import java.text.SimpleDateFormat
import java.util.Locale

private enum class AdminSection(
    val labelRes: Int,
    val icon: ImageVector,
    val tag: String,
) {
    OVERVIEW(R.string.admin_tab_overview, Icons.Default.AutoGraph, "admin_tab_overview"),
    AI_COSTS(R.string.admin_tab_ai_costs, Icons.Default.Memory, "admin_tab_ai_costs"),
    FLAGS(R.string.admin_tab_flags, Icons.Default.Tune, "admin_tab_flags"),
    SAFETY(R.string.admin_tab_moderation, Icons.Default.Flag, "admin_tab_moderation"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    adminViewModel: AdminViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val dashboardState by adminViewModel.dashboardState.collectAsStateWithLifecycle()
    val featureFlags by adminViewModel.featureFlagsState.collectAsStateWithLifecycle()
    val reportsState by adminViewModel.reportsState.collectAsStateWithLifecycle()
    val adminConfig by adminViewModel.adminAccessConfig.collectAsStateWithLifecycle()
    val isSaving by adminViewModel.isSaving.collectAsStateWithLifecycle()
    val banner by adminViewModel.adminBanner.collectAsStateWithLifecycle()

    var activeSection by rememberSaveable { mutableStateOf(AdminSection.OVERVIEW) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(banner) {
        val msg = banner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            adminViewModel.clearBanner()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("admin_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.policy_close),
                        )
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.AdminPanelSettings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.admin_panel_title),
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = adminViewModel.adminEmail,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                actions = {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.padding(end = 12.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                            Text(
                                text = stringResource(R.string.admin_live_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize(),
            ) {
                // Section selector chips
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(AdminSection.entries) { section ->
                        FilterChip(
                            selected = activeSection == section,
                            onClick = { activeSection = section },
                            label = { Text(stringResource(section.labelRes)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = section.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag(section.tag),
                        )
                    }
                }

                when (activeSection) {
                    AdminSection.OVERVIEW -> {
                        AdminOverviewSection(dashboardState = dashboardState)
                    }

                    AdminSection.AI_COSTS -> {
                        AdminAiAndCostsSection(dashboardState = dashboardState)
                    }

                    AdminSection.FLAGS -> {
                        AdminFeatureFlagsSection(
                            flags = featureFlags,
                            isSaving = isSaving,
                            onSaveFlags = { updated ->
                                adminViewModel.updateFlags(
                                    updated = updated,
                                    successMessage = context.getString(R.string.admin_flags_saved),
                                    failureMessage = context.getString(R.string.safety_action_failed),
                                )
                            },
                        )
                    }

                    AdminSection.SAFETY -> {
                        AdminModerationAndAccessSection(
                            reportsState = reportsState,
                            adminConfig = adminConfig,
                            isSaving = isSaving,
                            onResolveReport = { reportId ->
                                adminViewModel.resolveReport(
                                    reportId = reportId,
                                    successMessage = context.getString(R.string.admin_report_resolved),
                                    failureMessage = context.getString(R.string.safety_action_failed),
                                )
                            },
                            onAddCoAdmin = { email ->
                                adminViewModel.addCoAdminEmail(
                                    rawEmail = email,
                                    invalidMessage = context.getString(R.string.admin_invalid_email),
                                    successMessage = context.getString(R.string.admin_co_admin_updated),
                                    failureMessage = context.getString(R.string.safety_action_failed),
                                )
                            },
                            onRemoveCoAdmin = { email ->
                                adminViewModel.removeCoAdminEmail(
                                    emailToRemove = email,
                                    successMessage = context.getString(R.string.admin_co_admin_updated),
                                    failureMessage = context.getString(R.string.safety_action_failed),
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminOverviewSection(
    dashboardState: StreamState<AdminDashboardSnapshot>,
) {
    val dateFormat = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    when (dashboardState) {
        StreamState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        is StreamState.Error -> {
            AdminErrorCard(message = dashboardState.message)
        }

        is StreamState.Success -> {
            val data = dashboardState.data
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Hero KPI banner
                item {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            modifier = Modifier
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            MaterialTheme.colorScheme.primaryContainer,
                                            MaterialTheme.colorScheme.secondaryContainer,
                                        ),
                                    ),
                                )
                                .padding(20.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.People,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    Text(
                                        text = stringResource(R.string.admin_installs_users_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    HeroMetric(
                                        value = data.totalUsers.toString(),
                                        label = stringResource(R.string.admin_metric_total_users),
                                    )
                                    HeroMetric(
                                        value = data.dau24h.toString(),
                                        label = stringResource(R.string.admin_metric_dau),
                                    )
                                    HeroMetric(
                                        value = data.wau7d.toString(),
                                        label = stringResource(R.string.admin_metric_wau),
                                    )
                                    HeroMetric(
                                        value = data.mau30d.toString(),
                                        label = stringResource(R.string.admin_metric_mau),
                                    )
                                }
                            }
                        }
                    }
                }

                // 2x2 Usage Grid
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        KpiStatCard(
                            title = stringResource(R.string.admin_metric_sessions),
                            value = data.totalSessions.toString(),
                            subtitle = stringResource(
                                R.string.admin_metric_atlas_split,
                                data.publicAtlasProfiles,
                                data.privateAtlasProfiles,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        KpiStatCard(
                            title = stringResource(R.string.admin_metric_scans),
                            value = data.totalScans.toString(),
                            subtitle = stringResource(
                                R.string.admin_metric_compares_chats,
                                data.totalDualCompares,
                                data.totalChatMessages,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // Top Locales Breakdown
                if (data.topLocales.isNotEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.admin_locales_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                data.topLocales.forEach { share ->
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = share.locale,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = "${share.count} (${(share.fraction * 100).toInt()}%)",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { share.fraction.coerceIn(0.05f, 1f) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(999.dp)),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Recent active installations
                item {
                    Text(
                        text = stringResource(R.string.admin_recent_users_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }

                if (data.recentUsers.isEmpty()) {
                    item {
                        EmptyAdminCard(text = stringResource(R.string.admin_empty_telemetry))
                    }
                } else {
                    items(data.recentUsers, key = { it.userId.ifBlank { it.id } }) { user ->
                        RecentUserTelemetryRow(user = user, dateFormat = dateFormat)
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun AdminAiAndCostsSection(
    dashboardState: StreamState<AdminDashboardSnapshot>,
) {
    val dateFormat = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    when (dashboardState) {
        StreamState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        is StreamState.Error -> {
            AdminErrorCard(message = dashboardState.message)
        }

        is StreamState.Success -> {
            val data = dashboardState.data
            val cost = data.costBreakdown

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Cost Estimation Hero Card
                item {
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.admin_cost_estimated_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Surface(
                                    color = if (cost.withinFreeTier) {
                                        MaterialTheme.colorScheme.tertiaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (cost.withinFreeTier) R.string.admin_free_tier_ok
                                            else R.string.admin_blaze_active,
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (cost.withinFreeTier) {
                                            MaterialTheme.colorScheme.onTertiaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        },
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }

                            Text(
                                text = String.format(
                                    Locale.US,
                                    "€%.4f / mo  ($%.4f)",
                                    cost.projectedMonthlyEur,
                                    cost.projectedMonthlyUsd,
                                ),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                            )

                            Text(
                                text = stringResource(
                                    R.string.admin_cost_observed_line,
                                    String.format(Locale.US, "€%.4f", cost.totalObservedCostEur),
                                    String.format(Locale.US, "€%.5f", cost.costPerActiveUserEur),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column {
                                    Text(
                                        text = stringResource(R.string.admin_cost_ai_label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = String.format(Locale.US, "€%.4f", cost.aiCostEur),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                Column {
                                    Text(
                                        text = stringResource(R.string.admin_cost_firestore_label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = String.format(Locale.US, "€%.4f", cost.firestoreCostEur),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                Column {
                                    Text(
                                        text = stringResource(R.string.admin_cost_egress_label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = String.format(Locale.US, "%.1f MB", cost.estimatedEgressMb),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }

                // AI Traffic KPI Row
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        KpiStatCard(
                            title = stringResource(R.string.admin_ai_calls_label),
                            value = data.totalAiEvents.toString(),
                            subtitle = stringResource(R.string.admin_ai_calls_24h, data.aiCalls24h),
                            modifier = Modifier.weight(1f),
                        )
                        KpiStatCard(
                            title = stringResource(R.string.admin_ai_health_label),
                            value = "${data.aiSuccessRatePercent}%",
                            subtitle = stringResource(
                                R.string.admin_ai_latency_fallback,
                                data.avgAiLatencyMs,
                                data.aiFallbackRatePercent,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // Token & DB Volume Card
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text(
                                    text = stringResource(R.string.admin_tokens_in_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = formatCompactNumber(data.totalInputTokens),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                            Column {
                                Text(
                                    text = stringResource(R.string.admin_tokens_out_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = formatCompactNumber(data.totalOutputTokens),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                            Column {
                                Text(
                                    text = stringResource(R.string.admin_db_ops_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "${formatCompactNumber(cost.estimatedFirestoreReads)}R / ${formatCompactNumber(cost.estimatedFirestoreWrites)}W",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                        }
                    }
                }

                // 7-Day AI Traffic Bar Chart (native Canvas)
                item {
                    AiTrafficBarChartCard(points = data.dailyTraffic)
                }

                // Recent AI Calls Log
                item {
                    Text(
                        text = stringResource(R.string.admin_recent_ai_events_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }

                if (data.recentAiEvents.isEmpty()) {
                    item {
                        EmptyAdminCard(text = stringResource(R.string.admin_empty_ai_events))
                    }
                } else {
                    items(data.recentAiEvents, key = { it.id }) { event ->
                        AiEventRow(event = event, dateFormat = dateFormat)
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun AiTrafficBarChartCard(points: List<DailyTrafficPoint>) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val fallbackColor = MaterialTheme.colorScheme.tertiary
    val errorColor = MaterialTheme.colorScheme.error
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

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
                text = stringResource(R.string.admin_chart_7d_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            val maxCalls = (points.maxOfOrNull { it.totalCalls } ?: 1).coerceAtLeast(1)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp),
            ) {
                if (points.isEmpty()) return@Canvas
                val slotWidth = size.width / points.size
                val barWidth = (slotWidth * 0.48f).coerceAtMost(36.dp.toPx())
                val radius = CornerRadius(6.dp.toPx(), 6.dp.toPx())

                points.forEachIndexed { idx, pt ->
                    val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                    // Background track
                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(left, 0f),
                        size = Size(barWidth, size.height),
                        cornerRadius = radius,
                    )
                    val total = pt.totalCalls
                    if (total > 0) {
                        val totalH = (total.toFloat() / maxCalls.toFloat()) * size.height
                        var currentBottom = size.height

                        if (pt.primaryCalls > 0) {
                            val h = (pt.primaryCalls.toFloat() / total.toFloat()) * totalH
                            drawRoundRect(
                                color = primaryColor,
                                topLeft = Offset(left, currentBottom - h),
                                size = Size(barWidth, h),
                                cornerRadius = radius,
                            )
                            currentBottom -= h
                        }
                        if (pt.fallbackCalls > 0) {
                            val h = (pt.fallbackCalls.toFloat() / total.toFloat()) * totalH
                            drawRoundRect(
                                color = fallbackColor,
                                topLeft = Offset(left, currentBottom - h),
                                size = Size(barWidth, h),
                                cornerRadius = radius,
                            )
                            currentBottom -= h
                        }
                        if (pt.failedCalls > 0) {
                            val h = (pt.failedCalls.toFloat() / total.toFloat()) * totalH
                            drawRoundRect(
                                color = errorColor,
                                topLeft = Offset(left, currentBottom - h),
                                size = Size(barWidth, h),
                                cornerRadius = radius,
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                points.forEach { pt ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = pt.totalCalls.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = pt.dayLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroMetric(value: String, label: String) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
        )
    }
}

@Composable
private fun KpiStatCard(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RecentUserTelemetryRow(
    user: UserTelemetry,
    dateFormat: SimpleDateFormat,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = user.displayName.ifBlank { user.userId.take(10) },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "v${user.appVersion} · ${user.locale} · ${user.sessionCount} sess · ${user.totalAiScans} scans",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = user.lastActiveAt?.toDate()?.let { dateFormat.format(it) } ?: "—",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
    }
}

@Composable
private fun AiEventRow(
    event: AiUsageEvent,
    dateFormat: SimpleDateFormat,
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = event.operation,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Surface(
                        color = when {
                            !event.success -> MaterialTheme.colorScheme.errorContainer
                            event.usedFallback -> MaterialTheme.colorScheme.tertiaryContainer
                            else -> MaterialTheme.colorScheme.primaryContainer
                        },
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = when {
                                !event.success -> "ERR"
                                event.usedFallback -> "FALLBACK"
                                else -> "OK"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                !event.success -> MaterialTheme.colorScheme.onErrorContainer
                                event.usedFallback -> MaterialTheme.colorScheme.onTertiaryContainer
                                else -> MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                Text(
                    text = "${event.modelName} · ${event.latencyMs}ms · ${event.inputTokens}↑ ${event.outputTokens}↓ tok",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = event.createdAt?.toDate()?.let { dateFormat.format(it) } ?: "—",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun AdminErrorCard(message: String) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Composable
internal fun EmptyAdminCard(text: String) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(18.dp),
        )
    }
}

private fun formatCompactNumber(value: Long): String = when {
    value >= 1_000_000L -> String.format(Locale.US, "%.1fM", value / 1_000_000.0)
    value >= 1_000L -> String.format(Locale.US, "%.1fK", value / 1_000.0)
    else -> value.toString()
}
