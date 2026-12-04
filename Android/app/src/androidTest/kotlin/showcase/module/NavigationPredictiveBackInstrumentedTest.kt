package showcase.module

import android.util.Log
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith

/**
 * Predictive back in SkipUI's NavigationStack, which is Navigation3's NavDisplay. NavDisplay seeks a
 * SeekableTransitionState while the gesture is in progress, and Compose animation 1.12 changed when
 * that transition ends. Drives the gesture through a [DirectNavigationEventInput] on the activity's
 * NavigationEventDispatcher, the same path the platform OnBackInvoked callbacks take.
 */
@RunWith(AndroidJUnit4::class)
class NavigationPredictiveBackInstrumentedTest {

    private val composeTestRule = createAndroidComposeRule<MainActivity>()
    private val input = DirectNavigationEventInput()

    private val semanticsTreeLogger by lazy {
        ComposeSemanticsTreeLogger(composeTestRule, "PredictiveBackTest", "PredictiveBackTree")
    }

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(object : TestWatcher() {
        override fun starting(description: Description) {
            PlaygroundScreenshotHarness.applyShowcaseTabPrefs(
                InstrumentationRegistry.getInstrumentation().targetContext,
            )
        }

        override fun failed(e: Throwable?, description: Description) {
            Log.e("PredictiveBackTest", "Failed ${description.methodName}", e)
            try {
                semanticsTreeLogger.logTree("failed_${description.methodName}")
            } catch (_: Throwable) {
            }
        }
    }).around(composeTestRule)

    @Before
    fun addInput() {
        composeTestRule.runOnUiThread {
            composeTestRule.activity.navigationEventDispatcher.addInput(input)
        }
    }

    @After
    fun removeInput() {
        composeTestRule.runOnUiThread {
            composeTestRule.activity.navigationEventDispatcher.removeInput(input)
        }
    }

    private fun pushDestination() {
        PlaygroundScreenshotHarness.openPlaygroundFromList(composeTestRule, "NavigationStack", "NavigationStack")
        Thread.sleep(600) // NavigationStack throttles rapid navigation
        composeTestRule.onNode(hasText("NavigationLink") and hasClickAction()).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Pushed").assertExists()
        composeTestRule.onNodeWithText("Pop").assertDoesNotExist()
        Thread.sleep(600)
    }

    private fun event(progress: Float) =
        NavigationEvent(
            touchX = 10f + 600f * progress,
            touchY = 1000f,
            progress = progress,
            swipeEdge = NavigationEvent.EDGE_LEFT,
        )

    private fun startAndDragTo(maxProgress: Float) {
        composeTestRule.runOnUiThread { input.backStarted(event(0f)) }
        composeTestRule.waitForIdle()
        var p = 0.1f
        while (p <= maxProgress + 0.001f) {
            val progress = p
            composeTestRule.runOnUiThread { input.backProgressed(event(progress)) }
            composeTestRule.waitForIdle()
            p += 0.1f
        }
    }

    @Test
    fun predictiveBack_midGesture_showsBothDestinations() {
        pushDestination()
        startAndDragTo(0.5f)
        semanticsTreeLogger.logTree("mid_gesture")
        // While seeking, NavDisplay composes the destination being revealed under the current one.
        composeTestRule.onNodeWithText("Pushed").assertExists()
        composeTestRule.onNodeWithText("Pop").assertExists()
        composeTestRule.runOnUiThread { input.backCancelled() }
        composeTestRule.waitForIdle()
    }

    @Test
    fun predictiveBack_cancel_keepsPushedDestination() {
        pushDestination()
        startAndDragTo(0.5f)
        composeTestRule.runOnUiThread { input.backCancelled() }
        composeTestRule.waitForIdle()
        Thread.sleep(500)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Pushed").assertExists()
        composeTestRule.onNodeWithText("Pop").assertDoesNotExist()

        // The destination still works after a cancelled gesture: a committed back pops it.
        composeTestRule.runOnUiThread { composeTestRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Pop").assertExists()
        composeTestRule.onNodeWithText("Pushed").assertDoesNotExist()
    }

    @Test
    fun predictiveBack_commit_popsToRoot() {
        pushDestination()
        startAndDragTo(0.6f)
        composeTestRule.runOnUiThread { input.backCompleted() }
        composeTestRule.waitForIdle()
        Thread.sleep(500)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Pop").assertExists()
        composeTestRule.onNodeWithText("Pushed").assertDoesNotExist()

        // Push again: the stack is still usable after a predictive pop.
        Thread.sleep(600)
        composeTestRule.onNode(hasText("NavigationLink") and hasClickAction()).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Pushed").assertExists()
    }

    @Test
    fun backPress_popsToRoot() {
        pushDestination()
        composeTestRule.runOnUiThread { composeTestRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Pop").assertExists()
        composeTestRule.onNodeWithText("Pushed").assertDoesNotExist()
    }
}
