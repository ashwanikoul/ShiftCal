import ShiftCalCore
import SwiftUI

struct ShiftPresetEditorSheet: View {
    let initialPreset: ShiftPreset?
    let onSave: (ShiftPreset) -> Void

    @Environment(\.dismiss) private var dismiss

    @State private var name: String
    @State private var shortCode: String
    @State private var shortCodeManuallyEdited: Bool
    @State private var colorHex: UInt32
    @State private var startMinute: Int
    @State private var endMinute: Int
    @State private var isAllDay: Bool
    @State private var isOvernight: Bool
    @State private var reminderEnabled: Bool
    @State private var reminderMinutes: Int
    @State private var syncToCalendar: Bool
    @State private var keywordsText: String

    init(initialPreset: ShiftPreset? = nil, onSave: @escaping (ShiftPreset) -> Void) {
        self.initialPreset = initialPreset
        self.onSave = onSave
        _name = State(initialValue: initialPreset?.name ?? "")
        _shortCode = State(initialValue: initialPreset?.shortCode ?? "")
        _shortCodeManuallyEdited = State(initialValue: initialPreset != nil)
        _colorHex = State(initialValue: initialPreset?.colorHex ?? ShiftPalette.options.first!.hex)
        _startMinute = State(initialValue: initialPreset?.startMinute ?? 7 * 60)
        _endMinute = State(initialValue: initialPreset?.endMinute ?? 15 * 60)
        _isAllDay = State(initialValue: initialPreset?.isAllDay ?? false)
        _isOvernight = State(initialValue: initialPreset?.isOvernight ?? false)
        _reminderEnabled = State(initialValue: initialPreset?.reminderEnabled ?? false)
        _reminderMinutes = State(initialValue: initialPreset?.reminderMinutesBefore ?? 60)
        _syncToCalendar = State(initialValue: initialPreset?.syncToCalendar ?? true)
        _keywordsText = State(initialValue: initialPreset?.matchKeywords.joined(separator: ", ") ?? "")
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("Shift Details") {
                    TextField("Shift Name (e.g. Early, Night, Day Off)", text: $name)
                        .onChange(of: name) { _, newValue in
                            if !shortCodeManuallyEdited {
                                shortCode = String(newValue.trimmingCharacters(in: .whitespaces).prefix(3)).uppercased()
                            }
                        }
                    TextField("Badge Code (2–4 chars, e.g. DAY, NGT)", text: $shortCode)
                        .textInputAutocapitalization(.characters)
                        .onChange(of: shortCode) { _, newValue in
                            let cleaned = String(newValue.prefix(4)).uppercased()
                            if cleaned != shortCode { shortCode = cleaned }
                            if cleaned != String(name.trimmingCharacters(in: .whitespaces).prefix(3)).uppercased() {
                                shortCodeManuallyEdited = true
                            }
                        }

                    ColorSwatchPicker(options: ShiftPalette.options.map(\.hex), selectedHex: $colorHex)
                }

                Section("Schedule") {
                    Toggle("All-day (no specific hours)", isOn: $isAllDay)
                    if !isAllDay {
                        TimeStepperRow(label: "Start", minuteOfDay: $startMinute) { next in
                            if endMinute <= next { isOvernight = true }
                        }
                        TimeStepperRow(label: "End", minuteOfDay: $endMinute) { next in
                            isOvernight = next <= startMinute
                        }
                        Toggle(isOn: $isOvernight) {
                            VStack(alignment: .leading) {
                                Text("Overnight shift")
                                Text(ShiftTimeUtils.formatTimeRange(startMinute: startMinute, endMinute: endMinute, isAllDay: false, isOvernight: isOvernight))
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                        }
                    }
                }

                Section("Reminder & Sync") {
                    Toggle("Smart shift reminder", isOn: $reminderEnabled)
                    if reminderEnabled {
                        Picker("Alert before shift", selection: $reminderMinutes) {
                            Text("15 min").tag(15)
                            Text("30 min").tag(30)
                            Text("1 hour").tag(60)
                            Text("90 min").tag(90)
                            Text("2 hours").tag(120)
                            Text("12 hours").tag(720)
                        }
                    }
                    Toggle("Sync to Google Calendar", isOn: $syncToCalendar)
                    TextField("Auto-match keywords (comma-separated)", text: $keywordsText)
                }
            }
            .navigationTitle(initialPreset == nil ? "New Shift Preset" : "Edit Shift Preset")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        let trimmed = name.trimmingCharacters(in: .whitespaces)
                        let code = shortCode.trimmingCharacters(in: .whitespaces)
                        let finalCode = code.isEmpty ? String(trimmed.prefix(3)).uppercased() : String(code.prefix(4)).uppercased()
                        let keywords = keywordsText
                            .split(separator: ",")
                            .map { $0.trimmingCharacters(in: .whitespaces) }
                            .filter { !$0.isEmpty }
                        onSave(
                            ShiftPreset(
                                id: initialPreset?.id ?? UUID(),
                                name: trimmed,
                                shortCode: finalCode,
                                colorHex: colorHex,
                                startMinute: startMinute,
                                endMinute: endMinute,
                                isAllDay: isAllDay,
                                isOvernight: !isAllDay && isOvernight,
                                reminderEnabled: reminderEnabled,
                                reminderMinutesBefore: reminderMinutes,
                                syncToCalendar: syncToCalendar,
                                matchKeywords: keywords,
                                sortOrder: initialPreset?.sortOrder ?? 0
                            )
                        )
                        dismiss()
                    }
                    .disabled(name.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
        }
    }
}

