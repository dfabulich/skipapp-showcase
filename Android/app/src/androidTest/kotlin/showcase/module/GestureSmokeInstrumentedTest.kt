package showcase.module

import android.util.Log
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith

/**
 * Outcome-level smoke tests for drag and fling gestures (pager, sheet, list swipe actions).
 * They check where each gesture settles, not pixels, so they can run unchanged on Compose 1.11 and 1.12.
 */
@RunWith(AndroidJUnit4::class)
class GestureSmokeInstrumentedTest {

    private val composeTestRule = createAndroidComposeRule<MainActivity>()

    private val semanticsTreeLogger by lazy {
        ComposeSemanticsTreeLogger(composeTestRule, "GestureSmokeTest", "GestureSmokeTree")
    }

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(object : TestWatcher() {
        override fun starting(description: Description) {
            PlaygroundScreenshotHarness.applyShowcaseTabPrefs(
                InstrumentationRegistry.getInstrumentation().targetContext,
            )
        }

        override fun failed(e: Throwable?, description: Description) {
            Log.e("GestureSmokeTest", "Failed ${description.methodName}", e)
            try {
                semanticsTreeLogger.logTree("failed_${description.methodName}")
            } catch (_: Throwable) {
            }
        }
    }).around(composeTestRule)

    private fun settle() {
        composeTestRule.waitForIdle()
        Thread.sleep(700)
        composeTestRule.waitForIdle()
    }

    private fun openPagingTab() {
        PlaygroundScreenshotHarness.openPlaygroundFromList(composeTestRule, "TabView", "TabView")
        composeTestRule.onNode(hasText("Switch to Paging") and hasClickAction()).performClick()
        settle()
        composeTestRule.onNodeWithText("Current Page: 2").assertExists()
    }

    /** Horizontal swipe across the paging TabView, as a fraction of its width. */
    private fun swipePager(fraction: Float, durationMillis: Long) {
        composeTestRule.onNodeWithText("Paging Tab 2").performTouchInput {
            val y = centerY
            val startX = width * 0.8f
            swipe(Offset(startX, y), Offset(startX - width * fraction, y), durationMillis)
        }
        settle()
    }

    @Test
    fun pager_fastShortSwipe_advancesOnePage() {
        openPagingTab()
        swipePager(fraction = 0.25f, durationMillis = 80)
        composeTestRule.onNodeWithText("Current Page: 3").assertExists()
    }

    @Test
    fun pager_slowLongSwipe_advancesOnePage() {
        openPagingTab()
        swipePager(fraction = 0.7f, durationMillis = 1_500)
        composeTestRule.onNodeWithText("Current Page: 3").assertExists()
    }

    @Test
    fun pager_slowShortSwipe_snapsBack() {
        openPagingTab()
        swipePager(fraction = 0.2f, durationMillis = 1_500)
        composeTestRule.onNodeWithText("Current Page: 2").assertExists()
    }

    private fun presentItemSheet() {
        PlaygroundScreenshotHarness.openPlaygroundFromList(composeTestRule, "Sheet", "Sheet")
        composeTestRule.onNode(hasText("Present item sheet: 1") and hasClickAction()).performClick()
        settle()
        composeTestRule.onNodeWithText("Value: 1").assertExists()
    }

    private fun dragSheetDown(distancePx: Float, durationMillis: Long) {
        composeTestRule.onNodeWithText("Value: 1").performTouchInput {
            swipe(center, center + Offset(0f, distancePx), durationMillis)
        }
        settle()
    }

    @Test
    fun sheet_fastSwipeDown_dismisses() {
        presentItemSheet()
        dragSheetDown(distancePx = 400f, durationMillis = 80)
        composeTestRule.onNodeWithText("Value: 1").assertDoesNotExist()
    }

    @Test
    fun sheet_slowShortDrag_staysPresented() {
        presentItemSheet()
        dragSheetDown(distancePx = 80f, durationMillis = 1_000)
        composeTestRule.onNodeWithText("Value: 1").assertExists()
    }

    @Test
    fun listSwipeAction_revealsAndRunsAction() {
        PlaygroundScreenshotHarness.openPlaygroundFromList(composeTestRule, "List", "List")
        composeTestRule.onNode(hasText(".swipeActions") and hasClickAction()).performClick()
        settle()
        composeTestRule.onNodeWithText("Row 1 — Add to favorites").performTouchInput {
            swipe(Offset(width * 0.9f, centerY), Offset(width * 0.55f, centerY), 400)
        }
        settle()
        composeTestRule.onNode(hasText("Pin") and hasClickAction()).performClick()
        settle()
        composeTestRule.onNodeWithText("Pinned row 1").assertExists()
    }
}
