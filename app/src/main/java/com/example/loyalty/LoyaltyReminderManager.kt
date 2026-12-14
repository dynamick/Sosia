package com.example.loyalty

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.data.LoyaltyCalculator
import java.util.Calendar
import java.util.concurrent.TimeUnit

private const val PREFS_NAME = "sosia_loyalty_reminder_prefs"
private const val KEY_REMINDER_ENABLED = "reminder_enabled"
private const val KEY_LAST_CHECK_IN_DATE = "last_check_in_date"
private const val KEY_CURRENT_STREAK = "current_streak"
private const val KEY_LOYALTY_ENABLED_CACHED = "loyalty_enabled_cached"

private const val WORK_NAME = "sosia_daily_loyalty_reminder"
private const val CHANNEL_ID = "sosia_daily_loyalty"
private const val NOTIFICATION_ID = 4207

class LoyaltyReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val reminderEnabled = prefs.getBoolean(KEY_REMINDER_ENABLED, false)
        val loyaltyEnabled = prefs.getBoolean(KEY_LOYALTY_ENABLED_CACHED, true)
        if (!reminderEnabled || !loyaltyEnabled) {
            return Result.success()
        }

        val todayIso = LoyaltyCalculator.todayIsoDate()
        val lastCheckIn = prefs.getString(KEY_LAST_CHECK_IN_DATE, "").orEmpty()
        if (lastCheckIn == todayIso) {
            // User already checked in today — do not bother them
            return Result.success()
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                return Result.success()
            }
        }

        LoyaltyReminderManager.ensureNotificationChannel(applicationContext)

        val streak = prefs.getInt(KEY_CURRENT_STREAK, 0)
        val title = applicationContext.getString(R.string.loyalty_notif_title)
        val body = if (streak > 0) {
            applicationContext.getString(R.string.loyalty_notif_body_streak, streak)
        } else {
            applicationContext.getString(R.string.loyalty_notif_body_default)
        }

        val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_sosia)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, notification)
        }
        return Result.success()
    }
}

object LoyaltyReminderManager {
    fun isReminderEnabled(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_REMINDER_ENABLED, false)
    }

    fun setReminderEnabled(context: Context, enabled: Boolean) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_REMINDER_ENABLED, enabled).apply()
        if (enabled) {
            ensureNotificationChannel(appContext)
            scheduleDailyWorker(appContext)
        } else {
            cancelDailyWorker(appContext)
        }
    }

    fun syncRemoteLoyaltyFlag(context: Context, loyaltyEnabled: Boolean) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_LOYALTY_ENABLED_CACHED, loyaltyEnabled).apply()
        if (!loyaltyEnabled) {
            cancelDailyWorker(appContext)
        } else if (prefs.getBoolean(KEY_REMINDER_ENABLED, false)) {
            scheduleDailyWorker(appContext)
        }
    }

    fun recordLocalCheckIn(context: Context, lastCheckInDate: String, currentStreak: Int) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_LAST_CHECK_IN_DATE, lastCheckInDate)
            .putInt(KEY_CURRENT_STREAK, currentStreak)
            .apply()
    }

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.loyalty_notif_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = context.getString(R.string.loyalty_notif_channel_desc)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun scheduleDailyWorker(context: Context) {
        runCatching {
            val initialDelayMs = computeDelayToNextEveningMillis(targetHour = 19, targetMinute = 0)
            val request = PeriodicWorkRequestBuilder<LoyaltyReminderWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }
    }

    private fun cancelDailyWorker(context: Context) {
        runCatching {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }

    private fun computeDelayToNextEveningMillis(targetHour: Int, targetMinute: Int): Long {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, targetHour)
            set(Calendar.MINUTE, targetMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (target.timeInMillis <= now.timeInMillis + TimeUnit.MINUTES.toMillis(5)) {
            target.add(Calendar.DAY_OF_YEAR, 1)
        }
        return (target.timeInMillis - now.timeInMillis).coerceAtLeast(TimeUnit.MINUTES.toMillis(15))
    }
}
