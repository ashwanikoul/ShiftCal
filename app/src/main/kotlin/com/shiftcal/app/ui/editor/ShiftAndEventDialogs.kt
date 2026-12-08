package com.shiftcal.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shiftcal.app.domain.model.CalendarEvent
import com.shiftcal.app.domain.model.DeviceCalendar
import com.shiftcal.app.domain.model.SecondaryTag
import com.shiftcal.app.domain.model.ShiftPreset
import com.shiftcal.app.domain.model.ShiftScheduleMerger
import com.shiftcal.app.domain.model.ShiftTimeUtils
import com.shiftcal.app.ui.theme.ShiftPalette
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShiftPresetEditorDialog(
    initialPreset: ShiftPreset? = null,
    onDismiss: () -> Unit,
    onSave: (ShiftPreset) -> Unit,
) {
    var name by remember { mutableStateOf(initialPreset?.name ?: "") }
    var shortCode by remember { mutableStateOf(initialPreset?.shortCode ?: "") }
    var shortCodeManuallyEdited by remember { mutableStateOf(initialPreset != null) }
    var colorArgb by remember { mutableLongStateOf(initialPreset?.colorArgb ?: ShiftPalette.options.first().argb) }
    var startMinute by remember { mutableIntStateOf(initialPreset?.startMinute ?: 7 * 60) }
    var endMinute by remember { mutableIntStateOf(initialPreset?.endMinute ?: 15 * 60) }
    var isAllDay by remember { mutableStateOf(initialPreset?.isAllDay ?: false) }
    var isOvernight by remember { mutableStateOf(initialPreset?.isOvernight ?: false) }
    var reminderEnabled by remember { mutableStateOf(initialPreset?.reminderEnabled ?: false) }
    var reminderMinutes by remember { mutableIntStateOf(initialPreset?.reminderMinutesBefore ?: 60) }
    var syncToCalendar by remember { mutableStateOf(initialPreset?.syncToCalendar ?: true) }
    var keywordsText by remember { mutableStateOf(initialPreset?.matchKeywords?.joinToString(", ") ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialPreset == null) "New Shift Preset" else "Edit Shift Preset") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        if (!shortCodeManuallyEdited) {
                            shortCode = it.trim().take(3).uppercase()
                        }
                    },
                    label = { Text("Shift Name") },
                    placeholder = { Text("e.g. Early, Night, Day Off") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = shortCode,
                    onValueChange = {
                        shortCodeManuallyEdited = true
                        shortCode = it.take(4).uppercase()
                    },
                    label = { Text("Badge Code (2–4 chars)") },
                    placeholder = { Text("e.g. DAY, NGT, OFF") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text("Cell Tint Color", style = MaterialTheme.typography.labelLarge)
                ColorSwatchGrid(
                    selectedArgb = colorArgb,
                    options = ShiftPalette.options.map { it.argb },
                    onSelect = { colorArgb = it },
                )

                ToggleRow(
                    title = "All-day (no specific hours)",
                    subtitle = "Great for Days Off or Annual Leave",
                    checked = isAllDay,
                    onCheckedChange = { isAllDay = it },
                )

                if (!isAllDay) {
                    TimeStepperRow(
                        label = "Start",
                        minuteOfDay = startMinute,
                        onChange = { next ->
                            startMinute = next
                            if (endMinute <= next) isOvernight = true
                        },
                    )
                    TimeStepperRow(
                        label = "End",
                        minuteOfDay = endMinute,
                        onChange = { next ->
                            endMinute = next
                            isOvernight = next <= startMinute
                        },
                    )
                    ToggleRow(
                        title = "Overnight shift (ends next morning)",
                        subtitle = ShiftTimeUtils.formatTimeRange(startMinute, endMinute, false, isOvernight),
                        checked = isOvernight,
                        onCheckedChange = { isOvernight = it },
                    )
                }

                ToggleRow(
                    title = "Smart shift reminder",
                    subtitle = if (reminderEnabled) "Alert $reminderMinutes min before shift" else "No notification",
                    checked = reminderEnabled,
                    onCheckedChange = { reminderEnabled = it },
                )

                if (reminderEnabled) {
                    val offsets = listOf(15, 30, 60, 90, 120, 720)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        offsets.forEach { mins ->
                            FilterChip(
                                selected = reminderMinutes == mins,
                                onClick = { reminderMinutes = mins },
                                label = {
                                    Text(if (mins >= 60 && mins % 60 == 0) "${mins / 60}h" else "${mins}m")
                                },
                            )
                        }
                    }
                }

                ToggleRow(
                    title = "Sync to Google Calendar",
                    subtitle = "Writes shifts to your chosen Google Calendar",
                    checked = syncToCalendar,
                    onCheckedChange = { syncToCalendar = it },
                )

                OutlinedTextField(
                    value = keywordsText,
                    onValueChange = { keywordsText = it },
                    label = { Text("Auto-match Keywords") },
                    placeholder = { Text("Optional, e.g. Night Duty, N-Shift") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    val finalCode = shortCode.ifBlank { name.trim().take(3).uppercase() }
                    val keywords = keywordsText.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    onSave(
                        ShiftPreset(
                            id = initialPreset?.id ?: 0L,
                            name = name.trim(),
                            shortCode = finalCode,
                            colorArgb = colorArgb,
                            startMinute = startMinute,
                            endMinute = endMinute,
                            isAllDay = isAllDay,
                            isOvernight = !isAllDay && isOvernight,
                            reminderEnabled = reminderEnabled,
                            reminderMinutesBefore = reminderMinutes,
                            syncToCalendar = syncToCalendar,
                            matchKeywords = keywords,
                            sortOrder = initialPreset?.sortOrder ?: 0,
                        ),
                    )
                },
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun CustomShiftDialog(
    date: LocalDate,
    onDismiss: () -> Unit,
    onSave: (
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
    ) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var shortCode by remember { mutableStateOf("") }
    var shortCodeManuallyEdited by remember { mutableStateOf(false) }
    var colorArgb by remember { mutableLongStateOf(ShiftPalette.options[3].argb) }
    var startMinute by remember { mutableIntStateOf(8 * 60) }
    var endMinute by remember { mutableIntStateOf(16 * 60) }
    var isAllDay by remember { mutableStateOf(false) }
    var isOvernight by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }
    var syncToCalendar by remember { mutableStateOf(true) }
    var reminderEnabled by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom Shift · ${date.dayOfMonth} ${date.month.name.take(3)}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        if (!shortCodeManuallyEdited) shortCode = it.trim().take(3).uppercase()
                    },
                    label = { Text("Shift Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = shortCode,
                    onValueChange = {
                        shortCodeManuallyEdited = true
                        shortCode = it.take(4).uppercase()
                    },
                    label = { Text("Short Code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                ColorSwatchGrid(
                    selectedArgb = colorArgb,
                    options = ShiftPalette.options.map { it.argb },
                    onSelect = { colorArgb = it },
                )
                ToggleRow("All-day", null, isAllDay) { isAllDay = it }
                if (!isAllDay) {
                    TimeStepperRow("Start", startMinute) {
                        startMinute = it
                        if (endMinute <= it) isOvernight = true
                    }
                    TimeStepperRow("End", endMinute) {
                        endMinute = it
                        isOvernight = it <= startMinute
                    }
                    ToggleRow("Overnight", ShiftTimeUtils.formatTimeRange(startMinute, endMinute, false, isOvernight), isOvernight) {
                        isOvernight = it
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                ToggleRow("Sync to Google Calendar", null, syncToCalendar) { syncToCalendar = it }
                ToggleRow("Reminder (60 min before)", null, reminderEnabled) { reminderEnabled = it }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(
                        name.trim(),
                        shortCode.ifBlank { name.trim().take(3).uppercase() },
                        colorArgb,
                        startMinute,
                        endMinute,
                        isAllDay,
                        !isAllDay && isOvernight,
                        notes.trim(),
                        syncToCalendar,
                        reminderEnabled,
                        60,
                    )
                },
            ) {
                Text("Save Shift")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun SecondaryTagDialog(
    onDismiss: () -> Unit,
    onSave: (SecondaryTag) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var shortCode by remember { mutableStateOf("") }
    var shortCodeManuallyEdited by remember { mutableStateOf(false) }
    var colorArgb by remember { mutableLongStateOf(ShiftPalette.secondaryTagColors.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Secondary Tag") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        if (!shortCodeManuallyEdited) shortCode = it.trim().take(2).uppercase()
                    },
                    label = { Text("Tag Name") },
                    placeholder = { Text("e.g. On-Call, Overtime") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = shortCode,
                    onValueChange = {
                        shortCodeManuallyEdited = true
                        shortCode = it.take(3).uppercase()
                    },
                    label = { Text("Badge (2–3 chars)") },
                    placeholder = { Text("e.g. OC, OT") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                ColorSwatchGrid(
                    selectedArgb = colorArgb,
                    options = ShiftPalette.secondaryTagColors,
                    onSelect = { colorArgb = it },
                )
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(
                        SecondaryTag(
                            name = name.trim(),
                            shortCode = shortCode.ifBlank { name.trim().take(2).uppercase() },
                            colorArgb = colorArgb,
                        ),
                    )
                },
            ) { Text("Save Tag") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EventEditorDialog(
    date: LocalDate,
    existingEvent: CalendarEvent?,
    writableCalendars: List<DeviceCalendar>,
    onDismiss: () -> Unit,
    onDelete: ((Long) -> Unit)? = null,
    onSave: (
        existingEventId: Long?,
        calendarId: Long,
        title: String,
        description: String,
        location: String,
        startMillis: Long,
        endMillis: Long,
        isAllDay: Boolean,
        reminderMinutes: Int?,
    ) -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val effectiveDate = remember(existingEvent, date) {
        existingEvent?.let { ShiftScheduleMerger.eventStartDate(it, zone) } ?: date
    }
    val dateLabel = effectiveDate.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()))
    val initStartMinute = existingEvent?.takeIf { !it.isAllDay }?.let {
        val z = Instant.ofEpochMilli(it.startMillis).atZone(zone)
        z.hour * 60 + z.minute
    } ?: (10 * 60)
    val initEndMinute = existingEvent?.takeIf { !it.isAllDay }?.let {
        val z = Instant.ofEpochMilli(it.endMillis).atZone(zone)
        z.hour * 60 + z.minute
    } ?: (11 * 60)

    var title by remember { mutableStateOf(existingEvent?.title ?: "") }
    var location by remember { mutableStateOf(existingEvent?.location ?: "") }
    var description by remember { mutableStateOf(existingEvent?.description ?: "") }
    var isAllDay by remember { mutableStateOf(existingEvent?.isAllDay ?: false) }
    var startMinute by remember { mutableIntStateOf(initStartMinute) }
    var endMinute by remember { mutableIntStateOf(initEndMinute) }
    var reminderMinutes by remember { mutableStateOf<Int?>(existingEvent?.reminderMinutes ?: 15) }
    var selectedCalId by remember {
        mutableLongStateOf(
            existingEvent?.calendarId
                ?: writableCalendars.firstOrNull { it.isPrimary }?.id
                ?: writableCalendars.firstOrNull()?.id
                ?: -1L,
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (existingEvent == null) "New Event · $dateLabel" else "Edit Event · $dateLabel",
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (writableCalendars.isEmpty()) {
                    Text(
                        text = "No writable Google Calendars found on this device. Make sure Calendar permission is granted and a Google account is signed in.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else {
                    Text("Calendar", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        writableCalendars.forEach { cal ->
                            FilterChip(
                                selected = cal.id == selectedCalId,
                                onClick = { selectedCalId = cal.id },
                                label = { Text(cal.displayName, maxLines = 1) },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(ShiftPalette.colorFromArgb(cal.colorArgb)),
                                    )
                                },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Event Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                ToggleRow("All-day event", null, isAllDay) { isAllDay = it }
                if (!isAllDay) {
                    TimeStepperRow("Start", startMinute) { next ->
                        startMinute = next
                        if (endMinute <= next) endMinute = (next + 60).coerceAtMost(23 * 60 + 45)
                    }
                    TimeStepperRow("End", endMinute) { next ->
                        endMinute = next.coerceAtLeast(startMinute + 15)
                    }
                }
                Text("Reminder", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val options = listOf<Pair<String, Int?>>(
                        "Off" to null,
                        "10m" to 10,
                        "15m" to 15,
                        "30m" to 30,
                        "1h" to 60,
                    )
                    options.forEach { (label, mins) ->
                        FilterChip(
                            selected = reminderMinutes == mins,
                            onClick = { reminderMinutes = mins },
                            label = { Text(label) },
                        )
                    }
                }
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("Location") },
                    placeholder = { Text("Optional") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Notes") },
                    placeholder = { Text("Optional") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank() && selectedCalId > 0L,
                onClick = {
                    val (startMs, endMs) = if (isAllDay) {
                        effectiveDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() to
                            effectiveDate.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                    } else {
                        val sTime = LocalTime.of((startMinute / 60).coerceIn(0, 23), (startMinute % 60).coerceIn(0, 59))
                        val eTime = LocalTime.of((endMinute / 60).coerceIn(0, 23), (endMinute % 60).coerceIn(0, 59))
                        effectiveDate.atTime(sTime).atZone(zone).toInstant().toEpochMilli() to
                            effectiveDate.atTime(eTime).atZone(zone).toInstant().toEpochMilli()
                    }
                    onSave(
                        existingEvent?.eventId,
                        selectedCalId,
                        title.trim(),
                        description.trim(),
                        location.trim(),
                        startMs,
                        endMs,
                        isAllDay,
                        reminderMinutes,
                    )
                },
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (existingEvent != null && onDelete != null) {
                    TextButton(onClick = { onDelete(existingEvent.eventId) }) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
private fun ColorSwatchGrid(
    selectedArgb: Long,
    options: List<Long>,
    onSelect: (Long) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { argb ->
            val color = ShiftPalette.colorFromArgb(argb)
            val isSelected = argb == selectedArgb
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(
                        width = if (isSelected) 2.5.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                        shape = CircleShape,
                    )
                    .clickable { onSelect(argb) },
                contentAlignment = Alignment.Center,
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Selected",
                        tint = ShiftPalette.readableOnColor(color),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TimeStepperRow(
    label: String,
    minuteOfDay: Int,
    onChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TimeStepButton("-1h") { onChange(((minuteOfDay - 60) + 1440) % 1440) }
            TimeStepButton("-15m") { onChange(((minuteOfDay - 15) + 1440) % 1440) }
            Text(
                text = ShiftTimeUtils.formatMinute(minuteOfDay),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
            TimeStepButton("+15m") { onChange((minuteOfDay + 15) % 1440) }
            TimeStepButton("+1h") { onChange((minuteOfDay + 60) % 1440) }
        }
    }
}

@Composable
private fun TimeStepButton(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 5.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
