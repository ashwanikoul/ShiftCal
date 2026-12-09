package com.shiftcal.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shiftcal.app.domain.model.CalendarEvent
import com.shiftcal.app.domain.model.CalendarViewMode
import com.shiftcal.app.domain.model.ShiftPreset
import com.shiftcal.app.ui.editor.CustomShiftDialog
import com.shiftcal.app.ui.editor.EventEditorDialog
import com.shiftcal.app.ui.editor.SecondaryTagDialog
import com.shiftcal.app.ui.editor.ShiftPresetEditorDialog
import com.shiftcal.app.ui.month.DayDetailSheet
import com.shiftcal.app.ui.month.MonthGridView
import com.shiftcal.app.ui.month.ShiftPaintBar
import com.shiftcal.app.ui.onboarding.BlankStartSetupBanner
import com.shiftcal.app.ui.settings.SettingsScreen
import com.shiftcal.app.ui.theme.ShiftCalTheme
import com.shiftcal.app.ui.timeline.DayTimelineView
import com.shiftcal.app.ui.timeline.WeekTimelineView
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShiftCalApp(
    viewModel: CalendarViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showSettings by remember { mutableStateOf(false) }
    var editingPreset by remember { mutableStateOf<ShiftPreset?>(null) }
    var showNewPresetDialog by remember { mutableStateOf(false) }
    var showCustomShiftDialog by remember { mutableStateOf(false) }
    var showNewTagDialog by remember { mutableStateOf(false) }
    var editingEvent by remember { mutableStateOf<CalendarEvent?>(null) }
    var showNewEventDialog by remember { mutableStateOf(false) }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.onPermissionsUpdated()
    }

    val requestCalendarPermissions: () -> Unit = {
        val perms = buildList {
            add(Manifest.permission.READ_CALENDAR)
            add(Manifest.permission.WRITE_CALENDAR)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        permissionsLauncher.launch(perms)
    }

    LaunchedEffect(state.snackbarMessage) {
        state.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    ShiftCalTheme(
        themeMode = state.preferences.themeMode,
        dynamicColor = state.preferences.useDynamicColor,
    ) {
        if (showSettings) {
            SettingsScreen(
                preferences = state.preferences,
                presets = state.presets,
                secondaryTags = state.secondaryTags,
                deviceCalendars = state.deviceCalendars,
                hasCalendarPermission = state.hasCalendarPermission,
                onBack = { showSettings = false },
                onAddPreset = { showNewPresetDialog = true },
                onEditPreset = { editingPreset = it },
                onDeletePreset = { viewModel.deletePreset(it) },
                onAddSecondaryTag = { showNewTagDialog = true },
                onDeleteSecondaryTag = { viewModel.deleteSecondaryTag(it) },
                onWeekStartDayChange = { viewModel.setWeekStartDay(it) },
                onToggleCalendarVisibility = { viewModel.toggleCalendarVisibility(it) },
                onTargetSyncCalendarChange = { viewModel.setTargetSyncCalendarId(it) },
                onAutoMatchToggle = { viewModel.setAutoMatchCalendarEvents(it) },
                onThemeModeChange = { viewModel.setThemeMode(it) },
                onDynamicColorToggle = { viewModel.setUseDynamicColor(it) },
                onRequestCalendarPermission = requestCalendarPermissions,
            )
        } else {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    val today = LocalDate.now()
                    val todayDayText = today.format(DateTimeFormatter.ofPattern("EEEE", Locale.getDefault()))
                    val todayDateText = today.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()))
                    TopAppBar(
                        title = {
                            Surface(
                                onClick = { viewModel.jumpToToday() },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f),
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = todayDayText,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = "·",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = todayDateText,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                    )
                                }
                            }
                        },
                        actions = {
                            FilledIconToggleButton(
                                checked = state.isPaintMode,
                                onCheckedChange = { viewModel.togglePaintMode() },
                            ) {
                                Icon(Icons.Default.Brush, contentDescription = "Tap-to-paint shifts")
                            }
                            IconButton(onClick = { showSettings = true }) {
                                Icon(Icons.Default.Settings, contentDescription = "Settings")
                            }
                        },
                    )
                },
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    // iOS-style Segmented View Mode Switcher (Month | Week | Day)
                    val modes = CalendarViewMode.entries
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        modes.forEach { mode ->
                            val isSelected = state.viewMode == mode
                            Surface(
                                color = if (isSelected) MaterialTheme.colorScheme.surfaceContainerLowest else Color.Transparent,
                                shadowElevation = if (isSelected) 1.dp else 0.dp,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { viewModel.setViewMode(mode) },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 7.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = when (mode) {
                                            CalendarViewMode.MONTH -> "Month"
                                            CalendarViewMode.WEEK -> "Week"
                                            CalendarViewMode.DAY -> "Day"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                            }
                        }
                    }

                    // Blank-start setup banner when user hasn't created presets or synced calendar yet
                    if (!state.isPaintMode && !state.preferences.onboardingDismissed && (state.presets.isEmpty() || !state.hasCalendarPermission)) {
                        BlankStartSetupBanner(
                            hasPresets = state.presets.isNotEmpty(),
                            hasCalendarPermission = state.hasCalendarPermission,
                            onCreateFirstPreset = { showNewPresetDialog = true },
                            onConnectGoogleCalendar = requestCalendarPermissions,
                            onDismiss = { viewModel.dismissOnboarding() },
                        )
                    }

                    // Active Calendar View
                    val periodTitleText = when (state.viewMode) {
                        CalendarViewMode.MONTH -> state.displayedMonth.format(
                            DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()),
                        )
                        CalendarViewMode.WEEK -> {
                            val week = state.weekDates
                            val fmt = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
                            "${week.first().format(fmt)} – ${week.last().format(fmt)}"
                        }
                        CalendarViewMode.DAY -> state.selectedDate.format(
                            DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault()),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                        val periodSwipeModifier = Modifier.calendarPeriodSwipe(
                            onSwipeLeftNext = { viewModel.nextPeriod() },
                            onSwipeRightPrevious = { viewModel.previousPeriod() },
                        )

                        when (state.viewMode) {
                            CalendarViewMode.MONTH -> {
                                MonthGridView(
                                    displayedMonth = state.displayedMonth,
                                    weekStartDay = state.preferences.weekStartDay,
                                    selectedDate = state.selectedDate,
                                    schedules = state.schedules,
                                    isPaintMode = state.isPaintMode,
                                    onDateClick = { viewModel.onDateTappedInMonth(it) },
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(periodSwipeModifier),
                                )
                            }

                            CalendarViewMode.WEEK -> {
                                WeekTimelineView(
                                    weekDates = state.weekDates,
                                    selectedDate = state.selectedDate,
                                    schedules = state.schedules,
                                    onDayHeaderClick = { date -> viewModel.selectDate(date, openSheet = true) },
                                    onEventClick = { ev -> editingEvent = ev },
                                    modifier = periodSwipeModifier,
                                )
                            }

                            CalendarViewMode.DAY -> {
                                DayTimelineView(
                                    date = state.selectedDate,
                                    schedule = state.selectedDaySchedule,
                                    onEditShiftClick = { viewModel.selectDate(state.selectedDate, openSheet = true) },
                                    onAddEventClick = { showNewEventDialog = true },
                                    onEventClick = { ev -> editingEvent = ev },
                                    modifier = periodSwipeModifier,
                                )
                            }
                        }
                    }

                    // Bottom Month / Week / Day Navigation Bar
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = { viewModel.previousPeriod() },
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                        contentDescription = "Previous",
                                    )
                                }
                                Text(
                                    text = periodTitleText,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                                IconButton(
                                    onClick = { viewModel.nextPeriod() },
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = "Next",
                                    )
                                }
                            }
                        }
                    }

                    // Tap-to-paint bottom bar (shown in Month Paint Mode)
                    if (state.viewMode == CalendarViewMode.MONTH) {
                        ShiftPaintBar(
                            visible = state.isPaintMode,
                            presets = state.presets,
                            secondaryTags = state.secondaryTags,
                            activeBrush = state.activeBrush,
                            undoCount = state.undoStack.size,
                            onSelectBrush = { viewModel.selectBrush(it) },
                            onNewPresetClick = { showNewPresetDialog = true },
                            onNewTagClick = { showNewTagDialog = true },
                            onUndoClick = { viewModel.undoLastPaint() },
                            onDoneClick = { viewModel.togglePaintMode() },
                        )
                    }
                }
            }
        }

        // Expandable Day Detail Bottom Sheet
        if (state.isDaySheetOpen && !showSettings) {
            DayDetailSheet(
                schedule = state.selectedDaySchedule,
                presets = state.presets,
                secondaryTags = state.secondaryTags,
                hasCalendarPermission = state.hasCalendarPermission,
                onDismiss = { viewModel.closeDaySheet() },
                onAssignPreset = { preset -> viewModel.assignPresetToDate(state.selectedDate, preset) },
                onOpenCustomShift = { showCustomShiftDialog = true },
                onClearShift = { viewModel.clearShift(state.selectedDate) },
                onAssignTag = { name, code, color ->
                    viewModel.assignSecondaryTag(state.selectedDate, name, code, color)
                },
                onClearTag = { viewModel.clearSecondaryTag(state.selectedDate) },
                onNewPresetClick = { showNewPresetDialog = true },
                onNewTagClick = { showNewTagDialog = true },
                onAddEventClick = { showNewEventDialog = true },
                onEditEventClick = { ev -> editingEvent = ev },
                onDeleteEventClick = { ev -> viewModel.deleteCalendarEvent(ev.eventId) },
                onRequestCalendarPermission = requestCalendarPermissions,
            )
        }

        // Dialogs
        if (showNewPresetDialog || editingPreset != null) {
            ShiftPresetEditorDialog(
                initialPreset = editingPreset,
                onDismiss = {
                    showNewPresetDialog = false
                    editingPreset = null
                },
                onSave = { preset ->
                    viewModel.savePreset(preset)
                    showNewPresetDialog = false
                    editingPreset = null
                },
            )
        }

        if (showCustomShiftDialog) {
            CustomShiftDialog(
                date = state.selectedDate,
                onDismiss = { showCustomShiftDialog = false },
                onSave = { name, code, color, startMin, endMin, allDay, overnight, notes, sync, remEnabled, remMins ->
                    viewModel.assignCustomShiftToDate(
                        date = state.selectedDate,
                        name = name,
                        shortCode = code,
                        colorArgb = color,
                        startMinute = startMin,
                        endMinute = endMin,
                        isAllDay = allDay,
                        isOvernight = overnight,
                        notes = notes,
                        syncToCalendar = sync,
                        reminderEnabled = remEnabled,
                        reminderMinutesBefore = remMins,
                    )
                    showCustomShiftDialog = false
                },
            )
        }

        if (showNewTagDialog) {
            SecondaryTagDialog(
                onDismiss = { showNewTagDialog = false },
                onSave = { tag ->
                    viewModel.saveSecondaryTag(tag)
                    showNewTagDialog = false
                },
            )
        }

        if (showNewEventDialog || editingEvent != null) {
            EventEditorDialog(
                date = state.selectedDate,
                existingEvent = editingEvent,
                writableCalendars = state.deviceCalendars.filter { it.canWrite },
                onDismiss = {
                    showNewEventDialog = false
                    editingEvent = null
                },
                onDelete = { eventId ->
                    viewModel.deleteCalendarEvent(eventId)
                    showNewEventDialog = false
                    editingEvent = null
                },
                onSave = { eventId, calId, title, desc, loc, startMs, endMs, allDay, remMins ->
                    viewModel.saveCalendarEvent(
                        existingEventId = eventId,
                        calendarId = calId,
                        title = title,
                        description = desc,
                        location = loc,
                        startMillis = startMs,
                        endMillis = endMs,
                        isAllDay = allDay,
                        reminderMinutes = remMins,
                    )
                    showNewEventDialog = false
                    editingEvent = null
                },
            )
        }
    }
}

private fun Modifier.calendarPeriodSwipe(
    onSwipeLeftNext: () -> Unit,
    onSwipeRightPrevious: () -> Unit,
): Modifier = composed {
    val currentLeft by rememberUpdatedState(onSwipeLeftNext)
    val currentRight by rememberUpdatedState(onSwipeRightPrevious)
    pointerInput(Unit) {
        val thresholdPx = 64.dp.toPx()
        var totalDragX = 0f
        detectHorizontalDragGestures(
            onDragStart = { totalDragX = 0f },
            onHorizontalDrag = { _, dragAmount ->
                totalDragX += dragAmount
            },
            onDragCancel = { totalDragX = 0f },
            onDragEnd = {
                when {
                    totalDragX <= -thresholdPx -> currentLeft()
                    totalDragX >= thresholdPx -> currentRight()
                }
                totalDragX = 0f
            },
        )
    }
}
