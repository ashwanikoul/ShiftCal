package com.shiftcal.app.icon

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.shiftcal.app.widget.WidgetUpdater
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Manages ShiftCal's dynamic launcher icon displaying today's weekday (MON..SUN)
 * and day-of-month (1..31) via Android <activity-alias> switching.
 */
object DynamicIconManager {
    private const val PREFS_NAME = "shiftcal_dynamic_icon"
    private const val KEY_ACTIVE_ALIAS = "active_alias"
    private const val DEFAULT_ALIAS = "com.shiftcal.app.LauncherDefault"
    private const val MIDNIGHT_REQUEST_CODE = 42001
    private const val PERIODIC_WORK_NAME = "shiftcal_daily_icon_sync"

    private val DAY_PREFIXES = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    fun aliasClassNameFor(date: LocalDate): String {
        val dayPrefix = when (date.dayOfWeek) {
            DayOfWeek.MONDAY -> "Mon"
            DayOfWeek.TUESDAY -> "Tue"
            DayOfWeek.WEDNESDAY -> "Wed"
            DayOfWeek.THURSDAY -> "Thu"
            DayOfWeek.FRIDAY -> "Fri"
            DayOfWeek.SATURDAY -> "Sat"
            DayOfWeek.SUNDAY -> "Sun"
        }
        val dayNum = "%02d".format(date.dayOfMonth)
        return "com.shiftcal.app.Launcher$dayPrefix$dayNum"
    }

    fun allAliasClassNames(): List<String> = buildList(218) {
        add(DEFAULT_ALIAS)
        for (prefix in DAY_PREFIXES) {
            for (day in 1..31) {
                add("com.shiftcal.app.Launcher$prefix%02d".format(day))
            }
        }
    }

    /**
     * Switches the enabled launcher <activity-alias> to match [date].
     * Always enables the new alias BEFORE disabling the old one (with DONT_KILL_APP)
     * so the launcher never sees zero icons.
     */
    fun syncToDate(context: Context, date: LocalDate = LocalDate.now()): Boolean {
        val appContext = context.applicationContext
        val pm = appContext.packageManager
        val pkg = appContext.packageName
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        val targetAlias = aliasClassNameFor(date)
        val targetComponent = ComponentName(pkg, targetAlias)
        val previousAlias = prefs.getString(KEY_ACTIVE_ALIAS, null)

        val currentState = runCatching { pm.getComponentEnabledSetting(targetComponent) }
            .getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)

        if (previousAlias == targetAlias && currentState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
            scheduleNextMidnightRollover(appContext)
            return false
        }

        // 1. Enable today's alias first
        runCatching {
            pm.setComponentEnabledSetting(
                targetComponent,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
        }

        // 2. Disable previous alias (and default alias)
        val aliasesToDisable = if (previousAlias != null) {
            setOf(previousAlias, DEFAULT_ALIAS) - targetAlias
        } else {
            // First sync: ensure every non-target alias is disabled
            allAliasClassNames().filterTo(mutableSetOf()) { it != targetAlias }
        }

        for (alias in aliasesToDisable) {
            val comp = ComponentName(pkg, alias)
            val state = runCatching { pm.getComponentEnabledSetting(comp) }
                .getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                (alias == DEFAULT_ALIAS && state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
            ) {
                runCatching {
                    pm.setComponentEnabledSetting(
                        comp,
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP,
                    )
                }
            }
        }

        prefs.edit().putString(KEY_ACTIVE_ALIAS, targetAlias).apply()
        scheduleNextMidnightRollover(appContext)
        return true
    }

    fun scheduleNextMidnightRollover(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val nextMidnightMillis = LocalDate.now()
            .plusDays(1)
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli() + 2_000L // +2s buffer past midnight

        val intent = Intent(appContext, DateIconUpdateReceiver::class.java).apply {
            action = DateIconUpdateReceiver.ACTION_MIDNIGHT_ROLLOVER
        }
        val pi = PendingIntent.getBroadcast(
            appContext,
            MIDNIGHT_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        runCatching {
            val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC, nextMidnightMillis, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC, nextMidnightMillis, pi)
            }
        }
    }

    fun ensurePeriodicSafetySync(context: Context) {
        val request = PeriodicWorkRequestBuilder<DailyIconSyncWorker>(6, TimeUnit.HOURS).build()
        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }
}

class DateIconUpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        DynamicIconManager.syncToDate(context)
    }

    companion object {
        const val ACTION_MIDNIGHT_ROLLOVER = "com.shiftcal.app.ACTION_MIDNIGHT_ICON_ROLLOVER"
    }
}

class DailyIconSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        DynamicIconManager.syncToDate(applicationContext)
        WidgetUpdater.refreshAll(applicationContext)
        return Result.success()
    }
}
