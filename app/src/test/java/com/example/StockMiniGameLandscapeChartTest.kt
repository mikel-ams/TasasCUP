package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.example.ui.screens.StockMiniGameOverlay
import com.example.ui.theme.LocalReduceMotion
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StockMiniGameLandscapeChartTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-xhdpi")
    fun landscape360dp_rendersVisibleCandlestickChartAndQtyButtons() {
        composeRule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    Box(modifier = Modifier.size(width = 800.dp, height = 360.dp)) {
                        StockMiniGameOverlay(onDismiss = {})
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // Cerrar recorrido guiado si aparece en primer inicio
        runCatching {
            composeRule.onNodeWithTag("game_guide_skip").performClick()
            composeRule.waitForIdle()
        }

        val chartNode = composeRule.onNodeWithTag("game_chart_plot")
        chartNode.assertIsDisplayed()
        val chartBounds = chartNode.getUnclippedBoundsInRoot()
        assertTrue(
            "Expected chart height >= 120.dp in 360dp landscape, was ${chartBounds.height}",
            chartBounds.height >= 120.dp
        )

        // Controles de compra/venta y botones de cantidad visibles
        composeRule.onNodeWithTag("game_qty_1").assertIsDisplayed()
        composeRule.onNodeWithTag("game_qty_100").assertIsDisplayed()
        composeRule.onNodeWithTag("game_buy_1").assertIsDisplayed()
        composeRule.onNodeWithTag("game_sell_1").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w720dp-h310dp-land-xhdpi")
    fun landscapeShort310dp_stillRendersMinimumVisibleChartHeight() {
        composeRule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    Box(modifier = Modifier.size(width = 720.dp, height = 310.dp)) {
                        StockMiniGameOverlay(onDismiss = {})
                    }
                }
            }
        }
        composeRule.waitForIdle()

        runCatching {
            composeRule.onNodeWithTag("game_guide_skip").performClick()
            composeRule.waitForIdle()
        }

        val chartNode = composeRule.onNodeWithTag("game_chart_plot")
        chartNode.assertIsDisplayed()
        val chartBounds = chartNode.getUnclippedBoundsInRoot()
        assertTrue(
            "Expected chart height >= 110.dp in short 310dp landscape, was ${chartBounds.height}",
            chartBounds.height >= 110.dp
        )

        composeRule.onNodeWithTag("game_portfolio_card").assertIsDisplayed()
        composeRule.onNodeWithTag("game_qty_1").assertIsDisplayed()
        composeRule.onNodeWithTag("game_qty_100").assertIsDisplayed()
        composeRule.onNodeWithTag("game_buy_1").assertIsDisplayed()
        composeRule.onNodeWithTag("game_sell_1").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w915dp-h412dp-land-xhdpi")
    fun landscapeWidePhone412dp_fillsRightColumnWithoutDeadBottomGap() {
        composeRule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    Box(modifier = Modifier.size(width = 915.dp, height = 412.dp)) {
                        StockMiniGameOverlay(onDismiss = {})
                    }
                }
            }
        }
        composeRule.waitForIdle()

        runCatching {
            composeRule.onNodeWithTag("game_guide_skip").performClick()
            composeRule.waitForIdle()
        }

        val chartBounds = composeRule.onNodeWithTag("game_chart_plot").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(
            "Expected generous chart height >= 160.dp on 412dp wide phone, was ${chartBounds.height}",
            chartBounds.height >= 160.dp
        )

        composeRule.onNodeWithTag("game_portfolio_card").assertIsDisplayed()
        composeRule.onNodeWithTag("game_qty_1").assertIsDisplayed()
        composeRule.onNodeWithTag("game_qty_100").assertIsDisplayed()
        val buyBounds = composeRule.onNodeWithTag("game_buy_1").assertIsDisplayed().getUnclippedBoundsInRoot()
        composeRule.onNodeWithTag("game_sell_1").assertIsDisplayed()
        assertTrue(
            "Expected Buy button to fill near bottom of right column (>= 330.dp), was ${buyBounds.bottom}",
            buyBounds.bottom >= 330.dp
        )
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-port-xhdpi")
    fun portrait_keepsPortfolioVisibleAcrossTabs_andUsesDropdownAndTwoRowChips() {
        composeRule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    Box(modifier = Modifier.size(width = 412.dp, height = 915.dp)) {
                        StockMiniGameOverlay(onDismiss = {})
                    }
                }
            }
        }
        composeRule.waitForIdle()

        runCatching {
            composeRule.onNodeWithTag("game_guide_skip").performClick()
            composeRule.waitForIdle()
        }

        // SplitButton en cabecera: Pausa exterior + menú desplegable; chips de activos en dos filas (3 y 3)
        composeRule.onNodeWithTag("game_pause_button").assertIsDisplayed()
        composeRule.onNodeWithTag("game_header_menu_button").assertIsDisplayed()
        composeRule.onNodeWithTag("game_portfolio_card").assertIsDisplayed()
        composeRule.onNodeWithTag("game_portfolio_fade").assertIsDisplayed()
        val habBounds = composeRule.onNodeWithTag("game_asset_HAB").getUnclippedBoundsInRoot()
        val azuBounds = composeRule.onNodeWithTag("game_asset_AZÚ").getUnclippedBoundsInRoot()
        assertTrue(
            "Expected second row chip AZÚ below first row chip HAB",
            azuBounds.top > habBounds.top
        )

        // El menú desplegable contiene controles, guardado, rotar, reiniciar, resetear progreso y cerrar
        composeRule.onNodeWithTag("game_header_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("game_speed_button").assertIsDisplayed()
        composeRule.onNodeWithTag("game_haptics_button").assertIsDisplayed()
        composeRule.onNodeWithTag("game_saves_button").assertIsDisplayed()
        composeRule.onNodeWithTag("game_landscape_button").assertIsDisplayed()
        composeRule.onNodeWithTag("game_reset_button").assertIsDisplayed()
        composeRule.onNodeWithTag("game_reset_progress_button").assertIsDisplayed()
        composeRule.onNodeWithTag("game_close_button").assertIsDisplayed()

        // Resetear progreso abre alerta de confirmación
        composeRule.onNodeWithTag("game_reset_progress_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("game_reset_progress_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("game_reset_progress_cancel").performClick()
        composeRule.waitForIdle()

        // Patrimonio fijo sigue visible en Misiones (con misiones secundarias) y Habilidades
        composeRule.onNodeWithTag("game_tab_missions").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("game_portfolio_card").assertIsDisplayed()
        composeRule.onNodeWithTag("game_main_mission_0").assertIsDisplayed()

        composeRule.onNodeWithTag("game_tab_skills").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("game_portfolio_card").assertIsDisplayed()
    }
}
