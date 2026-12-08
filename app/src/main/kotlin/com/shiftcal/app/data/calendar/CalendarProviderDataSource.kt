package com.shiftcal.app.data.calendar

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.shiftcal.app.domain.model.CalendarEvent
import com.shiftcal.app.domain.model.DeviceCalendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import java.util.TimeZone

/**
 * Wraps Android's built-in [CalendarContract] (Calendar Provider) for offline-first, two-way
 * sync with all Google Calendar accounts signed into the device.
 */
class CalendarProviderDataSource(private val context: Context) {

    fun hasReadPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun hasWritePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /**
     * Emits whenever external apps or Google Calendar sync adapter modify calendar data.
     */
    fun observeCalendarChanges(): Flow<Unit> = callbackFlow {
        trySend(Unit)
        if (!hasReadPermission()) {
            awaitClose { }
            return@callbackFlow
        }
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        runCatching {
            context.contentResolver.registerContentObserver(
                CalendarContract.Events.CONTENT_URI,
                true,
                observer,
            )
            context.contentResolver.registerContentObserver(
                CalendarContract.Calendars.CONTENT_URI,
                true,
                observer,
            )
        }
        awaitClose {
            runCatching { context.contentResolver.unregisterContentObserver(observer) }
        }
    }

    suspend fun getDeviceCalendars(): List<DeviceCalendar> = withContext(Dispatchers.IO) {
        if (!hasReadPermission()) return@withContext emptyList()

        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.ACCOUNT_TYPE,
            CalendarContract.Calendars.CALENDAR_COLOR,
            CalendarContract.Calendars.IS_PRIMARY,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
            CalendarContract.Calendars.VISIBLE,
        )

