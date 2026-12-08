import ShiftCalCore
import SwiftUI

struct DayDetailSheet: View {
    let schedule: DaySchedule
    let presets: [ShiftPreset]
    let secondaryTags: [SecondaryTag]
    let hasCalendarAccess: Bool
    let onAssignPreset: (ShiftPreset) -> Void
    let onOpenCustomShift: () -> Void
    let onClearShift: () -> Void
    let onAssignTag: (String, String, UInt32) -> Void
    let onClearTag: () -> Void
    let onNewPreset: () -> Void
    let onNewTag: () -> Void
    let onAddEvent: () -> Void
    let onEditEvent: (CalendarEventItem) -> Void
    let onDeleteEvent: (CalendarEventItem) -> Void
    let onRequestCalendarAccess: () -> Void

    @Environment(\.colorScheme) private var colorScheme
    private var isDark: Bool { colorScheme == .dark }

    private var formattedDateTitle: String {
        let fmt = DateFormatter()
        fmt.dateFormat = "EEEE, MMM d, yyyy"
        return fmt.string(from: schedule.day.toDate())
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    // Header
                    HStack(alignment: .center) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(formattedDateTitle)
                                .font(.title3.weight(.bold))
                            if schedule.day == .today {
                                Text("Today")
                                    .font(.caption.weight(.semibold))
                                    .foregroundStyle(ShiftPalette.brandPrimary(isDark: isDark))
                            }
                        }
                        Spacer()
                        Button(action: onAddEvent) {
                            Label("Event", systemImage: "plus")
                                .font(.subheadline.weight(.semibold))
                        }
                        .buttonStyle(.borderedProminent)
                        .controlSize(.small)
                    }

                    // Overnight spillover from previous day
                    if let spill = schedule.overnightSpilloverFromPreviousDay {
                        HStack(spacing: 8) {
                            Image(systemName: "moon.fill")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                            Text("\(spill.title) from yesterday continues 00:00 – \(ShiftTimeUtils.formatMinute(spill.endMinute))")
                                .font(.caption)
                        }
                        .padding(10)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(
                            RoundedRectangle(cornerRadius: 12)
                                .fill(ShiftPalette.pastelCellBackground(hex: spill.colorHex, isDark: isDark))
                        )
                    }

                    // Primary Shift Card
                    if let shift = schedule.primaryShift {
                        VStack(alignment: .leading, spacing: 8) {
                            HStack(alignment: .center) {
                                Text(shift.shortCode)
                                    .font(.caption.weight(.bold))
                                    .foregroundStyle(ShiftPalette.readableOnColor(hex: shift.colorHex))
                                    .padding(.horizontal, 8)
                                    .padding(.vertical, 5)
                                    .background(
                                        RoundedRectangle(cornerRadius: 8)
                                            .fill(ShiftPalette.shiftBadgeBackground(hex: shift.colorHex, isDark: isDark))
                                    )
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(shift.title)
                                        .font(.headline)
                                    Label("\(shift.formattedTimeRange) · \(shift.formattedDuration)", systemImage: "clock")
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                }
                                Spacer()
                                Button(action: onClearShift) {
                                    Image(systemName: "xmark.circle.fill")
                                        .font(.title3)
                                        .foregroundStyle(.secondary)
                                }
                                .buttonStyle(.plain)
                            }

                            HStack(spacing: 6) {
                                if shift.isAutoMatchedFromCalendar {
                                    metaBadge(icon: "arrow.triangle.2.circlepath", text: "Auto-matched from Calendar")
                                } else if shift.eventKitIdentifier != nil {
                                    metaBadge(icon: "arrow.triangle.2.circlepath", text: "Synced to Calendar")
                                }
                                if shift.reminderEnabled {
                                    metaBadge(icon: "bell.fill", text: "\(shift.reminderMinutesBefore)m before")
                                }
                            }

                            if !shift.notes.isEmpty {
                                Text(shift.notes)
                                    .font(.caption)
                                    .foregroundStyle(.primary)
                            }
                        }
                        .padding(14)
                        .background(
                            RoundedRectangle(cornerRadius: 16)
                                .fill(ShiftPalette.pastelCellBackground(hex: shift.colorHex, isDark: isDark))
                        )
                    }

                    // Preset Picker Strip
                    VStack(alignment: .leading, spacing: 8) {
                        HStack {
                            Text(schedule.primaryShift == nil ? "Assign Shift" : "Switch Shift")
                                .font(.subheadline.weight(.semibold))
                            Spacer()
                            Button(action: onOpenCustomShift) {
                                Label("Custom Shift", systemImage: "pencil")
                                    .font(.caption.weight(.semibold))
                            }
                        }

                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                ForEach(presets) { preset in
                                    let isSelected = schedule.primaryShift?.presetId == preset.id
                                    let dot = Color(argb: preset.colorHex)
                                    Button {
                                        onAssignPreset(preset)
                                    } label: {
                                        HStack(spacing: 6) {
                                            Circle().fill(dot).frame(width: 10, height: 10)
                                            Text("\(preset.shortCode) · \(preset.name)")
                                                .font(.caption.weight(isSelected ? .bold : .medium))
                                        }
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 7)
                                        .background(Capsule().fill(isSelected ? dot.opacity(0.24) : Color.secondary.opacity(0.12)))
                                        .overlay(Capsule().strokeBorder(isSelected ? dot : .clear, lineWidth: 1.4))
                                    }
                                    .buttonStyle(.plain)
                                }

                                Button(action: onNewPreset) {
                                    Text("+ New Preset")
                                        .font(.caption.weight(.medium))
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 7)
                                        .background(Capsule().strokeBorder(Color.secondary.opacity(0.35)))
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }

                    // Secondary Tag Strip
                    VStack(alignment: .leading, spacing: 8) {
                        let activeTagCode = schedule.primaryShift?.secondaryTagCode ?? schedule.secondaryTagOnly?.shortCode
                        HStack {
                            Text("Secondary Tag (optional)")
                                .font(.subheadline.weight(.semibold))
                            Spacer()
                            if let code = activeTagCode, !code.isEmpty {
                                Button("Remove Tag", action: onClearTag)
                                    .font(.caption.weight(.semibold))
                            }
                        }

                        let quickTags = secondaryTags.isEmpty ? [
                            SecondaryTag(name: "On-Call", shortCode: "OC", colorHex: 0xFFE65100),
                            SecondaryTag(name: "Overtime", shortCode: "OT", colorHex: 0xFFD81B60)
                        ] : secondaryTags

                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                ForEach(quickTags) { tag in
                                    let isSelected = activeTagCode == tag.shortCode
                                    let c = Color(argb: tag.colorHex)
                                    Button {
                                        if isSelected {
                                            onClearTag()
                                        } else {
                                            onAssignTag(tag.name, tag.shortCode, tag.colorHex)
                                        }
                                    } label: {
                                        HStack(spacing: 5) {
                                            RoundedRectangle(cornerRadius: 2).fill(c).frame(width: 9, height: 9)
                                            Text("\(tag.shortCode) · \(tag.name)")
                                                .font(.caption.weight(isSelected ? .bold : .medium))
                                        }
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 7)
                                        .background(Capsule().fill(isSelected ? c.opacity(0.24) : Color.secondary.opacity(0.12)))
                                    }
                                    .buttonStyle(.plain)
                                }

                                Button(action: onNewTag) {
                                    Text("+ Custom Tag")
                                        .font(.caption.weight(.medium))
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 7)
                                        .background(Capsule().strokeBorder(Color.secondary.opacity(0.35)))
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }

                    Divider()

                    // Events Section
                    Text("Events (\(schedule.events.count))")
                        .font(.headline)

                    if !hasCalendarAccess {
                        VStack(alignment: .leading, spacing: 8) {
                            Text("Connect Google Calendar")
                                .font(.subheadline.weight(.bold))
                            Text("Grant Calendar access to sync all Google Calendars added in iPhone Settings.")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                            Button("Grant Calendar Access", action: onRequestCalendarAccess)
                                .buttonStyle(.borderedProminent)
                                .controlSize(.small)
                        }
                        .padding(14)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(RoundedRectangle(cornerRadius: 12).fill(Color.secondary.opacity(0.12)))
                    } else if schedule.events.isEmpty {
                        Text("No events scheduled for this day.")
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                    } else {
                        VStack(spacing: 8) {
                            ForEach(schedule.events) { event in
                                EventTabCard(
                                    event: event,
                                    onEdit: { onEditEvent(event) },
                                    onDelete: { onDeleteEvent(event) }
                                )
                            }
                        }
                    }
                }
                .padding(18)
            }
            .navigationBarTitleDisplayMode(.inline)
        }
    }

    private func metaBadge(icon: String, text: String) -> some View {
        Label(text, systemImage: icon)
            .font(.caption2.weight(.medium))
            .padding(.horizontal, 8)
            .padding(.vertical, 3)
            .background(Capsule().fill(.ultraThinMaterial))
    }
}

