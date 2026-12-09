import ShiftCalCore
import SwiftUI

struct MonthGridView: View {
    let displayedMonth: YearMonthKey
    let weekStartDay: WeekStartDay
    let selectedDay: CalendarDay
    let schedules: [CalendarDay: DaySchedule]
    let isPaintMode: Bool
    let onDayTap: (CalendarDay) -> Void

    @Environment(\.colorScheme) private var colorScheme

    private var isDark: Bool { colorScheme == .dark }

    var body: some View {
        let today = CalendarDay.today
        let days = ShiftTimeUtils.monthGridDays(yearMonth: displayedMonth, weekStartDay: weekStartDay)
        let weeks = stride(from: 0, to: days.count, by: 7).map {
            Array(days[$0..<min($0 + 7, days.count)])
        }
        let weekdayLabels = ShiftTimeUtils.orderedWeekdayShortLabels(weekStartDay: weekStartDay)

        VStack(spacing: 0) {
            // Weekday header strip (iOS-style uppercase)
            HStack(spacing: 0) {
                ForEach(weekdayLabels, id: \.self) { label in
                    let isWeekend = (label == "Sat" || label == "Sun")
                    Text(label.uppercased())
                        .font(.system(size: 10, weight: .semibold))
                        .tracking(0.5)
                        .foregroundStyle(isWeekend ? ShiftPalette.brandPrimary(isDark: isDark) : .secondary)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 6)
                }
            }
            .padding(.horizontal, 6)

            Divider().opacity(0.6)

            // Full-height responsive month grid with subtle iOS row hairlines
            GeometryReader { geo in
                let rowPadding: CGFloat = 4
                let cellHeight = max(62, (geo.size.height - rowPadding * CGFloat(weeks.count)) / CGFloat(max(weeks.count, 1)))

                VStack(spacing: 0) {
                    ForEach(Array(weeks.enumerated()), id: \.offset) { rowIdx, week in
                        if rowIdx > 0 {
                            Divider().opacity(0.4)
                        }
                        HStack(spacing: 3) {
                            ForEach(week, id: \.self) { day in
                                let isCurrentMonth = (day.year == displayedMonth.year && day.month == displayedMonth.month)
                                let schedule = schedules[day] ?? DaySchedule(day: day)
                                MonthDayCell(
                                    day: day,
                                    schedule: schedule,
                                    isCurrentMonth: isCurrentMonth,
                                    isToday: day == today,
                                    isSelected: day == selectedDay,
                                    isPaintMode: isPaintMode,
                                    isDark: isDark
                                )
                                .frame(maxWidth: .infinity)
                                .frame(height: cellHeight)
                                .onTapGesture {
                                    onDayTap(day)
                                }
                            }
                        }
                        .padding(.vertical, 2)
                    }
                }
                .padding(.horizontal, 4)
            }
        }
    }
}

private struct MonthDayCell: View {
    let day: CalendarDay
    let schedule: DaySchedule
    let isCurrentMonth: Bool
    let isToday: Bool
    let isSelected: Bool
    let isPaintMode: Bool
    let isDark: Bool

