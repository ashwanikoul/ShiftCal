package com.shiftcal.app

import android.app.Application
import com.shiftcal.app.data.calendar.CalendarProviderDataSource
import com.shiftcal.app.data.local.PreferencesRepository
import com.shiftcal.app.data.local.ShiftCalDatabase
import com.shiftcal.app.data.repository.ScheduleRepository
import com.shiftcal.app.icon.DynamicIconManager
import com.shiftcal.app.notifications.ShiftReminderScheduler
import com.shiftcal.app.widget.WidgetUpdater

class ShiftCalApplication : Application() {

    lateinit var database: ShiftCalDatabase
        private set
    lateinit var preferencesRepository: PreferencesRepository
        private set
    lateinit var calendarProvider: CalendarProviderDataSource
        private set
    lateinit var repository: ScheduleRepository
        private set

    override fun onCreate() {
        super.onCreate()
        ShiftReminderScheduler.ensureNotificationChannel(this)
        DynamicIconManager.scheduleNextMidnightRollover(this)
        DynamicIconManager.ensurePeriodicSafetySync(this)

        database = ShiftCalDatabase.getInstance(this)
        preferencesRepository = PreferencesRepository(this)
        calendarProvider = CalendarProviderDataSource(this)
        repository = ScheduleRepository(
            dao = database.dao(),
            preferencesRepository = preferencesRepository,
            calendarProvider = calendarProvider,
            onScheduleMutated = {
                ShiftReminderScheduler.enqueueReschedule(this@ShiftCalApplication)
                WidgetUpdater.refreshAll(this@ShiftCalApplication)
            },
        )
    }
}
