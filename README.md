# ShiftCal

A shift-first native Android calendar app built with **Kotlin & Jetpack Compose** (Material 3) that colors each day by your shift, stacks color-coded Google Calendar event tabs underneath, and syncs two-way through Android's built-in **Calendar Provider**.

## Features

- **Glanceable Monthly View**: Full-cell soft pastel shift fills tuned for Light & Dark themes, compact shift badges, overnight `☾` & next-morning continuation cues (`→06:00`), optional secondary tags (`OC`, `OT`, or custom), and stacked color-coded Google Calendar event tabs.
- **Tap-to-Paint Shift Mode**: Pick a saved shift preset, secondary tag, or eraser and tap dates rapidly to schedule an entire month in seconds, with multi-step Undo.
- **Per-Day Presets & Custom Ad-Hoc Shifts**: Tap any day to open the Day Detail Sheet to switch presets, attach secondary tags, create one-off custom shifts, or manage events.
- **Two-Way Google Calendar Sync & Auto-Matching**: Syncs offline-first across all Google Calendar accounts on your device via Android `CalendarContract` with live `ContentObserver` updates. Automatically matches incoming Google Calendar events to your shift presets by name or custom keywords and deduplicates them from event tabs.
- **Week & Day 24-Hour Timelines**: Shaded shift background bands (including overnight wrap-around into the next morning), foreground event blocks, and live current-time line.
- **Dynamic Day & Date App Icon**: Automatically displays today's weekday (`MON`–`SUN`) and date (`1`–`31`) on the Android launcher icon with midnight rollover.
- **Home Screen Widgets & Smart Reminders**: Two resizable Jetpack Glance widgets (**Month Grid** and **Upcoming Shifts**) plus configurable per-preset shift reminders via `AlarmManager` & `WorkManager`.
- **Light, Dark & Follow System Themes**: Switch themes in **Settings → Display** with optional Material You dynamic colors.

## Building

Requires **JDK 17** and **Android SDK 36** (`minSdk 26`, `targetSdk 36`, compatible through Android 17).

```bash
./gradlew testDebugUnitTest assembleDebug
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.
