package com.shiftcal.app.domain.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

data class ShiftPreset(
    val id: Long = 0L,
    val name: String,
    val shortCode: String,
    val colorArgb: Long,
    val startMinute: Int = 9 * 60,
    val endMinute: Int = 17 * 60,
    val isAllDay: Boolean = false,
    val isOvernight: Boolean = false,
    val reminderEnabled: Boolean = false,
    val reminderMinutesBefore: Int = 60,
    val syncToCalendar: Boolean = true,
    val matchKeywords: List<String> = emptyList(),
    val sortOrder: Int = 0,
) {
    val formattedTimeRange: String
        get() = ShiftTimeUtils.formatTimeRange(startMinute, endMinute, isAllDay, isOvernight)

    val formattedDuration: String
        get() = ShiftTimeUtils.formatDuration(startMinute, endMinute, isAllDay, isOvernight)
}

data class SecondaryTag(
    val id: Long = 0L,
    val name: String,
    val shortCode: String,
    val colorArgb: Long,
)

data class ShiftAssignment(
    val date: LocalDate,
    val presetId: Long? = null,
    val customName: String? = null,
    val customShortCode: String? = null,
    val customColorArgb: Long? = null,
    val customStartMinute: Int? = null,
    val customEndMinute: Int? = null,
    val customIsAllDay: Boolean = false,
    val customIsOvernight: Boolean = false,
    val secondaryTagName: String? = null,
    val secondaryTagCode: String? = null,
    val secondaryTagColorArgb: Long? = null,
    val notes: String = "",
    val providerEventId: Long? = null,
    val reminderEnabled: Boolean? = null,
    val reminderMinutesBefore: Int? = null,
) {
    val hasPrimaryShift: Boolean
        get() = presetId != null || !customName.isNullOrBlank()

    val hasSecondaryTag: Boolean
        get() = !secondaryTagCode.isNullOrBlank() || !secondaryTagName.isNullOrBlank()
}

data class ResolvedShift(
    val date: LocalDate,
    val title: String,
    val shortCode: String,
    val colorArgb: Long,
    val startMinute: Int,
    val endMinute: Int,
    val isAllDay: Boolean,
    val isOvernight: Boolean,
    val presetId: Long? = null,
    val isCustom: Boolean = false,
    val isAutoMatchedFromCalendar: Boolean = false,
    val providerEventId: Long? = null,
    val secondaryTagName: String? = null,
    val secondaryTagCode: String? = null,
    val secondaryTagColorArgb: Long? = null,
    val notes: String = "",
    val reminderEnabled: Boolean = false,
    val reminderMinutesBefore: Int = 60,
) {
    val formattedTimeRange: String
        get() = ShiftTimeUtils.formatTimeRange(startMinute, endMinute, isAllDay, isOvernight)

    val formattedDuration: String
        get() = ShiftTimeUtils.formatDuration(startMinute, endMinute, isAllDay, isOvernight)
}

data class CalendarEvent(
    val eventId: Long,
    val calendarId: Long,
    val calendarName: String,
    val accountName: String,
    val title: String,
    val description: String = "",
    val location: String = "",
    val startMillis: Long,
    val endMillis: Long,
    val isAllDay: Boolean = false,
    val colorArgb: Long,
    val reminderMinutes: Int? = null,
)

data class DeviceCalendar(
    val id: Long,
    val displayName: String,
    val accountName: String,
    val accountType: String,
    val colorArgb: Long,
    val isPrimary: Boolean,
    val canWrite: Boolean,
)

data class DaySchedule(
    val date: LocalDate,
    val primaryShift: ResolvedShift? = null,
    val overnightSpilloverFromPreviousDay: ResolvedShift? = null,
    val secondaryTagOnly: SecondaryTagBadge? = null,
    val events: List<CalendarEvent> = emptyList(),
)

data class SecondaryTagBadge(
    val name: String,
    val shortCode: String,
    val colorArgb: Long,
)

sealed interface PaintBrush {
    data class PresetBrush(val preset: ShiftPreset) : PaintBrush
    data class SecondaryTagBrush(val name: String, val shortCode: String, val colorArgb: Long) : PaintBrush
    data object ClearShiftBrush : PaintBrush
    data object ClearTagBrush : PaintBrush
}

data class PaintUndoEntry(
    val date: LocalDate,
    val previousAssignment: ShiftAssignment?,
)

