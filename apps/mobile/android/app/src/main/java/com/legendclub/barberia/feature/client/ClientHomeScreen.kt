package com.legendclub.barberia.feature.client

import com.legendclub.barberia.ui.components.clubGlassContainerBorder
import com.legendclub.barberia.ui.components.clubGlassContainerColor
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.legendclub.barberia.ui.icons.filled.CalendarMonth
import com.legendclub.barberia.ui.icons.filled.ChevronLeft
import com.legendclub.barberia.ui.icons.filled.ChevronRight
import com.legendclub.barberia.ui.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Refresh
import com.legendclub.barberia.ui.components.LiquidGlassAlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import coil.compose.AsyncImage
import com.legendclub.barberia.R
import com.legendclub.barberia.data.formatBusinessDateTime
import com.legendclub.barberia.data.ScreenSnapshotCache
import com.legendclub.barberia.data.SupabaseClientProvider
import com.legendclub.barberia.ui.components.ClubButton
import com.legendclub.barberia.ui.components.GlassCard
import com.legendclub.barberia.ui.components.InlineNotice
import com.legendclub.barberia.ui.components.ClientNavigationBar
import com.legendclub.barberia.ui.components.ClubBrandSubtitle
import com.legendclub.barberia.ui.theme.LocalClubColors
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.util.Locale
import java.time.ZoneId

@Serializable
private data class ProfileName(@SerialName("full_name") val fullName: String? = null)

@Serializable
private data class BarberName(@SerialName("display_name") val displayName: String? = null)

@Serializable
private data class UpcomingAppointment(
    val id: String,
    @SerialName("starts_at") val startsAt: String,
    val status: String,
    @SerialName("price_snapshot") val priceSnapshot: Double = 0.0,
    @SerialName("service_name_snapshot") val serviceName: String,
    @SerialName("barber_name_snapshot") val barberNameSnapshot: String? = null,
    val barber: BarberName? = null,
)

@Serializable
private data class BusinessSettings(
    val timezone: String? = null,
    @SerialName("business_status") val businessStatus: String? = null,
    @SerialName("status_message") val statusMessage: String? = null,
)

@Serializable
private data class BusinessHour(
    val weekday: Int,
    @SerialName("opens_at") val opensAt: String,
    @SerialName("closes_at") val closesAt: String,
    @SerialName("afternoon_opens_at") val afternoonOpensAt: String? = null,
    @SerialName("afternoon_closes_at") val afternoonClosesAt: String? = null,
    val active: Boolean,
)

@Serializable
private data class WorkItem(
    val id: String,
    val title: String,
    @SerialName("image_path") val imagePath: String? = null,
)

@Serializable
private data class ClientHomeData(
    val name: String,
    val appointment: UpcomingAppointment?,
    val timezone: String,
    val businessStatus: String,
    val statusMessage: String,
    val hours: List<BusinessHour>,
    val works: List<WorkItem>,
)

/** Writes a just-created booking into the local home snapshot before the screen is shown again. */
internal suspend fun cacheClientHomeAppointment(
    context: Context,
    userId: String,
    appointmentId: String,
    startsAt: String,
    price: Double,
    serviceName: String,
    barberName: String,
) {
    val snapshotKey = ScreenSnapshotCache.key("client-home", userId)
    val cached = ScreenSnapshotCache.read(context, snapshotKey, ClientHomeData.serializer())
    if (cached != null) {
        val appointment = UpcomingAppointment(
            id = appointmentId,
            startsAt = startsAt,
            status = "confirmed",
            priceSnapshot = price,
            serviceName = serviceName,
            barberNameSnapshot = barberName,
            barber = BarberName(barberName),
        )
        ScreenSnapshotCache.write(context, snapshotKey, cached.copy(appointment = appointment), ClientHomeData.serializer())
    }
    ScreenSnapshotCache.invalidate(snapshotKey)
}

private data class ClientHomeQueries(
    val profile: ProfileName?,
    val appointment: UpcomingAppointment?,
    val settings: BusinessSettings?,
    val hours: List<BusinessHour>,
    val works: List<WorkItem>,
)

