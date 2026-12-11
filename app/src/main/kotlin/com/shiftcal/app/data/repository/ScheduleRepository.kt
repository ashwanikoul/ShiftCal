package com.shiftcal.app.data.repository

import com.shiftcal.app.data.calendar.CalendarProviderDataSource
import com.shiftcal.app.data.local.PreferencesRepository
import com.shiftcal.app.data.local.SecondaryTagEntity
import com.shiftcal.app.data.local.ShiftAssignmentEntity
import com.shiftcal.app.data.local.ShiftCalDao
import com.shiftcal.app.data.local.ShiftPresetEntity
import com.shiftcal.app.domain.model.AppPreferences
import com.shiftcal.app.domain.model.CalendarEvent
import com.shiftcal.app.domain.model.DaySchedule
import com.shiftcal.app.domain.model.DeviceCalendar
import com.shiftcal.app.domain.model.PaintUndoEntry
import com.shiftcal.app.domain.model.SecondaryTag
import com.shiftcal.app.domain.model.ShiftAssignment
import com.shiftcal.app.domain.model.ShiftPreset
import com.shiftcal.app.domain.model.ShiftScheduleMerger
import com.shiftcal.app.domain.model.ShiftTimeUtils
import com.shiftcal.app.domain.model.ThemeMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

