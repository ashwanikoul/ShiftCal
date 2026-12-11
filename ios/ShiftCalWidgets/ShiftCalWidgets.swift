import CoreGraphics
import EventKit
import ShiftCalCore
import SwiftUI
import WidgetKit

// MARK: - Shared Widget Timeline Entry & Provider

struct ShiftCalWidgetEntry: TimelineEntry {
    let date: Date
    let today: CalendarDay
    let month: YearMonthKey
    let weekStartDay: WeekStartDay
    let monthDays: [CalendarDay]
    let upcomingDays: [CalendarDay]
    let schedules: [CalendarDay: DaySchedule]
}

struct ShiftCalTimelineProvider: TimelineProvider {
    func placeholder(in context: Context) -> ShiftCalWidgetEntry {
        makeEntry(for: Date())
    }

    func getSnapshot(in context: Context, completion: @escaping (ShiftCalWidgetEntry) -> Void) {
        completion(makeEntry(for: Date()))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<ShiftCalWidgetEntry>) -> Void) {
        let now = Date()
        let entry = makeEntry(for: now)
        let cal = Calendar.current
        let nextMidnight = CalendarDay(date: now, calendar: cal).addingDays(1, calendar: cal).toDate(calendar: cal).addingTimeInterval(5)
        let thirtyMin = now.addingTimeInterval(30 * 60)
        let nextRefresh = min(nextMidnight, thirtyMin)
        completion(Timeline(entries: [entry], policy: .after(nextRefresh)))
    }

    private func makeEntry(for date: Date) -> ShiftCalWidgetEntry {
        let snapshot = LocalStore().load()
        let today = CalendarDay(date: date)
        let month = YearMonthKey(day: today)
        let monthDays = ShiftTimeUtils.monthGridDays(yearMonth: month, weekStartDay: snapshot.preferences.weekStartDay)
        let upcomingDays = (0..<6).map { today.addingDays($0) }
        let allDays = Array(Set(monthDays + upcomingDays)).sorted()

        let events = loadEventKitEvents(days: allDays, visibleIds: snapshot.preferences.visibleCalendarIds)
        let schedules = ShiftScheduleMerger.buildSchedules(
            days: allDays,
            presets: snapshot.presets,
            assignments: Array(snapshot.assignments.values),
            calendarEvents: events,
            autoMatchEnabled: snapshot.preferences.autoMatchCalendarEvents
        )

        return ShiftCalWidgetEntry(
            date: date,
            today: today,
            month: month,
            weekStartDay: snapshot.preferences.weekStartDay,
            monthDays: monthDays,
            upcomingDays: upcomingDays,
            schedules: schedules
        )
    }

    private func loadEventKitEvents(days: [CalendarDay], visibleIds: Set<String>?) -> [CalendarEventItem] {
        guard EKEventStore.authorizationStatus(for: .event) == .fullAccess,
              let minDay = days.min(),
              let maxDay = days.max() else {
            return []
        }
        let store = EKEventStore()
        let allCals = store.calendars(for: .event)
        let cals: [EKCalendar]
        if let visibleIds {
            cals = allCals.filter { visibleIds.contains($0.calendarIdentifier) }
            if cals.isEmpty { return [] }
        } else {
            cals = allCals
        }
        let pred = store.predicateForEvents(
            withStart: minDay.addingDays(-2).toDate(),
            end: maxDay.addingDays(2).toDate(),
            calendars: cals
        )
        return store.events(matching: pred).map { ev in
            CalendarEventItem(
                id: ev.eventIdentifier ?? UUID().uuidString,
                calendarId: ev.calendar.calendarIdentifier,
                calendarName: ev.calendar.title,
                title: ev.title ?? "(No title)",
                startDate: ev.startDate,
                endDate: ev.endDate,
                isAllDay: ev.isAllDay,
                colorHex: Self.hexFromCGColor(ev.calendar.cgColor)
            )
        }
    }

    private static func hexFromCGColor(_ cgColor: CGColor?) -> UInt32 {
        guard let cgColor,
              let srgb = CGColorSpace(name: CGColorSpace.sRGB),
              let converted = cgColor.converted(to: srgb, intent: .defaultIntent, options: nil),
              let comps = converted.components, comps.count >= 3 else {
            return 0xFF1A73E8
        }
        let r = UInt32(max(0, min(255, Int(round(comps[0] * 255)))))
        let g = UInt32(max(0, min(255, Int(round(comps[1] * 255)))))
        let b = UInt32(max(0, min(255, Int(round(comps[2] * 255)))))
        return 0xFF000000 | (r << 16) | (g << 8) | b
    }
}