        val calendars = mutableListOf<DeviceCalendar>()
        runCatching {
            context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                projection,
                "${CalendarContract.Calendars.DELETED} = 0",
                null,
                "${CalendarContract.Calendars.IS_PRIMARY} DESC, ${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME} ASC",
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars._ID)
                val nameIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)
                val accountIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_NAME)
                val typeIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_TYPE)
                val colorIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_COLOR)
                val primaryIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.IS_PRIMARY)
                val accessIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL)

                while (cursor.moveToNext()) {
                    val access = cursor.getInt(accessIdx)
                    val colorInt = cursor.getInt(colorIdx)
                    calendars.add(
                        DeviceCalendar(
                            id = cursor.getLong(idIdx),
                            displayName = cursor.getString(nameIdx) ?: "Calendar",
                            accountName = cursor.getString(accountIdx) ?: "",
                            accountType = cursor.getString(typeIdx) ?: "",
                            colorArgb = (colorInt.toLong() and 0xFFFFFFFFL).let {
                                if (it == 0L) 0xFF1A73E8L else (it or 0xFF000000L)
                            },
                            isPrimary = cursor.getInt(primaryIdx) == 1,
                            canWrite = access >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR,
                        ),
                    )
                }
            }
        }
        calendars
    }

    suspend fun getEventsInRange(
        startMillis: Long,
        endMillis: Long,
        visibleCalendarIds: Set<Long>?,
    ): List<CalendarEvent> = withContext(Dispatchers.IO) {
        if (!hasReadPermission()) return@withContext emptyList()

        val calendarsById = getDeviceCalendars().associateBy { it.id }

        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.CALENDAR_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.DESCRIPTION,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.DISPLAY_COLOR,
            CalendarContract.Instances.CALENDAR_COLOR,
        )

        val uriBuilder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(uriBuilder, startMillis)
        ContentUris.appendId(uriBuilder, endMillis)

        val events = mutableListOf<CalendarEvent>()
        runCatching {
            context.contentResolver.query(
                uriBuilder.build(),
                projection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC",
            )?.use { cursor ->
                val eventIdIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_ID)
                val calIdIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.CALENDAR_ID)
                val titleIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
                val descIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.DESCRIPTION)
                val locIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_LOCATION)
                val beginIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
                val endIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.END)
                val allDayIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.ALL_DAY)
                val displayColorIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.DISPLAY_COLOR)
                val calColorIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.CALENDAR_COLOR)

                while (cursor.moveToNext()) {
                    val calId = cursor.getLong(calIdIdx)
                    if (visibleCalendarIds != null && calId !in visibleCalendarIds) continue

                    val cal = calendarsById[calId]
                    val rawColor = if (!cursor.isNull(displayColorIdx) && cursor.getInt(displayColorIdx) != 0) {
                        cursor.getInt(displayColorIdx)
                    } else {
                        cursor.getInt(calColorIdx)
                    }
                    val colorArgb = if (rawColor == 0) {
                        cal?.colorArgb ?: 0xFF1A73E8L
                    } else {
                        (rawColor.toLong() and 0xFFFFFFFFL) or 0xFF000000L
                    }

                    events.add(
                        CalendarEvent(
                            eventId = cursor.getLong(eventIdIdx),
                            calendarId = calId,
                            calendarName = cal?.displayName ?: "Calendar",
                            accountName = cal?.accountName ?: "",
                            title = cursor.getString(titleIdx) ?: "(No title)",
                            description = cursor.getString(descIdx) ?: "",
                            location = cursor.getString(locIdx) ?: "",
                            startMillis = cursor.getLong(beginIdx),
                            endMillis = cursor.getLong(endIdx),
                            isAllDay = cursor.getInt(allDayIdx) == 1,
                            colorArgb = colorArgb,
                        ),
                    )
                }
            }
        }
        events
    }

    suspend fun upsertEvent(
        existingEventId: Long?,
        calendarId: Long,
        title: String,
        description: String,
        location: String,
        startMillis: Long,
        endMillis: Long,
        isAllDay: Boolean,
        reminderMinutes: Int? = null,
    ): Long? = withContext(Dispatchers.IO) {
        if (!hasWritePermission()) return@withContext null

        val timeZoneId = if (isAllDay) "UTC" else TimeZone.getDefault().id
        val values = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, calendarId)
            put(CalendarContract.Events.TITLE, title)
            put(CalendarContract.Events.DESCRIPTION, description)
            put(CalendarContract.Events.EVENT_LOCATION, location)
            put(CalendarContract.Events.DTSTART, startMillis)
            put(CalendarContract.Events.DTEND, endMillis)
            put(CalendarContract.Events.ALL_DAY, if (isAllDay) 1 else 0)
            put(CalendarContract.Events.EVENT_TIMEZONE, timeZoneId)
        }

        val resolvedId = runCatching {
            if (existingEventId != null) {
                val updateUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, existingEventId)
                val updated = context.contentResolver.update(updateUri, values, null, null)
                if (updated > 0) {
                    existingEventId
                } else {
                    context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)?.lastPathSegment?.toLongOrNull()
                }
            } else {
                context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)?.lastPathSegment?.toLongOrNull()
            }
        }.getOrNull()

        if (resolvedId != null && reminderMinutes != null && reminderMinutes >= 0) {
            runCatching {
                context.contentResolver.delete(
                    CalendarContract.Reminders.CONTENT_URI,
                    "${CalendarContract.Reminders.EVENT_ID} = ?",
                    arrayOf(resolvedId.toString()),
                )
                val remValues = ContentValues().apply {
                    put(CalendarContract.Reminders.EVENT_ID, resolvedId)
                    put(CalendarContract.Reminders.MINUTES, reminderMinutes)
                    put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
                }
                context.contentResolver.insert(CalendarContract.Reminders.CONTENT_URI, remValues)
            }
        }

        resolvedId
    }

    suspend fun deleteEvent(eventId: Long): Boolean = withContext(Dispatchers.IO) {
        if (!hasWritePermission()) return@withContext false
        runCatching {
            val deleteUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
            context.contentResolver.delete(deleteUri, null, null) > 0
        }.getOrDefault(false)
    }
}
