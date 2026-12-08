package com.legendclub.barberia.navigation

import android.app.Activity
import android.net.Uri
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.core.view.WindowCompat
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.legendclub.barberia.data.AccountRoute
import com.legendclub.barberia.data.AppPreferences
import com.legendclub.barberia.data.RoleRepository
import com.legendclub.barberia.data.SupabaseClientProvider
import com.legendclub.barberia.feature.auth.AuthCallbackScreen
import com.legendclub.barberia.feature.auth.CompleteProfileScreen
import com.legendclub.barberia.feature.auth.ResetPasswordScreen
import com.legendclub.barberia.feature.auth.SignInScreen
import com.legendclub.barberia.feature.client.ClientHomeScreen
import com.legendclub.barberia.feature.client.ClientBookingScreen
import com.legendclub.barberia.feature.client.ClientProductsScreen
import com.legendclub.barberia.feature.client.ClientPointsScreen
import com.legendclub.barberia.feature.client.ClientProfileScreen
import com.legendclub.barberia.feature.client.ClientEditProfileScreen
import com.legendclub.barberia.feature.client.ClientHistoryScreen
import com.legendclub.barberia.feature.client.ClientGalleryScreen
import com.legendclub.barberia.feature.client.ClientNotificationsScreen
import com.legendclub.barberia.feature.client.ClientNotificationSettingsScreen
import com.legendclub.barberia.feature.client.ClientNotificationListener
import com.legendclub.barberia.feature.support.SupportChatScreen
import com.legendclub.barberia.feature.barber.BarberAgendaScreen
import com.legendclub.barberia.feature.barber.BarberBalanceScreen
import com.legendclub.barberia.feature.barber.BarberProfileManagerScreen
import com.legendclub.barberia.ui.components.ClubBackdrop
import com.legendclub.barberia.ui.components.ClubButton
import com.legendclub.barberia.ui.components.ClubCardCascadeController
import com.legendclub.barberia.ui.components.LocalClubCardCascadeController
import com.legendclub.barberia.ui.components.PageHeading
import com.legendclub.barberia.R
import com.legendclub.barberia.ui.theme.LocalClubColors
import com.legendclub.barberia.ui.theme.LegendClubTheme
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

private object Routes {
    const val ENTRY = "entry"
    const val SIGN_IN = "sign-in"
    const val CALLBACK = "auth/callback"
    const val RESET_PASSWORD = "auth/reset-password"
    const val COMPLETE_PROFILE = "complete-profile"
    const val CLIENT_HOME = "client/home"
    const val BARBER_HOME = "barber/home"
    const val UNSUPPORTED = "account/unsupported"
    const val ROLE_ERROR = "account/role-error"
}

