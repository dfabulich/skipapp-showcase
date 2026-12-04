package showcase.module

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.captureToImage
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.ResultsReporter
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import java.io.FileOutputStream
import org.junit.After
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
/** List row for Safe Area playground (PlaygroundType.safeArea → LocalizedStringResource("SafeArea")). */
private const val PLAYGROUND_ROW_SAFE_AREA = "SafeArea"

@RunWith(AndroidJUnit4::class)
class SafeAreaPlaygroundInstrumentedTest {

    private val composeTestRule = createAndroidComposeRule<MainActivity>()

    private val semanticsTreeLogger by lazy {
        ComposeSemanticsTreeLogger(composeTestRule, "SafeAreaPlaygroundTest", "SafeAreaPlaygroundTree")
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
                .putString("searchText", "SafeArea")
                .commit()
        }

        override fun failed(e: Throwable?, description: Description) {
            Log.e("SafeAreaPlaygroundTest", "Failed ${description.methodName}", e)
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

    /**
     * Repro: tab bar should hide after "Hide Tab Bar"; "Showcase" tab label must not remain on screen.
     */
    @Test
    fun geometryPadding_hideTabBar_screenshotSemantics_showcaseNotVisible() {
        openSafeAreaPlayground()
        openGeometryPaddingSection()

        composeTestRule.onAllNodesWithText("Hide Tab Bar", substring = false)
            .onFirst()
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        captureComposeRootPngAfterHide()
        logTree("after_hide_tab_bar")

        // Tab label "Showcase" must leave the tab bar; navigation chrome may still mention Showcase elsewhere.
        composeTestRule.onNode(
            hasText(PLAYGROUND_TITLE, substring = false) and hasAnyAncestor(hasTestTag(TAB_BAR_TEST_TAG)),
        ).assertDoesNotExist()
        composeTestRule.onNode(hasTestTag(TAB_BAR_TEST_TAG)).assertDoesNotExist()
    }

    private fun captureComposeRootPngAfterHide() {
        composeTestRule.waitForIdle()
        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        val file = resultsReporter.addNewFile(
            "safe_area_geometry_hide_tab_bar.png",
            "Safe Area Geometry padding after Hide Tab Bar (Compose root)",
        )
        FileOutputStream(file).use { out ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) { "PNG compress failed" }
        }
    }

    private fun openSafeAreaPlayground() {
        logTree("openSafeAreaPlayground_start")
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
            hasText(PLAYGROUND_ROW_SAFE_AREA, substring = false) and
                hasTestTag(SEARCH_FIELD_TEST_TAG).not(),
        ).performClick()
        composeTestRule.waitForIdle()
        // SkipUI ignores a navigation within 350 ms of the previous one (minimumNavigationInterval).
        Thread.sleep(400)
        logTree("openSafeAreaPlayground_end")
    }

    private fun openGeometryPaddingSection() {
        composeTestRule.onNodeWithText("Geometry padding", substring = false)
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        logTree("openGeometryPadding_end")
    }

    private fun logTree(stage: String) {
        semanticsTreeLogger.logTree(stage)
    }
}
