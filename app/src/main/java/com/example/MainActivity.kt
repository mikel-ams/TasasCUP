package com.example

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.prefs.UserPreferencesStore
import com.example.domain.model.AppAccentPalette
import com.example.domain.model.ThemeMode
import com.example.domain.model.UserPreferences
import com.example.ui.TasasCupApp
import com.example.ui.theme.TasasCupTheme
import com.example.util.AppIconSwitcher
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var preferencesStore: UserPreferencesStore

    private var deepLinkTab by mutableStateOf<String?>(null)

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        deepLinkTab = sanitizeTabExtra(intent?.getStringExtra(EXTRA_START_TAB))
        enableEdgeToEdge()
        setContent {
            val prefs by preferencesStore.preferencesFlow.collectAsStateWithLifecycle(
                initialValue = UserPreferences()
            )
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (prefs.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            val view = LocalView.current

            DisposableEffect(darkTheme, view) {
                val barStyle = if (darkTheme) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
                onDispose {}
            }

            val windowSizeClass = calculateWindowSizeClass(this)

            val useGranateIcon = !prefs.useDynamicColor && prefs.accentPalette == AppAccentPalette.EURO_CLASICO
            LaunchedEffect(useGranateIcon) {
                AppIconSwitcher.scheduleIconSync(useGranateIcon)
            }

            TasasCupTheme(
                darkTheme = darkTheme,
                dynamicColor = prefs.useDynamicColor,
                accentPalette = prefs.accentPalette
            ) {
                TasasCupApp(
                    widthSizeClass = windowSizeClass.widthSizeClass,
                    initialTabExtra = deepLinkTab,
                    onConsumeTabExtra = { deepLinkTab = null },
                    snowfallEnabled = prefs.snowfallEnabled
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        deepLinkTab = sanitizeTabExtra(intent.getStringExtra(EXTRA_START_TAB))
    }

    private fun sanitizeTabExtra(raw: String?): String? =
        raw?.takeIf { it == TAB_CONVERTER || it == TAB_HISTORY }

    companion object {
        const val EXTRA_START_TAB = "extra_start_tab"
        const val TAB_CONVERTER = "converter"
        const val TAB_HISTORY = "history"
    }
}
