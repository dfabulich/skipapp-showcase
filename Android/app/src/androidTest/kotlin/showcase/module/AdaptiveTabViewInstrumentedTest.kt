package showcase.module

import android.util.Log
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith

/**
 * The Compose BOM raises material3-adaptive from 1.2.0 to 1.3.0. SkipUI's `.sidebarAdaptable` TabView picks a
 * bottom bar or a navigation rail from `currentWindowAdaptiveInfo()`. This resizes the emulator's display
 * with `wm size`/`wm density` to a tablet-sized window and back, checking the layout and the selected tab.
 */
@RunWith(AndroidJUnit4::class)
class AdaptiveTabViewInstrumentedTest {

    private val composeTestRule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(object : TestWatcher() {
        override fun starting(description: Description) {
            PlaygroundScreenshotHarness.applyShowcaseTabPrefs(
                InstrumentationRegistry.getInstrumentation().targetContext,
            )
        }
    }).around(composeTestRule)

    private fun shell(command: String) {
        val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes() }
    }

    @After
    fun resetDisplay() {
        shell("wm size reset")
        shell("wm density reset")
        Thread.sleep(1_500)
    }

    private fun settle() {
        Thread.sleep(1_500)
        composeTestRule.waitForIdle()
    }

    private fun tabBarBounds(label: String): androidx.compose.ui.unit.DpRect {
        val bar = composeTestRule.onNodeWithTag(PlaygroundScreenshotHarness.TAB_BAR_TEST_TAG, useUnmergedTree = true)
        val b = bar.getBoundsInRoot()
        val root = composeTestRule.onRoot().getBoundsInRoot()
        Log.i("AdaptiveTabViewTest", "$label: tab bar $b in root $root")
        return b
    }

    @Test
    fun sidebarAdaptableTabView_switchesBetweenBarAndRail_andKeepsSelection() {
        settle()
        composeTestRule.onNode(
            hasText("Settings") and hasClickAction() and
                hasAnyAncestor(hasTestTag(PlaygroundScreenshotHarness.TAB_BAR_TEST_TAG)),
        ).performClick()
        settle()

        val root = composeTestRule.onRoot().getBoundsInRoot()
        val phone = tabBarBounds("phone")
        assertTrue("phone: bottom bar is wider than tall", phone.right - phone.left > phone.bottom - phone.top)
        assertTrue("phone: bottom bar sits at the bottom", phone.top.value > root.bottom.value / 2)

        // A 1280x800 dp landscape window: expanded width class.
        shell("wm density 320")
        shell("wm size 2560x1600")
        settle()
        val tablet = tabBarBounds("tablet")
        val tabletRoot = composeTestRule.onRoot().getBoundsInRoot()
        Log.i("AdaptiveTabViewTest", "tablet root $tabletRoot")
        assertTrue("tablet: rail is taller than wide", tablet.bottom - tablet.top > tablet.right - tablet.left)
        assertTrue("tablet: rail sits at the start edge", tablet.left.value < tabletRoot.right.value / 4)
        composeTestRule.onNode(hasText("Settings") and hasAnyAncestor(hasTestTag(PlaygroundScreenshotHarness.TAB_BAR_TEST_TAG)))
            .assertExists()
        assertSettingsSelected("tablet")

        shell("wm size reset")
        shell("wm density reset")
        settle()
        val phoneAgain = tabBarBounds("phone again")
        assertTrue("phone again: bottom bar", phoneAgain.right - phoneAgain.left > phoneAgain.bottom - phoneAgain.top)
        assertSettingsSelected("phone again")
    }

    private fun assertSettingsSelected(label: String) {
        val selected = composeTestRule.onAllNodes(
            hasText("Settings") and hasAnyAncestor(hasTestTag(PlaygroundScreenshotHarness.TAB_BAR_TEST_TAG)),
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        Log.i("AdaptiveTabViewTest", "$label: Settings tab nodes ${selected.map { it.config }}")
        assertTrue(
            "$label: Settings tab stays selected",
            composeTestRule.onAllNodes(
                androidx.compose.ui.test.isSelected() and
                    hasAnyAncestor(hasTestTag(PlaygroundScreenshotHarness.TAB_BAR_TEST_TAG)),
                useUnmergedTree = true,
            ).fetchSemanticsNodes().any { node ->
                node.config.toString().contains("Settings")
            },
        )
    }
}
