package com.shiftcal.app.domain

import com.shiftcal.app.domain.model.CalendarEvent
import com.shiftcal.app.domain.model.ShiftAssignment
import com.shiftcal.app.domain.model.ShiftPreset
import com.shiftcal.app.domain.model.ShiftScheduleMerger
import com.shiftcal.app.domain.model.ShiftTimeUtils
import com.shiftcal.app.icon.DynamicIconManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

class ShiftCalDomainTest {

    private val utcZone = ZoneId.of("UTC")

    @Test
    fun monthGridDates_respectsMondayAndSundayWeekStart() {
        val dec2026 = YearMonth.of(2026, 12) // Dec 1, 2026 is Tuesday
        val mondayGrid = ShiftTimeUtils.monthGridDates(dec2026, DayOfWeek.MONDAY)
        assertEquals(DayOfWeek.MONDAY, mondayGrid.first().dayOfWeek)
        assertEquals(LocalDate.of(2026, 11, 30), mondayGrid.first())
        assertEquals(35, mondayGrid.size)

        val sundayGrid = ShiftTimeUtils.monthGridDates(dec2026, DayOfWeek.SUNDAY)
        assertEquals(DayOfWeek.SUNDAY, sundayGrid.first().dayOfWeek)
        assertEquals(LocalDate.of(2026, 11, 29), sundayGrid.first())
        assertEquals(35, sundayGrid.size)
    }

    @Test
    fun monthGridDates_expandsTo42CellsWhenMonthSpansSixWeeks() {
        val aug2026 = YearMonth.of(2026, 8) // Aug 1, 2026 is Saturday, 31 days
        val mondayGrid = ShiftTimeUtils.monthGridDates(aug2026, DayOfWeek.MONDAY)
        assertEquals(42, mondayGrid.size)
        assertTrue(mondayGrid.contains(LocalDate.of(2026, 8, 31)))
    }

    @Test
    fun shiftInstantRange_handlesOvernightRolloverAndDuration() {
        val date = LocalDate.of(2026, 12, 8)
        val (startMs, endMs) = ShiftTimeUtils.shiftInstantRange(
            date = date,
            startMinute = 22 * 60,
            endMinute = 6 * 60,
            isAllDay = false,
            isOvernight = true,
            zoneId = utcZone,
        )
        val startZdt = Instant.ofEpochMilli(startMs).atZone(utcZone)
        val endZdt = Instant.ofEpochMilli(endMs).atZone(utcZone)

        assertEquals(LocalDate.of(2026, 12, 8), startZdt.toLocalDate())
        assertEquals(22, startZdt.hour)
        assertEquals(LocalDate.of(2026, 12, 9), endZdt.toLocalDate())
        assertEquals(6, endZdt.hour)
        assertEquals("8h", ShiftTimeUtils.formatDuration(22 * 60, 6 * 60, isAllDay = false, isOvernight = true))
        assertEquals("22:00 – 06:00 (+1d)", ShiftTimeUtils.formatTimeRange(22 * 60, 6 * 60, false, true))
    }

