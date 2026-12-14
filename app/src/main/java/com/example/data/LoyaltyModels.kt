package com.example.data

import androidx.annotation.Keep
import androidx.annotation.StringRes
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

enum class LoyaltyTier(
    val wireValue: String,
    @StringRes val labelRes: Int,
    @StringRes val perkSummaryRes: Int,
    val minStreakDays: Int,
    val minTotalCheckIns: Int,
) {
    EXPLORER(
        wireValue = "explorer",
        labelRes = R.string.loyalty_tier_explorer,
        perkSummaryRes = R.string.loyalty_perk_explorer,
        minStreakDays = 0,
        minTotalCheckIns = 0,
    ),
    SEEKER(
        wireValue = "seeker",
        labelRes = R.string.loyalty_tier_seeker,
        perkSummaryRes = R.string.loyalty_perk_seeker,
        minStreakDays = 3,
        minTotalCheckIns = 5,
    ),
    GLOBETROTTER(
        wireValue = "globetrotter",
        labelRes = R.string.loyalty_tier_globetrotter,
        perkSummaryRes = R.string.loyalty_perk_globetrotter,
        minStreakDays = 7,
        minTotalCheckIns = 14,
    ),
    LEGEND(
        wireValue = "legend",
        labelRes = R.string.loyalty_tier_legend,
        perkSummaryRes = R.string.loyalty_perk_legend,
        minStreakDays = 14,
        minTotalCheckIns = 30,
    );

    val unlocksDailySosiaAutoInsight: Boolean
        get() = ordinal >= SEEKER.ordinal

    val unlocksAllMatchesAutoInsight: Boolean
        get() = ordinal >= GLOBETROTTER.ordinal

    fun nextTier(): LoyaltyTier? = when (this) {
        EXPLORER -> SEEKER
        SEEKER -> GLOBETROTTER
        GLOBETROTTER -> LEGEND
        LEGEND -> null
    }

    companion object {
        fun fromWireValue(value: String?): LoyaltyTier =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: EXPLORER

        fun fromNullableWireValue(value: String?): LoyaltyTier? =
            value?.takeIf { it.isNotBlank() }?.let { raw ->
                entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) }
            }

        fun forProgress(currentStreak: Int, totalCheckIns: Int): LoyaltyTier = when {
            currentStreak >= LEGEND.minStreakDays || totalCheckIns >= LEGEND.minTotalCheckIns -> LEGEND
            currentStreak >= GLOBETROTTER.minStreakDays || totalCheckIns >= GLOBETROTTER.minTotalCheckIns -> GLOBETROTTER
            currentStreak >= SEEKER.minStreakDays || totalCheckIns >= SEEKER.minTotalCheckIns -> SEEKER
            else -> EXPLORER
        }
    }
}

@Keep
@IgnoreExtraProperties
data class UserLoyaltyStatus(
    val userId: String = "",
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val totalCheckIns: Int = 0,
    val lastCheckInDate: String = "",
    val recentCheckInDates: List<String> = emptyList(),
    val loyaltyTier: String = LoyaltyTier.EXPLORER.wireValue,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun resolvedTier(): LoyaltyTier = LoyaltyTier.fromWireValue(loyaltyTier)

    fun isCheckedInToday(todayIso: String = LoyaltyCalculator.todayIsoDate()): Boolean =
        lastCheckInDate == todayIso

    /**
     * Effective streak visible right now: keeps the streak alive if the user checked in
     * today or yesterday; otherwise returns 0 so the UI never misleads about an expired streak.
     */
    fun activeStreak(todayIso: String = LoyaltyCalculator.todayIsoDate()): Int {
        if (currentStreak <= 0 || lastCheckInDate.isBlank()) return 0
        val yesterdayIso = LoyaltyCalculator.yesterdayIsoDate(todayIso)
        return if (lastCheckInDate == todayIso || lastCheckInDate == yesterdayIso) {
            currentStreak
        } else {
            0
        }
    }
}

data class LoyaltyCheckInOutcome(
    val updatedStatus: UserLoyaltyStatus,
    val alreadyCheckedInToday: Boolean,
    val rankedUpTo: LoyaltyTier?,
)

data class LoyaltyDaySlot(
    val isoDate: String,
    val dayShortLabel: String,
    val checkedIn: Boolean,
    val isToday: Boolean,
)

object LoyaltyCalculator {
    private const val ISO_PATTERN = "yyyy-MM-dd"

    fun todayIsoDate(nowMs: Long = System.currentTimeMillis()): String {
        val formatter = SimpleDateFormat(ISO_PATTERN, Locale.US)
        return formatter.format(Calendar.getInstance().apply { timeInMillis = nowMs }.time)
    }

