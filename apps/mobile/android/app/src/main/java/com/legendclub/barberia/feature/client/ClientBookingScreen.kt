package com.legendclub.barberia.feature.client

import com.legendclub.barberia.ui.components.clubGlassContainerColor
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import com.legendclub.barberia.ui.icons.filled.Schedule
import com.legendclub.barberia.ui.icons.filled.ContentCut
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.legendclub.barberia.data.SupabaseClientProvider
import com.legendclub.barberia.data.ScreenSnapshotCache
import com.legendclub.barberia.data.formatBusinessTime
import com.legendclub.barberia.data.parseBusinessInstant
import com.legendclub.barberia.ui.components.AppBackButton
import com.legendclub.barberia.ui.components.ClubBackdrop
import com.legendclub.barberia.ui.components.ClubButton
import com.legendclub.barberia.ui.components.ClubTactileSurface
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

@Serializable
private data class BookingService(
    val slug: String,
    val name: String,
    val description: String? = null,
    val category: String? = null,
    val price: Double,
    @SerialName("duration_minutes") val durationMinutes: Int,
)

@Serializable
private data class BookingBarber(
    val slug: String,
    @SerialName("display_name") val displayName: String,
    val bio: String? = null,
    @SerialName("photo_path") val photoPath: String? = null,
    val specialties: List<String>? = null,
)

@Serializable
private data class BookingSettings(
    val timezone: String? = null,
    @SerialName("business_status") val businessStatus: String? = null,
)

@Serializable
private data class BookingHours(
    val weekday: Int,
    @SerialName("opens_at") val opensAt: String,
    @SerialName("closes_at") val closesAt: String,
    @SerialName("afternoon_opens_at") val afternoonOpensAt: String? = null,
    @SerialName("afternoon_closes_at") val afternoonClosesAt: String? = null,
    val active: Boolean,
)

@Serializable
private data class ClientPhone(val phone: String? = null)

@Serializable
private data class ReservedAppointment(@SerialName("starts_at") val startsAt: String)

@Serializable
private data class CreatedBookingId(val id: String)

@Serializable
private data class BookingSlot(
    @SerialName("starts_at") val startsAt: String,
    @SerialName("is_available") val isAvailable: Boolean,
)

@Serializable
private data class SlotsRequest(
    @SerialName("p_service_slugs") val serviceSlugs: List<String>,
    @SerialName("p_barber_slug") val barberSlug: String,
    @SerialName("p_date") val date: String,
)

@Serializable
private data class CreateBookingRequest(
    @SerialName("p_service_slugs") val serviceSlugs: List<String>,
    @SerialName("p_barber_slug") val barberSlug: String,
    @SerialName("p_starts_at") val startsAt: String,
    @SerialName("p_phone") val phone: String,
)

private data class BookingDay(val date: LocalDate) {
    val key: String get() = date.toString()
    val weekday: Int get() = date.dayOfWeek.value % 7
}

private data class VisibleSlot(val startsAt: String, val label: String, val available: Boolean)

@Serializable
private data class BookingReferenceSnapshot(
    val services: List<BookingService>,
    val barbers: List<BookingBarber>,
    val hours: List<BookingHours>,
    val timezone: String,
    val businessStatus: String,
    val phoneOnProfile: String,
)

private data class BookingReferenceQueries(
    val settings: BookingSettings?,
    val services: List<BookingService>,
    val barbers: List<BookingBarber>,
    val hours: List<BookingHours>,
)

