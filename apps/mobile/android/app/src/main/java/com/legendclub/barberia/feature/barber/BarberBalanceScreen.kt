package com.legendclub.barberia.feature.barber

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import com.legendclub.barberia.ui.icons.filled.AccountBalanceWallet
import com.legendclub.barberia.ui.icons.filled.History
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legendclub.barberia.data.RoleRepository
import com.legendclub.barberia.data.SupabaseClientProvider
import com.legendclub.barberia.ui.components.BarberNavigationBar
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
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

@Serializable
private data class BarberBalanceSettings(val timezone: String? = null)

@Serializable
private data class EarningSaleItem(@SerialName("name_snapshot") val nameSnapshot: String? = null)

@Serializable
private data class BarberEarning(
    val id: String,
    val kind: String,
    @SerialName("base_amount") val baseAmount: Double = 0.0,
    @SerialName("rate_percent") val ratePercent: Double = 0.0,
    val amount: Double = 0.0,
    val status: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("sale_items") val saleItem: EarningSaleItem? = null,
)

@Serializable
private data class BarberPayout(
    val id: String,
    @SerialName("period_start") val periodStart: String,
    @SerialName("period_end") val periodEnd: String,
    @SerialName("commission_amount") val commissionAmount: Double = 0.0,
    @SerialName("incentive_amount") val incentiveAmount: Double = 0.0,
    @SerialName("deduction_amount") val deductionAmount: Double = 0.0,
    @SerialName("total_amount") val totalAmount: Double = 0.0,
    val status: String,
    @SerialName("paid_at") val paidAt: String? = null,
)

@Serializable
private data class BarberDiscount(
    val id: String,
    @SerialName("name_snapshot") val nameSnapshot: String,
    @SerialName("eligible_base") val eligibleBase: Double = 0.0,
    @SerialName("discount_amount") val discountAmount: Double = 0.0,
    @SerialName("barber_discount_share") val barberDiscountShare: Double = 0.0,
    @SerialName("business_discount_share") val businessDiscountShare: Double = 0.0,
    @SerialName("created_at") val createdAt: String,
)

