import ShiftCalCore
import SwiftUI

struct WeekTimelineView: View {
    let weekDays: [CalendarDay]
    let selectedDay: CalendarDay
    let schedules: [CalendarDay: DaySchedule]
    let onDayHeaderTap: (CalendarDay) -> Void
    let onEventTap: (CalendarEventItem) -> Void

    @Environment(\.colorScheme) private var colorScheme
    private var isDark: Bool { colorScheme == .dark }
    private let hourHeight: CGFloat = 52

    var body: some View {
        let today = CalendarDay.today
        VStack(spacing: 0) {
            // 7-day header strip
            HStack(spacing: 3) {
                Color.clear.frame(width: 44)
                ForEach(weekDays, id: \.self) { day in
                    let schedule = schedules[day] ?? DaySchedule(day: day)
                    let shift = schedule.primaryShift
                    let isToday = (day == today)
                    let isSelected = (day == selectedDay)

                    VStack(spacing: 2) {
                        Text(shortWeekday(day))
                            .font(.system(size: 10))
                            .foregroundStyle(.secondary)
                        ZStack {
                            if isToday {
                                Circle()
                                    .fill(ShiftPalette.brandPrimary(isDark: isDark))
                                    .frame(width: 22, height: 22)
                            }
                            Text("\(day.day)")
                                .font(.system(size: 12, weight: .bold))
                                .foregroundStyle(isToday ? (isDark ? Color(argb: 0xFF00344A) : .white) : .primary)
                        }
                        if let shift {
                            let bg = ShiftPalette.shiftBadgeBackground(hex: shift.colorHex, isDark: isDark)
                            Text(shift.shortCode)
                                .font(.system(size: 8, weight: .bold))
                                .foregroundStyle(ShiftPalette.readableOnColor(hex: shift.colorHex))
                                .padding(.horizontal, 4)
                                .padding(.vertical, 1)
                                .background(RoundedRectangle(cornerRadius: 4).fill(bg))
                        }
                        ForEach(schedule.events.filter(\.isAllDay).prefix(2)) { ev in
                            let bg = ShiftPalette.eventPillBackground(hex: ev.colorHex, isDark: isDark)
                            Text(ev.title)
                                .font(.system(size: 7.5, weight: .semibold))
                                .foregroundStyle(ShiftPalette.readableOnColor(hex: ev.colorHex))
                                .lineLimit(1)
                                .frame(maxWidth: .infinity)
                                .padding(.horizontal, 2)
                                .background(RoundedRectangle(cornerRadius: 3).fill(bg))
                                .onTapGesture { onEventTap(ev) }
                        }
                    }
                    .padding(.vertical, 4)
                    .padding(.horizontal, 2)
                    .frame(maxWidth: .infinity)
                    .background(
                        RoundedRectangle(cornerRadius: 8)
                            .fill(shift.map { ShiftPalette.pastelCellBackground(hex: $0.colorHex, isDark: isDark) } ?? Color.secondary.opacity(0.06))
                    )
                    .overlay(
                        RoundedRectangle(cornerRadius: 8)
                            .strokeBorder(isSelected ? ShiftPalette.brandPrimary(isDark: isDark) : Color.secondary.opacity(0.22), lineWidth: isSelected ? 1.5 : 0.6)
                    )
                    .onTapGesture { onDayHeaderTap(day) }
                }
            }
            .padding(.horizontal, 4)
            .padding(.vertical, 5)

            Divider()

            ScrollViewReader { proxy in
                ScrollView(.vertical) {
                    HStack(alignment: .top, spacing: 0) {
                        TimeGutter(hourHeight: hourHeight, width: 44)
                        ForEach(weekDays, id: \.self) { day in
                            DayTimelineColumn(
                                day: day,
                                schedule: schedules[day] ?? DaySchedule(day: day),
                                hourHeight: hourHeight,
                                isCompact: true,
                                isDark: isDark,
                                onColumnTap: { onDayHeaderTap(day) },
                                onEventTap: onEventTap
                            )
                            .frame(maxWidth: .infinity)
                        }
                    }
                    .frame(height: hourHeight * 24)
                }
                .onAppear {
                    proxy.scrollTo(6, anchor: .top)
                }
            }
        }
    }

    private func shortWeekday(_ day: CalendarDay) -> String {
        let fmt = DateFormatter()
        fmt.dateFormat = "EEE"
        return fmt.string(from: day.toDate())
    }
}

struct DayTimelineView: View {
    let day: CalendarDay
    let schedule: DaySchedule
    let onEditShift: () -> Void
    let onAddEvent: () -> Void
    let onEventTap: (CalendarEventItem) -> Void

