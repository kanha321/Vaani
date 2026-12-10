package com.kanhaji.vaani

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.kanhaji.core.designsystem.backgrounds.AnimatedBackground
import com.kanhaji.core.navigation.display.ScreenNavDisplay
import com.kanhaji.core.navigation.navigator.LocalNavigator
import com.kanhaji.core.navigation.navigator.rememberAppNavigator
import com.kanhaji.core.shell.ui.ShellScaffold
import com.kanhaji.core.theme.composable.AppTheme
import com.kanhaji.core.theme.manager.ThemeManager
import com.kanhaji.vaani.navigation.DialerHomeNavScreen
import com.kanhaji.vaani.navigation.LocalPendingDial
import com.kanhaji.vaani.navigation.PendingDialPayload

class MainActivity : ComponentActivity() {

    private var pendingDialNumber by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingDialNumber = extractDialNumber(intent)

        setContent {
            val navigator = rememberAppNavigator(DialerHomeNavScreen)
            AppTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AnimatedBackground(
                            type = ThemeManager.backgroundType,
                            enableParallax = ThemeManager.enableParallax
                        )
                        ShellScaffold(
                            canPop = navigator.canPop,
                            onBack = { navigator.pop() }
                        ) {
                            CompositionLocalProvider(
                                LocalNavigator provides navigator,
                                LocalPendingDial provides PendingDialPayload(
                                    number = pendingDialNumber,
                                    consume = { pendingDialNumber = null }
                                )
                            ) {
                                ScreenNavDisplay(navigator = navigator)
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDialNumber(intent)?.let { pendingDialNumber = it }
    }

    private fun extractDialNumber(intent: Intent?): String? {
        val data = intent?.data ?: return null
        if (data.scheme != "tel") return null
        return Uri.decode(data.schemeSpecificPart)?.takeIf { it.isNotBlank() }
    }
}