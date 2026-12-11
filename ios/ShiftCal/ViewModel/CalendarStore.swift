import Foundation
import ShiftCalCore
import SwiftUI
import WidgetKit

@MainActor
final class CalendarStore: ObservableObject {
    @Published var displayedMonth: YearMonthKey = .current
    @Published var selectedDay: CalendarDay = .today
    @Published var viewMode: CalendarViewMode = .month

    @Published private(set) var presets: [ShiftPreset] = []
    @Published private(set) var secondaryTags: [SecondaryTag] = []
    @Published private(set) var preferences: AppPreferences = AppPreferences()
    @Published private(set) var deviceCalendars: [DeviceCalendarInfo] = []
    @Published private(set) var schedules: [CalendarDay: DaySchedule] = [:]
    @Published private(set) var hasCalendarAccess: Bool = false

    @Published var isPaintMode: Bool = false
    @Published var activeBrush: PaintBrush?
    @Published private(set) var undoStack: [PaintUndoEntry] = []
    @Published var toastMessage: String?

    private let localStore: LocalStore
    private let eventKit: EventKitService
    private var assignmentsByKey: [String: ShiftAssignment] = [:]
    private var observerToken: NSObjectProtocol?

    init(
        localStore: LocalStore = LocalStore(),
        eventKit: EventKitService = EventKitService()
    ) {
        self.localStore = localStore
        self.eventKit = eventKit

        let snapshot = localStore.load()
        self.presets = snapshot.presets.sorted { $0.sortOrder < $1.sortOrder }
        self.assignmentsByKey = snapshot.assignments
        self.secondaryTags = snapshot.secondaryTags
        self.preferences = snapshot.preferences
        self.hasCalendarAccess = eventKit.hasFullAccess

        observerToken = eventKit.observeChanges { [weak self] in
            Task { @MainActor in
                self?.refreshAll()
            }
        }
        refreshAll()
    }

    deinit {
        if let token = observerToken {
            NotificationCenter.default.removeObserver(token)
        }
    }

    var monthGridDays: [CalendarDay] {
        ShiftTimeUtils.monthGridDays(yearMonth: displayedMonth, weekStartDay: preferences.weekStartDay)
    }

    var weekDays: [CalendarDay] {
        ShiftTimeUtils.weekDays(anchor: selectedDay, weekStartDay: preferences.weekStartDay)
    }

    var visibleDays: [CalendarDay] {
        switch viewMode {
        case .month: return monthGridDays
        case .week: return weekDays
        case .day: return [selectedDay]
        }
    }

    var selectedDaySchedule: DaySchedule {
        schedules[selectedDay] ?? DaySchedule(day: selectedDay)
    }

    var resolvedActiveBrush: PaintBrush? {
        if case let .preset(p) = activeBrush {
            if let latest = presets.first(where: { $0.id == p.id }) {
                return .preset(latest)
            }
            return presets.first.map { .preset($0) }
        }
        return activeBrush ?? presets.first.map { .preset($0) }
    }

    func requestCalendarAndNotificationAccess() {
        Task {
            let granted = await eventKit.requestAccess()
            await ReminderScheduler.requestPermissionIfNeeded()
            hasCalendarAccess = granted
            refreshAll()
            if !granted {
                showToast("Enable Calendar access in iPhone Settings to sync Google Calendar")
            }
        }
    }

    func refreshAll() {
        hasCalendarAccess = eventKit.hasFullAccess
        deviceCalendars = eventKit.fetchCalendars()
        rebuildSchedules()
    }

    // MARK: - Navigation

    func setViewMode(_ mode: CalendarViewMode) {
        viewMode = mode
        if mode != .month { isPaintMode = false }
        if mode == .month { displayedMonth = YearMonthKey(day: selectedDay) }
        rebuildSchedules()
    }

    func previousPeriod() {
        switch viewMode {
        case .month:
            displayedMonth = displayedMonth.addingMonths(-1)
        case .week:
            selectedDay = selectedDay.addingDays(-7)
            displayedMonth = YearMonthKey(day: selectedDay)
        case .day:
            selectedDay = selectedDay.addingDays(-1)
            displayedMonth = YearMonthKey(day: selectedDay)
        }
        rebuildSchedules()
    }

