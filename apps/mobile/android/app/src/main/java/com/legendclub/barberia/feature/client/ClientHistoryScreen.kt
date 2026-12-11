package com.legendclub.barberia.feature.client

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legendclub.barberia.data.ScreenSnapshotCache
import com.legendclub.barberia.data.SupabaseClientProvider
import com.legendclub.barberia.data.parseBusinessInstant
import com.legendclub.barberia.ui.components.AppBackButton
import com.legendclub.barberia.ui.components.ClientNavigationBar
import com.legendclub.barberia.ui.components.ClubBackdrop
import com.legendclub.barberia.ui.components.ClubButton
import com.legendclub.barberia.ui.components.GlassCard
import com.legendclub.barberia.ui.components.InlineNotice
import com.legendclub.barberia.ui.components.PageHeading
import com.legendclub.barberia.ui.theme.ClubColors
import com.legendclub.barberia.ui.theme.LocalClubColors
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private const val HistoryPageSize = 500L

@Serializable
private data class HistoryBarberName(@SerialName("display_name") val displayName: String? = null)

@Serializable
private data class AppointmentHistory(
    val id: String,
    @SerialName("starts_at") val startsAt: String,
    val status: String,
    @SerialName("price_snapshot") val priceSnapshot: Double = 0.0,
    @SerialName("service_name_snapshot") val serviceNameSnapshot: String,
    @SerialName("barber_name_snapshot") val barberNameSnapshot: String? = null,
    @SerialName("barber_profiles") val barberProfiles: List<HistoryBarberName>? = null,
)

@Serializable
private data class ServiceHistoryItem(
    val id: String,
    @SerialName("item_type") val itemType: String,
    @SerialName("name_snapshot") val nameSnapshot: String,
    val quantity: Int = 1,
    @SerialName("unit_price_snapshot") val unitPriceSnapshot: Double = 0.0,
)

@Serializable
private data class ServiceHistorySale(
    val id: String,
    val status: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("sale_items") val saleItems: List<ServiceHistoryItem> = emptyList(),
)

@Serializable
private data class ProductHistoryName(val name: String? = null)

@Serializable
private data class ProductReservationHistory(
    val id: String,
    val quantity: Int = 1,
    @SerialName("price_snapshot") val priceSnapshot: Double = 0.0,
    val status: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("expires_at") val expiresAt: String,
    val products: List<ProductHistoryName>? = null,
)

@Serializable
private data class HistorySettings(val timezone: String? = null)