@Composable
fun BarberBalanceScreen(onNavigate: (String) -> Unit) {
    val colors = LocalClubColors.current
    val userId = SupabaseClientProvider.client.auth.currentSessionOrNull()?.user?.id.orEmpty()
    var data by remember(userId) { mutableStateOf<BarberBalanceData?>(null) }
    var loading by rememberSaveable(userId) { mutableStateOf(true) }
    var error by rememberSaveable { mutableStateOf("") }
    var refreshKey by rememberSaveable { mutableStateOf(0) }

    LaunchedEffect(userId, refreshKey) {
        loading = true
        error = ""
        try {
            val barber = RoleRepository.activeBarber() ?: error("No se encontró tu perfil de peluquero.")
            val supabase = SupabaseClientProvider.client
            val timezone = supabase.from("business_settings").select(columns = Columns.list("timezone")) {
                filter { eq("id", true) }
                limit(1)
            }.decodeList<BarberBalanceSettings>().firstOrNull()?.timezone ?: "America/La_Paz"
            val monthStart = ZonedDateTime.now(ZoneId.of(timezone)).withDayOfMonth(1).toLocalDate().atStartOfDay(ZoneId.of(timezone)).toInstant().toString()
            val result = coroutineScope {
                val earnings = async {
                    supabase.from("barber_earnings").select(columns = Columns.raw(
                        "id,kind,base_amount,rate_percent,amount,status,created_at,sale_items(name_snapshot)",
                    )) {
                        filter { eq("barber_id", barber.id) }
                        order("created_at", Order.DESCENDING)
                        limit(50)
                    }.decodeList<BarberEarning>()
                }
                val monthEarnings = async {
                    supabase.from("barber_earnings").select(columns = Columns.list("id", "kind", "base_amount", "rate_percent", "amount", "status", "created_at")) {
                        filter { eq("barber_id", barber.id); gte("created_at", monthStart) }
                        order("created_at", Order.DESCENDING)
                    }.decodeList<BarberEarning>()
                }
                val payouts = async {
                    supabase.from("payouts").select(columns = Columns.list(
                        "id", "period_start", "period_end", "commission_amount", "incentive_amount", "deduction_amount", "total_amount", "status", "paid_at",
                    )) {
                        filter { eq("barber_id", barber.id) }
                        order("created_at", Order.DESCENDING)
                        limit(20)
                    }.decodeList<BarberPayout>()
                }
                val discounts = async {
                    supabase.from("discount_applications").select(columns = Columns.list(
                        "id", "name_snapshot", "eligible_base", "discount_amount", "barber_discount_share", "business_discount_share", "created_at",
                    )) {
                        filter { eq("barber_id", barber.id); gte("created_at", monthStart) }
                        order("created_at", Order.DESCENDING)
                        limit(30)
                    }.decodeList<BarberDiscount>()
                }
                BarberBalanceData(earnings.await(), monthEarnings.await(), payouts.await(), discounts.await(), timezone)
            }
            data = result
        } catch (reason: Exception) {
            error = reason.message ?: "No se pudo cargar tu balance. Revisa tu conexión."
        } finally {
            loading = false
        }
    }

    val pending = data?.earnings.orEmpty().filter { it.status in setOf("pending", "approved") }.sumOf { it.amount }
    val products = data?.monthEarnings.orEmpty().filter { it.kind == "product_incentive" }
    val productSales = products.sumOf { it.baseAmount }
    val productCommission = products.sumOf { it.amount }

    ClubBackdrop(floatingPageHeader = true) {
        Column(Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 19.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp),
            ) {
                item { PageHeading("CONTROL PERSONAL", "Balance económico", "Revisa tus comisiones, incentivos y liquidaciones.") }
                if (error.isNotBlank()) item { InlineNotice(error) }
                if (loading && data == null) item { InlineNotice("Cargando tu balance…", success = true) }
                if (data != null) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            BalanceStat("Liquidación pendiente", formatMoney(pending), "Saldo por recibir", colors)
                            BalanceStat("Productos vendidos", formatMoney(productSales), "Este mes", colors)
                            BalanceStat("Incentivo por productos", formatMoney(productCommission), "Bs 5 por unidad vendida", colors)
                        }
                    }
                    item {
                        GlassCard {
                            BalanceHeading(Icons.Default.AccountBalanceWallet, "Comisiones económicas", "Este registro es independiente de los puntos de fidelidad.")
                            if (data!!.earnings.isEmpty()) Text("Aún no existen comisiones registradas.", color = colors.muted, fontSize = 12.sp)
                            data!!.earnings.forEach { item ->
                                BalanceRow(
                                    title = item.saleItem?.nameSnapshot ?: earningKindLabel(item.kind),
                                    detail = "${earningKindLabel(item.kind)} · ${earningStatusLabel(item.status)} · ${formatBalanceDate(item.createdAt, data!!.timezone)}",
                                    amount = formatMoney(item.amount),
                                    colors = colors,
                                )
                            }
                        }
                    }
                    item {
                        GlassCard {
                            BalanceHeading(Icons.Default.Star, "Descuentos compartidos", "Desglose de descuentos asumidos por ti y por el local este mes.")
                            if (data!!.discounts.isEmpty()) Text("Este mes todavía no asumiste descuentos.", color = colors.muted, fontSize = 12.sp)
                            data!!.discounts.forEach { item ->
                                BalanceRow(
                                    title = item.nameSnapshot,
                                    detail = "Base ${formatMoney(item.eligibleBase)} · descuento ${formatMoney(item.discountAmount)} · ${formatBalanceDate(item.createdAt, data!!.timezone)}",
                                    amount = "Tú ${formatMoney(item.barberDiscountShare)} · Local ${formatMoney(item.businessDiscountShare)}",
                                    colors = colors,
                                )
                            }
                        }
                    }
                    item {
                        GlassCard {
                            BalanceHeading(Icons.Default.History, "Liquidaciones", "Pagos preparados o completados por administración.")
                            if (data!!.payouts.isEmpty()) Text("Aún no existen liquidaciones.", color = colors.muted, fontSize = 12.sp)
                            data!!.payouts.forEach { item ->
                                BalanceRow(
                                    title = "${formatBalancePeriod(item.periodStart, data!!.timezone)} – ${formatBalancePeriod(item.periodEnd, data!!.timezone)}",
                                    detail = "Servicios ${formatMoney(item.commissionAmount)} · incentivo ${formatMoney(item.incentiveAmount)} · ${payoutStatusLabel(item.status)}" +
                                        (item.paidAt?.let { " · Pagada ${formatBalanceDate(it, data!!.timezone)}" } ?: ""),
                                    amount = formatMoney(item.totalAmount),
                                    colors = colors,
                                )
                            }
                        }
                    }
                    if (error.isNotBlank()) item { ClubButton("Reintentar", secondary = true, onClick = { refreshKey++ }) }
                }
            }
            BarberNavigationBar(active = "balance", onNavigate = { key ->
                onNavigate(when (key) { "agenda" -> "barber-home"; "perfil" -> "barber-profile"; "trabajos" -> "barber-works"; else -> "barber-balance" })
            })
        }
    }
}

