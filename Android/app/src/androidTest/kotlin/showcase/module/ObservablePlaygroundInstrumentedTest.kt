package showcase.module

import android.content.Context
import android.util.Log
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.ResultsReporter
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestName
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith

private const val TAB_BAR_TEST_TAG = "skip_ui_automation_tab_bar"
private const val SEARCH_FIELD_TEST_TAG = "skip_ui_automation_search_field"

private const val PLAYGROUND_TITLE = "Showcase"
/** Row title for the Observable playground (see PlaygroundListView). */
private const val PLAYGROUND_ROW_TEXT = "Observable"

private const val DICTIONARY_VERSION_TEST_TAG = "dictionary-version"
private const val DICTIONARY_REPLACE_BUTTON_TEST_TAG = "dictionary-replace-button"

@RunWith(AndroidJUnit4::class)
class ObservablePlaygroundInstrumentedTest {

    private val composeTestRule = createAndroidComposeRule<MainActivity>()

    private val semanticsTreeLogger by lazy {
        ComposeSemanticsTreeLogger(composeTestRule, "ObservablePlaygroundTest", "ObservablePlaygroundTree")
    }

    @get:Rule
    val testName: TestName = TestName()

    private lateinit var resultsReporter: ResultsReporter

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(object : TestWatcher() {
        override fun starting(description: Description) {
            InstrumentationRegistry.getInstrumentation().targetContext
                .getSharedPreferences("defaults", Context.MODE_PRIVATE)
                .edit()
                .putString("tab", "showcase")
                .putString("searchText", "Observable")
                .commit()
        }

        override fun failed(e: Throwable?, description: Description) {
            Log.e("ObservablePlaygroundTest", "Failed ${description.methodName}", e)
            logTree("failed_${description.methodName}")
        }
    }).around(composeTestRule)

    @Before
    fun setupResultsReporter() {
        resultsReporter = ResultsReporter("${javaClass.simpleName}_${testName.methodName}")
    }

    @After
    fun reportAdditionalOutput() {
        if (::resultsReporter.isInitialized) {
            resultsReporter.reportToInstrumentation()
        }
    }

    @Test
    fun replaceDictionary_updatesDisplayedVersionToTwo() {
        openObservablePlayground()

        composeTestRule.waitForIdle()
        assertDictionaryDisplayedVersion(expected = 1)

        composeTestRule.onNodeWithTag(DICTIONARY_REPLACE_BUTTON_TEST_TAG, useUnmergedTree = true)
            .performClick()
        composeTestRule.waitForIdle()

        assertDictionaryDisplayedVersion(expected = 2)
    }

    private fun assertDictionaryDisplayedVersion(expected: Int) {
        val node = composeTestRule.onNodeWithTag(DICTIONARY_VERSION_TEST_TAG, useUnmergedTree = true)
        node.assertExists()
        val actualText = node.fetchSemanticsNode().config
            .getOrNull(SemanticsProperties.Text)
            ?.joinToString { it.text }
            ?: "(no text)"
        val expectedText = "Dictionary version: $expected"
        assertEquals(
            "Expected \"$expectedText\" but UI showed \"$actualText\"",
            expectedText,
            actualText,
        )
    }

    private fun openObservablePlayground() {
        logTree("openObservablePlayground_start")
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val pkg = composeTestRule.activity.packageName
        device.wait(Until.hasObject(By.pkg(pkg).depth(0)), 5_000)

        composeTestRule.onNode(
            hasText(PLAYGROUND_TITLE, substring = false) and
                hasClickAction() and
                hasAnyAncestor(hasTestTag(TAB_BAR_TEST_TAG)),
        ).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNode(
            hasText(PLAYGROUND_ROW_TEXT, substring = false) and
                hasTestTag(SEARCH_FIELD_TEST_TAG).not(),
        ).performClick()
        composeTestRule.waitForIdle()
        logTree("openObservablePlayground_end")
    }

    private fun logTree(stage: String) {
        semanticsTreeLogger.logTree(stage)
    }
}