@Composable
fun ClientHistoryScreen(onNavigate: (String) -> Unit, onBack: () -> Unit) {
    val colors = LocalClubColors.current
    val supabase = SupabaseClientProvider.client
    val userId = supabase.auth.currentSessionOrNull()?.user?.id.orEmpty()
    val snapshotKey = remember(userId) { ScreenSnapshotCache.key("client-history", userId) }
    var appointments by remember(userId) { mutableStateOf<List<AppointmentHistory>>(emptyList()) }
    var sales by remember(userId) { mutableStateOf<List<ServiceHistorySale>>(emptyList()) }
    var reservations by remember(userId) { mutableStateOf<List<ProductReservationHistory>>(emptyList()) }
    var timezone by rememberSaveable(userId) { mutableStateOf("America/La_Paz") }
    var loadedAt by rememberSaveable { mutableStateOf(0L) }
    var loading by rememberSaveable(userId) { mutableStateOf(true) }
    var error by rememberSaveable { mutableStateOf("") }
    var refreshKey by rememberSaveable { mutableStateOf(0) }

    LaunchedEffect(userId) {
        ScreenSnapshotCache.tableChanges(userId).collect { table ->
            if (table == null || table in setOf("appointments", "business_settings", "product_reservations", "sales")) refreshKey++
        }
    }

    LaunchedEffect(userId, refreshKey) {
        loading = true
        error = ""
        try {
            check(userId.isNotBlank()) { "Inicia sesión para consultar tu historial." }
            appointments = loadHistoryPages { from, to ->
                supabase.from("appointments").select(columns = Columns.raw(
                    "id,starts_at,status,price_snapshot,service_name_snapshot,barber_name_snapshot,barber_profiles!appointments_barber_id_fkey(display_name)",
                )) {
                    filter { eq("client_id", userId) }
                    order("starts_at", Order.DESCENDING)
                    order("id", Order.DESCENDING)
                    range(from..to)
                }.decodeList<AppointmentHistory>()
            }
            sales = loadHistoryPages { from, to ->
                supabase.from("sales").select(columns = Columns.raw(
                    "id,status,created_at,sale_items(id,item_type,name_snapshot,quantity,unit_price_snapshot)",
                )) {
                    filter { eq("client_id", userId) }
                    order("created_at", Order.DESCENDING)
                    order("id", Order.DESCENDING)
                    range(from..to)
                }.decodeList<ServiceHistorySale>()
            }
            reservations = loadHistoryPages { from, to ->
                supabase.from("product_reservations").select(columns = Columns.raw(
                    "id,quantity,price_snapshot,status,created_at,expires_at,products(name)",
                )) {
                    filter { eq("client_id", userId) }
                    order("created_at", Order.DESCENDING)
                    order("id", Order.DESCENDING)
                    range(from..to)
                }.decodeList<ProductReservationHistory>()
            }
            timezone = supabase.from("business_settings").select(columns = Columns.list("timezone")) {
                filter { eq("id", true) }
                limit(1)
            }.decodeList<HistorySettings>().firstOrNull()?.timezone ?: "America/La_Paz"
            loadedAt = System.currentTimeMillis()
        } catch (reason: Exception) {
            error = reason.message ?: "No se pudo cargar tu historial. Revisa tu conexión."
        } finally {
            loading = false
            ScreenSnapshotCache.markRefreshed(snapshotKey)
        }
    }

    val serviceItems = sales.flatMap { sale -> sale.saleItems.filter { it.itemType == "service" }.map { sale to it } }
    ClubBackdrop(floatingPageHeader = true) {
        Column(Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp),
            ) {
                item { AppBackButton(onBack) }
                item { PageHeading("ACTIVIDAD DE LA CUENTA", "Mi historial", "Consulta tus citas, servicios y apartados, incluso los que fueron cancelados.") }
                if (error.isNotBlank()) item { InlineNotice(error) }
                if (loading && appointments.isEmpty() && sales.isEmpty() && reservations.isEmpty()) item { InlineNotice("Cargando tu historial…", success = true) }
                item {
                    GlassCard {
                        HistorySectionHeading("Citas", "Reservas de servicios y su estado.")
                        if (appointments.isEmpty()) Text("Aún no tienes citas. Cuando reserves un servicio aparecerá aquí, aunque luego se cancele.", color = colors.muted, fontSize = 12.sp)
                        else appointments.forEach { appointment ->
                            HistoryEntry(
                                title = appointment.serviceNameSnapshot,
                                status = appointment.status,
                                date = formatHistoryDate(appointment.startsAt, timezone, withTime = true),
                                detail = appointment.barberProfiles?.firstOrNull()?.displayName ?: appointment.barberNameSnapshot ?: "Peluquero",
                                amount = appointment.priceSnapshot,
                                colors = colors,
                            )
                        }
                    }
                }
                item {
                    GlassCard {
                        HistorySectionHeading("Servicios cobrados", "Servicios registrados en caja.")
                        if (serviceItems.isEmpty()) Text("Aún no tienes servicios cobrados.", color = colors.muted, fontSize = 12.sp)
                        else serviceItems.forEach { (sale, item) ->
                            HistoryEntry(
                                title = item.nameSnapshot + if (item.quantity > 1) " ×${item.quantity}" else "",
                                status = sale.status,
                                date = formatHistoryDate(sale.createdAt, timezone, withTime = false),
                                detail = "Servicio",
                                amount = item.unitPriceSnapshot * item.quantity,
                                colors = colors,
                            )
                        }
                    }
                }
                item {
                    GlassCard {
                        HistorySectionHeading("Apartados de productos", "Incluye productos retirados, vencidos y cancelados.")
                        if (reservations.isEmpty()) Text("Aún no tienes apartados.", color = colors.muted, fontSize = 12.sp)
                        else reservations.forEach { reservation ->
                            val expired = reservation.status == "reserved" && runCatching { Instant.parse(reservation.expiresAt).toEpochMilli() <= loadedAt }.getOrDefault(false)
                            HistoryEntry(
                                title = (reservation.products?.firstOrNull()?.name ?: "Producto") + if (reservation.quantity > 1) " ×${reservation.quantity}" else "",
                                status = if (expired) "expired" else reservation.status,
                                date = formatHistoryDate(reservation.createdAt, timezone, withTime = false),
                                detail = "Apartado de producto",
                                amount = reservation.priceSnapshot * reservation.quantity,
                                colors = colors,
                            )
                        }
                    }
                }
                if (error.isNotBlank()) item { ClubButton("Reintentar", secondary = true, onClick = { refreshKey++ }) }
            }
            ClientNavigationBar(active = "perfil", onNavigate = { key ->
                val route = when (key) {
                    "inicio" -> "client-home"
                    "productos" -> "client-products"
                    "puntos" -> "client-points"
                    else -> "client-profile"
                }
                onNavigate(route)
            })
        }
    }
}