// MARK: - Widget 1: Live Day & Date Small Tile (Auto-updates at Midnight)

struct TodayCalendarTileWidget: Widget {
    let kind = "TodayCalendarTileWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: ShiftCalTimelineProvider()) { entry in
            TodayTileWidgetView(entry: entry)
                .containerBackground(.fill.tertiary, for: .widget)
        }
        .configurationDisplayName("CalendarS Today")
        .description("Live weekday, date, and today's shift at a glance.")
        .supportedFamilies([.systemSmall])
    }
}

private struct TodayTileWidgetView: View {
    let entry: ShiftCalWidgetEntry

    private var weekdayText: String {
        let fmt = DateFormatter()
        fmt.dateFormat = "EEE"
        return fmt.string(from: entry.date).uppercased()
    }

    var body: some View {
        let todaySchedule = entry.schedules[entry.today]
        let shift = todaySchedule?.primaryShift
        let headerColor = shift.map { widgetColor($0.colorHex) } ?? Color(red: 0, green: 0.357, blue: 0.498)

        VStack(spacing: 0) {
            Text(weekdayText)
                .font(.caption.weight(.heavy))
                .tracking(1.2)
                .foregroundStyle(.white)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 6)
                .background(headerColor)

            Spacer(minLength: 4)

            Text("\(entry.today.day)")
                .font(.system(size: 46, weight: .bold, design: .rounded))
                .foregroundStyle(.primary)

            if let shift {
                Text("\(shift.shortCode) · \(shift.formattedTimeRange)")
                    .font(.system(size: 10, weight: .semibold))
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
                    .padding(.horizontal, 6)
            } else {
                let count = todaySchedule?.events.count ?? 0
                Text(count == 0 ? "No shift" : "\(count) event\(count == 1 ? "" : "s")")
                    .font(.caption2)
                    .foregroundStyle(.secondary)
            }

            Spacer(minLength: 6)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}

// MARK: - Widget 2: Monthly Glance Grid Widget

struct MonthlyGlanceWidget: Widget {
    let kind = "MonthlyGlanceWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: ShiftCalTimelineProvider()) { entry in
            MonthlyGlanceWidgetView(entry: entry)
                .containerBackground(.fill.tertiary, for: .widget)
        }
        .configurationDisplayName("CalendarS Month Grid")
        .description("Glanceable monthly calendar colored by your shifts.")
        .supportedFamilies([.systemMedium, .systemLarge])
    }
}

private struct MonthlyGlanceWidgetView: View {
    let entry: ShiftCalWidgetEntry

    private var monthTitle: String {
        let fmt = DateFormatter()
        fmt.dateFormat = "MMMM yyyy"
        return fmt.string(from: CalendarDay(year: entry.month.year, month: entry.month.month, day: 1).toDate())
    }