@Serializable
private data class AppointmentAction(@SerialName("target_appointment_id") val targetAppointmentId: String)

@Composable
fun ClientHomeScreen(onNavigate: (String) -> Unit) {
    val client = SupabaseClientProvider.client
    val colors = LocalClubColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val user = client.auth.currentSessionOrNull()?.user
    val userId = user?.id.orEmpty()
    val snapshotKey = remember(userId) { ScreenSnapshotCache.key("client-home", userId) }
    val listState = rememberLazyListState()
    var refreshKey by rememberSaveable { mutableIntStateOf(0) }
    var data by remember(userId) { mutableStateOf(ScreenSnapshotCache.peek(snapshotKey, ClientHomeData.serializer())) }
    var loading by rememberSaveable { mutableStateOf(true) }
    var error by rememberSaveable { mutableStateOf("") }
    var actionError by rememberSaveable { mutableStateOf("") }
    var actionMessage by rememberSaveable { mutableStateOf("") }
    var actionBusy by rememberSaveable { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<Pair<UpcomingAppointment, String>?>(null) }

    LaunchedEffect(userId, refreshKey) {
        error = ""
        if (userId.isBlank()) {
            error = "Inicia sesión para ver tu cuenta."
            loading = false
            return@LaunchedEffect
        }
        if (data == null) {
            data = ScreenSnapshotCache.read(context, snapshotKey, ClientHomeData.serializer())
        }
        if (!ScreenSnapshotCache.needsRefresh(snapshotKey, force = refreshKey > 0)) {
            loading = false
            return@LaunchedEffect
        }
        loading = data == null
        try {
            val supabase = SupabaseClientProvider.client
            val queries = coroutineScope {
                val profileRequest = async {
                    supabase.from("profiles").select(columns = Columns.list("full_name")) {
                        filter { eq("id", userId) }
                    }.decodeList<ProfileName>().firstOrNull()
                }
                val appointmentRequest = async {
                    supabase.from("appointments").select(columns = Columns.raw(
                        "id,starts_at,status,price_snapshot,service_name_snapshot,barber_name_snapshot,barber:barber_profiles!appointments_barber_id_fkey(display_name)",
                    )) {
                        filter {
                            eq("client_id", userId)
                            gte("starts_at", Instant.now().toString())
                            isIn("status", listOf("requested", "confirmed", "in_progress", "pending_payment", "pending_client_confirmation", "needs_reschedule"))
                        }
                        order("starts_at", Order.ASCENDING)
                        limit(1)
                    }.decodeList<UpcomingAppointment>().firstOrNull()
                }
                val settingsRequest = async {
                    supabase.from("business_settings").select(columns = Columns.list("timezone", "business_status", "status_message")) {
                        filter { eq("id", true) }
                    }.decodeList<BusinessSettings>().firstOrNull()
                }
                val hoursRequest = async {
                    supabase.from("business_hours").select(columns = Columns.list(
                        "weekday", "opens_at", "closes_at", "afternoon_opens_at", "afternoon_closes_at", "active",
                    )) { order("weekday", Order.ASCENDING) }.decodeList<BusinessHour>()
                }
                val worksRequest = async {
                    supabase.from("gallery_posts").select(columns = Columns.list("id", "title", "image_path")) {
                        filter { eq("status", "published") }
                        order("featured", Order.DESCENDING)
                        order("sort_order", Order.ASCENDING)
                        limit(6)
                    }.decodeList<WorkItem>()
                }
                ClientHomeQueries(
                    profileRequest.await(),
                    appointmentRequest.await(),
                    settingsRequest.await(),
                    hoursRequest.await(),
                    worksRequest.await(),
                )
            }
            data = ClientHomeData(
                name = queries.profile?.fullName?.trim()?.takeIf(String::isNotBlank)
                    ?: user?.email?.substringBefore('@')?.takeIf(String::isNotBlank)
                    ?: "bienvenido",
                appointment = queries.appointment,
                timezone = queries.settings?.timezone ?: "America/La_Paz",
                businessStatus = queries.settings?.businessStatus ?: "open",
                statusMessage = queries.settings?.statusMessage.orEmpty(),
                hours = queries.hours,
                works = queries.works,
            )
            data?.let { fresh ->
                runCatching { ScreenSnapshotCache.write(context, snapshotKey, fresh, ClientHomeData.serializer()) }
            }
            ScreenSnapshotCache.markRefreshed(snapshotKey)
        } catch (reason: Exception) {
            error = reason.message ?: "No se pudo cargar tu inicio. Revisa tu conexión e inténtalo de nuevo."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(snapshotKey) {
        ScreenSnapshotCache.invalidations(snapshotKey).collect {
            data = ScreenSnapshotCache.peek(snapshotKey, ClientHomeData.serializer()) ?: data
            refreshKey++
        }
    }

    fun runAppointmentAction(appointment: UpcomingAppointment, action: String) {
        actionBusy = true
        actionError = ""
        actionMessage = ""
        scope.launch {
            try {
                val procedure = if (action == "cancel") "cancel_own_appointment" else "confirm_reassigned_appointment"
                val params = AppointmentAction(appointment.id)
                SupabaseClientProvider.client.postgrest.rpc(procedure, params)
                data = data?.copy(
                    appointment = if (action == "cancel") null else appointment.copy(status = "confirmed"),
                )
                actionMessage = if (action == "cancel") "La cita fue cancelada." else "Confirmaste el nuevo horario."
                data?.let { updated -> runCatching { ScreenSnapshotCache.write(context, snapshotKey, updated, ClientHomeData.serializer()) } }
                refreshKey++
            } catch (reason: Exception) {
                actionError = clientActionFailureMessage(reason)
            } finally {
                actionBusy = false
                pendingAction = null
            }
        }
    }

    val appointment = data?.appointment
    val collapseDistancePx = with(LocalDensity.current) { 160.dp.toPx() }
    val headerCollapseProgress by remember(listState, collapseDistancePx) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / collapseDistancePx).coerceIn(0f, 1f)
        }
    }
    val headerHeight = lerp(232f, 112f, headerCollapseProgress).dp
    val appointmentStatus = when (appointment?.status) {
        "pending_client_confirmation" -> "Confirma el cambio de horario"
        "requested" -> "Solicitud enviada"
        "pending_payment" -> "Pendiente de pago"
        "needs_reschedule" -> "Tu cita requiere reprogramación"
        "in_progress" -> "Atención en curso"
        null -> "Sin visitas programadas"
        else -> "Cita confirmada"
    }

    Column(Modifier.fillMaxSize()) {
        ClientFloatingHeader(
            name = data?.name ?: "bienvenido",
            status = data?.businessStatus ?: "open",
            timezone = data?.timezone ?: "America/La_Paz",
            hours = data?.hours.orEmpty(),
            collapseProgress = headerCollapseProgress,
            height = headerHeight,
            onNotifications = { onNavigate("client-notifications") },
        )
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            if (error.isNotBlank()) item { InlineNotice(error) }
            if (loading && data == null) item { InlineNotice("Cargando la información de tu cuenta…", success = true) }
            if (data != null) {
                item {
                    GlassCard(enteringDelayMillis = 80) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = colors.accent)
                            Column(Modifier.weight(1f)) {
                                Text("Mi próxima visita", color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Text(appointmentStatus, color = colors.muted, fontSize = 11.sp)
                            }
                            IconButton(onClick = { refreshKey++ }, enabled = !loading) {
                                Icon(Icons.Default.Refresh, contentDescription = "Actualizar", tint = colors.muted)
                            }
                        }
                        if (appointment != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text(appointment.serviceName, color = colors.text, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(formatBusinessDateTime(appointment.startsAt, data!!.timezone), color = colors.muted, fontSize = 12.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(appointment.barber?.displayName ?: appointment.barberNameSnapshot ?: "Peluquero por asignar", color = colors.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text("Bs ${"%.2f".format(Locale.US, appointment.priceSnapshot)}", color = colors.accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                            if (appointment.status == "pending_client_confirmation") {
                                ClubButton("Confirmar horario", onClick = { pendingAction = appointment to "confirm" })
                            }
                            if (appointment.status in listOf("requested", "confirmed", "pending_client_confirmation")) {
                                ClubButton("Cancelar cita", secondary = true, onClick = { pendingAction = appointment to "cancel" })
                            }
                        } else {
                            Text("Agenda tu próximo corte y lo verás aquí.", color = colors.muted, fontSize = 14.sp, lineHeight = 21.sp)
                            ClubButton("Reservar cita", onClick = { onNavigate("client-book-appointment") })
                        }
                        if (actionMessage.isNotBlank()) InlineNotice(
                            actionMessage,
                            success = true,
                            glass = true,
                            dismissAfterMillis = 2_000,
                            onDismiss = { actionMessage = "" },
                        )
                        if (actionError.isNotBlank()) InlineNotice(actionError)
                    }
                }
                item {
                    GlassCard(enteringDelayMillis = 180, contentPadding = 14.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("INSPIRACIÓN LEGEND", color = colors.muted, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.4.sp)
                                Text("Trabajos con firma propia", color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            }
                            TextButtonLabel("Ver galería", onClick = { onNavigate("client-gallery") })
                        }
                        WorksCarousel(data!!.works, onOpen = { onNavigate("client-gallery") })
                    }
                }
            }
        }
        ClientNavigationBar(active = "inicio", onNavigate = { key ->
            val route = when (key) {
                "inicio" -> "client-home"
                "productos" -> "client-products"
                "puntos" -> "client-points"
                else -> "client-profile"
            }
            if (key != "inicio") onNavigate(route)
        })
    }

    pendingAction?.let { (target, action) ->
        val isCancel = action == "cancel"
        LiquidGlassAlertDialog(
            onDismissRequest = { if (!actionBusy) pendingAction = null },
            title = { Text(if (isCancel) "Cancelar cita" else "Confirmar horario") },
            text = { Text(if (isCancel) "¿Seguro que quieres cancelar esta cita?" else "¿Aceptas el nuevo horario de tu cita?") },
            confirmButton = {
                TextButton(onClick = { runAppointmentAction(target, action) }, enabled = !actionBusy) {
                    if (actionBusy) androidx.compose.material3.CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    else Text(if (isCancel) "Cancelar cita" else "Confirmar")
                }
            },
            dismissButton = { TextButton(onClick = { pendingAction = null }, enabled = !actionBusy) { Text("Volver") } },
        )
    }
}

