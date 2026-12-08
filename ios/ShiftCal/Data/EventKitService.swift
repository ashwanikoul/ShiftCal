import CoreGraphics
import EventKit
import Foundation
import ShiftCalCore

/// Offline-first two-way sync wrapper over Apple EventKit (`EKEventStore`).
/// Automatically syncs with any Google Calendar accounts added in iPhone Settings -> Calendar -> Accounts.
final class EventKitService {
    private let store = EKEventStore()

    var hasFullAccess: Bool {
        EKEventStore.authorizationStatus(for: .event) == .fullAccess
    }

    func requestAccess() async -> Bool {
        if hasFullAccess { return true }
        return (try? await store.requestFullAccessToEvents()) ?? false
    }

    func observeChanges(handler: @escaping () -> Void) -> NSObjectProtocol {
        NotificationCenter.default.addObserver(
            forName: .EKEventStoreChanged,
            object: store,
            queue: .main
        ) { _ in
            handler()
        }
    }

    func fetchCalendars() -> [DeviceCalendarInfo] {
        guard hasFullAccess else { return [] }
        let defaultId = store.defaultCalendarForNewEvents?.calendarIdentifier
        return store.calendars(for: .event)
            .map { cal in
                DeviceCalendarInfo(
                    id: cal.calendarIdentifier,
                    title: cal.title,
                    sourceTitle: cal.source?.title ?? "",
                    colorHex: Self.hexFromCGColor(cal.cgColor),
                    allowsModifications: cal.allowsContentModifications,
                    isDefault: cal.calendarIdentifier == defaultId
                )
            }
            .sorted { lhs, rhs in
                if lhs.isDefault != rhs.isDefault { return lhs.isDefault && !rhs.isDefault }
                return lhs.title.localizedCaseInsensitiveCompare(rhs.title) == .orderedAscending
            }
    }

    func fetchEvents(
        from startDate: Date,
        to endDate: Date,
        visibleCalendarIds: Set<String>?
    ) -> [CalendarEventItem] {
        guard hasFullAccess else { return [] }
        let allCalendars = store.calendars(for: .event)
        let selectedCalendars: [EKCalendar]
        if let visible = visibleCalendarIds {
            selectedCalendars = allCalendars.filter { visible.contains($0.calendarIdentifier) }
            if selectedCalendars.isEmpty { return [] }
        } else {
            selectedCalendars = allCalendars
        }

        let predicate = store.predicateForEvents(
            withStart: startDate,
            end: endDate,
            calendars: selectedCalendars
        )
        return store.events(matching: predicate).map { ev in
            let firstAlarmMins = ev.alarms?.first.map { Int(round(-$0.relativeOffset / 60.0)) }
            return CalendarEventItem(
                id: ev.eventIdentifier ?? UUID().uuidString,
                calendarId: ev.calendar.calendarIdentifier,
                calendarName: ev.calendar.title,
                accountName: ev.calendar.source?.title ?? "",
                title: ev.title ?? "(No title)",
                notes: ev.notes ?? "",
                location: ev.location ?? "",
                startDate: ev.startDate,
                endDate: ev.endDate,
                isAllDay: ev.isAllDay,
                colorHex: Self.hexFromCGColor(ev.calendar.cgColor),
                reminderMinutes: firstAlarmMins
            )
        }
    }

    @discardableResult
    func upsertEvent(
        existingIdentifier: String?,
        calendarId: String,
        title: String,
        notes: String,
        location: String,
        startDate: Date,
        endDate: Date,
        isAllDay: Bool,
        reminderMinutes: Int?
    ) -> String? {
        guard hasFullAccess else { return nil }
        guard let targetCalendar = store.calendar(withIdentifier: calendarId)
            ?? store.defaultCalendarForNewEvents else {
            return nil
        }

        let event: EKEvent
        if let id = existingIdentifier, let existing = store.event(withIdentifier: id) {
            event = existing
        } else {
            event = EKEvent(eventStore: store)
        }

        event.calendar = targetCalendar
        event.title = title
        event.notes = notes.isEmpty ? nil : notes
        event.location = location.isEmpty ? nil : location
        event.isAllDay = isAllDay
        event.startDate = startDate
        event.endDate = max(endDate, startDate)

        if let mins = reminderMinutes, mins >= 0 {
            event.alarms = [EKAlarm(relativeOffset: -TimeInterval(mins * 60))]
        } else {
            event.alarms = []
        }

        do {
            try store.save(event, span: .thisEvent, commit: true)
            return event.eventIdentifier
        } catch {
            return nil
        }
    }

    @discardableResult
    func deleteEvent(identifier: String) -> Bool {
        guard hasFullAccess,
              let event = store.event(withIdentifier: identifier) else {
            return false
        }
        do {
            try store.remove(event, span: .thisEvent, commit: true)
            return true
        } catch {
            return false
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