    func nextPeriod() {
        switch viewMode {
        case .month:
            displayedMonth = displayedMonth.addingMonths(1)
        case .week:
            selectedDay = selectedDay.addingDays(7)
            displayedMonth = YearMonthKey(day: selectedDay)
        case .day:
            selectedDay = selectedDay.addingDays(1)
            displayedMonth = YearMonthKey(day: selectedDay)
        }
        rebuildSchedules()
    }

    func jumpToToday() {
        selectedDay = .today
        displayedMonth = .current
        rebuildSchedules()
    }

    // MARK: - Paint Mode

    func togglePaintMode() {
        isPaintMode.toggle()
        if isPaintMode {
            viewMode = .month
            if activeBrush == nil, let first = presets.first {
                activeBrush = .preset(first)
            }
        } else {
            undoStack.removeAll()
        }
    }

    func applyActiveBrush(to day: CalendarDay) {
        guard let brush = resolvedActiveBrush else {
            showToast("Create a shift preset first to start painting")
            return
        }
        let undo: PaintUndoEntry
        switch brush {
        case let .preset(preset):
            undo = assignPreset(preset, to: day)
        case let .secondaryTag(name, code, color):
            undo = assignSecondaryTag(name: name, shortCode: code, colorHex: color, to: day)
        case .clearShift:
            let autoId = schedules[day]?.primaryShift?.isAutoMatchedFromCalendar == true
                ? schedules[day]?.primaryShift?.eventKitIdentifier
                : nil
            undo = clearShift(on: day, autoMatchedEventId: autoId)
        case .clearTag:
            undo = clearSecondaryTag(on: day)
        }
        undoStack = Array((undoStack + [undo]).suffix(30))
    }

    func undoLastPaint() {
        guard let entry = undoStack.popLast() else { return }
        let current = assignmentsByKey[entry.day.key]
        if let prev = entry.previousAssignment {
            var restored = prev
            let targetCalId = resolveTargetSyncCalendarId()
            if let pid = prev.presetId,
               let preset = presets.first(where: { $0.id == pid }),
               preset.syncToCalendar,
               let calId = targetCalId {
                let range = ShiftTimeUtils.shiftDateRange(
                    day: prev.day,
                    startMinute: preset.startMinute,
                    endMinute: preset.endMinute,
                    isAllDay: preset.isAllDay,
                    isOvernight: preset.isOvernight
                )
                restored.eventKitIdentifier = eventKit.upsertEvent(
                    existingIdentifier: current?.eventKitIdentifier ?? prev.eventKitIdentifier,
                    calendarId: calId,
                    title: preset.name,
                    notes: buildShiftNotes(shortCode: preset.shortCode, tag: prev.secondaryTagName, notes: prev.notes),
                    location: "",
                    startDate: range.start,
                    endDate: range.end,
                    isAllDay: preset.isAllDay,
                    reminderMinutes: preset.reminderEnabled ? preset.reminderMinutesBefore : nil
                )
            } else if let cName = prev.customName, !cName.isEmpty, prev.eventKitIdentifier != nil, let calId = targetCalId {
                let range = ShiftTimeUtils.shiftDateRange(
                    day: prev.day,
                    startMinute: prev.customStartMinute ?? (9 * 60),
                    endMinute: prev.customEndMinute ?? (17 * 60),
                    isAllDay: prev.customIsAllDay,
                    isOvernight: prev.customIsOvernight
                )
                restored.eventKitIdentifier = eventKit.upsertEvent(
                    existingIdentifier: current?.eventKitIdentifier ?? prev.eventKitIdentifier,
                    calendarId: calId,
                    title: cName,
                    notes: buildShiftNotes(shortCode: prev.customShortCode ?? String(cName.prefix(3)).uppercased(), tag: prev.secondaryTagName, notes: prev.notes),
                    location: "",
                    startDate: range.start,
                    endDate: range.end,
                    isAllDay: prev.customIsAllDay,
                    reminderMinutes: prev.reminderEnabled == true ? prev.reminderMinutesBefore : nil
                )
            } else if let curId = current?.eventKitIdentifier {
                eventKit.deleteEvent(identifier: curId)
                restored.eventKitIdentifier = nil
            }
            assignmentsByKey[entry.day.key] = restored
        } else {
            if let curId = current?.eventKitIdentifier {
                eventKit.deleteEvent(identifier: curId)
            }
            assignmentsByKey.removeValue(forKey: entry.day.key)
        }
        persistAndRefresh()
    }

