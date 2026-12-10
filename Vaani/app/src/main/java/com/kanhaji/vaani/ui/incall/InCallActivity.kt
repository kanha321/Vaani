package com.kanhaji.vaani.ui.incall

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.designsystem.backgrounds.AnimatedBackground
import com.kanhaji.core.theme.composable.AppTheme
import com.kanhaji.core.theme.manager.ThemeManager
import com.kanhaji.vaani.domain.CallController
import com.kanhaji.vaani.model.ActiveCallPhase
import kotlinx.coroutines.delay
import org.koin.android.ext.android.inject

class InCallActivity : ComponentActivity() {

    private val callController: CallController by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        enableEdgeToEdge()

        setContent {
            val activeCall by callController.callState.collectAsStateWithLifecycle()

            LaunchedEffect(activeCall?.phase) {
                val phase = activeCall?.phase
                if (phase == null || phase == ActiveCallPhase.DISCONNECTED) {
                    delay(400L)
                    if (callController.callState.value == null ||
                        callController.callState.value?.phase == ActiveCallPhase.DISCONNECTED
                    ) {
                        finish()
                    }
                }
            }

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
                        InCallScreen()
                    }
                }
            }
        }
    }
}
