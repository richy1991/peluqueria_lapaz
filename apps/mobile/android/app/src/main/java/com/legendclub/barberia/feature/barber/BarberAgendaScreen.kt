package com.legendclub.barberia.feature.barber

import com.legendclub.barberia.ui.components.clubGlassContainerColor
import android.os.Build
import android.content.Intent
import android.net.Uri
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import com.legendclub.barberia.ui.icons.filled.CalendarMonth
import com.legendclub.barberia.ui.icons.filled.ChatBubbleOutline
import com.legendclub.barberia.ui.icons.filled.History
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Notifications
import com.legendclub.barberia.ui.icons.filled.WarningAmber
import com.legendclub.barberia.ui.components.LiquidGlassAlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import coil.compose.AsyncImage
import com.legendclub.barberia.BuildConfig
import com.legendclub.barberia.data.RoleRepository
import com.legendclub.barberia.data.ScreenSnapshotCache
import com.legendclub.barberia.data.SupabaseClientProvider
import com.legendclub.barberia.data.formatBusinessTime
import com.legendclub.barberia.data.parseBusinessInstant
import com.legendclub.barberia.ui.components.BarberNavigationBar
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
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Serializable
private data class AgendaSettings(val timezone: String? = null)

@Serializable
private data class UnreadAgendaNotification(val id: String)

@Serializable
private data class BarberAppointment(
    val id: String,
    @SerialName("service_id") val serviceId: String,
    @SerialName("starts_at") val startsAt: String,
    @SerialName("ends_at") val endsAt: String,
    val status: String,
    @SerialName("service_name_snapshot") val serviceName: String,
    @SerialName("client_name_snapshot") val clientName: String? = null,
    val notes: String? = null,
    @SerialName("reference_image_path") val referenceImagePath: String? = null,
)

@Serializable
private data class AgendaClient(
    @SerialName("appointment_id") val appointmentId: String,
    @SerialName("full_name") val fullName: String? = null,
    val phone: String? = null,
    @SerialName("is_blacklisted") val isBlacklisted: Boolean = false,
)

@Serializable
private data class AgendaService(val id: String, val name: String, val price: Double = 0.0)

@Serializable
private data class AgendaProduct(val id: String, val name: String, val price: Double = 0.0, val stock: Int = 0)

@Serializable
private data class AppointmentClientRequest(@SerialName("target_appointment_ids") val appointmentIds: List<String>)

@Serializable
private data class UpdateAssignedAppointment(
    @SerialName("target_appointment_id") val appointmentId: String,
    @SerialName("next_status") val nextStatus: String,
    val note: String? = null,
)

@Serializable
private data class SendAppointmentToCashier(
    @SerialName("target_appointment_id") val appointmentId: String,
    @SerialName("actual_service") val actualService: String?,
    @SerialName("suggested_product") val suggestedProduct: String?,
    @SerialName("suggested_quantity") val suggestedQuantity: Int,
    @SerialName("checkout_note") val checkoutNote: String?,
    @SerialName("charge_amount") val extraChargeAmount: Double?,
    @SerialName("charge_description") val extraChargeDescription: String?,
)

@Serializable
private data class BarberAgendaData(
    val appointments: List<BarberAppointment>,
    val clients: Map<String, AgendaClient>,
    val services: List<AgendaService>,
    val products: List<AgendaProduct>,
    val timezone: String,
    val barberName: String,
)

