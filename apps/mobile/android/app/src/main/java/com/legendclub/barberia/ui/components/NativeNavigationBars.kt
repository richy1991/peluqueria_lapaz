package com.legendclub.barberia.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import com.legendclub.barberia.ui.icons.filled.AccountBalanceWallet
import com.legendclub.barberia.ui.icons.filled.Image
import androidx.compose.material.icons.filled.Person
import com.legendclub.barberia.ui.icons.filled.PersonOutline
import com.legendclub.barberia.ui.icons.filled.StarOutline
import com.legendclub.barberia.ui.icons.filled.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legendclub.barberia.ui.theme.LocalClubColors

@Composable
fun ClientNavigationBar(active: String, onNavigate: (String) -> Unit) {
    val colors = LocalClubColors.current
    val destinations = listOf(
        Triple("inicio", "Inicio", Icons.Default.Home),
        Triple("productos", "Productos", Icons.Default.Storefront),
        Triple("puntos", "Puntos", Icons.Default.StarOutline),
        Triple("perfil", "Perfil", Icons.Default.PersonOutline),
    )
    ClubNavigationBarFrame(colors.surface) {
        destinations.forEach { (key, label, icon) ->
            NavigationBarItem(
                selected = active == key,
                onClick = { onNavigate(key) },
                icon = { Icon(icon, contentDescription = label) },
                label = { Text(label, fontSize = 9.sp) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = colors.accent,
                    selectedTextColor = colors.accent,
                    indicatorColor = colors.accentSoft,
                    unselectedIconColor = colors.muted,
                    unselectedTextColor = colors.muted,
                ),
            )
        }
    }
}

@Composable
fun BarberNavigationBar(active: String, onNavigate: (String) -> Unit) {
    val colors = LocalClubColors.current
    val destinations = listOf(
        Triple("agenda", "Inicio", Icons.Default.Home),
        Triple("trabajos", "Trabajos", Icons.Default.Image),
        Triple("balance", "Balance", Icons.Default.AccountBalanceWallet),
        Triple("perfil", "Perfil", Icons.Default.Person),
    )
    ClubNavigationBarFrame(colors.surface) {
        destinations.forEach { (key, label, icon) ->
            NavigationBarItem(
                selected = active == key,
                onClick = { onNavigate(key) },
                icon = { Icon(icon, contentDescription = label) },
                label = { Text(label, fontSize = 9.sp) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = colors.accent,
                    selectedTextColor = colors.accent,
                    indicatorColor = colors.accentSoft,
                    unselectedIconColor = colors.muted,
                    unselectedTextColor = colors.muted,
                ),
            )
        }
    }
}

@Composable
private fun ClubNavigationBarFrame(containerColor: Color, content: @Composable RowScope.() -> Unit) {
    val hidden = LocalClubNavBarHidden.current
    if (!hidden) {
        NavigationBar(
            modifier = Modifier.shadow(10.dp),
            containerColor = containerColor,
            tonalElevation = 0.dp,
            content = content,
        )
    }
}
