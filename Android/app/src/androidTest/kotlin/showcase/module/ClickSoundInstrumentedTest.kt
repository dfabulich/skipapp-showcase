package showcase.module

import android.util.Log
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.platform.LocalSoundEffect
import androidx.compose.ui.platform.SoundEffect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith
import skip.ui.ComposeContext

/**
 * Compose 1.12 plays a platform click sound from every Foundation clickable through [LocalSoundEffect]
 * (AndroidComposeUiFlags.isInteractionSoundEffectsEnabled and
 * ComposeFoundationFlags.isInteractionSoundEffectOnClickEnabled both default to true).
 *
 * This test re-hosts MainActivity's content inside a counting [SoundEffect] and checks how many
 * click-sound requests SkipUI controls make per tap: exactly one for enabled controls, none for
 * disabled ones. It only compiles against Compose 1.12+, where [LocalSoundEffect] exists.
 */
@RunWith(AndroidJUnit4::class)
class ClickSoundInstrumentedTest {

    private class CountingSoundEffect : SoundEffect {
        val count = AtomicInteger()
        override fun playClickSound() {
            count.incrementAndGet()
        }
    }

    private val sounds = CountingSoundEffect()

    private val composeTestRule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(object : TestWatcher() {
        override fun starting(description: Description) {
            PlaygroundScreenshotHarness.applyShowcaseTabPrefs(
                InstrumentationRegistry.getInstrumentation().targetContext,
            )
        }
    }).around(composeTestRule)

    @Before
    fun hostContentWithCountingSoundEffect() {
        composeTestRule.runOnUiThread {
            // Mirrors MainActivity.onCreate's setContent, wrapped in the counting SoundEffect.
            composeTestRule.activity.setContent {
                CompositionLocalProvider(LocalSoundEffect provides sounds) {
                    val saveableStateHolder = rememberSaveableStateHolder()
                    saveableStateHolder.SaveableStateProvider(true) {
                        PresentationRootView(ComposeContext())
                        SideEffect { saveableStateHolder.removeState(true) }
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun soundsDuring(label: String, action: () -> Unit): Int {
        composeTestRule.waitForIdle()
        sounds.count.set(0)
        action()
        composeTestRule.waitForIdle()
        val n = sounds.count.get()
        Log.i("ClickSoundTest", "$label: $n click sound request(s)")
        return n
    }

    private fun openPlayground(search: String, title: String) {
        PlaygroundScreenshotHarness.openPlaygroundFromList(composeTestRule, search, title)
    }

    @Test
    fun playgroundListRow_playsOneClickSound() {
        // The same steps as openPlaygroundFromList, counted per tap.
        val tab = soundsDuring("Showcase tab tap") {
            composeTestRule.onNode(
                hasText("Showcase") and hasClickAction() and
                    hasAnyAncestor(hasTestTag(PlaygroundScreenshotHarness.TAB_BAR_TEST_TAG)),
            ).performClick()
        }
        composeTestRule.onNodeWithTag(PlaygroundScreenshotHarness.SEARCH_FIELD_TEST_TAG, useUnmergedTree = true)
            .performTextInput("Button")
        val row = soundsDuring("playground list row tap") {
            composeTestRule.onNode(
                hasText("Button", substring = false) and
                    hasTestTag(PlaygroundScreenshotHarness.SEARCH_FIELD_TEST_TAG).not(),
            ).performClick()
        }
        composeTestRule.onNode(hasText(".init(_ label:action:)", substring = true)).assertExists()
        assertEquals("tab tap", 1, tab)
        assertEquals("row tap", 1, row)
    }

    @Test
    fun button_playsOneClickSoundPerTap() {
        openPlayground("Button", "Button")
        val n = soundsDuring("Button tap") {
            composeTestRule.onNode(hasText(".init(_ label:action:): 0") and hasClickAction()).performClick()
        }
        composeTestRule.onNode(hasText(".init(_ label:action:): 1")).assertExists()
        assertEquals(1, n)
    }

    @Test
    fun borderedProminentButton_playsOneClickSoundPerTap() {
        openPlayground("Button", "Button")
        val node = composeTestRule.onNode(hasText(".borderedProminent: 0") and hasClickAction())
        node.performScrollTo()
        val n = soundsDuring("borderedProminent Button tap") { node.performClick() }
        composeTestRule.onNode(hasText(".borderedProminent: 1")).assertExists()
        assertEquals(1, n)
    }

    @Test
    fun disabledButton_playsNoClickSound() {
        openPlayground("Button", "Button")
        val node = composeTestRule.onNode(hasText(".bordered, .disabled(true): 0", substring = true))
        node.performScrollTo().assertIsDisplayed().assertIsNotEnabled()
        val n = soundsDuring("disabled Button tap") { node.performClick() }
        composeTestRule.onNode(hasText(".bordered, .disabled(true): 0", substring = true)).assertExists()
        assertEquals(0, n)
    }

    @Test
    fun toggle_playsOneClickSoundPerTap() {
        openPlayground("Toggle", "Toggle")
        val toggle = composeTestRule.onAllNodes(isToggleable()).onFirst()
        val before = toggle.fetchSemanticsNode().config[SemanticsProperties.ToggleableState]
        val n = soundsDuring("Toggle tap") { toggle.performClick() }
        val after = composeTestRule.onAllNodes(isToggleable()).onFirst()
            .fetchSemanticsNode().config[SemanticsProperties.ToggleableState]
        assertNotEquals("toggle state changes", before, after)
        assertEquals(1, n)
    }

    @Test
    fun navigationLink_playsOneClickSound() {
        openPlayground("NavigationStack", "NavigationStack")
        Thread.sleep(600) // NavigationStack throttles rapid navigation
        val n = soundsDuring("NavigationLink tap") {
            composeTestRule.onNode(hasText("NavigationLink") and hasClickAction()).performClick()
        }
        composeTestRule.onNode(hasText("Pushed")).assertExists()
        assertEquals(1, n)
    }

    @Test
    fun tabBarItem_playsOneClickSound() {
        val n = soundsDuring("tab bar item tap") {
            composeTestRule.onNode(
                hasText("About") and hasClickAction() and
                    hasAnyAncestor(hasTestTag(PlaygroundScreenshotHarness.TAB_BAR_TEST_TAG)),
            ).performClick()
        }
        composeTestRule.onNode(hasText("Skip Technology", substring = true)).assertExists()
        assertEquals(1, n)
    }
}