    @Test
    fun shiftInstantRange_usesUtcMidnightForAllDayEvents() {
        val date = LocalDate.of(2026, 12, 10)
        val (startMs, endMs) = ShiftTimeUtils.shiftInstantRange(
            date = date,
            startMinute = 0,
            endMinute = 0,
            isAllDay = true,
            isOvernight = false,
            zoneId = ZoneId.of("America/New_York"),
        )
        assertEquals(date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), startMs)
        assertEquals(date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), endMs)
    }

    @Test
    fun autoMatcher_promotesMatchingGoogleCalendarEventAndDeduplicates() {
        val nightPreset = ShiftPreset(
            id = 1L,
            name = "Night",
            shortCode = "NGT",
            colorArgb = 0xFF8B5CF6L,
            startMinute = 22 * 60,
            endMinute = 6 * 60,
            isOvernight = true,
            matchKeywords = listOf("Night Duty"),
        )
        val dec8 = LocalDate.of(2026, 12, 8)
        val dec9 = LocalDate.of(2026, 12, 9)

        val (nightStart, nightEnd) = ShiftTimeUtils.shiftInstantRange(dec8, 22 * 60, 6 * 60, false, true, utcZone)
        val (dentistStart, dentistEnd) = ShiftTimeUtils.shiftInstantRange(dec8, 14 * 60, 15 * 60, false, false, utcZone)

        val events = listOf(
            CalendarEvent(
                eventId = 101L,
                calendarId = 1L,
                calendarName = "Work",
                accountName = "user@gmail.com",
                title = "Night Duty Ward B",
                startMillis = nightStart,
                endMillis = nightEnd,
                isAllDay = false,
                colorArgb = 0xFF1A73E8L,
            ),
            CalendarEvent(
                eventId = 102L,
                calendarId = 1L,
                calendarName = "Personal",
                accountName = "user@gmail.com",
                title = "Dentist",
                startMillis = dentistStart,
                endMillis = dentistEnd,
                isAllDay = false,
                colorArgb = 0xFF10B981L,
            ),
        )

        val schedules = ShiftScheduleMerger.buildSchedules(
            dates = listOf(dec8, dec9),
            presets = listOf(nightPreset),
            assignments = emptyList(),
            calendarEvents = events,
            autoMatchEnabled = true,
            zoneId = utcZone,
        )

        val dec8Schedule = schedules[dec8]!!
        val dec8Shift = dec8Schedule.primaryShift!!
        assertTrue(dec8Shift.isAutoMatchedFromCalendar)
        assertEquals("NGT", dec8Shift.shortCode)
        assertTrue(dec8Shift.isOvernight)
        // Matched shift event should NOT appear again as an ordinary event tab on Dec 8
        assertEquals(1, dec8Schedule.events.size)
        assertEquals("Dentist", dec8Schedule.events.first().title)

        // Overnight spillover should appear on Dec 9 morning, and NOT duplicate in Dec 9 event tabs
        val dec9Schedule = schedules[dec9]!!
        val spillover = dec9Schedule.overnightSpilloverFromPreviousDay!!
        assertEquals("NGT", spillover.shortCode)
        assertEquals(6 * 60, spillover.endMinute)
        assertTrue(dec9Schedule.events.isEmpty())
    }

    @Test
    fun merger_preservesLinkedShiftHidingAndSecondaryTags() {
        val earlyPreset = ShiftPreset(
            id = 2L,
            name = "Early",
            shortCode = "DAY",
            colorArgb = 0xFF3B82F6L,
            startMinute = 7 * 60,
            endMinute = 15 * 60,
        )
        val dec8 = LocalDate.of(2026, 12, 8)
        val dec9 = LocalDate.of(2026, 12, 9)

        val (earlyStart, earlyEnd) = ShiftTimeUtils.shiftInstantRange(dec8, 7 * 60, 15 * 60, false, false, utcZone)
        val (gymStart, gymEnd) = ShiftTimeUtils.shiftInstantRange(dec8, 18 * 60, 19 * 60, false, false, utcZone)

        val assignments = listOf(
            ShiftAssignment(
                date = dec8,
                presetId = 2L,
                secondaryTagName = "Overtime",
                secondaryTagCode = "OT",
                secondaryTagColorArgb = 0xFFD81B60L,
                providerEventId = 500L,
            ),
            ShiftAssignment(
                date = dec9,
                presetId = null,
                secondaryTagName = "On-Call",
                secondaryTagCode = "OC",
                secondaryTagColorArgb = 0xFFE65100L,
            ),
        )
        val events = listOf(
            CalendarEvent(
                eventId = 500L,
                calendarId = 1L,
                calendarName = "Shifts",
                accountName = "user@gmail.com",
                title = "Early",
                startMillis = earlyStart,
                endMillis = earlyEnd,
                colorArgb = 0xFF3B82F6L,
            ),
            CalendarEvent(
                eventId = 501L,
                calendarId = 2L,
                calendarName = "Personal",
                accountName = "user@gmail.com",
                title = "Gym",
                startMillis = gymStart,
                endMillis = gymEnd,
                colorArgb = 0xFFF59E0BL,
            ),
        )

        val schedules = ShiftScheduleMerger.buildSchedules(
            dates = listOf(dec8, dec9),
            presets = listOf(earlyPreset),
            assignments = assignments,
            calendarEvents = events,
            autoMatchEnabled = true,
            zoneId = utcZone,
        )

        val s8 = schedules[dec8]!!
        val s8Shift = s8.primaryShift!!
        assertFalse(s8Shift.isAutoMatchedFromCalendar)
        assertEquals("OT", s8Shift.secondaryTagCode)
        // Event 500 is linked to the shift, so only Gym (501) appears in event tabs
        assertEquals(listOf("Gym"), s8.events.map { it.title })

        val s9 = schedules[dec9]!!
        assertNull(s9.primaryShift)
        assertNotNull(s9.secondaryTagOnly)
        assertEquals("OC", s9.secondaryTagOnly!!.shortCode)
    }

    @Test
    fun dynamicIconManager_mapsWeekdayAndDayOfMonthToManifestAliases() {
        assertEquals("com.shiftcal.app.LauncherTue08", DynamicIconManager.aliasClassNameFor(LocalDate.of(2026, 12, 8)))
        assertEquals("com.shiftcal.app.LauncherWed09", DynamicIconManager.aliasClassNameFor(LocalDate.of(2026, 12, 9)))
        assertEquals("com.shiftcal.app.LauncherThu31", DynamicIconManager.aliasClassNameFor(LocalDate.of(2026, 12, 31)))
        assertEquals("com.shiftcal.app.LauncherMon01", DynamicIconManager.aliasClassNameFor(LocalDate.of(2026, 6, 1)))
        // 7 weekdays x 31 days + 1 LauncherDefault = 218 total aliases
        assertEquals(218, DynamicIconManager.allAliasClassNames().size)
        assertEquals(218, DynamicIconManager.allAliasClassNames().toSet().size)
    }
}