    var body: some View {
        let shift = schedule.primaryShift
        let cellBg: Color = shift.map {
            ShiftPalette.pastelCellBackground(hex: $0.colorHex, isDark: isDark)
        } ?? .clear

        let borderColor: Color = {
            if isSelected && !isPaintMode { return ShiftPalette.brandPrimary(isDark: isDark).opacity(0.85) }
            if let s = shift { return ShiftPalette.pastelCellBorder(hex: s.colorHex, isDark: isDark).opacity(0.6) }
            return .clear
        }()

        let borderWidth: CGFloat = (isSelected && !isPaintMode) ? 1.25 : (shift != nil ? 0.5 : 0)
        let tagCode = shift?.secondaryTagCode ?? schedule.secondaryTagOnly?.shortCode
        let tagColor = shift?.secondaryTagColorHex ?? schedule.secondaryTagOnly?.colorHex
        let hasShiftRow = shift != nil || (tagCode != nil && !tagCode!.isEmpty)
        let hasSpill = schedule.overnightSpilloverFromPreviousDay != nil
        let maxTabs = (hasShiftRow && hasSpill) ? 3 : ((hasShiftRow || hasSpill) ? 4 : 5)
        let visibleEvents = Array(schedule.events.prefix(maxTabs))
        let overflowCount = max(0, schedule.events.count - visibleEvents.count)

        ZStack(alignment: .top) {
            RoundedRectangle(cornerRadius: 10)
                .fill(cellBg)
            if borderWidth > 0 {
                RoundedRectangle(cornerRadius: 10)
                    .strokeBorder(borderColor, lineWidth: borderWidth)
            }

            VStack(alignment: .center, spacing: 3) {
                // 1. Bigger, centered date number
                ZStack {
                    if isToday {
                        Circle()
                            .fill(ShiftPalette.brandPrimary(isDark: isDark))
                            .frame(width: 26, height: 26)
                    }
                    Text("\(day.day)")
                        .font(.system(size: 15, weight: isToday ? .bold : (shift != nil ? .semibold : .medium), design: .rounded))
                        .foregroundStyle(isToday ? (isDark ? Color(argb: 0xFF00344A) : .white) : .primary)
                }
                .frame(height: 26)

                // 2. Centered shift capsule + optional secondary tag directly below the date
                if hasShiftRow {
                    HStack(spacing: 2) {
                        if let shift {
                            let bg = ShiftPalette.shiftBadgeBackground(hex: shift.colorHex, isDark: isDark)
                            let fg = ShiftPalette.readableOnColor(hex: shift.colorHex)
                            HStack(spacing: 1.5) {
                                if shift.isOvernight {
                                    Image(systemName: "moon.fill")
                                        .font(.system(size: 6.5))
                                }
                                Text(shift.shortCode)
                                    .font(.system(size: 8.5, weight: .bold))
                                    .lineLimit(1)
                            }
                            .foregroundStyle(fg)
                            .padding(.horizontal, 5)
                            .padding(.vertical, 1.5)
                            .background(Capsule().fill(bg))
                        }
                        if let code = tagCode, !code.isEmpty, let hex = tagColor {
                            Text(code)
                                .font(.system(size: 7.5, weight: .heavy))
                                .foregroundStyle(ShiftPalette.readableOnColor(hex: hex))
                                .padding(.horizontal, 4)
                                .padding(.vertical, 1)
                                .background(Capsule().fill(Color(argb: hex)))
                        }
                    }
                }

                // Subtle centered overnight spillover cue
                if let spill = schedule.overnightSpilloverFromPreviousDay {
                    Text("→\(ShiftTimeUtils.formatMinute(spill.endMinute))")
                        .font(.system(size: 7.5, weight: .medium))
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                }

                // 3. Centered color-coded event pills stacked below the shift
                ForEach(visibleEvents) { ev in
                    let bg = ShiftPalette.eventPillBackground(hex: ev.colorHex, isDark: isDark)
                    let fg = ShiftPalette.readableOnColor(hex: ev.colorHex)
                    Text(ev.title)
                        .font(.system(size: 8.5, weight: .semibold))
                        .foregroundStyle(fg)
                        .lineLimit(1)
                        .truncationMode(.tail)
                        .multilineTextAlignment(.center)
                        .frame(maxWidth: .infinity, alignment: .center)
                        .padding(.horizontal, 4)
                        .padding(.vertical, 2)
                        .background(RoundedRectangle(cornerRadius: 5).fill(bg))
                }

                if overflowCount > 0 {
                    Text("+\(overflowCount)")
                        .font(.system(size: 8.5, weight: .semibold))
                        .foregroundStyle(.secondary)
                }

                Spacer(minLength: 0)
            }
            .padding(.horizontal, 3)
            .padding(.vertical, 4)
        }
        .opacity(isCurrentMonth ? 1.0 : 0.38)
        .contentShape(Rectangle())
    }
}

struct ShiftPaintBar: View {
    let presets: [ShiftPreset]
    let secondaryTags: [SecondaryTag]
    let activeBrush: PaintBrush?
    let undoCount: Int
    let onSelectBrush: (PaintBrush) -> Void
    let onNewPreset: () -> Void
    let onNewTag: () -> Void
    let onUndo: () -> Void
    let onDone: () -> Void

