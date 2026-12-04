package showcase.module

import android.util.Log
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith

/**
 * TextField measurement and IME behavior. Compose Foundation 1.12 turned on a BasicTextField
 * min/max-lines height optimization by default and changed softWrap=false line height.
 *
 * Heights are logged as `TFMETRIC <tag> <height dp>` so A/B runs (Compose 1.11 vs 1.12) can be diffed;
 * the assertions check invariants that should hold under either version.
 */
@RunWith(AndroidJUnit4::class)
class TextFieldMetricsInstrumentedTest {

    private val composeTestRule = createAndroidComposeRule<MainActivity>()

    private val semanticsTreeLogger by lazy {
        ComposeSemanticsTreeLogger(composeTestRule, "TextFieldMetricsTest", "TextFieldMetricsTree")
    }

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(object : TestWatcher() {
        override fun starting(description: Description) {
            PlaygroundScreenshotHarness.applyShowcaseTabPrefs(
                InstrumentationRegistry.getInstrumentation().targetContext,
            )
        }

        override fun failed(e: Throwable?, description: Description) {
            Log.e("TextFieldMetricsTest", "Failed ${description.methodName}", e)
            try {
                semanticsTreeLogger.logTree("failed_${description.methodName}")
            } catch (_: Throwable) {
            }
        }
    }).around(composeTestRule)

    private fun heightOf(node: SemanticsNodeInteraction, name: String): Dp {
        node.performScrollTo()
        composeTestRule.waitForIdle()
        val bounds = node.getBoundsInRoot()
        val h = bounds.bottom - bounds.top
        Log.i("TextFieldMetricsTest", "TFMETRIC $name ${h.value}")
        return h
    }

    private fun heightOfTag(tag: String): Dp =
        heightOf(composeTestRule.onNodeWithTag(tag, useUnmergedTree = true), tag)

    private fun assertClose(expected: Dp, actual: Dp, message: String) {
        assertEquals(message, expected.value, actual.value, 1.5f)
    }

    @Test
    fun verticalFields_respectLineLimitAndReservesSpace() {
        PlaygroundScreenshotHarness.openPlaygroundFromList(composeTestRule, "TextField", "TextField")

        val unlimitedEmpty = heightOfTag("vertical_unlimited_empty")
        val unlimitedThree = heightOfTag("vertical_unlimited_three_lines")
        val limitedEmpty = heightOfTag("vertical_limit3_empty")
        val limitedOverflow = heightOfTag("vertical_limit3_overflow")
        val reservedEmpty = heightOfTag("vertical_reserved3_empty")
        val reservedOverflow = heightOfTag("vertical_reserved3_overflow")

        assertClose(unlimitedEmpty, limitedEmpty, "empty field: lineLimit(3) without reservesSpace starts at one line")
        assertTrue("three lines are taller than one", unlimitedThree.value > unlimitedEmpty.value + 20f)
        assertClose(unlimitedThree, limitedOverflow, "lineLimit(3) caps six lines at three")
        assertClose(limitedOverflow, reservedOverflow, "reservesSpace caps six lines at three")
        assertClose(reservedOverflow, reservedEmpty, "reservesSpace starts an empty field at three lines")
    }

    @Test
    fun singleLineField_unfocusedOverflowKeepsOneLineHeight() {
        PlaygroundScreenshotHarness.openPlaygroundFromList(composeTestRule, "TextField", "TextField")
        val fields = composeTestRule.onAllNodes(hasSetTextAction())
        val emptyHeight = heightOf(fields[1], "single_line_empty")

        // All of the top fields share one binding: typing in the first fills the others, which then render
        // through SkipUI's unfocused single-line (softWrap = false) overlay.
        fields[0].performClick()
        fields[0].performTextInput("A long single line of text that is much wider than the text field on screen")
        composeTestRule.waitForIdle()
        composeTestRule.runOnUiThread { composeTestRule.activity.currentFocus?.clearFocus() }
        composeTestRule.waitForIdle()

        val filledHeight = heightOf(fields[1], "single_line_overflow_unfocused")
        assertClose(emptyHeight, filledHeight, "single-line field height doesn't change with overflowing text")
    }

    @Test
    fun focusedVerticalField_showsImeAndStaysAboveIt() {
        PlaygroundScreenshotHarness.openPlaygroundFromList(composeTestRule, "TextField", "TextField")
        val field = composeTestRule.onNodeWithTag("vertical_reserved3_empty", useUnmergedTree = true)
        field.performScrollTo()
        field.performClick()
        assertTrue("IME becomes visible", waitForIme(visible = true))
        composeTestRule.waitForIdle()
        Thread.sleep(500)
        composeTestRule.waitForIdle()

        val root = composeTestRule.activity.window.decorView
        val insets = ViewCompat.getRootWindowInsets(root)!!
        val imeBottom = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
        val density = composeTestRule.activity.resources.displayMetrics.density
        val fieldBottomPx = field.getBoundsInRoot().bottom.value * density
        Log.i("TextFieldMetricsTest", "TFMETRIC ime_bottom_px $imeBottom root_height_px ${root.height} field_bottom_px $fieldBottomPx")
        assertTrue("focused field ($fieldBottomPx px) is above the IME (top at ${root.height - imeBottom} px)",
            fieldBottomPx <= root.height - imeBottom + 1)

        field.performTextInput("typed")
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasText("typed")).assertExists()

        composeTestRule.runOnUiThread {
            WindowCompat.getInsetsController(composeTestRule.activity.window, root).hide(WindowInsetsCompat.Type.ime())
        }
        assertTrue("IME hides", waitForIme(visible = false))
    }

    @Test
    fun alertTextField_selectAndSubmit() {
        PlaygroundScreenshotHarness.openPlaygroundFromList(composeTestRule, "Alert", "Alert")
        composeTestRule.onNode(hasText("Text Field") and hasClickAction()).performClick()
        composeTestRule.waitForIdle()

        val field = composeTestRule.onNode(hasSetTextAction())
        field.performClick()
        field.performTextInput("hello world")
        composeTestRule.waitForIdle()
        // Long-press selects a word and opens the text toolbar. Foundation 1.12 fixed a context-menu crash in dialogs.
        field.performTouchInput { longClick(center) }
        composeTestRule.waitForIdle()
        Thread.sleep(500)
        composeTestRule.waitForIdle()

        composeTestRule.onNode(hasText("Submit") and hasClickAction()).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("hello world", substring = true).assertExists()
    }

    private fun waitForIme(visible: Boolean, timeoutMs: Long = 5_000): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            var isVisible = false
            composeTestRule.runOnUiThread {
                val insets = ViewCompat.getRootWindowInsets(composeTestRule.activity.window.decorView)
                isVisible = insets?.isVisible(WindowInsetsCompat.Type.ime()) == true
            }
            if (isVisible == visible) return true
            Thread.sleep(100)
        }
        return false
    }
}
