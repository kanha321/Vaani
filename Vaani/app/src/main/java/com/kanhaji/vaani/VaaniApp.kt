package com.kanhaji.vaani

import android.app.Application
import com.kanhaji.core.designsystem.backgrounds.BackgroundType
import com.kanhaji.core.framework.coreModules
import com.kanhaji.core.storage.provider.KSafeProvider
import com.kanhaji.core.storage.provider.initKSafe
import com.kanhaji.core.theme.manager.ThemeConfig
import com.kanhaji.core.theme.manager.ThemeManager
import com.kanhaji.core.theme.manager.ThemeType
import com.kanhaji.feature.settings.di.settingsModule
import com.kanhaji.vaani.di.vaaniModules
import com.materialkolor.PaletteStyle
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class VaaniApp : Application() {
    override fun onCreate() {
        super.onCreate()
        initKSafe(this)

        startKoin {
            androidContext(this@VaaniApp)
            modules(coreModules + settingsModule + vaaniModules)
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
    }
}
