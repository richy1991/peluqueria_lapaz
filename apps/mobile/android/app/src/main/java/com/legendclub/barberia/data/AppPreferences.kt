package com.legendclub.barberia.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.legendPreferences by preferencesDataStore(name = "legend_club_preferences")

object AppPreferences {
    private val appearanceKey = stringPreferencesKey("legend-club-appearance")

    fun appearance(context: Context): Flow<String> = context.legendPreferences.data.map { preferences ->
        preferences[appearanceKey]?.takeIf { it in setOf("system", "light", "dark") } ?: "system"
    }

    suspend fun setAppearance(context: Context, appearance: String) {
        if (appearance !in setOf("system", "light", "dark")) return
        context.legendPreferences.edit { preferences -> preferences[appearanceKey] = appearance }
    }
}
