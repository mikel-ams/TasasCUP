package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.ui.screens.StockMiniGameOverlay
import com.example.ui.screens.minigame.GAME_PREFS_NAME
import com.example.ui.screens.minigame.GUIDED_TOUR_STEPS
import com.example.ui.screens.minigame.KEY_SEEN_GUIDED_TOUR
import com.example.ui.screens.minigame.KEY_SEEN_TUTORIAL
import com.example.ui.theme.LocalReduceMotion
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BrokerGuidedTourTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun markTutorialSeen() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences(GAME_PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear()
            .putBoolean(KEY_SEEN_TUTORIAL, true)
            .putBoolean(KEY_SEEN_GUIDED_TOUR, true)
            .commit()
    }

    private fun clearGamePrefs() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences(GAME_PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-port-xhdpi")
    fun guidedTour_launchesFromButton_stepsThroughAllAndFinishes() {
        markTutorialSeen()
        val context = ApplicationProvider.getApplicationContext<Context>()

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

        // Abrir el menú desplegable del SplitButton y lanzar la guía interactiva
        composeRule.onNodeWithTag("game_header_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("game_guided_tour_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("game_guided_tour_overlay").assertIsDisplayed()
        composeRule.onNodeWithTag("game_guide_step_title")
            .assertTextEquals(context.getString(GUIDED_TOUR_STEPS[0].titleRes))

        // Avanzar y verificar retroceso
        composeRule.onNodeWithTag("game_guide_next").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("game_guide_step_title")
            .assertTextEquals(context.getString(GUIDED_TOUR_STEPS[1].titleRes))

        composeRule.onNodeWithTag("game_guide_prev").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("game_guide_step_title")
            .assertTextEquals(context.getString(GUIDED_TOUR_STEPS[0].titleRes))

        // Recorrer hasta el final y finalizar
        repeat(GUIDED_TOUR_STEPS.lastIndex) { step ->
            composeRule.onNodeWithTag("game_guide_next").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("game_guide_step_title")
                .assertTextEquals(context.getString(GUIDED_TOUR_STEPS[step + 1].titleRes))
        }

        composeRule.onNodeWithTag("game_guide_finish").performClick()
        composeRule.waitForIdle()
        assertTrue(
            composeRule.onAllNodesWithTag("game_guided_tour_overlay").fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-port-xhdpi")
    fun firstLaunch_opensGuidedTourFirst_andMenuCanStillOpenSummaryTutorial() {
        clearGamePrefs()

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

        // Al abrir el juego por primera vez, el recorrido guiado es lo primero que sale
        composeRule.onNodeWithTag("game_guided_tour_overlay").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithTag("game_tutorial_card").fetchSemanticsNodes().isEmpty()
        )

        // Omitir la guía interactiva y comprobar que el menú sigue abriendo el tutorial resumen
        composeRule.onNodeWithTag("game_guide_skip").performClick()
        composeRule.waitForIdle()
        assertTrue(
            composeRule.onAllNodesWithTag("game_guided_tour_overlay").fetchSemanticsNodes().isEmpty()
        )

        composeRule.onNodeWithTag("game_header_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("game_tutorial_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("game_tutorial_card").assertIsDisplayed()

        // Desde el tutorial resumen también se puede relanzar el recorrido guiado
        composeRule.onNodeWithTag("game_tutorial_launch_guide").performClick()
        composeRule.waitForIdle()
        assertTrue(
            composeRule.onAllNodesWithTag("game_tutorial_card").fetchSemanticsNodes().isEmpty()
        )
        composeRule.onNodeWithTag("game_guided_tour_overlay").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp-port-xhdpi")
    fun guidedTour_doesNotOverflowOnNarrowPhoneAcrossSteps() {
        clearGamePrefs()

        composeRule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    Box(modifier = Modifier.size(width = 360.dp, height = 740.dp)) {
                        StockMiniGameOverlay(onDismiss = {})
                    }
                }
            }
        }
        composeRule.waitForIdle()

        repeat(GUIDED_TOUR_STEPS.size) { index ->
            val bounds = composeRule.onNodeWithTag("game_guided_tour_card")
                .assertIsDisplayed()
                .getUnclippedBoundsInRoot()
            assertTrue(
                "Step $index overflows horizontally: left=${bounds.left}, right=${bounds.right}",
                bounds.left >= (-0.5).dp && bounds.right <= 360.5.dp
            )
            assertTrue(
                "Step $index overflows vertically: top=${bounds.top}, bottom=${bounds.bottom}",
                bounds.top >= (-0.5).dp && bounds.bottom <= 740.5.dp
            )
            if (index < GUIDED_TOUR_STEPS.lastIndex) {
                composeRule.onNodeWithTag("game_guide_next").performClick()
                composeRule.waitForIdle()
            }
        }
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-xhdpi")
    fun guidedTour_rendersCleanlyInCompactLandscape() {
        markTutorialSeen()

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

        composeRule.onNodeWithTag("game_header_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("game_guided_tour_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("game_guided_tour_overlay").assertIsDisplayed()
        composeRule.onNodeWithTag("game_guided_tour_card").assertIsDisplayed()
        composeRule.onNodeWithTag("game_guide_next").assertIsDisplayed()
        composeRule.onNodeWithTag("game_guide_skip").assertIsDisplayed()
    }
}
