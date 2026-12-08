package com.legendclub.barberia

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import com.legendclub.barberia.data.SupabaseClientProvider
import com.legendclub.barberia.navigation.LegendClubApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        SupabaseClientProvider.handleDeepLink(intent)
        SupabaseClientProvider.handleNotificationIntent(intent)
        setContent {
            LegendClubApp()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        SupabaseClientProvider.handleDeepLink(intent)
        SupabaseClientProvider.handleNotificationIntent(intent)
    }
}