struct CustomShiftSheet: View {
    let day: CalendarDay
    let onSave: (String, String, UInt32, Int, Int, Bool, Bool, String, Bool, Bool, Int) -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var name = ""
    @State private var shortCode = ""
    @State private var shortCodeManuallyEdited = false
    @State private var colorHex: UInt32 = ShiftPalette.options[3].hex
    @State private var startMinute = 8 * 60
    @State private var endMinute = 16 * 60
    @State private var isAllDay = false
    @State private var isOvernight = false
    @State private var notes = ""
    @State private var syncToCalendar = true
    @State private var reminderEnabled = false

    var body: some View {
        NavigationStack {
            Form {
                Section("Custom Shift") {
                    TextField("Shift Label", text: $name)
                        .onChange(of: name) { _, newValue in
                            if !shortCodeManuallyEdited {
                                shortCode = String(newValue.trimmingCharacters(in: .whitespaces).prefix(3)).uppercased()
                            }
                        }
                    TextField("Short Code", text: $shortCode)
                        .textInputAutocapitalization(.characters)
                        .onChange(of: shortCode) { _, newValue in
                            let cleaned = String(newValue.prefix(4)).uppercased()
                            if cleaned != shortCode { shortCode = cleaned }
                            if cleaned != String(name.trimmingCharacters(in: .whitespaces).prefix(3)).uppercased() {
                                shortCodeManuallyEdited = true
                            }
                        }
                    ColorSwatchPicker(options: ShiftPalette.options.map(\.hex), selectedHex: $colorHex)
                }

                Section("Hours") {
                    Toggle("All-day", isOn: $isAllDay)
                    if !isAllDay {
                        TimeStepperRow(label: "Start", minuteOfDay: $startMinute) { next in
                            if endMinute <= next { isOvernight = true }
                        }
                        TimeStepperRow(label: "End", minuteOfDay: $endMinute) { next in
                            isOvernight = next <= startMinute
                        }
                        Toggle("Overnight", isOn: $isOvernight)
                    }
                }

                Section("Notes & Sync") {
                    TextField("Notes (optional)", text: $notes)
                    Toggle("Sync to Google Calendar", isOn: $syncToCalendar)
                    Toggle("Reminder (60 min before)", isOn: $reminderEnabled)
                }
            }
            .navigationTitle("Custom Shift · \(day.day)/\(day.month)")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        let trimmed = name.trimmingCharacters(in: .whitespaces)
                        let code = shortCode.isEmpty ? String(trimmed.prefix(3)).uppercased() : shortCode
                        onSave(trimmed, code, colorHex, startMinute, endMinute, isAllDay, !isAllDay && isOvernight, notes.trimmingCharacters(in: .whitespaces), syncToCalendar, reminderEnabled, 60)
                        dismiss()
                    }
                    .disabled(name.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
        }
    }
}

struct SecondaryTagSheet: View {
    let onSave: (SecondaryTag) -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var name = ""
    @State private var shortCode = ""
    @State private var shortCodeManuallyEdited = false
    @State private var colorHex: UInt32 = ShiftPalette.secondaryTagColors.first!

