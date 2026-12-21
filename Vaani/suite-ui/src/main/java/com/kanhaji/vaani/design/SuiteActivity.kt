package com.kanhaji.vaani.design

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.graphics.drawable.ColorDrawable
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.view.animation.DecelerateInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import com.kanhaji.core.designsystem.backgrounds.AnimatedBackground
import com.kanhaji.core.navigation.display.ScreenNavDisplay
import com.kanhaji.core.navigation.navigator.LocalNavigator
import com.kanhaji.core.navigation.navigator.rememberAppNavigator
import com.kanhaji.core.navigation.screen.NavScreen
import com.kanhaji.core.shell.ui.ShellScaffold
import com.kanhaji.core.theme.composable.AppTheme
import com.kanhaji.core.theme.manager.ThemeManager
import com.kanhaji.vaani.routes.SuiteApp
import com.kanhaji.vaani.routes.SuiteIntents
import com.kanhaji.vaani.routes.SuiteRoute

val LocalSuiteBack = staticCompositionLocalOf<() -> Unit> { {} }

abstract class SuiteActivity(private val owner: SuiteApp, private val suiteEntry: Boolean) : ComponentActivity() {
    protected abstract val home: NavScreen
    protected abstract fun destination(route: SuiteRoute): NavScreen?
    protected abstract fun platformRoute(intent: Intent): SuiteRoute?

    private var nextRoute by mutableStateOf<NavScreen?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        splashScreen.setOnExitAnimationListener { splash ->
            Log.d("VaaniLaunch", "Starting window exiting for ${owner.name}")
            splash.animate().alpha(0f).setDuration(180L)
                .setInterpolator(DecelerateInterpolator())
                .setListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) { splash.remove() }
                    override fun onAnimationCancel(animation: Animator) { splash.remove() }
                }).start()
        }
        enableEdgeToEdge()
        val initial = resolve(intent)
        if (suiteEntry && initial == null) {
            finish()
            return
        }
        val root = initial ?: home
        setContent {
            val navigator = rememberAppNavigator(root)
            val pending = nextRoute
            LaunchedEffect(pending) {
                if (pending != null) {
                    navigator.clearAndNavigate(pending)
                    nextRoute = null
                }
            }
            val back: () -> Unit = { if (!navigator.pop()) finish() }
            AppTheme {
                val background = MaterialTheme.colorScheme.background.toArgb()
                SideEffect { window.setBackgroundDrawable(ColorDrawable(background)) }
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AnimatedBackground(ThemeManager.backgroundType, enableParallax = ThemeManager.enableParallax)
                        ShellScaffold(canPop = navigator.canPop, onBack = back) {
                            CompositionLocalProvider(LocalNavigator provides navigator, LocalSuiteBack provides back) {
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
        nextRoute = resolve(intent)
    }

    private fun resolve(intent: Intent): NavScreen? =
        (if (suiteEntry) SuiteIntents.decode(intent, owner) else platformRoute(intent))
            ?.takeIf { it.screen.owner == owner && it.isValid() }?.let(::destination)
}
