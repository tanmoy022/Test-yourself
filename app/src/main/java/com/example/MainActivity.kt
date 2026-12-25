package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.core.configureAppCheck
import com.example.ui.navigation.TestYourselfApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI, ViewModels, or Firebase operations.
        configureAppCheck(this, intent)

        // STEP 2: Enable edge-to-edge layout across notches and gesture bars.
        enableEdgeToEdge()

        // STEP 3: Create manual DI container and mount Compose app.
        val appContainer = AppContainer(applicationContext)
        setContent {
            TestYourselfApp(container = appContainer)
        }
    }
}