    // MARK: - Shifts & Tags

    @discardableResult
    func assignPreset(_ preset: ShiftPreset, to day: CalendarDay) -> PaintUndoEntry {
        let previous = assignmentsByKey[day.key]
        let targetCalId = resolveTargetSyncCalendarId()
        var syncedId: String?

        if preset.syncToCalendar, let calId = targetCalId {
            let range = ShiftTimeUtils.shiftDateRange(
                day: day,
                startMinute: preset.startMinute,
                endMinute: preset.endMinute,
                isAllDay: preset.isAllDay,
                isOvernight: preset.isOvernight
            )
            syncedId = eventKit.upsertEvent(
                existingIdentifier: previous?.eventKitIdentifier,
                calendarId: calId,
                title: preset.name,
                notes: buildShiftNotes(shortCode: preset.shortCode, tag: previous?.secondaryTagName, notes: previous?.notes ?? ""),
                location: "",
                startDate: range.start,
                endDate: range.end,
                isAllDay: preset.isAllDay,
                reminderMinutes: preset.reminderEnabled ? preset.reminderMinutesBefore : nil
            )
        } else if let oldId = previous?.eventKitIdentifier {
            eventKit.deleteEvent(identifier: oldId)
        }

        assignmentsByKey[day.key] = ShiftAssignment(
            day: day,
            presetId: preset.id,
            secondaryTagName: previous?.secondaryTagName,
            secondaryTagCode: previous?.secondaryTagCode,
            secondaryTagColorHex: previous?.secondaryTagColorHex,
            notes: previous?.notes ?? "",
            eventKitIdentifier: syncedId,
            reminderEnabled: preset.reminderEnabled,
            reminderMinutesBefore: preset.reminderMinutesBefore
        )
        persistAndRefresh()
        return PaintUndoEntry(day: day, previousAssignment: previous)
    }

    func assignCustomShift(
        to day: CalendarDay,
        name: String,
        shortCode: String,
        colorHex: UInt32,
        startMinute: Int,
        endMinute: Int,
        isAllDay: Bool,
        isOvernight: Bool,
        notes: String,
        syncToCalendar: Bool,
        reminderEnabled: Bool,
        reminderMinutesBefore: Int
    ) {
        let previous = assignmentsByKey[day.key]
        let trimmed = name.trimmingCharacters(in: .whitespaces)
        let code = shortCode.trimmingCharacters(in: .whitespaces).prefix(4).uppercased()
        let finalCode = code.isEmpty ? String(trimmed.prefix(3)).uppercased() : code

        var syncedId: String?
        if syncToCalendar, let calId = resolveTargetSyncCalendarId() {
            let range = ShiftTimeUtils.shiftDateRange(
                day: day,
                startMinute: startMinute,
                endMinute: endMinute,
                isAllDay: isAllDay,
                isOvernight: isOvernight
            )
            syncedId = eventKit.upsertEvent(
                existingIdentifier: previous?.eventKitIdentifier,
                calendarId: calId,
                title: trimmed,
                notes: buildShiftNotes(shortCode: finalCode, tag: previous?.secondaryTagName, notes: notes),
                location: "",
                startDate: range.start,
                endDate: range.end,
                isAllDay: isAllDay,
                reminderMinutes: reminderEnabled ? reminderMinutesBefore : nil
            )
        } else if let oldId = previous?.eventKitIdentifier {
            eventKit.deleteEvent(identifier: oldId)
        }

        assignmentsByKey[day.key] = ShiftAssignment(
            day: day,
            presetId: nil,
            customName: trimmed,
            customShortCode: finalCode,
            customColorHex: colorHex,
            customStartMinute: startMinute,
            customEndMinute: endMinute,
            customIsAllDay: isAllDay,
            customIsOvernight: isOvernight,
            secondaryTagName: previous?.secondaryTagName,
            secondaryTagCode: previous?.secondaryTagCode,
            secondaryTagColorHex: previous?.secondaryTagColorHex,
            notes: notes,
            eventKitIdentifier: syncedId,
            reminderEnabled: reminderEnabled,
            reminderMinutesBefore: reminderMinutesBefore
        )
        persistAndRefresh()
        showToast("Saved custom shift")
    }