@Composable
fun LegendClubApp() {
    val context = LocalContext.current
    val appearanceFlow = remember(context) { AppPreferences.appearance(context) }
    val appearance by appearanceFlow.collectAsState(initial = "system")
    val scope = rememberCoroutineScope()
    val darkTheme = appearance == "dark" || (appearance == "system" && isSystemInDarkTheme())

    SideEffect {
        (context as? Activity)?.window?.let { window ->
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    LegendClubTheme(darkTheme = darkTheme) {
        LegendClubAppContent(appearance) { selected ->
            scope.launch { AppPreferences.setAppearance(context, selected) }
        }
    }
}

@Composable
private fun LegendClubAppContent(appearance: String, onAppearanceChange: (String) -> Unit) {
    val navController = rememberNavController()
    val colors = LocalClubColors.current
    val currentEntry by navController.currentBackStackEntryAsState()
    val cascadeController = remember(currentEntry?.destination?.route) { ClubCardCascadeController() }
    val client = remember { SupabaseClientProvider.client }
    val sessionStatus by client.auth.sessionStatus.collectAsState()
    val scope = rememberCoroutineScope()
    var routedUserId by rememberSaveable { mutableStateOf("") }
    var pendingReset by rememberSaveable { mutableStateOf(false) }
    var roleError by rememberSaveable { mutableStateOf("") }
    var retryRoleCheck by rememberSaveable { mutableStateOf(0) }
    var listenForClientNotifications by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        SupabaseClientProvider.deepLinks.collect { link ->
            when (Uri.parse(link).path) {
                "/reset-password" -> {
                    pendingReset = true
                    navController.navigate(Routes.RESET_PASSWORD) {
                        launchSingleTop = true
                    }
                }
                "/callback" -> navController.navigate(Routes.CALLBACK) {
                    launchSingleTop = true
                }
                "/notifications" -> scope.launch {
                    val notificationId = Uri.parse(link).getQueryParameter("notificationId")
                    val userId = client.auth.currentSessionOrNull()?.user?.id.orEmpty()
                    if (!notificationId.isNullOrBlank() && userId.isNotBlank()) {
                        runCatching {
                            client.from("notifications").update(
                                mapOf("read_at" to java.time.Instant.now().toString()),
                            ) {
                                filter { eq("id", notificationId); eq("user_id", userId); exact("read_at", null) }
                            }
                        }
                    }
                    navController.navigate("feature/client-notifications") { launchSingleTop = true }
                }
            }
        }
    }

    LaunchedEffect(sessionStatus, retryRoleCheck) {
        when (val status = sessionStatus) {
            SessionStatus.Initializing -> Unit
            is SessionStatus.NotAuthenticated -> {
                routedUserId = ""
                listenForClientNotifications = false
                pendingReset = false
                navController.navigate(Routes.SIGN_IN) {
                    popUpTo(navController.graph.id) { inclusive = true }
                    launchSingleTop = true
                }
            }
            is SessionStatus.Authenticated -> {
                val userId = status.session.user?.id.orEmpty()
                if (userId.isBlank()) return@LaunchedEffect
                if (userId != routedUserId) {
                    try {
                        roleError = ""
                        val destination = withTimeout(15_000) {
                            when (RoleRepository.accountRoute()) {
                                AccountRoute.CLIENT -> Routes.CLIENT_HOME
                                AccountRoute.BARBER -> Routes.BARBER_HOME
                                AccountRoute.COMPLETE_PROFILE -> Routes.COMPLETE_PROFILE
                                AccountRoute.UNSUPPORTED -> Routes.UNSUPPORTED
                            }
                        }
                        listenForClientNotifications = destination == Routes.CLIENT_HOME
                        routedUserId = userId
                        val target = if (pendingReset) Routes.RESET_PASSWORD else destination
                        navController.navigate(target) {
                            popUpTo(navController.graph.id) { inclusive = true }
                            launchSingleTop = true
                        }
                    } catch (reason: Exception) {
                        roleError = reason.message ?: "No se pudo validar tu acceso. Revisa tu conexión e inténtalo de nuevo."
                        navController.navigate(Routes.ROLE_ERROR) { launchSingleTop = true }
                    }
                }
            }
            is SessionStatus.RefreshFailure -> Unit
        }
    }

    val notificationUserId = (sessionStatus as? SessionStatus.Authenticated)?.session?.user?.id
    if (listenForClientNotifications && !notificationUserId.isNullOrBlank()) {
        ClientNotificationListener(notificationUserId)
    }

    val navigateToScreen: (String) -> Unit = { screen ->
        val destination = when (screen) {
            "client-home" -> Routes.CLIENT_HOME
            "barber-home" -> Routes.BARBER_HOME
            else -> "feature/$screen"
        }
        val clientTab = screen in setOf("client-home", "client-products", "client-points", "client-profile")
        val barberTab = screen in setOf("barber-home", "barber-profile", "barber-works", "barber-balance")
        navController.navigate(destination) {
            launchSingleTop = true
            if (clientTab || barberTab) {
                popUpTo(if (clientTab) Routes.CLIENT_HOME else Routes.BARBER_HOME) { saveState = true }
                restoreState = true
            }
        }
    }

    Box(Modifier.fillMaxSize().background(colors.background)) {
        Image(
            painter = painterResource(R.drawable.salon_header),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            alpha = 0.12f,
        )
        CompositionLocalProvider(LocalClubCardCascadeController provides cascadeController) {
            NavHost(
                navController = navController,
                startDestination = Routes.ENTRY,
                modifier = Modifier.fillMaxSize(),
                enterTransition = { EnterTransition.None },
                exitTransition = { ExitTransition.None },
                popEnterTransition = { EnterTransition.None },
                popExitTransition = { ExitTransition.None },
            ) {
        composable(Routes.ENTRY) { EntryScreen() }
        composable(Routes.SIGN_IN) { SignInScreen() }
        composable(Routes.CALLBACK) {
            AuthCallbackScreen(onBack = { navController.navigate(Routes.SIGN_IN) })
        }
        composable(Routes.RESET_PASSWORD) {
            ResetPasswordScreen(onDone = {
                pendingReset = false
                navController.navigate(Routes.SIGN_IN) {
                    popUpTo(navController.graph.id) { inclusive = true }
                }
            })
        }
        composable(Routes.COMPLETE_PROFILE) {
            CompleteProfileScreen(onSaved = {
                navController.navigate(Routes.CLIENT_HOME) {
                    popUpTo(navController.graph.id) { inclusive = true }
                }
            })
        }
        composable(Routes.CLIENT_HOME) {
            ClientHomeScreen(onNavigate = navigateToScreen)
        }
        composable(Routes.BARBER_HOME) {
            BarberAgendaScreen(onNavigate = navigateToScreen)
        }
        composable("feature/client-book-appointment") {
            ClientBookingScreen(onBackToHome = { navController.popBackStack(Routes.CLIENT_HOME, false) })
        }
        composable("feature/client-products") {
            ClientProductsScreen(onNavigate = navigateToScreen)
        }
        composable("feature/client-points") {
            ClientPointsScreen(onNavigate = navigateToScreen)
        }
        composable("feature/client-profile") {
            ClientProfileScreen(
                appearance = appearance,
                onAppearanceChange = onAppearanceChange,
                onNavigate = navigateToScreen,
            )
        }
        composable("feature/client-history") {
            ClientHistoryScreen(
                onNavigate = navigateToScreen,
                onBack = { navController.popBackStack() },
            )
        }
        composable("feature/client-edit-profile") {
            ClientEditProfileScreen(onBack = { navController.popBackStack() })
        }
        composable("feature/client-gallery") {
            ClientGalleryScreen(
                onNavigate = navigateToScreen,
                onBack = { navController.popBackStack(Routes.CLIENT_HOME, false) },
            )
        }
        composable("feature/client-notifications") {
            ClientNotificationsScreen(onBack = { navController.popBackStack() })
        }
        composable("feature/client-notification-settings") {
            ClientNotificationSettingsScreen(onBack = { navController.popBackStack() })
        }
        composable("feature/client-chat") {
            SupportChatScreen(
                role = "client",
                onBack = { navController.popBackStack() },
                onNavigate = navigateToScreen,
            )
        }
        composable("feature/barber-chat") {
            SupportChatScreen(
                role = "barber",
                onBack = { navController.popBackStack() },
                onNavigate = navigateToScreen,
            )
        }
        composable("feature/barber-profile") {
            BarberProfileManagerScreen("profile", appearance, onAppearanceChange) { screen -> navController.navigate("feature/$screen") }
        }
        composable("feature/barber-works") {
            BarberProfileManagerScreen("gallery", appearance, onAppearanceChange) { screen -> navController.navigate("feature/$screen") }
        }
        composable("feature/barber-balance") {
            BarberBalanceScreen(onNavigate = navigateToScreen)
        }
        composable(Routes.UNSUPPORTED) {
            AccountNoticeScreen(
                title = "Esta cuenta no puede usar esta app",
                description = "Esta versión admite cuentas de cliente y peluquero.",
                action = "Cerrar sesión",
                onAction = { scope.launch { client.auth.signOut() } },
            )
        }
        composable(Routes.ROLE_ERROR) {
            AccountNoticeScreen(
                title = "No se pudo validar tu acceso",
                description = roleError,
                action = "Reintentar",
                onAction = { retryRoleCheck += 1 },
            )
        }
        composable("feature/{feature}") {
            AccountNoticeScreen(
                title = "No se encontr? esta secci?n",
                description = "La opci?n solicitada no est? disponible en esta cuenta.",
                action = "Volver",
                onAction = { navController.popBackStack() },
            )
        }
            }
        }
    }
}

@Composable
private fun EntryScreen() {
    val colors = LocalClubColors.current
    ClubBackdrop {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            CircularProgressIndicator(color = colors.accent)
            Text("Preparando tu cuenta…", modifier = Modifier.padding(top = 16.dp), color = colors.muted)
        }
    }
}

@Composable
private fun AccountNoticeScreen(title: String, description: String, action: String, onAction: () -> Unit) {
    ClubBackdrop {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PageHeading("LEGEND CLUB", title, description)
            ClubButton(action, modifier = Modifier.padding(top = 20.dp), onClick = onAction)
        }
    }
}
