package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import com.example.ui.components.ChangelogBottomSheet
import com.example.ui.theme.LocalReduceMotion
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChangelogBottomSheetUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w412dp-h915dp-port-xhdpi")
    fun changelogSheet_hidesSubtitleAndOverlaysHeaderAboveFeaturedCard() {
        val sampleMarkdown = """
            ## [1.2.0] - 2026-12-23
            ### Novedades
            - Mejora visual en el historial de cambios.

            ## [1.0.0] - 2026-12-01
            ### Añadido
            - Primera versión pública.
        """.trimIndent()

        composeRule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    ChangelogBottomSheet(
                        title = "Historial de cambios",
                        markdown = sampleMarkdown,
                        showFullHistory = true,
                        onShowFullHistory = {},
                        onDismiss = {},
                        installedVersionName = "1.2.0"
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("changelog_bottom_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("changelog_header_overlay").assertIsDisplayed()
        composeRule.onNodeWithText("Historial de cambios").assertIsDisplayed()
        assertTrue(
            "Expected subtitle under changelog title to be removed",
            composeRule.onAllNodesWithText("Novedades y correcciones de cada versión.")
                .fetchSemanticsNodes().isEmpty()
        )

        val headerBounds = composeRule.onNodeWithTag("changelog_header_overlay").getUnclippedBoundsInRoot()
        val cardBounds = composeRule.onNodeWithTag("changelog_featured_card").getUnclippedBoundsInRoot()
        assertTrue(
            "Expected featured card to start below the overlaid header (header bottom=${headerBounds.bottom}, card top=${cardBounds.top})",
            cardBounds.top >= headerBounds.bottom
        )
    }
}
