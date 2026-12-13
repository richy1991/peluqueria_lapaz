package com.legendclub.barberia

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import com.legendclub.barberia.data.SupabaseClientProvider
import com.legendclub.barberia.feature.client.createAccountNotificationChannel
import com.legendclub.barberia.navigation.LegendClubApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        createAccountNotificationChannel(this)
        SupabaseClientProvider.handleDeepLink(intent)
        SupabaseClientProvider.handleNotificationIntent(intent)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Keep the signed-in task warm when Back is pressed at the app root.
                // Screen-level handlers and Navigation Compose still handle inner screens first.
                moveTaskToBack(true)
            }
        })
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
