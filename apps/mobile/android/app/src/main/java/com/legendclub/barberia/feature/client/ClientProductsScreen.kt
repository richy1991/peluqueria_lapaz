package com.legendclub.barberia.feature.client

import com.legendclub.barberia.ui.components.clubGlassContainerColor
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import com.legendclub.barberia.ui.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import com.legendclub.barberia.ui.icons.filled.Inventory2
import com.legendclub.barberia.ui.icons.filled.Remove
import androidx.compose.material.icons.filled.ShoppingCart
import com.legendclub.barberia.ui.icons.filled.Storefront
import com.legendclub.barberia.ui.icons.filled.DeleteOutline
import com.legendclub.barberia.ui.components.LiquidGlassAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import coil.compose.AsyncImage
import com.legendclub.barberia.data.SupabaseClientProvider
import com.legendclub.barberia.data.ScreenSnapshotCache
import com.legendclub.barberia.ui.components.ClientNavigationBar
import com.legendclub.barberia.ui.components.ClubBackdrop
import com.legendclub.barberia.ui.components.ClubButton
import com.legendclub.barberia.ui.components.ClubTextField
import com.legendclub.barberia.ui.components.InlineNotice
import com.legendclub.barberia.ui.components.PageHeading
import com.legendclub.barberia.ui.theme.LocalClubColors
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private val Context.productCartDataStore by preferencesDataStore(name = "legend_club_product_cart")
private val cartJson = Json { ignoreUnknownKeys = true }

@Serializable
private data class CatalogProduct(
    val id: String,
    val name: String,
    val description: String? = null,
    val category: String? = null,
    val brand: String? = null,
    val presentation: String? = null,
    val price: Double,
    val stock: Int,
    @SerialName("image_paths") val imagePaths: List<String> = emptyList(),
    @SerialName("image_path") val imagePath: String? = null,
)

@Serializable
private data class ReservationProductName(val name: String? = null)

@Serializable
private data class ProductReservation(
    val id: String,
    @SerialName("product_id") val productId: String,
    val quantity: Int,
    @SerialName("price_snapshot") val priceSnapshot: Double,
    @SerialName("expires_at") val expiresAt: String,
    val products: ReservationProductName? = null,
)

@Serializable
private data class ProductCatalogSnapshot(
    val products: List<CatalogProduct>,
    val reservations: List<ProductReservation>,
)

@Serializable
private data class CartLine(val productId: String, val quantity: Int)

@Serializable
private data class ProductReservationRequest(
    @SerialName("p_product_id") val productId: String,
    @SerialName("p_quantity") val quantity: Int,
)