    @discardableResult
    func assignSecondaryTag(name: String, shortCode: String, colorHex: UInt32, to day: CalendarDay) -> PaintUndoEntry {
        let previous = assignmentsByKey[day.key]
        var updated = previous ?? ShiftAssignment(day: day)
        updated.secondaryTagName = name.trimmingCharacters(in: .whitespaces)
        updated.secondaryTagCode = String(shortCode.trimmingCharacters(in: .whitespaces).prefix(3)).uppercased()
        updated.secondaryTagColorHex = colorHex
        assignmentsByKey[day.key] = updated
        persistAndRefresh()
        return PaintUndoEntry(day: day, previousAssignment: previous)
    }

    @discardableResult
    func clearSecondaryTag(on day: CalendarDay) -> PaintUndoEntry {
        guard var previous = assignmentsByKey[day.key] else {
            return PaintUndoEntry(day: day, previousAssignment: nil)
        }
        let snapshot = previous
        previous.secondaryTagName = nil
        previous.secondaryTagCode = nil
        previous.secondaryTagColorHex = nil
        if !previous.hasPrimaryShift && previous.notes.isEmpty {
            assignmentsByKey.removeValue(forKey: day.key)
        } else {
            assignmentsByKey[day.key] = previous
        }
        persistAndRefresh()
        return PaintUndoEntry(day: day, previousAssignment: snapshot)
    }

    @discardableResult
    func clearShift(on day: CalendarDay, autoMatchedEventId: String? = nil) -> PaintUndoEntry {
        let previous = assignmentsByKey[day.key]
        if let ekId = previous?.eventKitIdentifier ?? autoMatchedEventId {
            eventKit.deleteEvent(identifier: ekId)
        }

        if var existing = previous, existing.hasSecondaryTag {
            existing.presetId = nil
            existing.customName = nil
            existing.customShortCode = nil
            existing.customColorHex = nil
            existing.customStartMinute = nil
            existing.customEndMinute = nil
            existing.customIsAllDay = false
            existing.customIsOvernight = false
            existing.eventKitIdentifier = nil
            existing.reminderEnabled = nil
            existing.reminderMinutesBefore = nil
            assignmentsByKey[day.key] = existing
        } else {
            assignmentsByKey.removeValue(forKey: day.key)
        }
        persistAndRefresh()
        return PaintUndoEntry(day: day, previousAssignment: previous)
    }

    // MARK: - Presets & Secondary Tags CRUD

    func savePreset(_ preset: ShiftPreset) {
        if let idx = presets.firstIndex(where: { $0.id == preset.id }) {
            presets[idx] = preset
        } else {
            var newPreset = preset
            newPreset.sortOrder = presets.count
            presets.append(newPreset)
        }
        if isPaintMode {
            activeBrush = .preset(preset)
        }
        persistAndRefresh()
        showToast("Saved shift preset \"\(preset.name)\"")
    }

    func deletePreset(_ id: UUID) {
        presets.removeAll { $0.id == id }
        for (key, var assignment) in assignmentsByKey where assignment.presetId == id {
            assignment.presetId = nil
            assignmentsByKey[key] = assignment
        }
        if case let .preset(p) = activeBrush, p.id == id {
            activeBrush = nil
        }
        persistAndRefresh()
    }

    func saveSecondaryTag(_ tag: SecondaryTag) {
        if let idx = secondaryTags.firstIndex(where: { $0.id == tag.id }) {
            secondaryTags[idx] = tag
        } else {
            secondaryTags.append(tag)
        }
        persistAndRefresh()
    }

    func deleteSecondaryTag(_ id: UUID) {
        secondaryTags.removeAll { $0.id == id }
        persistAndRefresh()
    }

    // MARK: - Google Calendar / EventKit Event CRUD

    func saveCalendarEvent(
        existingId: String?,
        calendarId: String,
        title: String,
        notes: String,
        location: String,
        startDate: Date,
        endDate: Date,
        isAllDay: Bool,
        reminderMinutes: Int?
    ) {
        let saved = eventKit.upsertEvent(
            existingIdentifier: existingId,
            calendarId: calendarId,
            title: title,
            notes: notes,
            location: location,
            startDate: startDate,
            endDate: endDate,
            isAllDay: isAllDay,
            reminderMinutes: reminderMinutes
        )
        refreshAll()
        WidgetCenter.shared.reloadAllTimelines()
        showToast(saved != nil ? (existingId == nil ? "Event added to calendar" : "Event updated") : "Could not save event")
    }