    fun yesterdayIsoDate(todayIso: String = todayIsoDate()): String {
        val cal = parseIsoToCalendar(todayIso) ?: Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -1)
        return SimpleDateFormat(ISO_PATTERN, Locale.US).format(cal.time)
    }

    fun applyCheckIn(
        current: UserLoyaltyStatus,
        userId: String,
        todayIso: String = todayIsoDate(),
    ): LoyaltyCheckInOutcome {
        val previousTier = current.resolvedTier()
        if (current.lastCheckInDate == todayIso && current.totalCheckIns > 0) {
            val normalized = current.copy(
                userId = userId,
                loyaltyTier = LoyaltyTier.forProgress(current.currentStreak, current.totalCheckIns).wireValue,
            )
            return LoyaltyCheckInOutcome(
                updatedStatus = normalized,
                alreadyCheckedInToday = true,
                rankedUpTo = null,
            )
        }

        val yesterdayIso = yesterdayIsoDate(todayIso)
        val nextStreak = if (current.lastCheckInDate == yesterdayIso) {
            (current.currentStreak + 1).coerceAtMost(3650)
        } else {
            1
        }
        val nextLongest = max(current.longestStreak, nextStreak).coerceAtMost(3650)
        val nextTotal = (current.totalCheckIns + 1).coerceAtMost(10000)

        val updatedRecent = (current.recentCheckInDates + todayIso)
            .filter { it.length == 10 }
            .distinct()
            .sorted()
            .takeLast(7)

        val newTier = LoyaltyTier.forProgress(
            currentStreak = max(nextStreak, nextLongest),
            totalCheckIns = nextTotal,
        )
        val rankedUp = if (newTier.ordinal > previousTier.ordinal) newTier else null

        val updated = UserLoyaltyStatus(
            userId = userId,
            currentStreak = nextStreak,
            longestStreak = nextLongest,
            totalCheckIns = nextTotal,
            lastCheckInDate = todayIso,
            recentCheckInDates = updatedRecent,
            loyaltyTier = newTier.wireValue,
            updatedAt = current.updatedAt,
        )
        return LoyaltyCheckInOutcome(
            updatedStatus = updated,
            alreadyCheckedInToday = false,
            rankedUpTo = rankedUp,
        )
    }

    fun buildLastSevenDaysSlots(
        status: UserLoyaltyStatus,
        nowMs: Long = System.currentTimeMillis(),
    ): List<LoyaltyDaySlot> {
        val isoFormat = SimpleDateFormat(ISO_PATTERN, Locale.US)
        val recentSet = status.recentCheckInDates.toSet()
        val todayCal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val todayIso = isoFormat.format(todayCal.time)

        return (6 downTo 0).map { daysAgo ->
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMs
                add(Calendar.DAY_OF_YEAR, -daysAgo)
            }
            val iso = isoFormat.format(cal.time)
            val shortLabel = cal.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.SHORT, Locale.getDefault())
                ?.take(2)
                ?.uppercase(Locale.getDefault())
                ?: "D"
            LoyaltyDaySlot(
                isoDate = iso,
                dayShortLabel = shortLabel,
                checkedIn = iso in recentSet || iso == status.lastCheckInDate,
                isToday = iso == todayIso,
            )
        }
    }

    /**
     * Deterministically selects one featured "Sosia del Giorno" per user per calendar day
     * from the top-ranked matches so users discover a fresh lookalike every morning.
     */
    fun selectDailySosiaMatch(
        userId: String,
        todayIso: String,
        rankedMatches: List<GlobalSosiaMatch>,
    ): GlobalSosiaMatch? {
        if (rankedMatches.isEmpty()) return null
        val pool = rankedMatches.take(12)
        val seed = "$userId|$todayIso".hashCode()
        val index = (seed and 0x7fffffff) % pool.size
        return pool[index]
    }

    fun progressFractionToNextTier(status: UserLoyaltyStatus): Float {
        val currentTier = status.resolvedTier()
        val next = currentTier.nextTier() ?: return 1f
        val activeStreak = max(status.activeStreak(), status.currentStreak)
        val streakProgress = if (next.minStreakDays > 0) {
            activeStreak.toFloat() / next.minStreakDays.toFloat()
        } else {
            0f
        }
        val totalProgress = if (next.minTotalCheckIns > 0) {
            status.totalCheckIns.toFloat() / next.minTotalCheckIns.toFloat()
        } else {
            0f
        }
        return max(streakProgress, totalProgress).coerceIn(0f, 1f)
    }

    fun daysRemainingForNextTier(status: UserLoyaltyStatus): Int {
        val currentTier = status.resolvedTier()
        val next = currentTier.nextTier() ?: return 0
        val activeStreak = status.activeStreak()
        val byStreak = (next.minStreakDays - activeStreak).coerceAtLeast(0)
        val byTotal = (next.minTotalCheckIns - status.totalCheckIns).coerceAtLeast(0)
        return minOf(byStreak, byTotal)
    }

    private fun parseIsoToCalendar(iso: String): Calendar? {
        return runCatching {
            val parsed = SimpleDateFormat(ISO_PATTERN, Locale.US).parse(iso) ?: return null
            Calendar.getInstance().apply { time = parsed }
        }.getOrNull()
    }
}