@Serializable
private data class CancelReservationRequest(@SerialName("p_reservation_id") val reservationId: String)

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun ClientProductsScreen(onNavigate: (String) -> Unit) {
    val colors = LocalClubColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val supabase = SupabaseClientProvider.client
    val user = supabase.auth.currentSessionOrNull()?.user
    val userId = user?.id.orEmpty()
    val snapshotKey = remember(userId) { ScreenSnapshotCache.key("client-products", userId) }
    val cachedSnapshot = remember(userId) { ScreenSnapshotCache.peek(snapshotKey, ProductCatalogSnapshot.serializer()) }
    val cartOwner = "legend_club_product_cart:client:$userId"
    val cartKey = remember(cartOwner) { stringPreferencesKey(cartOwner) }
    var products by remember(userId) { mutableStateOf(cachedSnapshot?.products.orEmpty()) }
    var reservations by remember(userId) { mutableStateOf(cachedSnapshot?.reservations.orEmpty()) }
    var cart by remember { mutableStateOf<List<CartLine>>(emptyList()) }
    var cartLoaded by rememberSaveable(cartOwner) { mutableStateOf(false) }
    var queryLoaded by rememberSaveable(userId) { mutableStateOf(cachedSnapshot != null) }
    var loading by rememberSaveable(userId) { mutableStateOf(cachedSnapshot == null) }
    var search by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("Todos") }
    var selectedProduct by remember { mutableStateOf<CatalogProduct?>(null) }
    var cartVisible by rememberSaveable { mutableStateOf(false) }
    var imageIndex by rememberSaveable { mutableStateOf(0) }
    var busyId by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf("") }
    var refreshKey by rememberSaveable { mutableStateOf(0) }
    var reservationToCancel by remember { mutableStateOf<ProductReservation?>(null) }
    val reservedIds = remember(reservations) { reservations.map { it.productId }.toSet() }
    val cartItems = cart.mapNotNull { line -> products.firstOrNull { it.id == line.productId }?.let { it to line.quantity.coerceIn(1, minOf(10, it.stock)) } }
    val cartCount = cartItems.sumOf { it.second }
    val reservedQuantity = reservations.sumOf { it.quantity }
    val cartTotal = cartItems.sumOf { (product, quantity) -> product.price * quantity }
    val categories = remember(products) { listOf("Todos") + products.mapNotNull { it.category?.trim()?.takeIf(String::isNotBlank) }.distinct() }
    val visibleProducts = products.filter { product ->
        val term = search.trim().lowercase(Locale.forLanguageTag("es-BO"))
        (category == "Todos" || product.category == category) &&
            (term.isBlank() || listOfNotNull(product.name, product.brand, product.category, product.description).any { it.lowercase(Locale.forLanguageTag("es-BO")).contains(term) })
    }

    LaunchedEffect(userId) {
        cartLoaded = false
        try {
            val raw = context.productCartDataStore.data.first()[cartKey]
            cart = raw?.let { cartJson.decodeFromString<List<CartLine>>(it) }.orEmpty()
                .filter { it.productId.isNotBlank() && it.quantity in 1..10 }
        } catch (_: Exception) {
            cart = emptyList()
        } finally {
            cartLoaded = true
        }
    }

    LaunchedEffect(userId, refreshKey) {
        error = ""
        if (cachedSnapshot == null && products.isEmpty()) {
            ScreenSnapshotCache.read(context, snapshotKey, ProductCatalogSnapshot.serializer())?.let { cached ->
                products = cached.products
                reservations = cached.reservations
                queryLoaded = true
            }
        }
        if (!ScreenSnapshotCache.needsRefresh(snapshotKey, force = refreshKey > 0)) {
            loading = false
            queryLoaded = true
            return@LaunchedEffect
        }
        loading = products.isEmpty() && reservations.isEmpty()
        try {
            if (userId.isBlank()) error = "Inicia sesión para consultar el catálogo."
            else {
                val fresh = coroutineScope {
                    val productRequest = async {
                        supabase.from("products").select(columns = Columns.list(
                            "id", "name", "description", "category", "brand", "presentation", "price", "stock", "image_paths", "image_path",
                        )) {
                            filter { eq("status", "active"); gt("stock", 0) }
                            order("created_at", Order.DESCENDING)
                            limit(80)
                        }.decodeList<CatalogProduct>()
                    }
                    val reservationRequest = async {
                        supabase.from("product_reservations").select(columns = Columns.raw(
                            "id,product_id,quantity,price_snapshot,expires_at,products(name)",
                        )) {
                            filter {
                                eq("client_id", userId)
                                eq("status", "reserved")
                                gt("expires_at", Instant.now().toString())
                            }
                            order("created_at", Order.DESCENDING)
                        }.decodeList<ProductReservation>()
                    }
                    ProductCatalogSnapshot(productRequest.await(), reservationRequest.await())
                }
                products = fresh.products
                reservations = fresh.reservations
                runCatching { ScreenSnapshotCache.write(context, snapshotKey, fresh, ProductCatalogSnapshot.serializer()) }
                ScreenSnapshotCache.markRefreshed(snapshotKey)
            }
            queryLoaded = true
        } catch (reason: Exception) {
            error = reason.message ?: "No se pudo cargar el catálogo. Revisa tu conexión."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(snapshotKey) {
        ScreenSnapshotCache.invalidations(snapshotKey).collect { refreshKey++ }
    }

    LaunchedEffect(cart, cartLoaded, cartKey) {
        if (cartLoaded && userId.isNotBlank()) {
            context.productCartDataStore.edit { it[cartKey] = cartJson.encodeToString(cart) }
        }
    }

    fun addToCart(product: CatalogProduct) {
        if (product.stock < 1 || product.id in reservedIds) return
        val line = cart.firstOrNull { it.productId == product.id }
        cart = if (line == null) cart + CartLine(product.id, 1) else cart.map {
            if (it.productId == product.id) it.copy(quantity = (it.quantity + 1).coerceAtMost(minOf(product.stock, 10))) else it
        }
        message = "${product.name} se agregó al carrito."
        error = ""
        selectedProduct = null
    }

    fun changeQuantity(product: CatalogProduct, quantity: Int) {
        cart = if (quantity <= 0) cart.filterNot { it.productId == product.id } else cart.map {
            if (it.productId == product.id) it.copy(quantity = quantity.coerceIn(1, minOf(10, product.stock))) else it
        }
    }

    fun reserve(product: CatalogProduct, quantity: Int, closeDetails: Boolean = false) {
        busyId = product.id
        error = ""
        message = ""
        scope.launch {
            try {
                supabase.postgrest.rpc("reserve_product", ProductReservationRequest(product.id, quantity))
                cart = cart.filterNot { it.productId == product.id }
                message = "Producto apartado durante 24 horas. Preséntate en el local para recogerlo y pagar."
                if (closeDetails) selectedProduct = null
                refreshKey++
            } catch (reason: Exception) {
                error = reason.message ?: "No se pudo apartar el producto. Inténtalo nuevamente."
            } finally {
                busyId = ""
            }
        }
    }

    fun cancelReservation(reservation: ProductReservation) {
        busyId = reservation.id
        error = ""
        message = ""
        scope.launch {
            try {
                supabase.postgrest.rpc("cancel_my_product_reservation", CancelReservationRequest(reservation.id))
                message = "Apartado cancelado. El producto ya no está reservado."
                refreshKey++
            } catch (reason: Exception) {
                error = reason.message ?: "No se pudo cancelar el apartado. Inténtalo nuevamente."
            } finally {
                busyId = ""
                reservationToCancel = null
            }
        }
    }

    ClubBackdrop(floatingPageHeader = true) {
        Column(Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { PageHeading("CATÁLOGO", "Productos", "Revisa fotos, presentación, existencias y precios. Aparta artículos durante 24 horas.") }
                if (message.isNotBlank()) item { InlineNotice(message, success = true, glass = true, dismissAfterMillis = 2_000, onDismiss = { message = "" }) }
                else if (error.isNotBlank()) item { InlineNotice(error) }
                else if (loading && !queryLoaded) item { InlineNotice("Cargando catálogo…", success = true) }
                item {
                    Surface(
                        onClick = { cartVisible = true; selectedProduct = null },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = colors.raised,
                        border = BorderStroke(1.dp, colors.border),
                    ) {
                        Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                            Surface(Modifier.size(42.dp), shape = RoundedCornerShape(13.dp), color = Color.Transparent) {
                                Icon(Icons.Default.ShoppingCart, null, tint = colors.accent, modifier = Modifier.padding(10.dp))
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("Tu carrito", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Text("${if (cartCount > 0) "$cartCount producto(s) seleccionado(s)" else "Aún está vacío"} · ${reservations.size} apartado(s)", color = colors.muted, fontSize = 10.sp)
                            }
                            Text("${cartCount + reservedQuantity}", color = colors.accent, fontWeight = FontWeight.Black, fontSize = 14.sp)
                            Icon(Icons.Default.ChevronRight, null, tint = colors.accent)
                        }
                    }
                }
                item {
                    ClubTextField(
                        value = search,
                        onValueChange = { search = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = "Buscar productos",
                        placeholder = "Nombre, marca o categoría",
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    )
                }
                if (categories.size > 1) item {
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(categories) { item ->
                            val selected = category == item
                            Surface(
                                onClick = { category = item },
                                shape = RoundedCornerShape(20.dp),
                                color = if (selected) colors.accentSoft else colors.raised,
                                border = BorderStroke(1.dp, if (selected) colors.accent else colors.border),
                            ) { Text(item, Modifier.padding(horizontal = 13.dp, vertical = 9.dp), color = if (selected) colors.accent else colors.muted, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
                if (visibleProducts.isEmpty() && queryLoaded) item {
                    InlineNotice(if (products.isEmpty()) "No hay productos disponibles." else "No encontramos productos con esos filtros.", success = true)
                }
                items(visibleProducts.chunked(2)) { rowProducts ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        rowProducts.forEach { product ->
                            ProductTile(product, Modifier.weight(1f), onClick = {
                                imageIndex = 0
                                selectedProduct = product
                                cartVisible = false
                                error = ""
                                message = ""
                            })
                        }
                        if (rowProducts.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            ClientNavigationBar(active = "productos", onNavigate = { key ->
                val route = when (key) {
                    "inicio" -> "client-home"
                    "productos" -> "client-products"
                    "puntos" -> "client-points"
                    else -> "client-profile"
                }
                if (key != "productos") onNavigate(route)
            })
        }
    }

    selectedProduct?.let { product ->
        val images = product.imagePaths.ifEmpty { listOfNotNull(product.imagePath) }
        val activeImage = imageIndex.coerceIn(0, maxOf(0, images.lastIndex))
        val imageUrl = images.getOrNull(activeImage)?.let(::publicMediaUrl)
        val sheetShape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        ModalBottomSheet(
            onDismissRequest = { selectedProduct = null },
            modifier = Modifier.border(BorderStroke(0.8.dp, Color.White.copy(alpha = 0.3f)), sheetShape),
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = sheetShape,
            containerColor = clubGlassContainerColor(colors.glassSurface),
            scrimColor = Color.Black.copy(alpha = 0.54f),
            tonalElevation = 0.dp,
        ) {
            Column(
                Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.06f), Color.Transparent))).padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Storefront, null, tint = colors.accent)
                    Text("DETALLE DEL PRODUCTO", modifier = Modifier.weight(1f).padding(start = 8.dp), color = colors.accent, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
                    IconButton(onClick = { selectedProduct = null }) { Icon(Icons.Default.Close, "Cerrar detalles", tint = colors.text) }
                }
                BoxWithProductImage(imageUrl, product.name, colors.raised)
                if (images.size > 1) {
                    Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                        IconButton(onClick = { imageIndex = (imageIndex - 1 + images.size) % images.size }) { Icon(Icons.Default.ChevronRight, "Foto anterior", tint = colors.text, modifier = Modifier.background(colors.raised, RoundedCornerShape(8.dp)).size(34.dp)) }
                        Text("${activeImage + 1}/${images.size}", modifier = Modifier.padding(horizontal = 13.dp, vertical = 12.dp), color = colors.muted, fontSize = 10.sp)
                        IconButton(onClick = { imageIndex = (imageIndex + 1) % images.size }) { Icon(Icons.Default.ChevronRight, "Foto siguiente", tint = colors.text) }
                    }
                }
                product.category?.let { Text(it, color = colors.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                Text(product.name, color = colors.text, fontSize = 23.sp, lineHeight = 28.sp, fontWeight = FontWeight.Black)
                product.description?.let { Text(it, color = colors.muted, fontSize = 12.sp, lineHeight = 18.sp) }
                ProductFact("Marca", product.brand ?: "No especificada")
                ProductFact("Presentación", product.presentation ?: "No especificada")
                ProductFact("Cantidad disponible", product.stock.toString())
                ProductFact("Precio", money(product.price), valueColor = colors.accent)
                if (error.isNotBlank()) InlineNotice(error)
                ClubButton("Agregar al carrito", secondary = true, enabled = product.id !in reservedIds, onClick = { addToCart(product) })
                ClubButton("Apartar por 24 horas", loading = busyId == product.id, onClick = { reserve(product, 1, closeDetails = true) })
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (cartVisible) {
        val sheetShape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        ModalBottomSheet(
            onDismissRequest = { cartVisible = false },
            modifier = Modifier.border(BorderStroke(0.8.dp, Color.White.copy(alpha = 0.3f)), sheetShape),
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = sheetShape,
            containerColor = clubGlassContainerColor(colors.glassSurface),
            scrimColor = Color.Black.copy(alpha = 0.54f),
            tonalElevation = 0.dp,
        ) {
            LazyColumn(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.06f), Color.Transparent))), contentPadding = PaddingValues(horizontal = 17.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ShoppingCart, null, tint = colors.accent)
                        Column(Modifier.weight(1f).padding(start = 9.dp)) {
                            Text("SELECCIÓN DE PRODUCTOS", color = colors.accent, fontSize = 8.sp, fontWeight = FontWeight.Black, letterSpacing = 1.3.sp)
                            Text("Tu carrito", color = colors.text, fontSize = 21.sp, fontWeight = FontWeight.Black)
                        }
                        IconButton(onClick = { cartVisible = false }) { Icon(Icons.Default.Close, "Cerrar carrito", tint = colors.text) }
                    }
                }
                if (message.isNotBlank()) item { InlineNotice(message, success = true, glass = true, dismissAfterMillis = 2_000, onDismiss = { message = "" }) }
                if (error.isNotBlank()) item { InlineNotice(error) }
                if (cartItems.isEmpty()) item {
                    Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.ShoppingCart, null, tint = colors.muted, modifier = Modifier.size(36.dp))
                        Text("Tu carrito está vacío", color = colors.text, fontWeight = FontWeight.Bold)
                        Text("Abre un producto y agrégalo aquí para tenerlo a mano.", color = colors.muted, fontSize = 12.sp)
                    }
                }
                items(cartItems, key = { it.first.id }) { (product, quantity) ->
                    CartProductLine(product, quantity, busy = busyId == product.id,
                        onChange = { changeQuantity(product, it) },
                        onRemove = { cart = cart.filterNot { line -> line.productId == product.id } },
                        onReserve = { reserve(product, quantity) })
                }
                if (cartItems.isNotEmpty()) item {
                    Row(Modifier.fillMaxWidth().padding(top = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total de la selección", color = colors.muted, fontSize = 11.sp)
                        Text(money(cartTotal), color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Black)
                    }
                    Text("El apartado dura 24 horas. El pago se realiza al recoger el producto en el local.", color = colors.muted, fontSize = 10.sp, lineHeight = 15.sp)
                }
                item {
                    Column(Modifier.fillMaxWidth().padding(top = 7.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Inventory2, null, tint = colors.accent)
                            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                Text("APARTADOS ACTIVOS", color = colors.accent, fontSize = 8.sp, fontWeight = FontWeight.Black, letterSpacing = 1.3.sp)
                                Text("Mis productos apartados", color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(reservations.size.toString(), color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.Black)
                        }
                        if (reservations.isEmpty()) Text("No tienes productos apartados activos.", color = colors.muted, fontSize = 11.sp)
                    }
                }
                items(reservations, key = { it.id }) { reservation ->
                    ReservationLine(
                        reservation,
                        busy = busyId == reservation.id,
                        onCancel = { reservationToCancel = reservation },
                    )
                }
                item { ClubButton("Seguir viendo productos", secondary = true, onClick = { cartVisible = false }) }
            }
        }
    }

    reservationToCancel?.let { reservation ->
        LiquidGlassAlertDialog(
            onDismissRequest = { if (busyId.isBlank()) reservationToCancel = null },
            title = { Text("Cancelar apartado") },
            text = { Text("¿Cancelar el apartado de ${reservation.products?.name ?: "este producto"}?") },
            confirmButton = {
                TextButton(enabled = busyId.isBlank(), onClick = { cancelReservation(reservation) }) {
                    if (busyId == reservation.id) androidx.compose.material3.CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    else Text("Cancelar apartado")
                }
            },
            dismissButton = { TextButton(enabled = busyId.isBlank(), onClick = { reservationToCancel = null }) { Text("Volver") } },
        )
    }
}

