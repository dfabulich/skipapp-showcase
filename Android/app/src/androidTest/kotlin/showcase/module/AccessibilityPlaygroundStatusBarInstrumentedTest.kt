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
private const val ACCESSIBILITY_ROW = "Accessibility"
private const val ACCESSIBILITY_TITLE = "Accessibility"
private const val ACCESSIBILITY_SEARCH_TEXT = "Accessibility"
private const val STATUS_BAR_TRUE_TEST = "openAccessibilityPlayground_statusBarHiddenTrue_logsSemanticTree"

@RunWith(AndroidJUnit4::class)
class AccessibilityPlaygroundStatusBarInstrumentedTest {

    private val composeTestRule = createAndroidComposeRule<MainActivity>()

    private val semanticsTreeLogger by lazy {
        ComposeSemanticsTreeLogger(composeTestRule, "AccessibilityStatusBarTest", "AccessibilityStatusBarTree")
    }

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(object : TestWatcher() {
        override fun starting(description: Description) {
            val statusBarHidden = description.methodName == STATUS_BAR_TRUE_TEST
            InstrumentationRegistry.getInstrumentation().targetContext
                .getSharedPreferences("defaults", Context.MODE_PRIVATE)
                .edit()
                .putString("tab", "showcase")
                .putString("searchText", ACCESSIBILITY_SEARCH_TEXT)
                .putBoolean("statusBarHidden", statusBarHidden)
                .commit()
        }

        override fun failed(e: Throwable?, description: Description) {
            Log.e("AccessibilityStatusBarTest", "Failed ${description.methodName}", e)
            logTree("failed_${description.methodName}")
        }
    }).around(composeTestRule)

    @Test
    fun openAccessibilityPlayground_statusBarHiddenTrue_logsSemanticTree() {
        runAccessibilityScenario("status_bar_hidden_true")
    }

    @Test
    fun openAccessibilityPlayground_statusBarHiddenFalse_logsSemanticTree() {
        runAccessibilityScenario("status_bar_hidden_false")
    }

    private fun runAccessibilityScenario(stagePrefix: String) {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val pkg = composeTestRule.activity.packageName
        device.wait(Until.hasObject(By.pkg(pkg).depth(0)), 5_000)

        tapShowcaseTab()
        logTree("${stagePrefix}_showcase_list_prefilled")

        composeTestRule.onNode(
            hasText(ACCESSIBILITY_ROW, substring = false) and
                hasTestTag(SEARCH_FIELD_TEST_TAG).not(),
        ).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNode(hasText(ACCESSIBILITY_TITLE, substring = false)).assertExists()
        logTree("${stagePrefix}_accessibility_playground_open")
    }

    private fun logTree(stage: String) {
        semanticsTreeLogger.logTree(stage)
    }

    private fun tapShowcaseTab() {
        composeTestRule.onNode(
            hasText(SHOWCASE_TAB, substring = false) and
                hasClickAction() and
                hasAnyAncestor(hasTestTag(TAB_BAR_TEST_TAG)),
        ).performClick()
        composeTestRule.waitForIdle()
    }
}