@Composable
fun BarberAgendaScreen(onNavigate: (String) -> Unit) {
    val colors = LocalClubColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val userId = SupabaseClientProvider.client.auth.currentSessionOrNull()?.user?.id.orEmpty()
    val snapshotKey = remember(userId) { ScreenSnapshotCache.key("barber-agenda", userId) }
    var data by remember(userId) { mutableStateOf(ScreenSnapshotCache.peek(snapshotKey, BarberAgendaData.serializer())) }
    var selectedDayKey by rememberSaveable(userId) { mutableStateOf("") }
    var loading by rememberSaveable(userId) { mutableStateOf(data == null) }
    var error by rememberSaveable { mutableStateOf("") }
    var refreshKey by rememberSaveable { mutableStateOf(0) }
    var unreadNotificationCount by remember(userId) { mutableStateOf(0) }
    var notificationRefreshKey by rememberSaveable(userId) { mutableStateOf(0) }
    var busyAppointment by rememberSaveable { mutableStateOf("") }
    var actionError by rememberSaveable { mutableStateOf("") }
    var actionMessage by rememberSaveable { mutableStateOf("") }
    var noShowAppointment by remember { mutableStateOf<BarberAppointment?>(null) }
    var checkoutAppointment by remember { mutableStateOf<BarberAppointment?>(null) }

    fun setAppointmentStatusLocally(appointmentId: String, status: String) {
        val updated = data?.copy(
            appointments = data!!.appointments.map { appointment ->
                if (appointment.id == appointmentId) appointment.copy(status = status) else appointment
            },
        ) ?: return
        data = updated
        scope.launch { runCatching { ScreenSnapshotCache.write(context, snapshotKey, updated, BarberAgendaData.serializer()) } }
    }

    LaunchedEffect(userId, refreshKey) {
        error = ""
        if (data == null) {
            data = ScreenSnapshotCache.read(context, snapshotKey, BarberAgendaData.serializer())
        }
        if (!ScreenSnapshotCache.needsRefresh(snapshotKey, force = refreshKey > 0)) {
            loading = false
            return@LaunchedEffect
        }
        loading = data == null
        try {
            val barber = RoleRepository.activeBarber() ?: error("No se encontró tu perfil de peluquero.")
            val supabase = SupabaseClientProvider.client
            val timezone = supabase.from("business_settings").select(columns = Columns.list("timezone")) {
                filter { eq("id", true) }
                limit(1)
            }.decodeList<AgendaSettings>().firstOrNull()?.timezone ?: "America/La_Paz"
            val zone = ZoneId.of(timezone)
            val start = LocalDate.now(zone).atStartOfDay(zone).toInstant()
            val end = LocalDate.now(zone).plusDays(7).atStartOfDay(zone).toInstant()
            val (appointments, services, products) = coroutineScope {
                val appointmentsRequest = async {
                    supabase.from("appointments").select(columns = Columns.list(
                        "id", "service_id", "starts_at", "ends_at", "status", "service_name_snapshot", "client_name_snapshot", "notes", "reference_image_path",
                    )) {
                        filter { eq("barber_id", barber.id); gte("starts_at", start.toString()); lt("starts_at", end.toString()) }
                        order("starts_at", Order.ASCENDING)
                    }.decodeList<BarberAppointment>()
                }
                val servicesRequest = async {
                    supabase.from("services").select(columns = Columns.list("id", "name", "price")) {
                        filter { eq("status", "active") }
                        order("name", Order.ASCENDING)
                    }.decodeList<AgendaService>()
                }
                val productsRequest = async {
                    supabase.from("products").select(columns = Columns.list("id", "name", "price", "stock")) {
                        filter { eq("status", "active"); gt("stock", 0) }
                        order("name", Order.ASCENDING)
                    }.decodeList<AgendaProduct>()
                }
                Triple(appointmentsRequest.await(), servicesRequest.await(), productsRequest.await())
            }
            val clients = if (appointments.isEmpty()) emptyList() else supabase.postgrest.rpc(
                "get_barber_appointment_clients",
                AppointmentClientRequest(appointments.map { it.id }),
            ).decodeList<AgendaClient>()
            val fresh = BarberAgendaData(appointments, clients.associateBy { it.appointmentId }, services, products, timezone, barber.displayName)
            data = fresh
            runCatching { ScreenSnapshotCache.write(context, snapshotKey, fresh, BarberAgendaData.serializer()) }
            ScreenSnapshotCache.markRefreshed(snapshotKey)
        } catch (reason: Exception) {
            error = reason.message ?: "No se pudo sincronizar tu agenda. Revisa tu conexión."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(snapshotKey) {
        ScreenSnapshotCache.invalidations(snapshotKey).collect { refreshKey++ }
    }

    LaunchedEffect(userId, notificationRefreshKey) {
        if (userId.isBlank()) return@LaunchedEffect
        runCatching {
            unreadNotificationCount = SupabaseClientProvider.client.from("notifications").select(columns = Columns.list("id")) {
                filter { eq("user_id", userId); exact("read_at", null) }
                limit(100)
            }.decodeList<UnreadAgendaNotification>().size
        }
    }

    LaunchedEffect(userId) {
        ScreenSnapshotCache.tableChanges(userId).collect { table ->
            if (table == null || table == "notifications") notificationRefreshKey++
        }
    }

    val zone = remember(data?.timezone) { runCatching { ZoneId.of(data?.timezone ?: "America/La_Paz") }.getOrDefault(ZoneId.of("America/La_Paz")) }
    val today = LocalDate.now(zone)
    val weekDays = remember(data?.appointments, data?.timezone) {
        (0..6).map { offset ->
            val date = today.plusDays(offset.toLong())
            val key = date.toString()
            val appointments = data?.appointments.orEmpty().filter { appointment ->
                parseBusinessInstant(appointment.startsAt)?.atZone(zone)?.toLocalDate() == date &&
                    appointment.status !in setOf("canceled", "completed", "no_show", "needs_reschedule")
            }
            AgendaDay(
                key = key,
                date = date,
                appointments = appointments,
                weekday = date.format(DateTimeFormatter.ofPattern("EEE", Locale("es", "BO")).withZone(zone)).trimEnd('.'),
                dayNumber = date.dayOfMonth.toString(),
                label = date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale("es", "BO"))).replaceFirstChar(Char::uppercase),
                isToday = offset == 0,
            )
        }
    }
    val selectedDay = weekDays.firstOrNull { it.key == selectedDayKey } ?: weekDays.firstOrNull()

    ClubBackdrop(floatingPageHeader = true) {
        Column(Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp),
            ) {
                item {
                    Row(verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            PageHeading("TU ESTACIÓN", "Hola, ${data?.barberName ?: "peluquero"}", "Agenda, atenciones y el resumen de tu jornada.")
                        }
                        BadgedBox(badge = {
                            if (unreadNotificationCount > 0) Badge { Text(unreadNotificationCount.coerceAtMost(99).let { if (it == 99) "99+" else it.toString() }) }
                        }) {
                            IconButton(onClick = { onNavigate("barber-notifications") }) {
                                Icon(Icons.Default.Notifications, "Notificaciones", tint = colors.accent)
                            }
                        }
                        IconButton(onClick = { onNavigate("barber-chat") }) { Icon(Icons.Default.ChatBubbleOutline, "Chat de soporte", tint = colors.accent) }
                    }
                }
                if (error.isNotBlank()) item { InlineNotice(error) }
                if (actionError.isNotBlank()) item { InlineNotice(actionError) }
                if (actionMessage.isNotBlank()) item {
                    InlineNotice(actionMessage, success = true, glass = true, dismissAfterMillis = 2_000, onDismiss = { actionMessage = "" })
                }
                if (loading && data == null) item { InlineNotice("Sincronizando tu agenda…", success = true) }
                if (data != null) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("AGENDA SEMANAL", color = colors.accent, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Tus citas", color = colors.text, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
                                Text("Próximos 7 días", color = colors.muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 2.dp)) {
                            items(weekDays, key = { it.key }) { day ->
                                val selected = day.key == selectedDay?.key
                                Surface(
                                    onClick = { selectedDayKey = day.key },
                                    modifier = Modifier.width(50.dp),
                                    shape = RoundedCornerShape(15.dp),
                                    color = if (selected) colors.accent else colors.surface,
                                    border = BorderStroke(1.dp, if (selected) colors.accent else colors.border),
                                ) {
                                    Column(Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(day.weekday.uppercase(), color = if (selected) colors.accentForeground else colors.muted, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
                                        Text(day.dayNumber, color = if (selected) colors.accentForeground else colors.text, fontSize = 17.sp, fontWeight = FontWeight.Black)
                                        Surface(shape = CircleShape, color = Color.Transparent) {
                                            Text(day.appointments.size.toString(), modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp), color = if (selected) colors.accent else colors.muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        GlassCard {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                Icon(if (selectedDay?.isToday == true) Icons.Default.CalendarMonth else Icons.Default.History, null, tint = colors.accent)
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(if (selectedDay?.isToday == true) "Hoy" else selectedDay?.label.orEmpty(), color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                    Text("${selectedDay?.appointments?.size ?: 0} ${if (selectedDay?.appointments?.size == 1) "cita" else "citas"}", color = colors.muted, fontSize = 11.sp)
                                }
                            }
                            if (selectedDay?.appointments.isNullOrEmpty()) Text("No hay citas para este día. Elige otra fecha de la semana para consultar su agenda.", color = colors.muted, fontSize = 12.sp)
                            selectedDay?.appointments.orEmpty().forEach { appointment ->
                                BarberAppointmentCard(
                                    appointment = appointment,
                                    client = data!!.clients[appointment.id],
                                    timezone = data!!.timezone,
                                    canManage = selectedDay?.isToday == true,
                                    busy = busyAppointment == appointment.id,
                                    onStart = {
                                        busyAppointment = appointment.id
                                        actionError = ""
                                        actionMessage = ""
                                        scope.launch {
                                            try {
                                                SupabaseClientProvider.client.postgrest.rpc("update_assigned_appointment", UpdateAssignedAppointment(appointment.id, "in_progress"))
                                                setAppointmentStatusLocally(appointment.id, "in_progress")
                                                actionMessage = "Atención iniciada."
                                                refreshKey++
                                            } catch (reason: Exception) {
                                                actionError = reason.message ?: "No se pudo actualizar la cita."
                                            }
                                            finally { busyAppointment = "" }
                                        }
                                    },
                                    onSendToCashier = { checkoutAppointment = appointment },
                                    onNoShow = { noShowAppointment = appointment },
                                    onCall = { phone -> runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))) } },
                                )
                            }
                        }
                    }
                    if (error.isNotBlank()) item { ClubButton("Reintentar", secondary = true, onClick = { refreshKey++ }) }
                }
                item { Spacer(Modifier.height(3.dp)) }
            }
            BarberNavigationBar(active = "agenda", onNavigate = { key ->
                onNavigate(when (key) { "agenda" -> "barber-home"; "perfil" -> "barber-profile"; "trabajos" -> "barber-works"; else -> "barber-balance" })
            })
        }
    }

    noShowAppointment?.let { appointment ->
        LiquidGlassAlertDialog(
            onDismissRequest = { if (busyAppointment != appointment.id) noShowAppointment = null },
            title = { Text("Marcar inasistencia") },
            text = { Text("¿Confirmas que el cliente no asistió?") },
            confirmButton = {
                TextButton(enabled = busyAppointment.isBlank(), onClick = {
                    busyAppointment = appointment.id
                    actionError = ""
                    actionMessage = ""
                    scope.launch {
                        try {
                            SupabaseClientProvider.client.postgrest.rpc("update_assigned_appointment", UpdateAssignedAppointment(appointment.id, "no_show"))
                            setAppointmentStatusLocally(appointment.id, "no_show")
                            actionMessage = "Inasistencia registrada."
                            noShowAppointment = null
                            refreshKey++
                        } catch (reason: Exception) {
                            actionError = reason.message ?: "No se pudo actualizar la cita."
                        }
                        finally { busyAppointment = "" }
                    }
                }) {
                    if (busyAppointment == appointment.id) androidx.compose.material3.CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    else Text("Confirmar inasistencia")
                }
            },
            dismissButton = { TextButton(enabled = busyAppointment != appointment.id, onClick = { noShowAppointment = null }) { Text("Volver") } },
        )
    }

    checkoutAppointment?.let { appointment ->
        val currentData = data
        if (currentData != null) CheckoutAppointmentDialog(
            appointment = appointment,
            services = currentData.services,
            products = currentData.products,
            enabled = busyAppointment.isBlank(),
            onDismiss = { if (busyAppointment != appointment.id) checkoutAppointment = null },
            onSubmit = { actualService, extraChargeAmount, extraChargeDescription, product, quantity, note ->
                busyAppointment = appointment.id
                actionError = ""
                actionMessage = ""
                scope.launch {
                    try {
                        SupabaseClientProvider.client.postgrest.rpc(
                            "send_appointment_to_cashier_v2",
                            SendAppointmentToCashier(
                                appointment.id,
                                actualService,
                                product,
                                quantity,
                                note,
                                extraChargeAmount,
                                extraChargeDescription,
                            ),
                        )
                        setAppointmentStatusLocally(appointment.id, "pending_payment")
                        actionMessage = "Atención enviada a caja."
                        checkoutAppointment = null
                        refreshKey++
                    } catch (reason: Exception) {
                        actionError = reason.message ?: "No se pudo enviar la atención a caja."
                    }
                    finally { busyAppointment = "" }
                }
            },
        )
    }
}

