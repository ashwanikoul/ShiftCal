import Foundation

/// Timezone-independent calendar day key (YYYY-MM-DD), Codable & Hashable.
public struct CalendarDay: Hashable, Codable, Comparable, Sendable {
    public let year: Int
    public let month: Int
    public let day: Int

    public init(year: Int, month: Int, day: Int) {
        self.year = year
        self.month = month
        self.day = day
    }

    public init(date: Date, calendar: Calendar = .current) {
        let comps = calendar.dateComponents([.year, .month, .day], from: date)
        self.year = comps.year ?? 2026
        self.month = comps.month ?? 1
        self.day = comps.day ?? 1
    }

    public static var today: CalendarDay {
        CalendarDay(date: Date())
    }

    public var key: String {
        String(format: "%04d-%02d-%02d", year, month, day)
    }

    public func toDate(calendar: Calendar = .current) -> Date {
        var comps = DateComponents()
        comps.year = year
        comps.month = month
        comps.day = day
        comps.hour = 0
        comps.minute = 0
        comps.second = 0
        return calendar.date(from: comps) ?? Date()
    }

    public func addingDays(_ offset: Int, calendar: Calendar = .current) -> CalendarDay {
        let base = toDate(calendar: calendar)
        let next = calendar.date(byAdding: .day, value: offset, to: base) ?? base
        return CalendarDay(date: next, calendar: calendar)
    }

    /// ISO weekday: 1 = Monday ... 7 = Sunday
    public func isoWeekday(calendar: Calendar = .current) -> Int {
        let wd = calendar.component(.weekday, from: toDate(calendar: calendar)) // 1 = Sun, 2 = Mon .. 7 = Sat
        return wd == 1 ? 7 : wd - 1
    }

    public static func < (lhs: CalendarDay, rhs: CalendarDay) -> Bool {
        if lhs.year != rhs.year { return lhs.year < rhs.year }
        if lhs.month != rhs.month { return lhs.month < rhs.month }
        return lhs.day < rhs.day
    }
}

public struct YearMonthKey: Hashable, Codable, Comparable, Sendable {
    public let year: Int
    public let month: Int

    public init(year: Int, month: Int) {
        self.year = year
        self.month = month
    }

    public init(day: CalendarDay) {
        self.year = day.year
        self.month = day.month
    }

    public static var current: YearMonthKey {
        YearMonthKey(day: .today)
    }

    public func addingMonths(_ offset: Int, calendar: Calendar = .current) -> YearMonthKey {
        let first = CalendarDay(year: year, month: month, day: 1).toDate(calendar: calendar)
        let moved = calendar.date(byAdding: .month, value: offset, to: first) ?? first
        return YearMonthKey(day: CalendarDay(date: moved, calendar: calendar))
    }

    public func daysInMonth(calendar: Calendar = .current) -> Int {
        let first = CalendarDay(year: year, month: month, day: 1).toDate(calendar: calendar)
        return calendar.range(of: .day, in: .month, for: first)?.count ?? 30
    }

    public static func < (lhs: YearMonthKey, rhs: YearMonthKey) -> Bool {
        lhs.year != rhs.year ? lhs.year < rhs.year : lhs.month < rhs.month
    }
}

public enum WeekStartDay: String, Codable, CaseIterable, Sendable {
    case monday
    case sunday

    /// ISO weekday number: Monday = 1, Sunday = 7
    public var isoValue: Int {
        switch self {
        case .monday: return 1
        case .sunday: return 7
        }
    }
}

public enum ThemeMode: String, Codable, CaseIterable, Sendable {
    case system
    case light
    case dark

    public var displayTitle: String {
        switch self {
        case .system: return "System"
        case .light: return "Light"
        case .dark: return "Dark"
        }
    }
}

public enum CalendarViewMode: String, CaseIterable, Sendable {
    case month = "Month"
    case week = "Week"
    case day = "Day"
}