@Composable
private fun ClientFloatingHeader(
    name: String,
    status: String,
    timezone: String,
    hours: List<BusinessHour>,
    collapseProgress: Float,
    height: androidx.compose.ui.unit.Dp,
    onNotifications: () -> Unit,
) {
    val compact = collapseProgress >= 0.96f
    val logoSize = lerp(44f, 36f, collapseProgress).dp
    val shape = RoundedCornerShape(bottomStart = 30.dp, bottomEnd = 30.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .height(height)
            .shadow(14.dp, shape, clip = false)
            .clip(shape)
            .background(Color(0xE60B0D10))
            .drawWithContent {
                drawContent()
                val strokeWidth = 0.8.dp.toPx()
                val inset = strokeWidth / 2f
                val radius = 30.dp.toPx().coerceAtMost(size.height / 2f)
                val outline = Path().apply {
                    moveTo(inset, 0f)
                    lineTo(inset, size.height - radius)
                    quadraticTo(inset, size.height - inset, radius, size.height - inset)
                    lineTo(size.width - radius, size.height - inset)
                    quadraticTo(size.width - inset, size.height - inset, size.width - inset, size.height - radius)
                    lineTo(size.width - inset, 0f)
                }
                drawPath(outline, Color.White.copy(alpha = 0.22f), style = Stroke(width = strokeWidth))
            },
    ) {
        androidx.compose.foundation.Image(
            painter = painterResource(R.drawable.salon_header),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            alpha = 0.20f,
        )
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(
                Modifier.statusBarsPadding().offset(y = (-2).dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.foundation.Image(
                    painter = painterResource(R.drawable.legend_club_bear_mark),
                    contentDescription = "LEGEND CLUB",
                    modifier = Modifier.size(logoSize).clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Crop,
                )
                Column(
                    Modifier.weight(1f).padding(start = 2.dp).offset(y = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    Text(
                        "LEGEND CLUB",
                        color = Color(0xFFF3F4F6),
                        fontSize = 12.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.6.sp,
                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    )
                    Text(
                        ClubBrandSubtitle,
                        color = Color(0xFFC2C7CE),
                        fontSize = 8.sp,
                        lineHeight = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.4.sp,
                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    )
                }
                IconButton(onClick = onNotifications) {
                    Icon(Icons.Default.NotificationsNone, contentDescription = "Notificaciones", tint = Color(0xFFF3F4F6))
                }
            }
            AnimatedVisibility(
                visible = !compact,
                enter = fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                    slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 10 },
                exit = fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                    slideOutVertically(tween(150, easing = FastOutSlowInEasing)) { -it / 16 },
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Text("Hola, $name", color = Color(0xFFF3F4F6), fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BusinessStatusBadge(
                        status,
                        timezone,
                        hours,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                }
            }
        }
    }
}

@Composable
private fun BusinessStatusBadge(
    status: String,
    timezone: String,
    hours: List<BusinessHour>,
    modifier: Modifier = Modifier,
) {
    val businessState = currentBusinessStatus(status, timezone, hours)
    val open = businessState == "Abierto ahora" || businessState == "Atención solo con reserva"
    val label = if (open) "Abierto" else "Cerrado"
    val statusTint = if (open) Color(0xFF72D5A7) else Color(0xFFFFA7A7)
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = Color(0xD414171B),
        border = BorderStroke(0.6.dp, statusTint.copy(alpha = 0.72f)),
    ) {
        Row(
            Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(Modifier.size(5.dp).background(statusTint, CircleShape))
            Text(
                label,
                color = statusTint,
                fontSize = 8.sp,
                lineHeight = 9.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            )
        }
    }
}

