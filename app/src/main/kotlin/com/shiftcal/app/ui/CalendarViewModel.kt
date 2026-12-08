package com.shiftcal.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.shiftcal.app.data.repository.ScheduleRepository
import com.shiftcal.app.domain.model.AppPreferences
import com.shiftcal.app.domain.model.CalendarViewMode
import com.shiftcal.app.domain.model.DaySchedule
import com.shiftcal.app.domain.model.DeviceCalendar
import com.shiftcal.app.domain.model.PaintBrush
import com.shiftcal.app.domain.model.PaintUndoEntry
import com.shiftcal.app.domain.model.SecondaryTag
import com.shiftcal.app.domain.model.ShiftPreset
import com.shiftcal.app.domain.model.ShiftTimeUtils
import com.shiftcal.app.domain.model.ThemeMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

data class CalendarUiState(
    val displayedMonth: YearMonth = YearMonth.now(),
    val selectedDate: LocalDate = LocalDate.now(),
    val viewMode: CalendarViewMode = CalendarViewMode.MONTH,
    val preferences: AppPreferences = AppPreferences(),
    val presets: List<ShiftPreset> = emptyList(),
    val secondaryTags: List<SecondaryTag> = emptyList(),
    val deviceCalendars: List<DeviceCalendar> = emptyList(),
    val schedules: Map<LocalDate, DaySchedule> = emptyMap(),
    val isPaintMode: Boolean = false,
    val activeBrush: PaintBrush? = null,
    val undoStack: List<PaintUndoEntry> = emptyList(),
    val hasCalendarPermission: Boolean = false,
    val isDaySheetOpen: Boolean = false,
    val snackbarMessage: String? = null,
) {
    val monthGridDates: List<LocalDate>
        get() = ShiftTimeUtils.monthGridDates(displayedMonth, preferences.weekStartDay)

    val weekDates: List<LocalDate>
        get() = ShiftTimeUtils.weekDates(selectedDate, preferences.weekStartDay)

    val selectedDaySchedule: DaySchedule
        get() = schedules[selectedDate] ?: DaySchedule(date = selectedDate)
}

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModel(
    private val repository: ScheduleRepository,
) : ViewModel() {

    private val displayedMonth = MutableStateFlow(YearMonth.now())
    private val selectedDate = MutableStateFlow(LocalDate.now())
    private val viewMode = MutableStateFlow(CalendarViewMode.MONTH)
    private val isPaintMode = MutableStateFlow(false)
    private val activeBrush = MutableStateFlow<PaintBrush?>(null)
    private val undoStack = MutableStateFlow<List<PaintUndoEntry>>(emptyList())
    private val deviceCalendars = MutableStateFlow<List<DeviceCalendar>>(emptyList())
    private val hasCalendarPermission = MutableStateFlow(repository.hasCalendarReadPermission())
    private val isDaySheetOpen = MutableStateFlow(false)
    private val snackbarMessage = MutableStateFlow<String?>(null)

    private val visibleDatesFlow = combine(
        displayedMonth,
        selectedDate,
        viewMode,
        repository.preferences,
    ) { month, selDate, mode, prefs ->
        when (mode) {
            CalendarViewMode.MONTH -> ShiftTimeUtils.monthGridDates(month, prefs.weekStartDay)
            CalendarViewMode.WEEK -> ShiftTimeUtils.weekDates(selDate, prefs.weekStartDay)
            CalendarViewMode.DAY -> listOf(selDate)
        }
    }

    private val schedulesFlow = visibleDatesFlow.flatMapLatest { dates ->
        repository.observeSchedulesForDates(dates)
    }

    private val coreDataFlow = combine(
        repository.preferences,
        repository.presets,
        repository.secondaryTags,
        deviceCalendars,
        schedulesFlow,
    ) { prefs, presets, tags, calendars, schedules ->
        CoreData(prefs, presets, tags, calendars, schedules)
    }

    private val navFlow = combine(
        displayedMonth,
        selectedDate,
        viewMode,
        isPaintMode,
        activeBrush,
    ) { month, date, mode, paint, brush ->
        NavState(month, date, mode, paint, brush)
    }

    private val transientFlow = combine(
        undoStack,
        hasCalendarPermission,
        isDaySheetOpen,
        snackbarMessage,
    ) { undo, hasPerm, sheetOpen, snack ->
        TransientState(undo, hasPerm, sheetOpen, snack)
    }

    val uiState: StateFlow<CalendarUiState> = combine(
        navFlow,
        coreDataFlow,
        transientFlow,
    ) { nav, core, transient ->
        val resolvedBrush = when (val b = nav.brush) {
            is PaintBrush.PresetBrush -> {
                val latest = core.presets.firstOrNull { it.id == b.preset.id }
                latest?.let { PaintBrush.PresetBrush(it) } ?: core.presets.firstOrNull()?.let { PaintBrush.PresetBrush(it) }
            }
            null -> core.presets.firstOrNull()?.let { PaintBrush.PresetBrush(it) }
            else -> b
        }
        CalendarUiState(
            displayedMonth = nav.month,
            selectedDate = nav.date,
            viewMode = nav.mode,
            preferences = core.prefs,
            presets = core.presets,
            secondaryTags = core.tags,
            deviceCalendars = core.calendars,
            schedules = core.schedules,
            isPaintMode = nav.paint,
            activeBrush = resolvedBrush,
            undoStack = transient.undo,
            hasCalendarPermission = transient.hasPerm,
            isDaySheetOpen = transient.sheetOpen,
            snackbarMessage = transient.snack,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CalendarUiState(hasCalendarPermission = repository.hasCalendarReadPermission()),
    )

    init {
        refreshCalendars()
    }

    fun onPermissionsUpdated() {
        hasCalendarPermission.value = repository.hasCalendarReadPermission()
        refreshCalendars()
        repository.onPermissionsChanged()
    }

    fun refreshCalendars() {
        viewModelScope.launch {
            hasCalendarPermission.value = repository.hasCalendarReadPermission()
            deviceCalendars.value = repository.getDeviceCalendars()
        }
    }

    fun setViewMode(mode: CalendarViewMode) {
        viewMode.value = mode
        if (mode != CalendarViewMode.MONTH) {
            isPaintMode.value = false
        }
        if (mode == CalendarViewMode.MONTH) {
            displayedMonth.value = YearMonth.from(selectedDate.value)
        }
    }

    fun previousPeriod() {
        when (viewMode.value) {
            CalendarViewMode.MONTH -> displayedMonth.value = displayedMonth.value.minusMonths(1)
            CalendarViewMode.WEEK -> {
                selectedDate.value = selectedDate.value.minusWeeks(1)
                displayedMonth.value = YearMonth.from(selectedDate.value)
            }
            CalendarViewMode.DAY -> {
                selectedDate.value = selectedDate.value.minusDays(1)
                displayedMonth.value = YearMonth.from(selectedDate.value)
            }
        }
    }

    fun nextPeriod() {
        when (viewMode.value) {
            CalendarViewMode.MONTH -> displayedMonth.value = displayedMonth.value.plusMonths(1)
            CalendarViewMode.WEEK -> {
                selectedDate.value = selectedDate.value.plusWeeks(1)
                displayedMonth.value = YearMonth.from(selectedDate.value)
            }
            CalendarViewMode.DAY -> {
                selectedDate.value = selectedDate.value.plusDays(1)
                displayedMonth.value = YearMonth.from(selectedDate.value)
            }
        }
    }

    fun jumpToToday() {
        val today = LocalDate.now()
        selectedDate.value = today
        displayedMonth.value = YearMonth.from(today)
    }

    fun selectDate(date: LocalDate, openSheet: Boolean = false) {
        selectedDate.value = date
        displayedMonth.value = YearMonth.from(date)
        if (openSheet) {
            isDaySheetOpen.value = true
        }
    }

    fun closeDaySheet() {
        isDaySheetOpen.value = false
    }

    fun togglePaintMode() {
        val next = !isPaintMode.value
        isPaintMode.value = next
        if (next) {
            viewMode.value = CalendarViewMode.MONTH
            isDaySheetOpen.value = false
            if (activeBrush.value == null) {
                uiState.value.presets.firstOrNull()?.let {
                    activeBrush.value = PaintBrush.PresetBrush(it)
                }
            }
        } else {
            undoStack.value = emptyList()
        }
    }

    fun selectBrush(brush: PaintBrush) {
        activeBrush.value = brush
    }

    fun onDateTappedInMonth(date: LocalDate) {
        selectedDate.value = date
        if (isPaintMode.value) {
            applyActiveBrushToDate(date)
        } else {
            isDaySheetOpen.value = true
        }
    }

    private fun applyActiveBrushToDate(date: LocalDate) {
        val brush = uiState.value.activeBrush
        if (brush == null) {
            snackbarMessage.value = "Create a shift preset first to start painting"
            return
        }
        viewModelScope.launch {
            val undoEntry = when (brush) {
                is PaintBrush.PresetBrush -> repository.assignPresetToDate(date, brush.preset)
                is PaintBrush.SecondaryTagBrush -> repository.assignSecondaryTagToDate(
                    date = date,
                    tagName = brush.name,
                    shortCode = brush.shortCode,
                    colorArgb = brush.colorArgb,
                )
                PaintBrush.ClearShiftBrush -> {
                    val existing = uiState.value.schedules[date]?.primaryShift
                    repository.clearShiftOnDate(
                        date = date,
                        autoMatchedProviderEventId = existing?.takeIf { it.isAutoMatchedFromCalendar }?.providerEventId,
                    )
                }
                PaintBrush.ClearTagBrush -> repository.clearSecondaryTagOnDate(date)
            }
            undoStack.value = (undoStack.value + undoEntry).takeLast(30)
        }
    }

    fun undoLastPaint() {
        val currentStack = undoStack.value
        if (currentStack.isEmpty()) return
        val last = currentStack.last()
        undoStack.value = currentStack.dropLast(1)
        viewModelScope.launch {
            repository.restoreUndoEntry(last)
        }
    }

    fun assignPresetToDate(date: LocalDate, preset: ShiftPreset) {
        viewModelScope.launch {
            repository.assignPresetToDate(date, preset)
        }
    }

    fun assignCustomShiftToDate(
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
    ) {
        viewModelScope.launch {
            repository.assignCustomShiftToDate(
                date = date,
                name = name,
                shortCode = shortCode,
                colorArgb = colorArgb,
                startMinute = startMinute,
                endMinute = endMinute,
                isAllDay = isAllDay,
                isOvernight = isOvernight,
                notes = notes,
                syncToCalendar = syncToCalendar,
                reminderEnabled = reminderEnabled,
                reminderMinutesBefore = reminderMinutesBefore,
            )
            snackbarMessage.value = "Saved custom shift for ${date.dayOfMonth} ${date.month.name.take(3)}"
        }
    }

    fun assignSecondaryTag(date: LocalDate, tagName: String, shortCode: String, colorArgb: Long) {
        viewModelScope.launch {
            repository.assignSecondaryTagToDate(date, tagName, shortCode, colorArgb)
        }
    }

    fun clearSecondaryTag(date: LocalDate) {
        viewModelScope.launch {
            repository.clearSecondaryTagOnDate(date)
        }
    }

    fun clearShift(date: LocalDate) {
        viewModelScope.launch {
            val existing = uiState.value.schedules[date]?.primaryShift
            repository.clearShiftOnDate(
                date = date,
                autoMatchedProviderEventId = existing?.takeIf { it.isAutoMatchedFromCalendar }?.providerEventId,
            )
        }
    }

    fun updateNotes(date: LocalDate, notes: String) {
        viewModelScope.launch {
            repository.updateNotesForDate(date, notes)
        }
    }

    fun savePreset(preset: ShiftPreset) {
        viewModelScope.launch {
            val savedId = repository.savePreset(preset)
            if (isPaintMode.value) {
                val effective = if (preset.id == 0L) preset.copy(id = savedId) else preset
                activeBrush.value = PaintBrush.PresetBrush(effective)
            }
            snackbarMessage.value = "Saved shift preset \"${preset.name}\""
        }
    }

    fun deletePreset(presetId: Long) {
        viewModelScope.launch {
            repository.deletePreset(presetId)
            val cur = activeBrush.value
            if (cur is PaintBrush.PresetBrush && cur.preset.id == presetId) {
                activeBrush.value = null
            }
        }
    }

    fun saveSecondaryTag(tag: SecondaryTag) {
        viewModelScope.launch {
            repository.saveSecondaryTag(tag)
        }
    }

    fun deleteSecondaryTag(tag: SecondaryTag) {
        viewModelScope.launch {
            repository.deleteSecondaryTag(tag)
        }
    }

    fun saveCalendarEvent(
        existingEventId: Long?,
        calendarId: Long,
        title: String,
        description: String,
        location: String,
        startMillis: Long,
        endMillis: Long,
        isAllDay: Boolean,
        reminderMinutes: Int?,
    ) {
        viewModelScope.launch {
            val id = repository.saveCalendarEvent(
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
            snackbarMessage.value = if (id != null) {
                if (existingEventId == null) "Event added to calendar" else "Event updated"
            } else {
                "Could not save event — check calendar write permission"
            }
        }
    }

    fun deleteCalendarEvent(eventId: Long) {
        viewModelScope.launch {
            val ok = repository.deleteCalendarEvent(eventId)
            snackbarMessage.value = if (ok) "Event deleted" else "Could not delete event"
        }
    }

    // Settings
    fun setWeekStartDay(day: DayOfWeek) {
        viewModelScope.launch { repository.setWeekStartDay(day) }
    }

    fun toggleCalendarVisibility(calendarId: Long) {
        viewModelScope.launch {
            val allIds = deviceCalendars.value.map { it.id }.toSet()
            val currentVisible = uiState.value.preferences.visibleCalendarIds ?: allIds
            val next = if (calendarId in currentVisible) currentVisible - calendarId else currentVisible + calendarId
            repository.setVisibleCalendarIds(next)
        }
    }

    fun setTargetSyncCalendarId(calendarId: Long?) {
        viewModelScope.launch { repository.setTargetSyncCalendarId(calendarId) }
    }

    fun setAutoMatchCalendarEvents(enabled: Boolean) {
        viewModelScope.launch { repository.setAutoMatchCalendarEvents(enabled) }
    }

    fun setUseDynamicColor(enabled: Boolean) {
        viewModelScope.launch { repository.setUseDynamicColor(enabled) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun dismissOnboarding() {
        viewModelScope.launch { repository.setOnboardingDismissed(true) }
    }

    fun clearSnackbar() {
        snackbarMessage.value = null
    }

    private data class CoreData(
        val prefs: AppPreferences,
        val presets: List<ShiftPreset>,
        val tags: List<SecondaryTag>,
        val calendars: List<DeviceCalendar>,
        val schedules: Map<LocalDate, DaySchedule>,
    )

    private data class NavState(
        val month: YearMonth,
        val date: LocalDate,
        val mode: CalendarViewMode,
        val paint: Boolean,
        val brush: PaintBrush?,
    )

    private data class TransientState(
        val undo: List<PaintUndoEntry>,
        val hasPerm: Boolean,
        val sheetOpen: Boolean,
        val snack: String?,
    )

    class Factory(private val repository: ScheduleRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CalendarViewModel(repository) as T
        }
    }
}
