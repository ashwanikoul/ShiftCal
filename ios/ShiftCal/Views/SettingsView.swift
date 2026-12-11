import ShiftCalCore
import SwiftUI

struct SettingsView: View {
    @ObservedObject var store: CalendarStore
    let onAddPreset: () -> Void
    let onEditPreset: (ShiftPreset) -> Void
    let onAddTag: () -> Void

    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            Form {
                // 1. Shift Presets
                Section {
                    if store.presets.isEmpty {
                        Text("No shift presets yet. Tap Add Shift Preset to create your own (e.g. Early, Late, Night, Day Off).")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    } else {
                        ForEach(store.presets) { preset in
                            HStack(spacing: 12) {
                                Text(preset.shortCode)
                                    .font(.caption.weight(.bold))
                                    .foregroundStyle(ShiftPalette.readableOnColor(hex: preset.colorHex))
                                    .padding(.horizontal, 8)
                                    .padding(.vertical, 4)
                                    .background(RoundedRectangle(cornerRadius: 7).fill(Color(argb: preset.colorHex)))

                                VStack(alignment: .leading, spacing: 2) {
                                    Text(preset.name).font(.subheadline.weight(.semibold))
                                    Text(presetSubtitle(preset))
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                }
                                Spacer()
                                Button {
                                    onEditPreset(preset)
                                } label: {
                                    Image(systemName: "pencil").foregroundStyle(.secondary)
                                }
                                .buttonStyle(.plain)
                            }
                            .swipeActions(edge: .trailing) {
                                Button(role: .destructive) {
                                    store.deletePreset(preset.id)
                                } label: {
                                    Label("Delete", systemImage: "trash")
                                }
                            }
                        }
                    }
                    Button(action: onAddPreset) {
                        Label("Add Shift Preset", systemImage: "plus.circle.fill")
                    }
                } header: {
                    Text("Shift Presets")
                }

                // 2. Secondary Tags
                Section {
                    if store.secondaryTags.isEmpty {
                        Text("Optional extra labels you can layer on top of any shift (e.g. On-Call, Overtime).")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    } else {
                        ForEach(store.secondaryTags) { tag in
                            HStack(spacing: 10) {
                                RoundedRectangle(cornerRadius: 3)
                                    .fill(Color(argb: tag.colorHex))
                                    .frame(width: 14, height: 14)
                                Text("\(tag.shortCode) · \(tag.name)")
                                Spacer()
                                Button(role: .destructive) {
                                    store.deleteSecondaryTag(tag.id)
                                } label: {
                                    Image(systemName: "trash").foregroundStyle(.secondary)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                    Button(action: onAddTag) {
                        Label("Add Secondary Tag", systemImage: "tag.fill")
                    }
                } header: {
                    Text("Secondary Tags")
                }

                // 3. Google Calendar Sync (EventKit)
                Section {
                    if !store.hasCalendarAccess {
                        VStack(alignment: .leading, spacing: 8) {
                            Text("Calendar access not granted")
                                .font(.subheadline.weight(.semibold))
                            Text("Grant access to sync two-way with every Google Calendar account signed into your iPhone.")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                            Button("Connect Apple & Google Calendars") {
                                store.requestCalendarAndNotificationAccess()
                            }
                            .buttonStyle(.borderedProminent)
                            .controlSize(.small)
                        }
                        .padding(.vertical, 4)
                    } else {
                        Toggle(
                            "Auto-match shift events",
                            isOn: Binding(
                                get: { store.preferences.autoMatchCalendarEvents },
                                set: { store.setAutoMatch($0) }
                            )
                        )

                        let writable = store.deviceCalendars.filter(\.allowsModifications)
                        if !writable.isEmpty {
                            Picker(
                                "Target Calendar for Shifts",
                                selection: Binding(
                                    get: {
                                        store.preferences.targetSyncCalendarId
                                            ?? writable.first(where: \.isDefault)?.id
                                            ?? writable.first?.id
                                            ?? ""
                                    },
                                    set: { store.setTargetSyncCalendar($0) }
                                )
                            ) {
                                ForEach(writable) { cal in
                                    Text(cal.sourceTitle.isEmpty ? cal.title : "\(cal.title) (\(cal.sourceTitle))")
                                        .tag(cal.id)
                                }
                            }
                        }

                        ForEach(store.deviceCalendars) { cal in
                            let isVisible = store.preferences.visibleCalendarIds == nil
                                || store.preferences.visibleCalendarIds!.contains(cal.id)
                            Toggle(
                                isOn: Binding(
                                    get: { isVisible },
                                    set: { _ in store.toggleCalendarVisibility(cal.id) }
                                )
                            ) {
                                HStack(spacing: 8) {
                                    Circle().fill(Color(argb: cal.colorHex)).frame(width: 10, height: 10)
                                    VStack(alignment: .leading) {
                                        Text(cal.title).font(.subheadline)
                                        if !cal.sourceTitle.isEmpty {
                                            Text(cal.sourceTitle).font(.caption2).foregroundStyle(.secondary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } header: {
                    Text("Google Calendar Sync")
                } footer: {
                    Text("Add your Google account in iPhone Settings → Apps → Calendar → Calendar Accounts for automatic two-way offline sync.")
                }

                // 4. Display Preferences (Theme & Week Start)
                Section("Display") {
                    Picker(
                        "Theme",
                        selection: Binding(
                            get: { store.preferences.themeMode },
                            set: { store.setThemeMode($0) }
                        )
                    ) {
                        ForEach(ThemeMode.allCases, id: \.self) { mode in
                            Text(mode.displayTitle).tag(mode)
                        }
                    }
                    .pickerStyle(.segmented)

                    Picker(
                        "Week Starts On",
                        selection: Binding(
                            get: { store.preferences.weekStartDay },
                            set: { store.setWeekStartDay($0) }
                        )
                    ) {
                        Text("Monday").tag(WeekStartDay.monday)
                        Text("Sunday").tag(WeekStartDay.sunday)
                    }
                    .pickerStyle(.segmented)
                }
            }
            .navigationTitle("CalendarS Settings")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
        }
    }

    private func presetSubtitle(_ preset: ShiftPreset) -> String {
        var parts = [preset.formattedTimeRange]
        if preset.syncToCalendar { parts.append("Syncs") }
        if preset.reminderEnabled { parts.append("Alert \(preset.reminderMinutesBefore)m") }
        return parts.joined(separator: " · ")
    }
}