private struct EventTabCard: View {
    let event: CalendarEventItem
    let onEdit: () -> Void
    let onDelete: () -> Void

    private var timeLabel: String {
        if event.isAllDay { return "All day" }
        let fmt = DateFormatter()
        fmt.dateFormat = "HH:mm"
        return "\(fmt.string(from: event.startDate)) – \(fmt.string(from: event.endDate))"
    }

    var body: some View {
        HStack(spacing: 10) {
            RoundedRectangle(cornerRadius: 3)
                .fill(Color(argb: event.colorHex))
                .frame(width: 5, height: 42)

            VStack(alignment: .leading, spacing: 2) {
                Text(event.title)
                    .font(.subheadline.weight(.semibold))
                    .lineLimit(1)
                Text("\(timeLabel) · \(event.calendarName)")
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
                if !event.location.isEmpty {
                    Label(event.location, systemImage: "mappin.and.ellipse")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                }
            }
            Spacer()
            Button(role: .destructive, action: onDelete) {
                Image(systemName: "trash")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
            }
            .buttonStyle(.plain)
        }
        .padding(10)
        .background(RoundedRectangle(cornerRadius: 12).fill(Color.secondary.opacity(0.10)))
        .contentShape(Rectangle())
        .onTapGesture(perform: onEdit)
    }
}
