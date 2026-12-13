package com.legendclub.barberia.feature.support

import com.legendclub.barberia.ui.components.clubGlassContainerColor
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import com.legendclub.barberia.ui.icons.filled.Message
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legendclub.barberia.data.SupabaseClientProvider
import com.legendclub.barberia.ui.components.AppBackButton
import com.legendclub.barberia.ui.components.BarberNavigationBar
import com.legendclub.barberia.ui.components.ClientNavigationBar
import com.legendclub.barberia.ui.components.ClubBackdrop
import com.legendclub.barberia.ui.components.ClubButton
import com.legendclub.barberia.ui.components.ClubTextField
import com.legendclub.barberia.ui.components.GlassCard
import com.legendclub.barberia.ui.components.InlineNotice
import com.legendclub.barberia.ui.components.PageHeading
import com.legendclub.barberia.ui.theme.LocalClubColors
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.broadcast
import io.github.jan.supabase.realtime.broadcastFlow
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.decodeFromJsonElement
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

@Serializable
private data class SupportConversation(val id: String)

@Serializable
private data class SupportMessage(
    val id: String,
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    val body: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("read_at") val readAt: String? = null,
)

@Serializable
private data class ConversationRequest(@SerialName("target_conversation") val conversationId: String)

@Serializable
private data class SendMessageRequest(
    @SerialName("target_conversation") val conversationId: String,
    @SerialName("message_body") val body: String,
)

@Serializable
private data class TypingSignal(@SerialName("userId") val userId: String, val typing: Boolean)