public struct ShiftPreset: Identifiable, Hashable, Codable, Sendable {
    public var id: UUID
    public var name: String
    public var shortCode: String
    public var colorHex: UInt32 // 0xAARRGGBB or 0xRRGGBB
    public var startMinute: Int
    public var endMinute: Int
    public var isAllDay: Bool
    public var isOvernight: Bool
    public var reminderEnabled: Bool
    public var reminderMinutesBefore: Int
    public var syncToCalendar: Bool
    public var matchKeywords: [String]
    public var sortOrder: Int

    public init(
        id: UUID = UUID(),
        name: String,
        shortCode: String,
        colorHex: UInt32,
        startMinute: Int = 7 * 60,
        endMinute: Int = 15 * 60,
        isAllDay: Bool = false,
        isOvernight: Bool = false,
        reminderEnabled: Bool = false,
        reminderMinutesBefore: Int = 60,
        syncToCalendar: Bool = true,
        matchKeywords: [String] = [],
        sortOrder: Int = 0
    ) {
        self.id = id
        self.name = name
        self.shortCode = shortCode
        self.colorHex = colorHex
        self.startMinute = startMinute
        self.endMinute = endMinute
        self.isAllDay = isAllDay
        self.isOvernight = isOvernight
        self.reminderEnabled = reminderEnabled
        self.reminderMinutesBefore = reminderMinutesBefore
        self.syncToCalendar = syncToCalendar
        self.matchKeywords = matchKeywords
        self.sortOrder = sortOrder
    }

    public var formattedTimeRange: String {
        ShiftTimeUtils.formatTimeRange(
            startMinute: startMinute,
            endMinute: endMinute,
            isAllDay: isAllDay,
            isOvernight: isOvernight
        )
    }

    public var formattedDuration: String {
        ShiftTimeUtils.formatDuration(
            startMinute: startMinute,
            endMinute: endMinute,
            isAllDay: isAllDay,
            isOvernight: isOvernight
        )
    }
}

public struct SecondaryTag: Identifiable, Hashable, Codable, Sendable {
    public var id: UUID
    public var name: String
    public var shortCode: String
    public var colorHex: UInt32

    public init(id: UUID = UUID(), name: String, shortCode: String, colorHex: UInt32) {
        self.id = id
        self.name = name
        self.shortCode = shortCode
        self.colorHex = colorHex
    }
}

public struct SecondaryTagBadge: Hashable, Codable, Sendable {
    public var name: String
    public var shortCode: String
    public var colorHex: UInt32

    public init(name: String, shortCode: String, colorHex: UInt32) {
        self.name = name
        self.shortCode = shortCode
        self.colorHex = colorHex
    }
}

public struct ShiftAssignment: Hashable, Codable, Sendable {
    public var day: CalendarDay
    public var presetId: UUID?
    public var customName: String?
    public var customShortCode: String?
    public var customColorHex: UInt32?
    public var customStartMinute: Int?
    public var customEndMinute: Int?
    public var customIsAllDay: Bool
    public var customIsOvernight: Bool
    public var secondaryTagName: String?
    public var secondaryTagCode: String?
    public var secondaryTagColorHex: UInt32?
    public var notes: String
    public var eventKitIdentifier: String?
    public var reminderEnabled: Bool?
    public var reminderMinutesBefore: Int?