    @Environment(\.colorScheme) private var colorScheme
    private var isDark: Bool { colorScheme == .dark }
    private let hourHeight: CGFloat = 58

    private var headerTitle: String {
        let fmt = DateFormatter()
        fmt.dateFormat = "EEEE, MMM d"
        return fmt.string(from: day.toDate())
    }

    var body: some View {
        VStack(spacing: 0) {
            // Day summary card
            HStack {
                VStack(alignment: .leading, spacing: 3) {
                    Text(headerTitle)
                        .font(.headline)
                    if let shift = schedule.primaryShift {
                        HStack(spacing: 5) {
                            if shift.isOvernight {
                                Image(systemName: "moon.fill").font(.caption2)
                            }
                            Text("\(shift.title) · \(shift.formattedTimeRange)")
                                .font(.caption.weight(.semibold))
                            if let code = shift.secondaryTagCode {
                                Text("[\(code)]")
                                    .font(.caption2.weight(.bold))
                                    .foregroundStyle(ShiftPalette.brandPrimary(isDark: isDark))
                            }
                        }
                    } else {
                        Text("No shift assigned · Tap to assign")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
                Spacer()
                Button(action: onAddEvent) {
                    Label("Event", systemImage: "plus")
                        .font(.caption.weight(.semibold))
                }
                .buttonStyle(.borderedProminent)
                .controlSize(.small)
            }
            .padding(12)
            .background(
                RoundedRectangle(cornerRadius: 14)
                    .fill(schedule.primaryShift.map { ShiftPalette.pastelCellBackground(hex: $0.colorHex, isDark: isDark) } ?? Color.secondary.opacity(0.10))
            )
            .padding(.horizontal, 12)
            .padding(.vertical, 6)
            .onTapGesture(perform: onEditShift)

            // All-day events
            let allDayEvents = schedule.events.filter(\.isAllDay)
            if !allDayEvents.isEmpty {
                VStack(spacing: 4) {
                    ForEach(allDayEvents) { ev in
                        let bg = ShiftPalette.eventPillBackground(hex: ev.colorHex, isDark: isDark)
                        Text("All day · \(ev.title)")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(ShiftPalette.readableOnColor(hex: ev.colorHex))
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 5)
                            .background(RoundedRectangle(cornerRadius: 8).fill(bg))
                            .onTapGesture { onEventTap(ev) }
                    }
                }
                .padding(.horizontal, 12)
                .padding(.bottom, 6)
            }

            Divider()

            ScrollViewReader { proxy in
                ScrollView(.vertical) {
                    HStack(alignment: .top, spacing: 0) {
                        TimeGutter(hourHeight: hourHeight, width: 52)
                        DayTimelineColumn(
                            day: day,
                            schedule: schedule,
                            hourHeight: hourHeight,
                            isCompact: false,
                            isDark: isDark,
                            onColumnTap: onEditShift,
                            onEventTap: onEventTap
                        )
                        .frame(maxWidth: .infinity)
                    }
                    .frame(height: hourHeight * 24)
                }
                .onAppear {
                    let targetHour = max(0, min(18, (schedule.primaryShift?.isAllDay == false ? (schedule.primaryShift!.startMinute / 60) - 1 : 7)))
                    proxy.scrollTo(targetHour, anchor: .top)
                }
            }
        }
    }
}

private struct TimeGutter: View {
    let hourHeight: CGFloat
    let width: CGFloat

    var body: some View {
        VStack(spacing: 0) {
            ForEach(0..<24, id: \.self) { hour in
                Text(String(format: "%02d:00", hour))
                    .font(.system(size: 10))
                    .foregroundStyle(.secondary)
                    .frame(width: width - 6, height: hourHeight, alignment: .topTrailing)
                    .padding(.trailing, 6)
                    .id(hour)
            }
        }
    }
}

private struct DayTimelineColumn: View {
    let day: CalendarDay
    let schedule: DaySchedule
    let hourHeight: CGFloat
    let isCompact: Bool
    let isDark: Bool
    let onColumnTap: () -> Void
    let onEventTap: (CalendarEventItem) -> Void

