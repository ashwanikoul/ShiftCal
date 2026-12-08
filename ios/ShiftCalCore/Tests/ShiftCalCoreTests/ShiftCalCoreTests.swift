import Foundation
import Testing
@testable import ShiftCalCore

struct ShiftCalCoreTests {

    private var utcCalendar: Calendar {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = TimeZone(secondsFromGMT: 0)!
        return cal
    }

    @Test func monthGridRespectsMondayAndSundayStart() {
        let dec2026 = YearMonthKey(year: 2026, month: 12) // Dec 1, 2026 is Tuesday
        let monGrid = ShiftTimeUtils.monthGridDays(yearMonth: dec2026, weekStartDay: .monday, calendar: utcCalendar)
        #expect(monGrid.count == 35)
        #expect(monGrid.first == CalendarDay(year: 2026, month: 11, day: 30))

        let sunGrid = ShiftTimeUtils.monthGridDays(yearMonth: dec2026, weekStartDay: .sunday, calendar: utcCalendar)
        #expect(sunGrid.count == 35)
        #expect(sunGrid.first == CalendarDay(year: 2026, month: 11, day: 29))
    }

    @Test func monthGridExpandsToSixWeeksWhenNeeded() {
        let aug2026 = YearMonthKey(year: 2026, month: 8) // Aug 1, 2026 is Saturday, 31 days
        let grid = ShiftTimeUtils.monthGridDays(yearMonth: aug2026, weekStartDay: .monday, calendar: utcCalendar)
        #expect(grid.count == 42)
        #expect(grid.contains(CalendarDay(year: 2026, month: 8, day: 31)))
    }