    public init(
        day: CalendarDay,
        presetId: UUID? = nil,
        customName: String? = nil,
        customShortCode: String? = nil,
        customColorHex: UInt32? = nil,
        customStartMinute: Int? = nil,
        customEndMinute: Int? = nil,
        customIsAllDay: Bool = false,
        customIsOvernight: Bool = false,
        secondaryTagName: String? = nil,
        secondaryTagCode: String? = nil,
        secondaryTagColorHex: UInt32? = nil,
        notes: String = "",
        eventKitIdentifier: String? = nil,
        reminderEnabled: Bool? = nil,
        reminderMinutesBefore: Int? = nil
    ) {
        self.day = day
        self.presetId = presetId
        self.customName = customName
        self.customShortCode = customShortCode
        self.customColorHex = customColorHex
        self.customStartMinute = customStartMinute
        self.customEndMinute = customEndMinute
        self.customIsAllDay = customIsAllDay
        self.customIsOvernight = customIsOvernight
        self.secondaryTagName = secondaryTagName
        self.secondaryTagCode = secondaryTagCode
        self.secondaryTagColorHex = secondaryTagColorHex
        self.notes = notes
        self.eventKitIdentifier = eventKitIdentifier
        self.reminderEnabled = reminderEnabled
        self.reminderMinutesBefore = reminderMinutesBefore
    }

    public var hasPrimaryShift: Bool {
        presetId != nil || !(customName ?? "").trimmingCharacters(in: .whitespaces).isEmpty
    }

    public var hasSecondaryTag: Bool {
        !(secondaryTagCode ?? "").isEmpty || !(secondaryTagName ?? "").isEmpty
    }
}

public struct ResolvedShift: Hashable, Codable, Sendable {
    public var day: CalendarDay
    public var title: String
    public var shortCode: String
    public var colorHex: UInt32
    public var startMinute: Int
    public var endMinute: Int
    public var isAllDay: Bool
    public var isOvernight: Bool
    public var presetId: UUID?
    public var isCustom: Bool
    public var isAutoMatchedFromCalendar: Bool
    public var eventKitIdentifier: String?
    public var secondaryTagName: String?
    public var secondaryTagCode: String?
    public var secondaryTagColorHex: UInt32?
    public var notes: String
    public var reminderEnabled: Bool
    public var reminderMinutesBefore: Int

    public init(
        day: CalendarDay,
        title: String,
        shortCode: String,
        colorHex: UInt32,
        startMinute: Int,
        endMinute: Int,
        isAllDay: Bool,
        isOvernight: Bool,
        presetId: UUID? = nil,
        isCustom: Bool = false,
        isAutoMatchedFromCalendar: Bool = false,
        eventKitIdentifier: String? = nil,
        secondaryTagName: String? = nil,
        secondaryTagCode: String? = nil,
        secondaryTagColorHex: UInt32? = nil,
        notes: String = "",
        reminderEnabled: Bool = false,
        reminderMinutesBefore: Int = 60
    ) {
        self.day = day
        self.title = title
        self.shortCode = shortCode
        self.colorHex = colorHex
        self.startMinute = startMinute
        self.endMinute = endMinute
        self.isAllDay = isAllDay
        self.isOvernight = isOvernight
        self.presetId = presetId
        self.isCustom = isCustom
        self.isAutoMatchedFromCalendar = isAutoMatchedFromCalendar
        self.eventKitIdentifier = eventKitIdentifier
        self.secondaryTagName = secondaryTagName
        self.secondaryTagCode = secondaryTagCode
        self.secondaryTagColorHex = secondaryTagColorHex
        self.notes = notes
        self.reminderEnabled = reminderEnabled
        self.reminderMinutesBefore = reminderMinutesBefore
    }

    public var formattedTimeRange: String {
        ShiftTimeUtils.formatTimeRange(
            startMinute: startMinute,
            endMinute: endMinute,
            isAllDay: isAllDay,
            isOvernight: isOvernight
        )
    }

    public var formattedDuration: String {
        ShiftTimeUtils.formatDuration(
            startMinute: startMinute,
            endMinute: endMinute,
            isAllDay: isAllDay,
            isOvernight: isOvernight
        )
    }
}

public struct CalendarEventItem: Identifiable, Hashable, Codable, Sendable {
    public var id: String
    public var calendarId: String
    public var calendarName: String
    public var accountName: String
    public var title: String
    public var notes: String
    public var location: String
    public var startDate: Date
    public var endDate: Date
    public var isAllDay: Bool
    public var colorHex: UInt32
    public var reminderMinutes: Int?