    var body: some View {
        let headers = ShiftTimeUtils.orderedWeekdayShortLabels(weekStartDay: entry.weekStartDay).map { String($0.prefix(1)) }
        let weeks = stride(from: 0, to: entry.monthDays.count, by: 7).map {
            Array(entry.monthDays[$0..<min($0 + 7, entry.monthDays.count)])
        }

        VStack(alignment: .leading, spacing: 3) {
            Text(monthTitle)
                .font(.caption.weight(.bold))

            HStack(spacing: 2) {
                ForEach(Array(headers.enumerated()), id: \.offset) { _, letter in
                    Text(letter)
                        .font(.system(size: 8, weight: .semibold))
                        .foregroundStyle(.secondary)
                        .frame(maxWidth: .infinity)
                }
            }

            ForEach(Array(weeks.enumerated()), id: \.offset) { _, week in
                HStack(spacing: 2) {
                    ForEach(week, id: \.self) { day in
                        let sched = entry.schedules[day]
                        let shift = sched?.primaryShift
                        let inMonth = (day.year == entry.month.year && day.month == entry.month.month)
                        let isToday = (day == entry.today)
                        let bg: Color = shift.map { widgetColor($0.colorHex).opacity(inMonth ? 0.28 : 0.12) }
                            ?? (isToday ? Color.blue.opacity(0.16) : Color.secondary.opacity(0.06))

                        VStack(spacing: 1) {
                            Text("\(day.day)")
                                .font(.system(size: 8.5, weight: (isToday || shift != nil) ? .bold : .regular))
                                .foregroundStyle(isToday ? .blue : (inMonth ? .primary : .secondary))
                            if let shift {
                                Text(shift.shortCode)
                                    .font(.system(size: 6.5, weight: .bold))
                                    .lineLimit(1)
                            }
                            if let firstEv = sched?.events.first {
                                Circle()
                                    .fill(widgetColor(firstEv.colorHex))
                                    .frame(width: 4, height: 4)
                            }
                        }
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                        .background(RoundedRectangle(cornerRadius: 4).fill(bg))
                    }
                }
            }
        }
        .padding(4)
    }
}

// MARK: - Widget 3: Upcoming Shifts Widget

struct UpcomingShiftsWidget: Widget {
    let kind = "UpcomingShiftsWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: ShiftCalTimelineProvider()) { entry in
            UpcomingShiftsWidgetView(entry: entry)
                .containerBackground(.fill.tertiary, for: .widget)
        }
        .configurationDisplayName("CalendarS Upcoming")
        .description("Next days of your shifts and Google Calendar events.")
        .supportedFamilies([.systemMedium, .systemLarge])
    }
}

private struct UpcomingShiftsWidgetView: View {
    let entry: ShiftCalWidgetEntry
    @Environment(\.widgetFamily) private var family

    private func dayLabel(_ day: CalendarDay) -> String {
        let fmt = DateFormatter()
        fmt.dateFormat = "EEE d"
        return fmt.string(from: day.toDate())
    }

    var body: some View {
        let count = family == .systemLarge ? 6 : 3
        VStack(alignment: .leading, spacing: 5) {
            Text("Upcoming Shifts")
                .font(.caption.weight(.bold))

            ForEach(entry.upcomingDays.prefix(count), id: \.self) { day in
                let sched = entry.schedules[day] ?? DaySchedule(day: day)
                let shift = sched.primaryShift
                let rowBg = shift.map { widgetColor($0.colorHex).opacity(0.22) } ?? Color.secondary.opacity(0.08)

                HStack(spacing: 8) {
                    Text(dayLabel(day))
                        .font(.caption2.weight(.bold))
                        .frame(width: 46, alignment: .leading)

                    VStack(alignment: .leading, spacing: 1) {
                        Text(shift.map { "\($0.title) · \($0.formattedTimeRange)" } ?? "No shift")
                            .font(.caption2.weight(shift != nil ? .semibold : .regular))
                            .foregroundStyle(shift != nil ? .primary : .secondary)
                            .lineLimit(1)
                        if !sched.events.isEmpty {
                            Text(sched.events.prefix(2).map(\.title).joined(separator: " · "))
                                .font(.system(size: 9))
                                .foregroundStyle(.secondary)
                                .lineLimit(1)
                        }
                    }
                    Spacer(minLength: 0)
                }
                .padding(.horizontal, 8)
                .padding(.vertical, 4)
                .background(RoundedRectangle(cornerRadius: 7).fill(rowBg))
            }
            Spacer(minLength: 0)
        }
        .padding(4)
    }
}

private func widgetColor(_ hex: UInt32) -> Color {
    let r = Double((hex >> 16) & 0xFF) / 255.0
    let g = Double((hex >> 8) & 0xFF) / 255.0
    let b = Double(hex & 0xFF) / 255.0
    return Color(.sRGB, red: r, green: g, blue: b, opacity: 1.0)
}

@main
struct ShiftCalWidgetBundle: WidgetBundle {
    var body: some Widget {
        TodayCalendarTileWidget()
        MonthlyGlanceWidget()
        UpcomingShiftsWidget()
    }
}
