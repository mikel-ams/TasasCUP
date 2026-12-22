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

        // Cerrar tutorial si aparece en primer inicio
        runCatching {
            composeRule.onNodeWithTag("game_tutorial_skip").performClick()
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
            composeRule.onNodeWithTag("game_tutorial_skip").performClick()
            composeRule.waitForIdle()
        }

        val chartNode = composeRule.onNodeWithTag("game_chart_plot")
        chartNode.assertIsDisplayed()
        val chartBounds = chartNode.getUnclippedBoundsInRoot()
        assertTrue(
            "Expected chart height >= 110.dp in short 310dp landscape, was ${chartBounds.height}",
            chartBounds.height >= 110.dp
        )
    }
}
