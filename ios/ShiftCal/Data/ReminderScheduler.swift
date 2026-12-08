import Foundation
import ShiftCalCore
import UserNotifications

enum ReminderScheduler {
    private static let idPrefix = "shiftcal-shift-"
    private static let lookaheadDays = 14

    static func requestPermissionIfNeeded() async {
        let center = UNUserNotificationCenter.current()
        let settings = await center.notificationSettings()
        if settings.authorizationStatus == .notDetermined {
            _ = try? await center.requestAuthorization(options: [.alert, .sound, .badge])
        }
    }

    static func rescheduleUpcoming(schedules: [CalendarDay: DaySchedule]) async {
        let center = UNUserNotificationCenter.current()
        let existing = await center.pendingNotificationRequests()
        let staleIds = existing.map(\.identifier).filter { $0.hasPrefix(idPrefix) }
        if !staleIds.isEmpty {
            center.removePendingNotificationRequests(withIdentifiers: staleIds)
        }

        let now = Date()
        let today = CalendarDay.today
        let cal = Calendar.current

        for offset in 0..<lookaheadDays {
            let day = today.addingDays(offset, calendar: cal)
            guard let shift = schedules[day]?.primaryShift, shift.reminderEnabled else { continue }

            let shiftStart: Date
            if shift.isAllDay {
                var comps = DateComponents()
                comps.year = day.year
                comps.month = day.month
                comps.day = day.day
                comps.hour = 8
                comps.minute = 0
                shiftStart = cal.date(from: comps) ?? day.toDate(calendar: cal)
            } else {
                shiftStart = ShiftTimeUtils.shiftDateRange(
                    day: day,
                    startMinute: shift.startMinute,
                    endMinute: shift.endMinute,
                    isAllDay: false,
                    isOvernight: shift.isOvernight,
                    calendar: cal
                ).start
            }

            let fireDate = shiftStart.addingTimeInterval(-TimeInterval(shift.reminderMinutesBefore * 60))
            guard fireDate > now else { continue }

            let content = UNMutableNotificationContent()
            content.title = "Shift Reminder: \(shift.title)"
            let leadText = (shift.reminderMinutesBefore >= 60 && shift.reminderMinutesBefore % 60 == 0)
                ? "Starts in \(shift.reminderMinutesBefore / 60)h"
                : "Starts in \(shift.reminderMinutesBefore)m"
            content.body = "\(shift.formattedTimeRange) · \(leadText)"
            content.sound = .default

            let triggerComps = cal.dateComponents([.year, .month, .day, .hour, .minute, .second], from: fireDate)
            let trigger = UNCalendarNotificationTrigger(dateMatching: triggerComps, repeats: false)
            let request = UNNotificationRequest(
                identifier: "\(idPrefix)\(day.key)",
                content: content,
                trigger: trigger
            )
            try? await center.add(request)
        }
    }
}
