# CalendarS (Android & iOS)

A shift-first native calendar app for **Android (Kotlin + Jetpack Compose)** and **iOS (Swift + SwiftUI + EventKit + WidgetKit)** that colors each day by your shift, stacks color-coded Google Calendar event tabs underneath, and syncs two-way offline-first.

## Features (Android & iOS)

- **Glanceable iOS-Inspired Monthly View**: Centered dates (`15sp/pt`), full-cell soft pastel shift fills tuned for Light & Dark themes, centered shift capsules with overnight `☾` & next-morning continuation cues (`→09:00`), optional secondary tags (`OC`, `OT`, or custom), stacked centered color-coded Google Calendar event pills, and an airy hairline grid.
- **One-Handed Navigation & Swipes**: Today's Day & Date pill in the top bar (tap anytime to jump to Today), `< Month Year >` navigation docked cleanly at the bottom, plus horizontal swipe gestures (swipe left → next Month/Week/Day, swipe right → previous).
- **Tap-to-Paint Shift Mode**: Pick a saved shift preset, secondary tag, or eraser and tap dates rapidly to schedule an entire month in seconds, with multi-step Undo.
- **Per-Day Presets & Custom Ad-Hoc Shifts**: Tap any day to open the Day Detail Sheet to switch presets, attach secondary tags, create one-off custom shifts, or manage events.
- **Two-Way Google Calendar Sync & Auto-Matching**:
  - **Android**: Uses Android's built-in Calendar Provider (`CalendarContract`) with live `ContentObserver` updates.
  - **iOS**: Uses Apple's **EventKit (`EKEventStore`)**, automatically syncing two-way with every Google account added in *iPhone Settings → Apps → Calendar → Calendar Accounts* (zero OAuth setup).
  - Automatically matches incoming Google Calendar events to your shift presets by name or custom keywords and deduplicates them from event tabs.
- **Week & Day 24-Hour Timelines**: Shaded shift background bands (including overnight wrap-around into the next morning), foreground event blocks, and live current-time line.
- **Home Screen Widgets & Smart Reminders**:
  - **Android**: Jetpack Glance Month Grid & Upcoming Shifts widgets, `AlarmManager` shift reminders, and a dynamic day-and-date launcher icon (`MON`–`SUN` × `1`–`31`) named **CalendarS**.
  - **iOS**: WidgetKit **CalendarS Today** (live weekday/date tile auto-updating at midnight), **CalendarS Month Grid**, and **CalendarS Upcoming** widgets plus `UNUserNotificationCenter` shift reminders.
- **Light, Dark & Follow System Themes**: Switch themes in **Settings → Display**.

---

## Building Android

Requires **JDK 17** and **Android SDK 36** (`minSdk 26`, `targetSdk 36`, compatible through Android 17):

```bash
./gradlew testDebugUnitTest assembleDebug
```

Debug APK output: `app/build/outputs/apk/debug/app-debug.apk` (or download from [Releases](https://github.com/ashwanikoul/CalendarS/releases)).

## Building iOS (`ios/`)

Requires **Xcode 16+** (iOS 17+ target) and **XcodeGen** (`brew install xcodegen`):

```bash
# Run core domain unit tests
swift test --package-path ios/ShiftCalCore

# Generate Xcode project and open in Xcode
cd ios && xcodegen generate && open CalendarS.xcodeproj
```

Select your Apple ID under **Signing & Capabilities** for both the `CalendarS` and `CalendarSWidgets` targets, then press **Run** to install onto your iPhone or Simulator.
