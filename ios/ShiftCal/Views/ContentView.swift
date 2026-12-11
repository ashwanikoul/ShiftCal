import ShiftCalCore
import SwiftUI

struct ContentView: View {
    @ObservedObject var store: CalendarStore
    @Environment(\.colorScheme) private var colorScheme

    @State private var showDaySheet = false
    @State private var showSettings = false
    @State private var showNewPresetSheet = false
    @State private var editingPreset: ShiftPreset?
    @State private var showCustomShiftSheet = false
    @State private var showNewTagSheet = false
    @State private var showNewEventSheet = false
    @State private var editingEvent: CalendarEventItem?

    private var isDark: Bool { colorScheme == .dark }

    private var periodSwipeGesture: some Gesture {
        DragGesture(minimumDistance: 28, coordinateSpace: .local)
            .onEnded { value in
                let dx = value.translation.width
                let dy = value.translation.height
                guard abs(dx) > 55, abs(dx) > abs(dy) * 1.25 else { return }
                if dx < 0 {
                    store.nextPeriod()
                } else {
                    store.previousPeriod()
                }
            }
    }

    private var todayDayLabel: String {
        let fmt = DateFormatter()
        fmt.dateFormat = "EEEE"
        return fmt.string(from: Date())
    }

    private var todayDateLabel: String {
        let fmt = DateFormatter()
        fmt.dateFormat = "d MMM yyyy"
        return fmt.string(from: Date())
    }

    private var periodTitle: String {
        let fmt = DateFormatter()
        switch store.viewMode {
        case .month:
            fmt.dateFormat = "MMMM yyyy"
            return fmt.string(from: CalendarDay(year: store.displayedMonth.year, month: store.displayedMonth.month, day: 1).toDate())
        case .week:
            let days = store.weekDays
            fmt.dateFormat = "MMM d"
            let first = days.first.map { fmt.string(from: $0.toDate()) } ?? ""
            let last = days.last.map { fmt.string(from: $0.toDate()) } ?? ""
            return "\(first) – \(last)"
        case .day:
            fmt.dateFormat = "EEE, MMM d, yyyy"
            return fmt.string(from: store.selectedDay.toDate())
        }
    }

