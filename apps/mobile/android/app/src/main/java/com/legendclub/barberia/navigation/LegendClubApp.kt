package com.legendclub.barberia.navigation

import android.Manifest
import android.app.Activity
import android.animation.ValueAnimator
import android.content.pm.PackageManager
import android.os.Build
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.core.view.WindowCompat
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.legendclub.barberia.data.AccountRoute
import com.legendclub.barberia.data.AppPreferences
import com.legendclub.barberia.data.LegalAcceptance
import com.legendclub.barberia.data.LegalAcceptanceRepository
import com.legendclub.barberia.data.PushTokenRepository
import com.legendclub.barberia.data.RoleRepository
import com.legendclub.barberia.data.ScreenSnapshotCache
import com.legendclub.barberia.data.SupabaseClientProvider
import com.legendclub.barberia.feature.auth.AuthCallbackScreen
import com.legendclub.barberia.feature.auth.CompleteProfileScreen
import com.legendclub.barberia.feature.auth.ResetPasswordScreen
import com.legendclub.barberia.feature.auth.SignInScreen
import com.legendclub.barberia.feature.auth.CURRENT_LEGAL_TERMS_VERSION
import com.legendclub.barberia.feature.auth.LegalConsentScreen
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
import com.legendclub.barberia.feature.client.createAccountNotificationChannel
import com.legendclub.barberia.feature.client.AccountRealtimeListener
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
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
    val legalAcceptanceFlow = remember(context) { AppPreferences.legalAcceptance(context) }
    val legalAcceptance by legalAcceptanceFlow.collectAsState(initial = LegalAcceptance("", "", ""))
    val scope = rememberCoroutineScope()
    val supabase = remember { SupabaseClientProvider.client }
    val sessionStatus by supabase.auth.sessionStatus.collectAsState()
    var legalCheckComplete by remember { mutableStateOf(false) }
    var legalAcceptedForAccount by remember { mutableStateOf(false) }
    var startupAnimationFinished by remember { mutableStateOf(false) }
    var startupCoverVisible by remember { mutableStateOf(true) }
    var startupReadyUserId by remember { mutableStateOf("") }
    val startupUserId = (sessionStatus as? SessionStatus.Authenticated)?.session?.user?.id.orEmpty()
    val darkTheme = appearance == "dark" || (appearance == "system" && isSystemInDarkTheme())

    LaunchedEffect(startupUserId) {
        startupReadyUserId = ""
    }

    LaunchedEffect(sessionStatus, legalAcceptance) {
        legalCheckComplete = false
        val userId = (sessionStatus as? SessionStatus.Authenticated)?.session?.user?.id.orEmpty()
        if (sessionStatus == SessionStatus.Initializing) return@LaunchedEffect

        if (userId.isBlank()) {
            legalAcceptedForAccount = legalAcceptance.version == CURRENT_LEGAL_TERMS_VERSION
            legalCheckComplete = true
            return@LaunchedEffect
        }

        if (legalAcceptance.version == CURRENT_LEGAL_TERMS_VERSION && legalAcceptance.userId == userId) {
            legalAcceptedForAccount = true
            legalCheckComplete = true
            return@LaunchedEffect
        }

        if (legalAcceptance.version == CURRENT_LEGAL_TERMS_VERSION && legalAcceptance.userId.isBlank()) {
            AppPreferences.acceptLegalTerms(
                context,
                CURRENT_LEGAL_TERMS_VERSION,
                legalAcceptance.acceptedAt,
                userId,
            )
            legalAcceptedForAccount = true
            legalCheckComplete = true
            return@LaunchedEffect
        }

        val remoteAcceptedAt = LegalAcceptanceRepository.acceptedAt(userId, CURRENT_LEGAL_TERMS_VERSION)
        when {
            !remoteAcceptedAt.isNullOrBlank() -> {
                AppPreferences.acceptLegalTerms(context, CURRENT_LEGAL_TERMS_VERSION, remoteAcceptedAt, userId)
                legalAcceptedForAccount = true
            }
            else -> legalAcceptedForAccount = false
        }
        legalCheckComplete = true
    }

    SideEffect {
        (context as? Activity)?.window?.let { window ->
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    LegendClubTheme(darkTheme = darkTheme) {
        val canEnter = legalCheckComplete && legalAcceptedForAccount
        val accountStartupReady = startupUserId.isBlank() || startupReadyUserId == startupUserId
        LaunchedEffect(startupAnimationFinished, legalCheckComplete, canEnter, accountStartupReady) {
            if (startupAnimationFinished && legalCheckComplete && (!canEnter || accountStartupReady)) {
                startupCoverVisible = false
            }
        }

        Box(Modifier.fillMaxSize()) {
            when {
                !legalCheckComplete -> Box(Modifier.fillMaxSize().background(LocalClubColors.current.background))
                !canEnter -> {
                    LegalConsentScreen { acceptedAt ->
                        val activeUserId = startupUserId
                        scope.launch {
                            AppPreferences.acceptLegalTerms(
                                context,
                                CURRENT_LEGAL_TERMS_VERSION,
                                acceptedAt,
                                activeUserId,
                            )
                        }
                    }
                }
                else -> LegendClubAppContent(
                    appearance = appearance,
                    legalAcceptance = legalAcceptance,
                    onAppearanceChange = { selected ->
                        scope.launch { AppPreferences.setAppearance(context, selected) }
                    },
                    onStartupReady = { readyUserId -> startupReadyUserId = readyUserId },
                )
            }

            if (startupCoverVisible) {
                StartupLoadingOverlay(onAnimationFinished = { startupAnimationFinished = true })
            }
        }
    }
}

@Composable
private fun LegendClubAppContent(
    appearance: String,
    legalAcceptance: LegalAcceptance,
    onAppearanceChange: (String) -> Unit,
    onStartupReady: (String) -> Unit,
) {
    val context = LocalContext.current.applicationContext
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
    var listenForAccountNotifications by rememberSaveable { mutableStateOf(false) }
    var barberAccount by rememberSaveable { mutableStateOf(false) }
    var startupReadyUserId by rememberSaveable { mutableStateOf("") }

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
                    val inbox = if (barberAccount) "feature/barber-notifications" else "feature/client-notifications"
                    navController.navigate(inbox) { launchSingleTop = true }
                }
            }
        }
    }

    LaunchedEffect(sessionStatus, retryRoleCheck) {
        when (val status = sessionStatus) {
            SessionStatus.Initializing -> Unit
            is SessionStatus.NotAuthenticated -> {
                routedUserId = ""
                listenForAccountNotifications = false
                barberAccount = false
                startupReadyUserId = ""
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
                    startupReadyUserId = ""
                    try {
                        roleError = ""
                        var destination: String? = null
                        var lastRoleError: Exception? = null
                        for (attempt in 0 until 3) {
                            try {
                                destination = withTimeout(8_000) {
                                    when (RoleRepository.accountRoute()) {
                                        AccountRoute.CLIENT -> Routes.CLIENT_HOME
                                        AccountRoute.BARBER -> Routes.BARBER_HOME
                                        AccountRoute.COMPLETE_PROFILE -> Routes.COMPLETE_PROFILE
                                        AccountRoute.UNSUPPORTED -> Routes.UNSUPPORTED
                                    }
                                }
                                break
                            } catch (timeout: TimeoutCancellationException) {
                                lastRoleError = timeout
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (reason: Exception) {
                                lastRoleError = reason
                            }
                            if (attempt < 2) delay(500L * (attempt + 1))
                        }
                        val validatedDestination = destination
                            ?: throw lastRoleError
                            ?: IllegalStateException("No se pudo validar el perfil de la cuenta.")
                        listenForAccountNotifications = validatedDestination in setOf(Routes.CLIENT_HOME, Routes.BARBER_HOME)
                        barberAccount = validatedDestination == Routes.BARBER_HOME
                        if (listenForAccountNotifications) {
                            ScreenSnapshotCache.registerAccountScreens(userId, barberAccount)
                            ScreenSnapshotCache.invalidateUser(userId)
                        } else {
                            startupReadyUserId = userId
                            onStartupReady(userId)
                        }
                        routedUserId = userId
                        val target = if (pendingReset) Routes.RESET_PASSWORD else validatedDestination
                        navController.navigate(target) {
                            popUpTo(navController.graph.id) { inclusive = true }
                            launchSingleTop = true
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (reason: Exception) {
                        startupReadyUserId = ""
                        onStartupReady(userId)
                        roleError = reason.message ?: "No se pudo validar tu acceso. Revisa tu conexión e inténtalo de nuevo."
                        navController.navigate(Routes.ROLE_ERROR) { launchSingleTop = true }
                    }
                }
            }
            is SessionStatus.RefreshFailure -> Unit
        }
    }

    val notificationUserId = (sessionStatus as? SessionStatus.Authenticated)?.session?.user?.id
    val accountUserId = notificationUserId.orEmpty()
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* The OS setting is reflected in the notification settings screen. */ }
    LaunchedEffect(accountUserId, listenForAccountNotifications, startupReadyUserId) {
        if (accountUserId.isBlank() || !listenForAccountNotifications || startupReadyUserId != accountUserId) return@LaunchedEffect

        createAccountNotificationChannel(context)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@LaunchedEffect
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            AppPreferences.markNotificationPermissionPrompted(context)
            return@LaunchedEffect
        }
        if (AppPreferences.hasPromptedNotificationPermission(context)) return@LaunchedEffect

        // Save before opening Android's dialog so recomposition or returning from the
        // permission sheet cannot ask again on every app start.
        AppPreferences.markNotificationPermissionPrompted(context)
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    LaunchedEffect(accountUserId, listenForAccountNotifications, startupReadyUserId) {
        if (accountUserId.isBlank() || !listenForAccountNotifications || startupReadyUserId != accountUserId) return@LaunchedEffect
        runCatching { PushTokenRepository.registerForCurrentUser(context, accountUserId) }
    }
    LaunchedEffect(accountUserId, legalAcceptance.version, legalAcceptance.acceptedAt, legalAcceptance.userId) {
        if (accountUserId.isNotBlank() &&
            legalAcceptance.version == CURRENT_LEGAL_TERMS_VERSION &&
            legalAcceptance.acceptedAt.isNotBlank() &&
            legalAcceptance.userId == accountUserId
        ) {
            runCatching { LegalAcceptanceRepository.record(accountUserId, legalAcceptance.version, legalAcceptance.acceptedAt) }
        }
    }
    if (listenForAccountNotifications && accountUserId.isNotBlank()) {
        AccountRealtimeListener(accountUserId, barberAccount)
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

    if (listenForAccountNotifications && accountUserId.isNotBlank()) {
        AccountScreenPreloader(
            userId = accountUserId,
            barberAccount = barberAccount,
            appearance = appearance,
            activeScreen = if (pendingReset) "" else if (barberAccount) "barber-home" else "client-home",
            onAppearanceChange = onAppearanceChange,
            onNavigate = navigateToScreen,
            onReady = {
                startupReadyUserId = accountUserId
                onStartupReady(accountUserId)
            },
        )
    }

    Box(Modifier.fillMaxSize().background(colors.background)) {
        Image(
            painter = painterResource(R.drawable.salon_header),
            contentDescription = null,
            modifier = Modifier.fillMaxSize().blur(10.dp),
            contentScale = ContentScale.Crop,
        )
        Box(
            Modifier.fillMaxSize().background(colors.backdropOverlay),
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
        composable("feature/barber-notifications") {
            ClientNotificationsScreen(onBack = { navController.popBackStack() }, accountLabel = "CUENTA DE PELUQUERO")
        }
        composable("feature/client-notification-settings") {
            ClientNotificationSettingsScreen(onBack = { navController.popBackStack() })
        }
        composable("feature/barber-notification-settings") {
            ClientNotificationSettingsScreen(
                onBack = { navController.popBackStack() },
                accountLabel = "CUENTA DE PELUQUERO",
            )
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
            BarberProfileManagerScreen("profile", appearance, onAppearanceChange, onNavigate = navigateToScreen)
        }
        composable("feature/barber-works") {
            BarberProfileManagerScreen("gallery", appearance, onAppearanceChange, onNavigate = navigateToScreen)
        }
        composable("feature/barber-balance") {
            BarberBalanceScreen(onNavigate = navigateToScreen)
        }
        composable(Routes.UNSUPPORTED) {
            AccountNoticeScreen(
                title = "Esta cuenta no puede usar esta app",
                description = "Esta versión admite cuentas de cliente y peluquero.",
                action = "Cerrar sesión",
                onAction = { scope.launch { PushTokenRepository.signOut(context) } },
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
    val startupIntroVisible = when (val status = sessionStatus) {
        SessionStatus.Initializing -> true
        is SessionStatus.Authenticated -> {
            val userId = status.session.user?.id.orEmpty()
            userId.isNotBlank() && startupReadyUserId != userId && roleError.isBlank()
        }
        is SessionStatus.RefreshFailure -> routedUserId.isBlank()
        else -> false
    }
    AnimatedVisibility(
        visible = startupIntroVisible,
        enter = fadeIn(tween(220, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(260, easing = FastOutSlowInEasing)),
    ) {
        StartupLoadingOverlay()
    }
    }
}

@Composable
private fun EntryScreen() {
    val colors = LocalClubColors.current
    Box(Modifier.fillMaxSize().background(colors.background))
}

@Composable
private fun StartupLoadingOverlay(onAnimationFinished: () -> Unit = {}) {
    val colors = LocalClubColors.current
    val darkTheme = colors.background.luminance() < 0.5f
    val introBackground = if (darkTheme) Color.Black else Color.White
    val gold = if (darkTheme) Color(0xFFD8B65F) else Color(0xFF8C6718)
    val reduceMotion = remember {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ValueAnimator.areAnimatorsEnabled()
    }
    var revealStage by remember { mutableStateOf(0) }
    var titleLettersVisible by remember { mutableStateOf(0) }
    var clubLettersVisible by remember { mutableStateOf(0) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            revealStage = 4
            titleLettersVisible = "LEGEND".length
            clubLettersVisible = "CLUB".length
            onAnimationFinished()
            return@LaunchedEffect
        }
        delay(120)
        revealStage = 1
        delay(1_150)
        revealStage = 2
        repeat("LEGEND".length) { index ->
            titleLettersVisible = index + 1
            delay(92)
        }
        delay(300)
        revealStage = 3
        repeat("CLUB".length) { index ->
            clubLettersVisible = index + 1
            delay(95)
        }
        delay(120)
        revealStage = 4
        onAnimationFinished()
    }
    val logoScale by animateFloatAsState(
        targetValue = if (revealStage >= 1) 1f else 0.94f,
        animationSpec = if (reduceMotion) snap() else tween(700, easing = LinearOutSlowInEasing),
        label = "startup-logo-reveal",
    )
    val logoRotationY by animateFloatAsState(
        targetValue = if (revealStage >= 1) 0f else -72f,
        animationSpec = if (reduceMotion) snap() else tween(820, easing = LinearOutSlowInEasing),
        label = "startup-logo-rotation-y",
    )
    val logoRotationX by animateFloatAsState(
        targetValue = if (revealStage >= 1) 0f else 16f,
        animationSpec = if (reduceMotion) snap() else tween(820, easing = LinearOutSlowInEasing),
        label = "startup-logo-rotation-x",
    )
    val poleRotationX by animateFloatAsState(
        targetValue = if (revealStage >= 4) 0f else 58f,
        animationSpec = if (reduceMotion) snap() else tween(520, easing = LinearOutSlowInEasing),
        label = "startup-pole-rotation-x",
    )
    Box(
        modifier = Modifier.fillMaxSize().background(introBackground),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(Modifier.size(184.dp), contentAlignment = Alignment.Center) {
                StartupVisibility(
                    visible = revealStage >= 1,
                    enter = if (reduceMotion) EnterTransition.None else {
                        fadeIn(tween(720, easing = LinearOutSlowInEasing)) +
                            slideInVertically(
                                initialOffsetY = { it / 14 },
                                animationSpec = tween(720, easing = LinearOutSlowInEasing),
                            )
                    },
                    reduceMotion = reduceMotion,
                ) {
                    Image(
                        painter = painterResource(R.drawable.legend_club_bear_mark),
                        contentDescription = "Legend Club",
                        modifier = Modifier.size(174.dp).graphicsLayer {
                            scaleX = logoScale
                            scaleY = logoScale
                            rotationY = logoRotationY
                            rotationX = logoRotationX
                            cameraDistance = 12f * density
                        },
                        contentScale = ContentScale.Fit,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
                StartupLetterReveal(
                    text = "LEGEND",
                    visibleCharacters = titleLettersVisible,
                    gold = gold,
                    letterSpacing = 1.dp,
                    fontSize = 34.sp,
                    fontFamily = FontFamily.Serif,
                    reduceMotion = reduceMotion,
                )
            }
            Box(
                modifier = Modifier.fillMaxWidth().height(58.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    StartupLetterReveal(
                        text = "CLUB",
                        visibleCharacters = clubLettersVisible,
                        gold = gold,
                        letterSpacing = 6.dp,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.SansSerif,
                        reduceMotion = reduceMotion,
                    )
                    StartupVisibility(
                        visible = revealStage >= 4,
                        enter = if (reduceMotion) EnterTransition.None else {
                            fadeIn(tween(520, easing = LinearOutSlowInEasing)) +
                                slideInVertically(
                                    initialOffsetY = { it / 8 },
                                    animationSpec = tween(520, easing = LinearOutSlowInEasing),
                                )
                        },
                        reduceMotion = reduceMotion,
                    ) {
                        BarberPoleDivider(
                            modifier = Modifier.padding(top = 3.dp).graphicsLayer {
                                rotationX = poleRotationX
                                cameraDistance = 12f * density
                            },
                            gold = gold,
                            stripe = introBackground,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StartupVisibility(
    visible: Boolean,
    enter: androidx.compose.animation.EnterTransition,
    reduceMotion: Boolean,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = if (reduceMotion) EnterTransition.None else enter,
        exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(180, easing = LinearOutSlowInEasing)),
    ) { content() }
}

@Composable
private fun StartupLetterReveal(
    text: String,
    visibleCharacters: Int,
    gold: Color,
    letterSpacing: Dp,
    fontSize: androidx.compose.ui.unit.TextUnit,
    fontFamily: FontFamily,
    reduceMotion: Boolean,
) {
    androidx.compose.foundation.layout.Row(
        horizontalArrangement = Arrangement.spacedBy(letterSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        text.forEachIndexed { index, character ->
            val visible = index < visibleCharacters
            val alpha by animateFloatAsState(
                targetValue = if (visible) 1f else 0f,
                animationSpec = if (reduceMotion) snap() else tween(160, easing = LinearOutSlowInEasing),
                label = "startup-letter-alpha-$index",
            )
            val rotationX by animateFloatAsState(
                targetValue = if (visible) 0f else 52f,
                animationSpec = if (reduceMotion) snap() else tween(420, easing = LinearOutSlowInEasing),
                label = "startup-letter-rotation-$index",
            )
            val rotationY by animateFloatAsState(
                targetValue = if (visible) 0f else -22f,
                animationSpec = if (reduceMotion) snap() else tween(420, easing = LinearOutSlowInEasing),
                label = "startup-letter-rotation-y-$index",
            )
            val lift by animateFloatAsState(
                targetValue = if (visible) 0f else 10f,
                animationSpec = if (reduceMotion) snap() else tween(420, easing = LinearOutSlowInEasing),
                label = "startup-letter-lift-$index",
            )
            Text(
                text = character.toString(),
                modifier = Modifier.graphicsLayer {
                    this.alpha = alpha
                    this.rotationX = rotationX
                    this.rotationY = rotationY
                    translationY = lift * density
                    cameraDistance = 12f * density
                },
                style = TextStyle(
                    color = gold,
                    fontSize = fontSize,
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }
    }
}

@Composable
private fun BarberPoleDivider(modifier: Modifier = Modifier, gold: Color, stripe: Color) {
    Canvas(modifier.width(176.dp).height(28.dp)) {
        val centerY = size.height / 2f
        val centerX = size.width / 2f
        val poleWidth = 10.dp.toPx()
        val poleHeight = 25.dp.toPx()
        val left = centerX - poleWidth / 2f
        val top = centerY - poleHeight / 2f
        val gap = 9.dp.toPx()

        drawLine(gold, Offset(0f, centerY), Offset(left - gap, centerY), 1.dp.toPx(), StrokeCap.Round)
        drawLine(gold, Offset(left + poleWidth + gap, centerY), Offset(size.width, centerY), 1.dp.toPx(), StrokeCap.Round)
        drawRoundRect(
            color = gold,
            topLeft = Offset(left, top),
            size = Size(poleWidth, poleHeight),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
        )
        clipRect(left = left, top = top, right = left + poleWidth, bottom = top + poleHeight) {
            val stripeSpacing = 8.dp.toPx()
            val stroke = 3.dp.toPx()
            for (index in -3..3) {
                val y = centerY + index * stripeSpacing
                drawLine(
                    color = stripe,
                    start = Offset(left, y + 4.dp.toPx()),
                    end = Offset(left + poleWidth, y - 4.dp.toPx()),
                    strokeWidth = stroke,
                    cap = StrokeCap.Butt,
                )
            }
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