private data class AgendaDay(
    val key: String,
    val date: LocalDate,
    val appointments: List<BarberAppointment>,
    val weekday: String,
    val dayNumber: String,
    val label: String,
    val isToday: Boolean,
)

@Composable
private fun BarberAppointmentCard(
    appointment: BarberAppointment,
    client: AgendaClient?,
    timezone: String,
    canManage: Boolean,
    busy: Boolean,
    onStart: () -> Unit,
    onSendToCashier: () -> Unit,
    onNoShow: () -> Unit,
    onCall: (String) -> Unit,
) {
    val colors = LocalClubColors.current
    val start = formatBusinessTime(appointment.startsAt, timezone)
    val end = formatBusinessTime(appointment.endsAt, timezone)
    Column(Modifier.fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(shape = RoundedCornerShape(9.dp), color = Color.Transparent) {
            Text("$start – $end", modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp), color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Black)
        }
        Text(
            client?.fullName ?: appointment.clientName ?: "Cliente",
            color = colors.text,
            fontSize = 14.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            "${appointment.serviceName} · ${appointmentStatus(appointment.status)}",
            color = colors.muted,
            fontSize = 11.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!client?.phone.isNullOrBlank()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IconButton(onClick = { onCall(client!!.phone!!) }, modifier = Modifier.size(28.dp)) { Icon(Icons.Default.Phone, "Llamar al cliente", tint = colors.accent) }
            Text(client?.phone.orEmpty(), color = colors.muted, fontSize = 11.sp)
        }
        if (client?.isBlacklisted == true) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Icon(Icons.Default.WarningAmber, null, tint = colors.danger, modifier = Modifier.size(15.dp))
            Text("Alerta por inasistencias", color = colors.danger, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        if (!appointment.notes.isNullOrBlank()) Text("Nota: ${appointment.notes}", color = colors.muted, fontSize = 11.sp)
        if (!appointment.referenceImagePath.isNullOrBlank()) AsyncImage(
            model = barberMediaUrl(appointment.referenceImagePath),
            contentDescription = "Imagen de referencia de la cita",
            modifier = Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(12.dp)),
            contentScale = ContentScale.Crop,
        )
        if (canManage && appointment.status == "pending_payment") Text("En caja", color = colors.success, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
        if (canManage && appointment.status == "confirmed") ClubButton("Iniciar", loading = busy, onClick = onStart)
        if (canManage && appointment.status == "in_progress") {
            ClubButton("Terminar servicio", secondary = true, enabled = !busy, onClick = onSendToCashier)
            ClubButton("No asistió", secondary = true, enabled = !busy, onClick = onNoShow)
        }
        Spacer(Modifier.height(1.dp))
    }
}