class ScheduleRepository(
    private val dao: ShiftCalDao,
    private val preferencesRepository: PreferencesRepository,
    private val calendarProvider: CalendarProviderDataSource,
    private val onScheduleMutated: suspend () -> Unit = {},
) {
    private val manualRefreshTick = MutableStateFlow(0L)
    private val permissionRefreshTick = MutableStateFlow(0L)

    val presets: Flow<List<ShiftPreset>> = dao.observePresets().map { list -> list.map { it.toDomain() } }
    val secondaryTags: Flow<List<SecondaryTag>> = dao.observeSecondaryTags().map { list -> list.map { it.toDomain() } }
    val preferences: Flow<AppPreferences> = preferencesRepository.preferences

    fun hasCalendarReadPermission(): Boolean = calendarProvider.hasReadPermission()
    fun hasCalendarWritePermission(): Boolean = calendarProvider.hasWritePermission()

    fun triggerRefresh() {
        manualRefreshTick.value += 1L
    }

    fun onPermissionsChanged() {
        permissionRefreshTick.value += 1L
        manualRefreshTick.value += 1L
    }

    suspend fun getDeviceCalendars(): List<DeviceCalendar> = calendarProvider.getDeviceCalendars()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeSchedulesForDates(dates: List<LocalDate>): Flow<Map<LocalDate, DaySchedule>> {
        if (dates.isEmpty()) return MutableStateFlow(emptyMap())
        val minDate = dates.min().minusDays(1)
        val maxDate = dates.max()
        val zoneId = ZoneId.systemDefault()
        val startMillis = minDate.minusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endMillis = maxDate.plusDays(2).atStartOfDay(zoneId).toInstant().toEpochMilli()

        val assignmentsFlow = dao.observeAssignmentsInRange(minDate.toEpochDay(), maxDate.toEpochDay())
            .map { entities -> entities.map { it.toDomain() } }

        val liveCalendarObserver = permissionRefreshTick.flatMapLatest {
            calendarProvider.observeCalendarChanges()
        }

        val calendarTrigger = combine(
            liveCalendarObserver,
            manualRefreshTick,
        ) { _, tick -> tick }

        return combine(
            presets,
            assignmentsFlow,
            preferences,
            calendarTrigger,
        ) { presetList, assignmentList, prefs, _ ->
            val providerEvents = calendarProvider.getEventsInRange(
                startMillis = startMillis,
                endMillis = endMillis,
                visibleCalendarIds = prefs.visibleCalendarIds,
            )
            ShiftScheduleMerger.buildSchedules(
                dates = dates,
                presets = presetList,
                assignments = assignmentList,
                calendarEvents = providerEvents,
                autoMatchEnabled = prefs.autoMatchCalendarEvents,
                zoneId = zoneId,
            )
        }
    }

    suspend fun getSchedulesSnapshot(dates: List<LocalDate>): Map<LocalDate, DaySchedule> {
        if (dates.isEmpty()) return emptyMap()
        val minDate = dates.min().minusDays(1)
        val maxDate = dates.max()
        val zoneId = ZoneId.systemDefault()
        val startMillis = minDate.minusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endMillis = maxDate.plusDays(2).atStartOfDay(zoneId).toInstant().toEpochMilli()

        val presetList = dao.getAllPresets().map { it.toDomain() }
        val assignmentList = dao.getAssignmentsInRange(minDate.toEpochDay(), maxDate.toEpochDay()).map { it.toDomain() }
        val prefs = preferencesRepository.currentPreferences()
        val providerEvents = calendarProvider.getEventsInRange(
            startMillis = startMillis,
            endMillis = endMillis,
            visibleCalendarIds = prefs.visibleCalendarIds,
        )
        return ShiftScheduleMerger.buildSchedules(
            dates = dates,
            presets = presetList,
            assignments = assignmentList,
            calendarEvents = providerEvents,
            autoMatchEnabled = prefs.autoMatchCalendarEvents,
            zoneId = zoneId,
        )
    }

    suspend fun savePreset(preset: ShiftPreset): Long {
        val id = dao.upsertPreset(ShiftPresetEntity.fromDomain(preset))
        onScheduleMutated()
        return id
    }

    suspend fun deletePreset(presetId: Long) {
        dao.detachPresetFromAssignments(presetId)
        dao.deletePreset(presetId)
        onScheduleMutated()
    }

    suspend fun saveSecondaryTag(tag: SecondaryTag): Long {
        return dao.upsertSecondaryTag(SecondaryTagEntity.fromDomain(tag))
    }

    suspend fun deleteSecondaryTag(tag: SecondaryTag) {
        dao.deleteSecondaryTag(SecondaryTagEntity.fromDomain(tag))
    }

    /**
     * Stamps a saved [ShiftPreset] onto [date], optionally syncing two-way with Google Calendar.
     * Preserves any existing secondary tag and notes on that date.
     * Returns a [PaintUndoEntry] so Paint Mode can undo in one tap.
     */
    suspend fun assignPresetToDate(date: LocalDate, preset: ShiftPreset): PaintUndoEntry {
        val previous = dao.getAssignmentForDate(date.toEpochDay())?.toDomain()
        val targetCalendarId = resolveTargetSyncCalendarId()

        val syncedEventId: Long? = if (preset.syncToCalendar && targetCalendarId != null) {
            val (startMillis, endMillis) = ShiftTimeUtils.shiftInstantRange(
                date = date,
                startMinute = preset.startMinute,
                endMinute = preset.endMinute,
                isAllDay = preset.isAllDay,
                isOvernight = preset.isOvernight,
            )
            calendarProvider.upsertEvent(
                existingEventId = previous?.providerEventId,
                calendarId = targetCalendarId,
                title = preset.name,
                description = buildShiftDescription(preset.shortCode, previous?.secondaryTagName, previous?.notes.orEmpty()),
                location = "",
                startMillis = startMillis,
                endMillis = endMillis,
                isAllDay = preset.isAllDay,
                reminderMinutes = if (preset.reminderEnabled) preset.reminderMinutesBefore else null,
            )
        } else {
            // If preset has sync turned off, remove any previously synced shift event for this date
            previous?.providerEventId?.let { calendarProvider.deleteEvent(it) }
            null
        }

        val updated = ShiftAssignment(
            date = date,
            presetId = preset.id,
            secondaryTagName = previous?.secondaryTagName,
            secondaryTagCode = previous?.secondaryTagCode,
            secondaryTagColorArgb = previous?.secondaryTagColorArgb,
            notes = previous?.notes.orEmpty(),
            providerEventId = syncedEventId,
            reminderEnabled = preset.reminderEnabled,
            reminderMinutesBefore = preset.reminderMinutesBefore,
        )
        dao.upsertAssignment(ShiftAssignmentEntity.fromDomain(updated))
        triggerRefresh()
        onScheduleMutated()
        return PaintUndoEntry(date = date, previousAssignment = previous)
    }

    suspend fun assignCustomShiftToDate(
        date: LocalDate,
        name: String,
        shortCode: String,
        colorArgb: Long,
        startMinute: Int,
        endMinute: Int,
        isAllDay: Boolean,
        isOvernight: Boolean,
        notes: String,
        syncToCalendar: Boolean,
        reminderEnabled: Boolean,
        reminderMinutesBefore: Int,
    ): PaintUndoEntry {
        val previous = dao.getAssignmentForDate(date.toEpochDay())?.toDomain()
        val targetCalendarId = resolveTargetSyncCalendarId()

        val syncedEventId = if (syncToCalendar && targetCalendarId != null) {
            val (startMillis, endMillis) = ShiftTimeUtils.shiftInstantRange(
                date = date,
                startMinute = startMinute,
                endMinute = endMinute,
                isAllDay = isAllDay,
                isOvernight = isOvernight,
            )
            calendarProvider.upsertEvent(
                existingEventId = previous?.providerEventId,
                calendarId = targetCalendarId,
                title = name.trim(),
                description = buildShiftDescription(shortCode, previous?.secondaryTagName, notes),
                location = "",
                startMillis = startMillis,
                endMillis = endMillis,
                isAllDay = isAllDay,
                reminderMinutes = if (reminderEnabled) reminderMinutesBefore else null,
            )
        } else {
            previous?.providerEventId?.let { calendarProvider.deleteEvent(it) }
            null
        }

        val updated = ShiftAssignment(
            date = date,
            presetId = null,
            customName = name.trim(),
            customShortCode = shortCode.trim().take(4).uppercase().ifBlank { name.trim().take(3).uppercase() },
            customColorArgb = colorArgb,
            customStartMinute = startMinute,
            customEndMinute = endMinute,
            customIsAllDay = isAllDay,
            customIsOvernight = isOvernight,
            secondaryTagName = previous?.secondaryTagName,
            secondaryTagCode = previous?.secondaryTagCode,
            secondaryTagColorArgb = previous?.secondaryTagColorArgb,
            notes = notes,
            providerEventId = syncedEventId,
            reminderEnabled = reminderEnabled,
            reminderMinutesBefore = reminderMinutesBefore,
        )
        dao.upsertAssignment(ShiftAssignmentEntity.fromDomain(updated))
        triggerRefresh()
        onScheduleMutated()
        return PaintUndoEntry(date = date, previousAssignment = previous)
    }

    suspend fun assignSecondaryTagToDate(
        date: LocalDate,
        tagName: String,
        shortCode: String,
        colorArgb: Long,
    ): PaintUndoEntry {
        val previous = dao.getAssignmentForDate(date.toEpochDay())?.toDomain()
        val updated = (previous ?: ShiftAssignment(date = date)).copy(
            secondaryTagName = tagName.trim(),
            secondaryTagCode = shortCode.trim().take(3).uppercase(),
            secondaryTagColorArgb = colorArgb,
        )
        dao.upsertAssignment(ShiftAssignmentEntity.fromDomain(updated))
        triggerRefresh()
        onScheduleMutated()
        return PaintUndoEntry(date = date, previousAssignment = previous)
    }

    suspend fun clearSecondaryTagOnDate(date: LocalDate): PaintUndoEntry {
        val previous = dao.getAssignmentForDate(date.toEpochDay())?.toDomain()
        if (previous == null) return PaintUndoEntry(date, null)

        val cleared = previous.copy(
            secondaryTagName = null,
            secondaryTagCode = null,
            secondaryTagColorArgb = null,
        )
        if (!cleared.hasPrimaryShift && cleared.notes.isBlank()) {
            dao.deleteAssignmentForDate(date.toEpochDay())
        } else {
            dao.upsertAssignment(ShiftAssignmentEntity.fromDomain(cleared))
        }
        triggerRefresh()
        onScheduleMutated()
        return PaintUndoEntry(date = date, previousAssignment = previous)
    }

    suspend fun updateNotesForDate(date: LocalDate, notes: String) {
        val previous = dao.getAssignmentForDate(date.toEpochDay())?.toDomain()
        val updated = (previous ?: ShiftAssignment(date = date)).copy(notes = notes)
        dao.upsertAssignment(ShiftAssignmentEntity.fromDomain(updated))
        triggerRefresh()
    }

    suspend fun clearShiftOnDate(date: LocalDate, autoMatchedProviderEventId: Long? = null): PaintUndoEntry {
        val previous = dao.getAssignmentForDate(date.toEpochDay())?.toDomain()
        val providerIdToDelete = previous?.providerEventId ?: autoMatchedProviderEventId
        providerIdToDelete?.let { calendarProvider.deleteEvent(it) }

        if (previous != null && previous.hasSecondaryTag) {
            val remaining = previous.copy(
                presetId = null,
                customName = null,
                customShortCode = null,
                customColorArgb = null,
                customStartMinute = null,
                customEndMinute = null,
                customIsAllDay = false,
                customIsOvernight = false,
                providerEventId = null,
                reminderEnabled = null,
                reminderMinutesBefore = null,
            )
            dao.upsertAssignment(ShiftAssignmentEntity.fromDomain(remaining))
        } else {
            dao.deleteAssignmentForDate(date.toEpochDay())
        }
        triggerRefresh()
        onScheduleMutated()
        return PaintUndoEntry(date = date, previousAssignment = previous)
    }

    suspend fun restoreUndoEntry(entry: PaintUndoEntry) {
        val current = dao.getAssignmentForDate(entry.date.toEpochDay())?.toDomain()
        val prev = entry.previousAssignment

        if (prev == null) {
            current?.providerEventId?.let { calendarProvider.deleteEvent(it) }
            dao.deleteAssignmentForDate(entry.date.toEpochDay())
        } else {
            val targetCalId = resolveTargetSyncCalendarId()
            var eventId: Long? = null
            if (prev.presetId != null) {
                val preset = dao.getPresetById(prev.presetId)?.toDomain()
                if (preset != null && preset.syncToCalendar && targetCalId != null) {
                    val (startMillis, endMillis) = ShiftTimeUtils.shiftInstantRange(
                        date = prev.date,
                        startMinute = preset.startMinute,
                        endMinute = preset.endMinute,
                        isAllDay = preset.isAllDay,
                        isOvernight = preset.isOvernight,
                    )
                    eventId = calendarProvider.upsertEvent(
                        existingEventId = current?.providerEventId ?: prev.providerEventId,
                        calendarId = targetCalId,
                        title = preset.name,
                        description = buildShiftDescription(preset.shortCode, prev.secondaryTagName, prev.notes),
                        location = "",
                        startMillis = startMillis,
                        endMillis = endMillis,
                        isAllDay = preset.isAllDay,
                        reminderMinutes = if (preset.reminderEnabled) preset.reminderMinutesBefore else null,
                    )
                } else {
                    current?.providerEventId?.let { calendarProvider.deleteEvent(it) }
                }
            } else if (!prev.customName.isNullOrBlank() && prev.providerEventId != null && targetCalId != null) {
                val (startMillis, endMillis) = ShiftTimeUtils.shiftInstantRange(
                    date = prev.date,
                    startMinute = prev.customStartMinute ?: (9 * 60),
                    endMinute = prev.customEndMinute ?: (17 * 60),
                    isAllDay = prev.customIsAllDay,
                    isOvernight = prev.customIsOvernight,
                )
                eventId = calendarProvider.upsertEvent(
                    existingEventId = current?.providerEventId ?: prev.providerEventId,
                    calendarId = targetCalId,
                    title = prev.customName,
                    description = buildShiftDescription(
                        prev.customShortCode ?: prev.customName.take(3).uppercase(),
                        prev.secondaryTagName,
                        prev.notes,
                    ),
                    location = "",
                    startMillis = startMillis,
                    endMillis = endMillis,
                    isAllDay = prev.customIsAllDay,
                    reminderMinutes = if (prev.reminderEnabled == true) prev.reminderMinutesBefore else null,
                )
            } else {
                current?.providerEventId?.let { calendarProvider.deleteEvent(it) }
            }
            dao.upsertAssignment(ShiftAssignmentEntity.fromDomain(prev.copy(providerEventId = eventId)))
        }
        triggerRefresh()
        onScheduleMutated()
    }

    suspend fun saveCalendarEvent(
        existingEventId: Long?,
        calendarId: Long,
        title: String,
        description: String,
        location: String,
        startMillis: Long,
        endMillis: Long,
        isAllDay: Boolean,
        reminderMinutes: Int?,
    ): Long? {
        val id = calendarProvider.upsertEvent(
            existingEventId = existingEventId,
            calendarId = calendarId,
            title = title,
            description = description,
            location = location,
            startMillis = startMillis,
            endMillis = endMillis,
            isAllDay = isAllDay,
            reminderMinutes = reminderMinutes,
        )
        triggerRefresh()
        onScheduleMutated()
        return id
    }

    suspend fun deleteCalendarEvent(eventId: Long): Boolean {
        val ok = calendarProvider.deleteEvent(eventId)
        triggerRefresh()
        onScheduleMutated()
        return ok
    }

    // Preferences pass-throughs
    suspend fun setWeekStartDay(day: DayOfWeek) {
        preferencesRepository.setWeekStartDay(day)
        onScheduleMutated()
    }

    suspend fun setVisibleCalendarIds(ids: Set<Long>) {
        preferencesRepository.setVisibleCalendarIds(ids)
        triggerRefresh()
        onScheduleMutated()
    }

    suspend fun setTargetSyncCalendarId(calendarId: Long?) {
        preferencesRepository.setTargetSyncCalendarId(calendarId)
    }

    suspend fun setOnboardingDismissed(dismissed: Boolean) {
        preferencesRepository.setOnboardingDismissed(dismissed)
    }

    suspend fun setAutoMatchCalendarEvents(enabled: Boolean) {
        preferencesRepository.setAutoMatchCalendarEvents(enabled)
        triggerRefresh()
        onScheduleMutated()
    }

    suspend fun setUseDynamicColor(enabled: Boolean) {
        preferencesRepository.setUseDynamicColor(enabled)
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        preferencesRepository.setThemeMode(mode)
    }

    private suspend fun resolveTargetSyncCalendarId(): Long? {
        if (!calendarProvider.hasWritePermission()) return null
        val prefs = preferencesRepository.currentPreferences()
        val writableCalendars = calendarProvider.getDeviceCalendars().filter { it.canWrite }
        if (writableCalendars.isEmpty()) return null
        return prefs.targetSyncCalendarId?.takeIf { id -> writableCalendars.any { it.id == id } }
            ?: writableCalendars.firstOrNull { it.isPrimary }?.id
            ?: writableCalendars.first().id
    }

    private fun buildShiftDescription(shortCode: String, secondaryTag: String?, notes: String): String {
        val parts = mutableListOf<String>()
        parts.add("CalendarS [$shortCode]")
        if (!secondaryTag.isNullOrBlank()) parts.add("Tag: $secondaryTag")
        if (notes.isNotBlank()) parts.add(notes)
        return parts.joinToString("\n")
    }
}
