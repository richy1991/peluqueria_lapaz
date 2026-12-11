package com.legendclub.barberia.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.legendclub.barberia.data.ScreenSnapshotCache
import com.legendclub.barberia.feature.barber.BarberAgendaScreen
import com.legendclub.barberia.feature.barber.BarberBalanceScreen
import com.legendclub.barberia.feature.barber.BarberProfileManagerScreen
import com.legendclub.barberia.feature.client.ClientBookingScreen
import com.legendclub.barberia.feature.client.ClientEditProfileScreen
import com.legendclub.barberia.feature.client.ClientGalleryScreen
import com.legendclub.barberia.feature.client.ClientHistoryScreen
import com.legendclub.barberia.feature.client.ClientNotificationSettingsScreen
import com.legendclub.barberia.feature.client.ClientNotificationsScreen
import com.legendclub.barberia.feature.client.ClientPointsScreen
import com.legendclub.barberia.feature.client.ClientProductsScreen
import com.legendclub.barberia.feature.client.ClientProfileScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

private const val PRIMARY_SCREEN_READY_TIMEOUT_MS = 2_500L

@Composable
internal fun AccountScreenPreloader(
    userId: String,
    barberAccount: Boolean,
    appearance: String,
    activeScreen: String,
    onAppearanceChange: (String) -> Unit,
    onNavigate: (String) -> Unit,
    onReady: () -> Unit,
) {
    val primarySnapshotKey = ScreenSnapshotCache.key(
        if (barberAccount) "barber-agenda" else "client-home",
        userId,
    )

    LaunchedEffect(userId, barberAccount) {
        // Other screens keep refreshing in parallel. The startup cover only waits for the page
        // the user lands on, then its own loading state handles a slow or unavailable network.
        withTimeoutOrNull(PRIMARY_SCREEN_READY_TIMEOUT_MS) {
            while (ScreenSnapshotCache.needsRefresh(primarySnapshotKey)) delay(50)
        }
        onReady()
    }

    Box(Modifier.size(1.dp).alpha(0f).semantics { invisibleToUser() }) {
        if (barberAccount) {
            if (activeScreen != "barber-home") BarberAgendaScreen(onNavigate)
            BarberBalanceScreen(onNavigate)
            BarberProfileManagerScreen("profile", appearance, onAppearanceChange, onNavigate)
            BarberProfileManagerScreen("gallery", appearance, onAppearanceChange, onNavigate)
            ClientNotificationsScreen(onBack = {}, accountLabel = "CUENTA DE PELUQUERO")
            ClientNotificationSettingsScreen(onBack = {}, accountLabel = "CUENTA DE PELUQUERO")
        } else {
            if (activeScreen != "client-home") com.legendclub.barberia.feature.client.ClientHomeScreen(onNavigate)
            ClientBookingScreen(onBackToHome = {})
            ClientProductsScreen(onNavigate)
            ClientPointsScreen(onNavigate)
            ClientProfileScreen(appearance, onAppearanceChange, onNavigate)
            ClientHistoryScreen(onNavigate, onBack = {})
            ClientEditProfileScreen(onBack = {})
            ClientGalleryScreen(onNavigate, onBack = {})
            ClientNotificationsScreen(onBack = {})
            ClientNotificationSettingsScreen(onBack = {})
        }
    }
}