@Composable
private fun WorksCarousel(items: List<WorkItem>, onOpen: () -> Unit) {
    val colors = LocalClubColors.current
    val works = items.take(6)
    var index by rememberSaveable(works.size) { mutableIntStateOf(0) }
    var direction by rememberSaveable(works.size) { mutableIntStateOf(1) }
    LaunchedEffect(works.size) {
        if (works.size > 1) while (true) {
            delay(5_000)
            direction = 1
            index = (index + 1) % works.size
        }
    }
    if (works.isEmpty()) {
        Surface(
            shape = RoundedCornerShape(15.dp),
            color = clubGlassContainerColor(colors.glassSurface),
            border = clubGlassContainerBorder(BorderStroke(1.dp, colors.glassBorder)),
        ) {
            Text("Pronto compartiremos nuevos trabajos del equipo.", Modifier.fillMaxWidth().padding(16.dp), color = colors.muted, fontSize = 13.sp)
        }
        return
    }
    val active = works[index.coerceIn(0, works.lastIndex)]
    AnimatedContent(
        targetState = active,
        transitionSpec = {
            val motion = tween<IntOffset>(420, easing = FastOutSlowInEasing)
            val opacity = tween<Float>(320, easing = FastOutSlowInEasing)
            (
                slideInHorizontally(motion) { width -> direction * width / 3 } +
                    fadeIn(opacity) +
                    scaleIn(tween(420, easing = FastOutSlowInEasing), initialScale = 0.96f)
                ) togetherWith (
                slideOutHorizontally(motion) { width -> -direction * width / 4 } +
                    fadeOut(tween(280, delayMillis = 40, easing = FastOutSlowInEasing)) +
                    scaleOut(tween(360, easing = FastOutSlowInEasing), targetScale = 1.02f)
                ) using SizeTransform(clip = false)
        },
        label = "gallery-carousel",
    ) { work ->
        Box(
            modifier = Modifier.fillMaxWidth().height(240.dp).clip(RoundedCornerShape(17.dp)).background(colors.raised),
            contentAlignment = Alignment.BottomStart,
        ) {
            val imageUrl = work.imagePath?.let { path ->
                if (path.startsWith("http://") || path.startsWith("https://")) path
                else "https://ggiajbauxczmqkylvjow.supabase.co/storage/v1/object/public/public-media/${path.split('/').joinToString("/") { UriEncode(it) }}"
            }
            if (imageUrl != null) AsyncImage(
                model = imageUrl,
                contentDescription = work.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f)))))
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(work.title, color = Color.White, fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis)
                TextButtonLabel("Ver trabajo  ›", Color.White, onOpen)
            }
            if (works.size > 1) {
                Surface(
                    modifier = Modifier.align(Alignment.CenterStart).padding(start = 8.dp),
                    onClick = {
                        direction = -1
                        index = (index - 1 + works.size) % works.size
                    },
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.48f),
                    contentColor = Color.White,
                    border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.34f)),
                ) {
                    Icon(Icons.Default.ChevronLeft, "Trabajo anterior", modifier = Modifier.padding(7.dp).size(18.dp))
                }
                Surface(
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp),
                    onClick = {
                        direction = 1
                        index = (index + 1) % works.size
                    },
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.48f),
                    contentColor = Color.White,
                    border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.34f)),
                ) {
                    Icon(Icons.Default.ChevronRight, "Trabajo siguiente", modifier = Modifier.padding(7.dp).size(18.dp))
                }
            }
        }
    }
}

