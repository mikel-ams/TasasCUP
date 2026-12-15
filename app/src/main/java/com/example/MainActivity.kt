package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.prefs.UserPreferencesStore
import com.example.domain.model.ThemeMode
import com.example.domain.model.UserPreferences
import com.example.ui.TasasCupApp
import com.example.ui.theme.TasasCupTheme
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
        deepLinkTab = intent?.getStringExtra(EXTRA_START_TAB)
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
            val windowSizeClass = calculateWindowSizeClass(this)

            TasasCupTheme(
                darkTheme = darkTheme,
                dynamicColor = prefs.useDynamicColor,
                accentPalette = prefs.accentPalette
            ) {
                TasasCupApp(
                    widthSizeClass = windowSizeClass.widthSizeClass,
                    initialTabExtra = deepLinkTab,
                    onConsumeTabExtra = { deepLinkTab = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        deepLinkTab = intent.getStringExtra(EXTRA_START_TAB)
    }

    companion object {
        const val EXTRA_START_TAB = "extra_start_tab"
        const val TAB_CONVERTER = "converter"
        const val TAB_HISTORY = "history"
    }
}