@Composable
fun SupportChatScreen(role: String, onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val colors = LocalClubColors.current
    val supabase = SupabaseClientProvider.client
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val userId = supabase.auth.currentSessionOrNull()?.user?.id.orEmpty()
    var conversationId by rememberSaveable(userId) { mutableStateOf("") }
    var messages by remember(conversationId) { mutableStateOf<List<SupportMessage>>(emptyList()) }
    var draft by rememberSaveable { mutableStateOf("") }
    var loading by rememberSaveable(userId) { mutableStateOf(true) }
    var busy by rememberSaveable { mutableStateOf(false) }
    var connection by rememberSaveable { mutableStateOf("Conectando") }
    var peerTyping by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf("") }
    var sendTyping by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
    var typingJob by remember { mutableStateOf<Job?>(null) }
    val messageListState = rememberLazyListState()

    LaunchedEffect(userId) {
        loading = true
        error = ""
        try {
            check(userId.isNotBlank()) { "Inicia sesión para enviar mensajes." }
            conversationId = supabase.from("conversations").select(columns = Columns.list("id")) {
                order("updated_at", Order.DESCENDING)
                limit(1)
            }.decodeList<SupportConversation>().firstOrNull()?.id.orEmpty()
            if (conversationId.isBlank()) {
                conversationId = supabase.postgrest.rpc("get_or_create_support_conversation").decodeAs<String>()
            }
            check(conversationId.isNotBlank()) { "No se pudo abrir la conversación." }
            messages = loadSupportMessages(conversationId)
            markSupportConversationRead(conversationId)
        } catch (reason: Exception) {
            error = reason.message ?: "No se pudo abrir el chat."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(conversationId, userId) {
        if (conversationId.isBlank() || userId.isBlank()) return@LaunchedEffect
        connection = "Conectando"
        val channel = supabase.channel("mobile-conversation-$conversationId")
        val messageFlow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
            table = "messages"
            filter { eq("conversation_id", conversationId) }
        }
        val typingFlow = channel.broadcastFlow<TypingSignal>(event = "typing")
        var typingTimer: Job? = null
        val collector = scope.launch {
            messageFlow.collect { change ->
                val incoming = when (change) {
                    is PostgresAction.Insert -> runCatching {
                        kotlinx.serialization.json.Json { ignoreUnknownKeys = true }.decodeFromJsonElement<SupportMessage>(change.record)
                    }.getOrNull()
                    else -> null
                }
                runCatching { messages = loadSupportMessages(conversationId) }
                if (incoming?.senderId != null && incoming.senderId != userId) markSupportConversationRead(conversationId)
            }
        }
        val typingCollector = scope.launch {
            typingFlow.collect { signal ->
                if (signal.userId == userId) return@collect
                typingTimer?.cancel()
                peerTyping = signal.typing
                if (signal.typing) typingTimer = launch { delay(2500); peerTyping = false }
            }
        }
        try {
            channel.subscribe(blockUntilSubscribed = true)
            connection = "Conectado"
            sendTyping = { typing ->
                scope.launch {
                    runCatching { channel.broadcast(event = "typing", message = TypingSignal(userId, typing)) }
                }
            }
            kotlinx.coroutines.awaitCancellation()
        } catch (_: kotlinx.coroutines.CancellationException) {
            throw kotlinx.coroutines.CancellationException()
        } catch (_: Exception) {
            connection = "Sin conexión en tiempo real"
        } finally {
            sendTyping = null
            typingTimer?.cancel()
            collector.cancelAndJoin()
            typingCollector.cancelAndJoin()
            runCatching { supabase.realtime.removeChannel(channel) }
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) messageListState.animateScrollToItem(messages.lastIndex)
    }

    fun send() {
        val body = draft.trim()
        if (conversationId.isBlank() || body.isBlank() || busy) return
        busy = true
        error = ""
        sendTyping?.invoke(false)
        scope.launch {
            try {
                supabase.postgrest.rpc("send_chat_message", SendMessageRequest(conversationId, body))
                draft = ""
                keyboard?.hide()
                runCatching { messages = loadSupportMessages(conversationId) }
            } catch (reason: Exception) {
                error = reason.message ?: "No se pudo enviar el mensaje. Revisa tu conexión."
            } finally {
                busy = false
            }
        }
    }

    ClubBackdrop(floatingPageHeader = true) {
        Column(Modifier.fillMaxSize().imePadding()) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { AppBackButton(onBack) }
                item { PageHeading("ATENCIÓN LEGEND", "Conversación", "Escribe a nuestro equipo. Tus mensajes se sincronizan con el soporte del sitio.") }
                if (error.isNotBlank()) item { InlineNotice(error) }
                item {
                    GlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            Icon(Icons.Default.Message, null, tint = colors.accent)
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("Soporte LEGEND CLUB", color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Text(connection, color = colors.muted, fontSize = 10.sp)
                            }
                        }
                        if (loading) Text("Cargando conversación…", color = colors.muted, fontSize = 12.sp)
                        if (!loading && messages.isEmpty() && error.isBlank()) Text("Inicia la conversación. Cuéntanos cómo podemos ayudarte.", color = colors.muted, fontSize = 12.sp)
                        LazyColumn(
                            state = messageListState,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 430.dp)
                                .background(clubGlassContainerColor(colors.raised), RoundedCornerShape(14.dp)).padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(messages, key = { it.id }) { message ->
                                val mine = message.senderId == userId
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(0.88f),
                                        shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomEnd = if (mine) 4.dp else 14.dp, bottomStart = if (mine) 14.dp else 4.dp),
                                        color = Color.Transparent,
                                    ) {
                                        Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Text(if (mine) "Tú" else "LEGEND CLUB", color = colors.accent, fontSize = 9.sp, fontWeight = FontWeight.Black)
                                            Text(message.body, color = colors.text, fontSize = 13.sp, lineHeight = 19.sp)
                                            Text(
                                                formatChatTime(message.createdAt) + if (mine && message.readAt != null) " · Visto" else "",
                                                modifier = Modifier.align(Alignment.End),
                                                color = colors.muted,
                                                fontSize = 9.sp,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (peerTyping) Text("LEGEND CLUB está escribiendo…", color = colors.accent, fontSize = 10.sp)
                        if (conversationId.isNotBlank()) Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ClubTextField(
                                value = draft,
                                onValueChange = { value ->
                                    draft = value.take(2000)
                                    typingJob?.cancel()
                                    typingJob = scope.launch {
                                        if (draft.isNotBlank()) sendTyping?.invoke(true)
                                        delay(1200)
                                        sendTyping?.invoke(false)
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                placeholder = "Escribe un mensaje…",
                                singleLine = false,
                                maxLines = 4,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = { send() }),
                            )
                            IconButton(enabled = draft.isNotBlank() && !busy, onClick = ::send) {
                                if (busy) androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                else Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Enviar mensaje", tint = colors.accent)
                            }
                        }
                    }
                }
            }
            if (role == "client") ClientNavigationBar(active = "inicio", onNavigate = { key ->
                onNavigate(when (key) { "inicio" -> "client-home"; "productos" -> "client-products"; "puntos" -> "client-points"; else -> "client-profile" })
            }) else BarberNavigationBar(active = "agenda", onNavigate = { key ->
                onNavigate(when (key) { "agenda" -> "barber-home"; "perfil" -> "barber-profile"; "trabajos" -> "barber-works"; else -> "barber-balance" })
            })
        }
    }
}

private suspend fun loadSupportMessages(conversationId: String): List<SupportMessage> =
    SupabaseClientProvider.client.from("messages").select(columns = Columns.list(
        "id", "conversation_id", "sender_id", "body", "created_at", "read_at",
    )) {
        filter { eq("conversation_id", conversationId) }
        order("created_at", Order.DESCENDING)
        limit(100)
    }.decodeList<SupportMessage>().asReversed()

private suspend fun markSupportConversationRead(conversationId: String) {
    runCatching {
        SupabaseClientProvider.client.postgrest.rpc("mark_chat_conversation_read", ConversationRequest(conversationId))
    }
}

private fun formatChatTime(value: String): String = runCatching {
    DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
        .withLocale(Locale("es", "BO"))
        .withZone(ZoneId.of("America/La_Paz"))
        .format(Instant.parse(value))
}.getOrDefault(value)
