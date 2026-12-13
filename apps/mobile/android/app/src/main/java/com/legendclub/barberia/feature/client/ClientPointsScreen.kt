package com.legendclub.barberia.feature.client

import com.legendclub.barberia.ui.components.clubGlassContainerBorder
import com.legendclub.barberia.ui.components.clubGlassContainerColor
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import com.legendclub.barberia.ui.icons.filled.CardGiftcard
import com.legendclub.barberia.ui.icons.filled.History
import com.legendclub.barberia.ui.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.legendclub.barberia.data.SupabaseClientProvider
import com.legendclub.barberia.data.ScreenSnapshotCache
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

@Serializable
private data class BarberLoyaltyName(@SerialName("display_name") val displayName: String? = null)

@Serializable
private data class LoyaltyAccount(
    @SerialName("barber_id") val barberId: String,
    val balance: Int,
    @SerialName("barber_profiles") val barber: BarberLoyaltyName? = null,
)

@Serializable
private data class LoyaltyTransaction(
    val id: String,
    val points: Int,
    val reason: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("barber_id_snapshot") val barberIdSnapshot: String? = null,
    @SerialName("barber_id") val barberId: String? = null,
    @SerialName("barber_profiles") val barber: BarberLoyaltyName? = null,
)

@Serializable
private data class ReferralProfile(@SerialName("referral_code") val referralCode: String? = null)

@Serializable
private data class ClientPointsSnapshot(
    val accounts: List<LoyaltyAccount>,
    val transactions: List<LoyaltyTransaction>,
    val referralCode: String?,
)

@Serializable
private data class ClaimVisitRequest(@SerialName("provided_code") val providedCode: String)