    func deleteCalendarEvent(id: String) {
        let ok = eventKit.deleteEvent(identifier: id)
        refreshAll()
        WidgetCenter.shared.reloadAllTimelines()
        showToast(ok ? "Event deleted" : "Could not delete event")
    }

    // MARK: - Preferences

    func setWeekStartDay(_ day: WeekStartDay) {
        preferences.weekStartDay = day
        persistAndRefresh()
    }

    func setThemeMode(_ mode: ThemeMode) {
        preferences.themeMode = mode
        persistAndRefresh()
    }

    func setAutoMatch(_ enabled: Bool) {
        preferences.autoMatchCalendarEvents = enabled
        persistAndRefresh()
    }

    func setTargetSyncCalendar(_ id: String?) {
        preferences.targetSyncCalendarId = id
        persistAndRefresh()
    }

    func toggleCalendarVisibility(_ id: String) {
        let allIds = Set(deviceCalendars.map(\.id))
        var current = preferences.visibleCalendarIds ?? allIds
        if current.contains(id) {
            current.remove(id)
        } else {
            current.insert(id)
        }
        preferences.visibleCalendarIds = current
        persistAndRefresh()
    }

    func dismissOnboarding() {
        preferences.onboardingDismissed = true
        persistAndRefresh()
    }

    // MARK: - Helpers

    private func persistAndRefresh() {
        localStore.save(
            ShiftCalSnapshot(
                presets: presets,
                assignments: assignmentsByKey,
                secondaryTags: secondaryTags,
                preferences: preferences
            )
        )
        rebuildSchedules()
        WidgetCenter.shared.reloadAllTimelines()
        scheduleRemindersAsync()
    }

    private func rebuildSchedules() {
        let days = visibleDays
        guard let minDay = days.min(), let maxDay = days.max() else {
            schedules = [:]
            return
        }
        let start = minDay.addingDays(-2).toDate()
        let end = maxDay.addingDays(2).toDate()
        let events = eventKit.fetchEvents(
            from: start,
            to: end,
            visibleCalendarIds: preferences.visibleCalendarIds
        )
        schedules = ShiftScheduleMerger.buildSchedules(
            days: days,
            presets: presets,
            assignments: Array(assignmentsByKey.values),
            calendarEvents: events,
            autoMatchEnabled: preferences.autoMatchCalendarEvents
        )
    }

    private func scheduleRemindersAsync() {
        let today = CalendarDay.today
        let upcomingDays = (0..<14).map { today.addingDays($0) }
        let events = eventKit.fetchEvents(
            from: today.addingDays(-1).toDate(),
            to: today.addingDays(15).toDate(),
            visibleCalendarIds: preferences.visibleCalendarIds
        )
        let upcomingSchedules = ShiftScheduleMerger.buildSchedules(
            days: upcomingDays,
            presets: presets,
            assignments: Array(assignmentsByKey.values),
            calendarEvents: events,
            autoMatchEnabled: preferences.autoMatchCalendarEvents
        )
        Task {
            await ReminderScheduler.rescheduleUpcoming(schedules: upcomingSchedules)
        }
    }

    private func resolveTargetSyncCalendarId() -> String? {
        guard hasCalendarAccess else { return nil }
        let writable = deviceCalendars.filter(\.allowsModifications)
        guard !writable.isEmpty else { return nil }
        if let chosen = preferences.targetSyncCalendarId,
           writable.contains(where: { $0.id == chosen }) {
            return chosen
        }
        return writable.first(where: \.isDefault)?.id ?? writable.first?.id
    }

    private func buildShiftNotes(shortCode: String, tag: String?, notes: String) -> String {
        var parts = ["CalendarS [\(shortCode)]"]
        if let tag, !tag.isEmpty { parts.append("Tag: \(tag)") }
        if !notes.isEmpty { parts.append(notes) }
        return parts.joined(separator: "\n")
    }

    private func showToast(_ msg: String) {
        toastMessage = msg
        Task {
            try? await Task.sleep(nanoseconds: 2_400_000_000)
            if toastMessage == msg { toastMessage = nil }
        }
    }
}