private suspend fun <T> loadHistoryPages(loadPage: suspend (Long, Long) -> List<T>): List<T> {
    val output = mutableListOf<T>()
    var start = 0L
    while (true) {
        val page = loadPage(start, start + HistoryPageSize - 1)
        output += page
        if (page.size.toLong() < HistoryPageSize) return output
        start += HistoryPageSize
    }
}

@Composable
private fun HistorySectionHeading(title: String, subtitle: String) {
    val colors = LocalClubColors.current
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = colors.muted, fontSize = 11.sp, lineHeight = 16.sp)
    }
}

@Composable
private fun HistoryEntry(title: String, status: String, date: String, detail: String, amount: Double, colors: ClubColors) {
    val good = status in setOf("completed", "paid", "collected", "confirmed")
    val bad = status in setOf("canceled", "no_show", "refunded", "expired")
    val statusColor = if (good) colors.success else if (bad) colors.danger else colors.accent
    val statusBackground = if (good) colors.successSoft else if (bad) colors.dangerSoft else colors.accentSoft
    Column(
        Modifier.fillMaxWidth().padding(top = 11.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, modifier = Modifier.weight(1f), color = colors.text, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.ExtraBold)
            Surface(shape = RoundedCornerShape(999.dp), color = statusBackground) {
                Text(historyStatusLabel(status), modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp), color = statusColor, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Text(date, color = colors.muted, fontSize = 11.sp, lineHeight = 16.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(detail, modifier = Modifier.weight(1f), color = colors.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Bs ${"%.2f".format(Locale.US, amount)}", color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.End)
        }
    }
}

private fun historyStatusLabel(status: String): String = when (status) {
    "requested" -> "Solicitada"
    "confirmed" -> "Confirmada"
    "in_progress" -> "En curso"
    "pending_payment" -> "En caja"
    "pending_client_confirmation" -> "Confirma cambio"
    "needs_reschedule" -> "Reprogramar"
    "completed" -> "Completada"
    "canceled" -> "Cancelada"
    "no_show" -> "Inasistencia"
    "paid" -> "Pagado"
    "refunded" -> "Reembolsado"
    "reserved" -> "Apartado"
    "collected" -> "Retirado"
    "expired" -> "Vencido"
    "draft" -> "En proceso"
    else -> status
}

private fun formatHistoryDate(value: String, timezone: String, withTime: Boolean): String {
    val instant = parseBusinessInstant(value) ?: return "Fecha no disponible"
    val zone = runCatching { ZoneId.of(timezone) }.getOrDefault(ZoneId.of("America/La_Paz"))
    val formatter = if (withTime) DateTimeFormatter.ofLocalizedDateTime(FormatStyle.FULL, FormatStyle.SHORT)
    else DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    return formatter
        .withLocale(Locale("es", "BO"))
        .withZone(zone)
        .format(instant)
}