    public init(
        id: String,
        calendarId: String,
        calendarName: String,
        accountName: String = "",
        title: String,
        notes: String = "",
        location: String = "",
        startDate: Date,
        endDate: Date,
        isAllDay: Bool = false,
        colorHex: UInt32,
        reminderMinutes: Int? = nil
    ) {
        self.id = id
        self.calendarId = calendarId
        self.calendarName = calendarName
        self.accountName = accountName
        self.title = title
        self.notes = notes
        self.location = location
        self.startDate = startDate
        self.endDate = endDate
        self.isAllDay = isAllDay
        self.colorHex = colorHex
        self.reminderMinutes = reminderMinutes
    }
}

public struct DeviceCalendarInfo: Identifiable, Hashable, Codable, Sendable {
    public var id: String
    public var title: String
    public var sourceTitle: String
    public var colorHex: UInt32
    public var allowsModifications: Bool
    public var isDefault: Bool

    public init(
        id: String,
        title: String,
        sourceTitle: String,
        colorHex: UInt32,
        allowsModifications: Bool,
        isDefault: Bool
    ) {
        self.id = id
        self.title = title
        self.sourceTitle = sourceTitle
        self.colorHex = colorHex
        self.allowsModifications = allowsModifications
        self.isDefault = isDefault
    }
}

public struct DaySchedule: Hashable, Codable, Sendable {
    public var day: CalendarDay
    public var primaryShift: ResolvedShift?
    public var overnightSpilloverFromPreviousDay: ResolvedShift?
    public var secondaryTagOnly: SecondaryTagBadge?
    public var events: [CalendarEventItem]

    public init(
        day: CalendarDay,
        primaryShift: ResolvedShift? = nil,
        overnightSpilloverFromPreviousDay: ResolvedShift? = nil,
        secondaryTagOnly: SecondaryTagBadge? = nil,
        events: [CalendarEventItem] = []
    ) {
        self.day = day
        self.primaryShift = primaryShift
        self.overnightSpilloverFromPreviousDay = overnightSpilloverFromPreviousDay
        self.secondaryTagOnly = secondaryTagOnly
        self.events = events
    }
}

public enum PaintBrush: Hashable, Sendable {
    case preset(ShiftPreset)
    case secondaryTag(name: String, shortCode: String, colorHex: UInt32)
    case clearShift
    case clearTag
}

public struct PaintUndoEntry: Hashable, Sendable {
    public let day: CalendarDay
    public let previousAssignment: ShiftAssignment?

    public init(day: CalendarDay, previousAssignment: ShiftAssignment?) {
        self.day = day
        self.previousAssignment = previousAssignment
    }
}

public struct AppPreferences: Hashable, Codable, Sendable {
    public var weekStartDay: WeekStartDay
    public var visibleCalendarIds: Set<String>?
    public var targetSyncCalendarId: String?
    public var onboardingDismissed: Bool
    public var autoMatchCalendarEvents: Bool
    public var themeMode: ThemeMode

    public init(
        weekStartDay: WeekStartDay = .monday,
        visibleCalendarIds: Set<String>? = nil,
        targetSyncCalendarId: String? = nil,
        onboardingDismissed: Bool = false,
        autoMatchCalendarEvents: Bool = true,
        themeMode: ThemeMode = .system
    ) {
        self.weekStartDay = weekStartDay
        self.visibleCalendarIds = visibleCalendarIds
        self.targetSyncCalendarId = targetSyncCalendarId
        self.onboardingDismissed = onboardingDismissed
        self.autoMatchCalendarEvents = autoMatchCalendarEvents
        self.themeMode = themeMode
    }
}

public enum ShiftTimeUtils {
    public static func formatMinute(_ minute: Int) -> String {
        let clamped = ((minute % 1440) + 1440) % 1440
        let h = clamped / 60
        let m = clamped % 60
        return String(format: "%02d:%02d", h, m)
    }