    var body: some View {
        NavigationStack {
            Form {
                Section("Secondary Tag") {
                    TextField("Tag Name (e.g. On-Call, Overtime)", text: $name)
                        .onChange(of: name) { _, newValue in
                            if !shortCodeManuallyEdited {
                                shortCode = String(newValue.trimmingCharacters(in: .whitespaces).prefix(2)).uppercased()
                            }
                        }
                    TextField("Badge (2–3 chars, e.g. OC, OT)", text: $shortCode)
                        .textInputAutocapitalization(.characters)
                        .onChange(of: shortCode) { _, newValue in
                            let cleaned = String(newValue.prefix(3)).uppercased()
                            if cleaned != shortCode { shortCode = cleaned }
                            if cleaned != String(name.trimmingCharacters(in: .whitespaces).prefix(2)).uppercased() {
                                shortCodeManuallyEdited = true
                            }
                        }
                    ColorSwatchPicker(options: ShiftPalette.secondaryTagColors, selectedHex: $colorHex)
                }
            }
            .navigationTitle("New Secondary Tag")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        let trimmed = name.trimmingCharacters(in: .whitespaces)
                        let code = shortCode.isEmpty ? String(trimmed.prefix(2)).uppercased() : shortCode
                        onSave(SecondaryTag(name: trimmed, shortCode: code, colorHex: colorHex))
                        dismiss()
                    }
                    .disabled(name.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
        }
    }
}

struct EventEditorSheet: View {
    let day: CalendarDay
    let existingEvent: CalendarEventItem?
    let writableCalendars: [DeviceCalendarInfo]
    let onDelete: ((String) -> Void)?
    let onSave: (String?, String, String, String, String, Date, Date, Bool, Int?) -> Void

    @Environment(\.dismiss) private var dismiss

    @State private var title: String
    @State private var location: String
    @State private var notes: String
    @State private var isAllDay: Bool
    @State private var startDate: Date
    @State private var endDate: Date
    @State private var selectedCalendarId: String
    @State private var reminderMinutes: Int?

    init(
        day: CalendarDay,
        existingEvent: CalendarEventItem?,
        writableCalendars: [DeviceCalendarInfo],
        onDelete: ((String) -> Void)? = nil,
        onSave: @escaping (String?, String, String, String, String, Date, Date, Bool, Int?) -> Void
    ) {
        self.day = day
        self.existingEvent = existingEvent
        self.writableCalendars = writableCalendars
        self.onDelete = onDelete
        self.onSave = onSave

        let effectiveDay = existingEvent.map { ShiftScheduleMerger.eventStartDay($0) } ?? day
        let defaultRange = ShiftTimeUtils.shiftDateRange(
            day: effectiveDay,
            startMinute: 10 * 60,
            endMinute: 11 * 60,
            isAllDay: false,
            isOvernight: false
        )

        _title = State(initialValue: existingEvent?.title ?? "")
        _location = State(initialValue: existingEvent?.location ?? "")
        _notes = State(initialValue: existingEvent?.notes ?? "")
        _isAllDay = State(initialValue: existingEvent?.isAllDay ?? false)
        _startDate = State(initialValue: existingEvent?.startDate ?? defaultRange.start)
        _endDate = State(initialValue: existingEvent?.endDate ?? defaultRange.end)
        _selectedCalendarId = State(initialValue: existingEvent?.calendarId
            ?? writableCalendars.first(where: \.isDefault)?.id
            ?? writableCalendars.first?.id
            ?? "")
        _reminderMinutes = State(initialValue: existingEvent?.reminderMinutes ?? 15)
    }

