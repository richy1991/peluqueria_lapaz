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
    private val legalTermsVersionKey = stringPreferencesKey("legend-club-legal-terms-version")
    private val legalTermsAcceptedAtKey = stringPreferencesKey("legend-club-legal-terms-accepted-at")
    private val legalTermsAcceptedUserIdKey = stringPreferencesKey("legend-club-legal-terms-accepted-user-id")

    fun appearance(context: Context): Flow<String> = context.legendPreferences.data.map { preferences ->
        preferences[appearanceKey]?.takeIf { it in setOf("system", "light", "dark") } ?: "system"
    }

    suspend fun setAppearance(context: Context, appearance: String) {
        if (appearance !in setOf("system", "light", "dark")) return
        context.legendPreferences.edit { preferences -> preferences[appearanceKey] = appearance }
    }

    fun legalAcceptance(context: Context): Flow<LegalAcceptance> = context.legendPreferences.data.map { preferences ->
        LegalAcceptance(
            version = preferences[legalTermsVersionKey].orEmpty(),
            acceptedAt = preferences[legalTermsAcceptedAtKey].orEmpty(),
            userId = preferences[legalTermsAcceptedUserIdKey].orEmpty(),
        )
    }

    suspend fun acceptLegalTerms(context: Context, version: String, acceptedAt: String, userId: String = "") {
        context.legendPreferences.edit { preferences ->
            preferences[legalTermsVersionKey] = version
            preferences[legalTermsAcceptedAtKey] = acceptedAt
            preferences[legalTermsAcceptedUserIdKey] = userId
        }
    }
}

data class LegalAcceptance(
    val version: String,
    val acceptedAt: String,
    val userId: String,
)
