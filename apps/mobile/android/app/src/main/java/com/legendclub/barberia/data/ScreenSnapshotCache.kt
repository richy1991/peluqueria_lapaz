package com.legendclub.barberia.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap

private val Context.screenSnapshotStore by preferencesDataStore(name = "legend_club_screen_snapshots")

/** Small, user-scoped snapshots let screens render immediately and refresh without clearing the UI. */
object ScreenSnapshotCache {
    private val json = Json { ignoreUnknownKeys = true }
    private val memory = ConcurrentHashMap<String, String>()
    private val fetchedAt = ConcurrentHashMap<String, Long>()
    private val mutableInvalidations = MutableSharedFlow<String>(extraBufferCapacity = 64)
    private const val FRESH_FOR_MS = 90_000L

    fun key(screen: String, userId: String): String = "$screen:$userId"

    fun <T> peek(key: String, serializer: KSerializer<T>): T? =
        memory[key]?.let { raw -> runCatching { json.decodeFromString(serializer, raw) }.getOrNull() }

    suspend fun <T> read(context: Context, key: String, serializer: KSerializer<T>): T? {
        val raw = memory[key] ?: runCatching {
            context.screenSnapshotStore.data.first()[stringPreferencesKey(key)]
        }.getOrNull()?.also { memory[key] = it } ?: return null
        return runCatching { json.decodeFromString(serializer, raw) }.getOrNull()
    }

    suspend fun <T> write(context: Context, key: String, value: T, serializer: KSerializer<T>) {
        val raw = json.encodeToString(serializer, value)
        memory[key] = raw
        context.screenSnapshotStore.edit { it[stringPreferencesKey(key)] = raw }
    }

    fun needsRefresh(key: String, force: Boolean = false): Boolean =
        force || System.currentTimeMillis() - (fetchedAt[key] ?: 0L) >= FRESH_FOR_MS

    fun markRefreshed(key: String) {
        fetchedAt[key] = System.currentTimeMillis()
    }

    fun invalidate(key: String) {
        fetchedAt.remove(key)
        mutableInvalidations.tryEmit(key)
    }

    fun invalidations(key: String) = mutableInvalidations.asSharedFlow()
        .filter { it == key }
        .map { Unit }
}