@Composable
private fun CheckoutAppointmentDialog(
    appointment: BarberAppointment,
    services: List<AgendaService>,
    products: List<AgendaProduct>,
    enabled: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String?, Double?, String?, String?, Int, String?) -> Unit,
) {
    val colors = LocalClubColors.current
    var actualService by rememberSaveable(appointment.id) { mutableStateOf(appointment.serviceId) }
    var extraChargeEnabled by rememberSaveable(appointment.id) { mutableStateOf(false) }
    var extraChargeAmount by rememberSaveable(appointment.id) { mutableStateOf("") }
    var extraChargeDescription by rememberSaveable(appointment.id) { mutableStateOf("") }
    var product by rememberSaveable(appointment.id) { mutableStateOf("") }
    var quantity by rememberSaveable(appointment.id) { mutableStateOf("1") }
    var note by rememberSaveable(appointment.id) { mutableStateOf("") }
    var productPickerOpen by rememberSaveable(appointment.id) { mutableStateOf(false) }
    val selectedProduct = products.firstOrNull { it.id == product }
    val parsedExtraCharge = extraChargeAmount.replace(',', '.').toDoubleOrNull()
    val extraChargeValid = !extraChargeEnabled || (
        parsedExtraCharge != null && parsedExtraCharge > 0 && parsedExtraCharge <= 10_000 &&
            extraChargeDescription.trim().length in 3..160
        )
    LiquidGlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Terminar servicio") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 8.dp)) {
                item { Text("Revisa la atención y envíala a caja para cobrar.", color = colors.muted, fontSize = 12.sp) }
                item {
                    AgendaChoiceField("Servicio realizado", actualService, services.map { it.id to "${it.name} · Bs ${formatAgendaMoney(it.price)}" }, emptyLabel = null) { actualService = it }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = extraChargeEnabled, onCheckedChange = { extraChargeEnabled = it })
                            Column(Modifier.weight(1f)) {
                                Text("Cargo extra", color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text("Caja lo dividirá: 50% peluquero y 50% barbería.", color = colors.muted, fontSize = 11.sp)
                            }
                        }
                        AnimatedVisibility(visible = extraChargeEnabled) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                ClubTextField(
                                    value = extraChargeAmount,
                                    onValueChange = { value -> extraChargeAmount = value.filter { it.isDigit() || it == '.' || it == ',' }.take(10) },
                                    label = "Monto (Bs)",
                                    placeholder = "0.00",
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                )
                                ClubTextField(
                                    value = extraChargeDescription,
                                    onValueChange = { extraChargeDescription = it.take(160) },
                                    label = "Detalle del cargo",
                                    placeholder = "Describe el trabajo adicional",
                                    singleLine = false,
                                    maxLines = 2,
                                )
                                if (!extraChargeValid) Text(
                                    "Ingresa un detalle de 3 a 160 caracteres y un monto mayor a Bs 0.",
                                    color = colors.danger,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Producto recomendado", color = colors.muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(
                            selectedProduct?.let { "${it.name} · ${quantity.toIntOrNull() ?: 1} ud." } ?: "Sin producto recomendado",
                            color = colors.text,
                            fontSize = 12.sp,
                        )
                        ClubButton("Recomendar producto", secondary = true, enabled = products.isNotEmpty(), onClick = { productPickerOpen = true })
                    }
                }
                item {
                    ClubTextField(
                        value = note,
                        onValueChange = { note = it.take(500) },
                        modifier = Modifier.fillMaxWidth(),
                        label = "Nota para caja (opcional)",
                        placeholder = "Detalle de extras o cambios",
                        maxLines = 3,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = enabled && extraChargeValid, onClick = {
                onSubmit(
                    actualService.ifBlank { null },
                    if (extraChargeEnabled) parsedExtraCharge else null,
                    if (extraChargeEnabled) extraChargeDescription.trim().ifBlank { null } else null,
                    product.ifBlank { null },
                    quantity.toIntOrNull()?.coerceIn(1, 20) ?: 1,
                    note.trim().ifBlank { null },
                )
            }) {
                if (!enabled) androidx.compose.material3.CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                else Text("Confirmar y enviar")
            }
        },
        dismissButton = { TextButton(enabled = enabled, onClick = onDismiss) { Text("Volver") } },
        containerColor = clubGlassContainerColor(colors.glassSurface),
        titleContentColor = colors.text,
        textContentColor = colors.muted,
    )
    if (productPickerOpen) AgendaProductPickerDialog(
        products = products,
        selectedId = product,
        quantity = quantity.toIntOrNull()?.coerceAtLeast(1) ?: 1,
        enabled = enabled,
        onDismiss = { productPickerOpen = false },
        onConfirm = { chosen, chosenQuantity ->
            product = chosen.orEmpty()
            quantity = chosenQuantity.toString()
            productPickerOpen = false
        },
    )
}