    var body: some View {
        let cal = Calendar.current
        let dayStart = day.toDate(calendar: cal)
        let dayEnd = day.addingDays(1, calendar: cal).toDate(calendar: cal)

        ZStack(alignment: .topLeading) {
            // 24 hour lines
            VStack(spacing: 0) {
                ForEach(0..<24, id: \.self) { _ in
                    Rectangle()
                        .fill(Color.clear)
                        .frame(height: hourHeight)
                        .overlay(Divider().opacity(0.45), alignment: .top)
                }
            }
            .contentShape(Rectangle())
            .onTapGesture(perform: onColumnTap)

            // 1. Overnight spillover band from yesterday (00:00..endMinute)
            if let prev = schedule.overnightSpilloverFromPreviousDay, !prev.isAllDay, prev.endMinute > 0 {
                shiftBand(
                    shift: prev,
                    startMinute: 0,
                    endMinute: min(1440, max(15, prev.endMinute)),
                    label: isCompact ? "←\(prev.shortCode)" : "\(prev.title) (overnight until \(ShiftTimeUtils.formatMinute(prev.endMinute)))"
                )
            }

            // 2. Today's primary shift band
            if let shift = schedule.primaryShift, !shift.isAllDay {
                let endMin = (shift.isOvernight || shift.endMinute <= shift.startMinute)
                    ? 1440
                    : max(shift.startMinute + 30, shift.endMinute)
                shiftBand(
                    shift: shift,
                    startMinute: shift.startMinute,
                    endMinute: endMin,
                    label: isCompact ? shift.shortCode : "\(shift.title) · \(shift.formattedTimeRange)"
                )
            }

            // 3. Timed events in foreground
            ForEach(schedule.events.filter { !$0.isAllDay }) { event in
                let clampedStart = min(max(event.startDate, dayStart), dayEnd)
                let clampedEnd = min(max(event.endDate, clampedStart.addingTimeInterval(15 * 60)), dayEnd)
                let sComps = cal.dateComponents([.hour, .minute], from: clampedStart)
                let startMins = (sComps.hour ?? 0) * 60 + (sComps.minute ?? 0)
                let durMins = max(25, Int(clampedEnd.timeIntervalSince(clampedStart) / 60))

                let topY = hourHeight * CGFloat(startMins) / 60.0
                let blockH = max(22, hourHeight * CGFloat(durMins) / 60.0)
                let bg = ShiftPalette.eventPillBackground(hex: event.colorHex, isDark: isDark)
                let fg = ShiftPalette.readableOnColor(hex: event.colorHex)

                VStack(alignment: .leading, spacing: 1) {
                    Text(event.title)
                        .font(.system(size: isCompact ? 9 : 12, weight: .bold))
                        .foregroundStyle(fg)
                        .lineLimit(isCompact ? 2 : 1)
                    if !isCompact && durMins >= 45 {
                        Text(eventSubtitle(event))
                            .font(.system(size: 11))
                            .foregroundStyle(fg.opacity(0.88))
                            .lineLimit(1)
                    }
                }
                .padding(.horizontal, isCompact ? 3 : 8)
                .padding(.vertical, 3)
                .frame(maxWidth: .infinity, alignment: .leading)
                .frame(height: blockH, alignment: .topLeading)
                .background(RoundedRectangle(cornerRadius: isCompact ? 5 : 8).fill(bg))
                .padding(.horizontal, isCompact ? 2 : 6)
                .offset(y: topY)
                .onTapGesture { onEventTap(event) }
            }

            // 4. Current time red line on today
            if day == .today {
                let comps = cal.dateComponents([.hour, .minute], from: Date())
                let mins = (comps.hour ?? 0) * 60 + (comps.minute ?? 0)
                Rectangle()
                    .fill(Color.red)
                    .frame(height: 2)
                    .offset(y: hourHeight * CGFloat(mins) / 60.0)
            }
        }
        .overlay(Rectangle().frame(width: 0.5).foregroundStyle(Color.secondary.opacity(0.25)), alignment: .leading)
    }

    private func shiftBand(shift: ResolvedShift, startMinute: Int, endMinute: Int, label: String) -> some View {
        let topY = hourHeight * CGFloat(startMinute) / 60.0
        let height = hourHeight * CGFloat(max(15, endMinute - startMinute)) / 60.0
        return ZStack(alignment: .topLeading) {
            Rectangle()
                .fill(ShiftPalette.pastelCellBackground(hex: shift.colorHex, isDark: isDark))
                .overlay(
                    Rectangle().strokeBorder(ShiftPalette.pastelCellBorder(hex: shift.colorHex, isDark: isDark), lineWidth: 1)
                )
            Text(label)
                .font(.system(size: 10, weight: .semibold))
                .foregroundStyle(.primary.opacity(0.75))
                .lineLimit(1)
                .padding(4)
        }
        .frame(height: height)
        .offset(y: topY)
    }

    private func eventSubtitle(_ event: CalendarEventItem) -> String {
        let fmt = DateFormatter()
        fmt.dateFormat = "HH:mm"
        let range = "\(fmt.string(from: event.startDate)) – \(fmt.string(from: event.endDate))"
        return event.location.isEmpty ? range : "\(range) · \(event.location)"
    }
}