    var body: some View {
        NavigationStack {
            Form {
                if writableCalendars.isEmpty {
                    Section {
                        Text("No writable calendars found. Grant Calendar permission and add a Google account in iPhone Settings -> Apps -> Calendar -> Calendar Accounts.")
                            .font(.caption)
                            .foregroundStyle(.red)
                    }
                } else {
                    Section("Calendar") {
                        Picker("Target Calendar", selection: $selectedCalendarId) {
                            ForEach(writableCalendars) { cal in
                                HStack {
                                    Circle().fill(Color(argb: cal.colorHex)).frame(width: 10, height: 10)
                                    Text(cal.title)
                                }
                                .tag(cal.id)
                            }
                        }
                    }
                }

                Section("Event Details") {
                    TextField("Event Title", text: $title)
                    Toggle("All-day event", isOn: $isAllDay)
                    if isAllDay {
                        DatePicker("Date", selection: $startDate, displayedComponents: .date)
                    } else {
                        DatePicker("Starts", selection: $startDate, displayedComponents: [.date, .hourAndMinute])
                            .onChange(of: startDate) { _, newStart in
                                if endDate <= newStart {
                                    endDate = newStart.addingTimeInterval(3600)
                                }
                            }
                        DatePicker("Ends", selection: $endDate, in: startDate..., displayedComponents: [.date, .hourAndMinute])
                    }
                    Picker("Reminder", selection: $reminderMinutes) {
                        Text("Off").tag(Int?.none)
                        Text("10 min").tag(Int?.some(10))
                        Text("15 min").tag(Int?.some(15))
                        Text("30 min").tag(Int?.some(30))
                        Text("1 hour").tag(Int?.some(60))
                    }
                    TextField("Location (optional)", text: $location)
                    TextField("Notes (optional)", text: $notes)
                }

                if let existing = existingEvent, let onDelete {
                    Section {
                        Button("Delete Event", role: .destructive) {
                            onDelete(existing.id)
                            dismiss()
                        }
                    }
                }
            }
            .navigationTitle(existingEvent == nil ? "New Event" : "Edit Event")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        let finalStart: Date
                        let finalEnd: Date
                        if isAllDay {
                            let d = CalendarDay(date: startDate)
                            finalStart = d.toDate()
                            finalEnd = d.addingDays(1).toDate()
                        } else {
                            finalStart = startDate
                            finalEnd = max(endDate, startDate.addingTimeInterval(900))
                        }
                        onSave(
                            existingEvent?.id,
                            selectedCalendarId,
                            title.trimmingCharacters(in: .whitespaces),
                            notes.trimmingCharacters(in: .whitespaces),
                            location.trimmingCharacters(in: .whitespaces),
                            finalStart,
                            finalEnd,
                            isAllDay,
                            reminderMinutes
                        )
                        dismiss()
                    }
                    .disabled(title.trimmingCharacters(in: .whitespaces).isEmpty || selectedCalendarId.isEmpty)
                }
            }
        }
    }
}

private struct ColorSwatchPicker: View {
    let options: [UInt32]
    @Binding var selectedHex: UInt32

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 10) {
                ForEach(options, id: \.self) { hex in
                    let isSelected = (hex == selectedHex)
                    ZStack {
                        Circle()
                            .fill(Color(argb: hex))
                            .frame(width: 32, height: 32)
                        if isSelected {
                            Circle()
                                .strokeBorder(Color.primary, lineWidth: 2.5)
                                .frame(width: 36, height: 36)
                            Image(systemName: "checkmark")
                                .font(.caption.weight(.bold))
                                .foregroundStyle(ShiftPalette.readableOnColor(hex: hex))
                        }
                    }
                    .onTapGesture { selectedHex = hex }
                }
            }
            .padding(.vertical, 4)
        }
    }
}

private struct TimeStepperRow: View {
    let label: String
    @Binding var minuteOfDay: Int
    let onAdjusted: (Int) -> Void

    var body: some View {
        HStack {
            Text(label)
            Spacer()
            HStack(spacing: 5) {
                stepBtn("-1h") { adjust(-60) }
                stepBtn("-15m") { adjust(-15) }
                Text(ShiftTimeUtils.formatMinute(minuteOfDay))
                    .font(.subheadline.monospacedDigit().weight(.bold))
                    .frame(minWidth: 48)
                stepBtn("+15m") { adjust(15) }
                stepBtn("+1h") { adjust(60) }
            }
        }
    }

    private func adjust(_ delta: Int) {
        let next = ((minuteOfDay + delta) % 1440 + 1440) % 1440
        minuteOfDay = next
        onAdjusted(next)
    }

    private func stepBtn(_ title: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .font(.caption2.weight(.semibold))
                .fixedSize()
                .padding(.horizontal, 6)
                .padding(.vertical, 5)
                .background(RoundedRectangle(cornerRadius: 6).fill(Color.secondary.opacity(0.16)))
        }
        .buttonStyle(.plain)
    }
}