    var body: some View {
        VStack(spacing: 10) {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    Button(action: onNewPreset) {
                        Label("New Shift", systemImage: "plus")
                            .font(.caption.weight(.semibold))
                            .padding(.horizontal, 10)
                            .padding(.vertical, 7)
                            .background(Capsule().strokeBorder(Color.secondary.opacity(0.4)))
                    }
                    .buttonStyle(.plain)

                    ForEach(presets) { preset in
                        let isSelected: Bool = {
                            if case let .preset(p) = activeBrush { return p.id == preset.id }
                            return false
                        }()
                        let dot = Color(argb: preset.colorHex)
                        Button {
                            onSelectBrush(.preset(preset))
                        } label: {
                            HStack(spacing: 6) {
                                Circle().fill(dot).frame(width: 10, height: 10)
                                Text("\(preset.shortCode) · \(preset.name)")
                                    .font(.caption.weight(isSelected ? .bold : .medium))
                            }
                            .padding(.horizontal, 10)
                            .padding(.vertical, 7)
                            .background(
                                Capsule().fill(isSelected ? dot.opacity(0.25) : Color.secondary.opacity(0.12))
                            )
                            .overlay(
                                Capsule().strokeBorder(isSelected ? dot : .clear, lineWidth: 1.5)
                            )
                        }
                        .buttonStyle(.plain)
                    }

                    ForEach(secondaryTags) { tag in
                        let isSelected: Bool = {
                            if case let .secondaryTag(name, code, _) = activeBrush {
                                return name == tag.name && code == tag.shortCode
                            }
                            return false
                        }()
                        let c = Color(argb: tag.colorHex)
                        Button {
                            onSelectBrush(.secondaryTag(name: tag.name, shortCode: tag.shortCode, colorHex: tag.colorHex))
                        } label: {
                            HStack(spacing: 5) {
                                RoundedRectangle(cornerRadius: 2).fill(c).frame(width: 9, height: 9)
                                Text("Tag: \(tag.shortCode)")
                                    .font(.caption.weight(isSelected ? .bold : .medium))
                            }
                            .padding(.horizontal, 10)
                            .padding(.vertical, 7)
                            .background(Capsule().fill(isSelected ? c.opacity(0.25) : Color.secondary.opacity(0.12)))
                        }
                        .buttonStyle(.plain)
                    }

                    Button(action: onNewTag) {
                        Text("+ Tag")
                            .font(.caption.weight(.medium))
                            .padding(.horizontal, 10)
                            .padding(.vertical, 7)
                            .background(Capsule().strokeBorder(Color.secondary.opacity(0.4)))
                    }
                    .buttonStyle(.plain)

                    let clearSelected: Bool = {
                        if case .clearShift = activeBrush { return true }
                        return false
                    }()
                    Button {
                        onSelectBrush(.clearShift)
                    } label: {
                        Label("Clear Shift", systemImage: "delete.left")
                            .font(.caption.weight(clearSelected ? .bold : .medium))
                            .padding(.horizontal, 10)
                            .padding(.vertical, 7)
                            .background(Capsule().fill(clearSelected ? Color.red.opacity(0.20) : Color.secondary.opacity(0.12)))
                    }
                    .buttonStyle(.plain)
                }
                .padding(.horizontal, 12)
            }

            HStack {
                Text(presets.isEmpty ? "Add a shift preset to start painting" : "Tap dates above to stamp")
                    .font(.caption)
                    .foregroundStyle(.secondary)
                Spacer()
                Button(action: onUndo) {
                    Label(undoCount > 0 ? "Undo (\(undoCount))" : "Undo", systemImage: "arrow.uturn.backward")
                        .font(.caption.weight(.semibold))
                }
                .buttonStyle(.bordered)
                .controlSize(.small)
                .disabled(undoCount == 0)

                Button(action: onDone) {
                    Label("Done", systemImage: "checkmark")
                        .font(.caption.weight(.semibold))
                }
                .buttonStyle(.borderedProminent)
                .controlSize(.small)
            }
            .padding(.horizontal, 14)
        }
        .padding(.vertical, 10)
        .background(.ultraThinMaterial)
        .overlay(Divider(), alignment: .top)
    }
}
