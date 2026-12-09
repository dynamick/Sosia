package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Calendar
import java.util.Locale
import kotlin.math.max

const val ROOT_ADMIN_EMAIL = "michele.gobbi@gmail.com"
const val DESIGN_SYSTEM_SOSIA_EDITORIAL = "sosia_editorial"
const val DESIGN_SYSTEM_TINDER = "tinder"
const val DESIGN_SYSTEM_MATCHA = "matcha"

@Keep
@IgnoreExtraProperties
data class AppFeatureFlags(
    val aiScanEnabled: Boolean = true,
    val dualCompareEnabled: Boolean = true,
    val playfulEstimatesEnabled: Boolean = true,
    val globalAtlasEnabled: Boolean = true,
    val lookalikeChatEnabled: Boolean = true,
    val autoPublishFirstScanEnabled: Boolean = true,
    val launchBoostVirtualProfilesEnabled: Boolean = true,
    val bannerAdsEnabled: Boolean = true,
    val rewardedAdsEnabled: Boolean = true,
    val loyaltyEnabled: Boolean = true,
    val maintenanceMode: Boolean = false,
    val dailyScanLimitPerUser: Long = 10L,
    val designSystemTheme: String = DESIGN_SYSTEM_SOSIA_EDITORIAL,
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AdminAccessConfig(
    val emails: List<String> = emptyList(),
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class UserTelemetry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val appVersion: String = "1.0",
    val locale: String = "en",
    val sessionCount: Long = 1L,
    val totalAiScans: Long = 0L,
    val totalDualCompares: Long = 0L,
    val totalMatchInsights: Long = 0L,
    val totalChatMessages: Long = 0L,
    val estimatedInputTokens: Long = 0L,
    val estimatedOutputTokens: Long = 0L,
    @ServerTimestamp val firstSeenAt: Timestamp? = null,
    @ServerTimestamp val lastActiveAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AiUsageEvent(
    @DocumentId val id: String = "",
    val userId: String = "",
    val operation: String = "face_scan",
    val modelName: String = "",
    val usedFallback: Boolean = false,
    val success: Boolean = true,
    val latencyMs: Long = 0L,
    val inputTokens: Long = 0L,
    val outputTokens: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ContentReportRecord(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val reportedUserId: String = "",
    val targetType: String = "profile",
    val reason: String = "other",
    val targetId: String? = null,
    val details: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

data class AiCallMetrics(
    val operation: String,
    val modelName: String,
    val usedFallback: Boolean,
    val success: Boolean,
    val latencyMs: Long,
    val inputTokens: Long,
    val outputTokens: Long,
)

data class DailyTrafficPoint(
    val dayLabel: String,
    val primaryCalls: Int,
    val fallbackCalls: Int,
    val failedCalls: Int,
) {
    val totalCalls: Int get() = primaryCalls + fallbackCalls + failedCalls
}

data class LocaleShare(
    val locale: String,
    val count: Int,
    val fraction: Float,
)

data class AdminCostBreakdown(
    val aiCostUsd: Double,
    val firestoreCostUsd: Double,
    val totalObservedCostUsd: Double,
    val projectedMonthlyUsd: Double,
    val costPerActiveUserUsd: Double,
    val estimatedFirestoreReads: Long,
    val estimatedFirestoreWrites: Long,
    val estimatedEgressMb: Double,
    val withinFreeTier: Boolean,
) {
    val totalObservedCostEur: Double get() = totalObservedCostUsd * USD_TO_EUR
    val projectedMonthlyEur: Double get() = projectedMonthlyUsd * USD_TO_EUR
    val aiCostEur: Double get() = aiCostUsd * USD_TO_EUR
    val firestoreCostEur: Double get() = firestoreCostUsd * USD_TO_EUR
    val costPerActiveUserEur: Double get() = costPerActiveUserUsd * USD_TO_EUR

    companion object {
        private const val USD_TO_EUR = 0.93
    }
}

data class AdminDashboardSnapshot(
    val totalUsers: Int = 0,
    val dau24h: Int = 0,
    val wau7d: Int = 0,
    val mau30d: Int = 0,
    val totalSessions: Long = 0L,
    val publicAtlasProfiles: Int = 0,
    val privateAtlasProfiles: Int = 0,
    val totalScans: Long = 0L,
    val totalDualCompares: Long = 0L,
    val totalMatchInsights: Long = 0L,
    val totalChatMessages: Long = 0L,
    val totalAiEvents: Int = 0,
    val aiCalls24h: Int = 0,
    val aiSuccessRatePercent: Int = 100,
    val aiFallbackRatePercent: Int = 0,
    val avgAiLatencyMs: Long = 0L,
    val totalInputTokens: Long = 0L,
    val totalOutputTokens: Long = 0L,
    val dailyTraffic: List<DailyTrafficPoint> = emptyList(),
    val topLocales: List<LocaleShare> = emptyList(),
    val recentUsers: List<UserTelemetry> = emptyList(),
    val recentAiEvents: List<AiUsageEvent> = emptyList(),
    val costBreakdown: AdminCostBreakdown = AdminCostBreakdown(
        aiCostUsd = 0.0,
        firestoreCostUsd = 0.0,
        totalObservedCostUsd = 0.0,
        projectedMonthlyUsd = 0.0,
        costPerActiveUserUsd = 0.0,
        estimatedFirestoreReads = 0L,
        estimatedFirestoreWrites = 0L,
        estimatedEgressMb = 0.0,
        withinFreeTier = true,
    ),
)

object AdminMetricsCalculator {
    // Baseline API pricing (USD per 1M tokens)
    private const val LITE_INPUT_USD_PER_M = 0.10
    private const val LITE_OUTPUT_USD_PER_M = 0.40
    private const val FLASH_INPUT_USD_PER_M = 0.30
    private const val FLASH_OUTPUT_USD_PER_M = 2.50

    // Baseline Firestore Blaze pricing (USD)
    private const val FIRESTORE_READ_USD_PER_100K = 0.06
    private const val FIRESTORE_WRITE_USD_PER_100K = 0.18
    private const val FIRESTORE_EGRESS_USD_PER_GB = 0.12
    private const val MONTHLY_FREE_READS = 1_500_000L
    private const val MONTHLY_FREE_WRITES = 600_000L
    private const val MONTHLY_FREE_EGRESS_MB = 10_240.0

    fun compute(
        users: List<UserTelemetry>,
        events: List<AiUsageEvent>,
        profiles: List<SosiaProfile>,
        nowMs: Long = System.currentTimeMillis(),
    ): AdminDashboardSnapshot {
        val dayMs = 24L * 60L * 60L * 1000L
        val cutoff24h = nowMs - dayMs
        val cutoff7d = nowMs - 7L * dayMs
        val cutoff30d = nowMs - 30L * dayMs

        val dau = users.count { (it.lastActiveAt?.toDate()?.time ?: 0L) >= cutoff24h }
        val wau = users.count { (it.lastActiveAt?.toDate()?.time ?: 0L) >= cutoff7d }
        val mau = users.count { (it.lastActiveAt?.toDate()?.time ?: 0L) >= cutoff30d }

        val totalSessions = users.sumOf { it.sessionCount }
        val totalScans = users.sumOf { it.totalAiScans }
        val totalDualCompares = users.sumOf { it.totalDualCompares }
        val totalMatchInsights = users.sumOf { it.totalMatchInsights }
        val totalChatMessages = users.sumOf { it.totalChatMessages }

        val publicProfiles = profiles.count { it.isPubliclyVisible() }
        val privateProfiles = profiles.size - publicProfiles

        val aiCalls24h = events.count { (it.createdAt?.toDate()?.time ?: 0L) >= cutoff24h }
        val successfulEvents = events.count { it.success }
        val fallbackEvents = events.count { it.usedFallback }
        val successRate = if (events.isEmpty()) 100 else ((successfulEvents * 100.0) / events.size).toInt()
        val fallbackRate = if (events.isEmpty()) 0 else ((fallbackEvents * 100.0) / events.size).toInt()
        val avgLatency = if (events.isEmpty()) 0L else events.sumOf { it.latencyMs } / events.size

        val eventInputTokens = events.sumOf { it.inputTokens }
        val eventOutputTokens = events.sumOf { it.outputTokens }
        val userInputTokens = users.sumOf { it.estimatedInputTokens }
        val userOutputTokens = users.sumOf { it.estimatedOutputTokens }
        val totalInputTokens = max(eventInputTokens, userInputTokens)
        val totalOutputTokens = max(eventOutputTokens, userOutputTokens)

        // Compute real AI cost from individual events (or user totals if events were trimmed)
        val aiCostFromEvents = events.sumOf { ev ->
            val inRate = if (ev.usedFallback) FLASH_INPUT_USD_PER_M else LITE_INPUT_USD_PER_M
            val outRate = if (ev.usedFallback) FLASH_OUTPUT_USD_PER_M else LITE_OUTPUT_USD_PER_M
            (ev.inputTokens / 1_000_000.0) * inRate + (ev.outputTokens / 1_000_000.0) * outRate
        }
        val aiCostFromUsers = (userInputTokens / 1_000_000.0) * LITE_INPUT_USD_PER_M +
            (userOutputTokens / 1_000_000.0) * LITE_OUTPUT_USD_PER_M
        val aiCostUsd = max(aiCostFromEvents, aiCostFromUsers)

        // Estimate Firestore reads, writes, and portrait egress from real session & activity counts
        val atlasFetchSize = profiles.size.coerceIn(1, 50).toLong()
        val estimatedReads = (totalSessions * (atlasFetchSize + 8L)) + (totalChatMessages * 3L)
        val estimatedWrites = totalSessions + (totalScans * 3L) + (totalDualCompares * 2L) +
            (totalMatchInsights * 2L) + (totalChatMessages * 2L) + profiles.size.toLong()
        val avgPortraitKb = 32.0
        val estimatedEgressMb = (totalSessions * atlasFetchSize * avgPortraitKb) / 1024.0

        val billableReads = max(0L, estimatedReads - MONTHLY_FREE_READS)
        val billableWrites = max(0L, estimatedWrites - MONTHLY_FREE_WRITES)
        val billableEgressGb = max(0.0, (estimatedEgressMb - MONTHLY_FREE_EGRESS_MB) / 1024.0)

        val firestoreCostUsd = (billableReads / 100_000.0) * FIRESTORE_READ_USD_PER_100K +
            (billableWrites / 100_000.0) * FIRESTORE_WRITE_USD_PER_100K +
            billableEgressGb * FIRESTORE_EGRESS_USD_PER_GB

        val totalObservedCostUsd = aiCostUsd + firestoreCostUsd
        val events7d = events.filter { (it.createdAt?.toDate()?.time ?: 0L) >= cutoff7d }
        val aiCost7dUsd = events7d.sumOf { ev ->
            val inRate = if (ev.usedFallback) FLASH_INPUT_USD_PER_M else LITE_INPUT_USD_PER_M
            val outRate = if (ev.usedFallback) FLASH_OUTPUT_USD_PER_M else LITE_OUTPUT_USD_PER_M
            (ev.inputTokens / 1_000_000.0) * inRate + (ev.outputTokens / 1_000_000.0) * outRate
        }
        val projectedMonthlyUsd = max(totalObservedCostUsd, (aiCost7dUsd * (30.0 / 7.0)) + firestoreCostUsd)
        val activeDenominator = max(1, max(mau, users.size))
        val costPerActiveUserUsd = projectedMonthlyUsd / activeDenominator

        // Build 7-day daily AI traffic buckets
        val dailyBuckets = build7DayTraffic(events, nowMs)

        // Locale distribution
        val localeCounts = users
            .groupingBy { it.locale.substringBefore("-").lowercase(Locale.US).ifBlank { "en" } }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(5)
        val totalUsersSafe = max(1, users.size)
        val topLocales = localeCounts.map { (loc, count) ->
            LocaleShare(
                locale = loc.uppercase(Locale.US),
                count = count,
                fraction = count.toFloat() / totalUsersSafe.toFloat(),
            )
        }

        return AdminDashboardSnapshot(
            totalUsers = users.size,
            dau24h = dau,
            wau7d = wau,
            mau30d = mau,
            totalSessions = totalSessions,
            publicAtlasProfiles = publicProfiles,
            privateAtlasProfiles = privateProfiles,
            totalScans = totalScans,
            totalDualCompares = totalDualCompares,
            totalMatchInsights = totalMatchInsights,
            totalChatMessages = totalChatMessages,
            totalAiEvents = events.size,
            aiCalls24h = aiCalls24h,
            aiSuccessRatePercent = successRate,
            aiFallbackRatePercent = fallbackRate,
            avgAiLatencyMs = avgLatency,
            totalInputTokens = totalInputTokens,
            totalOutputTokens = totalOutputTokens,
            dailyTraffic = dailyBuckets,
            topLocales = topLocales,
            recentUsers = users.sortedByDescending { it.lastActiveAt?.seconds ?: 0L }.take(15),
            recentAiEvents = events.sortedByDescending { it.createdAt?.seconds ?: 0L }.take(20),
            costBreakdown = AdminCostBreakdown(
                aiCostUsd = aiCostUsd,
                firestoreCostUsd = firestoreCostUsd,
                totalObservedCostUsd = totalObservedCostUsd,
                projectedMonthlyUsd = projectedMonthlyUsd,
                costPerActiveUserUsd = costPerActiveUserUsd,
                estimatedFirestoreReads = estimatedReads,
                estimatedFirestoreWrites = estimatedWrites,
                estimatedEgressMb = estimatedEgressMb,
                withinFreeTier = billableReads == 0L && billableWrites == 0L && billableEgressGb == 0.0,
            ),
        )
    }

    private fun build7DayTraffic(events: List<AiUsageEvent>, nowMs: Long): List<DailyTrafficPoint> {
        val cal = Calendar.getInstance()
        cal.timeInMillis = nowMs
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val todayStartMs = cal.timeInMillis
        val dayMs = 24L * 60L * 60L * 1000L

        return (6 downTo 0).map { daysAgo ->
            val start = todayStartMs - daysAgo * dayMs
            val end = start + dayMs
            val dayCal = Calendar.getInstance().apply { timeInMillis = start }
            val label = dayCal.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.SHORT, Locale.getDefault())
                ?.take(3)
                ?: "D-$daysAgo"
            var primary = 0
            var fallback = 0
            var failed = 0
            events.forEach { ev ->
                val ts = ev.createdAt?.toDate()?.time ?: return@forEach
                if (ts in start until end) {
                    when {
                        !ev.success -> failed++
                        ev.usedFallback -> fallback++
                        else -> primary++
                    }
                }
            }
            DailyTrafficPoint(
                dayLabel = label,
                primaryCalls = primary,
                fallbackCalls = fallback,
                failedCalls = failed,
            )
        }
    }
}