@Composable
fun ClientBookingScreen(onBackToHome: () -> Unit) {
    val colors = LocalClubColors.current
    val context = LocalContext.current
    val supabase = SupabaseClientProvider.client
    val scope = rememberCoroutineScope()
    val bookingListState = rememberLazyListState()
    val currentUser = supabase.auth.currentSessionOrNull()?.user
    val userId = currentUser?.id.orEmpty()
    val snapshotKey = remember(userId) { ScreenSnapshotCache.key("client-booking-reference", userId) }
    val cachedReference = remember(userId) { ScreenSnapshotCache.peek(snapshotKey, BookingReferenceSnapshot.serializer()) }
    var refreshKey by rememberSaveable(userId) { mutableIntStateOf(0) }
    var step by rememberSaveable { mutableIntStateOf(1) }
    var services by remember(userId) { mutableStateOf(cachedReference?.services.orEmpty()) }
    var barbers by remember(userId) { mutableStateOf(cachedReference?.barbers.orEmpty()) }
    var hours by remember(userId) { mutableStateOf(cachedReference?.hours.orEmpty()) }
    var timezone by rememberSaveable(userId) { mutableStateOf(cachedReference?.timezone ?: "America/La_Paz") }
    var businessStatus by rememberSaveable(userId) { mutableStateOf(cachedReference?.businessStatus ?: "open") }
    var reservedDays by remember { mutableStateOf<Set<String>>(emptySet()) }
    var phoneOnProfile by rememberSaveable(userId) { mutableStateOf(cachedReference?.phoneOnProfile.orEmpty()) }
    var selectedServices by rememberSaveable { mutableStateOf(setOf<String>()) }
    var barberSlug by rememberSaveable { mutableStateOf("") }
    var dayKey by rememberSaveable { mutableStateOf("") }
    var slots by remember { mutableStateOf<List<VisibleSlot>>(emptyList()) }
    var selectedSlot by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable(userId) { mutableStateOf(cachedReference?.phoneOnProfile.orEmpty()) }
    var loading by rememberSaveable(userId) { mutableStateOf(cachedReference == null) }
    var slotsLoading by rememberSaveable { mutableStateOf(false) }
    var bookingLoading by rememberSaveable { mutableStateOf(false) }
    var confirmed by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf("") }
    var availabilityVersion by rememberSaveable { mutableIntStateOf(0) }
    var bookingActionVisible by remember { mutableStateOf(true) }

    LaunchedEffect(bookingListState) {
        snapshotFlow { bookingListState.isScrollInProgress }.collectLatest { scrolling ->
            if (scrolling) bookingActionVisible = false
            else {
                delay(160)
                bookingActionVisible = true
            }
        }
    }

    LaunchedEffect(step) { bookingListState.scrollToItem(0) }

    LaunchedEffect(userId, refreshKey) {
        error = ""
        if (cachedReference == null) {
            ScreenSnapshotCache.read(context, snapshotKey, BookingReferenceSnapshot.serializer())?.let { cached ->
                services = cached.services
                barbers = cached.barbers
                hours = cached.hours
                timezone = cached.timezone
                businessStatus = cached.businessStatus
                phoneOnProfile = cached.phoneOnProfile
                if (phone.isBlank()) phone = cached.phoneOnProfile
            }
        }
        if (!ScreenSnapshotCache.needsRefresh(snapshotKey, force = refreshKey > 0)) {
            loading = false
            return@LaunchedEffect
        }
        loading = services.isEmpty() && barbers.isEmpty()
        try {
            val reference = coroutineScope {
                val settingsRequest = async {
                    supabase.from("business_settings").select(columns = Columns.list("timezone", "business_status")) {
                        filter { eq("id", true) }
                    }.decodeList<BookingSettings>().firstOrNull()
                }
                val servicesRequest = async {
                    supabase.from("services").select(columns = Columns.list("slug", "name", "description", "category", "price", "duration_minutes")) {
                        filter { eq("status", "active") }
                        order("price", Order.ASCENDING)
                    }.decodeList<BookingService>()
                }
                val barbersRequest = async {
                    supabase.from("barber_profiles").select(columns = Columns.raw(
                        "slug,display_name,bio,photo_path,specialties",
                    )) {
                        filter { eq("active", true) }
                        order("display_name", Order.ASCENDING)
                    }.decodeList<BookingBarber>()
                }
                val hoursRequest = async {
                    supabase.from("business_hours").select(columns = Columns.list(
                        "weekday", "opens_at", "closes_at", "afternoon_opens_at", "afternoon_closes_at", "active",
                    )) { order("weekday", Order.ASCENDING) }.decodeList<BookingHours>()
                }
                BookingReferenceQueries(
                    settingsRequest.await(),
                    servicesRequest.await(),
                    barbersRequest.await(),
                    hoursRequest.await(),
                )
            }
            val settings = reference.settings
            timezone = settings?.timezone ?: "America/La_Paz"
            businessStatus = settings?.businessStatus ?: "open"
            services = reference.services
            barbers = reference.barbers
            hours = reference.hours
            if (userId.isNotBlank()) {
                phoneOnProfile = supabase.from("profiles").select(columns = Columns.list("phone")) {
                    filter { eq("id", userId) }
                }.decodeList<ClientPhone>().firstOrNull()?.phone.orEmpty()
                val today = LocalDate.now(zone(timezone))
                val start = today.atStartOfDay(zone(timezone)).toInstant().toString()
                val end = today.plusDays(14).atStartOfDay(zone(timezone)).toInstant().toString()
                reservedDays = supabase.from("appointments").select(columns = Columns.list("starts_at")) {
                    filter {
                        eq("client_id", userId)
                        neq("status", "canceled")
                        gte("starts_at", start)
                        lt("starts_at", end)
                    }
                }.decodeList<ReservedAppointment>().mapNotNull { appointment ->
                    parseBusinessInstant(appointment.startsAt)
                        ?.atZone(zone(timezone))
                        ?.toLocalDate()
                        ?.toString()
                }.toSet()
                if (phone.isBlank()) phone = phoneOnProfile
            }
            val snapshot = BookingReferenceSnapshot(services, barbers, hours, timezone, businessStatus, phoneOnProfile)
            runCatching { ScreenSnapshotCache.write(context, snapshotKey, snapshot, BookingReferenceSnapshot.serializer()) }
            ScreenSnapshotCache.markRefreshed(snapshotKey)
        } catch (reason: Exception) {
            error = reason.message ?: "No se pudo cargar la información para reservar."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(snapshotKey) {
        ScreenSnapshotCache.invalidations(snapshotKey).collect { refreshKey++ }
    }

    LaunchedEffect(userId) {
        ScreenSnapshotCache.tableChanges(userId).collect { table ->
            if (table == null || table == "appointments") availabilityVersion++
        }
    }

    val days = remember(timezone) { (0..13).map { BookingDay(LocalDate.now(zone(timezone)).plusDays(it.toLong())) } }
    val selectedServiceItems = services.filter { it.slug in selectedServices }
    val selectedDuration = selectedServiceItems.sumOf { it.durationMinutes }
    val selectedPrice = selectedServiceItems.sumOf { it.price }
    val selectedBarber = barbers.firstOrNull { it.slug == barberSlug }
    val selectedDay = days.firstOrNull { it.key == dayKey }
    val selectedHours = hours.firstOrNull { it.weekday == selectedDay?.weekday }
    val selectedSlotItem = slots.firstOrNull { it.startsAt == selectedSlot && it.available }
    val bookingClosed = businessStatus == "closed" || businessStatus == "emergency_closed"
    val contactPhone = phone.trim().ifBlank { phoneOnProfile.trim() }
    val contactDigits = contactPhone.filter { it in '0'..'9' }
    val validContactPhone = contactDigits.length in 7..15

    LaunchedEffect(availabilityVersion, userId, selectedServices, barberSlug, dayKey, selectedHours?.active, bookingClosed, bookingLoading, confirmed) {
        // Realtime can deliver our own newly inserted appointment before the RPC response.
        // Keep the selected slot stable until that request finishes, and do not revalidate
        // a booking after its confirmation screen has been shown.
        if (bookingLoading || confirmed) {
            slotsLoading = false
            return@LaunchedEffect
        }
        if (selectedServices.isEmpty() || barberSlug.isBlank() || dayKey.isBlank()) {
            slots = emptyList()
            slotsLoading = false
        } else if (dayKey in reservedDays || bookingClosed || selectedHours?.active != true) {
            slots = emptyList()
            selectedSlot = ""
            slotsLoading = false
            error = if (dayKey in reservedDays) "Ya tienes una cita para esta fecha. Solo puedes reservar una por día." else ""
        } else {
            slotsLoading = true
            try {
                val response = supabase.postgrest.rpc(
                    "get_booking_slots_for_services",
                    SlotsRequest(selectedServices.toList(), barberSlug, dayKey),
                ).decodeList<BookingSlot>()
                val freshSlots = response.distinctBy { it.startsAt }
                    .sortedBy { it.startsAt }
                    .map { VisibleSlot(it.startsAt, formatBusinessTime(it.startsAt, timezone), it.isAvailable) }
                slots = freshSlots
                if (selectedSlot.isNotBlank() && freshSlots.none { it.available && it.startsAt == selectedSlot }) {
                    selectedSlot = ""
                    error = "Ese horario ya no está disponible. Elige otro para continuar."
                    step = 3
                }
            } catch (_: Exception) {
                slots = emptyList()
                error = "No se pudo consultar la agenda. Intenta de nuevo en unos minutos."
            } finally {
                slotsLoading = false
            }
        }
    }

    BackHandler(enabled = step > 1 && !confirmed) { step = (step - 1).coerceAtLeast(1) }

    fun selectService(slug: String) {
        val service = services.firstOrNull { it.slug == slug }
        val already = slug in selectedServices
        if (!already && selectedServices.size >= 12) {
            error = "Puedes combinar hasta 12 servicios en una cita."
            return
        }
        if (!already && service != null && selectedDuration + service.durationMinutes > 480) {
            error = "La duración total de una cita no puede superar 8 horas."
            return
        }
        selectedServices = if (already) selectedServices - slug else selectedServices + slug
        barberSlug = ""
        dayKey = ""
        selectedSlot = ""
        slots = emptyList()
        error = ""
    }

    fun submitBooking() {
        val contact = phone.trim().ifBlank { phoneOnProfile.trim() }
        if (userId.isBlank()) {
            error = "Inicia sesión para confirmar tu cita."
            return
        }
        if (selectedServiceItems.isEmpty() || selectedBarber == null || selectedDay == null || selectedSlotItem == null) {
            error = "Vuelve a elegir un horario disponible para continuar."
            step = 3
            return
        }
        val digits = contact.filter { it in '0'..'9' }
        if (digits.length !in 7..15) {
            error = "Escribe un número de teléfono válido para continuar."
            return
        }
        bookingLoading = true
        error = ""
        val bookingServices = selectedServiceItems
        val bookingBarber = selectedBarber
        val bookingSlot = selectedSlotItem
        scope.launch {
            try {
                val response = supabase.postgrest.rpc(
                    "create_appointment_with_services",
                    CreateBookingRequest(bookingServices.map { it.slug }, bookingBarber.slug, bookingSlot.startsAt, contact),
                )
                val appointmentId = runCatching { response.decodeSingle<String>() }.getOrNull()
                    ?: runCatching {
                        supabase.from("appointments").select(columns = Columns.list("id")) {
                            filter {
                                eq("client_id", userId)
                                eq("starts_at", bookingSlot.startsAt)
                            }
                            order("created_at", Order.DESCENDING)
                            limit(1)
                        }.decodeList<CreatedBookingId>().firstOrNull()?.id
                    }.getOrNull()
                if (appointmentId != null) {
                    runCatching {
                        cacheClientHomeAppointment(
                            context = context,
                            userId = userId,
                            appointmentId = appointmentId,
                            startsAt = bookingSlot.startsAt,
                            price = bookingServices.sumOf { it.price },
                            serviceName = bookingServices.joinToString(" + ") { it.name },
                            barberName = bookingBarber.displayName,
                        )
                    }
                } else {
                    ScreenSnapshotCache.invalidate(ScreenSnapshotCache.key("client-home", userId))
                }
                error = ""
                confirmed = true
                ScreenSnapshotCache.invalidate(ScreenSnapshotCache.key("client-history", userId))
            } catch (reason: Exception) {
                error = bookingFailureMessage(reason)
                if (error.contains("Ese horario", ignoreCase = true)) {
                    selectedSlot = ""
                    step = 3
                    availabilityVersion++
                }
            } finally {
                bookingLoading = false
            }
        }
    }

    val prompts = listOf("Elige tus servicios", "Elige tu peluquero", "Elige tu horario", "Confirma tu cita")
    val stepNames = listOf("Servicios", "Peluquero", "Horario", "Confirmar")
    val footerSummary = when (step) {
        1 -> if (selectedServiceItems.isEmpty()) "Selecciona un servicio" else "${selectedServiceItems.size} servicios · $selectedDuration min · ${money(selectedPrice)}"
        3 -> "${selectedDay?.let(::displayDay) ?: "Elige día"} · ${selectedSlotItem?.label ?: "Elige hora"} · ${money(selectedPrice)}"
        else -> if (!validContactPhone) "Escribe un teléfono válido" else "${selectedDay?.let(::displayDay).orEmpty()} · ${selectedSlotItem?.label.orEmpty()} · ${money(selectedPrice)}"
    }
    val footerButtonLabel = if (step == 4) "Confirmar cita" else "Confirmar"
    val footerButtonEnabled = when (step) {
        1 -> selectedServiceItems.isNotEmpty()
        3 -> dayKey.isNotBlank() && selectedSlotItem != null && !slotsLoading
        else -> selectedServiceItems.isNotEmpty() && selectedBarber != null && selectedDay != null && selectedSlotItem != null && validContactPhone && !bookingLoading
    }
    val showFooterAction = !loading && !confirmed && (step == 1 || step == 3 || step == 4)
    val onFooterAction: () -> Unit = {
        when (step) {
            1 -> { error = ""; step = 2 }
            3 -> { error = ""; step = 4 }
            4 -> submitBooking()
            else -> Unit
        }
    }

    ClubBackdrop {
        Box(Modifier.fillMaxSize()) {
          Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 9.dp, end = 20.dp, top = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                AppBackButton(onClick = { if (step > 1 && !confirmed) step-- else onBackToHome() })
                Column(Modifier.weight(1f)) {
                    Text("RESERVA DE CITA", color = colors.accent, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                    Text(if (confirmed) "Cita confirmada" else prompts[step - 1], color = colors.text, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            androidx.compose.foundation.lazy.LazyColumn(
                state = bookingListState,
                modifier = Modifier.weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 18.dp, top = 14.dp, end = 18.dp, bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                        stepNames.forEachIndexed { index, label ->
                            val active = step == index + 1
                            val done = step > index + 1
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(11.dp),
                                color = if (active) colors.accentSoft else colors.surface,
                                border = BorderStroke(1.dp, when { active -> colors.accent; done -> colors.success; else -> colors.border }),
                            ) {
                                Row(Modifier.padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                    Text(if (done) "✓" else "${index + 1}", color = if (active) colors.accent else colors.muted, fontSize = 9.sp, fontWeight = FontWeight.Black)
                                    Text(" $label", color = if (active) colors.text else colors.muted, fontSize = 8.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
                if (error.isNotBlank()) item { InlineNotice(error) }
                if (loading) item { InlineNotice("Cargando…", success = true) }
                if (!loading && !confirmed && step == 1) {
                    item { Text("Elige uno o varios servicios. Sumaremos el tiempo para buscar un horario que alcance para toda la cita.", color = colors.muted, fontSize = 12.sp, lineHeight = 18.sp) }
                    if (services.isEmpty()) item { InlineNotice("No hay servicios disponibles.", success = true) }
                    items(services.size) { index ->
                        val service = services[index]
                        val chosen = service.slug in selectedServices
                        ClubTactileSurface(
                            selected = chosen,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { selectService(service.slug) },
                        ) {
                            Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(service.category ?: "Servicio", color = colors.accent, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                    Text(service.name, color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    service.description?.let { Text(it, color = colors.muted, fontSize = 11.sp, lineHeight = 16.sp) }
                                }
                                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(money(service.price), color = colors.accent, fontSize = 13.sp, fontWeight = FontWeight.Black)
                                    Text("${service.durationMinutes} min", color = colors.muted, fontSize = 10.sp)
                                    if (chosen) Icon(Icons.Default.Check, null, tint = colors.success, modifier = Modifier.size(18.dp))
                                    else Text("Agregar", color = colors.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                if (!loading && !confirmed && step == 2) {
                    items(barbers.size) { index ->
                        val barber = barbers[index]
                        val chosen = barber.slug == barberSlug
                        ClubTactileSurface(
                            selected = chosen,
                            enabled = selectedServices.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                barberSlug = barber.slug
                                dayKey = ""
                                selectedSlot = ""
                                slots = emptyList()
                                error = ""
                            },
                        ) {
                            Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (!barber.photoPath.isNullOrBlank()) {
                                    AsyncImage(
                                        model = publicMediaUrl(barber.photoPath),
                                        contentDescription = barber.displayName,
                                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)),
                                        contentScale = ContentScale.Crop,
                                    )
                                } else {
                                    Surface(Modifier.size(48.dp), shape = RoundedCornerShape(12.dp), color = Color.Transparent) {
                                    Icon(Icons.Default.ContentCut, contentDescription = null, tint = colors.accent, modifier = Modifier.padding(13.dp))
                                    }
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(barber.displayName, color = colors.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(
                                        barber.specialties?.joinToString(", ").takeUnless { it.isNullOrBlank() }
                                            ?: barber.bio?.takeIf(String::isNotBlank)
                                            ?: "Peluquero LEGEND CLUB",
                                        color = colors.muted,
                                        fontSize = 11.sp,
                                        lineHeight = 16.sp,
                                    )
                                }
                                if (chosen) Icon(Icons.Default.Check, null, tint = colors.success)
                            }
                        }
                    }
                    if (barbers.isEmpty()) item { InlineNotice("No hay peluqueros disponibles.", success = true) }
                    item { ClubButton("Continuar", enabled = barberSlug.isNotBlank(), onClick = { error = ""; step = 3 }) }
                }
                if (!loading && !confirmed && step == 3) {
                    item {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            days.forEachIndexed { index, day ->
                                val reserved = day.key in reservedDays
                                val chosen = day.key == dayKey
                                ClubTactileSurface(
                                    selected = chosen,
                                    enabled = !reserved,
                                    modifier = Modifier.width(65.dp).heightIn(min = 79.dp),
                                    onClick = {
                                        if (!reserved) {
                                            dayKey = day.key
                                            selectedSlot = ""
                                            slots = emptyList()
                                            error = ""
                                        }
                                    },
                                ) {
                                    Column(Modifier.padding(7.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                        Text(if (reserved) "Con cita" else when (index) { 0 -> "Hoy"; 1 -> "Mañana"; else -> day.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale("es", "BO")).replace(".", "") }, color = if (chosen) colors.accent else colors.muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                        Text(day.date.dayOfMonth.toString(), color = if (chosen) colors.accent else colors.text, fontSize = 21.sp, fontWeight = FontWeight.Black)
                                        Text(day.date.month.getDisplayName(TextStyle.SHORT, Locale("es", "BO")).replace(".", ""), color = colors.muted, fontSize = 9.sp)
                                    }
                                }
                            }
                        }
                    }
                    if (dayKey.isNotBlank() && bookingClosed) item { InlineNotice("Reservas pausadas.", success = true) }
                    if (dayKey.isNotBlank() && !bookingClosed && selectedHours?.active != true) item { InlineNotice("El local está cerrado este día.", success = true) }
                    if (dayKey.isNotBlank() && selectedHours?.active == true && !bookingClosed) {
                        item {
                            GlassCard {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.Schedule, null, tint = colors.accent)
                                    Text("Jornada continua", color = colors.muted, fontSize = 11.sp)
                                    Spacer(Modifier.weight(1f))
                                    Text("${selectedHours.opensAt.take(5)}–${selectedHours.closesAt.take(5)}", color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Inicio de cita · $selectedDuration min", color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text("${slots.count { it.available }} disponibles${if (slots.any { !it.available }) " · ${slots.count { !it.available }} ocupados" else ""}", color = colors.muted, fontSize = 11.sp)
                                if (slotsLoading) InlineNotice("Buscando horarios…", success = true)
                                else if (slots.isEmpty()) InlineNotice("No hay horarios disponibles.", success = true)
                                else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    slots.forEach { slot ->
                                        val chosen = selectedSlot == slot.startsAt
                                        if (slot.available) ClubTactileSurface(
                                            selected = chosen,
                                            modifier = Modifier.width(76.dp).heightIn(min = 44.dp),
                                            onClick = { selectedSlot = slot.startsAt; error = "" },
                                        ) {
                                            Column(Modifier.padding(horizontal = 4.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text(slot.label, color = if (chosen) colors.accent else colors.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                            }
                                        } else {
                                            Surface(
                                                modifier = Modifier.width(76.dp).heightIn(min = 44.dp),
                                                shape = RoundedCornerShape(15.dp),
                                                color = colors.dangerSoft,
                                                border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.78f)),
                                            ) {
                                                Box(
                                                    Modifier.fillMaxWidth().heightIn(min = 44.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(slot.label, color = colors.danger, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (!loading && !confirmed && step == 4) {
                    item {
                        GlassCard {
                            BookingSummary("Servicios", selectedServiceItems.joinToString(" + ") { it.name })
                            BookingSummary("Peluquero", selectedBarber?.displayName.orEmpty())
                            BookingSummary("Fecha y hora", "${selectedDay?.let(::displayDay) ?: "Horario seleccionado"} · ${selectedSlotItem?.label.orEmpty()}")
                            BookingSummary("Duración total", "$selectedDuration min")
                            BookingSummary("Precio total", money(selectedPrice))
                        }
                    }
                    if (phoneOnProfile.isBlank() || phoneOnProfile.filter { it in '0'..'9' }.length !in 7..15) item {
                        ClubTextField("Número de teléfono", phone, { phone = it; error = "" }, placeholder = "Ej. 720 12345", keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone))
                    }
                }
                if (confirmed) {
                    item {
                        GlassCard {
                            Text("¡Nos vemos pronto!", color = colors.text, fontSize = 24.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                            BookingSummary("Servicios", selectedServiceItems.joinToString(" + ") { it.name })
                            BookingSummary("Peluquero", selectedBarber?.displayName.orEmpty())
                            BookingSummary("Fecha y hora", "${selectedDay?.let(::displayDay) ?: "Horario seleccionado"} · ${selectedSlotItem?.label.orEmpty()}")
                            BookingSummary("Duración", "$selectedDuration min")
                            BookingSummary("Precio total", money(selectedPrice))
                            ClubButton("Ver mi cuenta", onClick = onBackToHome)
                        }
                    }
                }
            }
          }
          AnimatedVisibility(
              visible = showFooterAction && bookingActionVisible,
              modifier = Modifier.align(Alignment.BottomCenter),
              enter = fadeIn(tween(170)) + slideInVertically(tween(170)) { it },
              exit = fadeOut(tween(130)) + slideOutVertically(tween(130)) { it },
          ) {
              BookingBottomAction(
                  summary = footerSummary,
                  buttonLabel = footerButtonLabel,
                  buttonEnabled = footerButtonEnabled,
                  buttonLoading = step == 4 && bookingLoading,
                  onClick = onFooterAction,
              )
          }
        }
    }
}

@Composable
private fun BookingBottomAction(
    summary: String,
    buttonLabel: String,
    buttonEnabled: Boolean,
    buttonLoading: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalClubColors.current
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
        shape = RoundedCornerShape(18.dp),
        color = clubGlassContainerColor(colors.glassSurface),
        border = BorderStroke(1.dp, colors.glassBorder),
        tonalElevation = 0.dp,
        shadowElevation = 12.dp,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 7.dp, top = 7.dp, bottom = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.ContentCut, null, tint = colors.accent, modifier = Modifier.size(17.dp))
                Text(summary, color = colors.text, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            ClubButton(
                text = buttonLabel,
                modifier = Modifier.weight(0.88f),
                enabled = buttonEnabled,
                loading = buttonLoading,
                onClick = onClick,
            )
        }
    }
}

@Composable
private fun BookingSummary(label: String, value: String) {
    val colors = LocalClubColors.current
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = colors.muted, fontSize = 11.sp)
        Text(value, modifier = Modifier.weight(1f), color = colors.text, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
    }
}

private fun zone(timezone: String): ZoneId = try { ZoneId.of(timezone) } catch (_: Exception) { ZoneId.of("America/La_Paz") }

private fun displayDay(day: BookingDay): String = when {
    day.date == LocalDate.now() -> "Hoy ${day.date.dayOfMonth} ${day.date.month.getDisplayName(TextStyle.SHORT, Locale("es", "BO"))}"
    day.date == LocalDate.now().plusDays(1) -> "Mañana ${day.date.dayOfMonth} ${day.date.month.getDisplayName(TextStyle.SHORT, Locale("es", "BO"))}"
    else -> "${day.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale("es", "BO"))} ${day.date.dayOfMonth} ${day.date.month.getDisplayName(TextStyle.SHORT, Locale("es", "BO"))}"
}.replace(".", "")

private fun money(value: Double): String = "Bs ${"%.2f".format(Locale.US, value)}"

private fun bookingFailureMessage(reason: Throwable): String {
    val raw = reason.message?.takeIf(String::isNotBlank)
        ?: reason.cause?.message?.takeIf(String::isNotBlank)
        ?: "No pudimos guardar la cita. Revisa los datos y vuelve a intentarlo."
    val serverMessage = Regex("\"message\"\\s*:\\s*\"([^\"]+)\"")
        .find(raw)
        ?.groupValues
        ?.getOrNull(1)
    val readableMessage = serverMessage
        ?: raw.substringBefore("\nCode:")
            .substringBefore("\nURL:")
            .substringBefore("\nHeaders:")
            .lineSequence()
            .firstOrNull()
            ?.trim()
            ?.takeIf(String::isNotBlank)
    if (readableMessage?.contains("diario de reservas", ignoreCase = true) == true) {
        return "Alcanzaste el límite diario de reservas."
    }
    return (readableMessage ?: "No pudimos guardar la cita. Revisa los datos y vuelve a intentarlo.")
        .replace("\\n", " ")
        .take(240)
}

private fun publicMediaUrl(path: String): String = if (path.startsWith("http://") || path.startsWith("https://")) path else
    "https://ggiajbauxczmqkylvjow.supabase.co/storage/v1/object/public/public-media/${path.split('/').joinToString("/") { java.net.URLEncoder.encode(it, Charsets.UTF_8.name()).replace("+", "%20") }}"