@Composable
fun ClientPointsScreen(onNavigate: (String) -> Unit) {
    val colors = LocalClubColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val supabase = SupabaseClientProvider.client
    val user = supabase.auth.currentSessionOrNull()?.user
    val userId = user?.id.orEmpty()
    val snapshotKey = remember(userId) { ScreenSnapshotCache.key("client-points", userId) }
    val cachedSnapshot = remember(userId) { ScreenSnapshotCache.peek(snapshotKey, ClientPointsSnapshot.serializer()) }
    var accounts by remember(userId) { mutableStateOf(cachedSnapshot?.accounts.orEmpty()) }
    var transactions by remember(userId) { mutableStateOf(cachedSnapshot?.transactions.orEmpty()) }
    var referralCode by rememberSaveable(userId) { mutableStateOf(cachedSnapshot?.referralCode) }
    var visitCode by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf("") }
    var loading by rememberSaveable(userId) { mutableStateOf(cachedSnapshot == null) }
    var busy by rememberSaveable { mutableStateOf(false) }
    var refreshKey by rememberSaveable(userId) { mutableStateOf(0) }

    LaunchedEffect(userId, refreshKey) {
        error = ""
        if (cachedSnapshot == null && accounts.isEmpty() && transactions.isEmpty()) {
            ScreenSnapshotCache.read(context, snapshotKey, ClientPointsSnapshot.serializer())?.let { cached ->
                accounts = cached.accounts
                transactions = cached.transactions
                referralCode = cached.referralCode
            }
        }
        if (!ScreenSnapshotCache.needsRefresh(snapshotKey, force = refreshKey > 0)) {
            loading = false
            return@LaunchedEffect
        }
        loading = cachedSnapshot == null && accounts.isEmpty() && transactions.isEmpty()
        try {
            if (userId.isBlank()) error = "Inicia sesión para consultar tus puntos."
            else {
                supabase.postgrest.rpc("refresh_my_barber_loyalty")
                val fresh = coroutineScope {
                    val accountsRequest = async {
                        supabase.from("customer_barber_loyalty_accounts").select(columns = Columns.raw(
                            "barber_id,balance,barber_profiles(display_name)",
                        )) {
                            filter { eq("user_id", userId) }
                            order("balance", Order.DESCENDING)
                        }.decodeList<LoyaltyAccount>()
                    }
                    val transactionsRequest = async {
                        supabase.from("loyalty_transactions").select(columns = Columns.raw(
                            "id,points,reason,created_at,barber_id_snapshot,barber_id,barber_profiles(display_name)",
                        )) {
                            filter { eq("user_id", userId) }
                            order("created_at", Order.DESCENDING)
                            limit(60)
                        }.decodeList<LoyaltyTransaction>()
                            .filter { it.barberId != null || it.barberIdSnapshot != null }
                            .take(30)
                    }
                    val referralRequest = async {
                        supabase.from("profiles").select(columns = Columns.list("referral_code")) {
                            filter { eq("id", userId) }
                        }.decodeList<ReferralProfile>().firstOrNull()?.referralCode
                    }
                    ClientPointsSnapshot(accountsRequest.await(), transactionsRequest.await(), referralRequest.await())
                }
                accounts = fresh.accounts
                transactions = fresh.transactions
                referralCode = fresh.referralCode
                runCatching { ScreenSnapshotCache.write(context, snapshotKey, fresh, ClientPointsSnapshot.serializer()) }
                ScreenSnapshotCache.markRefreshed(snapshotKey)
            }
        } catch (reason: Exception) {
            error = reason.message ?: "No se pudieron cargar tus puntos. Revisa tu conexión."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(snapshotKey) {
        ScreenSnapshotCache.invalidations(snapshotKey).collect { refreshKey++ }
    }

    fun claimVisit() {
        busy = true
        message = ""
        error = ""
        scope.launch {
            try {
                val result = supabase.postgrest.rpc(
                    "claim_guest_sale",
                    ClaimVisitRequest(visitCode.trim().uppercase()),
                ).decodeAs<Boolean>()
                if (!result) message = "Código inválido o ya utilizado."
                else {
                    visitCode = ""
                    message = "Visita vinculada a tu cuenta."
                    refreshKey++
                }
            } catch (reason: Exception) {
                error = reason.message ?: "No se pudo vincular la visita. Revisa tu conexión."
            } finally {
                busy = false
            }
        }
    }

    fun shareReferral() {
        val code = referralCode ?: return
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "Usa mi código $code en tu primera atención en LEGEND CLUB Barber-shop.")
        }
        context.startActivity(Intent.createChooser(send, "Compartir código"))
    }

    ClubBackdrop(floatingPageHeader = true) {
        Column(Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 19.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp),
            ) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PageHeading("FIDELIZACIÓN", "Puntos y recompensas", "Cada peluquero mantiene su propio saldo. Consulta tus cuentas y movimientos aquí.")
                        IconButton(onClick = { refreshKey++ }, enabled = !loading) { Icon(Icons.Default.Refresh, "Actualizar", tint = colors.accent) }
                    }
                }
                if (message.isNotBlank()) item {
                    val succeeded = message.contains("vinculada")
                    InlineNotice(
                        message,
                        success = succeeded,
                        dismissAfterMillis = if (succeeded) 2_000 else 5_000,
                        onDismiss = { message = "" },
                    )
                }
                if (error.isNotBlank()) item { InlineNotice(error) }
                if (loading) item { InlineNotice("Cargando puntos…", success = true) }
                item {
                    GlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            Icon(Icons.Default.Star, null, tint = colors.accent)
                            Text("Puntos por peluquero", color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        }
                        if (accounts.isEmpty() && !loading) Text("Aún no tienes puntos.", color = colors.muted, fontSize = 13.sp)
                        accounts.chunked(2).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEach { account ->
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(15.dp),
                                        color = clubGlassContainerColor(colors.glassRaised),
                                        border = clubGlassContainerBorder(androidx.compose.foundation.BorderStroke(1.dp, colors.glassBorder)),
                                    ) {
                                        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(account.barber?.displayName ?: "Peluquero", color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            Text(account.balance.toString(), color = colors.accent, fontSize = 28.sp, fontWeight = FontWeight.Black)
                                            Text("disponibles", color = colors.muted, fontSize = 10.sp)
                                        }
                                    }
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
                item {
                    GlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            Icon(Icons.Default.CardGiftcard, null, tint = colors.accent)
                            Text("Recomendar", color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        }
                        val code = referralCode
                        if (code.isNullOrBlank()) Text("Aún no tienes un código de recomendación.", color = colors.muted, fontSize = 13.sp)
                        else Row(horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically) {
                            QrCard(code)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(code, color = colors.accent, fontSize = 19.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                                ClubButton("Compartir código", onClick = ::shareReferral)
                            }
                        }
                    }
                }
                item {
                    GlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            Icon(Icons.Default.Inventory2, null, tint = colors.accent)
                            Text("Agregar una visita", color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        }
                        ClubTextField(
                            value = visitCode,
                            onValueChange = { visitCode = it.uppercase().take(10) },
                            modifier = Modifier.fillMaxWidth(),
                            label = "Código del comprobante",
                            placeholder = "Ej. 45AB78CD12",
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        )
                        ClubButton("Vincular atención", loading = busy, enabled = visitCode.trim().length >= 4, onClick = ::claimVisit)
                    }
                }
                item {
                    GlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            Icon(Icons.Default.History, null, tint = colors.accent)
                            Text("Historial de puntos", color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        }
                        if (transactions.isEmpty() && !loading) Text("Aún no tienes movimientos.", color = colors.muted, fontSize = 13.sp)
                        transactions.forEach { transaction ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(transaction.reason, color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${transaction.barber?.displayName ?: if (transaction.barberIdSnapshot != null) "Peluquero eliminado" else "Peluquero"} · ${formatLoyaltyDate(transaction.createdAt)}",
                                        color = colors.muted,
                                        fontSize = 10.sp,
                                    )
                                }
                                Text(
                                    "${if (transaction.points > 0) "+" else ""}${transaction.points}",
                                    color = if (transaction.points < 0) colors.danger else colors.success,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Black,
                                )
                            }
                        }
                    }
                }
            }
            ClientNavigationBar(active = "puntos", onNavigate = { key ->
                val destination = when (key) {
                    "inicio" -> "client-home"
                    "productos" -> "client-products"
                    "puntos" -> "client-points"
                    else -> "client-profile"
                }
                if (key != "puntos") onNavigate(destination)
            })
        }
    }
}

@Composable
private fun QrCard(value: String) {
    val bitmap = remember(value) {
        runCatching {
            val matrix = QRCodeWriter().encode(value, BarcodeFormat.QR_CODE, 320, 320)
            Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888).also { image ->
                for (x in 0 until matrix.width) for (y in 0 until matrix.height) {
                    image.setPixel(x, y, if (matrix[x, y]) android.graphics.Color.rgb(23, 26, 31) else android.graphics.Color.WHITE)
                }
            }
        }.getOrNull()
    }
    if (bitmap != null) Image(bitmap.asImageBitmap(), "Código QR de recomendación", modifier = Modifier.size(112.dp).background(Color.White, RoundedCornerShape(12.dp)).padding(7.dp))
    else Surface(Modifier.size(112.dp), color = Color.White, shape = RoundedCornerShape(12.dp)) { Text(value, color = Color.Black, modifier = Modifier.padding(12.dp), fontSize = 10.sp) }
}

private fun formatLoyaltyDate(value: String): String = try {
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        .withLocale(Locale.forLanguageTag("es-BO"))
        .withZone(ZoneId.of("America/La_Paz"))
        .format(Instant.parse(value))
} catch (_: Exception) { value }
