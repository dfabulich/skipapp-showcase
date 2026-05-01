package showcase.module

import android.content.Context
import android.util.Log
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith

private const val TAB_BAR_TEST_TAG = "skip_ui_automation_tab_bar"
private const val SEARCH_FIELD_TEST_TAG = "skip_ui_automation_search_field"

private const val SHOWCASE_TAB = "Showcase"
private const val ABOUT_TAB = "About"
private const val PLAYGROUND_ROW_BUTTON = "Button"

/** See logcat `Button398yTree`: Node #122 — `TestTag : first_button` with `TestTagsAsResourceId : true`. */
private const val FIRST_BUTTON_RESOURCE_NAME = "first_button"

private const val FIRST_BUTTON_LABEL_AT_ONE = ".init(action:label:): 1"

/**
 * Regression test for **389y** / **398y**: tab-switch **@State** loss on `ButtonPlayground`. After one
 * tap on `first_button`, **About → Showcase** must leave [tapCount] at 1 in `ButtonPlayground.swift`.
 * On Skip Android the screen resets (count back to 0 or navigation to the list); this test encodes
 * the expected behavior and **fails** until fixed.
 *
 * `first_button` is tapped via UiAutomator `By.res("first_button")` (Compose `TestTag` +
 * `TestTagsAsResourceId`, not `By.res(pkg, …)`).
 */
@RunWith(AndroidJUnit4::class)
class ButtonPlaygroundTabState398yInstrumentedTest {

    private val composeTestRule = createAndroidComposeRule<MainActivity>()

    private val semanticsTreeLogger by lazy {
        ComposeSemanticsTreeLogger(composeTestRule, "Button398yTest", "Button398yTree")
    }

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(object : TestWatcher() {
        override fun starting(description: Description) {
            InstrumentationRegistry.getInstrumentation().targetContext
                .getSharedPreferences("defaults", Context.MODE_PRIVATE)
                .edit()
                .putString("tab", "showcase")
                .putString("searchText", "Button")
                .commit()
        }

        override fun failed(e: Throwable?, description: Description) {
            Log.e("Button398yTest", "Failed ${description.methodName}", e)
            logTree("failed_${description.methodName}")
        }
    }).around(composeTestRule)

    @Test
    fun buttonPlayground_tapCountSurvivesAboutShowcaseTabSwitch() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val pkg = composeTestRule.activity.packageName
        device.wait(Until.hasObject(By.pkg(pkg).depth(0)), 5_000)

        tapShowcaseTab()
        openButtonPlaygroundFromList()

        composeTestRule.waitForIdle()
        logTree("button_playground_ready")

        val firstButton = device.findObject(By.res(FIRST_BUTTON_RESOURCE_NAME))
            ?: error("Missing By.res(\"$FIRST_BUTTON_RESOURCE_NAME\") (Compose maps TestTag to viewIdResourceName).")
        firstButton.click()
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasText(FIRST_BUTTON_LABEL_AT_ONE, substring = false)).assertExists()

        tapAboutTab()
        tapShowcaseTab()

        composeTestRule.waitForIdle()
        logTree("after_about_showcase_return")

        composeTestRule.onNode(hasText(FIRST_BUTTON_LABEL_AT_ONE, substring = false)).assertExists()
    }

    private fun logTree(stage: String) {
        semanticsTreeLogger.logTree(stage)
    }

    private fun tapShowcaseTab() {
        tapTabBarItem(SHOWCASE_TAB)
    }

    private fun tapAboutTab() {
        tapTabBarItem(ABOUT_TAB)
    }

    private fun tapTabBarItem(label: String) {
        composeTestRule.onNode(
            hasText(label, substring = false) and
                hasClickAction() and
                hasAnyAncestor(hasTestTag(TAB_BAR_TEST_TAG)),
        ).performClick()
        composeTestRule.waitForIdle()
    }

    private fun openButtonPlaygroundFromList() {
        composeTestRule.onNode(
            hasText(PLAYGROUND_ROW_BUTTON, substring = false) and
                hasTestTag(SEARCH_FIELD_TEST_TAG).not(),
        ).performClick()
        composeTestRule.waitForIdle()
    }
}