    var body: some View {
        ZStack(alignment: .bottom) {
            VStack(spacing: 0) {
                // Top Bar: Today's Day & Date Box (tap to jump to Today) + Paint + Settings
                HStack(spacing: 8) {
                    Button { store.jumpToToday() } label: {
                        HStack(spacing: 6) {
                            Text(todayDayLabel)
                                .font(.subheadline.weight(.bold))
                                .foregroundStyle(ShiftPalette.brandPrimary(isDark: isDark))
                            Text("·")
                                .font(.subheadline)
                                .foregroundStyle(.secondary)
                            Text(todayDateLabel)
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(.primary)
                        }
                        .lineLimit(1)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 7)
                        .background(
                            RoundedRectangle(cornerRadius: 12)
                                .fill(Color.secondary.opacity(isDark ? 0.20 : 0.12))
                        )
                        .overlay(
                            RoundedRectangle(cornerRadius: 12)
                                .strokeBorder(Color.secondary.opacity(0.28), lineWidth: 1)
                        )
                    }
                    .buttonStyle(.plain)

                    Spacer()

                    Button { store.togglePaintMode() } label: {
                        Image(systemName: "paintbrush.pointed.fill")
                            .font(.subheadline)
                            .foregroundStyle(store.isPaintMode ? (isDark ? Color(argb: 0xFF00344A) : .white) : .primary)
                            .frame(width: 34, height: 34)
                            .background(
                                Circle().fill(store.isPaintMode ? ShiftPalette.brandPrimary(isDark: isDark) : Color.secondary.opacity(0.14))
                            )
                    }

                    Button { showSettings = true } label: {
                        Image(systemName: "gearshape.fill")
                            .font(.body)
                    }
                    .frame(width: 34, height: 34)
                }
                .padding(.horizontal, 12)
                .padding(.top, 6)
                .padding(.bottom, 6)

                // Month | Week | Day Segmented Picker
                Picker(
                    "View Mode",
                    selection: Binding(
                        get: { store.viewMode },
                        set: { store.setViewMode($0) }
                    )
                ) {
                    ForEach(CalendarViewMode.allCases, id: \.self) { mode in
                        Text(mode.rawValue).tag(mode)
                    }
                }
                .pickerStyle(.segmented)
                .padding(.horizontal, 12)
                .padding(.bottom, 6)

                // Blank-start setup banner (hidden while painting)
                if !store.isPaintMode && !store.preferences.onboardingDismissed && (store.presets.isEmpty || !store.hasCalendarAccess) {
                    BlankStartBanner(
                        hasPresets: !store.presets.isEmpty,
                        hasCalendarAccess: store.hasCalendarAccess,
                        isDark: isDark,
                        onCreateShift: { showNewPresetSheet = true },
                        onConnectCalendar: { store.requestCalendarAndNotificationAccess() },
                        onDismiss: { store.dismissOnboarding() }
                    )
                }

                // Main Content
                switch store.viewMode {
                case .month:
                    MonthGridView(
                        displayedMonth: store.displayedMonth,
                        weekStartDay: store.preferences.weekStartDay,
                        selectedDay: store.selectedDay,
                        schedules: store.schedules,
                        isPaintMode: store.isPaintMode,
                        onDayTap: { day in
                            store.selectedDay = day
                            if store.isPaintMode {
                                store.applyActiveBrush(to: day)
                            } else {
                                showDaySheet = true
                            }
                        }
                    )
                    .simultaneousGesture(periodSwipeGesture)

                case .week:
                    WeekTimelineView(
                        weekDays: store.weekDays,
                        selectedDay: store.selectedDay,
                        schedules: store.schedules,
                        onDayHeaderTap: { day in
                            store.selectedDay = day
                            showDaySheet = true
                        },
                        onEventTap: { ev in editingEvent = ev }
                    )
                    .simultaneousGesture(periodSwipeGesture)

                case .day:
                    DayTimelineView(
                        day: store.selectedDay,
                        schedule: store.selectedDaySchedule,
                        onEditShift: { showDaySheet = true },
                        onAddEvent: { showNewEventSheet = true },
                        onEventTap: { ev in editingEvent = ev }
                    )
                    .simultaneousGesture(periodSwipeGesture)
                }

                // Bottom Month / Week / Day Navigation Bar
                VStack(spacing: 0) {
                    Divider()
                    HStack {
                        Button { store.previousPeriod() } label: {
                            Image(systemName: "chevron.left")
                                .font(.body.weight(.semibold))
                                .frame(width: 38, height: 36)
                        }
                        Spacer()
                        Text(periodTitle)
                            .font(.headline.weight(.bold))
                            .lineLimit(1)
                        Spacer()
                        Button { store.nextPeriod() } label: {
                            Image(systemName: "chevron.right")
                                .font(.body.weight(.semibold))
                                .frame(width: 38, height: 36)
                        }
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 4)
                    .background(Color.secondary.opacity(isDark ? 0.12 : 0.06))
                }

                // Tap-to-paint bottom bar (Month Paint Mode)
                if store.viewMode == .month && store.isPaintMode {
                    ShiftPaintBar(
                        presets: store.presets,
                        secondaryTags: store.secondaryTags,
                        activeBrush: store.resolvedActiveBrush,
                        undoCount: store.undoStack.count,
                        onSelectBrush: { store.activeBrush = $0 },
                        onNewPreset: { showNewPresetSheet = true },
                        onNewTag: { showNewTagSheet = true },
                        onUndo: { store.undoLastPaint() },
                        onDone: { store.togglePaintMode() }
                    )
                    .transition(.move(edge: .bottom))
                }
            }
            .animation(.easeInOut(duration: 0.2), value: store.isPaintMode)

            // Toast notification banner
            if let toast = store.toastMessage {
                Text(toast)
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(.white)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 9)
                    .background(Capsule().fill(Color.black.opacity(0.84)))
                    .padding(.bottom, store.isPaintMode ? 112 : 20)
                    .transition(.opacity)
            }
        }
        // Day Detail Sheet
        .sheet(isPresented: $showDaySheet) {
            DayDetailSheet(
                schedule: store.selectedDaySchedule,
                presets: store.presets,
                secondaryTags: store.secondaryTags,
                hasCalendarAccess: store.hasCalendarAccess,
                onAssignPreset: { store.assignPreset($0, to: store.selectedDay) },
                onOpenCustomShift: {
                    showDaySheet = false
                    showCustomShiftSheet = true
                },
                onClearShift: {
                    let autoId = store.selectedDaySchedule.primaryShift?.isAutoMatchedFromCalendar == true
                        ? store.selectedDaySchedule.primaryShift?.eventKitIdentifier
                        : nil
                    store.clearShift(on: store.selectedDay, autoMatchedEventId: autoId)
                },
                onAssignTag: { name, code, hex in
                    store.assignSecondaryTag(name: name, shortCode: code, colorHex: hex, to: store.selectedDay)
                },
                onClearTag: { store.clearSecondaryTag(on: store.selectedDay) },
                onNewPreset: {
                    showDaySheet = false
                    showNewPresetSheet = true
                },
                onNewTag: {
                    showDaySheet = false
                    showNewTagSheet = true
                },
                onAddEvent: {
                    showDaySheet = false
                    showNewEventSheet = true
                },
                onEditEvent: { ev in
                    showDaySheet = false
                    editingEvent = ev
                },
                onDeleteEvent: { ev in
                    store.deleteCalendarEvent(id: ev.id)
                },
                onRequestCalendarAccess: { store.requestCalendarAndNotificationAccess() }
            )
            .presentationDetents([.large, .medium])
            .presentationDragIndicator(.visible)
        }
        // Settings Sheet
        .sheet(isPresented: $showSettings) {
            SettingsView(
                store: store,
                onAddPreset: {
                    showSettings = false
                    showNewPresetSheet = true
                },
                onEditPreset: { preset in
                    showSettings = false
                    editingPreset = preset
                },
                onAddTag: {
                    showSettings = false
                    showNewTagSheet = true
                }
            )
        }
        // New Preset Sheet
        .sheet(isPresented: $showNewPresetSheet) {
            ShiftPresetEditorSheet { preset in
                store.savePreset(preset)
            }
        }
        // Edit Preset Sheet
        .sheet(item: $editingPreset) { preset in
            ShiftPresetEditorSheet(initialPreset: preset) { updated in
                store.savePreset(updated)
            }
        }
        // Custom Shift Sheet
        .sheet(isPresented: $showCustomShiftSheet) {
            CustomShiftSheet(day: store.selectedDay) { name, code, hex, sMin, eMin, allDay, overnight, notes, sync, remOn, remMins in
                store.assignCustomShift(
                    to: store.selectedDay,
                    name: name,
                    shortCode: code,
                    colorHex: hex,
                    startMinute: sMin,
                    endMinute: eMin,
                    isAllDay: allDay,
                    isOvernight: overnight,
                    notes: notes,
                    syncToCalendar: sync,
                    reminderEnabled: remOn,
                    reminderMinutesBefore: remMins
                )
            }
        }
        // New Secondary Tag Sheet
        .sheet(isPresented: $showNewTagSheet) {
            SecondaryTagSheet { tag in
                store.saveSecondaryTag(tag)
            }
        }
        // New Calendar Event Sheet
        .sheet(isPresented: $showNewEventSheet) {
            EventEditorSheet(
                day: store.selectedDay,
                existingEvent: nil,
                writableCalendars: store.deviceCalendars.filter(\.allowsModifications)
            ) { id, calId, title, notes, loc, start, end, allDay, rem in
                store.saveCalendarEvent(
                    existingId: id,
                    calendarId: calId,
                    title: title,
                    notes: notes,
                    location: loc,
                    startDate: start,
                    endDate: end,
                    isAllDay: allDay,
                    reminderMinutes: rem
                )
            }
        }
        // Edit Calendar Event Sheet
        .sheet(item: $editingEvent) { ev in
            EventEditorSheet(
                day: store.selectedDay,
                existingEvent: ev,
                writableCalendars: store.deviceCalendars.filter(\.allowsModifications),
                onDelete: { id in store.deleteCalendarEvent(id: id) }
            ) { id, calId, title, notes, loc, start, end, allDay, rem in
                store.saveCalendarEvent(
                    existingId: id,
                    calendarId: calId,
                    title: title,
                    notes: notes,
                    location: loc,
                    startDate: start,
                    endDate: end,
                    isAllDay: allDay,
                    reminderMinutes: rem
                )
            }
        }
    }
}