enum class CalendarViewMode {
    MONTH,
    WEEK,
    DAY,
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

data class AppPreferences(
    val weekStartDay: DayOfWeek = DayOfWeek.MONDAY,
    val visibleCalendarIds: Set<Long>? = null, // null means show all calendars
    val targetSyncCalendarId: Long? = null,
    val onboardingDismissed: Boolean = false,
    val autoMatchCalendarEvents: Boolean = true,
    val useDynamicColor: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
)

object ShiftTimeUtils {
    fun formatMinute(minute: Int): String {
        val clamped = ((minute % 1440) + 1440) % 1440
        val h = clamped / 60
        val m = clamped % 60
        return "%02d:%02d".format(h, m)
    }

    fun formatTimeRange(
        startMinute: Int,
        endMinute: Int,
        isAllDay: Boolean,
        isOvernight: Boolean,
    ): String {
        if (isAllDay) return "All day"
        val start = formatMinute(startMinute)
        val end = formatMinute(endMinute)
        return if (isOvernight) "$start – $end (+1d)" else "$start – $end"
    }

    fun durationMinutes(
        startMinute: Int,
        endMinute: Int,
        isAllDay: Boolean,
        isOvernight: Boolean,
    ): Int {
        if (isAllDay) return 24 * 60
        val effectiveOvernight = isOvernight || endMinute <= startMinute
        return if (effectiveOvernight) {
            (24 * 60 - startMinute) + endMinute
        } else {
            endMinute - startMinute
        }
    }

    fun formatDuration(
        startMinute: Int,
        endMinute: Int,
        isAllDay: Boolean,
        isOvernight: Boolean,
    ): String {
        if (isAllDay) return "All day"
        val mins = durationMinutes(startMinute, endMinute, isAllDay, isOvernight)
        val hours = mins / 60
        val rem = mins % 60
        return when {
            rem == 0 -> "${hours}h"
            hours == 0 -> "${rem}m"
            else -> "${hours}h ${rem}m"
        }
    }

    /**
     * Computes exact start/end epoch millis for writing to Android CalendarContract.
     * Note: CalendarContract all-day events require UTC midnight boundaries.
     */
    fun shiftInstantRange(
        date: LocalDate,
        startMinute: Int,
        endMinute: Int,
        isAllDay: Boolean,
        isOvernight: Boolean,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Pair<Long, Long> {
        if (isAllDay) {
            val start = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            val end = date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            return start to end
        }
        val startTime = LocalTime.of((startMinute / 60).coerceIn(0, 23), (startMinute % 60).coerceIn(0, 59))
        val endTime = LocalTime.of((endMinute / 60).coerceIn(0, 23), (endMinute % 60).coerceIn(0, 59))
        val effectiveOvernight = isOvernight || endMinute <= startMinute
        val endDate = if (effectiveOvernight) date.plusDays(1) else date

        val startMillis = date.atTime(startTime).atZone(zoneId).toInstant().toEpochMilli()
        val endMillis = endDate.atTime(endTime).atZone(zoneId).toInstant().toEpochMilli()
        return startMillis to endMillis
    }

    /**
     * Generates the full grid of dates (35 or 42 cells) for a given YearMonth and week start day.
     */
    fun monthGridDates(yearMonth: YearMonth, weekStartDay: DayOfWeek): List<LocalDate> {
        val firstOfMonth = yearMonth.atDay(1)
        val offset = ((firstOfMonth.dayOfWeek.value - weekStartDay.value) + 7) % 7
        val gridStart = firstOfMonth.minusDays(offset.toLong())
        val daysInMonth = yearMonth.lengthOfMonth()
        val totalCells = if (offset + daysInMonth > 35) 42 else 35
        return List(totalCells) { index -> gridStart.plusDays(index.toLong()) }
    }

    fun weekDates(anchorDate: LocalDate, weekStartDay: DayOfWeek): List<LocalDate> {
        val offset = ((anchorDate.dayOfWeek.value - weekStartDay.value) + 7) % 7
        val weekStart = anchorDate.minusDays(offset.toLong())
        return List(7) { idx -> weekStart.plusDays(idx.toLong()) }
    }

    fun orderedDaysOfWeek(weekStartDay: DayOfWeek): List<DayOfWeek> {
        val startVal = weekStartDay.value // 1..7
        return List(7) { idx ->
            DayOfWeek.of(((startVal - 1 + idx) % 7) + 1)
        }
    }
}
