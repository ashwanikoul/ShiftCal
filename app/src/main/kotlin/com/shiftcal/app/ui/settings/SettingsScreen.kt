package com.shiftcal.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shiftcal.app.domain.model.AppPreferences
import com.shiftcal.app.domain.model.DeviceCalendar
import com.shiftcal.app.domain.model.SecondaryTag
import com.shiftcal.app.domain.model.ShiftPreset
import com.shiftcal.app.domain.model.ThemeMode
import com.shiftcal.app.ui.theme.ShiftPalette
import java.time.DayOfWeek

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    preferences: AppPreferences,
    presets: List<ShiftPreset>,
    secondaryTags: List<SecondaryTag>,
    deviceCalendars: List<DeviceCalendar>,
    hasCalendarPermission: Boolean,
    onBack: () -> Unit,
    onAddPreset: () -> Unit,
    onEditPreset: (ShiftPreset) -> Unit,
    onDeletePreset: (Long) -> Unit,
    onAddSecondaryTag: () -> Unit,
    onDeleteSecondaryTag: (SecondaryTag) -> Unit,
    onWeekStartDayChange: (DayOfWeek) -> Unit,
    onToggleCalendarVisibility: (Long) -> Unit,
    onTargetSyncCalendarChange: (Long?) -> Unit,
    onAutoMatchToggle: (Boolean) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorToggle: (Boolean) -> Unit,
    onRequestCalendarPermission: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("CalendarS Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // 1. Shift Presets
            SectionHeader(title = "Shift Presets", actionLabel = "Add", onAction = onAddPreset)
            if (presets.isEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "No shift presets yet. Tap Add to create your own shifts (e.g. Early, Late, Night, Day Off).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEach { preset ->
                        val color = ShiftPalette.colorFromArgb(preset.colorArgb)
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onEditPreset(preset) },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(color)
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = preset.shortCode,
                                        color = ShiftPalette.readableOnColor(color),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(preset.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = buildString {
                                            append(preset.formattedTimeRange)
                                            if (preset.syncToCalendar) append(" · Syncs")
                                            if (preset.reminderEnabled) append(" · Alert ${preset.reminderMinutesBefore}m")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { onEditPreset(preset) }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit preset", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onDeletePreset(preset.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete preset", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            // 2. Secondary Tags
            SectionHeader(title = "Secondary Tags", actionLabel = "Add Tag", onAction = onAddSecondaryTag)
            if (secondaryTags.isEmpty()) {
                Text(
                    text = "Optional extra labels you can layer on top of any shift (e.g. On-Call, Overtime).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    secondaryTags.forEach { tag ->
                        val color = ShiftPalette.colorFromArgb(tag.colorArgb)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(color),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("${tag.shortCode} · ${tag.name}", modifier = Modifier.weight(1f))
                            IconButton(onClick = { onDeleteSecondaryTag(tag) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete tag", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            // 3. Google Calendar Sync (Android Calendar Provider)
            Text("Google Calendar Sync", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (!hasCalendarPermission) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Calendar permission not granted", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Grant permission to sync two-way with every Google Calendar account on your phone.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        OutlinedButton(onClick = onRequestCalendarPermission) {
                            Text("Grant Calendar Permission")
                        }
                    }
                }
            } else {
                // Auto-match toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-match shift events", fontWeight = FontWeight.Medium)
                        Text(
                            "Automatically color days when a Google Calendar event title matches one of your shift presets.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = preferences.autoMatchCalendarEvents,
                        onCheckedChange = onAutoMatchToggle,
                    )
                }

                // Target calendar picker for writing shifts
                val writable = deviceCalendars.filter { it.canWrite }
                if (writable.isNotEmpty()) {
                    Text(
                        text = "Target Google Calendar for Stamped Shifts",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    val selectedTargetId = preferences.targetSyncCalendarId
                        ?: writable.firstOrNull { it.isPrimary }?.id
                        ?: writable.first().id

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        writable.forEach { cal ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onTargetSyncCalendarChange(cal.id) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = cal.id == selectedTargetId,
                                    onClick = { onTargetSyncCalendarChange(cal.id) },
                                )
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(ShiftPalette.colorFromArgb(cal.colorArgb)),
                                )
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(cal.displayName, style = MaterialTheme.typography.bodyMedium)
                                    if (cal.accountName.isNotBlank()) {
                                        Text(
                                            cal.accountName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Visible calendars list
                if (deviceCalendars.isNotEmpty()) {
                    Text(
                        text = "Visible Calendars",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        deviceCalendars.forEach { cal ->
                            val isVisible = preferences.visibleCalendarIds == null || cal.id in preferences.visibleCalendarIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleCalendarVisibility(cal.id) }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = isVisible,
                                    onCheckedChange = { onToggleCalendarVisibility(cal.id) },
                                )
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(ShiftPalette.colorFromArgb(cal.colorArgb)),
                                )
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(cal.displayName, style = MaterialTheme.typography.bodyMedium)
                                    if (cal.accountName.isNotBlank()) {
                                        Text(
                                            cal.accountName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            // 4. Display Preferences
            Text("Display", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Theme", fontWeight = FontWeight.Medium)
                val themeModes = ThemeMode.entries
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    themeModes.forEachIndexed { idx, mode ->
                        SegmentedButton(
                            selected = preferences.themeMode == mode,
                            onClick = { onThemeModeChange(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = themeModes.size),
                            label = {
                                Text(
                                    when (mode) {
                                        ThemeMode.SYSTEM -> "System"
                                        ThemeMode.LIGHT -> "Light"
                                        ThemeMode.DARK -> "Dark"
                                    },
                                )
                            },
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Week Starts On", fontWeight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = preferences.weekStartDay == DayOfWeek.MONDAY,
                        onClick = { onWeekStartDayChange(DayOfWeek.MONDAY) },
                        label = { Text("Monday") },
                    )
                    FilterChip(
                        selected = preferences.weekStartDay == DayOfWeek.SUNDAY,
                        onClick = { onWeekStartDayChange(DayOfWeek.SUNDAY) },
                        label = { Text("Sunday") },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Material You Dynamic Color", fontWeight = FontWeight.Medium)
                    Text(
                        "Match app chrome to your Android wallpaper palette (Android 12+)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = preferences.useDynamicColor,
                    onCheckedChange = onDynamicColorToggle,
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        FilledTonalButton(onClick = onAction) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(actionLabel)
        }
    }
}
