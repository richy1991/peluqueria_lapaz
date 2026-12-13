package com.legendclub.barberia.feature.barber

import com.legendclub.barberia.ui.components.clubGlassContainerColor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import com.legendclub.barberia.ui.icons.filled.AccountBalanceWallet
import com.legendclub.barberia.ui.icons.filled.History
import androidx.compose.material.icons.filled.Star
import com.legendclub.barberia.ui.components.LiquidGlassAlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legendclub.barberia.data.RoleRepository
import com.legendclub.barberia.data.ScreenSnapshotCache
import com.legendclub.barberia.data.parseBusinessInstant
import com.legendclub.barberia.data.SupabaseClientProvider
import com.legendclub.barberia.ui.components.BarberNavigationBar
import com.legendclub.barberia.ui.components.ClubBackdrop
import com.legendclub.barberia.ui.components.ClubButton
import com.legendclub.barberia.ui.components.ClubCascadeItem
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
private data class EarningSaleItem(
    @SerialName("name_snapshot") val nameSnapshot: String? = null,
    val quantity: Int = 1,
)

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
    @SerialName("reimbursement_amount") val reimbursementAmount: Double = 0.0,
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
    val context = LocalContext.current
    val userId = SupabaseClientProvider.client.auth.currentSessionOrNull()?.user?.id.orEmpty()
    val snapshotKey = remember(userId) { ScreenSnapshotCache.key("barber-balance", userId) }
    var data by remember(userId) { mutableStateOf(ScreenSnapshotCache.peek(snapshotKey, BarberBalanceData.serializer())) }
    var loading by rememberSaveable(userId) { mutableStateOf(data == null) }
    var error by rememberSaveable { mutableStateOf("") }
    var refreshKey by rememberSaveable { mutableStateOf(0) }
    var showAllEarnings by rememberSaveable { mutableStateOf(false) }
    var expandedHistory by rememberSaveable { mutableStateOf("") }
    var showPayoutDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(userId, refreshKey) {
        error = ""
        if (data == null) data = ScreenSnapshotCache.read(context, snapshotKey, BarberBalanceData.serializer())
        if (!ScreenSnapshotCache.needsRefresh(snapshotKey)) {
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
            }.decodeList<BarberBalanceSettings>().firstOrNull()?.timezone ?: "America/La_Paz"
            val monthStart = ZonedDateTime.now(ZoneId.of(timezone)).withDayOfMonth(1).toLocalDate().atStartOfDay(ZoneId.of(timezone)).toInstant().toString()
            val result = coroutineScope {
                val earnings = async {
                    supabase.from("barber_earnings").select(columns = Columns.raw(
                        "id,kind,base_amount,rate_percent,amount,status,created_at,sale_items(name_snapshot,quantity)",
                    )) {
                        filter { eq("barber_id", barber.id) }
                        order("created_at", Order.DESCENDING)
                        limit(50)
                    }.decodeList<BarberEarning>()
                }
                val allEarnings = async {
                    supabase.from("barber_earnings").select(columns = Columns.raw(
                        "id,kind,base_amount,rate_percent,amount,status,created_at,sale_items(quantity)",
                    )) {
                        filter { eq("barber_id", barber.id) }
                        order("created_at", Order.DESCENDING)
                    }.decodeList<BarberEarning>()
                }
                val payouts = async {
                    supabase.from("payouts").select(columns = Columns.list(
                        "id", "period_start", "period_end", "commission_amount", "incentive_amount", "reimbursement_amount", "deduction_amount", "total_amount", "status", "paid_at",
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
                BarberBalanceData(earnings.await(), allEarnings.await(), payouts.await(), discounts.await(), timezone)
            }
            data = result
            ScreenSnapshotCache.write(context, snapshotKey, result, BarberBalanceData.serializer())
            ScreenSnapshotCache.markRefreshed(snapshotKey)
        } catch (reason: Exception) {
            error = reason.message ?: "No se pudo cargar tu balance. Revisa tu conexión."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(snapshotKey) {
        ScreenSnapshotCache.invalidations(snapshotKey).collect { refreshKey++ }
    }

    val totalEarnings = data?.allEarnings.orEmpty().filter { it.status != "reversed" }
    val serviceCommission = totalEarnings.filter { it.kind == "service_commission" }.sumOf { it.amount }
    val productCommission = totalEarnings.filter { it.kind == "product_incentive" }.sumOf { it.amount }
    val balanceZone = remember(data?.timezone) { runCatching { ZoneId.of(data?.timezone ?: "America/La_Paz") }.getOrDefault(ZoneId.of("America/La_Paz")) }
    val today = LocalDate.now(balanceZone)
    val todayEarnings = totalEarnings.filter { parseBusinessInstant(it.createdAt)?.atZone(balanceZone)?.toLocalDate() == today }
    val servicesToday = todayEarnings.count { it.kind == "service_commission" }
    val productsToday = todayEarnings.filter { it.kind == "product_incentive" }.sumOf { it.saleItem?.quantity ?: 1 }

    ClubBackdrop(floatingPageHeader = true) {
        Column(Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 19.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item { PageHeading("CONTROL PERSONAL", "Balance económico", "Comisiones acumuladas por servicios y ventas.") }
                if (error.isNotBlank()) item { InlineNotice(error) }
                if (loading && data == null) item { InlineNotice("Cargando tu balance...", success = true) }
                if (data != null) {
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ClubCascadeItem(Modifier.weight(1f)) {
                                CommissionAmountCard("Comisión por servicio", formatMoney(serviceCommission), Modifier.fillMaxWidth(), colors)
                            }
                            ClubCascadeItem(Modifier.weight(1f)) {
                                CommissionAmountCard("Comisión por venta", formatMoney(productCommission), Modifier.fillMaxWidth(), colors)
                            }
                        }
                    }
                    item {
                        ClubCascadeItem {
                            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            BalanceHeading(Icons.Default.History, "Movimientos recientes", "$servicesToday servicios · $productsToday productos hoy")
                            BalanceActionButton(
                                text = if (expandedHistory == "movements") "Ocultar movimientos" else "Ver movimientos",
                                onClick = { expandedHistory = if (expandedHistory == "movements") "" else "movements" },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            AnimatedVisibility(visible = expandedHistory == "movements") {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    HorizontalDivider(color = colors.glassBorder)
                                    val earningsToShow = data!!.earnings.let { if (showAllEarnings) it else it.take(5) }
                                    if (earningsToShow.isEmpty()) Text("Aún no existen comisiones registradas.", color = colors.muted, fontSize = 12.sp)
                                    earningsToShow.forEach { earning ->
                                        BalanceMovementCard(
                                            title = earning.saleItem?.nameSnapshot ?: earningKindLabel(earning.kind),
                                            detail = "${earningKindLabel(earning.kind)} · ${earningStatusLabel(earning.status)}",
                                            amount = formatMoney(earning.amount),
                                            timestamp = formatBalanceDate(earning.createdAt, data!!.timezone),
                                            colors = colors,
                                        )
                                    }
                                    if (data!!.earnings.size > 5) BalanceActionButton(
                                        text = if (showAllEarnings) "Mostrar menos" else "Ver todos los movimientos",
                                        onClick = { showAllEarnings = !showAllEarnings },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                            }
                        }
                    }
                    item {
                        ClubCascadeItem {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Liquidaciones", color = colors.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                    Text("Historial de pagos", color = colors.muted, fontSize = 11.sp)
                                }
                                BalanceActionButton(
                                    text = "Ver tabla",
                                    onClick = { expandedHistory = ""; showPayoutDialog = true },
                                )
                            }
                        }
                    }
                    item {
                        GlassCard {
                            BalanceHeading(Icons.Default.Star, "Descuentos compartidos", "Descuentos asumidos este mes.")
                            AnimatedVisibility(visible = expandedHistory == "discounts") {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    if (data!!.discounts.isEmpty()) Text("Este mes todavía no asumiste descuentos.", color = colors.muted, fontSize = 12.sp)
                                    data!!.discounts.forEach { discount ->
                                        BalanceRow(
                                            title = discount.nameSnapshot,
                                            detail = "Base ${formatMoney(discount.eligibleBase)} · descuento ${formatMoney(discount.discountAmount)} · ${formatBalanceDate(discount.createdAt, data!!.timezone)}",
                                            amount = "Tú ${formatMoney(discount.barberDiscountShare)} · Local ${formatMoney(discount.businessDiscountShare)}",
                                            colors = colors,
                                        )
                                    }
                                }
                            }
                            BalanceActionButton(
                                text = if (expandedHistory == "discounts") "Ocultar descuentos" else "Ver descuentos",
                                onClick = { expandedHistory = if (expandedHistory == "discounts") "" else "discounts" },
                                modifier = Modifier.fillMaxWidth(),
                            )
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

    if (showPayoutDialog) LiquidGlassAlertDialog(
        onDismissRequest = { showPayoutDialog = false },
        title = { Text("Liquidaciones") },
        text = {
            if (data?.payouts.isNullOrEmpty()) {
                Text("Aún no hay liquidaciones registradas.", color = colors.muted)
            } else {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        data!!.payouts.forEach { payout ->
                            PayoutSummaryCard(payout, data!!.timezone, colors)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { showPayoutDialog = false }) {
                Text("Cerrar")
            }
        },
        containerColor = clubGlassContainerColor(colors.glassSurface),
        titleContentColor = colors.text,
        textContentColor = colors.muted,
    )
}

@Serializable
private data class BarberBalanceData(
    val earnings: List<BarberEarning>,
    val allEarnings: List<BarberEarning>,
    val payouts: List<BarberPayout>,
    val discounts: List<BarberDiscount>,
    val timezone: String,
)

@Composable
private fun BalanceActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalClubColors.current
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = colors.raised,
        contentColor = colors.text,
        border = BorderStroke(1.dp, colors.border),
        shadowElevation = 0.dp,
    ) {
        Box(
            Modifier.heightIn(min = 44.dp).padding(horizontal = 14.dp),
            contentAlignment = androidx.compose.ui.Alignment.Center,
        ) {
            Text(text, color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun CommissionAmountCard(label: String, value: String, modifier: Modifier, colors: ClubColors) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(15.dp),
        color = clubGlassContainerColor(colors.glassSurface),
        contentColor = colors.text,
        border = BorderStroke(1.dp, colors.glassBorder),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 13.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(label, color = colors.muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, minLines = 2, lineHeight = 13.sp)
            Text(value, color = colors.accent, fontSize = 17.sp, fontWeight = FontWeight.Black, maxLines = 1)
        }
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

@Composable
private fun BalanceMovementCard(
    title: String,
    detail: String,
    amount: String,
    timestamp: String,
    colors: ClubColors,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(15.dp),
        color = clubGlassContainerColor(colors.glassSurface),
        border = BorderStroke(1.dp, colors.glassBorder),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                Text(detail, color = colors.muted, fontSize = 10.sp, lineHeight = 14.sp)
                Text(timestamp, color = colors.muted, fontSize = 10.sp, fontWeight = FontWeight.Medium)
            }
            Text(amount, color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1)
        }
    }
}

@Composable
private fun PayoutSummaryCard(payout: BarberPayout, timezone: String, colors: ClubColors) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(15.dp),
        color = clubGlassContainerColor(colors.glassSurface),
        border = BorderStroke(1.dp, colors.glassBorder),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "${formatBalancePeriod(payout.periodStart, timezone)} – ${formatBalancePeriod(payout.periodEnd, timezone)}",
                        color = colors.text,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    payout.paidAt?.let { Text("Pagada · ${formatBalanceDate(it, timezone)}", color = colors.muted, fontSize = 10.sp) }
                }
                Text(payoutStatusLabel(payout.status), color = colors.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            HorizontalDivider(color = colors.glassBorder)
            PayoutAmountRow("Comisión por servicio", payout.commissionAmount, colors)
            PayoutAmountRow("Comisión por venta", payout.incentiveAmount, colors)
            PayoutAmountRow("Reembolsos", payout.reimbursementAmount, colors)
            PayoutAmountRow("Descuentos", -payout.deductionAmount, colors)
            HorizontalDivider(color = colors.glassBorder)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Total", color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(formatMoney(payout.totalAmount), color = colors.accent, fontSize = 13.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}

@Composable
private fun PayoutAmountRow(label: String, amount: Double, colors: ClubColors) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = colors.muted, fontSize = 11.sp)
        Text(formatMoney(amount), color = colors.text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun formatMoney(value: Double) = "Bs ${"%.2f".format(Locale.US, value)}"

private fun formatBalanceDate(value: String, timezone: String): String = runCatching {
    DateTimeFormatter.ofPattern("d MMM · HH:mm", Locale("es", "BO"))
        .withZone(ZoneId.of(timezone)).format(Instant.parse(value))
}.getOrDefault("Fecha no disponible")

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
