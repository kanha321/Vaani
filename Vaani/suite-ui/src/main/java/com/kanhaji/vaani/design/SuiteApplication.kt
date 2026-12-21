package com.kanhaji.vaani.design

import android.app.Application
import android.app.UiModeManager
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import com.kanhaji.core.designsystem.backgrounds.BackgroundType
import com.kanhaji.core.framework.coreModules
import com.kanhaji.core.storage.provider.KSafeProvider
import com.kanhaji.core.storage.provider.initKSafe
import com.kanhaji.core.theme.manager.ThemeConfig
import com.kanhaji.core.theme.manager.ThemeManager
import com.kanhaji.core.theme.manager.ThemeType
import com.kanhaji.feature.settings.di.settingsModule
import org.koin.core.module.Module
import com.materialkolor.PaletteStyle
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

abstract class SuiteApplication : Application() {
    protected abstract val appModules: List<Module>
    override fun onCreate() {
        super.onCreate()
        initKSafe(this)

        startKoin {
            androidContext(this@SuiteApplication)
            modules(coreModules + settingsModule + appModules)
        }

        ThemeManager.initialize(
            kSafeProvider = KSafeProvider,
            initialConfig = ThemeConfig(
                defaultThemeType = ThemeType.SYSTEM,
                defaultIsDynamicColor = true,
                defaultSeedColorHex = "#3584E4",
                defaultPaletteStyle = PaletteStyle.TonalSpot,
                defaultPureBlack = false,
                defaultBackgroundType = BackgroundType.CIRCLES,
                defaultEnableParallax = true
            )
        )
        // Android uses this persisted mode for the next process's starting window.
        val modeManager = getSystemService(UiModeManager::class.java)
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
            snapshotFlow { ThemeManager.currentThemeType }.collect { theme ->
                val mode = when (theme) {
                    ThemeType.LIGHT -> UiModeManager.MODE_NIGHT_NO
                    ThemeType.DARK -> UiModeManager.MODE_NIGHT_YES
                    ThemeType.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
                }
                modeManager?.setApplicationNightMode(mode)
            }
        }
    }
}
