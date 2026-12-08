package com.legendclub.barberia.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch

@Composable
@OptIn(FlowPreview::class)
fun SupabaseTableChangeListener(
    channelName: String,
    tables: Set<String>,
    onChanged: () -> Unit,
) {
    val callback = rememberUpdatedState(onChanged)
    LaunchedEffect(channelName, tables) {
        if (tables.isEmpty()) return@LaunchedEffect
        val supabase = SupabaseClientProvider.client
        val channel = supabase.channel(channelName)
        coroutineScope {
            val invalidations = MutableSharedFlow<Unit>(extraBufferCapacity = 32)
            val collectors = tables.map { table ->
                launch {
                    channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                        this.table = table
                    }.collect { invalidations.tryEmit(Unit) }
                }
            }
            val debounceCollector = launch {
                invalidations.debounce(450).collect { callback.value.invoke() }
            }
            try {
                channel.subscribe(blockUntilSubscribed = true)
                awaitCancellation()
            } catch (reason: CancellationException) {
                throw reason
            } catch (_: Exception) {
                // Keep the cached screen usable when Realtime is not connected.
            } finally {
                debounceCollector.cancelAndJoin()
                collectors.forEach { it.cancelAndJoin() }
                runCatching { supabase.realtime.removeChannel(channel) }
            }
        }
    }
}