    @Test func overnightShiftRolloverAndDuration() {
        let dec8 = CalendarDay(year: 2026, month: 12, day: 8)
        let range = ShiftTimeUtils.shiftDateRange(
            day: dec8,
            startMinute: 22 * 60,
            endMinute: 6 * 60,
            isAllDay: false,
            isOvernight: true,
            calendar: utcCalendar
        )
        #expect(CalendarDay(date: range.start, calendar: utcCalendar) == dec8)
        #expect(CalendarDay(date: range.end, calendar: utcCalendar) == CalendarDay(year: 2026, month: 12, day: 9))
        #expect(utcCalendar.component(.hour, from: range.end) == 6)
        #expect(
            ShiftTimeUtils.formatDuration(startMinute: 22 * 60, endMinute: 6 * 60, isAllDay: false, isOvernight: true) == "8h"
        )
        #expect(
            ShiftTimeUtils.formatTimeRange(startMinute: 22 * 60, endMinute: 6 * 60, isAllDay: false, isOvernight: true) == "22:00 – 06:00 (+1d)"
        )
    }

    @Test func autoMatcherPromotesOvernightShiftAndDeduplicatesAcrossBothDays() throws {
        let nightPreset = ShiftPreset(
            name: "Night",
            shortCode: "NGT",
            colorHex: 0xFF8B5CF6,
            startMinute: 22 * 60,
            endMinute: 6 * 60,
            isOvernight: true,
            matchKeywords: ["Night Duty"]
        )
        let dec12 = CalendarDay(year: 2026, month: 12, day: 12)
        let dec13 = CalendarDay(year: 2026, month: 12, day: 13)

        let nightRange = ShiftTimeUtils.shiftDateRange(
            day: dec12, startMinute: 22 * 60, endMinute: 6 * 60, isAllDay: false, isOvernight: true, calendar: utcCalendar
        )
        let dentistRange = ShiftTimeUtils.shiftDateRange(
            day: dec12, startMinute: 14 * 60, endMinute: 15 * 60, isAllDay: false, isOvernight: false, calendar: utcCalendar
        )

        let events = [
            CalendarEventItem(
                id: "ev-night",
                calendarId: "cal-work",
                calendarName: "Work",
                title: "Night Duty Ward B",
                startDate: nightRange.start,
                endDate: nightRange.end,
                colorHex: 0xFF10B981
            ),
            CalendarEventItem(
                id: "ev-dentist",
                calendarId: "cal-personal",
                calendarName: "Personal",
                title: "Dentist",
                startDate: dentistRange.start,
                endDate: dentistRange.end,
                colorHex: 0xFFF43F5E
            )
        ]

        let schedules = ShiftScheduleMerger.buildSchedules(
            days: [dec12, dec13],
            presets: [nightPreset],
            assignments: [],
            calendarEvents: events,
            autoMatchEnabled: true,
            calendar: utcCalendar
        )

        let s12 = try #require(schedules[dec12])
        #expect(s12.primaryShift?.shortCode == "NGT")
        #expect(s12.primaryShift?.isAutoMatchedFromCalendar == true)
        #expect(s12.primaryShift?.isOvernight == true)
        #expect(s12.events.map(\.title) == ["Dentist"])

        let s13 = try #require(schedules[dec13])
        #expect(s13.primaryShift == nil)
        #expect(s13.overnightSpilloverFromPreviousDay?.shortCode == "NGT")
        #expect(s13.overnightSpilloverFromPreviousDay?.endMinute == 6 * 60)
        #expect(s13.events.isEmpty)
    }

    @Test func linkedAssignmentHidesSyncedEventAndPreservesSecondaryTags() throws {
        let earlyPreset = ShiftPreset(
            name: "Early",
            shortCode: "DAY",
            colorHex: 0xFF3B82F6,
            startMinute: 7 * 60,
            endMinute: 15 * 60
        )
        let dec8 = CalendarDay(year: 2026, month: 12, day: 8)
        let dec9 = CalendarDay(year: 2026, month: 12, day: 9)

        let earlyRange = ShiftTimeUtils.shiftDateRange(
            day: dec8, startMinute: 7 * 60, endMinute: 15 * 60, isAllDay: false, isOvernight: false, calendar: utcCalendar
        )
        let gymRange = ShiftTimeUtils.shiftDateRange(
            day: dec8, startMinute: 18 * 60, endMinute: 19 * 60, isAllDay: false, isOvernight: false, calendar: utcCalendar
        )

        let assignments = [
            ShiftAssignment(
                day: dec8,
                presetId: earlyPreset.id,
                secondaryTagName: "Overtime",
                secondaryTagCode: "OT",
                secondaryTagColorHex: 0xFFD81B60,
                eventKitIdentifier: "ek-1"
            ),
            ShiftAssignment(
                day: dec9,
                secondaryTagName: "On-Call",
                secondaryTagCode: "OC",
                secondaryTagColorHex: 0xFFE65100
            )
        ]

        let events = [
            CalendarEventItem(
                id: "ek-1",
                calendarId: "cal-shifts",
                calendarName: "Shifts",
                title: "Early",
                startDate: earlyRange.start,
                endDate: earlyRange.end,
                colorHex: 0xFF3B82F6
            ),
            CalendarEventItem(
                id: "ek-2",
                calendarId: "cal-personal",
                calendarName: "Personal",
                title: "Gym",
                startDate: gymRange.start,
                endDate: gymRange.end,
                colorHex: 0xFFF59E0B
            )
        ]

        let schedules = ShiftScheduleMerger.buildSchedules(
            days: [dec8, dec9],
            presets: [earlyPreset],
            assignments: assignments,
            calendarEvents: events,
            autoMatchEnabled: true,
            calendar: utcCalendar
        )

        let s8 = try #require(schedules[dec8])
        #expect(s8.primaryShift?.shortCode == "DAY")
        #expect(s8.primaryShift?.secondaryTagCode == "OT")
        #expect(s8.events.map(\.title) == ["Gym"])

        let s9 = try #require(schedules[dec9])
        #expect(s9.primaryShift == nil)
        #expect(s9.secondaryTagOnly?.shortCode == "OC")
    }
}
