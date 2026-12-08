import Foundation

/// Pure-Swift schedule merger and Google Calendar / EventKit auto-matcher.
///
/// Mirrors the Android `ShiftScheduleMerger` behavior:
/// 1. Links local `ShiftAssignment` entries with `eventKitIdentifier` so synced shifts never duplicate.
/// 2. Auto-matches external calendar events whose title matches a saved `ShiftPreset` name or keyword.
/// 3. Deduplicates matched overnight shifts across both start and end days.
/// 4. Propagates `overnightSpilloverFromPreviousDay` onto the following morning.
public enum ShiftScheduleMerger {

    public static func matchPreset(forTitle title: String, presets: [ShiftPreset]) -> ShiftPreset? {
        let normalized = normalize(title)
        guard !normalized.isEmpty else { return nil }

        // 1. Exact match on preset name or explicit keyword
        if let exact = presets.first(where: { preset in
            normalize(preset.name) == normalized ||
                preset.matchKeywords.contains(where: { normalize($0) == normalized })
        }) {
            return exact
        }

        // 2. Pattern match ("<name> shift", exact shortCode >= 2 chars, or keyword substring >= 3 chars)
        return presets.first(where: { preset in
            let pName = normalize(preset.name)
            let pCode = normalize(preset.shortCode)
            return normalized == "\(pName) shift" ||
                (pCode.count >= 2 && normalized == pCode) ||
                preset.matchKeywords.contains(where: { kw in
                    let nkw = normalize(kw)
                    return nkw.count >= 3 && normalized.contains(nkw)
                })
        })
    }

    public static func buildSchedules(
        days: [CalendarDay],
        presets: [ShiftPreset],
        assignments: [ShiftAssignment],
        calendarEvents: [CalendarEventItem],
        autoMatchEnabled: Bool,
        calendar: Calendar = .current
    ) -> [CalendarDay: DaySchedule] {
        guard let firstDay = days.min(), let lastDay = days.max() else {
            return [:]
        }

        let presetsById = Dictionary(uniqueKeysWithValues: presets.map { ($0.id, $0) })
        let assignmentsByDay = Dictionary(uniqueKeysWithValues: assignments.map { ($0.day, $0) })
        var globalConsumedEventIds = Set(assignments.compactMap { $0.eventKitIdentifier })

        // Include 1 day prior so overnight shifts spilling into `firstDay` are detected
        let prevStart = firstDay.addingDays(-1, calendar: calendar)
        var extendedDays: [CalendarDay] = []
        var cursor = prevStart
        while cursor <= lastDay {
            extendedDays.append(cursor)
            cursor = cursor.addingDays(1, calendar: calendar)
        }

        var eventsByDay: [CalendarDay: [CalendarEventItem]] = [:]
        for ev in calendarEvents {
            for d in coveredDays(for: ev, calendar: calendar) {
                if d >= prevStart && d <= lastDay {
                    eventsByDay[d, default: []].append(ev)
                }
            }
        }

        var resolvedShiftByDay: [CalendarDay: ResolvedShift] = [:]
        var secondaryOnlyByDay: [CalendarDay: SecondaryTagBadge] = [:]
        var remainingEventsByDay: [CalendarDay: [CalendarEventItem]] = [:]

        for day in extendedDays {
            let assignment = assignmentsByDay[day]
            let dayEvents = eventsByDay[day] ?? []

            var resolved = assignment.flatMap { resolveLocalAssignment($0, presetsById: presetsById) }

            if resolved == nil && autoMatchEnabled {
                if let candidate = dayEvents.first(where: { ev in
                    !globalConsumedEventIds.contains(ev.id) &&
                        eventStartDay(ev, calendar: calendar) == day &&
                        matchPreset(forTitle: ev.title, presets: presets) != nil
                }), let matchedPreset = matchPreset(forTitle: candidate.title, presets: presets) {
                    globalConsumedEventIds.insert(candidate.id)
                    resolved = buildAutoMatchedShift(
                        day: day,
                        event: candidate,
                        preset: matchedPreset,
                        assignment: assignment,
                        calendar: calendar
                    )
                }
            }

            if let shift = resolved {
                resolvedShiftByDay[day] = shift
            } else if let a = assignment, a.hasSecondaryTag {
                secondaryOnlyByDay[day] = SecondaryTagBadge(
                    name: a.secondaryTagName ?? a.secondaryTagCode ?? "",
                    shortCode: a.secondaryTagCode ?? String((a.secondaryTagName ?? "").prefix(3)).uppercased(),
                    colorHex: a.secondaryTagColorHex ?? 0xFFE65100
                )
            }

            var seenIds = Set<String>()
            let filtered = dayEvents.filter { ev in
                !globalConsumedEventIds.contains(ev.id) && seenIds.insert(ev.id).inserted
            }.sorted { lhs, rhs in
                if lhs.isAllDay != rhs.isAllDay { return lhs.isAllDay && !rhs.isAllDay }
                return lhs.startDate < rhs.startDate
            }
            remainingEventsByDay[day] = filtered
        }

        var output: [CalendarDay: DaySchedule] = [:]
        for day in days {
            let prevDay = day.addingDays(-1, calendar: calendar)
            let prevShift = resolvedShiftByDay[prevDay]
            let spillover = (prevShift != nil && !prevShift!.isAllDay && prevShift!.isOvernight) ? prevShift : nil
            output[day] = DaySchedule(
                day: day,
                primaryShift: resolvedShiftByDay[day],
                overnightSpilloverFromPreviousDay: spillover,
                secondaryTagOnly: secondaryOnlyByDay[day],
                events: remainingEventsByDay[day] ?? []
            )
        }
        return output
    }

