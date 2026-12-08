package com.shiftcal.app.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Pure-Kotlin schedule merger & Google Calendar auto-matcher.
 *
 * Combines:
 *  1. Saved [ShiftPreset] definitions
 *  2. Local [ShiftAssignment] records (linked to presets, custom ad-hoc shifts, secondary tags)
 *  3. Synced [CalendarEvent] records from Android's Calendar Provider
 *
 * When [autoMatchEnabled] is true, any synced Google Calendar event whose title matches a saved
 * [ShiftPreset] name or match keyword is promoted to color that day cell as its shift (if the day
 * doesn't already have an explicit local shift) and removed from the ordinary event tabs list so
 * it is never shown twice.
 */
object ShiftScheduleMerger {

    fun matchPresetForTitle(
        title: String,
        presets: List<ShiftPreset>,
    ): ShiftPreset? {
        val normalized = normalize(title)
        if (normalized.isEmpty()) return null

        // 1. Exact match against preset name or explicit match keywords
        presets.firstOrNull { preset ->
            normalize(preset.name) == normalized ||
                preset.matchKeywords.any { kw -> normalize(kw) == normalized }
        }?.let { return it }

        // 2. Match against "<name> shift" or "[<shortCode>] <name>" common patterns
        presets.firstOrNull { preset ->
            val pName = normalize(preset.name)
            val pCode = normalize(preset.shortCode)
            normalized == "$pName shift" ||
                (pCode.length >= 2 && normalized == pCode) ||
                preset.matchKeywords.any { kw ->
                    val nkw = normalize(kw)
                    nkw.length >= 3 && normalized.contains(nkw)
                }
        }?.let { return it }

        return null
    }

    fun buildSchedules(
        dates: List<LocalDate>,
        presets: List<ShiftPreset>,
        assignments: List<ShiftAssignment>,
        calendarEvents: List<CalendarEvent>,
        autoMatchEnabled: Boolean,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Map<LocalDate, DaySchedule> {
        if (dates.isEmpty()) return emptyMap()

        val presetsById = presets.associateBy { it.id }
        val assignmentsByDate = assignments.associateBy { it.date }
        val linkedEventIds = assignments.mapNotNull { it.providerEventId }.toSet()

        // Include 1 day prior to the requested range so we can detect overnight spillover into dates.first()
        val firstDate = dates.min()
        val lastDate = dates.max()
        val extendedDates = buildList {
            var cur = firstDate.minusDays(1)
            while (!cur.isAfter(lastDate)) {
                add(cur)
                cur = cur.plusDays(1)
            }
        }

        // Index provider events by every date they intersect
        val eventsByDate = mutableMapOf<LocalDate, MutableList<CalendarEvent>>()
        for (event in calendarEvents) {
            val eventDates = coveredDates(event, zoneId)
            for (d in eventDates) {
                if (!d.isBefore(firstDate.minusDays(1)) && !d.isAfter(lastDate)) {
                    eventsByDate.getOrPut(d) { mutableListOf() }.add(event)
                }
            }
        }

        val resolvedShiftByDate = mutableMapOf<LocalDate, ResolvedShift>()
        val secondaryOnlyByDate = mutableMapOf<LocalDate, SecondaryTagBadge>()
        val remainingEventsByDate = mutableMapOf<LocalDate, List<CalendarEvent>>()
        val globalConsumedEventIds = linkedEventIds.toMutableSet()

        for (date in extendedDates) {
            val assignment = assignmentsByDate[date]
            val dayEvents = eventsByDate[date].orEmpty()

            var resolved: ResolvedShift? = assignment?.let { resolveLocalAssignment(it, presetsById) }

            // If no local primary shift exists on this day, try auto-matching an incoming Google Calendar event
            if (resolved == null && autoMatchEnabled) {
                val candidate = dayEvents.firstOrNull { ev ->
                    ev.eventId !in globalConsumedEventIds &&
                        eventStartDate(ev, zoneId) == date &&
                        matchPresetForTitle(ev.title, presets) != null
                }
                if (candidate != null) {
                    val matchedPreset = matchPresetForTitle(candidate.title, presets)!!
                    globalConsumedEventIds.add(candidate.eventId)
                    resolved = buildAutoMatchedShift(
                        date = date,
                        event = candidate,
                        preset = matchedPreset,
                        assignment = assignment,
                        zoneId = zoneId,
                    )
                }
            }

            if (resolved != null) {
                resolvedShiftByDate[date] = resolved
            } else if (assignment != null && assignment.hasSecondaryTag) {
                secondaryOnlyByDate[date] = SecondaryTagBadge(
                    name = assignment.secondaryTagName ?: assignment.secondaryTagCode.orEmpty(),
                    shortCode = assignment.secondaryTagCode ?: assignment.secondaryTagName?.take(3)?.uppercase().orEmpty(),
                    colorArgb = assignment.secondaryTagColorArgb ?: 0xFFE65100L,
                )
            }

            // Remaining ordinary events sorted: all-day first, then chronological
            remainingEventsByDate[date] = dayEvents
                .filter { it.eventId !in globalConsumedEventIds }
                .distinctBy { it.eventId }
                .sortedWith(compareByDescending<CalendarEvent> { it.isAllDay }.thenBy { it.startMillis })
        }

        return dates.associateWith { date ->
            val prevShift = resolvedShiftByDate[date.minusDays(1)]
            val spillover = prevShift?.takeIf { !it.isAllDay && it.isOvernight }
            DaySchedule(
                date = date,
                primaryShift = resolvedShiftByDate[date],
                overnightSpilloverFromPreviousDay = spillover,
                secondaryTagOnly = secondaryOnlyByDate[date],
                events = remainingEventsByDate[date].orEmpty(),
            )
        }
    }

    private fun resolveLocalAssignment(
        assignment: ShiftAssignment,
        presetsById: Map<Long, ShiftPreset>,
    ): ResolvedShift? {
        val preset = assignment.presetId?.let { presetsById[it] }
        return when {
            preset != null -> ResolvedShift(
                date = assignment.date,
                title = assignment.customName?.takeIf { it.isNotBlank() } ?: preset.name,
                shortCode = assignment.customShortCode?.takeIf { it.isNotBlank() } ?: preset.shortCode,
                colorArgb = assignment.customColorArgb ?: preset.colorArgb,
                startMinute = assignment.customStartMinute ?: preset.startMinute,
                endMinute = assignment.customEndMinute ?: preset.endMinute,
                isAllDay = if (assignment.customStartMinute != null) assignment.customIsAllDay else preset.isAllDay,
                isOvernight = if (assignment.customStartMinute != null) assignment.customIsOvernight else preset.isOvernight,
                presetId = preset.id,
                isCustom = false,
                isAutoMatchedFromCalendar = false,
                providerEventId = assignment.providerEventId,
                secondaryTagName = assignment.secondaryTagName,
                secondaryTagCode = assignment.secondaryTagCode,
                secondaryTagColorArgb = assignment.secondaryTagColorArgb,
                notes = assignment.notes,
                reminderEnabled = assignment.reminderEnabled ?: preset.reminderEnabled,
                reminderMinutesBefore = assignment.reminderMinutesBefore ?: preset.reminderMinutesBefore,
            )

            !assignment.customName.isNullOrBlank() -> ResolvedShift(
                date = assignment.date,
                title = assignment.customName,
                shortCode = assignment.customShortCode?.takeIf { it.isNotBlank() }
                    ?: assignment.customName.take(3).uppercase(),
                colorArgb = assignment.customColorArgb ?: 0xFF4A90E2L,
                startMinute = assignment.customStartMinute ?: (9 * 60),
                endMinute = assignment.customEndMinute ?: (17 * 60),
                isAllDay = assignment.customIsAllDay,
                isOvernight = assignment.customIsOvernight,
                presetId = null,
                isCustom = true,
                isAutoMatchedFromCalendar = false,
                providerEventId = assignment.providerEventId,
                secondaryTagName = assignment.secondaryTagName,
                secondaryTagCode = assignment.secondaryTagCode,
                secondaryTagColorArgb = assignment.secondaryTagColorArgb,
                notes = assignment.notes,
                reminderEnabled = assignment.reminderEnabled ?: false,
                reminderMinutesBefore = assignment.reminderMinutesBefore ?: 60,
            )

            else -> null
        }
    }

    private fun buildAutoMatchedShift(
        date: LocalDate,
        event: CalendarEvent,
        preset: ShiftPreset,
        assignment: ShiftAssignment?,
        zoneId: ZoneId,
    ): ResolvedShift {
        val startMinute: Int
        val endMinute: Int
        val isOvernight: Boolean
        if (event.isAllDay) {
            startMinute = preset.startMinute
            endMinute = preset.endMinute
            isOvernight = preset.isOvernight
        } else {
            val zStart = Instant.ofEpochMilli(event.startMillis).atZone(zoneId)
            val zEnd = Instant.ofEpochMilli(event.endMillis).atZone(zoneId)
            startMinute = zStart.hour * 60 + zStart.minute
            endMinute = zEnd.hour * 60 + zEnd.minute
            isOvernight = zEnd.toLocalDate().isAfter(zStart.toLocalDate()) && (endMinute > 0 || zEnd.toLocalDate().isAfter(zStart.toLocalDate().plusDays(1)))
        }
        return ResolvedShift(
            date = date,
            title = event.title.ifBlank { preset.name },
            shortCode = preset.shortCode,
            colorArgb = preset.colorArgb,
            startMinute = startMinute,
            endMinute = endMinute,
            isAllDay = event.isAllDay,
            isOvernight = isOvernight,
            presetId = preset.id,
            isCustom = false,
            isAutoMatchedFromCalendar = true,
            providerEventId = event.eventId,
            secondaryTagName = assignment?.secondaryTagName,
            secondaryTagCode = assignment?.secondaryTagCode,
            secondaryTagColorArgb = assignment?.secondaryTagColorArgb,
            notes = assignment?.notes?.ifBlank { event.description } ?: event.description,
            reminderEnabled = assignment?.reminderEnabled ?: preset.reminderEnabled,
            reminderMinutesBefore = assignment?.reminderMinutesBefore ?: preset.reminderMinutesBefore,
        )
    }

    fun eventStartDate(event: CalendarEvent, zoneId: ZoneId): LocalDate {
        return if (event.isAllDay) {
            Instant.ofEpochMilli(event.startMillis).atZone(ZoneOffset.UTC).toLocalDate()
        } else {
            Instant.ofEpochMilli(event.startMillis).atZone(zoneId).toLocalDate()
        }
    }

    fun coveredDates(event: CalendarEvent, zoneId: ZoneId): List<LocalDate> {
        val startDate: LocalDate
        val endDateExclusiveOrInclusive: LocalDate
        if (event.isAllDay) {
            startDate = Instant.ofEpochMilli(event.startMillis).atZone(ZoneOffset.UTC).toLocalDate()
            val rawEnd = Instant.ofEpochMilli((event.endMillis - 1L).coerceAtLeast(event.startMillis))
                .atZone(ZoneOffset.UTC)
                .toLocalDate()
            endDateExclusiveOrInclusive = if (rawEnd.isBefore(startDate)) startDate else rawEnd
        } else {
            startDate = Instant.ofEpochMilli(event.startMillis).atZone(zoneId).toLocalDate()
            val adjustedEndMillis = if (event.endMillis > event.startMillis) event.endMillis - 1L else event.startMillis
            val rawEnd = Instant.ofEpochMilli(adjustedEndMillis).atZone(zoneId).toLocalDate()
            endDateExclusiveOrInclusive = if (rawEnd.isBefore(startDate)) startDate else rawEnd
        }

        val result = mutableListOf<LocalDate>()
        var cur = startDate
        var safety = 0
        while (!cur.isAfter(endDateExclusiveOrInclusive) && safety < 62) {
            result.add(cur)
            cur = cur.plusDays(1)
            safety++
        }
        return result
    }

    private fun normalize(text: String): String =
        text.trim().lowercase().replace(Regex("\\s+"), " ")
}