@Composable
private fun AgendaProductPickerDialog(
    products: List<AgendaProduct>,
    selectedId: String,
    quantity: Int,
    enabled: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String?, Int) -> Unit,
) {
    val colors = LocalClubColors.current
    var selected by remember(selectedId) { mutableStateOf(selectedId) }
    var count by remember(selectedId, quantity) { mutableStateOf(quantity.coerceAtLeast(1)) }
    val product = products.firstOrNull { it.id == selected }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val dialogView = LocalView.current
        SideEffect {
            val window = (dialogView.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            window.setBackgroundDrawableResource(android.R.color.transparent)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.setBackgroundBlurRadius(28)
            }
        }
        Surface(
            modifier = Modifier.fillMaxSize().padding(8.dp),
            shape = RoundedCornerShape(24.dp),
            color = clubGlassContainerColor(colors.glassSurface),
            border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.32f)),
            shadowElevation = 18.dp,
        ) {
            Box {
                Box(
                    Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.White.copy(alpha = 0.13f),
                                0.24f to Color.White.copy(alpha = 0.035f),
                                1f to colors.raised.copy(alpha = 0.12f),
                            ),
                        ),
                )
                Column(
                    Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("PARA LA CAJA", color = colors.muted, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
                            Text("Agregar producto", color = colors.text, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Cerrar cat\u00e1logo", tint = colors.text)
                        }
                    }
                    Text("Elige un producto para a\u00f1adirlo a esta atenci\u00f3n.", color = colors.muted, fontSize = 12.sp)
                    if (products.isEmpty()) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text("No hay productos disponibles.", color = colors.muted, fontSize = 14.sp)
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = if (products.size == 1) GridCells.Fixed(1) else GridCells.Adaptive(minSize = 148.dp),
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(vertical = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(products, key = { it.id }) { item ->
                                val isSelected = selected == item.id
                                Surface(
                                    onClick = {
                                        selected = item.id
                                        count = count.coerceAtMost(item.stock).coerceAtLeast(1)
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 112.dp)
                                        .semantics { this.selected = isSelected },
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (isSelected) colors.accentSoft else colors.raised,
                                    border = BorderStroke(1.dp, if (isSelected) colors.accent else colors.border),
                                ) {
                                    Column(
                                        Modifier.fillMaxWidth().padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(7.dp),
                                    ) {
                                        Text(
                                            item.name,
                                            color = colors.text,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text("Bs ${formatAgendaMoney(item.price)}", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                                        Text(
                                            if (isSelected) "Seleccionado \u00b7 ${item.stock} disponibles" else "${item.stock} disponibles",
                                            color = if (isSelected) colors.accent else colors.muted,
                                            fontSize = 10.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (product != null) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.Transparent,
                            border = BorderStroke(1.dp, colors.glassBorder),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Cantidad", color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text("${product.stock} disponibles", color = colors.muted, fontSize = 10.sp)
                                }
                                TextButton(
                                    enabled = enabled && count > 1,
                                    onClick = { count-- },
                                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                                ) { Text("\u2212", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                                Surface(shape = CircleShape, color = colors.accentSoft) {
                                    Text(count.toString(), modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp), color = colors.text, fontWeight = FontWeight.ExtraBold)
                                }
                                TextButton(
                                    enabled = enabled && count < product.stock,
                                    onClick = { count++ },
                                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                                ) { Text("+", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ClubButton(
                            "Sin producto",
                            modifier = Modifier.weight(1f),
                            secondary = true,
                            enabled = enabled,
                            onClick = { onConfirm(null, 1) },
                        )
                        ClubButton(
                            "Confirmar",
                            modifier = Modifier.weight(1f),
                            enabled = enabled && product != null,
                            onClick = { onConfirm(product?.id, count) },
                        )
                    }
                }
            }
        }
    }
}
@Composable
private fun AgendaChoiceField(
    label: String,
    value: String,
    options: List<Pair<String, String>>,
    emptyLabel: String?,
    onChange: (String) -> Unit,
) {
    val colors = LocalClubColors.current
    var expanded by remember(label) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, color = colors.muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Surface(onClick = { expanded = true }, shape = RoundedCornerShape(10.dp), color = colors.raised, border = BorderStroke(1.dp, colors.border)) {
            Text(options.firstOrNull { it.first == value }?.second ?: emptyLabel ?: "Selecciona", modifier = Modifier.fillMaxWidth().padding(11.dp), color = colors.text, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (expanded) LiquidGlassAlertDialog(
            onDismissRequest = { expanded = false },
            title = { Text(label) },
            text = {
                LazyColumn {
                    if (emptyLabel != null) item { TextButton(onClick = { onChange(""); expanded = false }) { Text(emptyLabel) } }
                    items(options, key = { it.first }) { option ->
                        TextButton(onClick = { onChange(option.first); expanded = false }) { Text(option.second) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { expanded = false }) { Text("Cerrar") } },
        )
    }
}

private fun appointmentStatus(status: String) = when (status) {
    "requested" -> "Solicitada"
    "confirmed" -> "Confirmada"
    "in_progress" -> "En atención"
    "pending_payment" -> "En caja"
    "pending_client_confirmation" -> "Cambio pendiente"
    else -> status
}

private fun formatAgendaMoney(value: Double) = "%.2f".format(Locale.US, value)

private fun barberMediaUrl(path: String): String {
    if (path.startsWith("http://") || path.startsWith("https://")) return path
    val encoded = path.split('/').joinToString("/") { URLEncoder.encode(it, Charsets.UTF_8.name()).replace("+", "%20") }
    return "${BuildConfig.SUPABASE_URL.trimEnd('/')}/storage/v1/object/public/public-media/$encoded"
}
