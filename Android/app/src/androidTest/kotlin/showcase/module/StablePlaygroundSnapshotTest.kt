package showcase.module

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.ResultsReporter
import java.io.FileOutputStream
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * Screenshots plus normalized semantics dumps of a small set of stable playgrounds, for A/A/B comparison
 * across Compose versions. Each case captures the top of the playground and up to two further pages,
 * scrolling with the ScrollBy semantics action (deterministic, unlike a fling).
 *
 * Output files land in connected_android_test_additional_output. Semantics dumps omit node IDs and lambda
 * identities so two runs of the same build produce identical text.
 */
@RunWith(Parameterized::class)
class StablePlaygroundSnapshotTest(
    private val title: String,
    @Suppress("unused") private val caseIndex: Int,
) {
    private val composeTestRule = createAndroidComposeRule<MainActivity>()
    private lateinit var resultsReporter: ResultsReporter

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(object : TestWatcher() {
        override fun starting(description: Description) {
            val ctx = InstrumentationRegistry.getInstrumentation().targetContext
            PlaygroundScreenshotHarness.applyShowcaseTabPrefs(ctx)
            PlaygroundScreenshotHarness.grantShowcaseRuntimePermissions(ctx.packageName)
        }
    }).around(composeTestRule)

    @Before
    fun setUpReporter() {
        resultsReporter = ResultsReporter("${javaClass.simpleName}_$caseIndex")
    }

    @After
    fun report() {
        resultsReporter.reportToInstrumentation()
    }

    @Test
    fun capture() {
        PlaygroundScreenshotHarness.openPlaygroundFromList(composeTestRule, title, title)
        settle()
        val base = PlaygroundScreenshotHarness.safePngBaseName(title)
        capturePage("${base}_page0")
        repeat(2) { page ->
            val scrollables = composeTestRule.onAllNodes(hasScrollAction()).fetchSemanticsNodes()
            if (scrollables.isEmpty()) return
            // Scroll the largest scrollable container by one root height.
            val target = scrollables.maxBy { it.boundsInRoot.height * it.boundsInRoot.width }
            val rootHeight = composeTestRule.onRoot().fetchSemanticsNode().boundsInRoot.height
            val before = target.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)?.value?.invoke()
            composeTestRule.onAllNodes(hasScrollAction())[scrollables.indexOf(target)]
                .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, rootHeight * 0.8f) }
            settle()
            val after = composeTestRule.onAllNodes(hasScrollAction()).fetchSemanticsNodes()
                .getOrNull(scrollables.indexOf(target))
                ?.config?.getOrNull(SemanticsProperties.VerticalScrollAxisRange)?.value?.invoke()
            // Stop at the end of the content rather than capturing the same viewport again.
            if (before != null && after != null && after <= before) return
            capturePage("${base}_page${page + 1}")
        }
    }

    private fun settle() {
        composeTestRule.waitForIdle()
        Thread.sleep(800)
        composeTestRule.waitForIdle()
    }

    private fun capturePage(name: String) {
        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        FileOutputStream(resultsReporter.addNewFile("$name.png", "$title $name")).use { out ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
        }
        for (merged in listOf(false, true)) {
            val sb = StringBuilder()
            composeTestRule.onAllNodes(isRoot(), useUnmergedTree = !merged).fetchSemanticsNodes().forEach { root ->
                dump(sb, root, 0, merged)
            }
            val suffix = if (merged) "merged" else "unmerged"
            resultsReporter.addNewFile("${name}_$suffix.txt", "$title $name $suffix").writeText(sb.toString())
        }
        Log.i("StableSnapshotTest", "captured $title $name")
    }

    private fun dump(sb: StringBuilder, node: SemanticsNode, depth: Int, merged: Boolean) {
        val b = node.boundsInRoot
        sb.append("  ".repeat(depth))
            .append("[${b.left.toInt()},${b.top.toInt()} ${b.width.toInt()}x${b.height.toInt()}] ")
            .append(normalize(node.config.toString()))
            .append('\n')
        val children = if (merged) node.children else node.children
        children.forEach { dump(sb, it, depth + 1, merged) }
    }

    private fun normalize(s: String): String =
        s.replace(Regex("""\$\$\w+/0x[0-9a-f]+@[0-9a-f]+"""), "λ")
            .replace(Regex("""@[0-9a-f]{5,}"""), "@#")
            .replace(Regex("""Lambda[^,;)\]]*"""), "λ")

    companion object {
        // Form is left out: it never goes idle (pending recompositions) on Compose 1.11 or 1.12.
        private val TITLES = listOf(
            "Button", "Graphics", "Grids", "Label", "List", "NavigationStack", "Picker", "Shape",
            "Sheet", "Slider", "Stacks", "Symbol", "TabView", "Text", "TextField", "Toggle", "Toolbar",
        )

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun parameters(): Collection<Array<Any>> = TITLES.mapIndexed { i, t -> arrayOf<Any>(t, i) }
    }
}