@Composable
private fun ProductTile(product: CatalogProduct, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = LocalClubColors.current
    val image = product.imagePaths.firstOrNull() ?: product.imagePath
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(15.dp),
        color = clubGlassContainerColor(colors.glassSurface),
        border = BorderStroke(1.dp, colors.glassBorder),
    ) {
        Column(Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            if (image != null) AsyncImage(model = publicMediaUrl(image), contentDescription = product.name, modifier = Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
            else Surface(Modifier.fillMaxWidth().height(150.dp), shape = RoundedCornerShape(10.dp), color = colors.raised) {
                Icon(Icons.Default.Storefront, null, modifier = Modifier.padding(52.dp), tint = colors.accent)
            }
            product.category?.let { Surface(shape = RoundedCornerShape(7.dp), color = colors.accentSoft) { Text(it, Modifier.padding(horizontal = 8.dp, vertical = 4.dp), color = colors.accent, fontSize = 9.sp, fontWeight = FontWeight.Bold) } }
            Text(product.name, color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(product.description.orEmpty(), color = colors.muted, fontSize = 10.sp, lineHeight = 14.sp, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${product.stock} disponibles", color = colors.muted, fontSize = 9.sp)
                Text(money(product.price), color = colors.accent, fontSize = 13.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}

@Composable
private fun BoxWithProductImage(url: String?, label: String, background: androidx.compose.ui.graphics.Color) {
    if (url != null) AsyncImage(model = url, contentDescription = label, modifier = Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(15.dp)), contentScale = ContentScale.Crop)
    else Surface(Modifier.fillMaxWidth().height(220.dp), shape = RoundedCornerShape(15.dp), color = background) {
        Icon(Icons.Default.Storefront, null, tint = LocalClubColors.current.accent, modifier = Modifier.padding(90.dp))
    }
}

@Composable
private fun ProductFact(label: String, value: String, valueColor: androidx.compose.ui.graphics.Color = LocalClubColors.current.text) {
    val colors = LocalClubColors.current
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = colors.muted, fontSize = 11.sp)
        Text(value, color = valueColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CartProductLine(
    product: CatalogProduct,
    quantity: Int,
    busy: Boolean,
    onChange: (Int) -> Unit,
    onRemove: () -> Unit,
    onReserve: () -> Unit,
) {
    val colors = LocalClubColors.current
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
        val image = product.imagePaths.firstOrNull() ?: product.imagePath
        if (image != null) AsyncImage(model = publicMediaUrl(image), contentDescription = product.name, modifier = Modifier.size(54.dp).clip(RoundedCornerShape(9.dp)), contentScale = ContentScale.Crop)
        else Surface(Modifier.size(54.dp), shape = RoundedCornerShape(9.dp), color = colors.raised) { Icon(Icons.Default.Storefront, null, tint = colors.accent, modifier = Modifier.padding(15.dp)) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(product.name, color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${money(product.price)} · ${product.stock} disponibles", color = colors.muted, fontSize = 10.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(10.dp), color = colors.raised, border = BorderStroke(1.dp, colors.border)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { onChange(quantity - 1) }, enabled = quantity > 1) { Icon(Icons.Default.Remove, "Restar una unidad", modifier = Modifier.size(16.dp), tint = colors.text) }
                        Text(quantity.toString(), color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.Black)
                        IconButton(onClick = { onChange(quantity + 1) }, enabled = quantity < minOf(product.stock, 10)) { Icon(Icons.Default.Add, "Agregar una unidad", modifier = Modifier.size(16.dp), tint = colors.text) }
                    }
                }
                Spacer(Modifier.weight(1f))
                Text(money(product.price * quantity), color = colors.text, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onRemove) { Icon(Icons.Default.DeleteOutline, null, modifier = Modifier.size(16.dp), tint = colors.muted); Text("Quitar", color = colors.muted, fontSize = 10.sp) }
                ClubButton("Apartar", loading = busy, onClick = onReserve)
            }
        }
    }
}

@Composable
private fun ReservationLine(reservation: ProductReservation, busy: Boolean, onCancel: () -> Unit) {
    val colors = LocalClubColors.current
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(reservation.products?.name ?: "Producto", color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${reservation.quantity} unidad(es) · ${money(reservation.priceSnapshot * reservation.quantity)}", color = colors.muted, fontSize = 10.sp)
            Text("Vence ${formatExpiration(reservation.expiresAt)}", color = colors.muted, fontSize = 10.sp)
        }
        TextButton(enabled = !busy, onClick = onCancel) {
            if (busy) androidx.compose.material3.CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
            else Text("Cancelar", color = colors.danger, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private fun formatExpiration(value: String): String = try {
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
        .withLocale(Locale.forLanguageTag("es-BO"))
        .withZone(ZoneId.of("America/La_Paz"))
        .format(Instant.parse(value))
} catch (_: Exception) { value }

private fun publicMediaUrl(path: String): String = if (path.startsWith("http://") || path.startsWith("https://")) path else
    "https://ggiajbauxczmqkylvjow.supabase.co/storage/v1/object/public/public-media/${path.split('/').joinToString("/") { java.net.URLEncoder.encode(it, Charsets.UTF_8.name()).replace("+", "%20") }}"

private fun money(value: Double): String = "Bs ${"%.2f".format(Locale.US, value)}"
