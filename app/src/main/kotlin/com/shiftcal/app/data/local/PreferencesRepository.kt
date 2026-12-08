package com.shiftcal.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.shiftcal.app.domain.model.AppPreferences
import com.shiftcal.app.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek

private val Context.shiftCalDataStore: DataStore<Preferences> by preferencesDataStore(name = "shiftcal_prefs")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val WEEK_START_DAY = intPreferencesKey("week_start_day")
        val VISIBLE_CALENDAR_IDS = stringSetPreferencesKey("visible_calendar_ids")
        val HAS_CUSTOM_VISIBLE_CALENDARS = booleanPreferencesKey("has_custom_visible_calendars")
        val TARGET_SYNC_CALENDAR_ID = longPreferencesKey("target_sync_calendar_id")
        val ONBOARDING_DISMISSED = booleanPreferencesKey("onboarding_dismissed")
        val AUTO_MATCH_CALENDAR_EVENTS = booleanPreferencesKey("auto_match_calendar_events")
        val USE_DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    val preferences: Flow<AppPreferences> = context.shiftCalDataStore.data.map { prefs ->
        val weekStartValue = prefs[Keys.WEEK_START_DAY] ?: DayOfWeek.MONDAY.value
        val weekStart = runCatching { DayOfWeek.of(weekStartValue) }.getOrDefault(DayOfWeek.MONDAY)
        val hasCustomVisible = prefs[Keys.HAS_CUSTOM_VISIBLE_CALENDARS] ?: false
        val visibleIds = if (hasCustomVisible) {
            prefs[Keys.VISIBLE_CALENDAR_IDS]?.mapNotNull { it.toLongOrNull() }?.toSet() ?: emptySet()
        } else {
            null
        }
        val themeMode = prefs[Keys.THEME_MODE]
            ?.let { raw -> runCatching { ThemeMode.valueOf(raw) }.getOrNull() }
            ?: ThemeMode.SYSTEM
        AppPreferences(
            weekStartDay = weekStart,
            visibleCalendarIds = visibleIds,
            targetSyncCalendarId = prefs[Keys.TARGET_SYNC_CALENDAR_ID],
            onboardingDismissed = prefs[Keys.ONBOARDING_DISMISSED] ?: false,
            autoMatchCalendarEvents = prefs[Keys.AUTO_MATCH_CALENDAR_EVENTS] ?: true,
            useDynamicColor = prefs[Keys.USE_DYNAMIC_COLOR] ?: false,
            themeMode = themeMode,
        )
    }

    suspend fun currentPreferences(): AppPreferences = preferences.first()

    suspend fun setWeekStartDay(day: DayOfWeek) {
        context.shiftCalDataStore.edit { it[Keys.WEEK_START_DAY] = day.value }
    }

    suspend fun setVisibleCalendarIds(ids: Set<Long>) {
        context.shiftCalDataStore.edit {
            it[Keys.HAS_CUSTOM_VISIBLE_CALENDARS] = true
            it[Keys.VISIBLE_CALENDAR_IDS] = ids.map(Long::toString).toSet()
        }
    }

    suspend fun setTargetSyncCalendarId(calendarId: Long?) {
        context.shiftCalDataStore.edit {
            if (calendarId == null) {
                it.remove(Keys.TARGET_SYNC_CALENDAR_ID)
            } else {
                it[Keys.TARGET_SYNC_CALENDAR_ID] = calendarId
            }
        }
    }

    suspend fun setOnboardingDismissed(dismissed: Boolean) {
        context.shiftCalDataStore.edit { it[Keys.ONBOARDING_DISMISSED] = dismissed }
    }

    suspend fun setAutoMatchCalendarEvents(enabled: Boolean) {
        context.shiftCalDataStore.edit { it[Keys.AUTO_MATCH_CALENDAR_EVENTS] = enabled }
    }

    suspend fun setUseDynamicColor(enabled: Boolean) {
        context.shiftCalDataStore.edit { it[Keys.USE_DYNAMIC_COLOR] = enabled }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.shiftCalDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }
}
