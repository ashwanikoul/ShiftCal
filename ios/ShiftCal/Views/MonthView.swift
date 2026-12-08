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
            // Weekday header strip
            HStack(spacing: 0) {
                ForEach(weekdayLabels, id: \.self) { label in
                    let isWeekend = (label == "Sat" || label == "Sun")
                    Text(label)
                        .font(.caption2.weight(.semibold))
                        .foregroundStyle(isWeekend ? ShiftPalette.brandPrimary(isDark: isDark) : .secondary)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 5)
                }
            }
            .padding(.horizontal, 4)

            Divider()

            // Full-height responsive month grid
            GeometryReader { geo in
                let rowSpacing: CGFloat = 3
                let totalSpacing = rowSpacing * CGFloat(max(weeks.count - 1, 0))
                let cellHeight = max(60, (geo.size.height - totalSpacing - 4) / CGFloat(max(weeks.count, 1)))

                VStack(spacing: rowSpacing) {
                    ForEach(Array(weeks.enumerated()), id: \.offset) { _, week in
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
                    }
                }
                .padding(.horizontal, 3)
                .padding(.vertical, 2)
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
        let baseSurface = isDark ? Color(argb: 0xFF0E1317) : Color.white
        let cellBg: Color = shift.map {
            ShiftPalette.pastelCellBackground(hex: $0.colorHex, isDark: isDark)
        } ?? baseSurface

        let borderColor: Color = {
            if isSelected && !isPaintMode { return ShiftPalette.brandPrimary(isDark: isDark) }
            if isToday { return ShiftPalette.brandPrimary(isDark: isDark).opacity(0.65) }
            if let s = shift { return ShiftPalette.pastelCellBorder(hex: s.colorHex, isDark: isDark) }
            return Color.secondary.opacity(0.22)
        }()

        let borderWidth: CGFloat = (isSelected && !isPaintMode) ? 1.6 : (isToday ? 1.2 : 0.6)
        let tagCode = shift?.secondaryTagCode ?? schedule.secondaryTagOnly?.shortCode
        let tagColor = shift?.secondaryTagColorHex ?? schedule.secondaryTagOnly?.colorHex
        let maxTabs = (tagCode != nil && !tagCode!.isEmpty) ? 4 : 5
        let visibleEvents = Array(schedule.events.prefix(maxTabs))
        let overflowCount = max(0, schedule.events.count - visibleEvents.count)

        ZStack(alignment: .topLeading) {
            RoundedRectangle(cornerRadius: 8)
                .fill(baseSurface)
            RoundedRectangle(cornerRadius: 8)
                .fill(cellBg)
            RoundedRectangle(cornerRadius: 8)
                .strokeBorder(borderColor, lineWidth: borderWidth)

            VStack(alignment: .leading, spacing: 2) {
                // Top row: Date number + Shift short-code badge
                HStack(spacing: 2) {
                    ZStack {
                        if isToday {
                            Circle()
                                .fill(ShiftPalette.brandPrimary(isDark: isDark))
                                .frame(width: 19, height: 19)
                        }
                        Text("\(day.day)")
                            .font(.system(size: 11, weight: (isToday || shift != nil) ? .bold : .medium))
                            .foregroundStyle(isToday ? (isDark ? Color(argb: 0xFF00344A) : .white) : .primary)
                    }
                    Spacer(minLength: 1)
                    if let shift {
                        let bg = ShiftPalette.shiftBadgeBackground(hex: shift.colorHex, isDark: isDark)
                        let fg = ShiftPalette.readableOnColor(hex: shift.colorHex)
                        HStack(spacing: 1.5) {
                            if shift.isOvernight {
                                Image(systemName: "moon.fill")
                                    .font(.system(size: 6.5))
                            }
                            Text(shift.shortCode)
                                .font(.system(size: 8, weight: .bold))
                                .lineLimit(1)
                        }
                        .foregroundStyle(fg)
                        .padding(.horizontal, 3.5)
                        .padding(.vertical, 1.5)
                        .background(RoundedRectangle(cornerRadius: 4).fill(bg))
                    }
                }

                // Secondary tag pill and/or overnight spillover cue
                if (tagCode != nil && !tagCode!.isEmpty) || schedule.overnightSpilloverFromPreviousDay != nil {
                    HStack(spacing: 2) {
                        if let code = tagCode, !code.isEmpty, let hex = tagColor {
                            Text(code)
                                .font(.system(size: 7.5, weight: .heavy))
                                .foregroundStyle(ShiftPalette.readableOnColor(hex: hex))
                                .padding(.horizontal, 3)
                                .padding(.vertical, 0.5)
                                .background(RoundedRectangle(cornerRadius: 3).fill(Color(argb: hex)))
                        }
                        if let spill = schedule.overnightSpilloverFromPreviousDay {
                            Text("→\(ShiftTimeUtils.formatMinute(spill.endMinute))")
                                .font(.system(size: 7.5, weight: .medium))
                                .foregroundStyle(.secondary)
                                .lineLimit(1)
                        }
                    }
                }

                // Stacked color-coded event tabs
                ForEach(visibleEvents) { ev in
                    let bg = ShiftPalette.eventPillBackground(hex: ev.colorHex, isDark: isDark)
                    let fg = ShiftPalette.readableOnColor(hex: ev.colorHex)
                    Text(ev.title)
                        .font(.system(size: 8.5, weight: .semibold))
                        .foregroundStyle(fg)
                        .lineLimit(1)
                        .truncationMode(.tail)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.horizontal, 3)
                        .padding(.vertical, 1.5)
                        .background(RoundedRectangle(cornerRadius: 4).fill(bg))
                }

                if overflowCount > 0 {
                    Text("+\(overflowCount) more")
                        .font(.system(size: 8, weight: .semibold))
                        .foregroundStyle(.secondary)
                        .padding(.leading, 2)
                }

                Spacer(minLength: 0)
            }
            .padding(3.5)
        }
        .opacity(isCurrentMonth ? 1.0 : 0.45)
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