private data class BarberBalanceData(
    val earnings: List<BarberEarning>,
    val monthEarnings: List<BarberEarning>,
    val payouts: List<BarberPayout>,
    val discounts: List<BarberDiscount>,
    val timezone: String,
)

@Composable
private fun BalanceStat(label: String, value: String, hint: String, colors: ClubColors) {
    GlassCard {
        Text(label, color = colors.muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text(value, color = colors.accent, fontSize = 24.sp, fontWeight = FontWeight.Black)
        Text(hint, color = colors.muted, fontSize = 10.sp)
    }
}

@Composable
private fun BalanceHeading(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String) {
    val colors = LocalClubColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        androidx.compose.material3.Icon(icon, null, tint = colors.accent)
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = colors.muted, fontSize = 11.sp, lineHeight = 16.sp)
        }
    }
}

@Composable
private fun BalanceRow(title: String, detail: String, amount: String, colors: ClubColors) {
    Column(Modifier.fillMaxWidth().padding(top = 11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
        Text(detail, color = colors.muted, fontSize = 10.sp, lineHeight = 15.sp)
        Text(amount, modifier = Modifier.fillMaxWidth(), color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Black)
    }
}

private fun formatMoney(value: Double) = "Bs ${"%.2f".format(Locale.US, value)}"

private fun formatBalanceDate(value: String, timezone: String): String = runCatching {
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale("es", "BO"))
        .withZone(ZoneId.of(timezone)).format(Instant.parse(value))
}.getOrDefault(value)

private fun formatBalancePeriod(value: String, timezone: String): String = runCatching {
    val local = LocalDate.parse(value).atTime(12, 0).atZone(ZoneId.of(timezone))
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale("es", "BO")).format(local)
}.getOrDefault(value)

private fun earningKindLabel(kind: String) = when (kind) {
    "product_incentive" -> "Venta de producto"
    "service_commission" -> "Servicio"
    else -> kind
}

private fun earningStatusLabel(status: String) = when (status) {
    "pending" -> "Pendiente"
    "approved" -> "Aprobada"
    "paid" -> "Pagada"
    "reversed" -> "Revertida"
    else -> status
}

private fun payoutStatusLabel(status: String) = when (status) {
    "draft" -> "Preparada"
    "approved" -> "Aprobada"
    "paid" -> "Pagada"
    "canceled" -> "Cancelada"
    else -> status
}
