package com.fmz.droproute.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

enum class NavigationApp(val displayName: String) {
    WAZE("Waze"),
    GOOGLE_MAPS("Google Maps")
}

data class UserPreferences(
    val preferredNavApp: NavigationApp = NavigationApp.WAZE,
    val returnToStart: Boolean = false
)

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "droproute_prefs")

@Singleton
class UserPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val PREFERRED_NAV_APP = stringPreferencesKey("preferred_nav_app")
        val RETURN_TO_START = booleanPreferencesKey("return_to_start")
    }

    val userPreferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val navApp = prefs[Keys.PREFERRED_NAV_APP]?.let { name ->
            runCatching { NavigationApp.valueOf(name) }.getOrNull()
        } ?: NavigationApp.WAZE
        val returnToStart = prefs[Keys.RETURN_TO_START] ?: false
        UserPreferences(
            preferredNavApp = navApp,
            returnToStart = returnToStart
        )
    }

    suspend fun setPreferredNavApp(app: NavigationApp) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PREFERRED_NAV_APP] = app.name
        }
    }

    suspend fun setReturnToStart(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.RETURN_TO_START] = enabled
        }
    }
}
