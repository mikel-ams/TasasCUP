package com.example

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import com.example.data.repository.RatesBundle
import com.example.util.HavanaTime
import com.example.domain.model.AppUpdateState
import com.example.domain.model.GitHubApkAsset
import com.example.domain.model.GitHubReleaseInfo
import com.example.domain.model.RateEntry
import com.example.domain.model.SemVer
import com.example.domain.model.DataSourceType
import com.example.ui.components.AppUpdateCard
import com.example.ui.components.CurrencyDetailOverlay
import com.example.ui.screens.HomeScreen
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.viewmodel.HomeUiState
import com.example.ui.viewmodel.SyncStatus
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HomeAndUpdateUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @OptIn(ExperimentalSharedTransitionApi::class)
    @Test
    fun `HomeScreen renders skeleton during initial loading and empty retry card when offline without data`() {
        var uiState by mutableStateOf(
            HomeUiState(
                bundle = null,
                isInitialLoading = true,
                isRefreshing = true
            )
        )

        composeRule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    SharedTransitionLayout {
                        HomeScreen(
                            uiState = uiState,
                            widthSizeClass = WindowWidthSizeClass.Compact,
                            sharedTransitionScope = this,
                            onSelectTab = {},
                            onRefresh = {},
                            onOpenDetail = {},
                            onNavigateToConverter = {},
                            onDismissError = {}
                        )
                    }
                }
            }
        }
        composeRule.onNodeWithTag("home_rates_skeleton").assertIsDisplayed()

        // Sin datos y sin carga activa: muestra tarjeta vacía con botón de reintento
        uiState = HomeUiState(
            bundle = null,
            isInitialLoading = false,
            isRefreshing = false,
            syncStatus = SyncStatus.FAILED
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("empty_retry_button").assertIsDisplayed()
    }

    @OptIn(ExperimentalSharedTransitionApi::class)
    @Test
    fun `HomeScreen card click opens CurrencyDetailOverlay with shared transition and backdrop click closes it`() {
        val now = ZonedDateTime.of(2026, 12, 18, 10, 0, 0, 0, HavanaTime.ZONE_ID)
        val usd = RateEntry("USD", "Dólar Estadounidense", 365.0, 2.0, now, "api")
        val eur = RateEntry("EUR", "Euro", 380.0, -1.0, now, "api")
        val bundle = RatesBundle(
            informal = listOf(usd, eur),
            formal = emptyList(),
            informalSource = DataSourceType.API,
            informalTimestamp = now,
            formalTimestamp = null,
            isInformalApproximate = false,
            isFormalApproximate = false
        )

        var selectedDetailCode by mutableStateOf<String?>(null)

        composeRule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    SharedTransitionLayout {
                        val backdropHaze = rememberHazeState()
                        val detailEntry = selectedDetailCode?.let { code ->
                            bundle.informal.firstOrNull { it.code == code }
                        }
                        Box(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .hazeSource(state = backdropHaze)
                            ) {
                                HomeScreen(
                                    uiState = HomeUiState(
                                        bundle = bundle,
                                        primaryCurrency = "USD",
                                        selectedDetailCode = selectedDetailCode,
                                        isInitialLoading = false,
                                        isRefreshing = false
                                    ),
                                    widthSizeClass = WindowWidthSizeClass.Compact,
                                    sharedTransitionScope = this@SharedTransitionLayout,
                                    onSelectTab = {},
                                    onRefresh = {},
                                    onOpenDetail = { selectedDetailCode = it },
                                    onNavigateToConverter = {},
                                    onDismissError = {}
                                )
                            }
                            AnimatedVisibility(
                                visible = detailEntry != null,
                                enter = EnterTransition.None,
                                exit = ExitTransition.None
                            ) {
                                detailEntry?.let { entry ->
                                    CurrencyDetailOverlay(
                                        entry = entry,
                                        history7d = emptyList(),
                                        isPrimary = entry.code == "USD",
                                        backdropHazeState = backdropHaze,
                                        sharedTransitionScope = this@SharedTransitionLayout,
                                        animatedVisibilityScope = this,
                                        onSetPrimary = {},
                                        onOpenConverter = {},
                                        onOpenHistory = {},
                                        onClose = { selectedDetailCode = null }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Abrir tarjeta principal USD
        composeRule.onNodeWithTag("hero_rate_card").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals("USD", selectedDetailCode)
        composeRule.onNodeWithTag("detail_card_USD").assertIsDisplayed()

        // Cerrar tocando el fondo desenfocado fuera de la tarjeta centrada
        composeRule.onNodeWithTag("detail_overlay_backdrop").performTouchInput {
            click(Offset(4f, 4f))
        }
        composeRule.waitForIdle()
        assertNull(selectedDetailCode)
        composeRule.onNodeWithTag("hero_rate_card").assertIsDisplayed()

        // Desplazar y abrir tarjeta secundaria EUR (debe mostrar botón "Marcar como moneda principal")
        composeRule.onNodeWithTag("home_rates_grid")
            .performScrollToNode(hasTestTag("currency_card_EUR"))
        composeRule.onNodeWithTag("currency_card_EUR")
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        assertEquals("EUR", selectedDetailCode)
        composeRule.onNodeWithTag("detail_card_EUR").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_set_primary_button").assertIsDisplayed()
    }

    @Test
    fun `AppUpdateCard renders check download permission and install controls across states`() {
        val release = GitHubReleaseInfo(
            tagName = "v1.2.0",
            version = SemVer(1, 2, 0),
            name = "TasasCUP v1.2.0",
            body = "Actualización disponible",
            htmlUrl = "https://github.com/mikel-ams/TasasCUP/releases/tag/v1.2.0",
            publishedAt = null,
            apkAsset = GitHubApkAsset(
                name = "TasasCUP-v1.2.0-release.apk",
                downloadUrl = "https://github.com/mikel-ams/TasasCUP/releases/download/v1.2.0/TasasCUP-v1.2.0-release.apk",
                sizeBytes = 4_200_000L
            )
        )

        var updateState by mutableStateOf<AppUpdateState>(AppUpdateState.Idle)

        composeRule.setContent {
            MaterialTheme {
                AppUpdateCard(
                    updateState = updateState,
                    onCheckForUpdates = {},
                    onDownloadUpdate = {},
                    onCancelDownload = {},
                    onInstallApk = {},
                    onOpenInstallPermissionSettings = {},
                    onRefreshInstallPermission = {}
                )
            }
        }
        composeRule.onNodeWithTag("updates_check_button").assertIsDisplayed()

        updateState = AppUpdateState.UpdateAvailable(release)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("updates_available_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("updates_download_button").assertIsDisplayed()

        updateState = AppUpdateState.ReadyToInstall(
            release = release,
            apkFile = File("dummy.apk"),
            canInstallPackages = false
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("updates_grant_permission_button").assertIsDisplayed()

        updateState = AppUpdateState.ReadyToInstall(
            release = release,
            apkFile = File("dummy.apk"),
            canInstallPackages = true
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("updates_install_button").assertIsDisplayed()
    }
}