    public static func eventStartDay(_ event: CalendarEventItem, calendar: Calendar = .current) -> CalendarDay {
        CalendarDay(date: event.startDate, calendar: calendar)
    }

    public static func coveredDays(for event: CalendarEventItem, calendar: Calendar = .current) -> [CalendarDay] {
        let startDay = CalendarDay(date: event.startDate, calendar: calendar)
        let adjustedEnd: Date
        if event.endDate > event.startDate {
            adjustedEnd = event.endDate.addingTimeInterval(-1)
        } else {
            adjustedEnd = event.startDate
        }
        let rawEndDay = CalendarDay(date: adjustedEnd, calendar: calendar)
        let endDay = max(startDay, rawEndDay)

        var result: [CalendarDay] = []
        var cur = startDay
        var safety = 0
        while cur <= endDay && safety < 62 {
            result.append(cur)
            cur = cur.addingDays(1, calendar: calendar)
            safety += 1
        }
        return result
    }

    private static func resolveLocalAssignment(
        _ assignment: ShiftAssignment,
        presetsById: [UUID: ShiftPreset]
    ) -> ResolvedShift? {
        if let pid = assignment.presetId, let preset = presetsById[pid] {
            let hasCustomTime = assignment.customStartMinute != nil
            return ResolvedShift(
                day: assignment.day,
                title: (assignment.customName?.isEmpty == false) ? assignment.customName! : preset.name,
                shortCode: (assignment.customShortCode?.isEmpty == false) ? assignment.customShortCode! : preset.shortCode,
                colorHex: assignment.customColorHex ?? preset.colorHex,
                startMinute: assignment.customStartMinute ?? preset.startMinute,
                endMinute: assignment.customEndMinute ?? preset.endMinute,
                isAllDay: hasCustomTime ? assignment.customIsAllDay : preset.isAllDay,
                isOvernight: hasCustomTime ? assignment.customIsOvernight : preset.isOvernight,
                presetId: preset.id,
                isCustom: false,
                isAutoMatchedFromCalendar: false,
                eventKitIdentifier: assignment.eventKitIdentifier,
                secondaryTagName: assignment.secondaryTagName,
                secondaryTagCode: assignment.secondaryTagCode,
                secondaryTagColorHex: assignment.secondaryTagColorHex,
                notes: assignment.notes,
                reminderEnabled: assignment.reminderEnabled ?? preset.reminderEnabled,
                reminderMinutesBefore: assignment.reminderMinutesBefore ?? preset.reminderMinutesBefore
            )
        }

        if let customName = assignment.customName, !customName.trimmingCharacters(in: .whitespaces).isEmpty {
            let trimmed = customName.trimmingCharacters(in: .whitespaces)
            let code = (assignment.customShortCode?.isEmpty == false)
                ? assignment.customShortCode!
                : String(trimmed.prefix(3)).uppercased()
            return ResolvedShift(
                day: assignment.day,
                title: trimmed,
                shortCode: code,
                colorHex: assignment.customColorHex ?? 0xFF3B82F6,
                startMinute: assignment.customStartMinute ?? (9 * 60),
                endMinute: assignment.customEndMinute ?? (17 * 60),
                isAllDay: assignment.customIsAllDay,
                isOvernight: assignment.customIsOvernight,
                presetId: nil,
                isCustom: true,
                isAutoMatchedFromCalendar: false,
                eventKitIdentifier: assignment.eventKitIdentifier,
                secondaryTagName: assignment.secondaryTagName,
                secondaryTagCode: assignment.secondaryTagCode,
                secondaryTagColorHex: assignment.secondaryTagColorHex,
                notes: assignment.notes,
                reminderEnabled: assignment.reminderEnabled ?? false,
                reminderMinutesBefore: assignment.reminderMinutesBefore ?? 60
            )
        }

        return nil
    }