    public static func formatTimeRange(
        startMinute: Int,
        endMinute: Int,
        isAllDay: Bool,
        isOvernight: Bool
    ) -> String {
        if isAllDay { return "All day" }
        let start = formatMinute(startMinute)
        let end = formatMinute(endMinute)
        return isOvernight ? "\(start) – \(end) (+1d)" : "\(start) – \(end)"
    }

    public static func durationMinutes(
        startMinute: Int,
        endMinute: Int,
        isAllDay: Bool,
        isOvernight: Bool
    ) -> Int {
        if isAllDay { return 24 * 60 }
        let effectiveOvernight = isOvernight || endMinute <= startMinute
        if effectiveOvernight {
            return (24 * 60 - startMinute) + endMinute
        }
        return endMinute - startMinute
    }

    public static func formatDuration(
        startMinute: Int,
        endMinute: Int,
        isAllDay: Bool,
        isOvernight: Bool
    ) -> String {
        if isAllDay { return "All day" }
        let mins = durationMinutes(
            startMinute: startMinute,
            endMinute: endMinute,
            isAllDay: isAllDay,
            isOvernight: isOvernight
        )
        let h = mins / 60
        let rem = mins % 60
        if rem == 0 { return "\(h)h" }
        if h == 0 { return "\(rem)m" }
        return "\(h)h \(rem)m"
    }

    public static func shiftDateRange(
        day: CalendarDay,
        startMinute: Int,
        endMinute: Int,
        isAllDay: Bool,
        isOvernight: Bool,
        calendar: Calendar = .current
    ) -> (start: Date, end: Date) {
        if isAllDay {
            let start = day.toDate(calendar: calendar)
            let end = day.addingDays(1, calendar: calendar).toDate(calendar: calendar)
            return (start, end)
        }
        var startComps = DateComponents()
        startComps.year = day.year
        startComps.month = day.month
        startComps.day = day.day
        startComps.hour = min(max(startMinute / 60, 0), 23)
        startComps.minute = min(max(startMinute % 60, 0), 59)

        let effectiveOvernight = isOvernight || endMinute <= startMinute
        let endDay = effectiveOvernight ? day.addingDays(1, calendar: calendar) : day
        var endComps = DateComponents()
        endComps.year = endDay.year
        endComps.month = endDay.month
        endComps.day = endDay.day
        endComps.hour = min(max(endMinute / 60, 0), 23)
        endComps.minute = min(max(endMinute % 60, 0), 59)

        let start = calendar.date(from: startComps) ?? day.toDate(calendar: calendar)
        let end = calendar.date(from: endComps) ?? start.addingTimeInterval(3600)
        return (start, end)
    }

    public static func monthGridDays(
        yearMonth: YearMonthKey,
        weekStartDay: WeekStartDay,
        calendar: Calendar = .current
    ) -> [CalendarDay] {
        let first = CalendarDay(year: yearMonth.year, month: yearMonth.month, day: 1)
        let offset = ((first.isoWeekday(calendar: calendar) - weekStartDay.isoValue) + 7) % 7
        let gridStart = first.addingDays(-offset, calendar: calendar)
        let count = (offset + yearMonth.daysInMonth(calendar: calendar) > 35) ? 42 : 35
        return (0..<count).map { gridStart.addingDays($0, calendar: calendar) }
    }

    public static func weekDays(
        anchor: CalendarDay,
        weekStartDay: WeekStartDay,
        calendar: Calendar = .current
    ) -> [CalendarDay] {
        let offset = ((anchor.isoWeekday(calendar: calendar) - weekStartDay.isoValue) + 7) % 7
        let start = anchor.addingDays(-offset, calendar: calendar)
        return (0..<7).map { start.addingDays($0, calendar: calendar) }
    }

    public static func orderedWeekdayShortLabels(weekStartDay: WeekStartDay) -> [String] {
        switch weekStartDay {
        case .monday: return ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"]
        case .sunday: return ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"]
        }
    }
}