private fun clientActionFailureMessage(reason: Throwable): String {
    val raw = reason.message?.takeIf(String::isNotBlank)
        ?: reason.cause?.message?.takeIf(String::isNotBlank)
        ?: "No se pudo actualizar la cita. Inténtalo de nuevo."
    val serverMessage = Regex("\"message\"\\s*:\\s*\"([^\"]+)\"")
        .find(raw)?.groupValues?.getOrNull(1)
    val readableMessage = serverMessage
        ?: raw.substringBefore("\nCode:")
            .substringBefore("\nURL:")
            .substringBefore("\nHeaders:")
            .lineSequence()
            .firstOrNull()
            ?.trim()
            ?.takeIf(String::isNotBlank)
    return (readableMessage ?: "No se pudo actualizar la cita. Inténtalo de nuevo.")
        .replace("\\n", " ")
        .take(240)
}

@Composable
private fun TextButtonLabel(text: String, color: Color = LocalClubColors.current.accent, onClick: () -> Unit) {
    TextButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)) {
        Text(text, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

private fun currentBusinessStatus(configured: String, timezone: String, hours: List<BusinessHour>): String {
    if (configured == "closed") return "Cerrado temporalmente"
    if (configured == "emergency_closed") return "Cerrado por emergencia"
    val zone = try { ZoneId.of(timezone) } catch (_: Exception) { ZoneId.of("America/La_Paz") }
    val now = java.time.ZonedDateTime.now(zone)
    val current = now.hour * 60 + now.minute
    val today = hours.firstOrNull { it.weekday == now.dayOfWeek.value % 7 && it.active }
        ?: return "Cerrado ahora"
    fun minutes(value: String?): Int? = value?.take(5)?.split(":")?.let { pieces ->
        pieces.getOrNull(0)?.toIntOrNull()?.times(60)?.plus(pieces.getOrNull(1)?.toIntOrNull() ?: 0)
    }
    val open = (minutes(today.opensAt)?.let { current >= it } == true && minutes(today.closesAt)?.let { current < it } == true) ||
        (minutes(today.afternoonOpensAt)?.let { current >= it } == true && minutes(today.afternoonClosesAt)?.let { current < it } == true)
    if (!open) return "Cerrado ahora"
    return if (configured == "appointment_only") "Atención solo con reserva" else "Abierto ahora"
}

private fun UriEncode(value: String): String = java.net.URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")