    private static func buildAutoMatchedShift(
        day: CalendarDay,
        event: CalendarEventItem,
        preset: ShiftPreset,
        assignment: ShiftAssignment?,
        calendar: Calendar
    ) -> ResolvedShift {
        let startMinute: Int
        let endMinute: Int
        let isOvernight: Bool

        if event.isAllDay {
            startMinute = preset.startMinute
            endMinute = preset.endMinute
            isOvernight = preset.isOvernight
        } else {
            let sComps = calendar.dateComponents([.hour, .minute], from: event.startDate)
            let eComps = calendar.dateComponents([.hour, .minute], from: event.endDate)
            startMinute = (sComps.hour ?? 0) * 60 + (sComps.minute ?? 0)
            endMinute = (eComps.hour ?? 0) * 60 + (eComps.minute ?? 0)
            let sDay = CalendarDay(date: event.startDate, calendar: calendar)
            let eDay = CalendarDay(date: event.endDate, calendar: calendar)
            isOvernight = eDay > sDay && (endMinute > 0 || eDay > sDay.addingDays(1, calendar: calendar))
        }

        let notes = (assignment?.notes.isEmpty == false) ? assignment!.notes : event.notes
        return ResolvedShift(
            day: day,
            title: event.title.isEmpty ? preset.name : event.title,
            shortCode: preset.shortCode,
            colorHex: preset.colorHex,
            startMinute: startMinute,
            endMinute: endMinute,
            isAllDay: event.isAllDay,
            isOvernight: isOvernight,
            presetId: preset.id,
            isCustom: false,
            isAutoMatchedFromCalendar: true,
            eventKitIdentifier: event.id,
            secondaryTagName: assignment?.secondaryTagName,
            secondaryTagCode: assignment?.secondaryTagCode,
            secondaryTagColorHex: assignment?.secondaryTagColorHex,
            notes: notes,
            reminderEnabled: assignment?.reminderEnabled ?? preset.reminderEnabled,
            reminderMinutesBefore: assignment?.reminderMinutesBefore ?? preset.reminderMinutesBefore
        )
    }

    private static func normalize(_ text: String) -> String {
        text
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .lowercased()
            .split(whereSeparator: { $0.isWhitespace })
            .joined(separator: " ")
    }
}
