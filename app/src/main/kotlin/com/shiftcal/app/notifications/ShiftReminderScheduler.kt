package com.shiftcal.app.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.shiftcal.app.MainActivity
import com.shiftcal.app.ShiftCalApplication
import com.shiftcal.app.data.repository.ScheduleRepository
import com.shiftcal.app.domain.model.ShiftTimeUtils
import com.shiftcal.app.widget.WidgetUpdater
import java.time.LocalDate
import java.time.ZoneId

object ShiftReminderScheduler {
    const val CHANNEL_ID = "shiftcal_shift_reminders"
    const val EXTRA_TITLE = "extra_shift_title"
    const val EXTRA_TIME_RANGE = "extra_shift_time_range"
    const val EXTRA_MINUTES_BEFORE = "extra_minutes_before"
    const val EXTRA_DATE_EPOCH_DAY = "extra_date_epoch_day"
    private const val MAX_DAYS_AHEAD = 14
    private const val REQUEST_CODE_BASE = 41000

    fun ensureNotificationChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Shift Reminders",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Alerts before your scheduled shifts begin"
        }
        manager.createNotificationChannel(channel)
    }

    fun enqueueReschedule(context: Context) {
        val request = OneTimeWorkRequestBuilder<ShiftReminderSyncWorker>().build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "shiftcal_reschedule_reminders",
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    suspend fun rescheduleUpcomingReminders(
        context: Context,
        repository: ScheduleRepository,
    ) {
        ensureNotificationChannel(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val today = LocalDate.now()
        val dates = List(MAX_DAYS_AHEAD) { idx -> today.plusDays(idx.toLong()) }
        val schedules = repository.getSchedulesSnapshot(dates)
        val nowMillis = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()

        dates.forEachIndexed { index, date ->
            val requestCode = REQUEST_CODE_BASE + index
            val shift = schedules[date]?.primaryShift
            if (shift == null || !shift.reminderEnabled) {
                cancelAlarm(context, alarmManager, requestCode)
                return@forEachIndexed
            }

            val shiftStartMillis = if (shift.isAllDay) {
                // Default 08:00 local time for all-day reminders
                date.atTime(8, 0).atZone(zone).toInstant().toEpochMilli()
            } else {
                ShiftTimeUtils.shiftInstantRange(
                    date = date,
                    startMinute = shift.startMinute,
                    endMinute = shift.endMinute,
                    isAllDay = false,
                    isOvernight = shift.isOvernight,
                    zoneId = zone,
                ).first
            }

            val triggerMillis = shiftStartMillis - shift.reminderMinutesBefore * 60_000L
            if (triggerMillis <= nowMillis) {
                cancelAlarm(context, alarmManager, requestCode)
                return@forEachIndexed
            }

            val intent = Intent(context, ShiftReminderReceiver::class.java).apply {
                putExtra(EXTRA_TITLE, shift.title)
                putExtra(EXTRA_TIME_RANGE, shift.formattedTimeRange)
                putExtra(EXTRA_MINUTES_BEFORE, shift.reminderMinutesBefore)
                putExtra(EXTRA_DATE_EPOCH_DAY, date.toEpochDay())
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            runCatching {
                val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
                if (canExact) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
                }
            }
        }
    }

    private fun cancelAlarm(context: Context, alarmManager: AlarmManager, requestCode: Int) {
        val intent = Intent(context, ShiftReminderReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }
}

class ShiftReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ShiftReminderScheduler.ensureNotificationChannel(context)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val title = intent.getStringExtra(ShiftReminderScheduler.EXTRA_TITLE) ?: "Upcoming Shift"
        val timeRange = intent.getStringExtra(ShiftReminderScheduler.EXTRA_TIME_RANGE) ?: ""
        val minutesBefore = intent.getIntExtra(ShiftReminderScheduler.EXTRA_MINUTES_BEFORE, 60)
        val epochDay = intent.getLongExtra(ShiftReminderScheduler.EXTRA_DATE_EPOCH_DAY, LocalDate.now().toEpochDay())

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(ShiftReminderScheduler.EXTRA_DATE_EPOCH_DAY, epochDay)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            epochDay.toInt(),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val leadText = if (minutesBefore >= 60 && minutesBefore % 60 == 0) {
            "Starts in ${minutesBefore / 60}h"
        } else {
            "Starts in ${minutesBefore}m"
        }

        val notification = NotificationCompat.Builder(context, ShiftReminderScheduler.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Shift Reminder: $title")
            .setContentText(if (timeRange.isNotBlank()) "$timeRange · $leadText" else leadText)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(epochDay.toInt(), notification)
        }
    }
}

class BootRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ShiftReminderScheduler.enqueueReschedule(context)
    }
}

class ShiftReminderSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? ShiftCalApplication ?: return Result.success()
        ShiftReminderScheduler.rescheduleUpcomingReminders(applicationContext, app.repository)
        WidgetUpdater.refreshAll(applicationContext)
        return Result.success()
    }
}