private struct BlankStartBanner: View {
    let hasPresets: Bool
    let hasCalendarAccess: Bool
    let isDark: Bool
    let onCreateShift: () -> Void
    let onConnectCalendar: () -> Void
    let onDismiss: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text("Welcome to CalendarS")
                    .font(.subheadline.weight(.bold))
                Spacer()
                Button(action: onDismiss) {
                    Image(systemName: "xmark")
                        .font(.caption.weight(.bold))
                        .foregroundStyle(.secondary)
                }
            }

            Text(hasPresets
                 ? "Connect your iPhone's Google Calendar so all events appear as color-coded tabs under each date."
                 : "Start clean — create your first shift preset (name, hours, pastel color), then tap the paintbrush to stamp dates in seconds.")
                .font(.caption)
                .foregroundStyle(.secondary)

            HStack(spacing: 8) {
                if !hasPresets {
                    Button(action: onCreateShift) {
                        Label("Create Shift", systemImage: "plus")
                            .font(.caption.weight(.semibold))
                    }
                    .buttonStyle(.borderedProminent)
                    .controlSize(.small)
                }
                if !hasCalendarAccess {
                    Button(action: onConnectCalendar) {
                        Label("Sync Calendar", systemImage: "arrow.triangle.2.circlepath")
                            .font(.caption.weight(.semibold))
                    }
                    .buttonStyle(.bordered)
                    .controlSize(.small)
                }
            }
        }
        .padding(12)
        .background(
            RoundedRectangle(cornerRadius: 14)
                .fill(ShiftPalette.brandPrimary(isDark: isDark).opacity(isDark ? 0.22 : 0.14))
        )
        .padding(.horizontal, 10)
        .padding(.bottom, 6)
    }
}
